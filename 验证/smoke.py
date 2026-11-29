#!/usr/bin/env python3
"""End-to-end, loopback-only Fabric client/server verification for Mob Possession."""

from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor, as_completed
from contextlib import contextmanager, ExitStack, nullcontext
from dataclasses import dataclass
from datetime import datetime, timezone
import hashlib
import json
import fcntl
from pathlib import Path
import re
import secrets
from shutil import copyfile
import socket
import struct
import subprocess
from tempfile import TemporaryDirectory
from time import monotonic, sleep
from typing import Callable
from uuid import uuid4
from zipfile import ZIP_DEFLATED, ZipFile

from runtime import prepare

HERE = Path(__file__).resolve().parent
INSTALL = HERE.parent
VERSIONS = (
    "1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7",
    "1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1", "26.1.1", "26.1.2", "26.2", "26.3",
)
PUBLISHED_GROUP = {
    "1.21.1": "1.21", "1.21.3": "1.21.2", "1.21.6": "1.21.8", "1.21.7": "1.21.8",
    "1.21.10": "1.21.9", "26.1.1": "26.1", "26.1.2": "26.1",
}

class Rcon:
    def __init__(self, port: int, password: str):
        self.sock = socket.create_connection(("127.0.0.1", port), timeout=25)
        self.trace = None
        try:
            self.send(1, 3, password)
            request, kind, _ = self.receive()
            if kind == 0:
                request, _, _ = self.receive()
            if request != 1:
                raise RuntimeError("Local Minecraft RCON authentication failed")
        except Exception:
            self.close()
            raise

    def close(self) -> None:
        self.sock.close()

    def send(self, request: int, kind: int, message: str) -> None:
        payload = struct.pack("<ii", request, kind) + message.encode() + b"\0\0"
        self.sock.sendall(struct.pack("<i", len(payload)) + payload)

    def read(self, count: int) -> bytes:
        data = bytearray()
        while len(data) < count:
            piece = self.sock.recv(count - len(data))
            if not piece:
                raise ConnectionError("Local Minecraft RCON closed")
            data.extend(piece)
        return bytes(data)

    def receive(self) -> tuple[int, int, str]:
        size = struct.unpack("<i", self.read(4))[0]
        if not 10 <= size <= 1_048_576:
            raise ValueError(f"Invalid RCON packet length: {size}")
        data = self.read(size)
        request, kind = struct.unpack_from("<ii", data)
        return request, kind, data[8:-2].decode()

    def __call__(self, command: str) -> str:
        self.send(2, 2, command)
        request, _, value = self.receive()
        if request != 2:
            raise RuntimeError("Unexpected local Minecraft RCON reply")
        if self.trace:
            with self.trace.open("a") as stream:
                stream.write(json.dumps({"command": command, "reply": value}, ensure_ascii=False) + "\n")
        return value

def poll(check: Callable, explanation: str, *, seconds: float = 12):
    deadline = monotonic() + seconds
    while monotonic() < deadline:
        value = check()
        if value:
            return value
        sleep(0.15)
    raise AssertionError(explanation)

def port_pair() -> tuple[int, int]:
    with socket.socket() as game, socket.socket() as rcon:
        game.bind(("127.0.0.1", 0))
        rcon.bind(("127.0.0.1", 0))
        return game.getsockname()[1], rcon.getsockname()[1]

@contextmanager
def game_process(args: list[str], directory: Path):
    log = directory / "console.log"
    limited_args = [args[0], "-XX:ActiveProcessorCount=2", *args[1:]]
    with log.open("wb") as output:
        process = subprocess.Popen(limited_args, cwd=directory, stdout=output, stderr=subprocess.STDOUT)
        try:
            yield process, log
        finally:
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=8)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait()

def wait_server(port: int, password: str, process: subprocess.Popen, log: Path) -> Rcon:
    def attempt():
        if process.poll() is not None:
            raise RuntimeError(f"Server exited ({process.returncode}). See {log}")
        try:
            return Rcon(port, password)
        except OSError:
            return None
    return poll(attempt, f"Server never opened loopback RCON. See {log}", seconds=180)

