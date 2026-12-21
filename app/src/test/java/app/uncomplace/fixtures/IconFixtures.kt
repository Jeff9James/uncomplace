package app.uncomplace.fixtures

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap

/**
 * The one icon fixture the icon work is measured against.
 *
 * A launcher's icons are not flat bitmaps. A real app hands the launcher an [AdaptiveIconDrawable]
 * with a background layer that covers the square and a foreground layer that carries the glyph,
 * and every icon rule in this app has to hold on that shape. A flat fixture cannot tell a working
 * icon path from a broken one: the blank squares on his phone survived months of renders because
 * every fixture was a solid rectangle.
 *
 * So this is the shared standard. If a change touches icons, a theme, an icon pack, a mask or a
 * tint, it proves itself on [adaptiveIconBitmap] drawn through the real AppTile, and the glyph has
 * to be visible in the result. Both the theme work and the lock screen work use this file rather
 * than inventing a fixture that happens to pass.
 */
object IconFixtures {

    /** Background of a fixture adaptive icon: a dark blue, so a glyph has something to sit on. */
    const val BACKGROUND = 0xFF1B3A6B.toInt()

    /** Foreground of a fixture adaptive icon: white, the brightest thing an icon can carry. */
    const val FOREGROUND = AndroidColor.WHITE

    /**
     * What the phone hands the launcher for a real app: an adaptive icon with a distinct
     * background and foreground, drawn to a bitmap at the size the grid draws, the way
     * LauncherRepository does it for a real package.
     */
    fun adaptiveIconBitmap(size: Int = 144): Bitmap = adaptiveIcon().toBitmap(size, size)

    /**
     * The same icon as a drawable, for a test that needs the layers apart: the launcher reads the
     * foreground layer on its own so a monochrome or outline pack can draw the mark rather than
     * the plate it sits on.
     */
    fun adaptiveIcon(): AdaptiveIconDrawable =
        AdaptiveIconDrawable(
            ColorDrawable(BACKGROUND),
            object : Drawable() {
                private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FOREGROUND }

                override fun draw(canvas: Canvas) {
                    val inset = bounds.width() * 0.28f
                    canvas.drawOval(
                        bounds.left + inset,
                        bounds.top + inset,
                        bounds.right - inset,
                        bounds.bottom - inset,
                        paint,
                    )
                }

                override fun setAlpha(alpha: Int) {}
                override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}

                @Deprecated("Deprecated in Java")
                override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
            },
        )

    /**
     * A legacy app: a glyph floating in transparent padding, which is the shape a theme's icon
     * inset exists for.
     */
    fun legacyGlyphBitmap(size: Int = 144, color: Int = 0xFFFAC828.toInt()): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            val inset = size / 4
            for (y in inset until size - inset) {
                for (x in inset until size - inset) {
                    bitmap.setPixel(x, y, color)
                }
            }
        }
}
