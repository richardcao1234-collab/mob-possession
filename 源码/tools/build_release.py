#!/usr/bin/env python3
"""Build and verify the complete Mob Possession Fabric release matrix."""

from argparse import ArgumentParser
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from zipfile import ZipFile
import hashlib
import json
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
TOOLS = ROOT / "tools"
VERSION = "1.0.6"
OLDER = ("1.21", *(f"1.21.{patch}" for patch in range(1, 12)))
OFFICIAL = ("26.1", "26.1.1", "26.1.2", "26.2")
LATEST = "26.3"
MINECRAFT_VERSIONS = (*OLDER, *OFFICIAL, LATEST)


def archive_name(minecraft):
    return f"mob-possession-{minecraft}-{VERSION}.jar"


def build_commands(versions, output):
    for group, script, option in (
        (OLDER, TOOLS / "old/build.py", "--output"),
        (OFFICIAL, TOOLS / "official/build.py", "--output-dir"),
    ):
        selected = [minecraft for minecraft in versions if minecraft in group]
        if selected:
            yield [sys.executable, str(script), option, str(output), *selected]
    if LATEST in versions:
        yield [sys.executable, str(ROOT.parent / "26.3移植/build.py"), "--output",
               str(output / archive_name(LATEST))]


def verify(output, minecraft):
    artifact = output / archive_name(minecraft)
    java = 21 if minecraft in OLDER else 25
    with ZipFile(artifact) as archive:
        broken = archive.testzip()
        if broken:
            raise ValueError(f"{artifact.name}: invalid member {broken}")
        mod = json.loads(archive.read("fabric.mod.json"))
        if (mod["id"], mod["version"], mod["depends"]["minecraft"], mod["depends"]["java"]) != (
            "mob_possession", VERSION, minecraft, f">={java}"
        ):
            raise ValueError(f"{artifact.name}: mismatched version or runtime metadata")
        if "fabric-api" not in mod["depends"] or "fabricloader" not in mod["depends"]:
            raise ValueError(f"{artifact.name}: incomplete Fabric dependencies")
        for key in ("main", "client"):
            for entrypoint in mod["entrypoints"][key]:
                archive.getinfo(entrypoint.replace(".", "/") + ".class")
        for mixin in mod["mixins"]:
            config = json.loads(archive.read(mixin))
            for key in ("mixins", "client", "server"):
                for mixin_name in config.get(key, []):
                    path = config["package"].replace(".", "/") + "/" + mixin_name + ".class"
                    archive.getinfo(path)
        for classfile in (name for name in archive.namelist() if name.endswith(".class")):
            with archive.open(classfile) as contents:
                header = contents.read(8)
            if header[:4] != bytes.fromhex("cafebabe") or int.from_bytes(header[6:8], "big") != java + 44:
                raise ValueError(f"{artifact.name}: unexpected Java class version for {classfile}")
    return f"{hashlib.sha256(artifact.read_bytes()).hexdigest()}  {artifact.name}"


def run(command):
    subprocess.run(command, check=True)


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("versions", nargs="*", metavar="MINECRAFT")
    parser.add_argument("--output-dir", type=Path, default=ROOT / "dist")
    parser.add_argument("--verify-only", action="store_true")
    args = parser.parse_args()
    versions = tuple(dict.fromkeys(args.versions or MINECRAFT_VERSIONS))
    unknown = set(versions) - set(MINECRAFT_VERSIONS)
    if unknown:
        parser.error(f"Unsupported stable releases: {', '.join(sorted(unknown))}")
    output = args.output_dir.resolve()

    if not args.verify_only:
        output.mkdir(parents=True, exist_ok=True)
        with ThreadPoolExecutor(max_workers=3) as pool:
            list(pool.map(run, build_commands(versions, output)))

    sums = [verify(output, minecraft) for minecraft in versions]
    print("\n".join(sums))
    if versions == MINECRAFT_VERSIONS:
        temporary = output / "SHA256SUMS.tmp"
        temporary.write_text("\n".join(sums) + "\n", encoding="utf-8")
        temporary.replace(output / "SHA256SUMS")


if __name__ == "__main__":
    main()
