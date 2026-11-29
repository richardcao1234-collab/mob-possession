#!/usr/bin/env python3
"""Run the 26.3 session probe with two real local clients and a controlled disconnect."""

from __future__ import annotations

import argparse
from contextlib import ExitStack
from datetime import datetime, timezone
import hashlib
import json
import math
from pathlib import Path
from runpy import run_path
import secrets
import subprocess
import sys
from time import monotonic
from uuid import UUID, uuid4

PROBE_DIR = Path(__file__).resolve().parent
VALIDATION_DIR = PROBE_DIR.parent
sys.path.insert(0, str(VALIDATION_DIR))

from runtime import prepare
from smoke import Rcon, game_process, input_guard, port_pair, write_server

PROBE_HELPERS = run_path(str(VALIDATION_DIR / "registry-probe/run.py"))
configure_client = PROBE_HELPERS["configure_client"]
wait_until = PROBE_HELPERS["wait_until"]
write_report = PROBE_HELPERS["write_report"]

VERSION = "26.3"
ALPHA = "SessionAlpha"
BETA = "SessionBeta"
PLAYERS = (ALPHA, BETA)


def enable_whitelist(directory):
    properties = directory / "server.properties"
    settings = dict(line.split("=", 1) for line in properties.read_text(encoding="utf-8").splitlines() if "=" in line)
    settings.update({"white-list": "true", "enforce-whitelist": "true"})
    properties.write_text("".join(f"{name}={value}\n" for name, value in settings.items()), encoding="utf-8")
    profiles = []
    for player in PLAYERS:
        name_digest = hashlib.md5(f"OfflinePlayer:{player}".encode(), usedforsecurity=False)
        profiles.append({"uuid": str(UUID(bytes=name_digest.digest(), version=3)), "name": player})
    write_report(directory / "whitelist.json", profiles)


def disconnect_alpha(process, evidence, deadline):
    evidence["alpha_disconnect_requested_at"] = datetime.now(timezone.utc).isoformat()
    process.terminate()
    try:
        process.wait(timeout=max(0.1, min(8, deadline - monotonic())))
    except subprocess.TimeoutExpired:
        process.kill()
        process.wait(timeout=3)
    evidence["alpha_exit_code"] = process.returncode


def run_probe(runtime, run_dir, jar, probe, cache, timeout, evidence):
    game_port, rcon_port = port_pair()
    password = secrets.token_hex(20)
    server_dir = run_dir / "server"
    server_dir.mkdir()
    write_server(server_dir, jar, runtime.api_jar, game_port, rcon_port, password)
    enable_whitelist(server_dir)
    (server_dir / "mods/session-probe.jar").symlink_to(probe)
    for player in PLAYERS:
        configure_client(runtime, run_dir / player)

    server_args = runtime.server_args()
    server_args.insert(1, "-Dmobpossession.sessionProbe=true")
    result_file = server_dir / "session-probe-results.json"
    disconnect_file = server_dir / "session-probe-disconnect.ready"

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
                with ExitStack() as stack:
                    clients = {}
                    for player in PLAYERS:
                        directory = run_dir / player
                        args = runtime.client_args(directory, player, game_port)
                        clients[player] = stack.enter_context(game_process(args, directory))
                    alpha, alpha_log = clients[ALPHA]
                    beta, beta_log = clients[BETA]

                    def event():
                        if result_file.is_file():
                            try:
                                return "result", json.loads(result_file.read_text(encoding="utf-8"))
                            except json.JSONDecodeError:
                                pass
                        for label, process, log in (("Server", server, server_log), (BETA, beta, beta_log)):
                            if process.poll() is not None:
                                raise RuntimeError(f"{label} exited ({process.returncode}). See {log}")
                        if "alpha_exit_code" not in evidence:
                            if alpha.poll() is not None:
                                raise RuntimeError(f"{ALPHA} exited before the disconnect request. See {alpha_log}")
                            if disconnect_file.is_file():
                                return "disconnect", None
                        return None

                    hint = f"No session probe results before the deadline. See {server_log}, {alpha_log}, and {beta_log}"
                    action, data = wait_until(deadline, hint, event)
                    if action == "disconnect":
                        disconnect_alpha(alpha, evidence, deadline)
                        _, data = wait_until(deadline, hint, event)
                    return data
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
    parser.add_argument("--probe", type=Path, default=PROBE_DIR / "build/mob-possession-session-probe.jar")
    parser.add_argument("--report", type=Path, default=VALIDATION_DIR / "26.3会话服务端实测.json")
    parser.add_argument("--cache", type=Path, default=VALIDATION_DIR / ".runtime-cache")
    parser.add_argument("--runs", type=Path, default=VALIDATION_DIR / "运行记录")
    parser.add_argument("--timeout", type=float, default=240, help="Server and client test deadline in seconds")
    args = parser.parse_args()
    if not math.isfinite(args.timeout) or args.timeout <= 0:
        parser.error("--timeout must be a positive finite number")

    run_dir = args.runs.resolve() / f"{VERSION}-session-{uuid4().hex[:8]}"
    run_dir.mkdir(parents=True)
    jar = args.jar.resolve()
    probe = args.probe.resolve()
    evidence = {
        "started_at": datetime.now(timezone.utc).isoformat(),
        "version": VERSION,
        "client_names": list(PLAYERS),
        "candidate_jar": str(jar),
        "probe_jar": str(probe),
        "run_directory": str(run_dir),
        "server_path": str(run_dir / "server"),
        "server_log": str(run_dir / "server/console.log"),
        "client_logs": {name: str(run_dir / name / "console.log") for name in PLAYERS},
    }
    print(f"Starting {VERSION} session probe: {run_dir}", flush=True)
    result = {}
    try:
        with jar.open("rb") as stream:
            evidence["candidate_sha256"] = hashlib.file_digest(stream, "sha256").hexdigest()
        if not probe.is_file():
            raise FileNotFoundError(f"Session probe was not built: {probe}")
        cache = args.cache.resolve()
        cache.mkdir(parents=True, exist_ok=True)
        runtime = prepare(VERSION, cache, loader="0.19.5")
        received = run_probe(runtime, run_dir, jar, probe, cache, args.timeout, evidence)
        if not isinstance(received, dict) or received.get("status") not in {"passed", "failed"}:
            raise ValueError("Probe did not report a pass/fail status")
        result = received
        if result["status"] == "passed" and "alpha_exit_code" not in evidence:
            raise RuntimeError("Probe reported success before the runner disconnected the real client")
        evidence["status"] = result["status"]
    except Exception as error:
        evidence["status"] = "failed"
        evidence["error"] = f"{type(error).__name__}: {error}"
    evidence["finished_at"] = datetime.now(timezone.utc).isoformat()
    report = {**result, "runner": evidence}
    write_report(run_dir / "evidence.json", report)
    write_report(args.report.resolve(), report)
    print(f"{VERSION} session probe {evidence['status']}: {args.report.resolve()}", flush=True)
    if "error" in evidence:
        print(evidence["error"], file=sys.stderr)
    return int(evidence["status"] != "passed")


if __name__ == "__main__":
    raise SystemExit(main())
