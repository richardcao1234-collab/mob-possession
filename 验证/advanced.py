"""In-world behavior checks for an isolated, real Fabric server and client."""

from __future__ import annotations

import math
import re
import time
from collections.abc import Callable, Iterable
from typing import Protocol

# EntityTypes + Mob inheritance in the official 26.2 and 26.3 distributions.
MOB_IDS_26_3 = tuple(
    """
    allay armadillo axolotl bat bee blaze bogged breeze camel camel_husk cat cave_spider
    chicken cod copper_golem cow creaking creeper dolphin donkey drowned elder_guardian
    enderman endermite ender_dragon evoker fox frog ghast giant glow_squid goat guardian
    happy_ghast hoglin horse husk illusioner iron_golem llama magma_cube mooshroom mule
    nautilus ocelot panda parched parrot phantom pig piglin piglin_brute pillager polar_bear
    pufferfish rabbit ravager salmon sheep shulker silverfish skeleton skeleton_horse slime
    sniffer snow_golem spider squid stray strider sulfur_cube tadpole trader_llama tropical_fish
    turtle vex villager vindicator wandering_trader warden witch wither wither_skeleton wolf
    zoglin zombie zombie_horse zombie_nautilus zombie_villager zombified_piglin
    """.split()
)

PLAYER_ORIGIN = (400.5, 204.0, 400.5)
GROUND_TARGET = (400.5, 204.02, 404.5)
WATER_PLAYER = (419.5, 205.0, 400.5)
WATER_TARGET = (419.5, 205.0, 404.5)
AIR_TARGET = (400.5, 208.0, 408.5)
DRAGON_TARGET = (400.5, 211.0, 412.5)
TEST_TARGET = "@e[tag=mpv_target,limit=1]"
TEST_VILLAGER = "@e[tag=mpv_dummy,limit=1]"
PLAYER_NAME = re.compile(r"[A-Za-z0-9_]{1,16}")
NUMBER = re.compile(r"(?<![A-Za-z0-9_])[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?")


class Client(Protocol):
    name: str

    def tap(self, key: str, seconds: float = 0.15) -> None: ...

    def press(self, key: str) -> None: ...

    def release(self, key: str) -> None: ...


class BehaviorFailure(AssertionError):
    """A test ran but the game did not provide the expected evidence."""


def require(condition: bool, message: str) -> None:
    if not condition:
        raise BehaviorFailure(message)


def point(value: tuple[float, float, float]) -> str:
    return " ".join(map(str, value))


def eventually(callback: Callable[[], bool], seconds: float = 5) -> bool:
    deadline = time.monotonic() + seconds
    while True:
        if callback():
            return True
        if time.monotonic() >= deadline:
            return False
        time.sleep(0.05)