def write_server(directory: Path, jar: Path | None, api: Path, game_port: int, rcon_port: int, password: str) -> None:
    if not (INSTALL.parent / ".map-build-26.3/eula.txt").is_file():
        raise RuntimeError("The existing local test-server EULA file was not found")
    copyfile(INSTALL.parent / ".map-build-26.3/eula.txt", directory / "eula.txt")
    props = {
        "server-ip": "127.0.0.1", "server-port": game_port, "enable-rcon": "true",
        "rcon.port": rcon_port, "rcon.password": password, "broadcast-rcon-to-ops": "false",
        "online-mode": "false", "white-list": "false", "enforce-whitelist": "false",
        "enforce-secure-profile": "false", "enable-query": "false",
        "max-players": 4, "view-distance": 4, "simulation-distance": 4, "spawn-protection": 0,
        "level-seed": 431062, "level-type": "minecraft:flat", "generate-structures": "false",
        "sync-chunk-writes": "false", "allow-flight": "true", "pause-when-empty-seconds": -1,
    }
    (directory / "server.properties").write_text("".join(f"{key}={value}\n" for key, value in props.items()))
    write_mods(directory, jar, api)

def write_mods(directory: Path, jar: Path | None, api: Path) -> None:
    mods = directory / "mods"
    mods.mkdir(exist_ok=True)
    mods.joinpath(api.name).symlink_to(api.resolve())
    if jar:
        mods.joinpath(jar.name).symlink_to(jar.resolve())

def native_helper(cache: Path) -> Path:
    cache.mkdir(parents=True, exist_ok=True)
    executable = cache / "native-input"
    source = HERE / "NativeInput.swift"
    if not executable.exists() or executable.stat().st_mtime < source.stat().st_mtime:
        build = executable.with_name(f".native-input-{uuid4().hex}")
        subprocess.run(["swiftc", "-O", str(source), "-o", str(build)], check=True)
        build.replace(executable)
    return executable

def bridge_jar(runtime, cache: Path) -> Path:
    cache.mkdir(parents=True, exist_ok=True)
    source = HERE / "ClientInputBridge.java"
    digest = hashlib.sha256(source.read_bytes()).hexdigest()[:12]
    jar = cache / f"client-input-bridge-{digest}.jar"
    if jar.is_file():
        return jar
    loader = next(p for p in runtime.client_classpath if p.name == f"fabric-loader-{runtime.loader}.jar")
    with TemporaryDirectory(dir=cache) as temp:
        folder = Path(temp)
        javac = Path(runtime.java).with_name("javac")
        subprocess.run([
            str(javac), "-J-XX:ActiveProcessorCount=2", "--release", "21", "-classpath", str(loader),
            "-d", str(folder), str(source),
        ], check=True)
        candidate = folder / jar.name
        with ZipFile(candidate, "w", compression=ZIP_DEFLATED) as output:
            output.writestr("fabric.mod.json", json.dumps({
                "schemaVersion": 1, "id": "mob_possession_verification_input", "version": "1.0",
                "name": "Isolated Mob Possession verification input", "environment": "client",
                "entrypoints": {"client": ["verification.mobpossession.ClientInputBridge"]},
                "depends": {"fabric-api": "*"}
            }))
            for entry in folder.rglob("*.class"):
                output.write(entry, entry.relative_to(folder).as_posix())
        candidate.replace(jar)
    return jar

