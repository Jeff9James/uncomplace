# Themes

A theme is the whole look of the home screen, as raw JSON. Eight ship with the app; any other can
be pasted into the theme screen and applies immediately. Every field has a default, so a theme
that says only `{"id":"mine"}` still works, and the schema is in the app and in `Themeset.kt`.

The picker shows each theme as its own home screen beside its name, drawn by the same code that
draws the real one, so a theme is judged by looking rather than by applying it and living with it
for a minute.

## What each one is

| Theme | Icon mask | Grid | Clock | Scrim |
| --- | --- | --- | --- | --- |
| Default | squircle, ROND 4 | automatic (4 on a phone), 52dp | large, date under it | 0.35 |
| Material You | squircle, ROND 4 | automatic, 52dp | large | 0.35 |
| Cyberpunk | rounded, 12dp | automatic, 52dp, wide-tracked labels | compact | 0.55 |
| Pixelated | **square** | automatic, 56dp, one-line uppercase labels, mono type | mono | 0.45 |
| Hacker terminal | **square**, tinted to the accent | automatic, 40dp, one-line mono labels | mono | 0.85 |
| TUI retro | **square**, tinted, 6dp inset | automatic, 44dp, one-line mono labels | mono | 0.70 |
| Windows XP | rounded, 6dp | **five columns**, 40dp, no horizontal spacing, one-line labels | compact, on one line with a short date | 0.22 |
| Glassmorphism | squircle at **ROND 2.1**, the roundest the mask allows | four columns, 58dp, 14dp between rows, wide-tracked labels | large | **0.08** |

## The two that are looks rather than palettes

- **Windows XP** is a dense grid under a small clock: five columns of 40dp icons with no
  horizontal spacing, one-line names set at ROND 12 so the type is nearly sharp, and a compact
  clock with the date beside it on the same line. It is the only theme that puts more apps on the
  screen than the default and the only one whose clock does not take a band of its own.
- **Glassmorphism** is the softest thing in the app: icons at ROND 2.1, which is as close to a
  circle as the squircle goes without becoming one, four roomy columns, labels tracked wide at
  ROND 95, and a scrim of 0.08 so the wallpaper stays almost untouched behind the names.

## Names are never broken

A theme that reserves one label line gets one line: the label shrinks, in half-point steps, until
the name fits the cell it has, and only at the 8sp floor is it cut with an ellipsis. A name that
is a single word is never wrapped, because there is no space in it to break at. Two-line themes
wrap at spaces and shrink the same way. Nothing anywhere breaks a word in half, at any column
count a theme or the settings can produce.
