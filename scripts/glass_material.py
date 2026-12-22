"""The glass material, drawn in numpy: the same maths LiquidGlass.kt runs in its shader.

A reference renderer is only worth having if it draws what the app draws, so this is the shader's
geometry line for line: a signed distance to the rounded rect, a rim that fades over the material's
thickness, the backdrop sampled at an offset along the shape's own normal, a per-channel split on
that offset, a tint taken from the wallpaper under the shape, and a rim lit from one side.
"""
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

S = 2  # dp -> px

# Every glass shape and every label plate drawn in the current process, so a measurement can go
# back and look at them.
DRAWN = []
PLATES = []

GLASS_DEFAULTS = {
    'enabled': False,
    'cornerRadiusDp': 26.0,
    'insetDp': 6.0,
    'thicknessDp': 9.0,
    'bendDp': 11.0,
    'splitDp': 1.2,
    'tintAmount': 0.16,
    'tintSaturation': 0.35,
    'specular': 0.6,
    'counter': 0.25,
    'haze': 0.1,
    'shade': 0.12,
    'lightX': -0.7,
    'lightY': -0.7,
    'dock': True,
    'glyphScale': 0.58,
}


def glass_of(theme):
    """The material in force: the theme's own numbers, with every missing one filled."""
    merged = dict(GLASS_DEFAULTS)
    merged.update(theme.d.get('glass', {}) or {})
    return merged


def sd_round_rect(qx, qy, w, h, r):
    """Signed distance to a rounded rectangle centred on the origin: negative inside."""
    ax = np.abs(qx) - (w * 0.5 - r)
    ay = np.abs(qy) - (h * 0.5 - r)
    outside = np.hypot(np.maximum(ax, 0.0), np.maximum(ay, 0.0))
    return outside + np.minimum(np.maximum(ax, ay), 0.0) - r


def bilinear(arr, sx, sy):
    """The backdrop sampled at fractional coordinates, the way the shader samples its child."""
    h, w = arr.shape[:2]
    x0 = np.floor(sx)
    y0 = np.floor(sy)
    fx = (sx - x0)[..., None]
    fy = (sy - y0)[..., None]
    x0 = np.clip(x0, 0, w - 1).astype(np.int32)
    y0 = np.clip(y0, 0, h - 1).astype(np.int32)
    x1 = np.clip(x0 + 1, 0, w - 1)
    y1 = np.clip(y0 + 1, 0, h - 1)
    return (
        arr[y0, x0] * (1 - fx) * (1 - fy)
        + arr[y0, x1] * fx * (1 - fy)
        + arr[y1, x0] * (1 - fx) * fy
        + arr[y1, x1] * fx * fy
    )


def adaptive_tint(region, saturation):
    """The wallpaper's own colour under the shape, pulled to its brightness. Mirrors the Kotlin."""
    mean = region.reshape(-1, 3).mean(axis=0) if region.size else np.array([20.0, 20.0, 20.0])
    lum = 0.2126 * mean[0] + 0.7152 * mean[1] + 0.0722 * mean[2]
    return np.clip(lum + (mean - lum) * saturation, 0, 255)


def relative_luminance(rgb):
    """WCAG relative luminance of an sRGB colour given as 0..1 channels."""
    def channel(value):
        value = max(0.0, min(1.0, value))
        return value / 12.92 if value <= 0.03928 else ((value + 0.055) / 1.055) ** 2.4
    return 0.2126 * channel(rgb[0]) + 0.7152 * channel(rgb[1]) + 0.0722 * channel(rgb[2])


def contrast_ratio(a, b):
    """The contrast ratio between two colours given as 0..1 channels, from 1 to 21."""
    first, second = relative_luminance(a), relative_luminance(b)
    lighter, darker = max(first, second), min(first, second)
    return (lighter + 0.05) / (darker + 0.05)


def label_plate(region, saturation, target_luminance=0.09):
    """The colour a label's plate takes from the wallpaper: the tint, darkened to a floor.

    White on the plate then clears a contrast floor whatever the wallpaper is doing behind it,
    which is what makes a name readable over the bright part of a photograph and not only over
    its average.
    """
    tint = adaptive_tint(region, saturation) / 255.0
    luminance = relative_luminance(tint)
    scale = 0.0 if luminance <= 0.0001 else min(1.0, target_luminance / luminance)
    return np.clip(tint * scale, 0.0, 1.0)


