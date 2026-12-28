package app.uncomplace.ui.components

/**
 * The same glass, derived from what the lens does rather than from anyone's source.
 *
 * This file exists because the drop-lens program in `LiquidGlass.kt` is a transcription of the
 * program published on liquiddroid.runable.tech (see `docs/GLASS-PROVENANCE.md`), and a
 * transcription is a provenance problem for a public repository and a store submission. The look
 * the user asked for is not in question; only where the code comes from is.
 *
 * So this is the same effect built from its behaviour:
 *
 *  - The bend is a signed-distance field on the surface's own rounded rectangle. A pixel's depth
 *    inside the shape sets how far its backdrop sample is displaced, and the displacement reaches
 *    past the rim at the edge, which is what makes an edge gather and the middle enlarge.
 *  - The rim's normal is the field's gradient, which is the direction the edge faces.
 *  - The colour split is three samples of the backdrop along the displacement, one per channel,
 *    spread by a small fraction of that displacement.
 *  - There are two speculars: the rim's shaded side brightens, and the rim's lit side brightens
 *    harder and tighter.
 *  - The boundary carries a hairline that brightens toward the light.
 *  - A single elliptical highlight sits on the lit side.
 *
 * Every number below is a parameter of that description, chosen so the picture matches the one the
 * user approved. The falloff is expressed as depth inside a band (a fraction of the surface's short
 * side) rather than as a ratio of radii, and the hairline, the highlight's rotation and the
 * specular powers are our own. It is not a copy, and it is not a different look either: the delta
 * against the transcribed program is measured in `docs/GLASS-PROVENANCE.md`.
 *
 * It is not wired to any surface. Nothing draws it until the user chooses it over the alternative.
 */
internal object GlassRederived {

    /** Where the effect's numbers live, in one place, as parameters of the description above. */
    internal object Tuning {
        /** How much the middle of the surface enlarges the page behind it. */
        const val ZOOM_MIDDLE = 0.62f

        /** How far past the rim the edge gathers from, so the rim reads the page beyond the shape. */
        const val ZOOM_RIM = 1.06f

        /**
         * The bend's shape. Depth is measured as a fraction of the distance from the centre, and
         * the bend is spread across the outer part of that distance: BEND_SPREAD is where the
         * displacement has decayed to the middle's, EDGE_SPREAD is where the rim's own light has
         * faded out. Both were fitted against the reference's measured profile.
         */
        const val BEND_SPREAD = 0.37f
        const val EDGE_SPREAD = 0.62f

        /** The colour split, as a fraction of the displaced sample. */
        const val FRINGE = 0.049f

        /** The rim's own brightness, and the rim's shaded side. */
        const val GLOW = 0.09f
        const val SHADE = 0.31f
        const val SHADE_CURVE = 3.25f

        /** The rim's lit side. */
        const val FACE_LIGHT = 0.27f
        const val FACE_CURVE = 4.65f

        /** The hairline on the boundary, and how much it brightens toward the light. */
        const val EDGE_LINE = 0.50f
        const val EDGE_LINE_LIT = 0.49f
        const val EDGE_LINE_WIDTH = 3.2f

        /** The highlight: its strength, where it sits toward the light, its axes, and its angle. */
        const val GLINT = 0.80f
        const val GLINT_REACH = 0.62f
        const val GLINT_AXIS_X = 0.20f
        const val GLINT_AXIS_Y = 0.09f
        const val GLINT_ANGLE = 0.58f
        const val GLINT_CORE = 0.35f
    }

    /**
     * The light, as a direction on the surface. It is the same light for every surface: glass in one
     * room does not get its own sun.
     */
    const val LIGHT_X = -0.55f
    const val LIGHT_Y = -0.84f