class Arena:
    def __init__(self, command: Callable[[str], str], client: Client) -> None:
        if not PLAYER_NAME.fullmatch(client.name):
            raise ValueError(f"Invalid test player name {client.name!r}")
        self.command = command
        self.client = client
        self.player = client.name
        self.target = TEST_TARGET

    def initialize(self) -> None:
        self.command("execute in minecraft:overworld run forceload add 384 384 447 431")
        require(
            eventually(
                lambda: "passed" in self.command(
                    "execute in minecraft:overworld if loaded 384 203 384 if loaded 447 203 431"
                ).lower(),
                30,
            ),
            "The isolated test arena chunks did not load",
        )
        self.command("execute in minecraft:overworld run fill 384 203 384 447 203 431 minecraft:smooth_stone")
        self.command("execute in minecraft:overworld run fill 414 204 397 426 211 413 minecraft:water")
        self.command("execute in minecraft:overworld run fill 413 204 396 413 212 414 minecraft:glass")
        self.command("execute in minecraft:overworld run fill 427 204 396 427 212 414 minecraft:glass")
        self.command("execute in minecraft:overworld run fill 414 204 396 426 212 396 minecraft:glass")
        self.command("execute in minecraft:overworld run fill 414 204 414 426 212 414 minecraft:glass")
        self.command("difficulty normal")
        self.command("time set midnight")
        self.command("weather clear 1000000")
        self.command("gamerule minecraft:spawn_mobs false")
        self.command("gamerule minecraft:mob_griefing false")
        self.command("gamerule minecraft:advance_time false")
        self.command("gamerule minecraft:immediate_respawn true")
        self.reset()

    def mounted(self, player: str | None = None) -> bool:
        reply = self.command(
            f"execute as {player or self.player} on vehicle "
            "if entity @s[tag=mpv_target] run data get entity @s UUID"
        )
        return "entity data:" in reply

    def reset(self, origin: tuple[float, float, float] = PLAYER_ORIGIN) -> None:
        if self.mounted():
            self.client.tap("R", seconds=0.08)
        self.command("kill @e[tag=mpv_fixture]")
        self.command(f"gamemode survival {self.player}")
        self.command(
            f"execute in minecraft:overworld run tp {self.player} {point(origin)} 0 0"
        )
        self.command(f"effect clear {self.player}")
        self.command(f"effect give {self.player} minecraft:resistance 600 4 true")

    def spawn(
        self,
        mob: str,
        at: tuple[float, float, float] = GROUND_TARGET,
        *,
        extra: str = "",
    ) -> None:
        nbt = '{Tags:["mpv_fixture","mpv_target"],NoAI:1b,PersistenceRequired:1b,Silent:1b'
        nbt += f",{extra}" if extra else ""
        self.command(f"summon minecraft:{mob} {point(at)} {nbt}}}")
        require(
            eventually(lambda: bool(self.data(self.target, "Pos")), 1.0),
            f"{mob} did not create a tagged entity",
        )

    def data(self, selector: str, path: str) -> str:
        reply = self.command(f"data get entity {selector} {path}")
        return reply.split("entity data:", 1)[1].strip() if "entity data:" in reply else ""

    def vector(self, selector: str, path: str) -> tuple[float, float, float]:
        values = tuple(float(raw) for raw in NUMBER.findall(self.data(selector, path)))
        require(len(values) == 3, f"Could not read {path} of {selector}")
        return values

    def position(self, selector: str) -> tuple[float, float, float]:
        return self.vector(selector, "Pos")

    def aim(self, player: str | None = None, *, above_feet: float = 0.09) -> None:
        x, y, z = self.position(self.target)
        current = player or self.player
        # Anchor the ray's yaw/pitch at the actual player eyes. Use a point just inside
        # the target base so fully grown and very small entities share the same fixture.
        self.command(
            f"execute as {current} at @s anchored eyes facing {x} {y + above_feet} {z} "
            "run tp @s ~ ~ ~ ~ ~"
        )
        time.sleep(0.10)

    def possess(self, client: Client | None = None, *, above_feet: float = 0.09) -> None:
        actor = client or self.client
        self.aim(actor.name, above_feet=above_feet)
        # The newly placed entity and rotation must reach the real rendering thread.
        time.sleep(0.10)
        target_probe = getattr(actor, "has_target", None)
        if target_probe is not None:
            require(eventually(target_probe, 12), f"{actor.name}'s real client could not select the tagged mob")
        actor.tap("R", seconds=0.10)
        if eventually(lambda: self.mounted(actor.name), 2.0):
            return
        if target_probe is not None:
            self.aim(actor.name, above_feet=above_feet)
            require(eventually(target_probe, 8), f"{actor.name} lost local raycast after the R key press")
            if not self.mounted(actor.name):
                actor.tap("R", seconds=0.10)
        require(
            eventually(lambda: self.mounted(actor.name)),
            f"{actor.name} did not mount the tagged target after a real R key press",
        )

    def unpossess(self, client: Client | None = None) -> None:
        actor = client or self.client
        actor.tap("R", seconds=0.10)
        require(
            eventually(lambda: not self.mounted(actor.name)),
            f"{actor.name} remained mounted after leaving possession",
        )

    def hold(self, key: str, seconds: float) -> None:
        self.client.press(key)
        try:
            time.sleep(seconds)
        finally:
            self.client.release(key)


def roster_check(arena: Arena, mob: str) -> str:
    water = {
        "axolotl", "cod", "dolphin", "elder_guardian", "glow_squid", "guardian",
        "nautilus", "pufferfish", "salmon", "squid", "tadpole", "tropical_fish",
        "zombie_nautilus",
    }
    flyers = {"allay", "bat", "bee", "blaze", "ghast", "happy_ghast", "parrot", "phantom", "vex"}
    arena.reset(WATER_PLAYER if mob in water else PLAYER_ORIGIN)
    spawn = WATER_TARGET if mob in water else AIR_TARGET if mob in flyers else GROUND_TARGET
    if mob == "ender_dragon":
        spawn = DRAGON_TARGET
    arena.spawn(mob, spawn)
    arena.possess(above_feet=0.7 if mob == "ender_dragon" else 0.09)
    arena.unpossess()
    return f"real R key established and released {mob} through the tagged server-side mount"


