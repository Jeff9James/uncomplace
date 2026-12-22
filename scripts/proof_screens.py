"""The proof: a settings page, a dialog, a banner and a lock panel, in each of the three themes.

The home screen was never the test of a theme. These are the screens where a theme either belongs
to the app or looks like the default Material app in a different colour, so they are what the
control contract is checked against by eye.
"""
import json
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import render_layout as R
import glass_material as G
from controls import Painter

W, H = R.W_DP, R.H_DP
S = R.S
M = 16 * S

THEMES = [
    ('liquidGlass', 'app/src/main/assets/themes/liquid-glass.json', 'Liquid glass',
     'Every control is the material: glass pods, a glass search capsule, a glass rail with a glass '
     'knob, one glass sheet for the dialog, and a glass bar for the top bar.'),
    ('hacker-terminal', 'app/src/main/assets/themes/hacker-terminal.json', 'Hacker terminal',
     'Every control is a terminal element: bracketed toggles, a bar of characters for the slider, '
     'chevron rows, and a dialog boxed in characters.'),
    ('pixelated', 'app/src/main/assets/themes/pixelated.json', 'Pixelated',
     'Every control is a printed block: hard borders, a hard offset shadow, blocky segmented '
     'chips, square corners everywhere.'),
]


def ground(theme, kind):
    """The page behind the controls: the wallpaper for glass, the theme's own ground otherwise."""
    img = Image.new('RGBA', (W * S, H * S), theme.colour('background', '#000000'))
    if kind == 'glass':
        wall = Image.open(R.GLASS_WALLPAPER).convert('RGB')
        if wall.size != (W * S, H * S):
            wall = wall.resize((W * S, H * S), Image.LANCZOS)
        img = wall.convert('RGBA')
        scrim = 0.42
        layer = Image.new('RGBA', img.size, theme.colour('surfaces', '#000000')[:3] + (0,))
        d = ImageDraw.Draw(layer)
        colour = theme.colour('background', '#0B0F16')[:3]
        d.rectangle([0, 0, img.size[0], img.size[1]], fill=colour + (int(255 * scrim),))
        img.alpha_composite(layer)
    elif kind == 'terminal':
        d = ImageDraw.Draw(img)
        for y in range(0, H * S, 4):
            d.line([0, y, W * S, y], fill=theme.colour('onSurface')[:3] + (18,), width=1)
    else:
        d = ImageDraw.Draw(img)
        step = 8 * S
        for y in range(step, H * S, step):
            for x in range(step, W * S, step):
                d.ellipse([x - 1, y - 1, x + 1, y + 1],
                          fill=theme.colour('onSurface')[:3] + (26,))
    return img


