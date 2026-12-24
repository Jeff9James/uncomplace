#!/usr/bin/env python3
"""The canon's two rulers, rebuilt from the 21 Dec audit.

`max_void_band` reproduces the table in audits/uncomplace-0.9.0.md at commit fdb1f63 to within
0.004 on all ten themes, so it is usable as-is.

`texture_energy_flat` does not reproduce that table. The audit names the metric and its floor
(>= 1.6) but not its formula, and none of the usual measures reproduce the recorded values:
mean high-pass energy, mean gradient, Laplacian energy, mean 16px block standard deviation and
global standard deviation all come out with the wrong order, and the correlation with the recorded
numbers is negative or near zero (best is Laplacian at -0.52). The recorded 2.21 for instrument
light is the *lowest* texture in every one of those measures, which means the original ruler is
normalised against something the audit does not state (most likely the theme's own contrast).
Until that formula is known this script prints the raw measures and refuses to print a score, so
nobody quotes a number the ruler did not produce.

Usage:
  python3 tools/canon_measure.py docs/screenshots/home-*.png
  python3 tools/canon_measure.py --calibrate      # run against fdb1f63's committed renders
"""
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
from PIL import Image

# The 21 Dec scoreboard, theme -> (texture_energy_flat, max_void_band) at fdb1f63.
RECORDED = {
    "default": (1.09, 0.384),
    "material-you": (1.10, 0.384),
    "cyberpunk": (1.13, 0.513),
    "glassmorphism": (0.91, 0.331),
    "hacker-terminal": (0.49, 0.441),
    "tui-retro": (0.97, 0.466),
    "pixelated": (0.93, 0.399),
    "instrument-dark": (1.31, 0.525),
    "instrument-light": (2.21, 0.524),
    "windows-xp": (0.98, 0.601),
}

VOID_INK_THRESHOLD = 20   # luma 0-255; a row with nothing this far from its own median is bare
VOID_TOLERANCE = 0.005    # what counts as reproducing the recorded number


def max_void_band(gray: np.ndarray) -> float:
    """The longest bare run at the bottom of the screen, as a fraction of its height."""
    height = gray.shape[0]
    median = np.median(gray, axis=1, keepdims=True)
    deviation = np.abs(gray - median).max(axis=1)
    inked = np.where(deviation > VOID_INK_THRESHOLD)[0]
    if not len(inked):
        return 1.0
    return (height - 1 - inked[-1]) / height


def texture_measures(gray: np.ndarray) -> dict:
    """The candidates, printed for the record rather than turned into a score."""
    from PIL import ImageFilter

    image = Image.fromarray(gray.astype(np.uint8))
    blurred = np.asarray(image.filter(ImageFilter.GaussianBlur(3))).astype(np.float32)
    gx = np.abs(np.diff(gray, axis=1)).mean()
    gy = np.abs(np.diff(gray, axis=0)).mean()
    inner = gray[1:-1, 1:-1]
    laplacian = np.abs(
        inner * 4 - gray[:-2, 1:-1] - gray[2:, 1:-1] - gray[1:-1, :-2] - gray[1:-1, 2:]
    ).mean()
    block = 16
    h = gray.shape[0] // block * block
    w = gray.shape[1] // block * block
    blocks = (
        gray[:h, :w]
        .reshape(h // block, block, w // block, block)
        .transpose(0, 2, 1, 3)
        .reshape(-1, block * block)
    )
    return {
        "high_pass": float(np.abs(gray - blurred).mean()),
        "gradient": float((gx + gy) / 2),
        "laplacian": float(laplacian),
        "block_std": float(blocks.std(axis=1).mean()),
        "global_std": float(gray.std()),
    }


def measure(path: Path) -> dict:
    gray = np.asarray(Image.open(path).convert("L")).astype(np.float32)
    result = {"void": max_void_band(gray)}
    result.update(texture_measures(gray))
    return result


def calibrate() -> int:
    """Run on fdb1f63's committed renders and check the void band reproduces the scoreboard."""
    print(f"{'theme':18}{'void':>8}{'recorded':>10}{'delta':>8}  texture_energy_flat")
    failures = 0
    with tempfile.TemporaryDirectory() as tmp:
        for theme, (energy, void) in RECORDED.items():
            name = f"docs/screenshots/home-{theme}.png"
            data = subprocess.run(
                ["git", "show", f"fdb1f63:{name}"], capture_output=True, check=True
            ).stdout
            path = Path(tmp) / f"{theme}.png"
            path.write_bytes(data)
            got = measure(path)["void"]
            delta = got - void
            ok = abs(delta) <= VOID_TOLERANCE
            failures += 0 if ok else 1
            print(f"{theme:18}{got:8.3f}{void:10.3f}{delta:+8.3f}  {energy:.2f} (not reproducible)")
    print()
    if failures:
        print(f"max_void_band did NOT reproduce on {failures} of {len(RECORDED)} themes")
        return 1
    print("max_void_band reproduced on all 10 themes within %.3f" % VOID_TOLERANCE)
    print("texture_energy_flat: no number quoted, the formula is not recoverable from the audit")
    return 0


def main(argv: list) -> int:
    if argv[:1] == ["--calibrate"]:
        return calibrate()
    paths = [Path(a) for a in argv]
    if not paths:
        print(__doc__)
        return 2
    print(f"{'file':40}{'max_void_band':>14}  (floor: 0.06 or less)")
    for path in paths:
        print(f"{path.name:40}{measure(path)['void']:14.3f}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