def locomotion_check(
    arena: Arena,
    mob: str,
    key: str,
    at: tuple[float, float, float],
    origin: tuple[float, float, float] = PLAYER_ORIGIN,
    *,
    vertical: bool = False,
    above_feet: float = 0.09,
) -> str:
    arena.reset(origin)
    arena.spawn(mob, at)
    arena.possess(above_feet=above_feet)
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
    time.sleep(0.20)
    before = arena.position(arena.target)
    arena.hold(key, 0.65)
    after = arena.position(arena.target)
    require(arena.mounted(), f"{mob} lost the player while {key} was held")
    if vertical:
        displacement = after[1] - before[1]
        require(displacement > 0.18, f"{mob} did not rise with {key}: dy={displacement:.3f}")
    else:
        displacement = math.dist(before[::2], after[::2])
        require(displacement > 0.30, f"{mob} did not move horizontally: {displacement:.3f} blocks")
    arena.unpossess()
    return f"{mob}: {key} moved {displacement:.3f} blocks while mounted"


def restored_on_target_death(arena: Arena) -> str:
    arena.reset()
    origin = arena.position(arena.player)
    initial_invulnerability = arena.data(arena.player, "Invulnerable")
    arena.spawn("pig")
    arena.possess()
    arena.command(f"kill {arena.target}")
    require(eventually(lambda: not arena.mounted()), "The owner stayed mounted after target death")

    def restored() -> bool:
        player = f"@a[name={arena.player},gamemode=survival,limit=1]"
        response = arena.command(f"execute if entity {player}")
        return "passed" in response.lower() and math.dist(origin, arena.position(arena.player)) < 0.45

    require(eventually(restored), "Target death did not restore survival mode and original position")
    final_invulnerability = arena.data(arena.player, "Invulnerable")
    require(
        initial_invulnerability == final_invulnerability,
        f"Target-death restoration changed invulnerability: {initial_invulnerability} -> {final_invulnerability}",
    )
    return f"survival, position {origin}, and invulnerability matched the original state"


def zombie_ai_lifecycle(arena: Arena) -> str:
    arena.reset()
    arena.spawn("zombie")
    arena.possess()
    arena.command(
        'summon minecraft:villager 401.8 204.02 404.5 '
        '{Tags:["mpv_fixture","mpv_dummy"],NoAI:1b,PersistenceRequired:1b,Silent:1b}'
    )
    health = arena.data(TEST_VILLAGER, "Health")
    require(bool(health), "No initial test-villager health")
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
    time.sleep(2.0)
    possessed_health = arena.data(TEST_VILLAGER, "Health")
    require(possessed_health == health, f"Zombie damaged a villager while possessed: {health} -> {possessed_health}")
    arena.unpossess()
    arena.command(f"gamemode creative {arena.player}")
    require(
        eventually(lambda: arena.data(TEST_VILLAGER, "Health") != health, 9.0),
        "Released zombie did not resume the native attack on a nearby villager",
    )
    return f"villager health remained {health} when possessed and became {arena.data(TEST_VILLAGER, 'Health')} after release"


def creeper_activation(arena: Arena) -> str:
    arena.reset()
    arena.spawn("creeper")
    arena.possess()
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
    arena.client.tap("MOUSE_RIGHT")
    require(
        eventually(lambda: arena.data(arena.target, "ignited") == "1b", 1.0),
        "Right click did not trigger the possessed creeper's fuse",
    )
    arena.unpossess()
    return "real primary ability input set the native ignited flag"


def skeleton_projectile(arena: Arena) -> str:
    arena.reset()
    arena.spawn("skeleton", extra='equipment:{mainhand:{id:"minecraft:bow",count:1}}')
    arena.possess()
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
    arena.client.tap("MOUSE_RIGHT")
    arrow = "@e[type=minecraft:arrow,x=400,y=204,z=404,distance=..30,sort=nearest,limit=1]"
    require(eventually(lambda: bool(arena.data(arrow, "Motion")), 1.2), "No real arrow was spawned by the primary ability")
    return f"possessed skeleton fired an arrow, motion {arena.data(arrow, 'Motion')}"


