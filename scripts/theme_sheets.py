"""Builds the sheets the theme work is judged on, with the labels that keep them honest."""
from PIL import Image, ImageDraw, ImageFont

THEMES = ['hacker-terminal', 'pixelated', 'liquidGlass']
FILE = {'hacker-terminal': 'hacker-terminal', 'pixelated': 'pixelated', 'liquidGlass': 'liquid-glass'}
NAMES = {
    'hacker-terminal': 'Hacker terminal',
    'pixelated': 'Pixelated',
    'liquidGlass': 'Liquid glass',
}
NOTES = [
    'Hacker terminal: a list. One app per row, numbered, 28dp monochrome icon, name beside it; '
    'the time as seven-segment bars; scanlines on its own black.',
    'Pixelated: a poster. Block digits at 1.6x, three columns of 64dp pixel icons, no names at all, '
    'a 6dp margin on the left and a 26dp one on the right.',
    'Liquid glass: one material. Every icon is a piece of glass sitting on the wallpaper and '
    'refracting what is behind it, with the light caught along its top-left rim and the far rim '
    'shaded; the dock is a single sheet of the same glass; the wallpaper is sharp, because a blur '
    'is the one thing with no edges for the rim to bend. Names are one size, wrapped at a space '
    'and never cut, each on a ground of its tile\'s own tint darkened until white on it clears '
    '4.5:1 against the brightest part of the wallpaper behind it.',
]
FONT = '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
FONT_BOLD = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
CAPTION = ('Reference render of the layout rules in scripts/render_layout.py, drawn from the theme JSON '
           'at 360x800dp. Not an app screenshot: the app\'s own renders are made by ThemeRenderTest '
           'and ThemeGreyscaleTest on CI. The glass theme is drawn on assets/wallpapers/detail.png, '
           'the same wallpaper the app\'s preview harness loads, because refraction is invisible on a '
           'flat ground; on the phone the theme refracts the user\'s own wallpaper.')


def wrap(draw, text, font, width):
    words = text.split()
    lines, line = [], ''
    for word in words:
        candidate = (line + ' ' + word).strip()
        if draw.textlength(candidate, font=font) <= width or not line:
            line = candidate
        else:
            lines.append(line)
            line = word
    if line:
        lines.append(line)
    return lines


def sheet(colour):
    tiles = []
    for t in THEMES:
        img = Image.open(f'/tmp/render-{FILE[t]}{"" if colour else "-grey"}.png').convert('RGB')
        tiles.append(img.resize((360, 800), Image.LANCZOS))
    pad, label_h, line_h = 18, 30, 17
    w = pad + len(tiles) * (360 + pad)
    measure = ImageDraw.Draw(Image.new('RGB', (10, 10)))
    f_label = ImageFont.truetype(FONT_BOLD, 15)
    f_note = ImageFont.truetype(FONT, 12)
    f_cap = ImageFont.truetype(FONT, 12)
    note_lines = [wrap(measure, n, f_note, w - 2 * pad) for n in NOTES]
    cap_lines = wrap(measure, CAPTION, f_cap, w - 2 * pad)
    body_h = sum(len(lines) * line_h for lines in note_lines) + 2 * line_h * len(NOTES)
    h = pad + label_h + 800 + pad + body_h + len(cap_lines) * line_h + pad
    out = Image.new('RGB', (w, h), (22, 22, 24))
    d = ImageDraw.Draw(out)
    for i, (t, img) in enumerate(zip(THEMES, tiles)):
        x = pad + i * (360 + pad)
        d.text((x, pad), NAMES[t], font=f_label, fill=(240, 240, 240))
        out.paste(img, (x, pad + label_h))
    y = pad + label_h + 800 + pad
    for lines in note_lines:
        for line in lines:
            d.text((pad, y), line, font=f_note, fill=(198, 198, 202))
            y += line_h
        y += line_h
    y += line_h // 2
    for line in cap_lines:
        d.text((pad, y), line, font=f_cap, fill=(150, 150, 156))
        y += line_h
    return out


def crop_of(box_dp, zoom, title, note):
    """A crop of the 2x render at [zoom] times the drawn size, with a title and a note."""
    src = Image.open('/tmp/render-liquid-glass.png').convert('RGB')
    left, top, right, bottom = (int(round(v * 2)) for v in box_dp)
    crop = src.crop((left, top, right, bottom))
    factor = zoom / 2.0  # the render is at 2x, so 3x of the drawn size is 1.5x of the file
    big = crop.resize((int(crop.width * factor), int(crop.height * factor)), Image.LANCZOS)
    pad, line_h = 14, 18
    f_label = ImageFont.truetype(FONT_BOLD, 15)
    f_note = ImageFont.truetype(FONT, 12)
    lines = wrap(ImageDraw.Draw(Image.new('RGB', (10, 10))), note, f_note, big.width)
    out = Image.new(
        'RGB',
        (big.width + 2 * pad, pad + 24 + big.height + pad + len(lines) * line_h + pad),
        (22, 22, 24),
    )
    d = ImageDraw.Draw(out)
    d.text((pad, pad), title, font=f_label, fill=(240, 240, 240))
    out.paste(big, (pad, pad + 24))
    y = pad + 24 + big.height + pad
    for line in lines:
        d.text((pad, y), line, font=f_note, fill=(198, 198, 202))
        y += line_h
    return out


if __name__ == '__main__':
    sheet(True).save('/workspace/themesets-colour.png')
    sheet(False).save('/workspace/themesets-greyscale.png')
    crop_of(
        (101, 111, 175, 196), 6,
        'Liquid glass: one whole tile at 6x',
        'The artwork fills the tile and the bezel is the material: the backdrop bends and '
        'compresses into the rim, the rim carries the light on the top-left and is shaded on the '
        'far side, the edge is split about a pixel per channel, the tile casts a contact shadow, '
        'and the name sits on a ground of the tile\'s own tint.',
    ).save('/workspace/liquid-glass-tile-6x.png')
    crop_of(
        (14, 108, 348, 222), 3,
        'Liquid glass: the top row at 3x, the longest names',
        'One label size, wrapped at a space and never cut: Adobe Lightroom, Digital Wellbeing and '
        'Google Play Store are whole names on two lines, Amazon is one line, and each name sits on '
        'a ground sized to its own text, so a two-line name gets a taller ground rather than a '
        'wider one.',
    ).save('/workspace/liquid-glass-row-3x.png')
    print('wrote the sheets and the two crops')
