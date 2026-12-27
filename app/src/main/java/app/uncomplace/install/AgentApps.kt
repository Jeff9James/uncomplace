package app.uncomplace.install

import android.content.Context
import android.content.pm.PackageManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * The apps an agent made, and where each one came from.
 *
 * Android's own app list knows a package name and nothing else. It cannot say that this app came
 * from that agent, on that day, from that link, and it cannot offer to fetch a newer build from the
 * same place. That record is the reason this exists at all, so it is kept deliberately: one row per
 * app, written when an install succeeds, read by the list, and used by Update to fetch from the
 * source it already knows.
 */
data class AgentApp(
    val pkg: String,
    val label: String,
    val source: String,
    val sourceName: String,
    val versionCode: Long,
    val versionName: String,
    val fingerprint: String,
    val installedAt: Long,
)

/** What an APK says about itself, read before it is offered to the installer. */
data class ApkFacts(
    val pkg: String,
    val label: String,
    val versionCode: Long,
    val versionName: String,
    val fingerprint: String,
)

object AgentApps {

    private const val PREFS = "agent_apps"
    private const val KEY = "apps"

    /** Reads the APK's own manifest. Null when the file is not an APK Android can parse. */
    fun facts(context: Context, apk: File): ApkFacts? {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val info = pm.getPackageArchiveInfo(
            apk.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_ACTIVITIES,
        ) ?: return null
        val app = info.applicationInfo ?: return null
        // Without these two the label resolves to the package name and the icon to nothing.
        app.sourceDir = apk.absolutePath
        app.publicSourceDir = apk.absolutePath
        val label = runCatching { pm.getApplicationLabel(app).toString() }
            .getOrDefault(info.packageName ?: "")
        val signer = info.signingInfo?.apkContentsSigners?.firstOrNull()
        val fingerprint = signer?.toByteArray()?.let { bytes ->
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString(":") { "%02X".format(it) }
        }.orEmpty()
        return ApkFacts(
            pkg = info.packageName.orEmpty(),
            label = label,
            versionCode = info.longVersionCode,
            versionName = info.versionName.orEmpty(),
            fingerprint = fingerprint,
        )
    }

    fun all(context: Context): List<AgentApp> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val o = array.optJSONObject(index) ?: return@mapNotNull null
                AgentApp(
                    pkg = o.optString("pkg"),
                    label = o.optString("label"),
                    source = o.optString("source"),
                    sourceName = o.optString("sourceName"),
                    versionCode = o.optLong("versionCode"),
                    versionName = o.optString("versionName"),
                    fingerprint = o.optString("fingerprint"),
                    installedAt = o.optLong("installedAt"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun remember(context: Context, app: AgentApp) {
        val kept = all(context).filterNot { it.pkg == app.pkg } + app
        write(context, kept)
    }

    fun forget(context: Context, pkg: String) {
        write(context, all(context).filterNot { it.pkg == pkg })
    }

    fun find(context: Context, pkg: String): AgentApp? = all(context).firstOrNull { it.pkg == pkg }

    private fun write(context: Context, apps: List<AgentApp>) {
        val array = JSONArray()
        apps.forEach { app ->
            array.put(
                JSONObject()
                    .put("pkg", app.pkg)
                    .put("label", app.label)
                    .put("source", app.source)
                    .put("sourceName", app.sourceName)
                    .put("versionCode", app.versionCode)
                    .put("versionName", app.versionName)
                    .put("fingerprint", app.fingerprint)
                    .put("installedAt", app.installedAt),
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, array.toString())
            .apply()
    }

    /**
     * The link out of a shared text, or the link itself.
     *
     * An agent shares "here is the build: https://…/app.apk" as often as it shares the bare URL, so
     * the first http(s) run in the text is taken and the rest of the sentence is ignored.
     */
    fun urlFrom(text: String?): String? {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = Regex("https?://\\S+").find(trimmed) ?: return null
        return match.value.trimEnd('.', ',', ')', '"', '\'')
    }
}
