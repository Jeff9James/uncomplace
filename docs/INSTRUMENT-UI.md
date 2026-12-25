# The instrument look: the one style for the whole app

His order, 25 Dec: "This theme exactly a 100% like this is how the entire uncomplace app must look.
No mistakes no bullshit." Two references he sent (a synth/sequencer screen on black, a weather
screen on cream), the pin https://pin.it/5Jy3NZe2i and his board
https://in.pinterest.com/jeffrinjames99/ui/. Read them for structure. Do not trace them, and take
no pixels or masks from them.

This supersedes point 15 of the 15-point prompt, and the old themes are judged by it too.

## Grounds

- Black ground, white ink. Cream paper ground, black ink. Both ship. Black is the default.
- A dot grid on the ground, one dot per cell, the ground's ink at very low weight.

## Accent

- At most one red accent per screen, and only on a live or a selected element. Nothing else is red.

## Type

- A pixel or bitmap monospace for numerals and display. Numbers get the size.
- Small tracked uppercase mono for labels. Labels stay quiet.
- One family. Bundle an OFL pixel font as an asset. No runtime font download, ever.

## Structure

- 1px hairline rules, tick marks, bracket frames.
- Segmented bars drawn as small squares, not rounded pills.
- Two-column readouts: label left, value right aligned.
- A status footer line on every screen, a left cluster and a right cluster, dot separated.

## Banned

Cards, shadows, gradients, rounded tiles, icon fonts, emoji, sentence-case headings.
No footer band on the home screen (his standing rule) other than the status line above.

## Surfaces that must take it

App list (home), search, settings hub and every settings page, theme picker, widget picker and
stack editor, lock page, capsule and island, screen filter overlay, one-handed ring, JSON confirm
gate, permission sheet, dialogs, toasts, empty states.

## App icons

Monochrome, square in the grid. His call, 25 Dec: it overrides the earlier rounded-icon rule,
because the references have no rounded tiles.

Threshold, not dither. Dither turns to mush at 48dp. Threshold each icon at its own luminance
midpoint, so a light icon does not vanish, and keep one alpha mask, so a white glyph on a dark icon
still reads on both grounds. A photographic icon may keep a light ordered dither, and only if
threshold destroys it. Proof before either ships: eight real icons rendered both ways at 48dp,
looked at.

## How it is built

- The style is data plus a renderer. The default themeset ships as JSON so any model can produce
  another one the same way; nothing is hardcoded per screen.
- The renderer draws the primitives above (rule, tick, bracket, dot grid, segment bar, readout,
  status line) and every surface composes them.

## Proof before it is called done

- 1080x2400 renders of every surface in the list, dark and paper, one image per surface.
- The home screen side by side with the references.
- A release ships when the surfaces hold together, reported with the version and the render paths.

## Where it stands (25 Dec, first proof renders)

The proof renders are `docs/screenshots/proof-home-dark.png` and `proof-home-paper.png`, 1080x2400,
through the real home screen. What they show, and what is still wrong:

- Working: both grounds, black and paper, with the ink swapping correctly; the dot grid; the
  threshold icon path, which draws the app's mark in the ink on either ground.
- Wrong: the panel chrome does not draw. No clock, no date, no two-column readouts, no frame-time
  plot, no status line content, no bracket frame. The same absence is in `home-panel-dark.png`, so
  it is the home screen's panel path, not the proof test.
- Wrong: an icon whose artwork is a dark ground thresholds into a solid ink block. The rule needs
  to paint the minority tone (the mark) rather than the ground: whichever side of the midpoint
  covers less area is the ink.
- Wrong: the tiles are rounded and there are three columns where the theme asks for four squares.
- Wrong: the settings mark in the top right is a Material icon font glyph, which is banned.
- Wrong: app names are missing under the icons.

The next pass fixes those in that order, then takes the rest of the surfaces.

### Why the clock is missing, found in the code

`ui/HomeScreen.kt` draws `ThemeClock` in exactly one place: an item added only when
`themeset.clock.placement == ClockStyle.PLACEMENT_BOTTOM`. There is no top-clock item at all, so
every theme with a top clock (the instrument among them) draws no clock, no date and therefore no
header. That is the whole reason the panel has no information in it. The header has to be built,
not restored: one grid item at the top, spanning the full width, carrying the big pixel clock with
dot separators, the date on the same baseline grid, the two-column readout block under it, a
hairline rule closing it, ticks at its corners, and the bracket around the app-grid label.

## The real reference, measured (26 Dec)

The pin he sent (`pin.it/5Jy3NZe2i`, the LayTheDesigner / NewForm carousel) is the target, and it
replaces the earlier black-and-white reading of it. Four slides are in the workspace as
`pin-1090785972288274554-slide-0{1..4}-poster-*.jpg`.

**Palette, four values and no accent.** Paper ground `#BCB0A0`, ink on paper `#241012`. Oxblood
ground `#241012`, ink on oxblood `#D8D2C6`. There is no accent colour anywhere: a screen is two
tones. No pure black and no pure white.

**Dithering is half the design.** Objects, icons and charts are printed as dots, not filled flat.
The renderer is `ui/panel/Dither.kt`: an ordered Bayer screen at 2x2 and 4x4 (`DitherField`), a
halftone dot screen (`HalftoneField`), a crosshatch (`CrosshatchField`), a stepped pixel chart
(`SteppedChart`), thick dithered bars (`DitheredBars`), a dithered object whose core density is a
reading (`DitherObject`), and a segment meter (`SegmentMeter`). Icons print through the ordered
screen too: the icon style is `dither`.

**Marks and type.** Monospace, all caps, small. `//` is the separator everywhere. Blocks are framed
by L-shaped corner brackets, never a full box. Data appears as long dotted digit strings and as
three-letter code groups. Charts are stepped lines, thick dithered bars, and segment meters with the
percentage at the right.

**Structure.** Four to six blocks per screen, separated by hairlines and brackets, with a small
label strip at the top and a footer line. A block that would be empty does not ship.

The home screen's blocks, in order: `CORE //` (dithered object, density = battery), `STATUS //`
(bracketed glyph strip), `FRAME //` (stepped chart of frame times), `LOAD //` (dithered bars), a
code block of real readings, the numbered five-column app grid, the two-column readout table, and
the footer. Everything below the header is drawn from a reading the launcher actually has.
