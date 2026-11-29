#!/usr/bin/env python3
"""Recover editable, version-scoped Java from the published Mob Possession 1.0.5 JARs."""

from argparse import ArgumentParser
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from zipfile import ZipFile
import hashlib
import json
import os
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = "1.0.5"
RELEASE = f"https://github.com/richardcao1234-collab/mob-possession/releases/download/v{VERSION}"
SHA256 = {
    "1.21": "3cabd53666a2f616ab5dc566c64a9b4e3b089c5d1147232e3871bc8235d424b6",
    "1.21.2": "98a66544dc95401f44afb5a3621f71fc132904a5e25948ef14032ddf38a2387c",
    "1.21.4": "7f899dfea9e7cde7f6138043950aeddf465e0f5f9d5436e34a7b4a205fe0dc3e",
    "1.21.5": "06f7dafc18c7b2ec47179a74bf8b53440e7c74878d98a27ba3b2faf37083710e",
    "1.21.8": "742765ed6581e98739308e1dcddd7ba87bf7d8cf26e05e88a32d368737df5d4a",
    "1.21.9": "6925287b21f8c6de4a7b4ca752127c9537ebeecbb364f58317841c77b43201ae",
    "1.21.11": "50d86a1b673a01fc973d340b0180c24f9da892ad1abcd3776f381b5a9f91fff8",
    "26.1": "8a1d7aed0fd673941fdf52d6f53c6808a67bb814cb6a431dbef31d7e10e46119",
    "26.2": "9ed8515dccaa092d65ec7c5addd8de8dbf62090cce44ac96140a521fd9efa4f1",
}


def sha256(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def fetch(version, home):
    filename = f"mob-possession-{version}-{VERSION}.jar"
    path = ROOT / "baseline" / filename
    path.parent.mkdir(parents=True, exist_ok=True)
    digest = SHA256[version]
    if path.exists():
        if sha256(path) != digest:
            raise ValueError(f"Baseline checksum mismatch: {path}")
        return path

    installed = home / "mods" / filename
    with tempfile.NamedTemporaryFile(dir=path.parent, suffix=".download") as download:
        if installed.is_file() and sha256(installed) == digest:
            candidate = installed
        else:
            candidate = Path(download.name)
            subprocess.run(
                ["curl", "--fail", "--location", "--silent", "--show-error", "--retry", "2",
                 "--connect-timeout", "10", "--max-time", "25", "--output", str(candidate),
                 f"{RELEASE}/{filename}"],
                check=True,
            )
        if sha256(candidate) != digest:
            raise ValueError(f"Release checksum mismatch: {filename}")
        partial = path.with_suffix(".part")
        shutil.copyfile(candidate, partial)
        partial.replace(path)
    return path


def recover(version, java, vineflower, home):
    jar = fetch(version, home)
    out = ROOT / "recovered" / version
    if out.is_dir():
        print(f"Preserved recovered source for {version}", flush=True)
        return None
    out.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=out.parent) as work:
        work = Path(work) / "candidate"
        work.mkdir()
        sources = work / "sources"
        resources = work / "resources"
        sources.mkdir()
        resources.mkdir()
        subprocess.run(
            [java, "-Xmx512m", "-jar", str(vineflower), "--folder", "--silent",
             "--only=dev/mobpossession", str(jar), str(sources)],
            check=True,
        )
        files = list(sources.rglob("*.java"))
        if not files or not (sources / "dev/mobpossession/MobPossession.java").exists():
            raise RuntimeError(f"Could not recover mod entry point from {jar}")
        for generated in sources.rglob("*"):
            if generated.is_file() and generated.suffix != ".java":
                generated.unlink()
        for directory in sorted(sources.rglob("*"), reverse=True):
            if directory.is_dir() and not any(directory.iterdir()):
                directory.rmdir()
        with ZipFile(jar) as archive:
            metadata = json.loads(archive.read("fabric.mod.json"))
            for member in archive.infolist():
                if not member.is_dir() and not member.filename.endswith(".class"):
                    archive.extract(member, resources)
        info = {
            "original": jar.name,
            "release_url": f"{RELEASE}/{jar.name}",
            "sha256": SHA256[version],
            "minecraft_predicate": metadata["depends"]["minecraft"],
            "java_predicate": metadata["depends"]["java"],
            "loader_predicate": metadata["depends"]["fabricloader"],
            "source_file_count": len(files),
            "decompiler": "Vineflower 1.12.0",
        }
        (work / "baseline.json").write_text(json.dumps(info, indent=2) + "\n", encoding="utf-8")
        work.replace(out)
        print(f"Recovered {version}: {len(files)} Java files", flush=True)
    return info


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("versions", nargs="*", metavar="MINECRAFT")
    parser.add_argument("--java", default=os.environ.get("JAVA_25", "java"))
    parser.add_argument("--vineflower", type=Path, help="Path to vineflower-1.12.0.jar")
    args = parser.parse_args()
    unknown = set(args.versions) - set(SHA256)
    if unknown:
        parser.error(f"Unsupported upstream build keys: {', '.join(sorted(unknown))}")
    vineflower = args.vineflower or next(
        (Path.home() / ".gradle/caches/modules-2/files-2.1/org.vineflower/vineflower/1.12.0").glob(
            "*/vineflower-1.12.0.jar"
        ), None
    )
    if vineflower is None or not vineflower.is_file():
        parser.error("Use --vineflower with the Vineflower 1.12.0 JAR")
    with ThreadPoolExecutor(max_workers=4) as pool:
        for version, info in zip(args.versions or SHA256, pool.map(
            lambda key: recover(key, args.java, vineflower, ROOT.parent), args.versions or SHA256
        )):
            if info is None and not (ROOT / "recovered" / version / "baseline.json").is_file():
                raise RuntimeError(f"Existing tree for {version} has no baseline provenance")


if __name__ == "__main__":
    main()
