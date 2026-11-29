#!/usr/bin/env python3
"""Build the 26.3 Fabric mod against the official, unobfuscated game."""

import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import shutil
import subprocess
from tempfile import NamedTemporaryFile, TemporaryDirectory
from urllib.request import Request, urlopen
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo


PROJECT = Path(__file__).resolve().parent
HOME = Path.home()
VERSION = "26.3"
VERSION_METADATA_SHA1 = "daeed026145a189ff7234dcd8ed5b916dc18fa9b"
LOOM_METADATA_SHA1 = "11f1aefe473eefba0af62e3286c33b692807b2eb"
VERSION_METADATA_URL = (
    "https://piston-meta.mojang.com/v1/packages/"
    f"{VERSION_METADATA_SHA1}/{VERSION}.json"
)
MAVEN = "https://maven.fabricmc.net"
FABRIC_ARTIFACTS = [
    ("net.fabricmc", "fabric-loader", "0.19.5", "ff9e65cffca4a67f31523e1807fe0855940fcbfa"),
    ("net.fabricmc", "sponge-mixin", "0.17.4+mixin.0.8.7", "5f66cc9f59b8efaa942155a3d5a30599bf6640dd"),
    ("net.fabricmc.fabric-api", "fabric-api", "0.163.0+26.3", "65ada8c72b61ffb256e956baf53df28155daa479"),
]


def digest(path, algorithm="sha1"):
    checksum = hashlib.new(algorithm)
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            checksum.update(block)
    return checksum.hexdigest()


def find_or_download(config, relative_path, candidates, url, sha1, alternate_sha1=None):
    cached = config.cache / relative_path
    acceptable_hashes = {sha1, alternate_sha1}
    for path in [*candidates, cached]:
        if path.is_file() and digest(path) in acceptable_hashes:
            return path
    if config.offline:
        raise RuntimeError(f"Missing verified build dependency: {relative_path}")
    cached.parent.mkdir(parents=True, exist_ok=True)
    request = Request(url, headers={"User-Agent": "MobPossessionBuild/1.0"})
    print(f"Downloading {url}", flush=True)
    with NamedTemporaryFile(dir=cached.parent, delete=False) as file:
        pending = Path(file.name)
        try:
            with urlopen(request, timeout=45) as response:
                shutil.copyfileobj(response, file)
            file.close()
            if digest(pending) != sha1:
                raise RuntimeError(f"Checksum mismatch for {url}")
            pending.replace(cached)
        finally:
            pending.unlink(missing_ok=True)
    return cached


def maven_jar(config, group, artifact, version, sha1):
    filename = f"{artifact}-{version}.jar"
    path = Path(*group.split(".")) / artifact / version / filename
    root = config.gradle_home / "caches/modules-2/files-2.1" / group / artifact / version
    candidates = [*root.glob(f"*/{filename}"), config.minecraft_home / "libraries" / path]
    return find_or_download(config, Path("libraries") / path, candidates, f"{MAVEN}/{path.as_posix()}", sha1)


def dependencies(config, staging):
    loom = config.gradle_home / "caches/fabric-loom" / VERSION
    metadata = find_or_download(
        config, Path(f"versions/{VERSION}/{VERSION}.json"), [loom / "mojang_minecraft_info.json"],
        VERSION_METADATA_URL, VERSION_METADATA_SHA1, LOOM_METADATA_SHA1,
    )
    version = json.loads(metadata.read_bytes())
    game = version["downloads"]["client"]
    game_candidates = [
        loom / "minecraft-client.jar",
        config.minecraft_home / f"versions/{VERSION}/{VERSION}.jar",
        config.minecraft_home / f"versions/{VERSION}-Fabric/{VERSION}-Fabric.jar",
    ]
    client = find_or_download(
        config, Path(f"versions/{VERSION}/client.jar"), game_candidates, game["url"], game["sha1"],
    )
    classpath = [client]
    for library in version["libraries"]:
        coordinate = library["name"].split(":")
        if len(coordinate) > 3:
            continue
        artifact = library["downloads"]["artifact"]
        path = Path("libraries") / artifact["path"]
        gradle_group = config.gradle_home / "caches/modules-2/files-2.1" / Path(*coordinate)
        candidates = [config.minecraft_home / path, *gradle_group.glob(f"*/{path.name}")]
        classpath.append(find_or_download(config, path, candidates, artifact["url"], artifact["sha1"]))
    loader, mixin, fabric_api = [maven_jar(config, *artifact) for artifact in FABRIC_ARTIFACTS]
    classpath.extend([loader, mixin])
    with ZipFile(fabric_api) as jar:
        for module in json.loads(jar.read("fabric.mod.json"))["jars"]:
            embedded = module["file"]
            path = staging / PurePosixPath(embedded).name
            path.write_bytes(jar.read(embedded))
            classpath.append(path)
    return classpath


