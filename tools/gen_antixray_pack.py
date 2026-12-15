#!/usr/bin/env python3
"""Build the server Anti-Xray resource pack (Minecraft 26.3 block models).

Why this exists
---------------
A client that installs an Xray resource pack (see-through block models) reveals
every ore the server already sent. This mod hides ores in the chunk packet, but
a local pack can still make the *remaining* blocks translucent. The fix is the
same one the "Anti Xray" pack on Modrinth uses: ship a server pack that restores
the default block models, so a see-through model is overridden. Server packs sit
on top of local packs, so this wins.

The upstream pack is CC0-1.0, but we do not want to carry a downloaded binary
blindly: this script rebuilds the identical file set from the client jar that
Loom already downloaded for 26.3. The result is checked in as
``src/main/resources/resourcepack-antixray.zip`` and merged into the release
pack by ``build.gradle`` (see ``stageResourcePack``).

Usage
-----
    python3 tools/gen_antixray_pack.py \
        --jar  /path/to/minecraft-client.jar \
        --out  src/main/resources/resourcepack-antixray.zip

The output is deterministic (fixed timestamps) so re-running it on the same
input produces a byte-identical zip and does not churn the repository.
"""

from __future__ import annotations

import argparse
import json
import pathlib
import sys
import zipfile

# Every blockstate and block model a vanilla client needs to render a block.
# Overriding all of them means any custom (xray) model in a local pack is
# replaced by the normal opaque one.
PREFIXES = (
    "assets/minecraft/blockstates/",
    "assets/minecraft/models/block/",
)

PACK_FORMAT_MIN = 15
PACK_FORMAT_MAX = 99

MCMETA = {
    "pack": {
        "pack_format": 34,
        "min_format": PACK_FORMAT_MIN,
        "max_format": PACK_FORMAT_MAX,
        "supported_formats": [PACK_FORMAT_MIN, PACK_FORMAT_MAX],
        "description": "Time SMP - Anti Xray (default block models)",
    }
}

FIXED_TIME = (2024, 1, 1, 0, 0, 0)


def collect(jar: zipfile.ZipFile) -> list[str]:
    return sorted(
        name
        for name in jar.namelist()
        if name.endswith(".json") and name.startswith(PREFIXES)
    )


def write_member(out: zipfile.ZipFile, name: str, data: bytes) -> None:
    info = zipfile.ZipInfo(name, date_time=FIXED_TIME)
    info.compress_type = zipfile.ZIP_DEFLATED
    info.external_attr = 0o644 << 16
    out.writestr(info, data)


def build(jar_path: pathlib.Path, out_path: pathlib.Path) -> int:
    with zipfile.ZipFile(jar_path) as jar:
        names = collect(jar)
        if not names:
            print(f"no block states/models in {jar_path}", file=sys.stderr)
            return 1
        missing = [n for n in names if jar.getinfo(n).file_size == 0]
        if missing:
            print(f"empty members: {missing[:3]}", file=sys.stderr)
            return 1
        out_path.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(out_path, "w") as out:
            write_member(out, "pack.mcmeta", json.dumps(MCMETA, indent="\t").encode())
            for name in names:
                write_member(out, name, jar.read(name))
    total = out_path.stat().st_size
    print(f"wrote {out_path} ({len(names) + 1} entries, {total} bytes)")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", required=True, type=pathlib.Path,
                        help="Minecraft client jar for the server version")
    parser.add_argument("--out", required=True, type=pathlib.Path,
                        help="destination zip")
    args = parser.parse_args()
    return build(args.jar, args.out)


if __name__ == "__main__":
    raise SystemExit(main())
