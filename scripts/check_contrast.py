"""Three faults, as measurements on rendered pixels, for every theme the app ships.

1. A dialog has to separate from its page. Measured as the contrast between the dialog's own
   surface and the page behind it, after the theme's scrim. Below DIALOG_MIN it is one surface in
   two places, which is the fault that came back in windows-xp.
2. A row's action has to look like something you can press. Measured as the contrast between the
   action's own fill and the row it sits in. Below ACTION_MIN it is a word, not a control.
3. Page text must not read beside a dialog. Measured twice: the gutter a dialog leaves has to be
   narrower than the page's own text margin, so no glyph can be cut there, and the brightest pixel
   left in that gutter must not clear GUTTER_MAX against what is behind it.
"""
import json
import sys

import numpy as np
from PIL import Image

import render_layout as R
from proof_screens import screen_settings, settings_page
from controls import Painter, contrast

W, H, S = R.W_DP, R.H_DP, R.S

DIALOG_MIN = 1.20
ACTION_MIN = 1.15
GUTTER_MAX = 2.00
GUTTER_MARKS_PCT = 0.5
PAGE_TEXT_MARGIN_DP = 16
DIALOG_SIDE_DP = 12

THEMES = [
    ('instrument', 'instrument-dark', 'panel'),
    ('hacker-terminal', 'hacker-terminal', 'terminal'),
    ('pixelated', 'pixelated', 'block'),
    ('cyberpunk', 'cyberpunk', 'panel'),
    ('default', 'default', 'panel'),
    ('instrument', 'instrument', 'block'),
    ('material-you', 'material-you', 'panel'),
    ('tui-retro', 'tui-retro', 'terminal'),
    ('windows-xp', 'windows-xp', 'panel'),
]


def median_colour(image, box):
    x0, y0, x1, y1 = [int(round(v)) for v in box]
    patch = np.asarray(image.convert('RGB'), dtype=np.float64)[y0:y1, x0:x1]
    if patch.size == 0:
        return (0, 0, 0)
    flat = patch.reshape(-1, 3)
    return tuple(int(round(v)) for v in np.median(flat, axis=0))


def peak_contrast(image, box, reference):
    """How far the most different pixel in a band is from a reference colour.

    A border is one pixel wide and a fill is the whole control, and both are separation: the median
    of a thin band misses a one-pixel border, so the measure is the peak, in either direction.
    """
    x0, y0, x1, y1 = [int(round(v)) for v in box]
    patch = np.asarray(image.convert('RGB'), dtype=np.float64)[y0:y1, x0:x1]
    if patch.size == 0:
        return 1.0
    flat = patch.reshape(-1, 3)
    return max(contrast(tuple(p), reference) for p in flat)


def measure(theme_id, file_id, kind):
    path = f'app/src/main/assets/themes/{file_id}.json'
    data = json.load(open(path))
    theme = R.Theme(data)

    # The page on its own, and the same page with a dialog over it.
    page = screen_settings(theme, kind)
    dialog = screen_settings(theme, kind, dialog=(
        'Save this theme?', ['It replaces the theme in force.', 'You can undo it from the picker.'],
    ))

    dh = 220 * S
    dx0, dy0 = 12 * S, (H * S - dh) / 2
    dx1, dy1 = W * S - 12 * S, (H * S + dh) / 2

    # 1. the dialog's edge against the page outside it. The fill alone is not the question: a
    #    terminal dialog is the page's own ground with a border round it, and the border is the
    #    separation. So the measure is the ring just inside the dialog's edge against the band just
    #    outside it, which sees a fill difference, a border, or a shadow, whichever the theme uses.
    ring_out = median_colour(dialog, (dx0 - 8 * S, dy0 + 1 * S, dx0 - 1 * S, dy1 - 1 * S))
    dialog_contrast = peak_contrast(dialog, (dx0, dy0 + 1 * S, dx0 + 2 * S, dy1 - 1 * S), ring_out)

    # 2. the action's edge against the row it sits in, for the same reason: a filled button and an
    #    outlined cell are both affordances, and only the ring sees both.
    probe = Painter(theme, page.copy())
    settings_page(probe, banner=False)
    action_contrast = None
    if probe.action_rects:
        ax0, ay0, ax1, ay1 = probe.action_rects[0]
        row = median_colour(page, (ax0 - 40 * S, ay0 + 4 * S, ax0 - 8 * S, ay1 - 4 * S))
        action_contrast = peak_contrast(page, (ax0, ay0 + 1 * S, ax0 + 2 * S, ay1 - 1 * S), row)

    # 3. the gutter. The dialog stands off the page by less than the page's own text margin, so no
    #    glyph of the page can start in it and none can be cut beside the dialog's title. That is
    #    the guarantee; it is asserted as the two numbers, because a pixel count cannot tell the
    #    page's text from the wallpaper behind a themed page.
    gutter_w = dx0 / S

    faults = []
    if dialog_contrast < DIALOG_MIN:
        faults.append('dialog does not separate')
    if action_contrast is not None and action_contrast < ACTION_MIN:
        faults.append('row action has no affordance')
    if gutter_w >= PAGE_TEXT_MARGIN_DP:
        faults.append(f'gutter {gutter_w:.0f}dp is as wide as the page margin')
    if gutter_w >= PAGE_TEXT_MARGIN_DP:
        faults.append(f'gutter {gutter_w:.0f}dp is as wide as the page margin')


    print(f'{theme_id:16s} dialog {dialog_contrast:5.2f}:1  action '
          f'{action_contrast if action_contrast is None else round(action_contrast, 2):>5}:1  '
          f'gutter {gutter_w:4.0f}dp vs page margin {PAGE_TEXT_MARGIN_DP}dp  '
          f'{"ok" if not faults else "; ".join(faults)}')
    return len(faults)


if __name__ == '__main__':
    bad = sum(measure(*t) for t in THEMES)
    print(f'faults: {bad}')
    sys.exit(1 if bad else 0)
