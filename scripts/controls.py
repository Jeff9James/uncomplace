"""The control languages, drawn from each theme's own control rules.

A theme is a material, a type and a control language. This module draws the app's controls in each
of the three languages the built-in themes speak: glass pods with a lit rim, terminal elements made
of characters and rules, and chunky bordered blocks with a hard shadow. Every shape and every size
comes from the theme's `controls` block and its type ramp, so what is on the screen is the JSON.
"""
import sys

import numpy as np

from PIL import Image, ImageDraw, ImageFont

import render_layout as R
from glass_material import draw_glass, glass_of

W, H = R.W_DP, R.H_DP
S = R.S

MONO = '/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf'
MONO_BOLD = '/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf'

_fonts = {}


def mono(size_dp, bold=False):
    px = max(1, int(round(size_dp * S)))
    key = ('mono', px, bold)
    if key not in _fonts:
        _fonts[key] = ImageFont.truetype(MONO_BOLD if bold else MONO, px)
    return _fonts[key]


def _linear(channel):
    c = channel / 255.0
    return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4


def luminance(rgb):
    return 0.2126 * _linear(rgb[0]) + 0.7152 * _linear(rgb[1]) + 0.0722 * _linear(rgb[2])


def contrast(a, b):
    la, lb = luminance(a), luminance(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


class Painter:
    """One theme's control language, applied to a canvas."""

    # Labels that could not be set inside their control, across every painter. Empty is the only
    # acceptable value in a proof sheet; proof_screens prints it so a fit failure is measured.
    overflow = []
    # Rows that needed more room than the theme's heightDp gave them, and by how much.
    grown = []
    # A control that draws a border and lets its last line's descender touch the inside edge.
    # Every bordered control reports here, so the fault cannot come back in the next one.
    violations = []
    cleared = []

    def __init__(self, theme, img):
        self.theme = theme
        self.img = img
        self.d = ImageDraw.Draw(img)
        self.rules = theme.d.get('controls', {}) or {}
        self.default = dict(self.rules.get('default', {}))
        self.ramp = dict(theme.type.get('ramp', {}) or {})
        self.family = theme.type.get('family', 'allo')
        self.rond = theme.type.get('roundness', 50)
        self.weight = 550 + theme.type.get('weightShift', 0)
        self.tracking = 0.01 + theme.type.get('trackingEm', 0.0)
        self.ink = theme.colour('onSurface', '#FFFFFF')
        self.fill = theme.colour('surface', '#222222')
        self.ground = theme.colour('background', '#000000')
        self.accent = theme.colour('primary', '#FF9E64')
        self.on_accent = theme.colour('onPrimary', '#000000')
        self.overflow = []
        self.action_rects = []

    # ---- the rule and the type ----

    def rule(self, control):
        merged = dict(self.default)
        merged.update(self.rules.get(control, {}) or {})
        return merged

    def size(self, role):
        defaults = {'display': 96, 'title': 22, 'sheetTitle': 20, 'search': 16, 'row': 16,
                    'body': 14, 'label': 12, 'caption': 11, 'section': 11}
        return self.ramp.get(role, defaults.get(role, 14))

    def font(self, role, bold=False):
        size = self.size(role)
        if self.family == 'pixel':
            return R.pixel_font(size)
        if self.family == 'mono':
            return mono(size, bold)
        return R.allo(size, self.weight + (150 if bold else 0), self.rond, self.tracking)

    def text(self, xy, string, role, colour=None, anchor='la', bold=False):
        self.d.text(xy, string, font=self.font(role, bold), fill=colour or self.ink, anchor=anchor)

    def line_height(self, role, bold=False):
        """The height a line really takes in the theme's own face.

        A pixel face draws far taller than its point size: 11sp of it is 23px of glyph. Taking the
        line height from the size instead of from the face is what let a descender reach a border.
        """
        return max(self.size(role) * S * 1.2, self.font(role, bold).getbbox('Ay')[3] + 1)

    def line_extent(self, string, role, bold=False):
        """How far below its top a line's glyphs actually reach, in pixels."""
        return self.font(role, bold).getbbox(string)[3]

    def text_bottom(self, xy, string, role, colour=None, anchor='la', bold=False):
        """Draw a line and report the pixel its lowest glyph reaches.

        A control that draws a border has to know where its last line actually ends: the line box
        is not the glyph, and a descender below the box is what touches a border.
        """
        self.text(xy, string, role, colour=colour, anchor=anchor, bold=bold)
        bbox = self.d.textbbox(xy, string, font=self.font(role, bold), anchor=anchor)
        return bbox[3]

    def width(self, string, role, bold=False):
        return self.font(role, bold).getlength(string)

    # The order a label may step down through when it does not fit. A row never grows a second
    # size on the same screen without saying so: it wraps first, and only steps down when wrapping
    # would need more lines than the control has room for.
    LADDER = ('row', 'body', 'label', 'caption')

    def wrap(self, string, role, maxw):
        """Greedy word wrap, measured with the theme's own face at [role]."""
        words = string.split(' ')
        lines, line = [], ''
        for word in words:
            trial = word if not line else f'{line} {word}'
            if self.width(trial, role) <= maxw or not line:
                line = trial
            else:
                lines.append(line)
                line = word
        if line:
            lines.append(line)
        return lines

    def fit(self, string, role, maxw, wrap_ok=True, max_lines=2):
        """The largest role in the ladder at which [string] fits [maxw], and its lines.

        Wrapping keeps the size and is preferred, because a name cut short reads as a different
        name; stepping down is the fallback when the control has no room for a second line.
        """
        start = self.LADDER.index(role) if role in self.LADDER else 0
        ladder = self.LADDER[start:]
        for r in ladder:
            if self.width(string, r) <= maxw:
                return r, [string]
            if wrap_ok:
                lines = self.wrap(string, r, maxw)
                if len(lines) <= max_lines and max(self.width(l, r) for l in lines) <= maxw:
                    return r, lines
        r = ladder[-1]
        lines = self.wrap(string, r, maxw)
        self.note_fit(string, r, maxw, lines)
        return r, lines

    def note_fit(self, string, role, maxw, lines):
        """Records a label that needed more lines than a control has room for."""
        widest = max(self.width(l, role) for l in lines)
        Painter.overflow.append((string, role, round(widest, 1), round(maxw, 1), len(lines)))

    # ---- surfaces ----

    def shape_radius(self, rule, rect):
        shape = rule.get('shape', 'rounded')
        if shape == 'square':
            return 0
        if shape == 'capsule':
            return rect[3] / 2.0 if False else (rect[2] - rect[0]) / 2.0
        return float(rule.get('radiusDp', 16)) * S

    def surface(self, rect, rule, fill_tint=None, alpha=1.0):
        """One control's ground, in whatever the theme says a surface is."""
        kind = rule.get('surface', 'none')
        x0, y0, x1, y1 = rect
        if kind == 'none':
            return
        if kind == 'glass':
            radius_dp = rule.get('radiusDp', 16)
            draw_glass(self.img, self.theme.backdrop, x0 / S, y0 / S, (x1 - x0) / S, (y1 - y0) / S,
                       radius_dp, glass_of(self.theme))
            self.d = ImageDraw.Draw(self.img)
            return
        radius = self.shape_radius(rule, rect)
        if kind == 'terminal':
            self.d.rectangle([x0, y0, x1, y1], fill=self.ground[:3] + (255,))
            self._terminal_edge(rect, rule)
            return
        if kind == 'block':
            # A hard shadow first, offset, then the fill and the border: a printed block.
            if rule.get('shadow') == 'hard':
                self.d.rectangle([x0 + 4 * S, y0 + 4 * S, x1 + 4 * S, y1 + 4 * S],
                                 fill=self.ink[:3] + (255,))
            self.d.rectangle([x0, y0, x1, y1], fill=self.fill[:3] + (255,))
            if rule.get('edge') == 'border':
                self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (255,), width=3 * S)
            return
        # panel: a flat fill, and every edge and both shadows the rule names - a theme whose
        # language is a hard border on a flat panel separates a dialog with that border and its
        # offset, and drawing neither is what makes a dialog the same colour as its page.
        shadow = rule.get('shadow')
        if shadow == 'hard':
            self.d.rounded_rectangle([x0 + 4 * S, y0 + 4 * S, x1 + 4 * S, y1 + 4 * S],
                                     radius=radius, fill=self.ink[:3] + (140,))
        elif shadow == 'contact':
            self.d.rounded_rectangle([x0, y0 + 2 * S, x1, y1 + 2 * S], radius=radius,
                                     fill=(0, 0, 0, 56))
        self.d.rounded_rectangle([x0, y0, x1, y1], radius=radius,
                                 fill=self.fill[:3] + (255,))
        edge = rule.get('edge', 'none')
        if edge == 'rule':
            self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (90,), width=1)
        elif edge == 'border':
            self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (255,), width=3 * S)
        elif edge in ('bracket',):
            self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (255,), width=1)
        elif edge == 'rim':
            self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (140,), width=1)

    def _terminal_edge(self, rect, rule):
        x0, y0, x1, y1 = rect
        edge = rule.get('edge', 'none')
        ink = self.ink[:3] + (255,)
        if edge == 'rule':
            self.d.line([x0, y1, x1, y1], fill=ink, width=1)
        elif edge == 'bracket':
            self.d.rectangle([x0, y0, x1, y1], outline=ink, width=1)
            for cx, cy in ((x0, y0), (x1, y0), (x0, y1), (x1, y1)):
                self.d.rectangle([cx - 1, cy - 1, cx + 1, cy + 1], fill=ink)

    # ---- controls ----

    def toggle(self, rect, on):
        rule = self.rule('toggle')
        kind = rule.get('surface', 'none')
        x0, y0, x1, y1 = rect
        if kind == 'terminal':
            self.text(((x0 + x1) / 2, (y0 + y1) / 2), '[ X ]' if on else '[   ]', 'label',
                      anchor='mm')
            return
        if kind == 'block':
            self.surface(rect, rule)
            pad = 3 * S
            if on:
                self.d.rectangle([x1 - (y1 - y0) + pad, y0 + pad, x1 - pad, y1 - pad],
                                 fill=self.ink[:3] + (255,))
            else:
                self.d.rectangle([x0 + pad, y0 + pad, x0 + (y1 - y0) - pad, y1 - pad],
                                 outline=self.ink[:3] + (255,), width=2 * S)
            return
        # glass: the track is a channel and the knob is a solid thing sitting in it, nearly as
        # tall as the channel with a small inset, so the switch reads as a position, not a dot.
        self.surface(rect, rule)
        pad = rule.get('insetDp', 4) * S
        knob_d = (y1 - y0) - 2 * pad
        cx = (x1 - pad - knob_d) if on else (x0 + pad)
        ky0 = y0 + pad
        self.d.rounded_rectangle([cx, ky0, cx + knob_d, ky0 + knob_d], radius=knob_d / 2,
                                 fill=self.accent[:3] + (255,))
        # a lit top edge, so the knob is the same material as everything else on the page
        self.d.arc([cx, ky0, cx + knob_d, ky0 + knob_d], 190, 350,
                   fill=(255, 255, 255, 130), width=max(1, int(1.5 * S)))

    def slider(self, rect, fraction):
        rail = self.rule('sliderRail')
        kind = rail.get('surface', 'none')
        x0, y0, x1, y1 = rect
        mid = (y0 + y1) / 2
        if kind == 'terminal':
            cells = 22
            filled = int(round(cells * fraction))
            bar = '[' + '#' * filled + '-' * (cells - filled) + ']'
            self.text((x0, mid), bar, 'label', anchor='lm')
            return
        if kind == 'block':
            self.surface([x0, mid - (y1 - y0) / 2, x1, mid + (y1 - y0) / 2], rail)
            cells = 16
            filled = int(round(cells * fraction))
            step = (x1 - x0) / cells
            for i in range(filled):
                self.d.rectangle([x0 + i * step + 2, y0 + 2, x0 + (i + 1) * step - 2, y1 - 2],
                                 fill=self.ink[:3] + (255,))
            knob_rule = self.rule('sliderKnob')
            kw = 12 * S
            kx = x0 + (x1 - x0) * fraction - kw / 2
            self.surface([kx, y0 - 6 * S, kx + kw, y1 + 6 * S], knob_rule)
            return
        # glass: a rail, a filled portion, and a knob with its own rim
        self.surface([x0, mid - 4 * S, x1, mid + 4 * S], rail)
        self.d.rounded_rectangle([x0, mid - 4 * S, x0 + (x1 - x0) * fraction, mid + 4 * S],
                                 radius=4 * S, fill=self.accent[:3] + (230,))
        knob_rule = self.rule('sliderKnob')
        kd = 24 * S
        kx = x0 + (x1 - x0) * fraction - kd / 2
        self.surface([kx, mid - kd / 2, kx + kd, mid + kd / 2], knob_rule)

    def chips(self, rect, labels, selected):
        rule = self.rule('segmentedChips')
        kind = rule.get('surface', 'none')
        x0, y0, x1, y1 = rect
        gap = 6 * S
        each = (x1 - x0 - gap * (len(labels) - 1)) / len(labels)
        for index, label in enumerate(labels):
            cx0 = x0 + index * (each + gap)
            cell = [cx0, y0, cx0 + each, y1]
            on = index == selected
            if kind == 'terminal':
                self.text(((cell[0] + cell[2]) / 2, (y0 + y1) / 2),
                          f'[{label}]' if on else f' {label} ', 'label', anchor='mm',
                          colour=self.ink if on else self.ink[:3] + (140,))
                continue
            if kind == 'block':
                self.surface(cell, rule)
                if on:
                    self.d.rectangle([cell[0] + 3 * S, cell[1] + 3 * S, cell[2] - 3 * S,
                                      cell[3] - 3 * S], fill=self.ink[:3] + (255,))
                self.text(((cell[0] + cell[2]) / 2, (cell[1] + cell[3]) / 2), label, 'label',
                          anchor='mm', colour=self.fill if on else self.ink)
                continue
            self.surface(cell, rule, alpha=1.0 if on else 0.6)
            if on:
                self.d.rounded_rectangle(
                    [cell[0] + 4 * S, cell[1] + 4 * S, cell[2] - 4 * S, cell[3] - 4 * S],
                    radius=rule.get('radiusDp', 17) * S,
                    fill=self.accent[:3] + (90,))
            self.text(((cell[0] + cell[2]) / 2, (cell[1] + cell[3]) / 2), label, 'label',
                      anchor='mm')

    def button(self, rect, label, primary):
        rule = self.rule('primaryButton' if primary else 'secondaryButton')
        kind = rule.get('surface', 'none')
        x0, y0, x1, y1 = rect
        if kind == 'terminal':
            # A terminal's button is a bordered cell. Brightness says which is the primary one;
            # a bracketed label was never enough to say a thing can be pressed.
            if rule.get('edge') == 'bracket':
                self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (210,), width=1)
            self.text(((x0 + x1) / 2, (y0 + y1) / 2), label, 'label', anchor='mm',
                      colour=self.ink if primary else self.ink[:3] + (170,))
            return
        if kind == 'block':
            if primary:
                # A printed block has no tint to lean on, so the primary button is inverted: the
                # ink is the fill and the ground is the type.
                self.d.rectangle([x0 + 4 * S, y0 + 4 * S, x1 + 4 * S, y1 + 4 * S],
                                 fill=self.ink[:3] + (255,))
                self.d.rectangle([x0, y0, x1, y1], fill=self.ink[:3] + (255,))
                self.text(((x0 + x1) / 2, (y0 + y1) / 2), label, 'label', anchor='mm',
                          colour=self.fill)
            else:
                self.surface(rect, rule)
                self.text(((x0 + x1) / 2, (y0 + y1) / 2), label, 'label', anchor='mm')
            return
        self.surface(rect, rule)
        if primary:
            self.d.rounded_rectangle([x0 + 2, y0 + 2, x1 - 2, y1 - 2],
                                     radius=rule.get('radiusDp', 24) * S,
                                     fill=self.accent[:3] + (150,))
            self.text(((x0 + x1) / 2, (y0 + y1) / 2), label, 'label', anchor='mm',
                      colour=self.on_accent)
        else:
            self.text(((x0 + x1) / 2, (y0 + y1) / 2), label, 'label', anchor='mm')

    def row(self, rect, title, description=None, trailing=None, reserve=0):
        """A settings row. [reserve] is the width the trailing control needs, in pixels.

        A title never changes size to fit and never runs under the trailing control: it wraps, and
        the row is as tall as its content needs. Two rows in one list at two sizes is the same
        fault as two names at two sizes in one grid.
        """
        rule = self.rule('settingsRow' if description else 'settingsHubRow')
        kind = rule.get('surface', 'none')
        x0, y0, x1, given = rect
        inset = rule.get('insetDp', 12) * S
        avail = (x1 - inset - reserve) - (x0 + inset)
        # The theme says which type role a row's title is set in; the renderer does not decide.
        # A terminal row is a command line: a prompt, then the label in caps.
        label = f'> {title.upper()}' if kind == 'terminal' else title
        role, lines = self.fit(label, rule.get('type', 'row'), avail, wrap_ok=True)
        drole, dlines = (self.fit(description, 'caption', avail, wrap_ok=True)
                         if description else (None, []))
        lh = self.line_height(role)
        dlh = self.line_height(drole) if drole else 0
        need = 2 * inset + lh * len(lines) + (4 * S + dlh * len(dlines) if dlines else 0)
        height = max(given - y0, need)
        y1 = y0 + height
        if height > given - y0 + 0.5:
            self.grown.append((title, round((given - y0) / S, 1), round(height / S, 1)))
        if kind == 'terminal':
            self.text((x0, y0 + inset + lh / 2), lines[0], role, anchor='lm')
            if description:
                # tight under its own title, so the space left over falls before the next row
                # rather than between a title and the line that explains it
                self.text((x0, y0 + inset + lh + 3 * S), description, 'caption', anchor='lm',
                          colour=self.ink[:3] + (150,))
            self.d.line([x0, y1, x1, y1], fill=self.ink[:3] + (70,), width=1)
        else:
            self.surface([x0, y0, x1, y1], rule)
            top = y0 + (height - (need - 2 * inset)) / 2 + inset
            for i, line in enumerate(lines):
                self.text((x0 + inset, top + lh * i + lh / 2), line, role, anchor='lm')
            if dlines:
                for i, line in enumerate(dlines):
                    self.text((x0 + inset, top + lh * len(lines) + 4 * S + dlh * i + dlh / 2),
                              line, drole, anchor='lm', colour=self.ink[:3] + (185,))
        if trailing == 'chevron':
            self.text((x1 - inset, (y0 + y1) / 2), '\u203a' if kind != 'terminal' else '>',
                      'title' if kind != 'terminal' else 'row', anchor='rm')
        return y1

    def permission_row(self, rect, title, note, granted, on='Granted', off='Not granted',
                       action='Allow'):
        """A permission row: what it is, what its state is, and the action that asks for it.

        Not granted means the row carries its action; granted means the action goes and the state
        carries the accent and a tick. The state is set in its own role, smaller than the row's
        title and on the title's baseline - at the title's size it reads as a second title.
        """
        rule = self.rule('permissionRow')
        kind = rule.get('surface', 'none')
        x0, y0, x1, given = rect
        inset = rule.get('insetDp', 12) * S
        state = on if granted else off
        state_label = f'[ {state.upper()} ]' if kind == 'terminal' else state
        state_role = 'state'
        sw = self.width(state_label, state_role) + (12 * S if granted else 0)

        ar = self.rule('rowAction')
        ah = min(ar.get('heightDp', 32) * S, (given - y0) - 2 * inset)
        aw = self.width(action, ar.get('type', 'label')) + 2 * ar.get('insetDp', 12) * S
        action_w = 0 if granted else aw + 10 * S

        avail = (x1 - inset - action_w - sw - 10 * S) - (x0 + inset)
        role, lines = self.fit(title, rule.get('type', 'body'), avail, wrap_ok=True)
        drole, dlines = self.fit(note, 'caption', avail, wrap_ok=True)
        lh = self.line_height(role)
        slh = self.line_height(state_role)
        dlh = self.line_height(drole)
        border = self.border_width(kind, rule)
        desc_extent = self.line_extent(dlines[-1], drole) if dlines else 0
        need = (2 * inset + max(lh, slh) + 4 * S + dlh * (len(dlines) - 1)
                + max(dlh, desc_extent) + border + inset)
        y1 = max(given, y0 + need)
        if y1 > given + 0.5:
            self.grown.append((f'permissionRow: {title}', round((given - y0) / S, 1),
                               round((y1 - y0) / S, 1)))
        if kind == 'terminal':
            self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (200,), width=1)
        else:
            self.surface([x0, y0, x1, y1], rule)

        # centre the content, not the content plus the border: the border sits inside the edge
        top = y0 + (y1 - y0 - (need - 2 * inset - border)) / 2 + inset
        baseline = top + lh * 0.8
        self.text((x0 + inset, baseline), lines[0], role, anchor='ls')

        sx = x1 - inset - action_w
        if granted:
            tick = 5 * S
            self.d.line([sx - sw + 1 * S, baseline - tick * 0.9,
                         sx - sw + tick * 0.5, baseline - tick * 0.2],
                        fill=self.accent[:3] + (255,), width=max(1, int(1.6 * S)))
            self.d.line([sx - sw + tick * 0.5, baseline - tick * 0.2,
                         sx - sw + tick * 1.6, baseline - tick * 1.7],
                        fill=self.accent[:3] + (255,), width=max(1, int(1.6 * S)))
            self.text((sx, baseline), state_label, state_role, anchor='rs', colour=self.accent)
        else:
            self.text((sx, baseline), state_label, state_role, anchor='rs',
                      colour=self.ink[:3] + (165,))
            bx1 = x1 - inset
            bx0 = bx1 - aw
            by0 = (y0 + y1) / 2 - ah / 2
            self.row_action([bx0, by0, bx1, by0 + ah], action, ar)

        last_bottom = None
        for i, line in enumerate(dlines):
            last_bottom = self.text_bottom((x0 + inset, top + lh + 4 * S + i * dlh), line,
                                           drole, colour=self.ink[:3] + (170,), anchor='la')
        self.check_border('permissionRow', y1, last_bottom, inset, border)
        return y1

    def border_width(self, kind, rule):
        """The border the theme actually draws, in pixels.

        One place decides this, so a control cannot claim a border it does not draw (and skip the
        clearance check), or draw one it does not count.
        """
        if kind == 'terminal':
            return 1 * S
        if kind == 'block':
            return 3 * S
        return 1 * S if rule.get('edge') != 'none' else 0

    def check_border(self, control, bottom, last_bottom, inset, border):
        """The last line has to clear the inside edge of a border by the theme's own inset."""
        if last_bottom is None or border <= 0:
            return
        clear = (bottom - border) - last_bottom
        Painter.cleared.append((control, round(clear / S, 1), round(inset / S, 1)))
        if clear + 0.5 < inset:
            Painter.violations.append(
                (control, round(clear / S, 1), round(inset / S, 1)))

    def row_action(self, rect, label, rule):
        """The action inside a row, in the theme's own language."""
        self.action_rects.append(rect)
        kind = rule.get('surface', 'none')
        x0, y0, x1, y1 = rect
        if kind == 'terminal':
            self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (210,), width=1)
            self.text(((x0 + x1) / 2, (y0 + y1) / 2), label, rule.get('type', 'label'),
                      anchor='mm')
            return
        self.surface(rect, rule)
        if rule.get('tint') == 'accent':
            self.d.rounded_rectangle([x0, y0, x1, y1],
                                     radius=self.shape_radius(rule, rect),
                                     fill=self.accent[:3] + (255,))
            self.text(((x0 + x1) / 2, (y0 + y1) / 2), label, rule.get('type', 'label'),
                      anchor='mm', colour=self.on_accent)
            return
        self.text(((x0 + x1) / 2, (y0 + y1) / 2), label, rule.get('type', 'label'),
                  anchor='mm')

    def top_bar(self, rect, title, back=True):
        rule = self.rule('topBar')
        x0, y0, x1, y1 = rect
        self.surface(rect, rule)
        kind = rule.get('surface', 'none')
        inset = rule.get('insetDp', 16) * S
        if kind == 'terminal':
            line = '\u2500' * 34
            self.text((x0 + inset, (y0 + y1) / 2), title.upper(), 'title', anchor='lm')
            self.d.line([x0, y1, x1, y1], fill=self.ink[:3] + (200,), width=1)
            return
        if back:
            self.text((x0 + inset, (y0 + y1) / 2), '<', 'title', anchor='lm')
        self.text(((x0 + x1) / 2, (y0 + y1) / 2), title, 'title', anchor='mm', bold=True)

    def search(self, rect, placeholder):
        rule = self.rule('searchField')
        kind = rule.get('surface', 'none')
        x0, y0, x1, y1 = rect
        if kind == 'terminal':
            self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (200,), width=1)
            self.text((x0 + 8 * S, (y0 + y1) / 2), f'/ {placeholder}', 'search', anchor='lm')
            return
        self.surface(rect, rule)
        inset = rule.get('insetDp', 16) * S
        # The magnifier is drawn: a font that lacks the character draws a box instead.
        cy = (y0 + y1) / 2
        r = 5 * S
        self.d.ellipse([x0 + inset, cy - r, x0 + inset + 2 * r, cy + r],
                       outline=self.ink[:3] + (200,), width=max(1, int(1.5 * S)))
        self.d.line([x0 + inset + 2 * r * 0.75, cy + r * 0.75, x0 + inset + 2 * r * 1.3,
                     cy + r * 1.3], fill=self.ink[:3] + (200,), width=max(1, int(1.5 * S)))
        self.text((x0 + inset + 20 * S, cy), placeholder, 'search', anchor='lm',
                  colour=self.ink[:3] + (170,))

    def banner(self, rect, title, body, action):
        """A banner: a message, and the one control in it that does something.

        The action is a button, sized to its own label and drawn with the theme's primary button
        rule. Plain text at the end of a sentence says nothing about being tappable, and this is
        the only control in the banner that does anything. The banner is as tall as its message:
        a second line of body text is not allowed to fall out of the bottom.
        """
        rule = self.rule('banner')
        kind = rule.get('surface', 'none')
        x0, y0, x1, given = rect
        inset = rule.get('insetDp', 16) * S
        btn = self.rule('primaryButton')
        btype = btn.get('type', 'label')
        bh = min(btn.get('heightDp', 44) * S, (given - y0) - 1.4 * inset)
        bw = self.width(action, btype) + 2 * btn.get('insetDp', 16) * S
        bx1 = x1 - inset
        bx0 = bx1 - bw
        avail = (bx0 - inset) - (x0 + inset)
        trole = rule.get('type', 'body')
        trole, tlines = self.fit(f'! {title}' if kind == 'terminal' else title, trole, avail)
        drole, dlines = self.fit(body, 'caption', avail)
        tlh = self.line_height(trole)
        dlh = self.line_height(drole)
        # The border is drawn on the inside of the block, so it takes room from the last line.
        border = self.border_width(kind, rule)
        desc_extent = self.line_extent(dlines[-1], drole) if dlines else 0
        need = (inset + tlh + 4 * S + dlh * (len(dlines) - 1) + max(dlh, desc_extent)
                + inset + border + inset)
        y1 = max(given, y0 + need)
        if y1 > given + 0.5:
            self.grown.append((f'banner: {title}', round((given - y0) / S, 1), round((y1 - y0) / S, 1)))
        if kind == 'terminal':
            self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (200,), width=1)
        else:
            self.surface([x0, y0, x1, y1], rule)
        top = y0 + (y1 - y0 - (need - 2 * inset - border)) / 2 + inset
        self.text((x0 + inset, top), tlines[0], trole, anchor='la', bold=kind != 'terminal')
        last_bottom = None
        for i, line in enumerate(dlines):
            last_bottom = self.text_bottom((x0 + inset, top + tlh + 4 * S + i * dlh), line,
                                           drole, anchor='la',
                                           colour=self.ink[:3] + (185 if kind != 'terminal' else 170,))
        self.check_border('banner', y1, last_bottom, inset, border)
        by0 = (y0 + y1) / 2 - bh / 2
        self.button([bx0, by0, bx1, by0 + bh], action, primary=True)
        return y1

    def dialog(self, rect, title, body, confirm, cancel):
        rule = self.rule('dialog')
        kind = rule.get('surface', 'none')
        x0, y0, x1, y1 = rect
        if kind == 'terminal':
            self.d.rectangle([x0, y0, x1, y1], fill=self.ground[:3] + (255,))
            self.d.rectangle([x0, y0, x1, y1], outline=self.ink[:3] + (255,), width=1)
            head = f'+- {title.upper()} '
            room = int(((x1 - x0) - 24 * S - self.width(head, 'title')) / self.width('-', 'title'))
            self.text((x0 + 12 * S, y0 + 14 * S), head + '-' * max(0, room), 'title', anchor='la')
            for index, line in enumerate(body):
                self.text((x0 + 12 * S, y0 + 44 * S + index * 18 * S), f'| {line}', 'body',
                          anchor='la')
            btn = self.rule('primaryButton')
            bh = btn.get('heightDp', 32) * S
            cw = self.width(confirm, btn.get('type', 'label')) + 2 * btn.get('insetDp', 10) * S
            xw = self.width(cancel, btn.get('type', 'label')) + 2 * btn.get('insetDp', 10) * S
            right = x1 - 12 * S
            self.button([right - cw, y1 - 12 * S - bh, right, y1 - 12 * S], confirm, True)
            self.button([right - cw - 10 * S - xw, y1 - 12 * S - bh, right - cw - 10 * S,
                         y1 - 12 * S], cancel, False)
            return
        self.surface(rect, rule)
        inset = rule.get('insetDp', 24) * S
        self.text((x0 + inset, y0 + inset), title, 'sheetTitle', anchor='la', bold=True)
        wrapped = []
        for line in body:
            words, current = line.split(), ''
            for word in words:
                candidate = (current + ' ' + word).strip()
                if self.width(candidate, 'body') <= (x1 - x0) - 2 * inset or not current:
                    current = candidate
                else:
                    wrapped.append(current)
                    current = word
            wrapped.append(current)
        for index, line in enumerate(wrapped):
            self.text((x0 + inset, y0 + inset + 34 * S + index * 20 * S), line, 'body',
                      anchor='la', colour=self.ink[:3] + (215,))
        bw = 96 * S
        bh = 40 * S
        self.button([x1 - inset - bw * 2 - 10 * S, y1 - inset - bh, x1 - inset - bw,
                     y1 - inset], cancel, primary=False)
        self.button([x1 - inset - bw, y1 - inset - bh, x1 - inset, y1 - inset], confirm,
                    primary=True)

    def wash(self, modal=None):
        """The colour a scrim puts over the page.

        A scrim takes the page back; it never brings it forward. The theme's surface is the wrong
        base for that, because on a light theme the surface is lighter than the page. So the wash
        is the ground on a dark theme and the ink on a light one, and the page behind a dialog
        always measures darker than the page did.
        """
        modal = modal or self.rules.get('modal', {}) or {}
        amount = float(modal.get('amount', 0.45))
        if luminance(self.ground) < 0.45:
            return self.ground[:3] + (int(round(255 * amount)),)
        return self.ink[:3] + (int(round(255 * amount * 0.35)),)

    def scrim(self, modal=None):
        """What a theme does to the page behind a dialog or a sheet.

        Not one grey scrim shared by three themes: glass takes the light away, a terminal goes
        darker and keeps its scanlines, a poster takes a second impression and greys back.
        """
        modal = modal or self.rules.get('modal', {}) or {}
        kind = modal.get('scrim', 'dim')
        amount = float(modal.get('amount', 0.45))
        w, h = self.img.size
        layer = Image.new('RGBA', (w, h), (0, 0, 0, 0))
        d = ImageDraw.Draw(layer)
        wash = self.wash(modal)
        if kind in ('dim', 'darker'):
            alpha = int(round(255 * amount * (1.35 if kind == 'darker' else 1.0)))
            d.rectangle([0, 0, w, h], fill=(0, 0, 0, min(255, alpha)))
        elif kind == 'frost':
            # Glass: the page is still there, one sheet of light away.
            d.rectangle([0, 0, w, h], fill=wash)
            d.rectangle([0, 0, w, h], fill=(255, 255, 255, 31))
        elif kind == 'veil':
            # A light page goes soft rather than dark.
            d.rectangle([0, 0, w, h], fill=wash)
            d.rectangle([0, 0, w, h], fill=(255, 255, 255, 24))
        elif kind == 'scanline':
            d.rectangle([0, 0, w, h], fill=wash)
            step = max(2, int(round(4 * S)))
            stroke = max(1, int(round(1 * S)))
            for yy in range(0, h, step):
                d.rectangle([0, yy, w, yy + stroke], fill=self.ink[:3] + (31,))
        elif kind == 'grid':
            d.rectangle([0, 0, w, h], fill=wash)
            step = max(4, int(round(16 * S)))
            stroke = max(1, int(round(1 * S)))
            for yy in range(0, h, step):
                d.rectangle([0, yy, w, yy + stroke], fill=self.ink[:3] + (26,))
            for xx in range(0, w, step):
                d.rectangle([xx, 0, xx + stroke, h], fill=self.ink[:3] + (26,))
        elif kind == 'stripe':
            d.rectangle([0, 0, w, h], fill=wash)
            step = max(4, int(round(12 * S)))
            wide = max(2, int(round(6 * S)))
            for xx in range(0, w, step):
                d.rectangle([xx, 0, xx + wide, h], fill=self.ink[:3] + (18,))
        elif kind == 'vignette':
            # The ground is solid, so the modal closes the frame in from the edges.
            d.rectangle([0, 0, w, h], fill=(0, 0, 0, int(round(255 * amount * 0.45))))
            gradient = np.zeros((h, w, 4), dtype=np.uint8)
            yy, xx = np.mgrid[0:h, 0:w]
            cx, cy = w / 2.0, h / 2.0
            radius = (max(w, h) * 0.75)
            dist = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / radius
            alpha = np.clip(dist, 0.0, 1.0) * (255 * amount)
            gradient[..., 3] = alpha.astype(np.uint8)
            layer.alpha_composite(Image.fromarray(gradient, 'RGBA'))
            d = ImageDraw.Draw(layer)
        elif kind == 'hatch':
            d.rectangle([0, 0, w, h], fill=wash)
            step = max(3, int(round(5 * S)))
            dot = max(1, int(round(1.5 * S)))
            for yy in range(step // 2, h, step):
                offset = step // 2 if (yy // step) % 2 else 0
                for xx in range(offset, w, step):
                    d.rectangle([xx, yy, xx + dot, yy + dot], fill=self.ink[:3] + (105,))
        self.img.alpha_composite(layer)
        self.d = ImageDraw.Draw(self.img)

    def toast(self, rect, message):
        rule = self.rule('toast')
        x0, y0, x1, y1 = rect
        if rule.get('surface') == 'terminal':
            self.text(((x0 + x1) / 2, (y0 + y1) / 2), f'[ {message} ]', 'label', anchor='mm')
            return
        self.surface(rect, rule)
        self.text(((x0 + x1) / 2, (y0 + y1) / 2), message, 'label', anchor='mm')

    def circular_button(self, centre, diameter, glyph, word=None):
        """A round control, the way a lock screen's flashlight and battery are.

        The glyph is drawn rather than typed: a font that lacks the character draws a box, and a
        box in the middle of a button is worse than no button at all. A language that cannot draw
        the icon says the word instead - [FLASH], not [F], because a letter is not an icon.
        """
        rule = self.rule('iconButton')
        kind = rule.get('surface', 'none')
        cx, cy = centre
        ink = self.ink[:3] + (255,)
        if kind == 'terminal':
            label = word or glyph.upper()
            h = rule.get('heightDp', 28) * S
            inset = rule.get('insetDp', 8) * S
            w = self.width(label, rule.get('type', 'label')) + 2 * inset
            self.d.rectangle([cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2],
                             outline=self.ink[:3] + (210,), width=1)
            self.text((cx, cy), label, rule.get('type', 'label'), anchor='mm')
            return
        r = diameter / 2
        box = [cx - r, cy - r, cx + r, cy + r]
        self.surface(box, rule)
        g = r * 0.42
        if glyph == 'flash':
            self.d.polygon([(cx - g * 0.35, cy - g), (cx + g * 0.55, cy - g),
                            (cx + g * 0.05, cy - g * 0.1), (cx + g * 0.45, cy - g * 0.1),
                            (cx - g * 0.55, cy + g), (cx - g * 0.05, cy + g * 0.05),
                            (cx - g * 0.45, cy + g * 0.05)], fill=ink)
        else:
            # a battery: body, a nub on the far end, and a charge level inside it
            bw, bh = g * 1.9, g * 1.15
            self.d.rounded_rectangle([cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2],
                                     radius=g * 0.25, outline=ink, width=max(1, int(1.5 * S)))
            self.d.rectangle([cx + bw / 2, cy - bh * 0.22, cx + bw / 2 + g * 0.22,
                              cy + bh * 0.22], fill=ink)
            self.d.rectangle([cx - bw / 2 + 2 * S, cy - bh / 2 + 2 * S,
                              cx - bw / 2 + bw * 0.55, cy + bh / 2 - 2 * S], fill=ink)
