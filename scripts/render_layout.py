"""A reference renderer for uncomplace's home-screen layout.

This is not the app. It is a Python port of the layout rules the app draws (the grid maths, the
clock styles, the label fitting, the textures and the footers) so a theme can be looked at and
judged, and so two themes can be compared in greyscale, without an Android build.

It draws in dp at 2x, the same box the app's own screenshots use: 360x800 dp, 720x1600 px.
"""
import json
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

from glass_material import (
    adaptive_tint, draw_glass, draw_glyph, draw_label_plate, glass_field, glass_of,
    normalise_light, sd_round_rect,
)

# The wallpaper a glass theme is shown on. The same file the app's preview harness loads, so the
# sheet and the CI render are the same ground and can be compared.
GLASS_WALLPAPER = 'app/src/main/assets/wallpapers/detail.png'

S = 2  # dp -> px
W_DP, H_DP = 360, 800
FONT_ALLO = 'app/src/main/res/font/allo_variable.ttf'
FONT_PIXEL = 'app/src/main/res/font/pixel.ttf'

_font_cache = {}


def allo(size_dp, weight=400, rond=50, tracking=0.0):
    px = max(1, int(round(size_dp * S)))
    key = (px, int(weight), int(rond))
    if key in _font_cache:
        return _font_cache[key]
    f = ImageFont.truetype(FONT_ALLO, px)
    try:
        f.set_variation_by_axes([min(size_dp, 32), int(weight), int(rond)])
    except Exception:
        pass
    _font_cache[key] = f
    return f


def pixel_font(size_dp):
    px = max(1, int(round(size_dp * S)))
    key = ('pixel', px)
    if key in _font_cache:
        return _font_cache[key]
    f = ImageFont.truetype(FONT_PIXEL, px)
    _font_cache[key] = f
    return f


def mono_font(size_dp):
    px = max(1, int(round(size_dp * S)))
    key = ('mono', px)
    if key in _font_cache:
        return _font_cache[key]
    f = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf', px)
    _font_cache[key] = f
    return f


def hexcol(text, alpha=1.0):
    text = text.lstrip('#')
    if len(text) == 8:
        a = int(text[0:2], 16)
        r, g, b = int(text[2:4], 16), int(text[4:6], 16), int(text[6:8], 16)
        return (r, g, b, int(a * alpha))
    r, g, b = int(text[0:2], 16), int(text[2:4], 16), int(text[4:6], 16)
    return (r, g, b, int(255 * alpha))


def over(base, top):
    """Composite top (r,g,b,a) over base (r,g,b,a)."""
    ta = top[3] / 255.0
    ba = base[3] / 255.0
    oa = ta + ba * (1 - ta)
    if oa == 0:
        return (0, 0, 0, 0)
    return tuple(int((top[i] * ta + base[i] * ba * (1 - ta)) / oa) for i in range(3)) + (int(oa * 255),)


class Theme:
    def __init__(self, data):
        self.d = data
        self.icon = data.get('icon', {})
        self.pal = data.get('palette', {})
        self.type = data.get('type', {})
        self.grid = data.get('grid', {})
        self.clock = data.get('clock', {})
        self.label = data.get('label', {})
        self.footer = data.get('footer', {})
        self.texture = data.get('texture', {})
        self.surfaces = data.get('surfaces', {})
        self.wallpaper = data.get('wallpaper', {})
        # The wallpaper as drawn, before anything sits on it: what a glass shape samples.
        self.backdrop = None

    def g(self, key, default):
        return self.grid.get(key, default)

    def start_inset(self):
        return self.grid.get('edgeStartDp', self.grid.get('edgePaddingDp', 12))

    def end_inset(self):
        return self.grid.get('edgeEndDp', self.grid.get('edgePaddingDp', 12))

    def colour(self, key, default='#000000'):
        return hexcol(self.pal.get(key, default))