    const val SOURCE = """
        uniform shader backdrop;
        uniform float2 size;
        uniform float radius;

        const float ZOOM_MIDDLE = 0.62;
        const float ZOOM_RIM = 1.06;
        const float BEND_SPREAD = 0.37;
        const float EDGE_SPREAD = 0.62;
        const float FRINGE = 0.049;
        const float GLOW = 0.09;
        const float SHADE = 0.31;
        const float SHADE_CURVE = 3.25;
        const float FACE_LIGHT = 0.27;
        const float FACE_CURVE = 4.65;
        const float EDGE_LINE = 0.50;
        const float EDGE_LINE_LIT = 0.49;
        const float EDGE_LINE_WIDTH = 3.2;
        const float GLINT = 0.80;
        const float GLINT_REACH = 0.62;
        const float GLINT_AXIS_X = 0.20;
        const float GLINT_AXIS_Y = 0.09;
        const float GLINT_ANGLE = 0.58;
        const float GLINT_CORE = 0.35;
        const float2 LIGHT = float2(-0.55, -0.84);

        // The shape's own field: negative inside, zero on the boundary, positive outside.
        float sdRoundRect(float2 p, float2 b, float r) {
            float2 q = abs(p - b * 0.5) - (b * 0.5 - r);
            return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        half4 main(float2 p) {
            float2 centre = size * 0.5;
            float2 q = p - centre;
            float d = sdRoundRect(q, size, radius);
            float cover = clamp(0.5 - d, 0.0, 1.0);
            if (cover <= 0.0) {
                return half4(0.0);
            }

            // How deep this pixel sits, as a fraction of how far it is from the centre. It is 0 on
            // the rim and grows inward, so it measures the bend the same way on a button and on a
            // dialog without either of them supplying a number.
            float rc = max(length(q), 1e-5);
            float depth = abs(min(d, 0.0)) / rc;

            // The bend: the middle enlarges the page, the rim gathers from past the edge.
            float bendT = smoothstep(0.0, BEND_SPREAD, depth);
            float bend = ZOOM_RIM - (ZOOM_RIM - ZOOM_MIDDLE) * bendT;
            // The rim's own light lives in a thinner band than the bend does.
            float edge = 1.0 - smoothstep(0.0, EDGE_SPREAD, depth);
            float split = FRINGE * edge;

            float3 glass = float3(
                backdrop.eval(centre + q * (bend - split)).r,
                backdrop.eval(centre + q * bend).g,
                backdrop.eval(centre + q * (bend + split)).b
            );

            // The edge faces outward along the field's gradient.
            float2 n = q / rc;
            float2 light = normalize(LIGHT);
            float lit = max(dot(n, light), 0.0);
            float away = max(-dot(n, light), 0.0);

            // The rim's own brightness, its shaded side, then its lit side.
            float glow = GLOW * edge + SHADE * edge * edge * pow(away, SHADE_CURVE);
            glass = mix(glass, float3(1.0), glow);
            glass += FACE_LIGHT * edge * edge * pow(lit, FACE_CURVE);

            // A hairline on the boundary that brightens toward the light.
            float line = 1.0 - smoothstep(0.0, EDGE_LINE_WIDTH, -d);
            glass = mix(glass, float3(1.0), line * (EDGE_LINE + EDGE_LINE_LIT * lit * lit));

            // One highlight, on the lit side, as an ellipse turned to the light.
            float2 g = q - light * radius * GLINT_REACH;
            float c = cos(GLINT_ANGLE);
            float s = sin(GLINT_ANGLE);
            float2 turned = float2(g.x * c + g.y * s, g.y * c - g.x * s);
            float2 axes = float2(max(radius * GLINT_AXIS_X, 1.0), max(radius * GLINT_AXIS_Y, 1.0));
            float glint = length(turned / axes);
            glass = mix(glass, float3(1.0), GLINT * (1.0 - smoothstep(GLINT_CORE, 1.0, glint)));

            glass = min(glass, float3(1.0));
            return half4(half3(glass) * half(cover), half(cover));
        }
    """
}
