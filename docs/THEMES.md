# Themes

A theme is the whole look of the launcher, as raw JSON. Nine ship with the app; any other can be
pasted into the theme screen and applies immediately. Every field has a default, so a theme that
says only `{"id":"mine"}` still works, and the schema is in the app (`Themeset.SCHEMA_DOC`) and in
`Themeset.kt`.

The picker shows each theme as its own home screen beside its name, drawn by the same code that
draws the real one, so a theme is judged by looking rather than by applying it and living with it
for a minute. The preview shows the real time and the real app count: nothing on screen is a
made-up number.

## What a theme owns

A palette is the smallest part of a theme. The schema (version 2) covers eight systems, and every
field in it is read by the code that draws it:

| System | Fields | What it changes |
| --- | --- | --- |
| `icon` | `shape`, `roundness`, `cornerRadiusDp`, `insetDp`, `style`, `pixelCells`, `tint`, `plate`, `plateCornerRadiusDp`, `shadow` | The mask (squircle, rounded, circle, square, arch, cut corner), what the artwork is made of (plain, monochrome, duotone, outline, pixel), and the plate and shadow behind it |
| `palette` | `mode`, five colours, `secondary`, `tertiary`, optional `light` | Ground, ink, accents; `light` makes one theme two looks, chosen by the phone's own setting |
| `type` | `family`, `roundness`, `labelStyle`, `weightShift`, `trackingEm`, `scale` | The face (Allo or the dot-matrix Silkscreen), the ROND axis, how names are set, and the weight, tracking and size of every role |
| `grid` | `columns`, `iconSizeDp`, `labelLines`, `tileCornerRadiusDp`, `columnSpacingDp`, `rowSpacingDp`, `edgePaddingDp`, `labelGapDp` | Density, rhythm and margins: how many apps fit and how they sit |
| `clock` | `style`, `showDate`, `align`, `rule` | The header: large, compact, mono or panel, where it sits, and whether it is ruled off |
| `label` | `shadow`, `plate`, `align` | How a name is set: shadow, a plate behind it, centred or ranged left |
| `footer` | `style` | Nothing, a hairline, or a status line with the real app count and the theme's name |
| `texture` | `style`, `alpha`, `scaleDp` | The ground's surface: dots, grid, scanlines, checker, at the theme's cell size |
| `surfaces` | `cornerRadiusDp`, `scrimColor` | Every sheet, card and dialog radius from one number, and the colour the wallpaper is darkened with |
| `motion` | `profile`, `pressScale` | Crisp, soft, springy or still: press feedback, the first-paint fade and the release spring |

`grid.dots` from schema 1 still reads: it is `texture.style: "dots"`. `icon.legacyInsetDp` still
reads as `insetDp`, and `grid.spacingDp` as `columnSpacingDp`.

## The icon pack

The mask alone does not make an icon pack: nine themes through one mask are one launcher in nine
colours. `icon.style` decides what the artwork inside the mask is made of, and each style is a
real redraw of the app's own icon, done once per icon and cached:

- **plain** is the app's own artwork, masked.
- **monochrome** is the artwork's silhouette in the theme's ink: the glyph pack a desktop has.
- **duotone** maps luminance onto two colours, the ink for the dark end and the accent for the
  light end, with a colour matrix.
- **outline** keeps the edge of the silhouette and punches the theme's ground back through the
  middle.
- **pixel** samples the artwork down to a grid of cells and draws it back as flat squares with no
  smoothing, so it is a pixel icon and not a small photograph.

## The nine that ship

| Theme | Icons | Type | Grid | Header | Footer | Texture | Motion |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Default | squircle 4, plain | Allo, ROND 50 | auto, 52dp, 2 lines | large, left | none | none | crisp |
| Material You | squircle 4, plain, dynamic palette | Allo, ROND 60 | auto, 52dp, 2 lines | large, left | none | none | springy |
| Cyberpunk | rounded 12, **duotone**, shadow | Allo ROND 70, wide, +100 weight | auto, 52dp, 2 lines | compact, rule | rule | scanlines | springy |
| Pixelated | square, **pixel 10 cells** | Allo ROND 0, upper, +100 weight | auto, 56dp, 1 line | mono, rule | rule | checker | crisp |
| Hacker terminal | square, **monochrome** | Allo ROND 0, mono, -50 weight | auto, 40dp, 1 line | mono, rule | status | scanlines | still |
| TUI retro | square, **outline** | Allo ROND 10, mono | 4 columns, 44dp, 1 line, no row gap | mono, rule | status | grid | crisp |
| Windows XP | rounded 6, plain, shadow | Allo ROND 12, -0.01 tracking | **5 columns**, 40dp, no column gap | compact | none | none | soft |
| Glassmorphism | squircle **2.1**, plain, pill plate | Allo ROND 95, wide, -100 weight | 4 columns, 58dp, 14dp rows | large, **centred** | none | none | soft |
| Instrument | square, no inset | **Silkscreen**, caps, 11sp | 4 columns, 52dp, 1 line | **panel**, rule | rule | dots | still |

## Instrument, the one with two grounds

Instrument is a dot-matrix instrument panel rather than a photograph with icons on it:

- **Its ground is its own.** `wallpaper.solid` paints the theme's background instead of letting the
  system wallpaper through, so the panel is black or paper and nothing else.
- **Two palettes, one theme.** `palette.light` is the cream ground with black ink; the dark palette
  is black with cream ink. The phone's own light or dark setting picks between them, and no other
  theme is affected.
- **The dot-matrix face.** `type.family: "pixel"` swaps the whole scale to Silkscreen (SIL Open
  Font License, shipped in `res/font/pixel.ttf` with its licence in `res/raw`), set as
  letterspaced caps at a smaller scale than Allo's.
- **The lattice.** `texture.style: "dots"` draws the ruled dot grid the panel is printed on, in the
  ink colour at 9%.
- **The panel clock.** `clock.style: "panel"` is a header strip, not an app bar: the time, the
  theme's one accent as a bar, the date, and a hairline rule the width of the screen.

## Motion

Four profiles, each a complete set rather than one dial. `crisp` is fast and firm. `soft` is
slower with a gentler press and a damped release. `springy` overshoots on release. `still` removes
movement altogether and keeps only the fades that explain a screen change, which is what a printed
panel should do. The system's reduced-motion setting overrides all four.

## Names are never broken

A theme that reserves one label line gets one line: the label shrinks, in half-point steps, until
the name fits the cell it has, and only at the 8sp floor is it cut with an ellipsis. A name that
is a single word is never wrapped, because there is no space in it to break at. Two-line themes
wrap at spaces and shrink the same way. Nothing anywhere breaks a word in half, at any column
count a theme or the settings can produce.