def page_ground(theme):
    """The ground a page sits on: the theme's own background and its texture.

    Not the wallpaper. A settings page in the app is drawn on the theme's ground, so a sheet that
    puts the wallpaper behind it shows the glass something to refract that the app never gives it.
    The lock screen keeps the wallpaper, because that is the one screen the wallpaper is on.
    """
    img = Image.new('RGBA', (W * S, H * S), theme.colour('background', '#000000'))
    texture = theme.texture or {}
    style = texture.get('style', 'none')
    alpha = int(255 * float(texture.get('alpha', 0.0)))
    step = int(max(3, float(texture.get('scaleDp', 8)) * S))
    if style == 'none' or alpha <= 0:
        return img
    # The texture goes on its own layer and is composited: drawing a translucent fill straight onto
    # an RGBA image replaces the pixel instead of covering it, which is how a 5 percent field became
    # a black and white chequerboard.
    layer = Image.new('RGBA', img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    ink = theme.colour('onSurface', '#FFFFFF')[:3]
    if style == 'scanlines':
        for y in range(0, H * S, step):
            d.line([0, y, W * S, y], fill=ink + (alpha,), width=1)
    elif style == 'grid':
        for x in range(0, W * S, step):
            d.line([x, 0, x, H * S], fill=ink + (alpha,), width=1)
        for y in range(0, H * S, step):
            d.line([0, y, W * S, y], fill=ink + (alpha,), width=1)
    elif style == 'checker':
        for row, y in enumerate(range(0, H * S, step)):
            for col, x in enumerate(range(0, W * S, step)):
                if (row + col) % 2 == 0:
                    d.rectangle([x, y, x + step, y + step], fill=ink + (alpha,))
    else:
        for y in range(step // 2, H * S, step):
            for x in range(step // 2, W * S, step):
                d.ellipse([x - 1, y - 1, x + 1, y + 1], fill=ink + (alpha,))
    img.alpha_composite(layer)
    return img


def section(p, y, label, colour=None):
    p.text((M, y), label, 'section', colour=colour)
    return y + p.size('section') * S * 1.9


def settings_page(p, y0=0, banner=False, compact=False):
    """The settings page every other proof sits on."""
    x1 = W * S - M
    bar_h = p.rule('topBar')['heightDp'] * S
    p.top_bar([0, y0, W * S, y0 + bar_h], 'Settings')
    y = y0 + bar_h + 14 * S

    if banner:
        bh = p.rule('banner')['heightDp'] * S
        bottom = p.banner([M, y, x1, y + bh], 'Accessibility off',
                          'The filter needs it to draw over other apps.', 'Open')
        y = bottom + 18 * S

    sh = p.rule('searchField')['heightDp'] * S
    p.search([M, y, x1, y + sh], 'Search settings')
    y += sh + 20 * S

    y = section(p, y, 'APPEARANCE')
    for title in ('Wallpaper', 'Theme'):
        hh = p.rule('settingsHubRow')['heightDp'] * S
        y = p.row([M, y, x1, y + hh], title, trailing='chevron') + 10 * S

    y = section(p, y + 8 * S, 'BEHAVIOUR')
    hh = p.rule('settingsRow')['heightDp'] * S
    toggle_h = p.rule('toggle')['heightDp'] * S
    tw = p.rule('toggle')['heightDp'] * S * 1.9
    rows = [
        ('Dim after sunset', 'Follows the sun at this latitude.', True),
        ('Hide on the lock screen', 'The filter stays on when the phone locks.', False),
    ]
    # One toggle row is enough on the strip: the page also has two permission rows and a slider,
    # and a page cut through a control reads as a layout fault rather than a scroll.
    rows = rows[:1]
    for title, description, on in rows:
        bottom = p.row([M, y, x1, y + hh], title, description=description, reserve=tw + 14 * S)
        mid = (y + bottom) / 2
        p.toggle([x1 - M - tw, mid - toggle_h / 2, x1 - M, mid + toggle_h / 2], on)
        y = bottom + 10 * S

    # A permission row: the shared control three pages use, and its state.
    y = section(p, y + 8 * S, 'PERMISSIONS')
    ph = p.rule('permissionRow')['heightDp'] * S
    y = p.permission_row([M, y, x1, y + ph], 'Notifications',
                         'Needed to tell you a schedule ran.', False) + 10 * S
    y = p.permission_row([M, y, x1, y + ph], 'Overlay',
                         'Lets the filter draw over other apps.', True) + 10 * S

    y = section(p, y + 8 * S, 'INTENSITY')
    p.text((M, y), 'Warmth', 'body')
    p.text((x1, y), '34%', 'body', anchor='ra')
    y += p.size('body') * S * 1.8
    rh = p.rule('sliderRail')['heightDp'] * S
    kh = p.rule('sliderKnob')['heightDp'] * S
    p.slider([M, y, x1, y + max(rh, kh)], 0.34)
    y += max(rh, kh) + 22 * S

    if not compact:
        ch = p.rule('segmentedChips')['heightDp'] * S
        p.chips([M, y, x1, y + ch], ('Off', 'Sunset', 'Custom'), 1)
        y += ch + 26 * S

    # The page ends here: the buttons are proved in the dialog panel, where they are what the
    # dialog is for, and a page cut through a button reads as a layout fault rather than a scroll.
    return y


def screen_settings(theme, kind, banner=False, dialog=None):
    img = page_ground(theme)
    theme.backdrop = np.asarray(img.convert('RGB'), dtype=np.float64)
    p = Painter(theme, img)
    settings_page(p, banner=banner, compact=banner)
    if dialog:
        # The page behind a modal is the theme's decision, not one grey scrim shared by three.
        p.scrim()
        p = Painter(theme, img)
        dh = 220 * S
        p.dialog([12 * S, (H * S - dh) / 2, W * S - 12 * S, (H * S + dh) / 2], dialog[0],
                 dialog[1], 'Save', 'Cancel')
    return img


def screen_lock(theme, kind):
    img = ground(theme, kind)
    theme.backdrop = np.asarray(img.convert('RGB'), dtype=np.float64)
    p = Painter(theme, img)
    ink = p.ink
    # The clock is the theme's own: bars, blocks or type, not one face at three sizes.
    if kind == 'terminal':
        R.draw_segment_clock(img, 24, 96, W - 48, '9:41', 1.0, ink, 'start')
        R.draw_text(ImageDraw.Draw(img), (24 * S, 150 * S), 'MONDAY 21 DECEMBER',
                    R.allo(11, 600, 0, 0.1), ink)
    elif kind == 'block':
        R.draw_block_clock(img, 24, 92, W - 48, '9:41', 1.3, ink, 'start')
        ImageDraw.Draw(img).text((24 * S, 168 * S), 'MONDAY 21 DECEMBER',
                                 font=R.pixel_font(11), fill=ink)
    else:
        p.text((24 * S, 84 * S), '9:41', 'display', bold=True)
        p.text((26 * S, 190 * S), 'Monday 21 December', 'body')

    # A notification, as the theme draws a card.
    card = [M, 300 * S, W * S - M, 300 * S + p.rule('settingsRow')['heightDp'] * S]
    p.row(card, 'Filter is on', description='Warmth 34% until 06:12', trailing=None)

    # The two round controls, and the row of shortcuts: the dock's rule on the lock screen.
    d = 56 * S
    p.circular_button((W * S / 2 - 46 * S, 430 * S), d, 'flash', word='FLASH')
    p.circular_button((W * S / 2 + 46 * S, 430 * S), d, 'battery', word='CHARGE')

    dock_h = p.rule('dock')['heightDp'] * S
    p.text((M, 520 * S), 'SHORTCUTS', 'section')
    y = 540 * S
    p.surface([M, y, W * S - M, y + dock_h], p.rule('dock'))
    for index, label in enumerate(('Camera', 'Notes', 'Timer')):
        cx = M + (W * S - 2 * M) * (index + 0.5) / 3
        p.text((cx, y + dock_h / 2), label, 'label', anchor='mm')
    p.toast([M, H * S - 60 * S, W * S - M, H * S - 60 * S + p.rule('toast')['heightDp'] * S],
            'Filter resumed')
    return img


def screen_sheet(theme, kind):
    """The page, and the theme's own sheet over it: the same scrim a dialog gets."""
    img = page_ground(theme)
    theme.backdrop = np.asarray(img.convert('RGB'), dtype=np.float64)
    p = Painter(theme, img)
    settings_page(p, compact=True)
    p.scrim()
    p = Painter(theme, img)
    rule = p.rule('sheet')
    top = 300 * S
    # a sheet is flush with the bottom edge: the rule's radius is for its top corners, so the
    # shape is drawn past the bottom of the screen rather than floating above it
    p.surface([0, top, W * S, H * S + rule.get('radiusDp', 30) * S], rule)
    inset = rule.get('insetDp', 20) * S
    # a grip, then the sheet's own title, then rows in the sheet's language
    grip_w = 40 * S
    p.d.rounded_rectangle([W * S / 2 - grip_w / 2, top + 10 * S, W * S / 2 + grip_w / 2,
                           top + 14 * S], radius=2 * S, fill=p.ink[:3] + (110,))
    p.text((inset, top + 34 * S), 'App actions', rule.get('type', 'title'))
    y = top + 34 * S + p.size(rule.get('type', 'title')) * S * 1.9
    for title, note in (('App info', 'Version, storage and permissions'),
                        ('Widgets', 'Put one on the home screen'),
                        ('Uninstall', 'Removes the app and its data')):
        hh = p.rule('settingsRow')['heightDp'] * S
        y = p.row([inset, y, W * S - inset, y + hh], title, description=note) + 8 * S
    return img


def strip(theme_id, path, name, note, kind):
    data = json.load(open(path))
    theme = R.Theme(data)
    screens = [
        ('Settings page', screen_settings(theme, kind)),
        ('Dialog', screen_settings(theme, kind, dialog=(
            'Save this theme?',
            ['It replaces the theme in force.', 'You can undo it from the picker.'],
        ))),
        ('Banner', screen_settings(theme, kind, banner=True)),
        ('Lock panel', screen_lock(theme, kind)),
        ('Sheet', screen_sheet(theme, kind)),
    ]
    pad, label_h, note_h = 16, 26, 17
    width = pad + len(screens) * (W + pad)
    measure = ImageDraw.Draw(Image.new('RGB', (10, 10)))
    f_label = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', 15)
    f_note = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', 12)
    words, lines, line = note.split(), [], ''
    for word in words:
        candidate = (line + ' ' + word).strip()
        if measure.textlength(candidate, font=f_note) <= width - 2 * pad or not line:
            line = candidate
        else:
            lines.append(line)
            line = word
    if line:
        lines.append(line)
    height = pad + label_h + H + pad + len(lines) * note_h + pad
    out = Image.new('RGB', (width, height), (18, 18, 20))
    d = ImageDraw.Draw(out)
    for index, (label, shot) in enumerate(screens):
        x = pad + index * (W + pad)
        d.text((x, pad), label, font=f_label, fill=(238, 238, 240))
        out.paste(shot.convert('RGB').resize((W, H), Image.LANCZOS), (x, pad + label_h))
    y = pad + label_h + H + pad
    for text in lines:
        d.text((pad, y), text, font=f_note, fill=(196, 196, 200))
        y += note_h
    return out


if __name__ == '__main__':
    kinds = {'liquidGlass': 'glass', 'hacker-terminal': 'terminal', 'pixelated': 'block'}
    bad = 0
    for theme_id, path, name, note in THEMES:
        Painter.overflow.clear()
        Painter.grown.clear()
        Painter.violations.clear()
        Painter.cleared.clear()
        out = strip(theme_id, path, name, note, kinds[theme_id])
        out.save(f'/workspace/controls-{theme_id}.png')
        print('wrote', f'/workspace/controls-{theme_id}.png')
        for item in Painter.grown:
            print(f'  GREW {theme_id}: "{item[0]}" row {item[1]}dp -> {item[2]}dp')
        for control, clear, inset in Painter.cleared:
            print(f'  CLEAR {theme_id}: {control} last line clears its border by {clear}dp '
                  f'(theme states {inset}dp)')
        for control, clear, inset in Painter.violations:
            bad += 1
            print(f'  BORDER {theme_id}: {control} last line clears its border by {clear}dp, '
                  f'the theme states {inset}dp')
        for item in Painter.overflow:
            bad += 1
            print(f'  FIT FAIL {theme_id}: "{item[0]}" at {item[1]} is {item[2]}px wide in '
                  f'{item[3]}px of room, {item[4]} lines')
        print(f'  {theme_id}: {len(Painter.overflow)} labels outside their control')
    print('fit failures:', bad)
