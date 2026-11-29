#!/usr/bin/env python3
"""Build a dedicated 26.3 test addon alongside the production mod."""

import argparse
import importlib.util
import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
PORT = HERE.parents[1] / "26.3移植"
sys.path.insert(0, str(HERE.parent))
from vanilla_roster import mob_registry

spec = importlib.util.spec_from_file_location("mob_possession_port_build", PORT / "build.py")
port_build = importlib.util.module_from_spec(spec)
spec.loader.exec_module(port_build)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, required=True, help="26.3 Mob Possession JAR to verify")
    parser.add_argument("--output", type=Path, help="Override the build path for the selected probe")
    parser.add_argument("--sessions", action="store_true", help="Build the two-client session probe")
    parser.add_argument("--java-home", type=Path, default=Path(os.environ.get(
        "JAVA_HOME", "/opt/homebrew/opt/openjdk@25",
    )))
    parser.add_argument("--gradle-home", type=Path, default=Path(os.environ.get(
        "GRADLE_USER_HOME", Path.home() / ".gradle",
    )))
    parser.add_argument("--minecraft-home", type=Path, default=HERE.parents[2] / ".minecraft")
    parser.add_argument("--cache", type=Path, default=PORT / "build/dependencies")
    parser.add_argument("--offline", action="store_true")
    config = parser.parse_args()
    if not config.jar.is_file():
        parser.error(f"Mod JAR is absent: {config.jar}")
    if config.sessions:
        probe, class_name, source_dir = "session", "SessionProbe", HERE.parent / "session-probe"
    else:
        probe, class_name, source_dir = "registry", "RegistryProbe", HERE
    destination = (config.output or source_dir / f"build/mob-possession-{probe}-probe.jar").resolve()
    destination.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix=".probe-", dir=destination.parent) as temporary:
        staging = Path(temporary)
        classes = staging / "classes"
        classes.mkdir()
        classpath = port_build.dependencies(config, staging)
        subprocess.run([
            str(config.java_home / "bin/javac"), "--release", "25", "-encoding", "UTF-8", "-proc:none",
            "-classpath", os.pathsep.join(map(str, [config.jar, *classpath])),
            "-d", str(classes), str(source_dir / (class_name + ".java")),
        ], check=True)
        files = {
            path.relative_to(classes).as_posix(): path.read_bytes()
            for path in classes.rglob("*.class")
        }
        if not config.sessions:
            mobs = mob_registry(classpath[0], config.java_home / "bin/javap")
            if len(mobs) != 90:
                raise RuntimeError(f"Unexpected vanilla 26.3 registry size: {len(mobs)}")
            files["registry-probe-mobs.txt"] = ("\n".join(mobs) + "\n").encode()
        files["fabric.mod.json"] = json.dumps({
            "schemaVersion": 1,
            "id": f"mob_possession_{probe}_probe",
            "name": f"Mob Possession Dedicated {probe.title()} Probe",
            "version": "1.0.0",
            "environment": "server",
            "entrypoints": {"server": [f"dev.mobpossession.verification.{class_name}"]},
            "depends": {
                "minecraft": "26.3", "fabricloader": ">=0.19.5", "fabric-api": "*",
                "mob_possession": "*", "java": ">=25",
            },
        }, indent=2).encode()
        result = staging / destination.name
        port_build.package(result, files)
        result.replace(destination)
    print(destination)


if __name__ == "__main__":
    main()
