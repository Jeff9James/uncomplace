"""What a veil did to the screen, in numbers.

"He saw no effect" is a claim a frame can settle and an argument cannot. This compares the screen
before a veil with the screen under it and prints three numbers:

  mean     mean luminance of the whole frame, 0 to 255
  drop     how much darker the frame got, in luminance and per cent
  stripes  the row-to-row luminance modulation: a stripe overlay makes alternating rows differ,
           so this jumps. A flat dim, or nothing at all, leaves it where it was.

Usage:
  python3 scripts/veil_measure.py before.png after.png
"""
import sys

import numpy as np
from PIL import Image


def load(path):
    return np.asarray(Image.open(path).convert('RGB')).astype(float) @ [0.2126, 0.7152, 0.0722]


def stripe_modulation(lum):
    """Mean absolute difference between neighbouring rows, which stripes make large."""
    rows = lum.mean(axis=1)
    return float(np.abs(np.diff(rows)).mean())


def body(lum):
    """The frame without the system navigation strip along the bottom.

    The bar is drawn by the platform above any app overlay, so a perfect black-out still carries a
    bright strip of it: 17 luminance on a frame whose every other row is zero. Measured whole, that
    strip reads as a dim rather than a black-out, which is the wrong answer about the right frame.
    """
    return lum[: int(lum.shape[0] * 0.88)]


def main(before, after):
    a, b = body(load(before)), body(load(after))
    if a.shape != b.shape:
        print(f"different sizes: {a.shape} and {b.shape}; compare frames of the same screen")
        return 2
    ma, mb = float(a.mean()), float(b.mean())
    sa, sb = stripe_modulation(a), stripe_modulation(b)
    print(f"before: mean {ma:.1f}, row modulation {sa:.2f}")
    print(f"after:  mean {mb:.1f}, row modulation {sb:.2f}")
    print(f"drop:   {ma - mb:+.1f} luminance ({(ma - mb) / max(ma, 1) * 100:+.0f} per cent)")
    print(f"stripes: {sb - sa:+.2f} row-to-row")
    if mb < ma * 0.35:
        print("verdict: the screen was blacked out")
    elif sb > sa * 2 and sb > 0.8:
        print("verdict: stripes are on the screen")
    elif mb < ma * 0.98:
        print("verdict: the screen dimmed, but nothing stripe-shaped arrived")
    else:
        print("verdict: the screen is unchanged; the overlay is not drawing")
    return 0


if __name__ == '__main__':
    if len(sys.argv) != 3:
        print(__doc__)
        sys.exit(2)
    sys.exit(main(sys.argv[1], sys.argv[2]))
