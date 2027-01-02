# Type scale

One design family, three axes. Every text style in the interface comes from Allo or, on the
instrument themes, from the shipped dot-matrix face. The single exception is a crash log, which is
shell output rather than interface type.

## The font

- **File:** `app/src/main/res/font/allo_variable.ttf` (2,461,008 bytes), the variable TTF.
- **Family name inside the file:** `Allo Variable`.
- **Licence:** SIL Open Font License 1.1, committed verbatim at `app/src/main/res/raw/allo_ofl.txt`
  (so it ships inside the APK, as the OFL requires) and at `docs/licenses/Allo-OFL.txt`.
- **Not bundled:** the static OTFs (`Allo-Regular.otf`, `Allo-Bold.otf`, ...) and the webfont
  `AlloVariableFriendly.woff2`, which has the ROND axis removed and so cannot do the theme
  mapping.

Axes, read out of the `fvar` table of the file itself, not from documentation:

| Axis | Min | Default | Max |
| --- | --- | --- | --- |
| `opsz` | 9 | 14 | 32 |
| `wght` | 100 | 400 | 900 |
| `ROND` | 0 | 50 | 100 |

## The rules

1. **Only these three axes and tracking vary in the design type.** There are two faces in the app,
   both shipped: Allo for the design scale, and Departure Mono, the pixel face, which the
   instrument and pixelated themes use for their whole scale. There is no third face and no
   platform fallback. The editor face used inside code and JSON blocks is `PixelType.family`, the
   same Departure Mono file, so the JSON library, the JSON prompt, the Flow editor, the Pie editor and
   the JSON renderer all set their code in the one family the app ships.
   The one place the platform's monospace stays is the crash report (`CrashReportScreen.kt`): a
   crash log is shell output, not interface type, and a stack trace set in a display face is
   harder to read. That exception is deliberate and it is the only one in the app.
2. **`opsz` is the render size, clamped to 32.** Above 32sp it stays at 32 because that is the
   display master; the render size is never passed straight through. In code:
   `FontVariation.Setting("opsz", min(sizeSp, 32f))`.
3. **`ROND` follows the theme's tile corner radius.** The number lives in the themeset JSON, not
   in the type code, so a new theme changes geometry and type roundness together.
4. **`ss02` is on everywhere.** Serifed I, tailed l, footed 1, slashed zero. In a launcher, an
   `I` that cannot be told from an `l` is a bug.
5. **`tnum` is on everywhere.** Clocks and counters do not jitter as digits change width.
6. **`case` on section headers only**, which is what makes an uppercase label look drawn rather
   than shifted.
7. **One Font resource.** Roles differ by `FontVariation.Settings` on that single resource, never
   by a second file or a second family. The crash log in rule 1 is the one exception, and it is
   scoped to one screen rather than to any role in the scale.

## Role scale

| Role | Size / weight | Tracking | Features | Material slot |
| --- | --- | --- | --- | --- |
| Icon label | 12 / 500 | +0.01em | ss02, tnum | `labelLarge` |
| Drawer row | 16 / 500 | 0 | ss02, tnum | `bodyLarge` |
| Section header | 12 / 700 | +0.08em | ss02, tnum, case | `labelMedium` |
| Search | 18 / 450 | 0 | ss02, tnum | `titleMedium` |
| Sheet title | 22 / 600 | -0.01em | ss02, tnum | `titleLarge` |
| Widget display | 48-96 / 300 | -0.02em | ss02, tnum | `displayLarge` (48), `displayMedium` (96) |

Every other Material slot is also filled with Allo at a sensible weight and size, so no component
can fall back to Roboto.

## ROND and the tile radius

The mapping is per themeset, in `app/src/main/assets/themes/`:

| Themeset | File | Tile corner radius | ROND |
| --- | --- | --- | --- |
| Sharp | `sharp.json` | 0dp | 0 |
| Default | `default.json` | 24dp | 50 |
| Soft | `soft.json` | 40dp | 100 |

`ThemeRepository` reads them, `LocalThemeDefinition` carries the active one, `AlloType.typography`
builds the type from its `roundness`, and `AppTile` takes its clip from its `tileCornerRadiusDp`.
Two numbers in one file, one code path. Step 2 adds themes by adding JSON.

## System font scale

**Capped at 1.5x**, not left uncapped. The reason is geometric: an icon label reserves exactly two
lines of height so grid rows stay uniform, and at 200% a two-line reservation no longer holds a
real app name in a 4-column cell. Everything else derives from `sp`, so the whole interface scales
up to 1.5x and stays inside its boxes; past that the cap holds the layout together.
See `MAX_FONT_SCALE` in `ui/theme/Theme.kt`.

## Proof, rendered without a device

Two themes, same layout, rendered by Robolectric + Roborazzi on the JVM:

- [`screenshots/type-two-themes.png`](screenshots/type-two-themes.png): the home screen itself,
  sharp (ROND 0, tile 0dp) beside soft (ROND 100, tile 40dp). Same app names, same positions,
  same labels; the tile corners go square to pill and the type softens with them. "Google Play
  Store" and "Digital Wellbeing" read in full in both.
- [`screenshots/type-specimen.png`](screenshots/type-specimen.png): the same wordmark and digit
  run at the display master in both themes, with the honest reading of the axis printed on the
  image: at display size ROND 0 to ROND 100 is a softening of terminals and shoulders, not a
  different face.

Regenerate with:

```bash
./gradlew testDebugUnitTest --tests '*TypeScaleScreenshotTest*' -PrecordRoborazzi
```

Honest reading of the axis: at 96sp the difference between ROND 0 and ROND 100 is a softening of
terminals and shoulders, not a different typeface. It is a refinement, and 0 and 100 are the
extremes. If it should read stronger, the axis has nothing left to give.

## Label height

Labels use `minLines = maxLines = 2` rather than a hand-computed box height. A fixed box of
`lineHeight * 2` was clipping to one line because Allo's natural line box is taller than a tight
ratio; `minLines` reserves the height from the text itself, so rows stay uniform and long names
wrap instead of abbreviating.
