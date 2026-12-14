#!/usr/bin/env python3
"""Captures the two MagicCarpet close-up shots at close-up FOV 30, 45 and 60 on the shared gallery preset.

    python3 tools/capture_fov_shootout.py [--out DIR] [--gradle-prefix "nomad-heavy --mem 8G --quick --"]

Writes <out>/<shot>__fov<N>.png.
"""
import argparse
import shutil
import subprocess
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
GALLERY_DIR = REPO / "fabric" / "build" / "gallery"
FOVS = (30, 45, 60)
SHOTS = ("bugfix-end-closeup", "bugfix-seam-closeup")


def capture(fov: int, prefix: list[str], out: Path) -> None:
    for shot in SHOTS:
        (GALLERY_DIR / f"{shot}.png").unlink(missing_ok=True)
    command = prefix + [
        "./gradlew", "--no-daemon", ":fabric:captureGallery",
        f"-PgalleryShots={','.join(SHOTS)}", f"-PgalleryCloseupFov={fov}",
    ]
    print(f"== fov {fov}: {' '.join(command)}", flush=True)
    subprocess.run(command, cwd=REPO, check=True)
    for shot in SHOTS:
        source = GALLERY_DIR / f"{shot}.png"
        if not source.is_file():
            sys.exit(f"fov {fov}: the gallery run did not write {source}")
        shutil.copyfile(source, out / f"{shot}__fov{fov}.png")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", type=Path, default=REPO / "build" / "fov-shootout")
    parser.add_argument("--gradle-prefix", default="", help="command put before ./gradlew, for example a heavy-job wrapper")
    parsed = parser.parse_args()
    parsed.out.mkdir(parents=True, exist_ok=True)
    for fov in FOVS:
        capture(fov, parsed.gradle_prefix.split(), parsed.out)
    for shot in SHOTS:
        for fov in FOVS:
            print(parsed.out / f"{shot}__fov{fov}.png")


if __name__ == "__main__":
    main()
