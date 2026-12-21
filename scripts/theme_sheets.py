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
    'is the one thing with no edges for the rim to bend.',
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


def tile_crop(box_dp, zoom=3, out_size=(900, 900)):
    """One whole tile at 3x: the glass, its rim, the artwork inside it and the name under it.

    The crop is taken from the 2x render, so 3x of the drawn size is a 6x enlargement of the file.
    """
    src = Image.open('/tmp/render-liquid-glass.png').convert('RGB')
    left, top, right, bottom = (int(v * 2) for v in box_dp)
    crop = src.crop((left, top, right, bottom))
    big = crop.resize((crop.width * (zoom * 2), crop.height * (zoom * 2)), Image.NEAREST)
    if big.width > out_size[0]:
        big = big.crop((0, 0, out_size[0], out_size[1]))
    pad, line_h = 14, 18
    f_label = ImageFont.truetype(FONT_BOLD, 15)
    f_note = ImageFont.truetype(FONT, 12)
    lines = wrap(
        ImageDraw.Draw(Image.new('RGB', (10, 10))),
        'One whole glass tile at 3x. The artwork fills the tile and the bezel is the material: the '
        'backdrop bends and compresses into the rim, the rim carries the light on the top-left and '
        'is shaded on the far side, the edge is split about a pixel per channel, the tile casts a '
        'contact shadow on the wallpaper, and the name sits on a plate of the tile\'s own tint.',
        f_note,
        big.width,
    )
    out = Image.new('RGB', (big.width + 2 * pad, pad + 24 + big.height + pad + len(lines) * line_h + pad),
                    (22, 22, 24))
    d = ImageDraw.Draw(out)
    d.text((pad, pad), 'Liquid glass: one whole tile at 3x', font=f_label, fill=(240, 240, 240))
    out.paste(big, (pad, pad + 24))
    y = pad + 24 + big.height + pad
    for line in lines:
        d.text((pad, y), line, font=f_note, fill=(198, 198, 202))
        y += line_h
    return out


if __name__ == '__main__':
    sheet(True).save('/workspace/themesets-colour.png')
    sheet(False).save('/workspace/themesets-greyscale.png')
    tile_crop((101, 111, 175, 196)).save('/workspace/liquid-glass-tile-3x.png')
    print('wrote themesets-colour.png, themesets-greyscale.png, liquid-glass-tile-3x.png')