def draw_label_plate(img, backdrop, x_dp, y_dp, w_dp, h_dp, region_rect, mat,
                     radius_dp=10.0, pad_dp=6.0, soft_dp=4.0, alpha=0.92):
    """A ground under one name: the glass material's tint for the tile it belongs to.

    A ground, not a chip. The fill is the same strength where the letters are, and its edge is
    blurred out over [soft_dp], so it sits under the name instead of framing it. The blur costs no
    contrast: the rect is grown by [pad_dp] first, so the soft edge is spent on that padding and
    every glyph still sits on fill at full strength.
    """
    x, y = int(round(x_dp * S)), int(round(y_dp * S))
    w, h = int(round(w_dp * S)), int(round(h_dp * S))
    rx, ry, rw, rh = region_rect
    region = backdrop[int(ry):int(ry + rh), int(rx):int(rx + rw)]
    colour = label_plate(region, mat['tintSaturation'])
    pad = int(round(pad_dp * S))
    layer = Image.new('RGBA', (w + 2 * pad, h + 2 * pad), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.rounded_rectangle(
        [pad, pad, pad + w - 1, pad + h - 1],
        radius=radius_dp * S,
        fill=(int(colour[0] * 255), int(colour[1] * 255), int(colour[2] * 255), int(255 * alpha)),
    )
    layer = layer.filter(ImageFilter.GaussianBlur(soft_dp * S))
    img.alpha_composite(layer, (x - pad, y - pad))
    PLATES.append({
        'x': x, 'y': y, 'w': w, 'h': h, 'colour': colour, 'pad': pad, 'alpha': alpha,
    })
    return colour


def normalise_light(mat):
    lx, ly = float(mat['lightX']), float(mat['lightY'])
    length = (lx * lx + ly * ly) ** 0.5
    if length < 1e-4:
        return -0.7071, -0.7071
    return lx / length, ly / length


def glass_field(x_dp, y_dp, w_dp, h_dp, radius_dp, mat, offset=0.0):
    """Everything the shader computes for one shape, as arrays. Used to draw and to measure."""
    x = int(round(x_dp * S))
    y = int(round(y_dp * S))
    w = max(1, int(round(w_dp * S)))
    h = max(1, int(round(h_dp * S)))
    r = max(0.0, radius_dp * S)
    xs = np.arange(x, x + w, dtype=np.float64) + 0.5 + offset
    ys = np.arange(y, y + h, dtype=np.float64) + 0.5 + offset
    X, Y = np.meshgrid(xs, ys)
    qx = X - (x + w * 0.5)
    qy = Y - (y + h * 0.5)
    d = sd_round_rect(qx, qy, w, h, r)
    thickness = max(0.001, mat['thicknessDp'] * S)
    inside = np.maximum(-d, 0.0)
    t = np.clip(inside / thickness, 0.0, 1.0)
    rim = (1.0 - t) ** 2
    gy, gx = np.gradient(d)
    length = np.hypot(gx, gy)
    length[length < 1e-4] = 1.0
    nx = gx / length
    ny = gy / length
    return {
        'x': x, 'y': y, 'w': w, 'h': h, 'r': r,
        'X': X, 'Y': Y, 'd': d, 'rim': rim, 'nx': nx, 'ny': ny,
        'coverage': np.clip(0.5 - d, 0.0, 1.0),
    }


def glass_body(backdrop, f, mat):
    """The colour of the glass at every pixel of its field, before it is composited.

    Kept apart from the compositing so the same function can be asked for the body twice: once with
    the material as the theme describes it, and once with the bend turned off. A measurement can
    then say which of the two the rendered pixels follow, which is the only way to show that the
    refraction reached the image rather than staying in the code.
    """
    bend = mat['bendDp'] * S
    split = mat['splitDp'] * S
    push = bend * f['rim']
    fringe = split * f['rim']

    def sample(extra):
        return bilinear(backdrop, f['X'] + f['nx'] * (push + extra),
                        f['Y'] + f['ny'] * (push + extra))

    red = sample(fringe)
    green = sample(np.zeros_like(fringe))
    blue = sample(-fringe)
    refracted = np.stack([red[..., 0], green[..., 1], blue[..., 2]], axis=-1)

    region = backdrop[f['y']:f['y'] + f['h'], f['x']:f['x'] + f['w']]
    tint = adaptive_tint(region, mat['tintSaturation'])
    body = refracted * (1.0 - mat['tintAmount']) + tint * mat['tintAmount'] + 0.02 * 255.0

    # The material itself, near the rim: light scatters at the edge of glass, so the edge carries a
    # milky band the middle does not have. Without it a clear tile reads as a lens and not as a
    # piece of anything.
    haze = f['rim'] * mat['haze']
    milky = tint * 0.5 + 255.0 * 0.5
    body = body * (1.0 - haze[..., None]) + milky * haze[..., None]

    lx, ly = normalise_light(mat)
    facing = f['nx'] * lx + f['ny'] * ly
    # The side the light does not reach is where the material shows its thickness: a soft shade
    # just inside the far rim.
    shade = np.clip(-facing, 0.0, 1.0) ** 1.5 * f['rim'] * mat['shade']
    body = body * (1.0 - shade[..., None])
    shine = np.clip(facing, 0.0, 1.0) ** 2 * f['rim'] ** 1.5 * mat['specular']
    shine_back = np.clip(-facing, 0.0, 1.0) ** 3 * f['rim'] ** 1.5 * mat['counter']
    body = body * (1.0 - 0.55 * shine[..., None]) + 255.0 * shine[..., None]
    body = body * (1.0 - 0.45 * shine_back[..., None]) + 255.0 * shine_back[..., None] * 0.55
    return np.clip(body, 0.0, 255.0)


def draw_glass_shadow(img, x_dp, y_dp, w_dp, h_dp, radius_dp, mat):
    """The contact shadow: a piece of glass darkens the wallpaper under it and just past its edge."""
    if mat.get('shadow', 0.0) <= 0.0:
        return
    x, y = int(round(x_dp * S)), int(round(y_dp * S))
    w, h = int(round(w_dp * S)), int(round(h_dp * S))
    pad = int(14 * S)
    layer = Image.new('RGBA', (w + 2 * pad, h + 2 * pad), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.rounded_rectangle([pad, pad, pad + w, pad + h], radius=radius_dp * S,
                        fill=(0, 0, 0, int(255 * mat['shadow'])))
    layer = layer.filter(ImageFilter.GaussianBlur(5 * S))
    # The shadow falls below the glass, not above it: cropping everything above the pod's own top
    # edge keeps it off the row above, whose label would otherwise read grey against a bright
    # backdrop. A contact shadow with light from above has nothing above its own edge.
    layer = layer.crop((0, pad, layer.size[0], layer.size[1]))
    img.alpha_composite(layer, (max(0, x - pad), max(0, y + int(3 * S))),
                        (max(0, pad - x), 0))


def draw_glass(img, backdrop, x_dp, y_dp, w_dp, h_dp, radius_dp, mat):
    """Draws one shape of the material over `img`, sampling `backdrop` (the wallpaper) for its body."""
    draw_glass_shadow(img, x_dp, y_dp, w_dp, h_dp, radius_dp, mat)
    f = glass_field(x_dp, y_dp, w_dp, h_dp, radius_dp, mat)
    DRAWN.append({'x': f['x'], 'y': f['y'], 'w': f['w'], 'h': f['h'], 'radius': f['r']})
    cov = f['coverage']
    if cov.max() <= 0.0:
        return None
    body = glass_body(backdrop, f, mat)
    base = np.asarray(img.convert('RGB'), dtype=np.float64)
    # A shape can hang over the edge of the canvas, and a control at the foot of a screen does.
    # Only the part that lands on the image is composited.
    y0 = max(0, f['y'])
    x0 = max(0, f['x'])
    y1 = min(img.size[1], f['y'] + f['h'])
    x1 = min(img.size[0], f['x'] + f['w'])
    if y1 <= y0 or x1 <= x0:
        return f
    body = body[y0 - f['y']:y1 - f['y'], x0 - f['x']:x1 - f['x']]
    cov = cov[y0 - f['y']:y1 - f['y'], x0 - f['x']:x1 - f['x']]
    under = base[y0:y1, x0:x1]
    out = under * (1.0 - cov[..., None]) + body * cov[..., None]
    img.paste(Image.fromarray(np.clip(out, 0, 255).astype(np.uint8)), (x0, y0))
    return f


def draw_glyph(img, x_dp, y_dp, side_dp, app, corner_radius_dp):
    """The app's own artwork inside a glass shape, at the radius the shape gives it."""
    name, colour, kind = app
    side = int(round(side_dp * S))
    x, y = int(round(x_dp * S)), int(round(y_dp * S))
    tile = Image.new('RGBA', (side, side), (0, 0, 0, 0))
    d = ImageDraw.Draw(tile)
    r = max(0.0, corner_radius_dp * S)
    if kind == 'circle':
        d.ellipse([0, 0, side - 1, side - 1], fill=colour + (255,))
    elif r <= 0:
        d.rectangle([0, 0, side - 1, side - 1], fill=colour + (255,))
    else:
        d.rounded_rectangle([0, 0, side - 1, side - 1], radius=r, fill=colour + (255,))
    img.alpha_composite(tile, (x, y))


def detail_wallpaper(width_px, height_px, seed=7):
    """A wallpaper with edges in it, because refraction is invisible on a flat ground.

    Fine straight lines are what a lens shows: they kink where the glass bends them and run true
    where it does not. A soft gradient would bend too and nobody could see it. The ground is deep
    and the lines are bright, so the edges the glass bends are the brightest thing on the screen
    after the glass itself.
    """
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:height_px, 0:width_px].astype(np.float64)
    # Multi-colour, but at a depth a white label can be read on: hue sweeps across and down,
    # saturation stays under 0.75, and brightness runs from a deep edge to a lit corner.
    hue = (x / width_px) * 320.0 + (y / height_px) * 60.0
    sat = 0.66 - 0.18 * (y / height_px)
    val = 0.34 + 0.42 * (1.0 - abs(x / width_px - 0.42)) * (1.0 - 0.45 * (y / height_px))
    hh = (hue % 360.0) / 60.0
    i = np.floor(hh).astype(np.int32) % 6
    f = hh - np.floor(hh)
    p = val * (1 - sat)
    q = val * (1 - sat * f)
    t = val * (1 - sat * (1 - f))
    r = np.choose(i, [val, q, p, p, t, val])
    g = np.choose(i, [t, val, val, q, p, p])
    b = np.choose(i, [p, p, t, val, val, q])
    img = np.stack([r, g, b], axis=-1) * 255.0

    # Two families of fine rules, so an edge crosses the glass at an angle as well as square. The
    # bright line and the dark line sit next to each other: that pair is what a lens has to bend.
    for step, bright in ((30, 0.7), (44, 0.45)):
        cols = np.arange(width_px) % step
        img = np.where(((cols < 2)[None, :])[..., None], img * (1 - bright) + 255.0 * bright, img)
        img = np.where(((cols >= step - 2)[None, :])[..., None], img * 0.35, img)
        rows = np.arange(height_px) % step
        img = np.where(((rows < 2)[:, None])[..., None], img * (1 - bright * 0.7) +
                       255.0 * bright * 0.7, img)
        img = np.where(((rows >= step - 2)[:, None])[..., None], img * 0.5, img)

    # Broad discs, near-black to near-white, so the glass has big soft areas to bend as well.
    for cx, cy, rad, tint in (
        (0.16, 0.2, 0.19, (255, 214, 92)),
        (0.8, 0.14, 0.15, (26, 40, 120)),
        (0.64, 0.44, 0.23, (240, 70, 150)),
        (0.1, 0.6, 0.21, (18, 168, 200)),
        (0.88, 0.72, 0.17, (245, 245, 245)),
        (0.4, 0.9, 0.22, (12, 12, 26)),
        (0.5, 0.28, 0.12, (250, 250, 235)),
    ):
        dx = x / width_px - cx
        dy = y / height_px - cy
        dist = np.hypot(dx, dy) / rad
        disc = np.clip(1.0 - dist, 0.0, 1.0)[..., None] ** 0.35
        img = img * (1 - disc * 0.88) + np.array(tint, dtype=np.float64) * disc * 0.88

    img = img + rng.normal(0.0, 4.0, img.shape)
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).convert('RGBA')