def sulfur_cube_ability(arena: Arena) -> str:
    arena.reset()
    arena.spawn("sulfur_cube")
    arena.command(f"item replace entity {arena.player} weapon.mainhand with minecraft:blue_ice 1")
    arena.possess()
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
    arena.client.tap("MOUSE_RIGHT")
    require(
        eventually(lambda: "minecraft:blue_ice" in arena.data(arena.target, "equipment.body")),
        "Sulfur cube did not absorb a valid carried blue-ice block",
    )
    time.sleep(0.65)
    arena.client.tap("G")
    require(
        eventually(lambda: "minecraft:blue_ice" not in arena.data(arena.target, "equipment.body")),
        "Sulfur cube kept the absorbed block after its secondary action",
    )
    dropped = ('@e[type=minecraft:item,x=400,y=204,z=404,distance=..10,'
               'nbt={Item:{id:"minecraft:blue_ice"}},sort=nearest,limit=1]')
    require(
        eventually(lambda: "minecraft:blue_ice" in arena.data(dropped, "Item")),
        "Sulfur cube cleared the block without dropping the blue-ice item",
    )
    arena.command(f"kill {dropped}")
    return "right click absorbed blue ice into the native body slot; G ejected the same item"


def frog_tongue(arena: Arena, *, edible: bool) -> str:
    arena.reset((434.5, 204.0, 400.5))
    # Raise the target one block so the initial look angle from the player stays
    # shallow enough to hit the small prey from the frog's lower eye height.
    arena.command("fill 433 204 404 435 204 409 minecraft:smooth_stone")
    arena.spawn("frog", (434.5, 205.02, 404.5))
    arena.possess(above_feet=0.35)
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
    arena.command(f"rotate {arena.player} 0 0")
    arena.command(f"rotate {arena.target} 0 0")
    exact_size = 0 if edible else 1
    arena.command(
        f'summon minecraft:slime 434.5 205.02 405.65 '
        f'{{Tags:["mpv_fixture","mpv_prey"],NoAI:1b,Size:{exact_size},PersistenceRequired:1b}}'
    )
    prey = "@e[tag=mpv_prey,limit=1]"
    health = arena.data(prey, "Health")
    require(bool(health), "The frog's slime fixture did not spawn")
    time.sleep(0.20)
    arena.client.tap("MOUSE_RIGHT")
    if edible:
        require(
            eventually(lambda: not arena.data(prey, "Health"), 1.8),
            f"Right click failed to eat the small slime; frog rotation {arena.data(arena.target, 'Rotation')}",
        )
        require(arena.mounted(), "Eating the small slime prematurely ended frog possession")
        return "the possessed frog ate an in-range size-one slime on primary input"

    time.sleep(1.0)
    require(arena.data(prey, "Health") == health, "The tongue damaged a vanilla-ineligible medium slime")
    return f"an in-range size-two slime remained untouched at {health} health after primary input"


def guardian_beam(arena: Arena, mob: str, *, cancel: bool = False) -> str:
    arena.reset(WATER_PLAYER)
    above_feet = 0.72 if mob == "elder_guardian" else 0.45
    arena.spawn(mob, WATER_TARGET)
    arena.possess(above_feet=above_feet)
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
    arena.command(f"rotate {arena.player} 0 0")
    arena.command(f"rotate {arena.target} 0 0")
    # Put the prey on the horizontal eye ray; no gravity keeps it there while charging.
    height = 205.9 if mob == "elder_guardian" else 205.3
    arena.command(
        f'summon minecraft:axolotl 419.5 {height} 410.5 '
        '{Tags:["mpv_fixture","mpv_dummy"],NoAI:1b,NoGravity:1b,PersistenceRequired:1b}'
    )
    health = arena.data(TEST_VILLAGER, "Health")
    require(bool(health), "No initial guardian prey health")
    time.sleep(0.20)
    arena.client.tap("MOUSE_RIGHT")
    time.sleep(0.8)
    require(arena.data(TEST_VILLAGER, "Health") == health, f"{mob} hit before its beam could charge")
    if cancel:
        # Prevent vanilla autonomous AI after release from making a fresh beam lock.
        arena.command(f"data merge entity {arena.target} {{NoAI:1b}}")
        arena.unpossess()
        time.sleep(4.5)
        require(arena.data(TEST_VILLAGER, "Health") == health, f"{mob} hit after possession was released")
        return f"release while charging kept prey health at {health} beyond the native attack duration"

    require(
        eventually(lambda: arena.data(TEST_VILLAGER, "Health") != health, 9.0),
        f"{mob} did not damage prey after charging; rotation {arena.data(arena.target, 'Rotation')}",
    )
    require(arena.mounted(), f"{mob} beam unexpectedly ended possession")
    return f"{mob} applied delayed beam damage: {health} -> {arena.data(TEST_VILLAGER, 'Health')}"