@contextmanager
def input_guard(cache: Path):
    with (cache / "native-input.lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        try:
            yield
        finally:
            fcntl.flock(lock, fcntl.LOCK_UN)

@dataclass
class Client:
    name: str
    process: subprocess.Popen
    log: Path
    command: Rcon
    native: Path | None
    inbox: Path | None
    last_target_probe: str = ""

    def send(self, action: str, key: str) -> None:
        if self.process.poll() is not None:
            raise RuntimeError(f"Client {self.name} exited ({self.process.returncode}). See {self.log}")
        if self.native:
            subprocess.run([str(self.native), str(self.process.pid), action, key], check=True, timeout=8)
            return
        self.request(action, key)

    def request(self, action: str, key: str) -> str:
        request = self.inbox / "request"
        response = self.inbox / "response"
        stage = self.inbox / ".request.tmp"
        identifier = uuid4().hex
        stage.write_text(f"{identifier} {action} {key}\n")
        stage.replace(request)

        def acknowledged():
            value = response.read_text() if response.exists() else ""
            if value.startswith(identifier):
                if not value.startswith(identifier + " OK"):
                    raise AssertionError(f"Minecraft input bridge refused {action} {key}: {value}")
                return value
            return None
        reply = poll(acknowledged, f"Minecraft never acknowledged {action} {key}", seconds=25)
        return reply[len(identifier + " OK"):].strip()

    def has_target(self) -> bool:
        if self.native:
            return True
        self.last_target_probe = self.request("probe", "TARGET")
        return self.last_target_probe == "TARGET"

    def press(self, key: str) -> None:
        self.send("down", key.upper())

    def release(self, key: str) -> None:
        self.send("up", key.upper())

    def tap(self, key: str, seconds: float = 0.15) -> None:
        self.press(key)
        try:
            sleep(seconds)
        finally:
            self.release(key)

    def disconnect(self) -> None:
        self.process.terminate()
        self.process.wait(timeout=8)
        poll(
            lambda: self.name not in self.command("list"),
            f"The server did not observe {self.name}'s disconnect",
        )

    def wait_join(self) -> None:
        def seen():
            if self.process.poll() is not None:
                raise RuntimeError(f"Client {self.name} exited ({self.process.returncode}). See {self.log}")
            return re.search(rf"(?<!\w){self.name}(?!\w)", self.command("list"))
        poll(seen, f"{self.name} never joined. See {self.log}", seconds=260)
        sleep(1.2)

@contextmanager
def connect(runtime, run: Path, name: str, port: int, command: Rcon, jar: Path | None, native: Path | None, bridge: Path | None):
    directory = run / name
    directory.mkdir()
    write_mods(directory, jar, runtime.api_jar)
    with ZipFile(runtime.client_classpath[-1]) as vanilla:
        version = json.loads(vanilla.read("version.json"))["world_version"]
    # These action bindings keep native system modifier shortcuts and mouse clicks out of the test.
    options = (
        f"version:{version}\nonboardAccessibility:false\n"
        "pauseOnLostFocus:false\nskipMultiplayerWarning:true\nreducedDebugInfo:false\n"
        "renderDistance:5\nsimulationDistance:5\nfpsLimit:40\nfullscreen:false\n"
        "key_key.sprint:key.keyboard.j\nkey_key.sneak:key.keyboard.k\n"
        "key_key.attack:key.keyboard.u\nkey_key.use:key.keyboard.i\n"
        "key_key.quickActions:key.keyboard.b\n"
    )
    (directory / "options.txt").write_text(options)
    inbox = None
    extra_jvm = ()
    if bridge:
        inbox = directory / "input"
        inbox.mkdir()
        (directory / "mods" / bridge.name).symlink_to(bridge)
        keyboard = "sdl" if runtime.version == "26.3" else "glfw"
        extra_jvm = (
            f"-Dmobpossession.verificationInput={inbox}",
            f"-Dmobpossession.verificationKeyboard={keyboard}",
        )
    args = runtime.client_args(directory, name, port, extra_jvm=extra_jvm)
    with game_process(args, directory) as (process, log):
        client = Client(name, process, log, command, native, inbox)
        client.wait_join()
        yield client

def xyz(reply: str) -> tuple[float, float, float]:
    result = re.search(r"\[\s*([+-]?[\d.eE]+)[dD]?\s*,\s*([+-]?[\d.eE]+)[dD]?\s*,\s*([+-]?[\d.eE]+)[dD]?\s*\]", reply)
    if not result:
        raise AssertionError(f"Could not read position from server reply: {reply}")
    return tuple(map(float, result.groups()))

def travel(a: tuple[float, float, float], b: tuple[float, float, float]) -> float:
    return sum((x - y)**2 for x, y in zip(a, b)) ** 0.5

def smoke(command: Rcon, client: Client) -> dict:
    name = client.name
    target = "@e[tag=mobpos_smoke,limit=1]"
    command("execute in minecraft:overworld run forceload add 384 384 415 415")
    poll(
        lambda: "passed" in command("execute in minecraft:overworld if loaded 384 203 384 if loaded 415 203 415").lower(),
        "The isolated movement arena did not load",
        seconds=30,
    )
    for cmd in (
        "difficulty normal", "time set day", "weather clear",
        "execute in minecraft:overworld run fill 384 203 384 415 203 415 minecraft:stone",
        f"gamemode survival {name}",
        f"execute in minecraft:overworld run tp {name} 400.5 204 400.5 0 0",
        "execute in minecraft:overworld run summon minecraft:cow 400.5 204.02 404.5 "
        '{Tags:["mobpos_smoke"],PersistenceRequired:1b,NoAI:1b}',
    ):
        command(cmd)
    aim = f"execute as {name} at @s anchored eyes facing 400.5 204.4 404.5 run tp @s ~ ~ ~ ~ ~"
    command(aim)
    sleep(0.7)
    aim_time = monotonic()

    def ready():
        nonlocal aim_time
        if client.has_target():
            return True
        if monotonic() - aim_time > 4:
            command(aim)
            aim_time = monotonic()
        return False

    try:
        poll(ready, "The isolated real client never picked the targeted cow", seconds=50)
    except AssertionError as error:
        raise AssertionError(f"{error}; {client.last_target_probe}; {command(f'data get entity {target} Pos')}") from error
    start = xyz(command(f"data get entity {name} Pos"))
    initial_mode = command(f"data get entity {name} playerGameType")
    initial_flags = [command(f"data get entity {name} {field}").split(": ")[-1] for field in ("Invulnerable", "abilities.invulnerable")]
    def mounted():
        return "entity data" in command(f"execute as {name} on vehicle if entity @s[tag=mobpos_smoke] run data get entity @s Pos")

    client.tap("R")
    try:
        poll(mounted, "The game did not mount the targeted cow after pressing R", seconds=4)
    except AssertionError:
        poll(client.has_target, "The client no longer picked the targeted cow", seconds=12)
        if not mounted():
            client.tap("R")
        poll(mounted, "The game did not mount the targeted cow after confirmed client selection")
    command(f"data merge entity {target} {{NoAI:0b}}")
    origin = xyz(command(f"data get entity {target} Pos"))
    client.tap("W", seconds=0.8)
    moved = xyz(command(f"data get entity {target} Pos"))
    displacement = travel(origin, moved)
    if displacement < 0.15:
        raise AssertionError(f"Movement input moved the possessed cow only {displacement:.3f} blocks")
    client.tap("R")
    poll(lambda: not mounted(), "Pressing R did not end possession")
    restored = xyz(command(f"data get entity {name} Pos"))
    if travel(start, restored) > 0.6:
        raise AssertionError(f"Player did not return to original position: {start} -> {restored}")
    if command(f"data get entity {name} playerGameType") != initial_mode:
        raise AssertionError("Player game mode was not restored")
    flags = [command(f"data get entity {name} {field}").split(": ")[-1] for field in ("Invulnerable", "abilities.invulnerable")]
    if flags != initial_flags:
        raise AssertionError(f"Player invulnerability was not restored: {initial_flags} -> {flags}")
    command(f"kill {target}")
    return {"possession": "passed", "movement_blocks": round(displacement, 4), "position_mode_and_invulnerability_restored": True}

def run_version(version: str, jar: Path | None, cli: argparse.Namespace) -> dict:
    run = cli.runs / f"{version}-{uuid4().hex[:8]}"
    run.mkdir(parents=True)
    print(f"Starting {version}: {run}", flush=True)
    result = {"version": version, "jar": str(jar) if jar else None, "run_directory": str(run)}
    result["input_transport"] = "CoreGraphics keyboard" if cli.native_input else (
        "Minecraft SDL KeyboardHandler" if version == "26.3" else "Minecraft GLFW key callback"
    )
    if jar:
        archived = run / jar.name
        copyfile(jar, archived)
        result["jar_sha256"] = hashlib.sha256(archived.read_bytes()).hexdigest()
        jar = archived

    def checkpoint() -> None:
        staged = run / ".evidence.json.tmp"
        staged.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n")
        staged.replace(run / "evidence.json")

    def advanced_row(row) -> None:
        result.setdefault("advanced", []).append(row)
        if not row["test"].startswith("roster/") or row["status"] != "passed":
            print(f"{version}: {row['test']} {row['status']} {row['evidence']}", flush=True)
        checkpoint()

    try:
        runtime = prepare(version, cli.cache)
        native = native_helper(cli.cache) if cli.native_input else None
        bridge = bridge_jar(runtime, cli.cache) if not native and not cli.join_only else None
        port, rcon_port = port_pair()
        password = secrets.token_hex(20)
        directory = run / "server"
        directory.mkdir()
        write_server(directory, jar, runtime.api_jar, port, rcon_port, password)
        with game_process(runtime.server_args(), directory) as (server, log):
            command = wait_server(rcon_port, password, server, log)
            command.trace = run / "rcon-commands.jsonl"
            with ExitStack() as stack:
                stack.callback(command.close)
                client = stack.enter_context(connect(runtime, run, "MobVerifier", port, command, jar, native, bridge))
                result["server_connection"] = "passed"
                checkpoint()
                print(f"{version}: {client.name} joined the Fabric server", flush=True)
                if not cli.join_only:
                    lock = input_guard(cli.cache) if cli.native_input else nullcontext()
                    with lock:
                        try:
                            result["smoke"] = smoke(command, client)
                            print(f"{version}: R / W / R gameplay smoke passed", flush=True)
                        except AssertionError as error:
                            result["smoke"] = {"status": "failed", "evidence": str(error)}
                            print(f"{version}: gameplay smoke failed: {error}", flush=True)
                            if not cli.advanced:
                                raise
                        checkpoint()
                        if cli.advanced:
                            from advanced import run_advanced, run_contention
                            roster = () if cli.skip_roster else None
                            only = set(cli.advanced_case) if cli.advanced_case else None
                            run_advanced(command, client, version, roster=roster, on_result=advanced_row, only=only)
                            if not cli.single_client:
                                second = stack.enter_context(connect(runtime, run, "MobVerifier2", port, command, jar, native, bridge))
                                advanced_row(run_contention(command, client, second))
            try:
                with_context = Rcon(rcon_port, password)
                try:
                    with_context("stop")
                finally:
                    with_context.close()
                server.wait(timeout=12)
            except (OSError, subprocess.TimeoutExpired):
                pass
        failed = [row["test"] for row in result.get("advanced", []) if row["status"] != "passed"]
        if result.get("smoke", {}).get("status") == "failed":
            failed.insert(0, "basic_smoke")
        result["status"] = "failed" if failed else "passed"
        if failed:
            result["error"] = f"{len(failed)} gameplay case(s) did not pass"
    except Exception as error:
        result["status"] = "failed"
        result["error"] = f"{type(error).__name__}: {error}"
    checkpoint()
    print(f"{version}: {result['status']} {result.get('error', '')}", flush=True)
    return result

def jar_for(version: str, root: Path) -> Path:
    group = PUBLISHED_GROUP.get(version, version)
    for candidate in (version, group):
        jars = sorted(root.glob(f"mob-possession-{candidate}-*.jar"))
        if len(jars) == 1:
            return jars[0]
        if len(jars) > 1:
            raise ValueError(f"Multiple release JARs for {candidate} in {root}")
    raise FileNotFoundError(f"No possession JAR for {version} in {root}")

def parse() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--version", choices=VERSIONS)
    source.add_argument("--matrix", type=Path, help="Directory containing built release JARs")
    parser.add_argument("--jar", type=Path)
    parser.add_argument("--join-only", action="store_true")
    parser.add_argument("--native-input", action="store_true", help="Use macOS native keyboard events instead of the GLFW callback bridge")
    parser.add_argument("--advanced", action="store_true")
    parser.add_argument("--advanced-case", action="append", help="Run a particular advanced case; repeat to select several")
    parser.add_argument("--skip-roster", action="store_true", help="Run targeted advanced cases without all roster cases")
    parser.add_argument("--single-client", action="store_true", help="Do not run two-client contention after advanced checks")
    parser.add_argument("--matrix-through", choices=VERSIONS, help="Limit a matrix from 1.21 through this release")
    parser.add_argument("--resume", action="store_true", help="Reuse passed matrix rows for identical JAR hashes")
    parser.add_argument("--reuse-report", type=Path, action="append", default=[],
                        help="Import matching passed cases from another report")
    parser.add_argument("--jobs", type=int, choices=range(1, 4), default=1)
    parser.add_argument("--cache", type=Path, default=HERE / ".runtime-cache")
    parser.add_argument("--runs", type=Path, default=HERE / "运行记录")
    parser.add_argument("--report", type=Path, default=HERE / "实机测试.json")
    args = parser.parse_args()
    if args.matrix and (args.jar or args.join_only or args.advanced):
        parser.error("--matrix runs the basic smoke case per version")
    if args.version and not args.jar and not args.join_only:
        parser.error("--version requires --jar outside join-only runs")
    if args.join_only and args.advanced:
        parser.error("--advanced requires the actual mod")
    if args.skip_roster and not args.advanced:
        parser.error("--skip-roster only applies to advanced tests")
    if args.advanced_case and not args.advanced:
        parser.error("--advanced-case only applies to advanced tests")
    if args.single_client and not args.advanced:
        parser.error("--single-client only applies to advanced tests")
    if args.matrix_through and not args.matrix:
        parser.error("--matrix-through requires --matrix")
    if args.resume and not args.matrix:
        parser.error("--resume requires --matrix")
    if args.reuse_report and not args.matrix:
        parser.error("--reuse-report requires --matrix")
    return args

def save_report(path: Path, report: dict) -> None:
    staged = path.with_name(f".{path.name}.{uuid4().hex}.tmp")
    staged.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n")
    staged.replace(path)

def main() -> int:
    args = parse()
    args.runs = args.runs.resolve()
    args.cache = args.cache.resolve()
    args.report.parent.mkdir(parents=True, exist_ok=True)
    versions = VERSIONS if not args.matrix_through else VERSIONS[:VERSIONS.index(args.matrix_through) + 1]
    cases = [(args.version, args.jar)] if args.version else [(v, jar_for(v, args.matrix)) for v in versions]
    report = {"started_at": datetime.now(timezone.utc).isoformat(), "cases": []}
    old_rows = {}
    if args.resume and args.report.is_file():
        old_rows = {row["version"]: row for row in json.loads(args.report.read_text())["cases"]}
    for supplemental in args.reuse_report:
        for row in json.loads(supplemental.read_text())["cases"]:
            if row["status"] == "passed":
                old_rows[row["version"]] = row
    finished = {}
    pending = []
    for position, (version, jar) in enumerate(cases):
        previous = old_rows.get(version, {})
        if previous.get("status") == "passed" and previous.get("jar_sha256") == hashlib.sha256(jar.read_bytes()).hexdigest():
            finished[position] = previous
        else:
            pending.append((position, version, jar))
    with ThreadPoolExecutor(max_workers=args.jobs) as pool:
        started = {pool.submit(run_version, v, j, args): position for position, v, j in pending}
        for case in as_completed(started):
            finished[started[case]] = case.result()
            report["cases"] = [finished[position] for position in sorted(finished)]
            save_report(args.report, report)
    report["cases"] = [finished[position] for position in sorted(finished)]
    save_report(args.report, report)
    return int(any(row["status"] != "passed" for row in report["cases"]))

if __name__ == "__main__":
    raise SystemExit(main())
