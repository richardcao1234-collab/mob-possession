"""Provision the TLS-verified Mojang and Fabric runtime for an isolated local test."""

from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass
from pathlib import Path
from tempfile import NamedTemporaryFile
from urllib.parse import quote
from zipfile import ZipFile
import hashlib
import json
import os
import platform
import re
import shutil
import subprocess
import uuid

ROOT = Path(__file__).resolve().parent.parent
GAME_ROOTS = (ROOT, ROOT.parent / ".minecraft")
GRADLE = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")).expanduser()
LOOM = GRADLE / "caches/fabric-loom"
MODULES = GRADLE / "caches/modules-2/files-2.1"
MOJANG_MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
FABRIC_MAVEN = "https://maven.fabricmc.net/"
API_VERSIONS = {
    "1.21": "0.102.0+1.21",
    "1.21.1": "0.116.17+1.21.1",
    "1.21.2": "0.106.1+1.21.2",
    "1.21.3": "0.114.1+1.21.3",
    "1.21.4": "0.119.4+1.21.4",
    "1.21.5": "0.128.2+1.21.5",
    "1.21.6": "0.128.2+1.21.6",
    "1.21.7": "0.129.0+1.21.7",
    "1.21.8": "0.136.1+1.21.8",
    "1.21.9": "0.134.1+1.21.9",
    "1.21.10": "0.138.4+1.21.10",
    "1.21.11": "0.141.6+1.21.11",
    "26.1": "0.145.1+26.1",
    "26.1.1": "0.145.4+26.1.1",
    "26.1.2": "0.155.3+26.1.2",
    "26.2": "0.161.0+26.2",
    "26.3": "0.163.0+26.3",
}
OS_NAME = {"Darwin": "osx", "Linux": "linux", "Windows": "windows"}.get(platform.system())
MACHINE = platform.machine().lower()
IS_ARM = MACHINE in ("aarch64", "arm64")


def sha1(path: Path) -> str:
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha1").hexdigest()


def valid_file(path: Path, expected_hash: str | None, size: int | None = None) -> bool:
    return (
        path.is_file()
        and (size is None or path.stat().st_size == size)
        and (expected_hash is None or sha1(path) == expected_hash)
    )


def obtain(destination, url, *, digest=None, size=None, sources=()):
    """Use a valid local input, or publish a complete verified download atomically."""
    for candidate in (destination, *sources):
        if valid_file(candidate, digest, size):
            return candidate.absolute()

    destination.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(prefix=destination.name + ".", dir=destination.parent, delete=False) as pending:
        temporary = Path(pending.name)
    try:
        failures = []
        for routing in (["--noproxy", "*"], []):
            attempt = subprocess.run(
                ["curl", *routing, "--fail", "--silent", "--show-error", "--location",
                 "--connect-timeout", "7", "--max-time", "70", "--output", str(temporary), url],
                capture_output=True,
                text=True,
            )
            if attempt.returncode == 0 and valid_file(temporary, digest, size):
                temporary.replace(destination)
                return destination.absolute()
            failures.append(attempt.stderr.strip() or "download size or SHA-1 differs")
        raise RuntimeError(f"{url}: {' / '.join(failures)}")
    finally:
        temporary.unlink(missing_ok=True)


def read_game_metadata(version, cache):
    candidates = [
        LOOM / version / "mojang_minecraft_info.json",
        *(root / "versions" / version / f"{version}.json" for root in GAME_ROOTS),
        cache / version / "minecraft.json",
    ]
    for file in candidates:
        if file.is_file():
            metadata = json.loads(file.read_text())
            if metadata.get("id") == version:
                return metadata
    manifest = json.loads(obtain(cache / "versions.json", MOJANG_MANIFEST).read_text())
    item = next(row for row in manifest["versions"] if row["id"] == version)
    return json.loads(obtain(candidates[-1], item["url"], digest=item["sha1"]).read_text())


