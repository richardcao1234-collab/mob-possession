#!/usr/bin/env python3
"""Build Mob Possession for the official-name Minecraft 26.1 and 26.2 releases."""

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import tempfile
from pathlib import Path
from urllib.request import urlopen
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo


PROJECT = Path(__file__).resolve().parents[2]
SUPPORTED = {
    "26.1": ("26.1", "0.145.1+26.1"),
    "26.1.1": ("26.1", "0.145.4+26.1.1"),
    "26.1.2": ("26.1", "0.155.3+26.1.2"),
    "26.2": ("26.2", "0.161.0+26.2"),
}
MOJANG_MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
LOADER_VERSION = "0.19.3"
MIXIN_VERSION = "0.17.3+mixin.0.8.7"
MAVEN = "https://maven.fabricmc.net/"
JAVA_ON_THIS_MAC = Path("/opt/homebrew/opt/openjdk@25")


def fetch(url, path, sha1):
    if path.is_file() and hashlib.sha1(path.read_bytes()).hexdigest() == sha1:
        return path
    path.parent.mkdir(parents=True, exist_ok=True)
    with urlopen(url, timeout=45) as response:
        data = response.read()
    if hashlib.sha1(data).hexdigest() != sha1:
        raise ValueError(f"SHA-1 mismatch for {url}")
    path.write_bytes(data)
    return path


class Dependencies:
    def __init__(self, instance, gradle, cache):
        self.instance = instance
        self.gradle = gradle / "caches"
        self.loom = self.gradle / "fabric-loom"
        self.modules = self.gradle / "modules-2/files-2.1"
        self.cache = cache

    def metadata(self, version):
        for candidate in (
            self.instance / f"versions/{version}/{version}.json",
            self.loom / f"{version}/mojang_minecraft_info.json",
        ):
            if candidate.is_file():
                data = json.loads(candidate.read_text())
                if data.get("id") == version and "downloads" in data:
                    return data
        with urlopen(MOJANG_MANIFEST, timeout=30) as response:
            entry = next(item for item in json.load(response)["versions"] if item["id"] == version)
        path = fetch(entry["url"], self.cache / version / "minecraft.json", entry["sha1"])
        return json.loads(path.read_text())

    def client(self, version, info):
        for path in (
            self.loom / f"{version}/minecraft-merged.jar",
            self.instance / f"versions/{version}/{version}.jar",
            self.loom / f"{version}/minecraft-client.jar",
        ):
            if path.is_file():
                return path
        artifact = info["downloads"]["client"]
        return fetch(artifact["url"], self.cache / version / "minecraft-client.jar", artifact["sha1"])

    def cached_library(self, group, name, version, path):
        installed = self.instance / "libraries" / path
        if installed.is_file():
            return installed
        cache_directory = self.modules / group / name / version
        return next(iter(sorted(cache_directory.glob("*/" + Path(path).name))), None)

    def minecraft_libraries(self, info):
        for item in info["libraries"]:
            group, name, version, *classifiers = item["name"].split(":")
            if classifiers and classifiers != ["unsafe"]:
                continue
            artifact = item["downloads"]["artifact"]
            path = artifact["path"]
            cached = self.cached_library(group, name, version, path)
            yield cached or fetch(artifact["url"], self.cache / "libraries" / path, artifact["sha1"])

    def fabric_library(self, group, name, version):
        filename = f"{name}-{version}.jar"
        path = f"{group.replace('.', '/')}/{name}/{version}/{filename}"
        cached = self.cached_library(group, name, version, path)
        if cached:
            return cached
        mod = self.instance / "mods" / filename
        if name == "fabric-api" and mod.is_file():
            return mod
        url = MAVEN + path
        with urlopen(url + ".sha1", timeout=30) as response:
            sha1 = response.read().decode("ascii").strip().split()[0]
        return fetch(url, self.cache / "libraries" / path, sha1)


