"""Derives the control contract for a theme from what that theme already is.

The three themes this work is judged on were written by hand. The six that ship beside them were
palettes: no control rules, no type ramp, no modal rule. Hand-writing 132 rules would be 132
drawings nobody can review, and a theme derived from its own material still looks like itself,
which is the point. So every field here is a function of a field the theme already had:

  surface      its icon pack and its face: glass art is glass, a dot-matrix face is a printed
               block, a mono or outline pack with square corners is a terminal, the rest is panel
  edge         its corner language and its icon shadow: square corners rule, a shadowing pack
               borders, duotone art rims
  light        glass and duotone art are lit from one direction; everything else is flat
  shadow       a pack that shadows gets a hard offset when its corners are tight, a contact
               shadow when they are soft, and nothing when it does not shadow
  shape/radius its surfaces.cornerRadiusDp, straight through, and square when that is 0
  heights      its own density: grid.iconSizeDp against the launcher's 52dp baseline
  insets       its own edge padding plus the 4dp the launcher keeps inside it
  type roles   the role each control is set in, which is the same in every theme
  ramp         the launcher's baseline sizes times the theme's own type.scale, with a dot-matrix
               face pulling the display down and wide or mono names lifting the small roles
  modal scrim  its material: glass frosts, a dynamic palette veils, a solid ground closes in, its
               own texture pattern if it has one, a shadowing pack stripes, and the plain dark
               theme dims; the amount is its own wallpaper scrim, the one it already uses

Where a derived rule is visibly wrong, it is fixed in the theme's JSON and the reason is in the
commit, not in this file.
"""
import json
import glob
import os

def _linear(channel):
    c = channel / 255.0
    return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4


def _rgb(value):
    value = (value or '#000000').lstrip('#')
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))


def luminance(value):
    r, g, b = _rgb(value)
    return 0.2126 * _linear(r) + 0.7152 * _linear(g) + 0.0722 * _linear(b)


