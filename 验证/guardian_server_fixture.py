#!/usr/bin/env python3
"""Run the guardian beam contract against living vanilla entities on Fabric 26.3."""

import argparse
import hashlib
import json
import os
import secrets
import subprocess
import sys
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from zipfile import ZipFile

from runtime import prepare
from smoke import port_pair, write_server


HERE = Path(__file__).resolve().parent
PORT = HERE.parent / "26.3移植"
sys.path.insert(0, str(PORT))
import build


def fixture(directory: Path, candidate: Path, java: str) -> Path:
    dependencies = build.dependencies(SimpleNamespace(
        offline=True,
        gradle_home=Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")),
        minecraft_home=HERE.parent.parent / ".minecraft",
        cache=PORT / "build/dependencies",
    ), directory)
    classes = directory / "classes"
    classes.mkdir()
    subprocess.run([
        str(Path(java).with_name("javac")), "--release", "25", "-proc:none",
        "-classpath", os.pathsep.join(map(str, [candidate, *dependencies])),
        "-d", str(classes), str(HERE / "GuardianBeamServerTest.java"),
    ], check=True)
    jar_path = directory / "guardian-beam-fixture.jar"
    with ZipFile(jar_path, "w") as jar:
        for compiled in classes.rglob("*.class"):
            jar.write(compiled, compiled.relative_to(classes).as_posix())
        jar.writestr("fabric.mod.json", json.dumps({
            "schemaVersion": 1,
            "id": "mob_possession_guardian_beam_fixture",
            "version": "1.0.0",
            "environment": "server",
            "entrypoints": {"main": ["dev.mobpossession.server.GuardianBeamServerTest"]},
            "depends": {"mob_possession": "*"},
        }))
    return jar_path


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, required=True)
    parser.add_argument("--log", type=Path, required=True)
    args = parser.parse_args()
    candidate = args.jar.resolve(strict=True)
    runtime = prepare("26.3", HERE / ".runtime-cache", client=False)
    args.log.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix="mob-possession-guardian-") as temporary:
        directory = Path(temporary)
        jar = fixture(directory, candidate, runtime.java)
        server = directory / "server"
        server.mkdir()
        write_server(server, candidate, runtime.api_jar, *port_pair(), secrets.token_hex(20))
        (server / "mods" / jar.name).symlink_to(jar)
        with args.log.open("wb") as output:
            output.write(f"Candidate SHA-256 {hashlib.sha256(candidate.read_bytes()).hexdigest()}\n".encode())
            output.flush()
            process = subprocess.run(
                runtime.server_args(), cwd=server, stdout=output, stderr=subprocess.STDOUT,
                timeout=180, check=False,
            )
    lines = args.log.read_text(errors="replace").splitlines()
    evidence = [line for line in lines if "GUARDIAN_BEAM_" in line]
    if process.returncode or not any("GUARDIAN_BEAM_TEST_PASS" in line for line in evidence):
        raise SystemExit(f"Guardian beam regression failed. See {args.log}")
    print(*evidence, sep="\n")


if __name__ == "__main__":
    main()
