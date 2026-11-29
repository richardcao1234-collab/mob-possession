#!/usr/bin/env python3
"""Run the Minecraft 26.3 roster probe with a dedicated server and a real local client."""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import secrets
import subprocess
import sys
from tempfile import NamedTemporaryFile
from time import monotonic, sleep
from uuid import UUID, uuid4
from zipfile import ZipFile

PROBE_DIR = Path(__file__).resolve().parent
VALIDATION_DIR = PROBE_DIR.parent
sys.path.insert(0, str(VALIDATION_DIR))

from runtime import prepare
from smoke import Rcon, game_process, input_guard, port_pair, write_mods, write_server

VERSION = "26.3"
PLAYER = "RosterVerifier"
RESULT_FILE = "registry-probe-results.json"


def write_report(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    pending = None
    try:
        with NamedTemporaryFile(mode="w", encoding="utf-8", dir=path.parent,
                                prefix=f".{path.name}.", delete=False) as stream:
            pending = Path(stream.name)
            json.dump(data, stream, indent=2, ensure_ascii=False)
            stream.write("\n")
        pending.replace(path)
    finally:
        if pending is not None:
            pending.unlink(missing_ok=True)


def wait_until(deadline, description, check):
    while monotonic() < deadline:
        result = check()
        if result is not None:
            return result
        sleep(0.2)
    raise TimeoutError(description)


def configure_client(runtime, directory):
    directory.mkdir()
    write_mods(directory, None, runtime.api_jar)
    with ZipFile(runtime.client_classpath[-1]) as vanilla:
        world_version = json.loads(vanilla.read("version.json"))["world_version"]
    (directory / "options.txt").write_text(
        f"version:{world_version}\nonboardAccessibility:false\n"
        "pauseOnLostFocus:false\nskipMultiplayerWarning:true\n"
        "renderDistance:4\nsimulationDistance:5\nfpsLimit:40\nfullscreen:false\n",
        encoding="utf-8",
    )


def run_probe(runtime, run_dir, jar, probe, cache, timeout):
    game_port, rcon_port = port_pair()
    password = secrets.token_hex(20)
    server_dir = run_dir / "server"
    server_dir.mkdir()
    write_server(server_dir, jar, runtime.api_jar, game_port, rcon_port, password)
    offline_uuid = UUID(bytes=hashlib.md5(f"OfflinePlayer:{PLAYER}".encode(), usedforsecurity=False).digest(),
                        version=3)
    (server_dir / "whitelist.json").write_text(
        json.dumps([{"uuid": str(offline_uuid), "name": PLAYER}]) + "\n",
        encoding="utf-8",
    )
    (server_dir / "mods" / "registry-probe.jar").symlink_to(probe)
    client_dir = run_dir / PLAYER
    configure_client(runtime, client_dir)
    server_args = runtime.server_args()
    server_args.insert(1, "-Dmobpossession.registryProbe=true")

    with input_guard(cache):
        deadline = monotonic() + timeout
        with game_process(server_args, server_dir) as (server, server_log):
            def open_rcon():
                if server.poll() is not None:
                    raise RuntimeError(f"Server exited ({server.returncode}). See {server_log}")
                try:
                    return Rcon(rcon_port, password)
                except OSError:
                    return None

            command = wait_until(deadline, f"Server never opened loopback RCON. See {server_log}", open_rcon)
            try:
                client_args = runtime.client_args(client_dir, PLAYER, game_port)
                with game_process(client_args, client_dir) as (client, client_log):
                    result_file = server_dir / RESULT_FILE

                    def completed_probe():
                        if result_file.is_file():
                            try:
                                return json.loads(result_file.read_text(encoding="utf-8"))
                            except json.JSONDecodeError:
                                pass
                        if server.poll() is not None:
                            raise RuntimeError(f"Server exited ({server.returncode}). See {server_log}")
                        if client.poll() is not None:
                            raise RuntimeError(f"Client exited ({client.returncode}). See {client_log}")
                        return None

                    return wait_until(
                        deadline,
                        f"No probe results before the deadline. See {server_log} and {client_log}",
                        completed_probe,
                    )
            finally:
                if server.poll() is None:
                    try:
                        command("stop")
                        server.wait(timeout=12)
                    except (OSError, subprocess.TimeoutExpired):
                        pass
                command.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, required=True, help="26.3 Mob Possession JAR under test")
    parser.add_argument("--probe", type=Path, default=PROBE_DIR / "build/mob-possession-registry-probe.jar")
    parser.add_argument("--report", type=Path, default=VALIDATION_DIR / "26.3注册表实测.json")
    parser.add_argument("--cache", type=Path, default=VALIDATION_DIR / ".runtime-cache")
    parser.add_argument("--runs", type=Path, default=VALIDATION_DIR / "运行记录")
    parser.add_argument("--timeout", type=float, default=240, help="Server and client test deadline in seconds")
    args = parser.parse_args()
    if not args.timeout > 0:
        parser.error("--timeout must be positive")

    run_dir = args.runs.resolve() / f"{VERSION}-registry-{uuid4().hex[:8]}"
    run_dir.mkdir(parents=True)
    jar = args.jar.resolve()
    probe = args.probe.resolve()
    evidence = {
        "started_at": datetime.now(timezone.utc).isoformat(),
        "version": VERSION,
        "client_name": PLAYER,
        "candidate_jar": str(jar),
        "probe_jar": str(probe),
        "run_directory": str(run_dir),
        "server_path": str(run_dir / "server"),
        "server_log": str(run_dir / "server/console.log"),
        "client_log": str(run_dir / PLAYER / "console.log"),
    }
    print(f"Starting {VERSION} registry probe: {run_dir}", flush=True)
    result = {}
    try:
        with jar.open("rb") as stream:
            evidence["candidate_sha256"] = hashlib.file_digest(stream, "sha256").hexdigest()
        if not probe.is_file():
            raise FileNotFoundError(f"Registry probe was not built: {probe}")
        cache = args.cache.resolve()
        cache.mkdir(parents=True, exist_ok=True)
        runtime = prepare(VERSION, cache, loader="0.19.5")
        received = run_probe(runtime, run_dir, jar, probe, cache, args.timeout)
        if not isinstance(received, dict):
            raise ValueError("Probe output is not a JSON object")
        result = received
        if result.get("status") not in {"passed", "failed"}:
            raise ValueError("Probe did not report a pass/fail status")
        evidence["status"] = result["status"]
    except Exception as error:
        evidence["status"] = "failed"
        evidence["error"] = f"{type(error).__name__}: {error}"
    evidence["finished_at"] = datetime.now(timezone.utc).isoformat()
    report = {**result, "runner": evidence}
    write_report(run_dir / "evidence.json", report)
    write_report(args.report.resolve(), report)
    print(f"26.3 registry probe {evidence['status']}: {args.report.resolve()}", flush=True)
    if "error" in evidence:
        print(evidence["error"], file=sys.stderr)
    return int(evidence["status"] != "passed")


if __name__ == "__main__":
    raise SystemExit(main())
