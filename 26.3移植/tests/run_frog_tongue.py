#!/usr/bin/env python3
"""Run the frog tongue regression on an isolated 26.3 Fabric dedicated server."""

import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from zipfile import ZIP_DEFLATED, ZipFile

PORT = Path(__file__).resolve().parents[1]
VERIFICATION = PORT.parent / "验证"
WORKSPACE = PORT.parent.parent
sys.path[:0] = [str(PORT), str(VERIFICATION)]

import build
from runtime import prepare
from smoke import port_pair, write_server


def build_fixture(directory, candidate, java, name, entrypoint):
    dependencies = build.dependencies(SimpleNamespace(
        offline=True,
        gradle_home=Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")),
        minecraft_home=WORKSPACE / ".minecraft",
        cache=PORT / "build/dependencies",
    ), directory)
    classes = directory / "classes"
    classes.mkdir()
    classpath = os.pathsep.join(map(str, [candidate, *dependencies]))
    javac = "javac.exe" if os.name == "nt" else "javac"
    subprocess.run([
        str(Path(java).with_name(javac)), "--release", "25", "-proc:none",
        "-classpath", classpath, "-d", str(classes), str(PORT / "tests" / f"{entrypoint}.java"),
    ], check=True)
    fixture = directory / f"{name}-fixture.jar"
    with ZipFile(fixture, "w", compression=ZIP_DEFLATED) as archive:
        for compiled in classes.rglob("*.class"):
            archive.write(compiled, compiled.relative_to(classes).as_posix())
        archive.writestr("fabric.mod.json", json.dumps({
            "schemaVersion": 1, "id": f"mob_possession_{name.replace('-', '_')}_fixture", "version": "1.0.0",
            "environment": "server", "entrypoints": {
                "main": [f"dev.mobpossession.server.{entrypoint}"]
            }, "depends": {"mob_possession": "1.0.6"},
        }))
    return fixture


def run_fixture(name, entrypoint, pass_marker, description):
    parser = argparse.ArgumentParser(description=description)
    parser.add_argument("--jar", type=Path, default=PORT / "build/mob-possession-26.3-1.0.6.jar")
    parser.add_argument("--log", type=Path, default=PORT / "build" / f"{name}-test.log")
    args = parser.parse_args()
    candidate = args.jar.resolve(strict=True)
    args.log.parent.mkdir(parents=True, exist_ok=True)

    runtime = prepare("26.3", VERIFICATION / ".runtime-cache", client=False)
    with TemporaryDirectory(prefix=f"mob-possession-{name}-") as working:
        directory = Path(working)
        fixture = build_fixture(directory, candidate, runtime.java, name, entrypoint)
        server = directory / "server"
        server.mkdir()
        write_server(server, candidate, runtime.api_jar, *port_pair(), f"{name}-test-loopback")
        (server / "mods" / fixture.name).symlink_to(fixture)
        with args.log.open("wb") as output:
            output.write(f"Candidate SHA-256 {build.digest(candidate, 'sha256')}\n".encode("ascii"))
            output.flush()
            result = subprocess.run(
                runtime.server_args(), cwd=server, stdout=output,
                stderr=subprocess.STDOUT, timeout=180, check=False,
            )

    if result.returncode != 0 or pass_marker not in args.log.read_text(errors="replace"):
        raise SystemExit(f"{name} fixture failed. See {args.log}")
    print(f"{name} fixture passed. See {args.log}")


if __name__ == "__main__":
    run_fixture("frog-tongue", "FrogTongueServerTest", "FROG_TONGUE_TEST_PASS", __doc__)