APPS = [
    ("Adobe Lightroom", (0x00, 0x1E, 0x36), 'square'),
    ("Amazon", (0xFF, 0x99, 0x00), 'square'),
    ("Digital Wellbeing", (0x42, 0x85, 0xF4), 'square'),
    ("Google Play Store", (0x34, 0xA8, 0x53), 'square'),
    ("Instagram", (0xE1, 0x30, 0x6C), 'square'),
    ("Keep Notes", (0xFB, 0xBC, 0x04), 'circle'),
    ("Maps", (0x34, 0xA8, 0x53), 'square'),
    ("Obsidian", (0x7C, 0x3A, 0xED), 'square'),
    ("PhonePe", (0x5F, 0x25, 0x9F), 'square'),
    ("Photos", (0x42, 0x85, 0xF4), 'square'),
    ("Settings", (0x9A, 0xA0, 0xA6), 'square'),
    ("WhatsApp", (0x25, 0xD3, 0x66), 'square'),
    ("Calendar", (0x42, 0x85, 0xF4), 'square'),
    ("Camera", (0x9A, 0xA0, 0xA6), 'square'),
    ("Clock", (0x42, 0x85, 0xF4), 'square'),
    ("Contacts", (0xEA, 0x43, 0x35), 'square'),
    ("Discord", (0x58, 0x65, 0xF2), 'square'),
    ("Documents", (0x34, 0xA8, 0x53), 'circle'),
    ("FamApp", (0xFF, 0x99, 0x00), 'square'),
    ("Gallery", (0xE1, 0x30, 0x6C), 'square'),
    ("Gmail", (0xEA, 0x43, 0x35), 'square'),
    ("My Files", (0xFB, 0xBC, 0x04), 'square'),
    ("Notion", (0x1F, 0x1F, 0x1F), 'square'),
    ("Phone", (0x34, 0xA8, 0x53), 'square'),
]


def theme_font(theme, size_dp, weight, rond, tracking=0.0):
    """The face the theme sets its text in: its own, a fixed-width one, or the dot-matrix."""
    family = theme.type.get('family', 'allo')
    if family == 'pixel':
        return pixel_font(size_dp)
    if family == 'mono':
        return mono_font(size_dp)
    return allo(size_dp, weight, rond, tracking)


def text_width(font, text):
    return font.getlength(text)


def draw_text(draw, xy, text, font, fill, anchor='la', spacing=0):
    if spacing:
        x, y = xy
        for ch in text:
            draw.text((x, y), ch, font=font, fill=fill, anchor=anchor)
            x += font.getlength(ch) + spacing
        return
    draw.text(xy, text, font=font, fill=fill, anchor=anchor)


def mask_radius(icon, side_px):
    shape = icon.get('shape', 'squircle')
    if shape == 'circle':
        return side_px / 2
    if shape == 'square':
        return 0
    if shape == 'rounded':
        return icon.get('cornerRadiusDp', 16) * S
    if shape == 'cut':
        return icon.get('cornerRadiusDp', 16) * S
    # squircle: a rounded square whose radius follows the roundness dial
    r = icon.get('roundness', 4)
    return side_px * min(0.5, 0.16 + (12 - min(r, 12)) * 0.012)


def draw_icon(img, x, y, side_dp, app, theme):
    """One app's icon as the theme's pack draws it, in dp coordinates."""
    name, colour, kind = app
    side = int(side_dp * S)
    x, y = int(x * S), int(y * S)
    ink = theme.colour('onSurface', '#FFFFFF')
    style = theme.icon.get('style', 'plain')
    if style == 'glass' and theme.backdrop is not None:
        mat = glass_of(theme)
        draw_glass(img, theme.backdrop, x / S, y / S, side_dp, side_dp,
                   mat['cornerRadiusDp'], mat)
        inner = max(0.0, mat['cornerRadiusDp'] - mat['insetDp'])
        glyph = side_dp * mat['glyphScale']
        draw_glyph(img, (x + (side - glyph * S) / 2) / S, (y + (side - glyph * S) / 2) / S,
                   glyph, app, inner)
        return
    tile = Image.new('RGBA', (side, side), (0, 0, 0, 0))
    d = ImageDraw.Draw(tile)
    if style == 'monochrome':
        fill = ink
        if kind == 'circle':
            d.ellipse([0, 0, side - 1, side - 1], fill=fill)
        else:
            inset = int(theme.icon.get('insetDp', 4) * S)
            d.rectangle([inset, inset, side - 1 - inset, side - 1 - inset], fill=fill)
    elif style == 'outline':
        width = max(2, int(side * 0.07))
        if kind == 'circle':
            d.ellipse([width, width, side - 1 - width, side - 1 - width], outline=ink, width=width)
        else:
            inset = int(theme.icon.get('insetDp', 4) * S)
            d.rectangle([inset, inset, side - 1 - inset, side - 1 - inset], outline=ink, width=width)
    elif style == 'pixel':
        cells = int(theme.icon.get('pixelCells', 12))
        cell = side / cells
        for cy in range(cells):
            for cx in range(cells):
                d.rectangle([cx * cell, cy * cell, (cx + 1) * cell, (cy + 1) * cell], fill=colour + (255,))
    else:
        if kind == 'circle':
            d.ellipse([0, 0, side - 1, side - 1], fill=colour + (255,))
        else:
            d.rectangle([0, 0, side - 1, side - 1], fill=colour + (255,))
    # The mask: the theme's shape, applied as an alpha mask.
    m = Image.new('L', (side, side), 0)
    md = ImageDraw.Draw(m)
    r = mask_radius(theme.icon, side)
    if theme.icon.get('shape') == 'circle':
        md.ellipse([0, 0, side - 1, side - 1], fill=255)
    elif r <= 0:
        md.rectangle([0, 0, side - 1, side - 1], fill=255)
    else:
        md.rounded_rectangle([0, 0, side - 1, side - 1], radius=r, fill=255)
    tile.putalpha(Image.composite(tile.getchannel('A'), Image.new('L', (side, side), 0), m))
    img.alpha_composite(tile, (x, y))


