package app.uncomplace.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONObject
import java.io.File

/**
 * The icons a person replaced by hand, one per package.
 *
 * Nova, Lawnchair and Niagara all let you put your own picture on an app, and a launcher that
 * cannot is the odd one out. The picture is the person's own: nothing here is downloaded, sold or
 * bundled, so the same rules as the theme artwork apply - their image, their file, no store.
 *
 * Two halves, and the split is the point:
 *
 * - the pixels live in `files/icons/<package>.png`, square and already scaled to [SIDE_PX], so a
 *   redraw costs one decode and never a gallery read or a resize on the frame;
 * - the index lives in `files/icon-overrides.json`, which is the same kind of raw JSON the
 *   themesets use and is what a model writes when it wants to set an icon for him:
 *
 *   { "version": 1,
 *     "icons": { "com.whatsapp": { "file": "com.whatsapp.png", "source": "image" } } }
 *
 *   `source` is "image" for a picture he picked and "theme" for the app's own icon rendered in the
 *   theme that was in force when he chose it. Both are pixels on disk, which is why an icon he set
 *   survives a theme change: the file does not care which theme drew it.
 *
 * A package with no entry draws its own icon, exactly as before.
 */
object IconOverrides {

    /** Where the pixels and the index live, under the app's own files directory. */
    private const val DIR = "icons"
    private const val INDEX = "icon-overrides.json"

    /**
     * The side every stored icon is scaled to. An icon is drawn at most 72dp, which is 302px on the
     * densest phone in use; 512 leaves room for a bigger icon size later without a re-import, and
     * is small enough that a hundred of them is a few megabytes.
     */
    const val SIDE_PX = 512

    private var dir: File? = null

    /** Decoded once per package and kept: the grid draws the same icon on every recomposition. */
    private val decoded = HashMap<String, ImageBitmap>()

    /** package -> the file name in [dir], as the index records it. */
    private val index = LinkedHashMap<String, String>()

    /** Bumped on every change, so a composable can remember on it and redraw. */
    var version by mutableIntStateOf(0)
        private set

    /** Reads the index from disk. Called once, when the app starts. */
    fun install(context: Context) {
        val files = context.applicationContext.filesDir
        dir = File(files, DIR).also { it.mkdirs() }
        index.clear()
        decoded.clear()
        val json = runCatching { File(files, INDEX).readText() }.getOrNull() ?: return
        runCatching {
            val icons = JSONObject(json).optJSONObject("icons") ?: return
            icons.keys().forEach { packageName ->
                val entry = icons.optJSONObject(packageName) ?: return@forEach
                val name = entry.optString("file").ifBlank { return@forEach }
                // An index entry whose file is gone is dropped rather than drawn as a hole: a
                // missing picture must fall back to the app's own icon.
                if (File(dir, name).isFile) index[packageName] = name
            }
        }
        version++
    }

    /** The picture he chose for this package, or null when it draws its own icon. */
    fun bitmapFor(packageName: String): ImageBitmap? {
        decoded[packageName]?.let { return it }
        val name = index[packageName] ?: return null
        val file = File(dir, name)
        val bitmap = runCatching {
            BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
        }.getOrNull() ?: return null
        decoded[packageName] = bitmap
        // Said once per package, on the first decode: a frame of a replaced icon is only evidence
        // if something in the app's own log says the index was read rather than the file merely
        // sitting on disk.
        android.util.Log.i("uncomplace", "icon override: " + packageName)
        return bitmap
    }

    /** True when this package has an icon of his own. */
    fun has(packageName: String): Boolean = index.containsKey(packageName)

    /**
     * Stores [bitmap] as this package's icon and writes the index.
     *
     * The picture is centre-cropped to a square and scaled to [SIDE_PX] here, once, rather than on
     * every draw: a 4000px photo decoded into a 72dp tile on the home screen is the lag he would
     * feel, and this is the one place it can be paid.
     */
    fun set(context: Context, packageName: String, bitmap: Bitmap, source: String): Boolean {
        val root = dir ?: return false
        val square = squareOf(bitmap, SIDE_PX) ?: return false
        val name = safeName(packageName) + ".png"
        val file = File(root, name)
        val written = runCatching {
            file.outputStream().use { out ->
                square.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }.isSuccess
        if (!written) return false
        index[packageName] = name
        decoded[packageName] = square.asImageBitmap()
        sources[packageName] = source
        write(context)
        version++
        return true
    }

    /** Puts the app's own icon back. The file goes too, so nothing stale is left on disk. */
    fun clear(context: Context, packageName: String) {
        val name = index.remove(packageName)
        decoded.remove(packageName)
        sources.remove(packageName)
        if (name != null) runCatching { File(dir, name).delete() }
        write(context)
        version++
    }

    /** What the index says about a package, for a report or a model reading it back. */
    fun describe(): String {
        val json = JSONObject()
        json.put("version", 1)
        val icons = JSONObject()
        index.forEach { (packageName, name) ->
            icons.put(
                packageName,
                JSONObject().put("file", name).put("source", sources[packageName] ?: "image"),
            )
        }
        json.put("icons", icons)
        return json.toString(2)
    }

    private val sources = HashMap<String, String>()

    private fun write(context: Context) {
        val files = context.applicationContext.filesDir
        runCatching { File(files, INDEX).writeText(describe()) }
    }

    /** A file name that cannot escape the icons directory, whatever the package is called. */
    private fun safeName(packageName: String): String =
        packageName.map { if (it.isLetterOrDigit() || it == '.' || it == '_' || it == '-') it else '_' }
            .joinToString("")

    /**
     * The middle square of [bitmap], scaled to [side].
     *
     * Centre rather than top: a photo of a logo has the logo in the middle, and a crop that takes
     * the top-left corner cuts it in half. Anything already square is only scaled.
     */
    private fun squareOf(bitmap: Bitmap, side: Int): Bitmap? = runCatching {
        val smallest = minOf(bitmap.width, bitmap.height)
        if (smallest <= 0) return null
        val left = (bitmap.width - smallest) / 2
        val top = (bitmap.height - smallest) / 2
        val square = Bitmap.createBitmap(bitmap, left, top, smallest, smallest)
        if (square.width == side) square else Bitmap.createScaledBitmap(square, side, side, true)
    }.getOrNull()
}