def package(destination, files):
    with ZipFile(destination, "w") as jar:
        for name, data in sorted(files.items()):
            info = ZipInfo(name, (2000, 1, 1, 0, 0, 0))
            info.compress_type = ZIP_DEFLATED
            info.external_attr = 0o100644 << 16
            jar.writestr(info, data, compresslevel=9)


def parse_args():
    default_java = Path("/opt/homebrew/opt/openjdk@25")
    configured_java = os.environ.get("JAVA_HOME")
    if configured_java:
        default_java = Path(configured_java).expanduser()
    elif not (default_java / "bin/javac").is_file():
        executable = shutil.which("javac")
        default_java = Path(executable).resolve().parent.parent if executable else default_java
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", type=Path, default=default_java)
    parser.add_argument("--gradle-home", type=Path, default=Path(os.environ.get("GRADLE_USER_HOME", HOME / ".gradle")))
    parser.add_argument("--minecraft-home", type=Path, default=PROJECT.parent.parent / ".minecraft")
    parser.add_argument("--cache", type=Path, default=PROJECT / "build/dependencies")
    parser.add_argument("--output", type=Path, help="Built JAR path (defaults to build/ and the mod version)")
    parser.add_argument("--offline", action="store_true", help="Reuse verified cached artifacts only")
    return parser.parse_args()


def main():
    config = parse_args()
    java_sources = sorted((PROJECT / "src/main/java").rglob("*.java"))
    resource_root = PROJECT / "src/main/resources"
    metadata = json.loads((resource_root / "fabric.mod.json").read_bytes())
    resource_files = {
        path.relative_to(resource_root).as_posix(): path.read_bytes()
        for path in resource_root.rglob("*") if path.is_file() and not path.name.startswith(".")
    }
    if not java_sources:
        raise RuntimeError("No Java sources in src/main/java")
    destination = config.output or PROJECT / f"build/mob-possession-{VERSION}-{metadata['version']}.jar"
    destination.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix=".mob-possession-", dir=destination.parent) as working:
        staging = Path(working)
        classes = staging / "classes"
        classes.mkdir()
        classpath = dependencies(config, staging)
        javac = "javac.exe" if os.name == "nt" else "javac"
        subprocess.run([
            str(config.java_home / "bin" / javac), "--release", "25", "-encoding", "UTF-8",
            "-proc:none", "-classpath", os.pathsep.join(map(str, classpath)),
            "-d", str(classes), *map(str, java_sources),
        ], check=True)
        files = {
            path.relative_to(classes).as_posix(): path.read_bytes()
            for path in classes.rglob("*.class")
        }
        files.update(resource_files)
        files["META-INF/MANIFEST.MF"] = (
            "Manifest-Version: 1.0\r\n"
            "Fabric-Mapping-Namespace: official\r\n"
            f"Fabric-Minecraft-Version: {VERSION}\r\n"
            "Fabric-Loader-Version: 0.19.5\r\n\r\n"
        ).encode("ascii")
        result = staging / destination.name
        package(result, files)
        result.replace(destination)
    print(f"{digest(destination, 'sha256')}  {destination.resolve()}")


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        raise SystemExit(str(error)) from None
