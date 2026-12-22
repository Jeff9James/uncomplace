"""Writes the control language and the type ramp into the three themes the work is judged on."""
import json

BASE = {
    'liquidGlass': {
        'default': dict(surface='glass', edge='rim', light='directional', shadow='contact',
                        tint='adaptive', shape='rounded', radiusDp=22, heightDp=48, insetDp=14,
                        type='body'),
        'rules': {
            'topBar': dict(radiusDp=0, heightDp=60, insetDp=20, type='title'),
            'searchField': dict(shape='capsule', radiusDp=22, heightDp=44, insetDp=16, type='search'),
            'settingsHubRow': dict(radiusDp=20, heightDp=64, insetDp=16, type='title'),
            'settingsRow': dict(radiusDp=20, heightDp=76, insetDp=16, type='body'),
            'toggle': dict(shape='capsule', radiusDp=16, heightDp=32, insetDp=4, type='caption'),
            'sliderRail': dict(shape='capsule', radiusDp=4, heightDp=8, insetDp=0, type='caption'),
            'sliderKnob': dict(shape='capsule', radiusDp=12, heightDp=24, insetDp=0, type='caption'),
            'segmentedChips': dict(shape='capsule', radiusDp=17, heightDp=34, insetDp=14,
                                   type='label'),
            'primaryButton': dict(shape='capsule', radiusDp=24, heightDp=48, insetDp=20,
                                  tint='accent', type='label'),
            'secondaryButton': dict(shape='capsule', radiusDp=24, heightDp=48, insetDp=20,
                                    tint='surface', type='label'),
            'banner': dict(radiusDp=18, heightDp=82, insetDp=16, type='body'),
            'dialog': dict(radiusDp=28, heightDp=0, insetDp=24, type='title'),
            'sheet': dict(radiusDp=30, heightDp=0, insetDp=20, type='title'),
            'dock': dict(shape='capsule', radiusDp=30, heightDp=76, insetDp=12, type='label'),
            'appTile': dict(radiusDp=16, heightDp=58, insetDp=5, type='label'),
            'appLabel': dict(radiusDp=10, heightDp=0, insetDp=8, type='label'),
            'clock': dict(surface='none', edge='none', light='none', shadow='none', tint='none',
                          shape='square', radiusDp=0, heightDp=0, insetDp=0, type='display'),
            'drawerRow': dict(shape='capsule', radiusDp=18, heightDp=52, insetDp=14, type='row'),
            'iconButton': dict(shape='capsule', radiusDp=28, heightDp=56, insetDp=12,
                               type='label'),
            'permissionRow': dict(radiusDp=20, heightDp=82, insetDp=16, type='body'),
            'rowAction': dict(shape='capsule', radiusDp=16, heightDp=32, insetDp=14,
                              tint='accent', type='label'),
            'toast': dict(shape='capsule', radiusDp=20, heightDp=44, insetDp=18, tint='ink',
                          type='label'),
        },
        'modal': dict(scrim='dim', amount=0.55,
                      note='the page stays where it is and loses its light; the glass is the only '
                           'lit thing left, so the dialog wins by being the light source'),
        'ramp': dict(display=96, title=24, sheetTitle=22, search=17, row=16, body=15, label=13,
                     caption=11, section=12, state=13),
        'family': 'allo',
    },
    'hacker-terminal': {
        'default': dict(surface='terminal', edge='rule', light='flat', shadow='none', tint='ink',
                        shape='square', radiusDp=0, heightDp=36, insetDp=10, type='body'),
        'rules': {
            'topBar': dict(edge='rule', heightDp=36, type='title'),
            'searchField': dict(edge='bracket', heightDp=32, type='search'),
            'settingsHubRow': dict(edge='none', heightDp=38, type='row'),
            'settingsRow': dict(edge='none', heightDp=68, type='body'),
            'toggle': dict(edge='bracket', heightDp=28, type='label'),
            'sliderRail': dict(edge='none', heightDp=22, type='label'),
            'sliderKnob': dict(edge='none', heightDp=22, type='label'),
            'segmentedChips': dict(edge='none', heightDp=30, type='label'),
            'primaryButton': dict(edge='bracket', heightDp=32, type='label'),
            'secondaryButton': dict(edge='none', heightDp=32, type='label'),
            'banner': dict(edge='rule', heightDp=68, type='body'),
            'dialog': dict(edge='bracket', heightDp=0, insetDp=16, type='title'),
            'sheet': dict(edge='bracket', heightDp=0, insetDp=16, type='title'),
            'dock': dict(edge='rule', heightDp=46, insetDp=8, type='label'),
            'appTile': dict(edge='none', heightDp=28, insetDp=0, type='label'),
            'appLabel': dict(edge='none', heightDp=16, insetDp=0, type='label'),
            'clock': dict(edge='none', heightDp=0, insetDp=0, type='display'),
            'drawerRow': dict(edge='none', heightDp=30, type='row'),
            'iconButton': dict(edge='bracket', heightDp=28, insetDp=8, type='label'),
            'permissionRow': dict(edge='none', heightDp=68, type='body'),
            'rowAction': dict(edge='bracket', heightDp=28, insetDp=8, type='label'),
            'toast': dict(edge='bracket', heightDp=28, type='label'),
        },
        'modal': dict(scrim='darker', amount=0.62,
                      note='the field goes dark and the scanlines keep running through it; the '
                           'dialog is a brighter terminal than the one behind it'),
        'ramp': dict(display=96, title=18, sheetTitle=18, search=14, row=14, body=14, label=12,
                     caption=11, section=11, state=12),
        'family': 'mono',
    },
    'pixelated': {
        'default': dict(surface='block', edge='border', light='flat', shadow='hard', tint='ink',
                        shape='square', radiusDp=0, heightDp=44, insetDp=10, type='body'),
        'rules': {
            'topBar': dict(heightDp=56, type='title'),
            'searchField': dict(heightDp=44, type='search'),
            'settingsHubRow': dict(heightDp=56, type='row'),
            'settingsRow': dict(heightDp=68, type='label'),
            'toggle': dict(heightDp=30, type='label'),
            'sliderRail': dict(heightDp=16, type='label'),
            'sliderKnob': dict(heightDp=24, type='label'),
            'segmentedChips': dict(heightDp=34, type='label'),
            'primaryButton': dict(heightDp=44, tint='accent', type='label'),
            'secondaryButton': dict(heightDp=44, type='label'),
            'banner': dict(heightDp=72, type='body'),
            'dialog': dict(heightDp=0, insetDp=16, type='title'),
            'sheet': dict(heightDp=0, insetDp=16, type='title'),
            'dock': dict(heightDp=64, insetDp=8, type='label'),
            'appTile': dict(heightDp=58, insetDp=0, type='label'),
            'appLabel': dict(heightDp=0, insetDp=6, type='label'),
            'clock': dict(edge='none', heightDp=0, insetDp=0, type='display'),
            'iconButton': dict(heightDp=40, insetDp=8, type='label'),
            'permissionRow': dict(heightDp=72, insetDp=10, type='label'),
            'rowAction': dict(heightDp=36, insetDp=10, type='label'),
            'drawerRow': dict(heightDp=44, type='row'),
            'toast': dict(heightDp=40, type='label'),
        },
        'modal': dict(scrim='hatch', amount=0.5,
                      note='a second impression over the first: the page greys back and takes a '
                           'dot hatch, the way a poster under another poster reads'),
        'ramp': dict(display=96, title=26, sheetTitle=24, search=16, row=16, body=14, label=12,
                     caption=11, section=11, state=11),
        'family': 'pixel',
    },
}