def game_archive(version, metadata, cache, side):
    source = [
        LOOM / version / f"minecraft-{side}.jar",
        *(
            root / "versions" / version / f"{version}.jar"
            for root in GAME_ROOTS
            if side == "client"
        ),
    ]
    if version == "26.3" and side == "server":
        source.append(ROOT.parent / ".map-build-26.3/server-26.3.jar")
    item = metadata["downloads"][side]
    return obtain(cache / version / f"minecraft-{side}.jar", item["url"], digest=item["sha1"],
                  size=item.get("size"), sources=source)


def maven_path(group, name, version, classifier=()):
    filename = "-".join((name, version, *classifier)) + ".jar"
    return Path(*group.split("."), name, version, filename)


def resolve_library(cache, coordinates, item):
    group, name, version, *classifier = coordinates.split(":")
    relative = Path(item["path"]) if "path" in item else maven_path(group, name, version, classifier)
    gradle_candidates = sorted((MODULES / group / name / version).glob("*/" + relative.name))
    return obtain(
        cache / "libraries" / relative,
        item["url"],
        digest=item.get("sha1"),
        size=item.get("size"),
        sources=[*(root / "libraries" / relative for root in GAME_ROOTS), *gradle_candidates],
    )


def fabric_library(cache, library):
    coordinates = library["name"]
    group, name, version, *classifier = coordinates.split(":")
    rel = maven_path(group, name, version, classifier)
    fields = {key: library[key] for key in ("size", "sha1") if key in library}
    return resolve_library(cache, coordinates, {
        **fields,
        "path": str(rel),
        "url": library.get("url", FABRIC_MAVEN).rstrip("/") + "/" + quote(rel.as_posix()),
    })


def intermediary(version, cache):
    # Loom stores the official Tiny v2 resource already extracted. The production
    # loader accepts the same resource at the standard intermediary JAR entry.
    cached_tiny = LOOM / version / "intermediary-v2.tiny"
    if cached_tiny.is_file():
        path = cache / version / f"intermediary-{version}.jar"
        path.parent.mkdir(parents=True, exist_ok=True)
        if not path.is_file():
            with NamedTemporaryFile(prefix=path.name + ".", dir=path.parent, delete=False) as pending:
                temporary = Path(pending.name)
            try:
                with ZipFile(temporary, "w") as archive:
                    archive.write(cached_tiny, "mappings/mappings.tiny")
                temporary.replace(path)
            finally:
                temporary.unlink(missing_ok=True)
        return path
    return fabric_library(cache, {"name": f"net.fabricmc:intermediary:{version}"})


def features_supported(rules, features=None):
    if not rules:
        return True
    active = features or {}
    allowed = False
    for rule in rules:
        os_rule = rule.get("os", {})
        systems = (None, OS_NAME, "universal")
        arch = os_rule.get("arch")
        if os_rule.get("name") not in systems:
            continue
        if arch == "x86" and MACHINE not in ("x86", "i386", "i686"):
            continue
        if arch not in (None, "x86") and not re.fullmatch(arch, MACHINE):
            continue
        if "version" in os_rule and not re.search(os_rule["version"], platform.release()):
            continue
        if any(active.get(k, False) != v for k, v in rule.get("features", {}).items()):
            continue
        allowed = rule["action"] == "allow"
    return allowed


def library_identity(coordinates):
    group, name, _, *classifier = coordinates.split(":")
    return (group, name, *classifier)


def mojang_libraries(metadata, cache, overridden=()):
    items = [row for row in metadata["libraries"] if features_supported(row.get("rules"))]
    # Modern Minecraft lists both Intel and ARM64 native jars as matching macOS.
    # Their native resource paths overlap, so only use the current architecture.
    available = {row["name"] for row in items}
    specs = []
    for row in items:
        name = row["name"]
        if library_identity(name) in overridden:
            continue
        if IS_ARM and name + "-arm64" in available and name.count(":") == 3:
            continue
        if not IS_ARM and name.endswith("-arm64") and name.count(":") == 3:
            continue
        artifact = row.get("downloads", {}).get("artifact")
        if artifact:
            specs.append((name, artifact))
    with ThreadPoolExecutor(max_workers=10) as pool:
        return tuple(pool.map(lambda spec: resolve_library(cache, *spec), specs))


