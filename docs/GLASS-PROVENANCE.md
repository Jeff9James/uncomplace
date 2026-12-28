# The glass: where it comes from

`LiquidGlass.kt`'s `GlassShaders.SOURCE` is the drop-lens program published on
https://liquiddroid.runable.tech. It was read from that page on 27 December 2026 at the user's
direction ("simply 100 per cent implement liquiddroid.runable.tech").

## What is theirs, and how much

The optics block is a transcription, not a re-derivation. Line by line against the page's program:

| Element | Theirs | Ours |
| --- | --- | --- |
| Rim ratio `length(q)/max(length(q)-d,1e-5)` | verbatim | |
| Edge `smoothstep(.55,1.,rim)` | verbatim | |
| Pull `0.62 + 0.46*pow(rim,5.)` | verbatim, same digits | |
| Fringe `1 ± 0.035*edge` on the red and blue samples | verbatim | |
| Light `normalize(vec2(-.55,-.84))` | verbatim | |
| Body mix `0.09*edge + 0.34*edge*edge*pow(max(-facing,0.),3.)` | verbatim | |
| Facing highlight `0.3*edge*edge*pow(max(facing,0.),4.)` | verbatim | |
| Edge line `1 - smoothstep(0.8,2.6,-d)` and mix `0.38+0.57*facing*facing` | verbatim (their `px*` factor dropped because our distance is already in pixels) | |
| Glint centre, axes, matrix and mix `0.8*(1-smoothstep(0.35,1.0,glint))` | verbatim, with their `mat2` written out by hand | |
| Shape field | their `drop()` (a circle pulled to a point) | our `sdRoundRect`, because a launcher surface is a rounded rectangle |
| Coverage | their `clamp(.5-d/px,0.,1.)` | the same form in pixel units |
| Composite | their `base = mix(base, vec4(min(glass,1.),1), cover)` | premultiplied `half4(glass*cover, cover)` |
| Sampler | their `scene()` (picture + sky + patch) | the launcher's recorded content layer, `backdrop.eval` |
| Uniforms | their page size, `at`, `radius`, `px` | our surface size and corner radius |

So roughly nine tenths of the visible optics is copied with the constants intact, and the remaining
tenth is the shape, the sampler and the composite, which could not be copied because a launcher is
not their page.

## Licence status

- The LiquidDroid library repository is Apache-2.0. That repository does **not** contain this
  program; it was checked on 27 December 2026 and the optics appear nowhere in it.
- The demo page states no licence for the shader it ships in its page source. Publishing source in
  a page is not a grant of rights to reuse it.
- Therefore the provenance line in the code is accurate attribution, and it is not by itself a
  licence to redistribute.

## Before a store submission

One of these, decided by the user, not by an agent:

1. Obtain permission or terms from the site's owner and record them here, or
2. Re-derive the look from observed behaviour so the constants are ours, which changes the code
   without changing the look he asked for, or
3. Keep the optics out of the shipped build.

Until one of those is chosen, the honest position is: the program is attributed in the code and in
this file, and its right to be redistributed is unestablished.

## The re-derived option, and what it costs in look

`GlassRederived.kt` (branch `glass/rederived`) is the same effect described from its behaviour
rather than transcribed: depth into the surface, measured as a fraction of the distance from the
centre, drives the bend; the rim's own light sits in a thinner band than the bend; two speculars and
a hairline ride the same depth; one elliptical highlight sits on the lit side. Its constants were
fitted to the reference's own pixels, not guessed.

Method: both programs were evaluated on the same recorded launcher page at the same three geometries
(dialog 296x157 at radius 52, primary button 288x48 at radius 37, tile 152x152 at radius 42), and the
difference is reported in luminance points (0-100) inside each surface.

| Surface | mean |delta| | p95 | max | rim peak (reference vs re-derived) |
| --- | --- | --- | --- | --- |
| dialog | 0.99 | 3.63 | 29.5 | 80.3 vs 82.0 |
| primary button | 1.25 | 5.67 | 27.5 | 62.8 vs 70.3 |
| tile | 2.48 | 12.55 | 49.2 | 94.9 vs 95.1 |

The largest single-pixel differences sit on the highlight and in the corners, where a small shift in
the ellipse or the hairline moves a bright pixel; the mean difference over a whole surface is about
one luminance point.

One constant was pinned rather than fitted: the rim gathers from 6 per cent past the edge
(`ZOOM_RIM = 1.06`) so the rim still reads the page beyond the shape, which is the behaviour the
look depends on. Fitting it freely gives 0.955 - no gather at all - and a mean delta of 1.36 rather
than 1.57. The gather costs 0.2 luminance points and is kept.

An honest caveat about the constants: fitting to the same picture converges toward the same numbers,
so several of them land near the transcribed values. What differs is the formulation - depth over
distance with smoothsteps, instead of ratios of radii and fifth powers - and the shape field. A
reader comparing the two files will see similar digits and a different derivation.