def fit_label(text, size_dp, weight, rond, tracking_em, max_width_dp, lines=1):
    size = size_dp
    while size > 8:
        f = allo(size, weight, rond)
        spacing = tracking_em * size * S
        width = sum(f.getlength(c) + spacing for c in text)
        if width <= max_width_dp * S:
            return size, f, spacing
        size -= 0.5
    f = allo(size, weight, rond)
    return size, f, tracking_em * size * S


def text_with_shadow(d, xy, text, font, fill, theme, anchor='la'):
    """A name on a photograph needs a shadow to be read; a name on a black panel does not."""
    plated = theme.label.get('plate', 'none') == 'tint'
    if glass_of(theme)['enabled'] and not plated:
        # On a photograph a name needs more than a drop shadow: a one-pixel dark ring round every
        # glyph, then the shadow under it. The app gets this from the platform shadow; the
        # reference renderer has to draw it.
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (1, 2)):
            d.text((xy[0] + dx, xy[1] + dy), text, font=font, fill=(0, 0, 0, 215), anchor=anchor)
    d.text(xy, text, font=font, fill=fill, anchor=anchor)


def draw_tile(img, x_dp, y_dp, cell_w_dp, app, theme, row=False, index=-1):
    """One app, drawn as the app draws it: icon centred, name under it, or a row."""
    ink = theme.colour('onSurface', '#FFFFFF')
    label = theme.label
    family_pixel = theme.type.get('family', 'allo') == 'pixel'
    label_style = theme.type.get('labelStyle', 'normal')
    weight = 550 + theme.type.get('weightShift', 0)
    rond = theme.type.get('roundness', 50)
    name = app[0].upper() if label_style == 'upper' else app[0]
    icon_dp = theme.g('iconSizeDp', 52)
    tracking = 0.01 + theme.type.get('trackingEm', 0.0)

    if row:
        d = ImageDraw.Draw(img)
        y = y_dp
        line_h = 0
        if index >= 0:
            f = allo(11, 600, rond)
            d.text((x_dp * S + 2 * S, (y + 9) * S), str(index + 1).zfill(2), font=f,
                   fill=ink[:3] + (180,))
        ix = x_dp + (26 if index >= 0 else 0)
        draw_icon(img, ix + 2, y + 9, icon_dp, app, theme)
        tx = ix + icon_dp + 14
        if label.get('show', True):
            max_w = x_dp + cell_w_dp - tx - 2
            f = theme_font(theme, 13 * theme.type.get('scale', 1), weight, rond, tracking)
            size = 13 * theme.type.get('scale', 1)
            text_with_shadow(d, (tx * S, (y + 9 + icon_dp / 2) * S), name, f, ink, theme,
                             anchor='lm')
        row_h = 9 + max(icon_dp, 13) + 9
        d.line([x_dp * S, (y + row_h + 2) * S, (x_dp + cell_w_dp) * S, (y + row_h + 2) * S],
               fill=ink[:3] + (36,), width=1)
        return row_h + 3

    # A cell.
    icon_x = x_dp + (cell_w_dp - icon_dp) / 2
    draw_icon(img, icon_x, y_dp + 10, icon_dp, app, theme)
    y = y_dp + 10 + icon_dp
    if not label.get('show', True):
        return 10 + icon_dp + 10
    y += theme.g('labelGapDp', 7)
    lines = 1 if theme.g('labelLines', 2) <= 1 or ' ' not in name else 2
    size = GRID_LABEL_DP * theme.type.get('scale', 1)
    f = allo(size, weight, rond, tracking)
    d = ImageDraw.Draw(img)
    max_w = cell_w_dp - 6
    if lines == 1:
        first, second = ellipsize(name, f, max_w), ''
    else:
        first, second = wrap_two(name, f, max_w)
    line_h = size * 1.35
    used = 2 if second else 1
    centre = x_dp + cell_w_dp / 2
    if label.get('plate') == 'tint' and theme.backdrop is not None:
        # The name's own ground: the tile's tint, faded out at the ends, sized to the text. A
        # two-line name gets a taller ground, not a wider one.
        text_w = max(f.getlength(first), f.getlength(second)) / S
        plate_w = min(cell_w_dp, text_w + 16)
        draw_label_plate(
            img, theme.backdrop, centre - plate_w / 2, y - 3.0, plate_w, used * line_h + 6,
            (icon_x * S, (y_dp + 10) * S, icon_dp * S, icon_dp * S), glass_of(theme),
        )
        d = ImageDraw.Draw(img)
    text_with_shadow(d, (centre * S, y * S), first, f, ink, theme, anchor='ma')
    if second:
        text_with_shadow(d, (centre * S, (y + line_h) * S), second, f, ink, theme, anchor='ma')
    y += used * line_h
    return (y - y_dp) + 10


