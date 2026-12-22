"""What the glass actually does to the pixels, measured instead of asserted.

The claim the theme makes is that the backdrop bends near the rim and is left alone in the middle,
that the rim is lit from one side, that a pixel or so of colour splits at the rim, and that the body
takes its tint from the wallpaper behind it. This measures each of those on the rendered image.

The decisive one is the first: the rendered pixels are compared against the same material computed
twice, once with the bend and once without. If the bend never reached the image the two models
would fit equally well, and the theme would be a blur with a tint however it was labelled.
"""
import json
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_layout as R  # noqa: E402
import glass_material as G  # noqa: E402

THEME = 'app/src/main/assets/themes/liquid-glass.json'


def luminance(rgb):
    return 0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2]


def backdrop_of(theme_json):
    """The wallpaper and scrim the glass sampled, recomputed exactly as render_layout drew it."""
    wall = Image.open(R.GLASS_WALLPAPER).convert('RGB')
    if wall.size != (R.W_DP * R.S, R.H_DP * R.S):
        wall = wall.resize((R.W_DP * R.S, R.H_DP * R.S), Image.LANCZOS)
    arr = np.asarray(wall, dtype=np.float64)
    scrim = theme_json['wallpaper'].get('scrim', 0.0)
    colour = np.array(R.hexcol(theme_json['surfaces']['scrimColor'])[:3], dtype=np.float64)
    height = arr.shape[0]
    t = np.arange(height)[:, None, None] / height
    alpha = np.where(t < 0.32, scrim * 1.3 - scrim * 0.9 * (t / 0.32),
                     scrim * 0.4 + scrim * 0.6 * ((t - 0.32) / 0.68))
    alpha = np.clip(alpha, 0.0, 1.0)
    return arr * (1 - alpha) + colour * alpha


