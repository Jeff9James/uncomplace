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

A palette is the smallest part of a theme. The schema (version 3) covers eight systems, and every
field in it is read by the code that draws it:

| System | Fields | What it changes |
| --- | --- | --- |
| `icon` | `shape`, `roundness`, `cornerRadiusDp`, `insetDp`, `style`, `pixelCells`, `tint`, `plate`, `plateCornerRadiusDp`, `shadow` | The mask (squircle, rounded, circle, square, arch, cut corner), what the artwork is made of (plain, monochrome, duotone, outline, pixel), and the plate and shadow behind it |
| `palette` | `mode`, five colours, `secondary`, `tertiary`, optional `light` | Ground, ink, accents; `light` makes one theme two looks, chosen by the phone's own setting |
| `type` | `family`, `roundness`, `labelStyle`, `weightShift`, `trackingEm`, `scale` | The face (Allo or the dot-matrix Silkscreen), the ROND axis, how names are set, and the weight, tracking and size of every role |
| `grid` | `flow`, `columns`, `iconSizeDp`, `labelLines`, `tileCornerRadiusDp`, `columnSpacingDp`, `rowSpacingDp`, `edgePaddingDp`, `edgeStartDp`, `edgeEndDp`, `labelGapDp`, `listIndex` | Density, rhythm and margins, and the shape of the screen itself: `grid` is a tiled home screen, `list` is one app per row with its number and its name beside it. `edgeStartDp` and `edgeEndDp` let a theme be asymmetric |
| `clock` | `style`, `placement`, `scale`, `plate`, `showDate`, `align`, `rule` | The header: where it sits (`top`, `bottom`, `none`), what draws it (`large`, `compact`, `mono`, `panel`, or the drawn `bitmap`, `segments` and `hairline`), how big, whether it is a boxed plate, and whether it is ruled off |
| `label` | `show`, `shadow`, `plate`, `align` | How a name is set, or that there is no name at all: shadow, a plate behind it, centred or ranged left |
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
| Pixelated | square, **pixel 7 cells**, no names | Allo ROND 0, upper, +100 weight | **3 columns, 64dp**, 16/20dp gaps, 6dp left and 26dp right | **block digits**, 1.6, left | rule | dots | crisp |
| Hacker terminal | square, **monochrome**, 28dp | Allo ROND 0, mono, -50 weight | **list**, one app per row, numbered | **character clock**, 1.3, ruled | status | scanlines | still |
| TUI retro | square, **outline** | Allo ROND 10, mono | 4 columns, 44dp, 1 line, no row gap | mono, rule | status | grid | crisp |
| Windows XP | rounded 6, plain, shadow | Allo ROND 12, -0.01 tracking | **5 columns**, 40dp, no column gap | compact | none | none | soft |
| Liquid glass | **glass**, squircle 2.1, no plate | Allo ROND 95, normal, -20 weight | 4 columns, 58dp, 1 line, **glass dock** | large, 0.55, left | none | none | soft |
| Instrument | square, no inset | **Silkscreen**, caps, 11sp | 4 columns, 52dp, 1 line | **panel**, rule | rule | dots | still |

## A theme is a screen, not a palette

Nine themes used to be one screen in nine colours: the same clock in the same corner at the same
size, the same grid, the same names under the same icons. The schema now says what kind of screen
a theme is, and the three themes rebuilt first are three different kinds:

- **Hacker terminal** is a session. `grid.flow: "list"` draws one app per row, numbered, its icon
  small and monochrome and its name beside it; `clock.style: "segments"` draws the time as
  seven-segment bars, three rows tall, with no font involved; the ground is the theme's own black with scanlines over it.
- **Pixelated** is a printed poster. `label.show: false` means there are no names at all, three
  columns of 64dp pixel icons sit in a 6dp margin on the left and a 26dp one on the right, and
  `clock.style: "bitmap"` draws the time as block cells at 1.6x.
- **Liquid glass** is a material. There is no plate and no blur: every icon is a piece of glass
  sitting on the wallpaper, refracting what is behind it, with the light caught along its top-left
  rim and the far rim shaded, and the dock is one sheet of the same glass. The wallpaper is drawn
  sharp, because a blur is the one thing with no edges for a rim to bend.

### The control contract

A theme is not a home screen with a palette. It is a material, a type and a control language for the
whole app, and the launcher's components are the contract: every one of them has a rule in every
theme, or it falls back to Material and looks like it wandered in from another app.

`Control` lists them: top bar, search field, settings hub row, settings row with description,
toggle, slider rail, slider knob, segmented chips, primary button, secondary button, banner, dialog,
sheet, dock, app tile, app label, clock, drawer row, toast. Each rule says what the control is made
of — `surface`, `edge`, `light`, `shadow`, `tint`, `shape`, `radiusDp`, `heightDp`, `insetDp` and
the `type` role its label is set in — in words a test can check. `controls.default` is the rule
every control a theme does not name falls back to, so a themeset written from a paragraph still
applies; it is not a licence for a built-in theme to leave one out.

