#!/usr/bin/env python3
"""Regenerate libs/perf/MANIFEST.json from the jars in libs/perf/.

The manifest is the record of which performance mods (and exactly which
versions) are bundled Jar-in-Jar inside timesmp.jar. libs/perf/*.jar is what
actually ends up in the jar; this file makes that set readable, reviewable in
a diff, and verifiable at build time.

Usage:
    python3 tools/perf-manifest.py           # rewrite the manifest
    python3 tools/perf-manifest.py --check    # exit 1 if it is out of date

The Gradle build runs the same comparison (see the verifyPerfManifest task), so
a forgotten update fails CI instead of shipping an unrecorded version bump.
"""
import hashlib
import json
import os
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PERF_DIR = os.path.join(ROOT, "libs", "perf")
MANIFEST = os.path.join(PERF_DIR, "MANIFEST.json")

PURPOSE = "Performance mods bundled Jar-in-Jar inside timesmp.jar (libs/perf/*.jar)."
HOW_TO_UPDATE = (
    "Replace the jar in libs/perf/, run `python3 tools/perf-manifest.py` to "
    "refresh this file, then `./gradlew build`. The build fails if a jar here "
    "is not listed, if a listed file is missing, or if a sha256/version "
    "differs from this file."
)


def read_mod(path):
    """Returns the manifest entry for one jar."""
    with open(path, "rb") as fh:
        raw = fh.read()
    with zipfile.ZipFile(path) as z:
        meta = json.loads(z.read("fabric.mod.json"))
    return {
        "id": meta.get("id"),
        "version": str(meta.get("version")),
        "file": os.path.basename(path),
        "sha256": hashlib.sha256(raw).hexdigest(),
        "bytes": len(raw),
        "environment": meta.get("environment", "*"),
    }


def build_doc():
    names = sorted(n for n in os.listdir(PERF_DIR) if n.endswith(".jar"))
    mods = [read_mod(os.path.join(PERF_DIR, n)) for n in names]
    return {
        "purpose": PURPOSE,
        "minecraft": "26.3",
        "updated": "2026-12-16",
        "howToUpdate": HOW_TO_UPDATE,
        "mods": mods,
    }


def main():
    doc = build_doc()
    text = json.dumps(doc, indent=2) + "\n"
    if "--check" in sys.argv:
        try:
            current = open(MANIFEST, encoding="utf-8").read()
        except FileNotFoundError:
            print("libs/perf/MANIFEST.json is missing", file=sys.stderr)
            return 1
        if current != text:
            print(
                "libs/perf/MANIFEST.json is out of date; "
                "run: python3 tools/perf-manifest.py",
                file=sys.stderr,
            )
            return 1
        print(f"perf manifest ok ({len(doc['mods'])} mods)")
        return 0
    with open(MANIFEST, "w", encoding="utf-8") as fh:
        fh.write(text)
    print(f"wrote {MANIFEST} ({len(doc['mods'])} mods)")
    for m in doc["mods"]:
        print(f"  {m['id']:26} {m['version']:30} {m['sha256'][:16]}…")
    return 0


if __name__ == "__main__":
    sys.exit(main())
