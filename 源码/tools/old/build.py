#!/usr/bin/env python3
"""Rebuild the recovered intermediary sources for Java Edition 1.21–1.21.11."""

from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo


ROOT = Path(__file__).resolve().parents[2]
LOADER = "0.19.5"
MIXIN = "0.17.4+mixin.0.8.7"
MINECRAFT = {
    "1.21": ("1.21", "0.102.0"),
    "1.21.1": ("1.21", "0.116.17"),
    "1.21.2": ("1.21.2", "0.106.1"),
    "1.21.3": ("1.21.2", "0.114.1"),
    "1.21.4": ("1.21.4", "0.119.4"),
    "1.21.5": ("1.21.5", "0.128.2"),
    "1.21.6": ("1.21.8", "0.128.2"),
    "1.21.7": ("1.21.8", "0.129.0"),
    "1.21.8": ("1.21.8", "0.136.1"),
    "1.21.9": ("1.21.9", "0.134.1"),
    "1.21.10": ("1.21.9", "0.138.4"),
    "1.21.11": ("1.21.11", "0.141.6"),
}


def maven_artifact(cache: Path, group: str, name: str, version: str) -> Path:
    directory = cache / "modules-2/files-2.1" / group / name / version
    matches = sorted(directory.glob(f"*/{name}-{version}.jar"))
    if not matches:
        raise FileNotFoundError(f"Gradle cache needs {group}:{name}:{version}")
    return matches[0]


def minecraft_jar(cache: Path, version: str) -> Path:
    subdir = "minecraftMaven/net/minecraft/minecraft-merged-intermediary"
    pattern = f"{version}-*/minecraft-merged-intermediary-*.jar"
    for cache_name in ("fabric-loom", "essential-loom"):
        candidates = sorted((cache / cache_name / subdir).glob(pattern))
        if candidates:
            return candidates[-1]
    raise FileNotFoundError(f"Loom cache needs merged Minecraft {version} in the intermediary namespace")


def mojang_libraries(cache: Path, version: str) -> list[Path]:
    metadata = cache / "fabric-loom" / version / "mojang_minecraft_info.json"
    entries = json.loads(metadata.read_text(encoding="utf-8"))["libraries"]
    libraries = []
    for entry in entries:
        group, name, revision, *classifiers = entry["name"].split(":")
        if classifiers or "artifact" not in entry.get("downloads", {}):
            continue
        if entry.get("rules") and all("os" in rule for rule in entry["rules"]):
            continue
        libraries.append(maven_artifact(cache, group, name, revision))
    return libraries


def split_fabric_api(cache: Path, version: str, revision: str, target: Path) -> list[Path]:
    archive = maven_artifact(cache, "net.fabricmc.fabric-api", "fabric-api", f"{revision}+{version}")
    libraries = [archive]
    with ZipFile(archive) as jar:
        for name in sorted(jar.namelist()):
            if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                path = target / Path(name).name
                path.write_bytes(jar.read(name))
                libraries.append(path)
    return libraries


def javac_path(requested: Path | None) -> str:
    if requested:
        return str(requested)
    if home := os.environ.get("JAVA_HOME"):
        return str(Path(home) / "bin/javac")
    homebrew = Path("/opt/homebrew/opt/openjdk@21/bin/javac")
    if homebrew.is_file():
        return str(homebrew)
    return shutil.which("javac") or "javac"


def collect_files(tree: Path) -> dict[str, bytes]:
    return {p.relative_to(tree).as_posix(): p.read_bytes() for p in tree.rglob("*") if p.is_file()}


def resource_entries(group: str) -> dict[str, bytes]:
    resources = ROOT / "recovered" / group / "resources"
    return collect_files(resources)


def update_manifest(manifest: bytes, exact_minecraft: str) -> bytes:
    return re.sub(rb"(?m)^Fabric-Minecraft-Version: [^\r\n]*", f"Fabric-Minecraft-Version: {exact_minecraft}".encode(), manifest)


