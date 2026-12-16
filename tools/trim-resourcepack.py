#!/usr/bin/env python3
"""Trim the shipped resource pack down to what the client actually reads.

The pack exists to deliver three things:

* the Thai font (``assets/minecraft/font/default.json`` + ``font.ttf``),
* the in-game UI icons (``assets/minecraft/textures/item/button_*.png``),
* the item definitions that bind those textures to the GUI buttons
  (``assets/minecraft/items/*.json`` plus the shared ``models/item/*.json``).

Two kinds of dead weight are removed:

1. **Overlay copies.** Resource-pack overlays merge over the base directory, so
   a file that is byte-identical in ``overlay_1_20_5/`` is pure duplication. The
   only file that genuinely differs is the overlay's font shift, so everything
   else under the overlay directory is dropped.
2. **Unused buttons.** ``--buttons`` lists the icons a brand really uses; every
   other button's texture, item definition and model is dropped, and the shared
   ``items/paper.json`` dispatch table is rewritten to match.

Usage:
    python3 tools/trim-resourcepack.py <in.zip> <out.zip> [--buttons a,b,c]
"""

import argparse
import json
import os
import sys
import zipfile

BASE = ""
OVERLAY = "overlay_1_20_5/"
META = ("pack.mcmeta", "pack.png")


def button_ids(names):
    """Every button id that ships a client item definition."""
    return {n.rsplit("button_", 1)[1][:-5]
            for n in names
            if "/items/button_" in n and n.endswith(".json")}


def prune_dispatch(raw, keep):
    """Drop range_dispatch entries that point at a removed button."""
    doc = json.loads(raw)
    model = doc.get("model", {})
    if model.get("type") != "minecraft:range_dispatch":
        return raw
    kept = []
    for entry in model.get("entries", []):
        target = entry.get("model", {}).get("model", "")
        if target.startswith("minecraft:item/button_") \
                and target.rsplit("button_", 1)[1] not in keep:
            continue
        kept.append(entry)
    model["entries"] = kept
    return json.dumps(doc, indent=2).encode()


def trim(src_path, out_path, keep=None):
    src = zipfile.ZipFile(src_path)
    names = src.namelist()
    all_buttons = button_ids(names)
    keep = all_buttons if keep is None else (set(keep) & all_buttons)

    def rel(name):
        return name[len(OVERLAY):] if name.startswith(OVERLAY) else name

    def is_button_file(name):
        if "/button_" not in name:
            return False
        return name.rsplit("button_", 1)[1].split(".")[0] not in keep

    written, dropped = [], []

    with zipfile.ZipFile(out_path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as out:
        for name in names:
            if is_button_file(name):
                dropped.append((name, "unused button"))
                continue

            if name.startswith(OVERLAY):
                twin = rel(name)
                if twin in names and src.read(name) == src.read(twin):
                    dropped.append((name, "same as base"))
                    continue
                target = name
            else:
                target = name

            if rel(name) == "pack.png" and rel(name) not in META:
                dropped.append((name, "unused"))
                continue

            data = src.read(name)
            if rel(name) == "assets/minecraft/items/paper.json":
                data = prune_dispatch(data, keep)
            out.writestr(target, data)
            written.append(target)

    return written, dropped


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("source")
    ap.add_argument("target")
    ap.add_argument("--buttons", default=None,
                    help="comma separated button ids to keep (default: all)")
    args = ap.parse_args()

    keep = None
    if args.buttons:
        keep = [b.strip() for b in args.buttons.split(",") if b.strip()]

    written, dropped = trim(args.source, args.target, keep)

    before = os.path.getsize(args.source)
    after = os.path.getsize(args.target)
    print(f"kept    {len(written):3d} entries")
    print(f"dropped {len(dropped):3d} entries")
    for name, why in sorted(dropped):
        print(f"   - {name}  ({why})")
    print(f"size    {before} -> {after} bytes "
          f"({100.0 * (before - after) / before:.1f}% smaller)")


if __name__ == "__main__":
    sys.exit(main())
