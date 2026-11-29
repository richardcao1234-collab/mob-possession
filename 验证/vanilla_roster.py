"""Read the exact vanilla Mob registry from an official Minecraft Java client JAR."""

import argparse
import hashlib
import json
import re
import struct
import subprocess
from pathlib import Path
from zipfile import ZipFile

MOB = "net/minecraft/world/entity/Mob"
TYPES_CLASS = "net.minecraft.world.entity.EntityTypes"
ENTITY_FIELD = re.compile(
    r"public static final net\.minecraft\.world\.entity\.EntityType"
    r"<([\w.$]+)> ([A-Z][A-Z_0-9]*);"
)


def superclass(data: bytes) -> str | None:
    if data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("invalid JVM class header")
    constant_pool_size = struct.unpack_from(">H", data, 8)[0]
    utf8 = {}
    classes = {}
    offset = 10
    slot = 1
    sizes = {3: 4, 4: 4, 5: 8, 6: 8, 8: 2, 9: 4, 10: 4, 11: 4, 12: 4,
             15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}
    while slot < constant_pool_size:
        tag = data[offset]
        offset += 1
        if tag == 1:
            size = struct.unpack_from(">H", data, offset)[0]
            offset += 2
            utf8[slot] = data[offset:offset + size]
            offset += size
        elif tag == 7:
            classes[slot] = struct.unpack_from(">H", data, offset)[0]
            offset += 2
        else:
            offset += sizes[tag]
        slot += 2 if tag in (5, 6) else 1
    *_, parent = struct.unpack_from(">HHH", data, offset)
    return utf8[classes[parent]].decode("ascii") if parent else None


def mob_registry(jar: Path, javap: Path) -> dict[str, str]:
    types = subprocess.run(
        [str(javap), "-classpath", str(jar), TYPES_CLASS],
        check=True, capture_output=True, text=True
    ).stdout
    fields = ENTITY_FIELD.findall(types)
    if not fields:
        raise RuntimeError(f"No registered fields found in {TYPES_CLASS}")

    with ZipFile(jar) as archive:
        def is_mob(entity: str) -> bool:
            class_name = entity.replace(".", "/")
            while class_name is not None and class_name.startswith("net/minecraft/"):
                if class_name == MOB:
                    return True
                class_name = superclass(archive.read(class_name + ".class"))
            return False

        return dict(sorted((f"minecraft:{field.lower()}", entity)
                           for entity, field in fields if is_mob(entity)))


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("client_jar", type=Path)
    parser.add_argument("--javap", type=Path, default=Path("/opt/homebrew/opt/openjdk@25/bin/javap"))
    parser.add_argument("--sha1", help="Mojang's expected checksum for the official JAR")
    args = parser.parse_args()

    if args.sha1:
        with args.client_jar.open("rb") as file:
            actual = hashlib.file_digest(file, "sha1").hexdigest()
        if actual != args.sha1:
            parser.error(f"unexpected JAR SHA-1: {actual}")
    print(json.dumps(mob_registry(args.client_jar, args.javap), indent=2))


if __name__ == "__main__":
    main()
