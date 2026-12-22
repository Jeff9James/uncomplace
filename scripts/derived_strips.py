"""The same five panels, for the six themes whose contract is derived rather than written by hand.

A derived rule is a rule until someone looks at it. This renders each of the six so the derivation
can be read as a page, and only a rule that is visibly wrong gets fixed by hand.
"""
from proof_screens import strip

THEMES = [
    ('cyberpunk', 'app/src/main/assets/themes/cyberpunk.json', 'Cyberpunk',
     'Derived: panels rimmed in its own neon, hard icon shadow, tight corners, and the page behind '
     'a dialog scanned back in the theme\'s own scanlines.', 'panel'),
    ('default', 'app/src/main/assets/themes/default.json', 'Default',
     'Derived: plain panels ruled off from each other, soft corners, no shadow, and the page dimmed '
     'behind a dialog.', 'panel'),
    ('instrument', 'app/src/main/assets/themes/instrument.json', 'Instrument',
     'Derived: printed blocks with square corners and hard borders, dot-matrix type, and the frame '
     'closing in from the edges behind a dialog.', 'block'),
    ('material-you', 'app/src/main/assets/themes/material-you.json', 'Material You',
     'Derived: soft panels, no borders, contact shadow, generous radii, and the page going soft '
     'rather than dark behind a dialog, because its palette is dynamic.', 'panel'),
    ('tui-retro', 'app/src/main/assets/themes/tui-retro.json', 'TUI retro',
     'Derived: terminal panels, ruled and bracketed, mono names, and the page taking the theme\'s '
     'own grid behind a dialog.', 'terminal'),
    ('windows-xp', 'app/src/main/assets/themes/windows-xp.json', 'Windows XP',
     'Derived: chunky bordered panels, hard offset shadows, tight radii, and the page striped back '
     'behind a dialog.', 'panel'),
]

for theme_id, path, name, note, kind in THEMES:
    out = strip(theme_id, path, name, note, kind)
    out.save(f'/workspace/controls-{theme_id}.png')
    print('wrote', f'/workspace/controls-{theme_id}.png')
