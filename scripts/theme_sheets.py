"""Builds the two sheets the theme work is judged on, with the labels that keep them honest."""
from PIL import Image, ImageDraw, ImageFont

THEMES = ['hacker-terminal', 'pixelated', 'glassmorphism']
NAMES = {
    'hacker-terminal': 'Hacker terminal',
    'pixelated': 'Pixelated',
    'glassmorphism': 'Glassmorphism',
}
NOTES = [
    'Hacker terminal: a list. One app per row, numbered, 28dp monochrome icon, name beside it; '
    'the time as seven-segment bars; scanlines on its own black.',
    'Pixelated: a poster. Block digits at 1.6x, three columns of 64dp pixel icons, no names at all, '
    'a 6dp margin on the left and a 26dp one on the right.',
    'Glassmorphism: a surface. A centred compact clock on a rounded glass plate, four columns of '
    '56dp icons on pill plates over a blurred photograph.',
]
FONT = '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
FONT_BOLD = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
CAPTION = ('Reference render of the layout rules in scripts/render_layout.py, drawn from the theme JSON '
           'at 360x800dp. Not an app screenshot: the app\'s own renders are made by ThemeRenderTest '
           'and ThemeGreyscaleTest on CI.')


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
        img = Image.open(f'/tmp/render-{t}{"" if colour else "-grey"}.png').convert('RGB')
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


if __name__ == '__main__':
    sheet(True).save('/workspace/themesets-colour.png')
    sheet(False).save('/workspace/themesets-greyscale.png')
    print('wrote /workspace/themesets-colour.png and themesets-greyscale.png')