def pack(classes, resources, output, version, mod_version, staging):
    files = {
        path.relative_to(classes).as_posix(): path.read_bytes()
        for path in classes.rglob("*.class")
    }
    for path in sorted(resources.rglob("*")):
        if path.is_file():
            name = path.relative_to(resources).as_posix()
            files[name] = path.read_bytes()
    metadata = json.loads(files["fabric.mod.json"])
    metadata["version"] = mod_version
    metadata["depends"]["minecraft"] = version
    files["fabric.mod.json"] = (json.dumps(metadata, ensure_ascii=False, indent=2) + "\n").encode()
    manifest_path = "META-INF/MANIFEST.MF"
    if manifest_path in files:
        files[manifest_path] = re.sub(
            rb"(?m)^Fabric-Minecraft-Version: [^\r\n]*",
            f"Fabric-Minecraft-Version: {version}".encode(),
            files[manifest_path],
        )
    else:
        files[manifest_path] = b"Manifest-Version: 1.0\r\n\r\n"

    with ZipFile(staging, "w") as archive:
        for name in [manifest_path, *sorted(set(files) - {manifest_path})]:
            archive.writestr(ZipInfo(name), files[name], compress_type=ZIP_DEFLATED)
    shutil.move(staging, output)


def build(version, args, deps):
    source_version, api_version = SUPPORTED[version]
    recovered = PROJECT / "recovered" / source_version
    sources = sorted((recovered / "sources").rglob("*.java"))
    resources = recovered / "resources"
    if not sources or not (resources / "fabric.mod.json").is_file():
        raise FileNotFoundError(f"Recovered sources and resources are required in {recovered}")

    info = deps.metadata(version)
    minecraft = deps.client(version, info)
    fabric_api = deps.fabric_library("net.fabricmc.fabric-api", "fabric-api", api_version)
    loader = deps.fabric_library("net.fabricmc", "fabric-loader", LOADER_VERSION)
    mixin = deps.fabric_library("net.fabricmc", "sponge-mixin", MIXIN_VERSION)
    output = args.output_dir / f"mob-possession-{version}-{args.mod_version}.jar"
    with tempfile.TemporaryDirectory(dir=args.output_dir) as temp:
        work = Path(temp)
        api_jars = work / "api"
        api_jars.mkdir()
        with ZipFile(fabric_api) as archive:
            for name in archive.namelist():
                if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                    (api_jars / Path(name).name).write_bytes(archive.read(name))
        classpath = [minecraft, loader, mixin, *deps.minecraft_libraries(info), *sorted(api_jars.glob("*.jar"))]
        classes = work / "classes"
        classes.mkdir()
        compile_result = subprocess.run(
            [args.javac, "--release", "25", "-proc:none", "-Xlint:unchecked",
             "-classpath", os.pathsep.join(map(str, classpath)), "-d", str(classes), *map(str, sources)],
        )
        if compile_result.returncode:
            raise SystemExit(f"Java compilation failed for Minecraft {version}")
        pack(classes, resources, output, version, args.mod_version, work / output.name)
    print(f"{version}  {hashlib.sha256(output.read_bytes()).hexdigest()}  {output}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("versions", metavar="MINECRAFT", nargs="*")
    parser.add_argument("--mod-version", default="1.0.6")
    parser.add_argument("--output-dir", type=Path, default=PROJECT / "dist")
    parser.add_argument("--instance", type=Path, default=PROJECT.parent)
    parser.add_argument("--gradle-home", type=Path, default=Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle")))
    default_javac = Path(os.environ["JAVA_HOME"]) / "bin/javac" if "JAVA_HOME" in os.environ else (
        JAVA_ON_THIS_MAC / "bin/javac" if JAVA_ON_THIS_MAC.is_dir() else "javac"
    )
    parser.add_argument("--javac", default=str(default_javac))
    args = parser.parse_args()
    if any(version not in SUPPORTED for version in args.versions):
        parser.error(f"Minecraft versions supported by this builder: {', '.join(SUPPORTED)}")
    if not re.fullmatch(r"[0-9][A-Za-z0-9.+-]*", args.mod_version):
        parser.error("mod version must start with a digit and contain only letters, digits, periods, + or -")
    args.output_dir.mkdir(parents=True, exist_ok=True)
    dependencies = Dependencies(args.instance, args.gradle_home, PROJECT / ".build-cache/official")
    for version in args.versions or SUPPORTED:
        build(version, args, dependencies)


if __name__ == "__main__":
    main()
