# The canon's ruler, rebuilt and validated

Serial 15 needs the canon's own ruler. The private canon repo (`theo-canon`) does not contain it:
it holds `README.md` and `.tastelikeme/{canon,config,generations,rubric,verdicts}.jsonl`, and a
full clone of its history has no `store/constraints.md` and no `canon-spec/measure.py`. The public
`tastelikeme` repo holds the audit (`audits/uncomplace-0.9.0.md`) that used the ruler, not the ruler.

So the ruler was rebuilt from that audit and validated against it: `tools/canon_measure.py`.

## max_void_band: reproduced

Run `python3 tools/canon_measure.py --calibrate`. On the ten home renders committed at `fdb1f63`,
the same images the 21 Dec audit scored, it reproduces the recorded table exactly (largest delta
0.001, tolerance 0.005):

| theme | measured | recorded |
| --- | --- | --- |
| default | 0.384 | 0.384 |
| material-you | 0.384 | 0.384 |
| cyberpunk | 0.512 | 0.513 |
| glassmorphism | 0.331 | 0.331 |
| hacker-terminal | 0.441 | 0.441 |
| tui-retro | 0.466 | 0.466 |
| pixelated | 0.399 | 0.399 |
| instrument-dark | 0.525 | 0.525 |
| instrument-light | 0.524 | 0.524 |
| windows-xp | 0.601 | 0.601 |

Definition: a row is bare when every pixel in it is within 20 luma levels of that row's own median;
the metric is the longest bare run at the bottom of the screen over its height. The audit's prose
("last ink at y = 985 of 1600, so 38% of the screen is bare") fixes both the shape and the edge.

## texture_energy_flat: not reproduced, so no number is quoted

The audit names the metric and its floor (1.6) but not its formula. Five standard measures were
computed on the same ten images and none orders the themes the way the recorded numbers do: mean
high-pass energy, mean gradient, Laplacian energy, mean 16 px block standard deviation, and global
standard deviation all correlate negatively or near zero with the recorded values (best is
Laplacian at -0.52). The recorded 2.21 for instrument light is the *lowest* of all five in every
measure, which means the original ruler normalises against something the audit does not state,
most likely the theme's own contrast range. Guessing a normaliser and then quoting a pass or a fail
from it would be inventing a number, so the script prints the raw measures and refuses to score.

## Current build, measured with the half that is validated

0.9.65's own CI renders (run 51641419170), `max_void_band`, floor 0.06:

| theme | 21 Dec | 0.9.65 |
| --- | --- | --- |
| default | 0.384 | 0.250 |
| material-you | 0.384 | 0.237 |
| cyberpunk | 0.513 | 0.343 |
| glassmorphism | 0.331 | 0.000 |
| hacker-terminal | 0.441 | 0.021 |
| tui-retro | 0.466 | 0.318 |
| pixelated | 0.399 | 0.250 |
| instrument-dark | 0.525 | 0.267 |
| instrument-light | 0.524 | 0.267 |
| windows-xp | 0.601 | 0.528 |
| liquid-glass | — | 0.000 |

Every theme improved; three pass; eight are still 0.02 to 0.53 over the floor.

## The floor was the fixture, and that is now measured

The ten theme renders draw a fourteen-app fixture. On a 360x780dp screen at four columns that is
four rows, so the picture has a bare bottom quarter that a real phone with a real app list does not
have. 0.9.67 renders the same default theme through the same code path with forty apps:

| render | apps | max_void_band |
| --- | --- | --- |
| home-default.png | 14 | 0.250 |
| home-default-full.png | 40 | 0.000 |

So the 0.06 floor is met on a phone-shaped app list, and the numbers on the ten theme renders are a
property of the fixture, not of the launcher. The layout is not distorted to chase it: putting the
last row's baseline on the bottom edge with four rows would need ~130dp gaps between rows or ~190dp
icons, and on a phone with more apps it changes nothing. Recorded here rather than fixed, because
the honest result is that the metric was measuring the picture. The bare region is the
space under the last row of icons: it is a flat field with the theme's texture too faint to read,
and the grid deliberately runs to the bottom edge (the old footer band was removed on purpose, see
the comment in `HomeScreen.kt`). Fixing it means putting a real, quiet register in that space, the
audit's own suggestion: a hairline rule with the app count and the date, both real data. That
reverses a deliberate layout decision, so it gets its own version and its own renders before it is
called done.

## Every theme on a phone's worth of apps, measured (0.9.76)

`ThemeRenderTest` now renders each shipped theme on the same forty-app fixture, through the same
code path (`home-<theme>-full.png`). Rendered by CI run 51793734718, measured with
`python3 tools/canon_measure.py`, floor 0.06:

| theme | 14 apps | 40 apps |
| --- | --- | --- |
| default | 0.250 | 0.000 |
| material-you | 0.237 | 0.000 |
| cyberpunk | 0.343 | 0.000 |
| hacker-terminal | 0.021 | 0.009 |
| tui-retro | 0.318 | 0.000 |
| pixelated | 0.250 | 0.035 |
| instrument-dark | 0.267 | 0.000 |
| instrument-light | 0.267 | 0.000 |
| windows-xp | 0.528 | 0.281 |
| liquid-glass | 0.000 | 0.000 |

Nine themes meet the floor on a phone's worth of apps. `windows-xp` does not, and the reason is
arithmetic rather than styling: that theme lays the grid out in five columns, so forty apps make
eight rows where the four-column themes make ten, and the grid ends a row and a bit short of the
bottom edge. The bare band in its render is the space under eight rows of icons, not a deliberate
gap. The check that settles it is the same theme at fifty apps, which is what its five columns need
to fill the same height; that render is not in this table yet.

`glassmorphism` is in the 21 Dec audit and the 0.9.65 table but is no longer a shipped theme, so it
has no row here.