def armadillo_liquid(arena: Arena, fluid: str) -> str:
    arena.reset((430.5, 204.0, 400.5))
    arena.spawn("armadillo", (430.5, 204.02, 404.5))
    arena.possess(above_feet=0.3)
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
    arena.command(f"effect give {arena.target} minecraft:fire_resistance 30 0 true")
    state = lambda: arena.data(arena.target, "state").strip('"')
    require(state() == "idle", f"Armadillo did not begin idle: {state()}")
    arena.client.press("MOUSE_RIGHT")
    try:
        require(eventually(lambda: state() in ("rolling", "scared")), f"Dry armadillo did not roll up: {state()}")
    finally:
        arena.client.release("MOUSE_RIGHT")
    try:
        arena.command(f"fill 429 204 403 431 205 405 minecraft:{fluid}")
        require(eventually(lambda: state() == "idle"), f"Entering {fluid} did not unroll the armadillo: {state()}")
        time.sleep(0.55)
        arena.client.tap("MOUSE_RIGHT")
        require(state() == "idle", f"Armadillo rolled up while in {fluid}: {state()}")
        require(arena.mounted(), f"Entering {fluid} unexpectedly ended possession")
    finally:
        arena.command(f"fill 425 204 398 438 205 416 minecraft:air replace minecraft:{fluid}")
    return f"dry input rolled it up, entering {fluid} unrolled it, and wet input kept it idle"


def repeated_long_jump(arena: Arena, mob: str) -> str:
    arena.reset()
    arena.spawn(mob)
    arena.possess()
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
    arena.command(f"rotate {arena.player} 0 0")
    arena.command(f"rotate {arena.target} 0 0")
    distances = []
    for attempt in (1, 2):
        require(eventually(lambda: arena.data(arena.target, "OnGround") == "1b"), f"{mob} was not grounded before jump {attempt}")
        before = arena.position(arena.target)
        arena.client.tap("SPACE", seconds=0.12)
        mid_movement = arena.data(arena.target, "Motion")
        require(
            eventually(lambda: arena.position(arena.target)[1] > before[1] + 0.35, 1.6),
            f"{mob} failed to take off on jump {attempt}",
        )
        require(
            eventually(lambda: arena.data(arena.target, "OnGround") == "1b", 3.5),
            f"{mob} failed to finish jump {attempt} on the ground",
        )
        after = arena.position(arena.target)
        distance = math.dist(before[::2], after[::2])
        require(distance > 1.6, f"{mob} jump {attempt} moved only {distance:.2f} horizontal blocks, early Motion={mid_movement}")
        distances.append(round(distance, 2))
        time.sleep(0.2)
    return f"{mob} took off, landed, and repeated: horizontal distances {distances} blocks"


def nautilus_dash(arena: Arena, mob: str) -> str:
    arena.reset(WATER_PLAYER)
    arena.spawn(mob, WATER_TARGET)
    arena.possess(above_feet=0.65)
    arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")

    def turn(yaw: int) -> None:
        arena.command(f"rotate {arena.player} {yaw} 0")
        arena.command(f"rotate {arena.target} {yaw} 0")
        time.sleep(0.12)

    turn(-90)
    east_start = arena.position(arena.target)
    arena.client.tap("MOUSE_RIGHT", seconds=0.10)
    east_dx = arena.position(arena.target)[0] - east_start[0]
    east_velocity = arena.vector(arena.target, "Motion")[0]
    require(east_dx > 0.4 or east_velocity > 0.16, f"{mob} did not dash east: dx={east_dx:.2f}, vx={east_velocity:.2f}")

    turn(90)
    blocked_start = arena.position(arena.target)
    arena.client.tap("MOUSE_RIGHT", seconds=0.10)
    blocked_dx = arena.position(arena.target)[0] - blocked_start[0]
    blocked_velocity = arena.vector(arena.target, "Motion")[0]
    require(
        blocked_dx > -0.3 and blocked_velocity > -0.16,
        f"{mob} accepted a reverse dash during cooldown: dx={blocked_dx:.2f}, vx={blocked_velocity:.2f}",
    )

    time.sleep(2.5)
    west_start = arena.position(arena.target)
    arena.client.tap("MOUSE_RIGHT", seconds=0.12)
    west_dx = arena.position(arena.target)[0] - west_start[0]
    west_velocity = arena.vector(arena.target, "Motion")[0]
    require(west_dx < -0.4 or west_velocity < -0.16, f"{mob} did not dash west after cooldown: dx={west_dx:.2f}, vx={west_velocity:.2f}")
    return f"{mob} east vx={east_velocity:.2f}; reverse during cooldown vx={blocked_velocity:.2f}; west after cooldown vx={west_velocity:.2f}"