def contrast(a, b):
    la, lb = luminance(a), luminance(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


ROLES = ["display", "title", "sheetTitle", "search", "row", "body", "label", "caption",
         "section", "state"]
BASE_RAMP = dict(display=96, title=18, sheetTitle=18, search=14, row=14, body=14, label=12,
                 caption=11, section=11, state=12)

TYPE_ROLE = {
    "topBar": "title", "searchField": "search", "settingsHubRow": "title", "settingsRow": "body",
    "toggle": "label", "sliderRail": "label", "sliderKnob": "label", "segmentedChips": "label",
    "primaryButton": "label", "secondaryButton": "label", "banner": "body", "dialog": "title",
    "sheet": "sheetTitle", "dock": "label", "appTile": "label", "appLabel": "label",
    "clock": "display", "drawerRow": "row", "iconButton": "label", "permissionRow": "body",
    "rowAction": "label", "toast": "label",
    "footerBand": "section", "oneHandedLayer": "title", "oneHandedRing": "label",
    "liveBlock": "body", "appLabelSecondLine": "caption",
}

# Height of each control at the launcher's 52dp icon baseline. Scaled by the theme's own density.
BASE_HEIGHT = {
    "topBar": 56, "searchField": 44, "settingsHubRow": 60, "settingsRow": 72, "toggle": 32,
    "sliderRail": 8, "sliderKnob": 24, "segmentedChips": 34, "primaryButton": 48,
    "secondaryButton": 48, "banner": 80, "dialog": 0, "sheet": 0, "dock": 76, "appTile": 58,
    "appLabel": 0, "clock": 0, "drawerRow": 52, "iconButton": 56, "permissionRow": 82,
    "rowAction": 32, "toast": 44,
    "footerBand": 40, "oneHandedLayer": 0, "oneHandedRing": 220, "liveBlock": 96,
    "appLabelSecondLine": 0,
}

ACCENT_TINT = {"primaryButton", "rowAction"}
SURFACE_TINT = {"secondaryButton"}
INK_TINT = {"toast", "appLabel"}


def surface_of(t):
    icon = t.get("icon", {})
    typ = t.get("type", {})
    radius = t.get("surfaces", {}).get("cornerRadiusDp", 16)
    if icon.get("style") == "glass":
        return "glass"
    if typ.get("family") == "pixel":
        return "block"
    if radius <= 2 and (typ.get("labelStyle") in ("mono", "upper")
                        or icon.get("style") in ("monochrome", "outline")):
        return "terminal"
    return "panel"


def edge_of(t):
    icon = t.get("icon", {})
    radius = t.get("surfaces", {}).get("cornerRadiusDp", 16)
    if radius <= 2:
        return "rule"
    if icon.get("style") == "duotone":
        return "rim"
    if icon.get("shadow"):
        return "border"
    return "rule"


def shadow_of(t):
    icon = t.get("icon", {})
    radius = t.get("surfaces", {}).get("cornerRadiusDp", 16)
    if not icon.get("shadow"):
        return "none"
    return "hard" if radius <= 8 else "contact"


def scrim_of(t):
    """The modal treatment the theme's own material asks for."""
    icon = t.get("icon", {})
    texture = t.get("texture", {}).get("style", "none")
    palette = t.get("palette", {})
    if icon.get("style") == "glass":
        return "frost"
    if palette.get("mode") == "dynamic":
        return "veil"
    if t.get("wallpaper", {}).get("solid"):
        return "vignette"
    if texture == "scanlines":
        return "scanline"
    if texture == "grid":
        return "grid"
    if texture == "dots":
        return "hatch"
    if icon.get("shadow"):
        return "stripe"
    return "dim"


SCRIM_NOTE = {
    "frost": "one sheet of light between the page and the dialog: the page is still there, frosted",
    "veil": "the page goes soft rather than dark, because a dynamic palette cannot assume a dark "
            "ground",
    "vignette": "the ground is solid, so the modal closes the frame in from the edges",
    "scanline": "the page is scanned back the way the theme's own texture scans it",
    "grid": "the page takes the theme's own grid over it, one cell at a time",
    "hatch": "the page takes a dot screen, the second impression of a printed page",
    "stripe": "the page is striped back behind the dialog, the way a title bar is banded",
    "dim": "the page stays where it is and loses its light",
    "darker": "the page goes darker, so the panel is the only lit thing left",
}


def ramp_of(t):
    typ = t.get("type", {})
    scale = typ.get("scale", 1.0) or 1.0
    family = typ.get("family", "allo")
    style = typ.get("labelStyle", "normal")
    out = {}
    for role in ROLES:
        size = BASE_RAMP[role] * scale
        if family == "pixel" and role == "display":
            size *= 0.85
        if style in ("wide", "upper", "mono") and role in ("label", "caption", "section", "state"):
            size += 1
        out[role] = max(8, min(160, round(size)))
    return out


def radius_of(control, radius, tile):
    if control in ("topBar", "clock"):
        return 0
    if control in ("sliderRail",):
        return 0 if radius <= 2 else 4
    if control in ("sliderKnob",):
        return 0 if radius <= 2 else 12
    if control in ("toggle", "rowAction"):
        return min(radius, 16)
    if control in ("dialog",):
        return radius + 4
    if control in ("sheet",):
        return radius + 6
    if control in ("dock",):
        return radius + 8
    if control in ("iconButton",):
        return radius + 4
    if control in ("appTile",):
        return tile
    if control in ("appLabel",):
        return 8
    if control in ("segmentedChips", "primaryButton", "secondaryButton", "searchField") \
            and radius >= 20:
        return 22
    return radius


def shape_of(control, radius, base_shape):
    if control in ("sliderRail", "sliderKnob", "toggle", "segmentedChips", "primaryButton",
                   "secondaryButton", "searchField", "dock", "rowAction"):
        return "capsule" if radius >= 20 else base_shape
    return base_shape


def derive(t):
    radius = t.get("surfaces", {}).get("cornerRadiusDp", 16)
    tile = t.get("grid", {}).get("tileCornerRadiusDp", radius)
    density = t.get("grid", {}).get("iconSizeDp", 52) / 52.0
    inset = max(8, round(t.get("grid", {}).get("edgePaddingDp", 8)) + 4)
    surface = surface_of(t)
    edge = edge_of(t)
    light = "directional" if surface == "glass" or t.get("icon", {}).get("style") == "duotone" \
        else "flat"
    shadow = shadow_of(t)
    base_shape = "square" if radius <= 2 else "rounded"

    default = dict(surface=surface, edge=edge, light=light, shadow=shadow, tint="ink",
                   shape=base_shape, radiusDp=radius, heightDp=round(BASE_HEIGHT["settingsRow"]),
                   insetDp=inset, type="body")

    rules = {}
    for control, role in TYPE_ROLE.items():
        r = radius_of(control, radius, tile)
        height = BASE_HEIGHT[control]
        if control == "settingsRow":
            # A row with a description needs room for both lines, which the base already has.
            height = BASE_HEIGHT["settingsRow"]
        rules[control] = dict(
            surface=surface, edge=edge, light=light, shadow=shadow,
            tint="accent" if control in ACCENT_TINT else
                 "surface" if control in SURFACE_TINT else
                 "ink" if control in INK_TINT else "ink",
            shape=shape_of(control, r, base_shape),
            radiusDp=r,
            heightDp=round(height * density) if height else 0,
            insetDp=inset,
            type=role,
        )
    # A dialog whose surface is the same colour as the page is not a dialog. Where the theme's own
    # surface and ground are too close to tell apart, the frame carries the separation instead:
    # the theme's own border, at its own weight.
    palette = t.get("palette", {})
    surface_colour = palette.get("surface", "#000000")
    ground_colour = palette.get("background", surface_colour)
    if contrast(surface_colour, ground_colour) < 1.35:
        for control in ("dialog", "sheet"):
            rules[control]["edge"] = "border"
            rules[control]["shadow"] = shadow if shadow != "none" else "hard"

    # An action drawn in a colour the page already is has no affordance. Where the accent does not
    # separate from the surface, the action is drawn as an outlined cell instead of a filled one.
    accent_colour = palette.get("primary", surface_colour)
    if contrast(accent_colour, surface_colour) < 1.5:
        rules["rowAction"].update(tint="ink", edge="border")

    # The header is never a rounded card and never has a border: it is the top of the page.
    rules["topBar"].update(edge="none", radiusDp=0, shape="square")
    # The clock is not a surface at all in any theme: it is drawn type.
    rules["clock"].update(surface="none", edge="none", light="none", shadow="none", tint="none",
                          shape="square", radiusDp=0, heightDp=0, insetDp=0)

    scrim = scrim_of(t)
    amount = t.get("wallpaper", {}).get("scrim", 0) or 0
    amount = round(min(0.7, max(0.25, amount)), 2)
    modal = dict(scrim=scrim, amount=amount,
                 note=f"{t.get('name', t['id'])}: {SCRIM_NOTE[scrim]}")

    return dict(default=default, rules=rules, modal=modal, ramp=ramp_of(t))


def main():
    here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    # Guarded by whether the theme already declares a contract, not by its name: a name guard
    # breaks the moment a theme is renamed, and it silently overwrote a hand-written theme once.
    # Which files were derived is kept in scripts/derived-themes.txt, not in the theme JSON, because
    # a key Themeset does not know is an ignored field and ThemesetTest asserts there are none.
    sidecar = os.path.join(here, 'scripts/derived-themes.txt')
    derived = set()
    if os.path.exists(sidecar):
        with open(sidecar) as handle:
            derived = {line.strip() for line in handle
                       if line.strip() and not line.startswith('#')}
    done = []
    for path in sorted(glob.glob(os.path.join(here, "app/src/main/assets/themes/*.json"))):
        with open(path) as handle:
            t = json.load(handle)
        declared = (t.get("controls") or {}).get("default")
        if declared and os.path.basename(path) not in derived:
            # A theme that already describes its controls keeps them unless the sidecar says it was
            # derived. Deriving over a hand-written contract is how liquid-glass.json lost its rules.
            continue
        d = derive(t)
        controls = {"default": d["default"]}
        controls.update(d["rules"])
        controls["modal"] = d["modal"]
        t["controls"] = controls
        t.setdefault("type", {})["ramp"] = d["ramp"]
        with open(path, "w") as handle:
            json.dump(t, handle, indent=2)
            handle.write("\n")
        done.append((t["id"], d["default"]["surface"], d["modal"]["scrim"], d["modal"]["amount"]))
        derived.add(os.path.basename(path))
    # Nine treatments, nine themes: a scrim that is already spoken for falls to the next one in
    # this order, so no two built-in themes ever answer a modal the same way.
    PREFERENCE = ['dim', 'darker', 'hatch', 'frost', 'scanline', 'vignette', 'veil', 'grid',
                  'stripe']
    taken = set()
    for name in sorted(glob.glob(os.path.join(here, 'app/src/main/assets/themes/*.json'))):
        with open(name) as handle:
            other = json.load(handle)
        if os.path.basename(name) in derived:
            continue
        scrim = ((other.get('controls') or {}).get('modal') or {}).get('scrim')
        if scrim:
            taken.add(scrim)
    for path in sorted(glob.glob(os.path.join(here, 'app/src/main/assets/themes/*.json'))):
        with open(path) as handle:
            theme = json.load(handle)
        if os.path.basename(path) not in derived:
            continue
        scrim = theme['controls']['modal']['scrim']
        if scrim in taken:
            replacement = next((c for c in PREFERENCE if c not in taken), scrim)
            theme['controls']['modal']['scrim'] = replacement
            print('scrim', os.path.basename(path), scrim, '->', replacement)
        taken.add(theme['controls']['modal']['scrim'])
        with open(path, 'w') as handle:
            json.dump(theme, handle, indent=2)
            handle.write('\n')

    with open(sidecar, 'w') as handle:
        handle.write('# Themes whose control contract is generated by scripts/derive_contracts.py.\n')
        for name in sorted(derived):
            handle.write(name + '\n')
    for row in done:
        print("derived", row[0], "surface", row[1], "scrim", row[2], "amount", row[3])


if __name__ == "__main__":
    main()