def write_jar(entries: dict[str, bytes], destination: Path) -> None:
    names = sorted(entries, key=lambda name: (name != "META-INF/MANIFEST.MF", name))
    staging = destination.with_suffix(".jar.part")
    with ZipFile(staging, "w") as jar:
        for name in names:
            info = ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
            info.external_attr = 0o100644 << 16
            jar.writestr(info, entries[name], compress_type=ZIP_DEFLATED, compresslevel=9)
    staging.replace(destination)


def build(version: str, args: argparse.Namespace) -> tuple[str, str]:
    group, fabric_api = MINECRAFT[version]
    with tempfile.TemporaryDirectory(prefix=f"mob-possession-{version}-") as staging:
        temp = Path(staging)
        output = temp / "classes"
        output.mkdir()
        classpath = [
            minecraft_jar(args.cache, version),
            maven_artifact(args.cache, "net.fabricmc", "fabric-loader", LOADER),
            maven_artifact(args.cache, "net.fabricmc", "sponge-mixin", MIXIN),
            *split_fabric_api(args.cache, version, fabric_api, temp),
            *mojang_libraries(args.cache, version),
        ]
        resources = resource_entries(group)
        sources = sorted((ROOT / "recovered" / group / "sources").rglob("*.java"))
        if not sources:
            raise FileNotFoundError(f"No Java sources for Minecraft {group}")
        command = [args.javac, "--release", "21", "-encoding", "UTF-8", "-proc:none", "-g",
                   "-classpath", os.pathsep.join(map(str, classpath)), "-d", str(output), *map(str, sources)]
        completed = subprocess.run(command, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        if completed.returncode:
            return version, completed.stdout
        classes = collect_files(output)
        entries = resources | classes
        mod_metadata = json.loads(entries["fabric.mod.json"])
        mod_metadata["version"] = args.mod_version
        mod_metadata["depends"]["minecraft"] = version
        entries["META-INF/MANIFEST.MF"] = update_manifest(entries["META-INF/MANIFEST.MF"], version)
        entries["fabric.mod.json"] = (json.dumps(mod_metadata, ensure_ascii=False, indent=2) + "\n").encode()
        filename = f"mob-possession-{version}-{args.mod_version}.jar"
        write_jar(entries, args.output / filename)
        print(f"{version}: {filename} ({len(classes)} Java classes)", flush=True)
        return version, ""


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("versions", nargs="*", metavar="MC_VERSION", help="Minecraft release(s); defaults to all 12")
    parser.add_argument("--mod-version", default="1.0.6", help="Version written to the output filename and Fabric metadata")
    parser.add_argument("--cache", type=Path, default=Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / "caches")
    parser.add_argument("--javac", type=Path, help="Java 21 or newer javac executable")
    parser.add_argument("--output", type=Path, default=ROOT / "dist")
    parser.add_argument("--jobs", type=int, default=3)
    args = parser.parse_args()
    if args.jobs < 1:
        parser.error("--jobs must be positive")
    if not re.fullmatch(r"[0-9A-Za-z][0-9A-Za-z.+-]*", args.mod_version):
        parser.error("--mod-version must be a Fabric version string without path separators")
    versions = tuple(dict.fromkeys(args.versions or MINECRAFT))
    if unknown := set(versions) - set(MINECRAFT):
        parser.error(f"unsupported Minecraft version(s): {', '.join(sorted(unknown))}")
    args.javac = javac_path(args.javac)
    args.output.mkdir(parents=True, exist_ok=True)
    with ThreadPoolExecutor(max_workers=args.jobs) as workers:
        results = list(workers.map(lambda version: build(version, args), versions))
    failed = False
    for version, error in results:
        if error:
            failed = True
            print(f"Minecraft {version} failed to compile:\n{error}", file=sys.stderr)
    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