BLOCK = {
    '0': [".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."],
    '1': ["..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."],
    '2': [".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"],
    '3': ["#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###."],
    '4': ["...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."],
    '5': ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
    '6': ["..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."],
    '7': ["#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."],
    '8': [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
    '9': [".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."],
}

CLOCK_DATE_GAP = 10  # the stated clearance under a drawn clock, as ThemeClock.CLOCK_DATE_GAP_DP

# One label size for every app on the grid, as AppTile.GRID_LABEL_SP. A name that does not fit is
# cut with an ellipsis at that size; it is never shrunk to fit, because a grid of names at
# different sizes reads as a mistake.
GRID_LABEL_DP = 12.0


def wrap_two(text, font, max_width_dp):
    """The name at one size on two lines, breaking only at a space.

    A grid you cannot identify an app from has failed at the one thing a grid does, so a name is
    wrapped before it is ever cut. Only a name that still does not fit two lines is ellipsized.
    """
    words = text.split()
    first = ''
    rest = []
    for index, word in enumerate(words):
        candidate = (first + ' ' + word).strip()
        if font.getlength(candidate) <= max_width_dp * S or not first:
            first = candidate
        else:
            rest = words[index:]
            break
    second = ' '.join(rest)
    if second and font.getlength(second) > max_width_dp * S:
        second = ellipsize(second, font, max_width_dp)
    return first, second


def ellipsize(text, font, max_width_dp):
    """The name at one size, cut with an ellipsis when it does not fit the cell."""
    if font.getlength(text) <= max_width_dp * S:
        return text
    cut = text
    while cut and font.getlength(cut + '\u2026') > max_width_dp * S:
        cut = cut[:-1]
    return (cut.rstrip() + '\u2026') if cut else '\u2026'

SEG = {
    '0': 0b0111111, '1': 0b0000110, '2': 0b1011011, '3': 0b1001111, '4': 0b1100110,
    '5': 0b1101101, '6': 0b1111101, '7': 0b0000111, '8': 0b1111111, '9': 0b1101111,
}


def draw_block_clock(img, x_dp, y_dp, width_dp, time_text, scale, ink, align):
    d = ImageDraw.Draw(img)
    cell = 5 * scale
    advance = cell * 6
    total = sum(cell * 2 if ch == ':' else advance for ch in time_text)
    x = x_dp if align == 'start' else (x_dp + (width_dp - total) / 2 if align == 'center'
                                       else x_dp + width_dp - total)
    for ch in time_text:
        if ch == ':':
            d.rectangle([(x + cell * 0.4) * S, y_dp * S + cell * 2 * S,
                         (x + cell * 1.4) * S, y_dp * S + cell * 3 * S], fill=ink)
            d.rectangle([(x + cell * 0.4) * S, y_dp * S + cell * 4.6 * S,
                         (x + cell * 1.4) * S, y_dp * S + cell * 5.6 * S], fill=ink)
            x += cell * 2
        else:
            rows = BLOCK.get(ch, ["....."] * 7)
            for ry, row in enumerate(rows):
                for cx, bit in enumerate(row):
                    if bit == '#':
                        d.rectangle([(x + cx * cell) * S, (y_dp + ry * cell) * S,
                                     (x + cx * cell + cell * 0.9) * S,
                                     (y_dp + ry * cell + cell * 0.9) * S], fill=ink)
            x += advance
    return cell * 7


def ink_span(mask, w, stroke, inset):
    """Where a digit's ink falls across its box, as ThemeClock/SegmentDigits.inkSpan does."""
    left, right = None, None
    half = stroke / S / 2

    def add(a, b):
        nonlocal left, right
        left = a if left is None else min(left, a)
        right = b if right is None else max(right, b)

    if mask & 1 or mask >> 3 & 1 or mask >> 6 & 1:
        add(inset, w - inset)
    if mask >> 1 & 1 or mask >> 2 & 1:
        add(w - half, w + half)
    if mask >> 4 & 1 or mask >> 5 & 1:
        add(-half, half)
    if left is None or right <= left:
        return None
    return left, right


def draw_segment_clock(img, x_dp, y_dp, width_dp, time_text, scale, ink, align):
    """Seven bars a digit, drawn: the same geometry ThemeClock.SegmentClock uses."""
    d = ImageDraw.Draw(img)
    w = 22 * scale
    h = 34 * scale
    stroke = max(2, int(4 * scale * S))
    o = stroke / S / 2
    inset = w * 0.07
    gap = w * 0.42
    colon = stroke / S * 1.3

    def advance_of(ch):
        if ch == ':':
            return colon
        span = ink_span(SEG.get(ch, 0), w, stroke, inset)
        return w if span is None else span[1] - span[0]

    total = sum(advance_of(c) for c in time_text) + gap * max(0, len(time_text) - 1)
    x = x_dp if align == 'start' else (x_dp + (width_dp - total) / 2 if align == 'center'
                                       else x_dp + width_dp - total)
    for ch in time_text:
        if ch == ':':
            dot = int(stroke * 1.3)
            d.rectangle([(x + o) * S, (y_dp + h * 0.3 + o) * S, (x + o) * S + dot,
                         (y_dp + h * 0.3 + o) * S + dot], fill=ink)
            d.rectangle([(x + o) * S, (y_dp + h * 0.64 + o) * S, (x + o) * S + dot,
                         (y_dp + h * 0.64 + o) * S + dot], fill=ink)
            x += colon + gap
        else:
            mask = SEG.get(ch, 0)
            span = ink_span(mask, w, stroke, inset)
            if span is None:
                x += w + gap
                continue
            dx = x - span[0]
            left = dx
            right = dx + w
            segs = [
                ((left + inset, y_dp), (right - inset, y_dp)),
                ((right, y_dp + inset), (right, y_dp + h / 2)),
                ((right, y_dp + h / 2), (right, y_dp + h - inset)),
                ((left + inset, y_dp + h), (right - inset, y_dp + h)),
                ((left, y_dp + h / 2), (left, y_dp + h - inset)),
                ((left, y_dp + inset), (left, y_dp + h / 2)),
                ((left + inset, y_dp + h / 2), (right - inset, y_dp + h / 2)),
            ]
            for i, (a, b) in enumerate(segs):
                if (mask >> i) & 1 == 1:
                    d.line([(a[0] + o) * S, (a[1] + o) * S, (b[0] + o) * S, (b[1] + o) * S],
                           fill=ink, width=stroke)
            x += (span[1] - span[0]) + gap
    return h


def draw_hairline_clock(img, x_dp, y_dp, width_dp, time_text, scale, ink, align):
    d = ImageDraw.Draw(img)
    w = 22 * scale
    h = 38 * scale
    inset = w * 0.14
    gap = w * 0.4
    colon = w * 0.3
    total = sum(colon + gap if ch == ':' else w + gap for ch in time_text)
    x = x_dp if align == 'start' else (x_dp + (width_dp - total) / 2 if align == 'center'
                                       else x_dp + width_dp - total)
    sw = max(2, int(1.5 * scale * S))
    ghost = ink[:3] + (30,)
    for ch in time_text:
        if ch == ':':
            d.rectangle([x * S, (y_dp + h * 0.32) * S, (x + colon) * S, (y_dp + h * 0.32) * S + sw],
                        fill=ink)
            d.rectangle([x * S, (y_dp + h * 0.62) * S, (x + colon) * S, (y_dp + h * 0.62) * S + sw],
                        fill=ink)
            x += colon + gap
        else:
            mask = SEG.get(ch, 0)
            segs = [
                ((x + inset, y_dp), (x + w - inset, y_dp)),
                ((x + w, y_dp + inset), (x + w, y_dp + h / 2)),
                ((x + w, y_dp + h / 2), (x + w, y_dp + h - inset)),
                ((x + inset, y_dp + h), (x + w - inset, y_dp + h)),
                ((x, y_dp + h / 2), (x, y_dp + h - inset)),
                ((x, y_dp + inset), (x, y_dp + h / 2)),
                ((x + inset, y_dp + h / 2), (x + w - inset, y_dp + h / 2)),
            ]
            for i, (a, b) in enumerate(segs):
                lit = (mask >> i) & 1 == 1
                d.line([a[0] * S, a[1] * S, b[0] * S, b[1] * S], fill=ink if lit else ghost,
                       width=sw)
            x += w + gap
    return h


def draw_clock(img, theme, x_dp, y_dp, width_dp, time_text, date_text, short_date):
    style = theme.clock.get('style', 'large')
    scale = theme.clock.get('scale', 1.0)
    align = theme.clock.get('align', 'start')
    ink = theme.colour('onSurface', '#FFFFFF')
    d = ImageDraw.Draw(img)
    weight = 500 + theme.type.get('weightShift', 0)
    rond = theme.type.get('roundness', 50)
    family_pixel = theme.type.get('family') == 'pixel'

    if theme.clock.get('plate', 'none') != 'none':
        # The plate: a filled box behind the header, the theme's surface, rounded by its radius.
        pad_x, pad_y = 16, 12
        box = [x_dp * S, y_dp * S, (x_dp + width_dp) * S, (y_dp + 46) * S]
        fill = theme.colour('surface', '#222222')
        r = theme.surfaces.get('cornerRadiusDp', 16) * S
        d.rounded_rectangle(box, radius=r, fill=fill[:3] + (150,))
        y_dp += pad_y
        x_dp += pad_x
        width_dp -= pad_x * 2

    if style == 'bitmap':
        h = draw_block_clock(img, x_dp, y_dp, width_dp, time_text, scale, ink, align)
        y_dp += h + 6
        if theme.clock.get('showDate', True):
            f = allo(11, 600, rond, 0.1)
            draw_text(d, (x_dp * S, y_dp * S), date_text.upper(), f, ink)
            y_dp += 16
    elif style in ('segments', 'ascii'):
        h = draw_segment_clock(img, x_dp, y_dp, width_dp, time_text, scale, ink, align)
        y_dp += h + CLOCK_DATE_GAP
        if theme.clock.get('showDate', True):
            f = allo(11, 600, rond, 0.1)
            draw_text(d, (x_dp * S, y_dp * S), date_text.upper(), f, ink)
            y_dp += 16
    elif style == 'hairline':
        h = draw_hairline_clock(img, x_dp, y_dp, width_dp, time_text, scale, ink, align)
        y_dp += h + 6
        if theme.clock.get('showDate', True):
            f = allo(11, 600, rond, 0.1)
            draw_text(d, (x_dp * S, y_dp * S), date_text.upper(), f, ink)
            y_dp += 16
    elif style == 'compact':
        size = 22 * scale
        f = pixel_font(size) if family_pixel else allo(size, weight, rond, -0.01)
        tw = f.getlength(time_text)
        x = x_dp if align == 'start' else (x_dp + (width_dp - tw / S) / 2 if align == 'center'
                                           else x_dp + width_dp - tw / S)
        d.text((x * S, y_dp * S), time_text, font=f, fill=ink)
        if theme.clock.get('showDate', True):
            f2 = allo(11, 600, rond, 0.08)
            d.text(((x + tw / S + 10) * S, (y_dp + size * 0.55) * S), short_date.upper(),
                   font=f2, fill=ink)
        y_dp += size * 1.35
    elif style == 'panel':
        f = pixel_font(16) if family_pixel else allo(18, 450, rond)
        d.text((x_dp * S, y_dp * S), time_text, font=f, fill=ink)
        tw = f.getlength(time_text) / S
        d.text(((x_dp + tw + 8) * S, y_dp * S), "|", font=f, fill=theme.colour('primary'))
        f2 = pixel_font(11) if family_pixel else allo(13, 550, rond, 0.1)
        d.text(((x_dp + tw + 24) * S, (y_dp + 3) * S), short_date.upper(), font=f2, fill=ink)
        y_dp += 30
    else:  # large / mono
        size = 96 * scale
        f = pixel_font(size * 0.42) if family_pixel else allo(min(size, 200), weight, rond, -0.025)
        tw = f.getlength(time_text)
        x = x_dp if align == 'start' else (x_dp + (width_dp - tw / S) / 2 if align == 'center'
                                           else x_dp + width_dp - tw / S)
        d.text((x * S, y_dp * S), time_text, font=f, fill=ink)
        y_dp += size * 1.05
        if theme.clock.get('showDate', True):
            f2 = pixel_font(9) if family_pixel else allo(11, 600, rond, 0.08)
            d.text((x * S, y_dp * S), date_text.upper(), font=f2, fill=ink)
            y_dp += 14

    if theme.clock.get('rule', False):
        d.line([x_dp * S, (y_dp + 8) * S, (x_dp + width_dp) * S, (y_dp + 8) * S],
               fill=ink[:3] + (100,), width=1)
        y_dp += 9
    return y_dp


def draw_texture(img, theme):
    t = theme.texture
    style = t.get('style', 'none')
    alpha = t.get('alpha', 0.0)
    if style == 'none' or alpha <= 0:
        return
    step = max(2, t.get('scaleDp', 8) * S)
    ink = theme.colour('onSurface', '#FFFFFF')
    layer = Image.new('RGBA', img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    if style == 'dots':
        r = max(1, int(step * 0.09))
        for y in range(step, img.size[1], step):
            for x in range(step, img.size[0], step):
                d.ellipse([x - r, y - r, x + r, y + r], fill=ink[:3] + (int(255 * alpha),))
    elif style == 'grid':
        for y in range(step, img.size[1], step):
            d.line([0, y, img.size[0], y], fill=ink[:3] + (int(255 * alpha),), width=1)
        for x in range(step, img.size[0], step):
            d.line([x, 0, x, img.size[1]], fill=ink[:3] + (int(255 * alpha),), width=1)
    elif style == 'scanlines':
        for y in range(0, img.size[1], step):
            d.line([0, y, img.size[0], y], fill=ink[:3] + (int(255 * alpha),), width=1)
    elif style == 'checker':
        row = 0
        for y in range(0, img.size[1], step):
            col = 0
            for x in range(0, img.size[0], step):
                if (row + col) % 2 == 0:
                    d.rectangle([x, y, x + step, y + step], fill=ink[:3] + (int(255 * alpha),))
                col += 1
            row += 1
    img.alpha_composite(layer)


def draw_dock(img, theme, apps, height_dp=H_DP):
    """The dock: one sheet of the material across the foot of the screen, apps inside it."""
    mat = glass_of(theme)
    sheet_r = theme.surfaces.get('cornerRadiusDp', 30)
    height = 76
    x = 12
    width = W_DP - 24
    y = height_dp - 12 - height
    draw_glass(img, theme.backdrop, x, y, width, height, sheet_r, mat)
    # The radius the apps inside the sheet are set at: the sheet's, less its own padding.
    inner = max(0.0, sheet_r - 12)
    size = 52
    gap = (width - 24 - 4 * size) / 3
    for i, app in enumerate(apps[:4]):
        gx = x + 12 + i * (size + gap)
        gy = y + (height - size) / 2
        draw_glyph(img, gx, gy, size, app, inner)


def render(theme_path, time_text="9:41", date_text="MONDAY 21 DECEMBER",
           short_date="MON 21 DEC", height_dp=H_DP):
    data = json.load(open(theme_path))
    theme = Theme(data)
    glass = glass_of(theme)
    img = Image.new('RGBA', (W_DP * S, height_dp * S), theme.colour('background', '#101014'))
    d = ImageDraw.Draw(img)

    if not theme.wallpaper.get('solid', False):
        if glass['enabled']:
            # Refraction is invisible on a flat ground, so a glass theme is rendered on a
            # wallpaper with edges in it. In the app this is the user's own wallpaper.
            img = Image.open(GLASS_WALLPAPER).convert('RGBA')
            if img.size != (W_DP * S, height_dp * S):
                img = img.resize((W_DP * S, height_dp * S), Image.LANCZOS)
            d = ImageDraw.Draw(img)
        else:
            # The preview's stand-in wallpaper: the theme's accent washing down into its ground.
            top = theme.colour('primary', '#FF9E64')
            grad = Image.new('RGBA', img.size, (0, 0, 0, 0))
            gd = ImageDraw.Draw(grad)
            for y in range(img.size[1]):
                t = y / img.size[1]
                if t <= 0.55:
                    a = 0.55 * (1 - t / 0.55)
                else:
                    a = 0.0
                gd.line([0, y, img.size[0], y], fill=top[:3] + (int(255 * a),))
            img.alpha_composite(grad)
        scrim = theme.wallpaper.get('scrim', 0.35)
        colour = hexcol(theme.surfaces.get('scrimColor', '#000000'))
        sc = Image.new('RGBA', img.size, (0, 0, 0, 0))
        sd = ImageDraw.Draw(sc)
        for y in range(img.size[1]):
            t = y / img.size[1]
            if t < 0.32:
                a = scrim * 1.3 - (scrim * 0.9) * (t / 0.32)
            else:
                a = scrim * 0.4 + (scrim * 0.6) * ((t - 0.32) / 0.68)
            sd.line([0, y, img.size[0], y], fill=colour[:3] + (int(255 * max(0, min(1, a))),))
        img.alpha_composite(sc)

    # What the glass samples: the wallpaper and the scrim, before anything sits on top of it. The
    # shader samples the wallpaper bitmap, not the icons, so the same is true here.
    theme.backdrop = np.asarray(img.convert('RGB'), dtype=np.float64)
    d = ImageDraw.Draw(img)

    draw_texture(img, theme)

    start = theme.start_inset()
    end = theme.end_inset()
    content_w = W_DP - start - end
    x = start
    y = 26.0  # the status band

    placement = theme.clock.get('placement', 'top')
    if placement == 'top':
        y = draw_clock(img, theme, x, y, content_w, time_text, date_text, short_date)
        y += 12

    flow = theme.grid.get('flow', 'grid')
    cols = 1 if flow == 'list' else (4 if theme.grid.get('columns', 0) == 0 else theme.grid.get('columns'))
    hgap = theme.g('columnSpacingDp', 4)
    vgap = theme.g('rowSpacingDp', 2)
    cell_w = (content_w - (cols - 1) * hgap) / cols
    footer_h = 0
    if theme.footer.get('style') in ('rule', 'status'):
        footer_h = 26 if theme.footer.get('style') == 'status' else 12
    # A dock is a band at the foot of the screen: the grid stops above it, it never runs under it.
    dock_h = 0
    if glass['enabled'] and glass['dock']:
        dock_h = 76 + 22
    limit = height_dp - footer_h - dock_h - 4
    # A row is as tall as the tallest tile in it, and the tallest tile a theme can draw is a
    # two-line name. The grid stops a whole row short of the limit rather than starting a row that
    # would run under the dock, which is what a row-height change without a row-height bound does.
    label_band = 0.0
    if theme.label.get('show', True):
        label_band = (theme.g('labelGapDp', 7) +
                      theme.g('labelLines', 2) * GRID_LABEL_DP *
                      theme.type.get('scale', 1) * 1.35 + 10)
    row_est = 10 + theme.g('iconSizeDp', 52) + label_band

    index = 0
    while y + row_est <= limit and index < len(APPS) * 3:
        app = APPS[index % len(APPS)]
        if flow == 'list':
            h = draw_tile(img, x, y, content_w, app, theme, row=True,
                          index=index if theme.grid.get('listIndex') else -1)
            y += h + vgap
            index += 1
            continue
        row_h = 0
        for c in range(cols):
            if index >= len(APPS) * 3:
                break
            app = APPS[index % len(APPS)]
            h = draw_tile(img, x + c * (cell_w + hgap), y, cell_w, app, theme)
            row_h = max(row_h, h)
            index += 1
        y += row_h + vgap

    if glass['enabled'] and glass['dock']:
        draw_dock(img, theme, APPS, height_dp)

    if placement == 'bottom':
        y = draw_clock(img, theme, start, min(y + 6, height_dp - 90), content_w, time_text,
                       date_text, short_date)

    style = theme.footer.get('style', 'none')
    ink = theme.colour('onSurface', '#FFFFFF')
    if style == 'rule':
        d.line([start * S, (height_dp - 8) * S, (W_DP - end) * S, (height_dp - 8) * S],
               fill=ink[:3] + (76,), width=1)
    elif style == 'status':
        f = allo(11, 600, theme.type.get('roundness', 50))
        d.text((start * S, (height_dp - 20) * S), "24 apps", font=f, fill=ink[:3] + (180,))
        name = data.get('name', '')
        d.text(((W_DP - end) * S - f.getlength(name), (height_dp - 20) * S), name, font=f,
               fill=ink[:3] + (180,))
    return img


def greyscale(img):
    return img.convert('RGB').convert('L')


def signature(img, w=18, h=40):
    small = img.convert('L').resize((w, h), Image.LANCZOS)
    return list(small.getdata())


if __name__ == '__main__':
    for path in sys.argv[1:]:
        out = path.replace('app/src/main/assets/themes/', '/tmp/render-').replace('.json', '.png')
        img = render(path)
        img.convert('RGB').save(out)
        greyscale(img).save(out.replace('.png', '-grey.png'))
        print('wrote', out)
