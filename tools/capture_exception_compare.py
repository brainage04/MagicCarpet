#!/usr/bin/env python3
"""Captures the MagicCarpet gallery shots that its two approved exceptions change, once with and once without them.

with-exceptions:        close-up FOV 42, entityDistanceScaling 3.0, entity-broadcast-range-percentage 300
default-fov70-entity1:  close-up FOV 70, entityDistanceScaling 1.0, entity-broadcast-range-percentage 100

Both runs use the shared gallery preset (32 chunks, simulation 8, noon), the same seed and the same shots, so each pair
differs only in the exceptions. Needs a client with a GPU or a virtual display, and Minecraft 26.3's dependencies.

    python3 tools/capture_exception_compare.py [--out DIR] [--shots A,B,C] [--gradle-prefix "nomad-heavy --mem 10G --"]

Prints the PNGs as <out>/<shot>__<variant>.png, with-exceptions first in every pair.
"""
import argparse
import shutil
import subprocess
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
GALLERY_DIR = REPO / "fabric" / "build" / "gallery"
VARIANTS = (("with-exceptions", "true"), ("default-fov70-entity1", "false"))
# The two framed close-ups (FOV 42) and the shot whose farthest carpets sit about 110 to 118 blocks from the camera
# (entityDistanceScaling 3.0): MULTI_SPECTATOR_BACK 62 plus a 48 to 56 block lead (MagicCarpetNaturalGallery.java).
DEFAULT_SHOTS = "bugfix-end-closeup,bugfix-seam-closeup,04-multiplayer-flying-spectator-pov"


def capture(variant: str, exceptions: str, shots: list[str], prefix: list[str], out: Path) -> None:
    for shot in shots:
        (GALLERY_DIR / f"{shot}.png").unlink(missing_ok=True)
    command = prefix + [
        "./gradlew", "--no-daemon", ":fabric:captureGallery",
        f"-PgalleryShots={','.join(shots)}", f"-PgalleryExceptions={exceptions}",
    ]
    print(f"== {variant}: {' '.join(command)}", flush=True)
    subprocess.run(command, cwd=REPO, check=True)
    for shot in shots:
        source = GALLERY_DIR / f"{shot}.png"
        if not source.is_file():
            sys.exit(f"{variant}: the gallery run did not write {source}")
        shutil.copyfile(source, out / f"{shot}__{variant}.png")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", type=Path, default=REPO / "build" / "exception-compare")
    parser.add_argument("--shots", default=DEFAULT_SHOTS)
    parser.add_argument("--gradle-prefix", default="", help="command put before ./gradlew, for example a heavy-job wrapper")
    parsed = parser.parse_args()
    shots = [shot.strip() for shot in parsed.shots.split(",") if shot.strip()]
    if not shots:
        sys.exit("--shots lists no shot")
    parsed.out.mkdir(parents=True, exist_ok=True)
    for variant, exceptions in VARIANTS:
        capture(variant, exceptions, shots, parsed.gradle_prefix.split(), parsed.out)
    for shot in shots:
        for variant, _ in VARIANTS:
            print(parsed.out / f"{shot}__{variant}.png")


if __name__ == "__main__":
    main()