def asset_location(metadata, version, cache):
    item = metadata["assetIndex"]
    index_id = item["id"]
    roots = (LOOM / "assets", *(root / "assets" for root in GAME_ROOTS))
    inputs = [(LOOM / "assets", f"{version}-{index_id}"), *((root, index_id) for root in roots)]
    for asset_root, name in inputs:
        index = asset_root / "indexes" / f"{name}.json"
        if not valid_file(index, item["sha1"], item.get("size")):
            continue
        assets = json.loads(index.read_text())["objects"].values()
        if all((asset_root / "objects" / obj["hash"][:2] / obj["hash"]).is_file() for obj in assets):
            return asset_root, name

    asset_root = cache / "assets"
    index = obtain(
        asset_root / "indexes" / f"{index_id}.json", item["url"], digest=item["sha1"],
        size=item.get("size"), sources=[root / "indexes" / f"{name}.json" for root, name in inputs],
    )
    by_hash = {row["hash"]: row["size"] for row in json.loads(index.read_text())["objects"].values()}

    def ensure_object(pair):
        digest, size = pair
        relative = Path("objects") / digest[:2] / digest
        target = asset_root / relative
        resolved = obtain(
            target, "https://resources.download.minecraft.net/" + relative.relative_to("objects").as_posix(),
            digest=digest, size=size, sources=[root / relative for root in roots],
        )
        if resolved != target:
            target.parent.mkdir(parents=True, exist_ok=True)
            try:
                target.hardlink_to(resolved)
            except FileExistsError:
                return
            except OSError:
                with NamedTemporaryFile(prefix=target.name + ".", dir=target.parent, delete=False) as pending:
                    temporary = Path(pending.name)
                try:
                    shutil.copyfile(resolved, temporary)
                    temporary.replace(target)
                finally:
                    temporary.unlink(missing_ok=True)

    with ThreadPoolExecutor(max_workers=12) as pool:
        for _ in pool.map(ensure_object, by_hash.items()):
            pass
    return asset_root, index_id


def java_path(major):
    explicit = os.environ.get(f"MOB_POSSESSION_JAVA{major}")
    choices = [explicit] if explicit else [
        f"/opt/homebrew/opt/openjdk@{major}/bin/java",
        f"/usr/local/opt/openjdk@{major}/bin/java",
    ]
    if OS_NAME == "osx" and not explicit:
        lookup = subprocess.run(["/usr/libexec/java_home", "-F", "-v", str(major)],
                                capture_output=True, text=True)
        if lookup.returncode == 0:
            choices.append(str(Path(lookup.stdout.strip()) / "bin/java"))
    if not explicit and shutil.which("java"):
        choices.append(shutil.which("java"))
    for candidate in choices:
        if not Path(candidate).is_file():
            continue
        check = subprocess.run([candidate, "-version"], capture_output=True, text=True)
        if re.search(r'version "' + str(major) + r'(?:[.+-]|")', check.stderr + check.stdout):
            return candidate
    raise RuntimeError(f"Java {major} not found. Set MOB_POSSESSION_JAVA{major} to a compatible java executable.")


def expanded_arguments(items, values, features=None):
    for value in items:
        if isinstance(value, str):
            candidates = (value,)
        elif features_supported(value.get("rules"), features):
            candidates = value["value"] if isinstance(value["value"], list) else (value["value"],)
        else:
            continue
        for candidate in candidates:
            yield re.sub(r"\$\{([a-zA-Z0-9_]+)\}", lambda m: str(values[m.group(1)]), candidate)