def resting_bat(arena: Arena) -> str:
    arena.reset()
    arena.command("setblock 400 208 404 minecraft:smooth_stone")
    try:
        arena.spawn("bat", (400.5, 207.03, 404.5), extra="BatFlags:1b")
        require(arena.data(arena.target, "BatFlags") == "1b", "Fixture bat did not begin resting")
        arena.possess(above_feet=0.16)
        arena.command(f"data merge entity {arena.target} {{NoAI:0b}}")
        require(
            eventually(lambda: arena.data(arena.target, "BatFlags") == "0b"),
            "Possession left the bat in its native resting state",
        )
        # Move laterally beyond the ceiling, then check positive vertical input.
        arena.command(f"rotate {arena.player} 0 0")
        arena.command(f"rotate {arena.target} 0 0")
        before = arena.position(arena.target)
        arena.hold("W", 0.9)
        free = arena.position(arena.target)
        require(math.dist(before[::2], free[::2]) > 0.4, "The resting bat did not leave its ceiling position")
        before_rise = arena.position(arena.target)[1]
        arena.hold("SPACE", 0.65)
        rise = arena.position(arena.target)[1] - before_rise
        require(rise > 0.18, f"The released bat did not respond to flight ascent: {rise:.2f}")
        arena.unpossess()
    finally:
        arena.command("setblock 400 208 404 minecraft:air")
    return f"native rest flags cleared, the bat flew from its ceiling position and rose {rise:.2f} blocks"


def owner_contention(arena: Arena, second: Client) -> str:
    require(bool(PLAYER_NAME.fullmatch(second.name)), f"Invalid second test player {second.name!r}")
    require(second.name != arena.player, "The contention test needs a second client")
    arena.reset()
    arena.command(f"gamemode survival {second.name}")
    arena.command(
        f"execute in minecraft:overworld run tp {second.name} 402.5 204 400.5 0 0"
    )
    arena.spawn("pig")
    # This client just connected at world spawn and needs the remote arena chunk
    # and tagged pig before its local ray cast can see the target.
    arena.aim(second.name, above_feet=0.45)
    time.sleep(2.0)
    arena.possess(second, above_feet=0.45)
    arena.aim(above_feet=0.45)
    arena.client.tap("R")
    time.sleep(0.35)
    require(arena.mounted(second.name), "Second client lost ownership during the first client's attempt")
    require(not arena.mounted(), "Two clients acquired the same pig concurrently")
    disconnect = getattr(second, "disconnect", None)
    if disconnect is not None:
        disconnect()
        require(eventually(lambda: not arena.mounted(second.name)), "The old mounted session outlived the owner's disconnect")
        # The disconnected player no longer has a vehicle immediately, but release
        # of the by-target server owner is proven by this successful second acquisition.
        arena.possess()
        arena.unpossess()
        return "second client retained ownership during contention; first acquired the same target after disconnect"
    arena.unpossess(second)
    arena.possess()
    arena.unpossess()
    return "second client retained ownership during contention; first acquired the same target after normal release"


def result_for(name: str, callback: Callable[[], str]) -> dict[str, str]:
    try:
        evidence = callback()
    except BehaviorFailure as exc:
        return {"test": name, "status": "failed", "evidence": str(exc)}
    return {"test": name, "status": "passed", "evidence": evidence}