`ControlContractTest` fails on a gap: add a control next month and every theme has to answer for it.
It also fails when a rule names a surface, edge, light, shadow, tint, shape or type role this build
cannot draw, when two built-in themes describe every control the same way, and when the rules do
not survive a round trip through `toJson`.

Three things the contract settles that used to be per-screen decisions:

- **A banner's action is a button.** It is sized to its own label and drawn with the theme's
  primary button rule, because plain text at the end of a sentence says nothing about being
  tappable. A theme that cannot draw an icon says the word: `[FLASH]`, never `[F]`, because a
  letter is not an icon.
- **A modal separates itself from the page.** `controls.modal` gives a scrim and an amount, and
  every theme answers in its own language: glass takes the light away (`dim`), a terminal goes
  darker and keeps its scanlines (`darker`), a poster takes a second impression and greys back
  (`hatch`). One grey scrim shared by three themes is the same failure as one layout recoloured.
- **A control's height is measured, not assumed.** The banner is as tall as its message, and a
  border drawn on the inside takes room from the last line.

A control's label wraps inside its own inset and never runs under the control beside it, and a
control never changes its label's size to fit: two rows in one list at two sizes is the same fault
as two names at two sizes in one grid. The theme's `heightDp` for a control is the height its
content needs, measured, not a ceiling the text is squeezed into. `scripts/proof_screens.py`
draws the proof sheets from these same rules and fails loudly, with the numbers, when a label does
not fit its control or a row needs more height than its theme states.

`ControlSurface` in `ui/components` is where a control asks its theme what it is made of, and
`controlTextStyle` is where it asks for a type role instead of a size. The theme's `type.ramp`
declares the sizes, so a terminal sets its rows at 14 in a monospaced face and a poster sets them
at 16 in a pixel face, and neither component knows which.

### The glass material

`glass` is a block of the schema, not a flag. `enabled` turns it on; `cornerRadiusDp` and
`insetDp` give the shape and the radius of what sits inside it (`inner = outer - inset`, so a tile
and its artwork read as one thickness); `thicknessDp` is how far in from the rim the backdrop
bends and `bendDp` how far it is pulled there; `splitDp` is the per-channel fringe at the rim;
`tintAmount` and `tintSaturation` say how much of the wallpaper's own colour the body takes and how
far that colour is pulled toward grey, so a label stays readable on any wallpaper; `specular` and
`counter` are the lit and unlit rims; `haze` is how milky the edge goes; `shade` is the thickness
the far rim shows; `lightX`/`lightY` are the light direction; `dock` puts the first apps on one
sheet at the foot of the screen; `glyphScale` is how much of a glass icon the app's artwork fills.

It is drawn by a `RuntimeShader` that samples the wallpaper (API 33 and up). Below that, or if the
shader will not compile, it degrades to blur plus tint **plus the rim**, so it never draws as a
plain rectangle; `LiquidGlassTest` asserts that fallback rather than trusting it.

Its names are set at one size for every app, wrapped onto a second line at a space rather than
shrunk or cut, and each sits on a ground of the tile's own tint darkened until white on it clears
4.5:1 against the brightest part of the wallpaper behind it. A name on a photograph is illegible
over its brightest patch; a per-name size makes a grid look like a mistake; and a name cut to its
first four letters makes the grid useless, which is why the second line comes before the ellipsis.

The theme was called `glassmorphism` while it was a blur with a tint on top. That id still parses:
it becomes `liquid-glass`, its icons become glass and its wallpaper is drawn sharp, because that is
what the rename means.

### The drawn clocks

Three clock styles are drawn rather than typeset, and each is a table plus a drawing routine:

- **`bitmap`** is a five by seven grid of cells per digit, drawn as flat squares. `BlockDigits`
  holds the table.
- **`segments`** is seven bars per digit, drawn as strokes with each digit advancing by its own
  ink, so a one is narrow and an eight is wide. `SegmentDigits` holds the masks. `ascii` is the id
  this clock had while it was a character table; it still parses and draws the same bars.
- **`hairline`** is seven thin strokes per digit with the unlit ones ghosted at 12%, so the figure
  the digit is made of is visible and only the lit part is ink. `SegmentDigits` holds the masks.

All three tables are asserted by unit tests, because a digit one row short is a failing test and
not a smudge on somebody's phone.

### The gate

A theme has to be recognisable with the colour taken out. `ThemeGreyscaleTest` renders the three
rebuilt themes side by side, takes each one's luminance down to an 18 by 40 grid, and fails when
two of them are closer than 0.08 apart: at that distance they are the same screen in two palettes,
and one of them is wasted. The same test writes `themes-three-colour.png` and
`themes-three-greyscale.png`, which are the two sheets the verdict is made on.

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