@dataclass(frozen=True)
class Runtime:
    version: str
    loader: str
    java: str
    api_jar: Path
    vanilla_server: Path
    server_classpath: tuple[Path, ...]
    metadata: dict
    client_classpath: tuple[Path, ...] = ()
    client_main: str = ""
    assets: Path | None = None
    asset_index: str | None = None

    def server_args(self):
        return [
            self.java, "-Xms256M", "-Xmx1536M", "--enable-native-access=ALL-UNNAMED",
            f"-Dfabric.gameJarPath={self.vanilla_server}",
            "-cp", os.pathsep.join(map(str, self.server_classpath)),
            "net.fabricmc.loader.impl.launch.server.FabricServerLauncher", "nogui",
        ]

    def client_args(self, game_dir: Path, name: str, port: int, *, extra_jvm=()):
        if not self.client_classpath:
            raise ValueError("Prepare runtime with client=True to start the client.")
        game_dir = game_dir.resolve()
        natives = game_dir / "natives"
        for directory in (natives, *(natives / part for part in ("java", "jna", "lwjgl", "netty"))):
            directory.mkdir(parents=True, exist_ok=True)
        offline_uuid = uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{name}".encode(), usedforsecurity=False).digest(),
                                 version=3)
        values = {
            "natives_directory": natives,
            "launcher_name": "MobPossessionTest",
            "launcher_version": "1",
            "classpath": os.pathsep.join(map(str, self.client_classpath)),
            "classpath_separator": os.pathsep,
            "library_directory": natives,
            "auth_player_name": name,
            "version_name": self.version,
            "game_directory": game_dir,
            "assets_root": self.assets,
            "assets_index_name": self.asset_index,
            "auth_uuid": offline_uuid.hex,
            "auth_access_token": "0",
            "clientid": "0",
            "auth_xuid": "0",
            "user_type": "legacy",
            "version_type": "release",
            "quickPlayMultiplayer": f"127.0.0.1:{port}",
            "quickPlayPath": game_dir / "quickplay-log.json",
            "resolution_width": "960",
            "resolution_height": "540",
        }
        features = {"has_custom_resolution": True, "has_quick_plays_support": True,
                    "is_quick_play_multiplayer": True}
        spec = self.metadata["arguments"]
        return [
            self.java, "-Xms256M", "-Xmx1536M",
            *expanded_arguments(spec["jvm"], values),
            *extra_jvm,
            self.client_main,
            *expanded_arguments(spec["game"], values, features),
        ]


def prepare(version: str, cache_dir: Path, *, client: bool = True, loader: str | None = None) -> Runtime:
    """Resolve repeatable launch commands for the requested exact Minecraft release."""
    api_version = API_VERSIONS[version]
    cache = Path(cache_dir).resolve()
    loader = loader or ("0.19.3" if version == "26.2" else "0.19.5")
    metadata = read_game_metadata(version, cache)
    java = java_path(metadata["javaVersion"]["majorVersion"])
    loader_jar = fabric_library(cache, {"name": f"net.fabricmc:fabric-loader:{loader}"})
    installed_api = ROOT / "mods" / f"fabric-api-{api_version}.jar"
    if version == "26.2" and valid_file(installed_api, "332da34ebb72171e603a0c538de17f4c54ea9e29"):
        api_jar = installed_api
    else:
        api_jar = fabric_library(cache, {"name": f"net.fabricmc.fabric-api:fabric-api:{api_version}"})
    with ZipFile(loader_jar) as archive:
        installation = json.loads(archive.read("fabric-installer.json"))
    libraries = installation["libraries"]
    common = tuple(fabric_library(cache, lib) for lib in libraries["common"])
    common += (loader_jar,)
    if version.startswith("1.21"):
        common += (intermediary(version, cache),)
    server_classpath = common + tuple(fabric_library(cache, lib) for lib in libraries["server"])
    result = dict(
        version=version, loader=loader, java=java, api_jar=api_jar,
        vanilla_server=game_archive(version, metadata, cache, "server"),
        server_classpath=server_classpath, metadata=metadata,
    )
    if client:
        client_libraries = libraries["client"]
        libs = common + tuple(fabric_library(cache, lib) for lib in client_libraries)
        overrides = {library_identity(lib["name"]) for lib in libraries["common"] + client_libraries}
        assets, index_name = asset_location(metadata, version, cache)
        result.update(
            client_classpath=libs + mojang_libraries(metadata, cache, overrides)
            + (game_archive(version, metadata, cache, "client"),),
            client_main=installation["mainClass"]["client"],
            assets=assets, asset_index=index_name,
        )
    return Runtime(**result)