def run_contention(
    command: Callable[[str], str], client: Client, second_client: Client
) -> dict[str, str]:
    """Run the second-client check independently of the long single-client suite."""
    arena = Arena(command, client)
    arena.initialize()
    try:
        return result_for("two_client_owner_contention", lambda: owner_contention(arena, second_client))
    finally:
        arena.reset()


def run_advanced(
    command: Callable[[str], str],
    client: Client,
    version: str,
    *,
    second_client: Client | None = None,
    roster: Iterable[str] | None = None,
    on_result: Callable[[dict[str, str]], None] | None = None,
    only: set[str] | None = None,
) -> list[dict[str, str]]:
    """Return evidence for each completed check, continuing after gameplay failures."""
    if version not in ("26.2", "26.3"):
        raise ValueError("This arena targets 26.2 and 26.3")
    arena = Arena(command, client)
    arena.initialize()
    outcomes: list[dict[str, str]] = []

    def test(name: str, callback: Callable[[], str]) -> None:
        if only is not None and name not in only:
            return
        row = result_for(name, callback)
        outcomes.append(row)
        if on_result is not None:
            on_result(row)

    tests = (
        ("pig_ground_movement", lambda: locomotion_check(arena, "pig", "W", GROUND_TARGET)),
        ("cod_swim_up", lambda: locomotion_check(arena, "cod", "SPACE", WATER_TARGET, WATER_PLAYER, vertical=True)),
        ("blaze_fly_up", lambda: locomotion_check(arena, "blaze", "SPACE", AIR_TARGET, vertical=True)),
        ("happy_ghast_fly_up", lambda: locomotion_check(arena, "happy_ghast", "SPACE", AIR_TARGET, vertical=True)),
        ("copper_golem_walk", lambda: locomotion_check(arena, "copper_golem", "W", GROUND_TARGET)),
        ("nautilus_swim_up", lambda: locomotion_check(arena, "nautilus", "SPACE", WATER_TARGET, WATER_PLAYER, vertical=True)),
        (
            "zombie_nautilus_swim_up",
            lambda: locomotion_check(arena, "zombie_nautilus", "SPACE", WATER_TARGET, WATER_PLAYER, vertical=True),
        ),
        (
            "ender_dragon_fly_up",
            lambda: locomotion_check(
                arena, "ender_dragon", "SPACE", DRAGON_TARGET, vertical=True, above_feet=0.7
            ),
        ),
        ("zombie_ai_pauses_and_resumes", lambda: zombie_ai_lifecycle(arena)),
        ("creeper_primary_fuse", lambda: creeper_activation(arena)),
        ("skeleton_primary_arrow", lambda: skeleton_projectile(arena)),
        ("sulfur_cube_absorb_and_eject", lambda: sulfur_cube_ability(arena)),
        ("restore_player_on_target_death", lambda: restored_on_target_death(arena)),
    )

    try:
        for name, check in tests:
            test(name, check)
        if version == "26.3":
            test("frog_tongue_edible_slime", lambda: frog_tongue(arena, edible=True))
            test("frog_tongue_rejects_medium_slime", lambda: frog_tongue(arena, edible=False))
            test("guardian_charged_beam", lambda: guardian_beam(arena, "guardian"))
            test("elder_guardian_charged_beam", lambda: guardian_beam(arena, "elder_guardian"))
            test("guardian_beam_cancels_on_release", lambda: guardian_beam(arena, "guardian", cancel=True))
            test("armadillo_roll_water", lambda: armadillo_liquid(arena, "water"))
            test("armadillo_roll_lava", lambda: armadillo_liquid(arena, "lava"))
            test("frog_repeated_long_jump", lambda: repeated_long_jump(arena, "frog"))
            test("goat_repeated_long_jump", lambda: repeated_long_jump(arena, "goat"))
            test("resting_bat_takes_flight", lambda: resting_bat(arena))
            test("nautilus_native_dash_cooldown", lambda: nautilus_dash(arena, "nautilus"))
            test("zombie_nautilus_native_dash_cooldown", lambda: nautilus_dash(arena, "zombie_nautilus"))
        ids = (MOB_IDS_26_3 if version == "26.3" else ()) if roster is None else roster
        for mob in ids:
            mob = mob.removeprefix("minecraft:")
            test(f"roster/{mob}", lambda mob=mob: roster_check(arena, mob))
        if second_client is not None:
            test("two_client_owner_contention", lambda: owner_contention(arena, second_client))
    finally:
        arena.reset()
    return outcomes