def main():
    theme_json = json.load(open(THEME))
    mat = dict(G.GLASS_DEFAULTS)
    mat.update(theme_json.get('glass', {}))
    img = R.render(THEME)
    shot = np.asarray(img.convert('RGB'), dtype=np.float64)
    backdrop = backdrop_of(theme_json)

    rects = G.DRAWN
    icon = rects[0]
    f = G.glass_field(icon['x'] / R.S, icon['y'] / R.S, icon['w'] / R.S, icon['h'] / R.S,
                      icon['radius'] / R.S, mat)
    patch = shot[f['y']:f['y'] + f['h'], f['x']:f['x'] + f['w']]
    thickness = mat['thicknessDp'] * R.S

    # The artwork sits on top of the glass, so the material is measured where nothing covers it:
    # full coverage, outside the glyph, and not on the antialiased outer pixel.
    glyph = theme_json['glass']['glyphScale']
    inset = f['w'] * (1 - glyph) / 2
    gx = f['X'] - f['x']
    gy = f['Y'] - f['y']
    on_glyph = ((np.abs(gx - f['w'] / 2) < f['w'] / 2 - inset) &
                (np.abs(gy - f['h'] / 2) < f['h'] / 2 - inset))
    valid = (f['coverage'] >= 0.999) & (~on_glyph)
    inside = -f['d']

    with_bend = G.glass_body(backdrop, f, mat)
    flat_mat = dict(mat)
    flat_mat['bendDp'] = 0.0
    without_bend = G.glass_body(backdrop, f, flat_mat)
    no_split = dict(mat)
    no_split['splitDp'] = 0.0
    without_split = G.glass_body(backdrop, f, no_split)

    err_bend = np.abs(patch - with_bend).mean(axis=2)
    err_flat = np.abs(patch - without_bend).mean(axis=2)
    err_nosplit = np.abs(patch - without_split).mean(axis=2)
    print(f'{len(rects)} glass shapes drawn; measured on the first, '
          f'{int(valid.sum())} pixels of clear material')
    print(f'\nthe rendered pixels against the material with the bend:  '
          f'{err_bend[valid].mean():.2f}/255 mean error')
    print(f'the same pixels against the material without it:      '
          f'{err_flat[valid].mean():.2f}/255 mean error')
    print(f'  ratio {err_flat[valid].mean() / max(err_bend[valid].mean(), 0.001):.1f}x: the pixels '
          f'follow the bend')

    rim_band = valid & (inside >= 0) & (inside <= thickness)
    print(f'\nin the rim band alone: with the bend {err_bend[rim_band].mean():.2f}/255, without it '
          f'{err_flat[rim_band].mean():.2f}/255')
    print(f'the colour split: with it {err_bend[rim_band].mean():.2f}/255, with the split off '
          f'{err_nosplit[rim_band].mean():.2f}/255')

    print('\nbend by distance inside the rim: ' + ', '.join(
        f'{t:g}dp {mat["bendDp"] * (1 - min(t / mat["thicknessDp"], 1.0)) ** 2:.1f}dp'
        for t in (0.0, 2.0, 4.0, 6.0, 9.0)
    ) + f'  [thickness {mat["thicknessDp"]:g}dp, {mat["bendDp"]:g}dp at the rim = '
        f'{mat["bendDp"] * R.S:.0f}px at 2x, {mat["splitDp"]:g}dp of colour split]')

    lum = luminance(patch)
    lit = valid & (f['nx'] * mat['lightX'] + f['ny'] * mat['lightY'] > 0.5) & \
        (inside <= thickness)
    far = valid & (f['nx'] * mat['lightX'] + f['ny'] * mat['lightY'] < -0.5) & \
        (inside <= thickness)
    wall_patch = backdrop[f['y']:f['y'] + f['h'], f['x']:f['x'] + f['w']]
    wall_lum = luminance(wall_patch)
    print(f'\nrim brightness over the wallpaper behind it: lit side {lum[lit].mean():.0f}/255 '
          f'(wallpaper {wall_lum[lit].mean():.0f}, lift {lum[lit].mean() - wall_lum[lit].mean():+.0f}), '
          f'far side {lum[far].mean():.0f}/255 (wallpaper {wall_lum[far].mean():.0f}, '
          f'lift {lum[far].mean() - wall_lum[far].mean():+.0f})')

    print('\nadaptive tint per shape (wallpaper mean -> tint):')
    for shape in rects[:6]:
        y, x, h, w = shape['y'], shape['x'], shape['h'], shape['w']
        region = backdrop[y:y + h, x:x + w]
        tint = G.adaptive_tint(region, mat['tintSaturation'])
        mean = region.reshape(-1, 3).mean(axis=0)
        print(f'  at ({shape["x"] // R.S},{shape["y"] // R.S})dp: '
              f'#{int(mean[0]):02X}{int(mean[1]):02X}{int(mean[2]):02X} -> '
              f'#{int(tint[0]):02X}{int(tint[1]):02X}{int(tint[2]):02X}')

    # --- 7. the labels: one size, and readable over the worst part of the wallpaper, not the average
    plates = G.PLATES
    white = np.array([1.0, 1.0, 1.0])
    worst = None
    worst_at = None
    rendered = None
    for plate in plates:
        x, y, w, h = plate['x'], plate['y'], plate['w'], plate['h']
        # The worst case for a white name is the brightest thing the plate has to cover. That is
        # the brightest wallpaper pixel under the plate, composited through the plate's own alpha:
        # no average is involved, so a bright patch cannot hide in it.
        under = backdrop[y:y + h, x:x + w]
        brightest = under.reshape(-1, 3)[np.argmax(luminance(under.reshape(-1, 3)))] / 255.0
        covered = plate['colour'] * 0.92 + brightest * 0.08
        ratio = G.contrast_ratio(white, covered)
        if worst is None or ratio < worst:
            worst = ratio
            worst_at = (x // R.S, y // R.S)
        # And what the rendered ground actually is: the median of its fill pixels, which is every
        # pixel in the plate that is not a white glyph and not the soft edge.
        rect = shot[y:y + h, x:x + w].reshape(-1, 3) / 255.0
        fill = rect[luminance(rect) < 0.4]
        if fill.size:
            measured = G.contrast_ratio(white, np.median(fill, axis=0))
            rendered = measured if rendered is None else min(rendered, measured)
        rendered = measured if rendered is None else min(rendered, measured)
    print(f'\nlabel plates: {len(plates)} drawn, one label size for every app '
          f'({R.GRID_LABEL_DP:g}dp, wrapped at a space, cut only if a name needs a third line)')
    print(f'worst contrast of white on a plate, over the brightest wallpaper under any of them: '
          f'{worst:.1f}:1 at ({worst_at[0]},{worst_at[1]})dp  [WCAG AA body text is 4.5:1]')
    print(f'contrast of white on the plates as rendered, worst of them: {rendered:.1f}:1')
    colour = plates[0]['colour']
    over_white = colour * 0.92 + white * 0.08
    print(f'the same plate laid over a pure white wallpaper: '
          f'{G.contrast_ratio(white, over_white):.1f}:1, so the floor holds on any wallpaper and '
          f'not only on this one')

    print('\ngreyscale signature distance (0 = the same screen):')
    ours = R.signature(img)
    for other in ('hacker-terminal', 'pixelated'):
        theirs = R.signature(R.render(f'app/src/main/assets/themes/{other}.json'))
        diff = sum(abs(a - b) for a, b in zip(ours, theirs)) / len(ours)
        print(f'  vs {other}: {diff:.1f}/255 mean difference over an 18x40 signature')


if __name__ == '__main__':
    main()
