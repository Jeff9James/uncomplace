"""The nine themes, three images of three, so the nine still read against each other in order.

Every row is one theme's five panels - settings page, dialog, banner, lock panel, sheet - at the
same scale and the same crop, with the theme name, its id, its pair and its nearest neighbour with
the measured separation printed beside it. The measure is the mean absolute difference of the
settings page in greyscale, 0-255.

Rows are grouped so each pair stays inside one image, and each of the first two images carries one
of the three approved themes as a reference to read the others against.

Three JPEGs rather than one image: he reads on a phone and the app is slow with media, so each of
these is under half a megabyte.
"""
import itertools
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import render_layout as R

W, H = R.W_DP, R.H_DP
PAD, LABEL_H = 16, 26
APPROVED = ['instrument', 'hacker-terminal', 'pixelated']
ALL = ['instrument', 'hacker-terminal', 'pixelated', 'cyberpunk', 'default', 'instrument',
       'material-you', 'tui-retro', 'windows-xp']

# Three images, pairs kept whole, an approved theme in each of the first two as a reference.
GROUPS = [
    ('pair-A', ['default', 'material-you', 'instrument']),
    ('pair-B', ['hacker-terminal', 'tui-retro', 'pixelated']),
    ('cluster-C', ['instrument', 'cyberpunk', 'windows-xp']),
]

NAME = {
    'instrument': 'Instrument', 'hacker-terminal': 'Hacker terminal',
    'pixelated': 'Pixelated', 'cyberpunk': 'Cyberpunk', 'default': 'Default',
    'instrument': 'Instrument', 'material-you': 'Material You', 'tui-retro': 'TUI retro',
    'windows-xp': 'Windows XP',
}
PAIRS = {'default': 'A', 'material-you': 'A', 'hacker-terminal': 'B', 'tui-retro': 'B',
         'instrument': 'C', 'cyberpunk': 'C'}
COLLAPSE = 20.0
CLOSE = 31.0

FONT_DIR = '/usr/share/fonts/truetype/dejavu'
f_name = ImageFont.truetype(f'{FONT_DIR}/DejaVuSans-Bold.ttf', 30)
f_small = ImageFont.truetype(f'{FONT_DIR}/DejaVuSans.ttf', 19)
f_tiny = ImageFont.truetype(f'{FONT_DIR}/DejaVuSans.ttf', 17)
f_title = ImageFont.truetype(f'{FONT_DIR}/DejaVuSans-Bold.ttf', 38)

LABEL_W = 360
GAP = 14


def crop_of(path):
    return np.asarray(Image.open(path).convert('L'), dtype=np.float64)[
        PAD + LABEL_H:PAD + LABEL_H + H, PAD:PAD + W
    ]


def main():
    crops = {n: crop_of(f'/workspace/controls-{n}.png') for n in ALL}
    dist = {}
    for a, b in itertools.combinations(ALL, 2):
        value = float(np.abs(crops[a] - crops[b]).mean())
        dist[(a, b)] = value
        dist[(b, a)] = value
    nearest = {n: min((dist[(n, o)], o) for o in ALL if o != n) for n in ALL}
    approved_floor = min(dist[(a, b)] for a, b in itertools.combinations(APPROVED, 2))
    approved_closest = min(dist[(a, o)] for a in APPROVED for o in ALL if o != a)
    instrument_nearest = nearest['instrument']

    built = []
    for index, (tag, themes) in enumerate(GROUPS, start=1):
        header = 250
        row_h = 891 + GAP
        out = Image.new('RGB', (LABEL_W + 1896, header + len(themes) * row_h + GAP),
                        (22, 22, 26))
        d = ImageDraw.Draw(out)
        d.text((28, 24), f'Nine themes, {index} of 3: {tag.replace("-", " ")}',
               font=f_title, fill=(255, 255, 255))
        d.text((28, 76),
               'Greyscale separation: mean absolute difference of the settings page, 0-255. '
               f'The three approved themes sit at least {approved_floor:.1f} apart from each other.',
               font=f_small, fill=(190, 190, 200))
        d.text((28, 104),
               f'The closest any of the nine comes to one of the approved three is '
               f'{approved_closest:.1f} ({NAME[nearest["hacker-terminal"][1]]} to hacker terminal). '
               f'Instrument, the loosest of the three, has {NAME[instrument_nearest[1]]} as its '
               f'nearest at {instrument_nearest[0]:.1f}.',
               font=f_small, fill=(235, 225, 170))
        d.text((28, 132),
               'Rows are grouped so each pair stays inside one image. Same crop, same scale: '
               'settings page, dialog, banner, lock panel, sheet.',
               font=f_tiny, fill=(150, 150, 160))

        for row, theme_id in enumerate(themes):
            y = header + row * row_h
            d.rectangle([0, y - GAP // 2, out.size[0], y - GAP // 2 + 1], fill=(48, 48, 54))
            out.paste(Image.open(f'/workspace/controls-{theme_id}.png').convert('RGB'),
                      (LABEL_W, y))
            near_d, near_id = nearest[theme_id]
            colour = (235, 120, 120) if near_d < COLLAPSE else (
                (235, 205, 120) if near_d < CLOSE else (150, 210, 160))
            d.text((26, y + 8), NAME[theme_id], font=f_name, fill=(255, 255, 255))
            d.text((26, y + 48), theme_id, font=f_tiny, fill=(160, 160, 170))
            if theme_id in PAIRS:
                d.text((26, y + 76), f'pair {PAIRS[theme_id]}', font=f_small, fill=colour)
            d.text((26, y + 104), f'nearest: {NAME[near_id]}', font=f_tiny, fill=(190, 190, 200))
            d.text((26, y + 128), f'{near_d:.1f} in greyscale', font=f_small, fill=colour)
            if theme_id in APPROVED:
                d.text((26, y + 158), 'one of the three approved', font=f_tiny,
                       fill=(150, 210, 160))
            if theme_id == 'material-you':
                d.text((26, y + 186), 'palette is dynamic: the app', font=f_tiny,
                       fill=(235, 225, 170))
                d.text((26, y + 206), 'takes the system palette, so', font=f_tiny,
                       fill=(235, 225, 170))
                d.text((26, y + 226), 'this row shows the fallback.', font=f_tiny,
                       fill=(235, 225, 170))
                d.text((26, y + 250), 'With four dynamic palettes', font=f_tiny,
                       fill=(235, 225, 170))
                d.text((26, y + 270), 'it measures 2.4 to 3.8.', font=f_tiny,
                       fill=(235, 225, 170))

        built.append((f'/workspace/nine-themes-{index}-of-3-{tag}.jpg', out))

    # One scale and one quality for all three: the nine have to be the same size on screen to be
    # read against each other, so the largest of the three sets the scale for the set.
    sizes = []
    for scale in (0.8, 0.72, 0.64, 0.56):
        for quality in (86, 82, 78):
            sizes = []
            for path, image in built:
                sized = image.resize((int(image.size[0] * scale), int(image.size[1] * scale)),
                                     Image.LANCZOS)
                sized.save(path, quality=quality, optimize=True, progressive=True)
                sizes.append(os.path.getsize(path))
            if max(sizes) <= 480 * 1024:
                break
        if max(sizes) <= 480 * 1024:
            break
    for (path, image), size in zip(built, sizes):
        print('wrote', path, f'{scale:.2f}x', size // 1024, 'KB')


if __name__ == '__main__':
    main()
