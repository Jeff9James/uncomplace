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
