"""The Liquid Glass theme's own ground, drawn in numpy.

The panes are a lens: they displace what is behind them. A smooth gradient behind them has nothing
to displace, so the material reads as a flat tint no matter how correct the shader is. This draws a
ground with one strong bright-to-dark boundary, the horizon, crossing the band the cards sit over,
plus ripples and grain, and it is small enough to ship inside the APK.

Run:  python3 scripts/make_ground.py app/src/main/assets/themes/grounds/liquid-glass.jpg
"""
import sys

import numpy as np
from PIL import Image

W, H = 540, 1200


def main(path):
    rng = np.random.default_rng(7)
    y = np.linspace(0.0, 1.0, H)[:, None]
    x = np.linspace(0.0, 1.0, W)[None, :]

    horizon = 0.60
    # Sky: indigo at the top, rose at the horizon.
    sky_top = np.array([24, 26, 54], float)
    sky_low = np.array([196, 128, 126], float)
    t = np.clip(y / horizon, 0, 1) ** 1.6
    img = sky_top + (sky_low - sky_top) * t
    img = np.broadcast_to(img[:, None, :], (H, W, 3)).copy()

    # Sun low over the water, with a wide glow that the panes will have to bend.
    sun_y, sun_x = 0.585, 0.42
    d = np.hypot((x - sun_x) * 1.0, (y - sun_y) * 0.75)
    glow = np.exp(-(d / 0.30) ** 2) * 0.85 + np.exp(-(d / 0.09) ** 2) * 1.2
    img = img + glow[..., None] * np.array([120, 96, 40], float)

    # Stars, only where the sky is still dark.
    stars = (rng.random((H, W)) > 0.9993).astype(float)
    stars *= (y < horizon * 0.55)
    img = img + stars[..., None] * 150

    # Two hill ridges, the far one lighter, both with a noisy edge.
    ridge = np.zeros((H, W), float)
    for amp, freq, phase, base, colour in (
        (0.055, 2.1, 0.4, 0.545, np.array([70, 56, 78], float)),
        (0.075, 1.3, 2.2, 0.560, np.array([38, 32, 52], float)),
    ):
        edge = base + amp * np.sin(x * freq * 2 * np.pi + phase) + 0.012 * np.sin(x * 9.1 + phase)
        mask = (y > edge).astype(float)
        mask = np.clip(mask + 0.0, 0, 1)
        img = img * (1 - mask[..., None]) + colour * mask[..., None]

    # Water below the horizon: darker, with fine ripples and a bright column under the sun.
    water = (y > horizon).astype(float)
    water_colour = np.array([26, 30, 52], float)
    ripple = (np.sin(y * 420 + np.sin(x * 26) * 1.6) * 0.5 + 0.5) ** 2
    column = np.exp(-((x - sun_x) / 0.10) ** 2) * np.exp(-(y - horizon) / 0.22)
    water_rgb = (
        water_colour[None, None, :]
        + ripple[..., None] * np.array([16, 14, 10], float)
        + column[..., None] * np.array([150, 116, 70], float)
    )
    img = img * (1 - water[..., None]) + water_rgb * water[..., None]

    # Grain, so the blur has something to average and the lens edge is not a clean line.
    img = img + rng.normal(0, 3.4, (H, W, 1))

    img = np.clip(img, 0, 255).astype(np.uint8)
    out = Image.fromarray(img, 'RGB')
    out.save(path, 'JPEG', quality=62, optimize=True, progressive=False)
    print(path, out.size, 'bytes', __import__('os').path.getsize(path))


if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else 'ground.jpg')