FILES = {
    'liquidGlass': 'app/src/main/assets/themes/liquid-glass.json',
    'hacker-terminal': 'app/src/main/assets/themes/hacker-terminal.json',
    'pixelated': 'app/src/main/assets/themes/pixelated.json',
}

# The five components main added after these rules were written. Each is the theme's own answer to
# the control it sits beside, not a new material: the footer band is the top bar's band, the
# one-handed layer is the sheet's panel, the ring is the dock's slab, the live block is a row, and
# the second line of a name is set smaller than the first.
ADDED = {
    'footerBand': ('topBar', dict(heightDp=40, type='section')),
    'oneHandedLayer': ('sheet', dict(heightDp=0, type='title')),
    'oneHandedRing': ('dock', dict(heightDp=220)),
    'liveBlock': ('settingsRow', dict(heightDp=96)),
    'appLabelSecondLine': ('appLabel', dict(heightDp=0, type='caption')),
}

if __name__ == '__main__':
    for theme_id, spec in BASE.items():
        path = FILES[theme_id]
        data = json.load(open(path))
        controls = {'default': spec['default']}
        for control, overrides in spec['rules'].items():
            rule = dict(spec['default'])
            rule.update(overrides)
            controls[control] = rule
        for control, (base, tweaks) in ADDED.items():
            rule = dict(controls[base])
            rule.update(tweaks)
            controls[control] = rule
        controls['modal'] = spec['modal']
        data['controls'] = controls
        data.setdefault('type', {})['family'] = spec['family']
        data['type']['ramp'] = spec['ramp']
        json.dump(data, open(path, 'w'), indent=2)
        open(path, 'a').write('\n')
        print(f'{theme_id}: {len(spec["rules"]) + len(ADDED)} controls, ramp {spec["ramp"]}')
