package app.uncomplace.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Installing the app an agent built, from the archive it was handed over in.
 *
 * The phone decides every install: Android shows its own confirmation sheet per package and no
 * permission removes it. What this does is get a built APK out of a ZIP, or off a URL, and hand it
 * to the system's installer. It does not build anything: an archive of source is refused with a
 * line that says so, because a codebase is not an app and this is not a build machine.
 */
object AppInstaller {

    /** What came out of a picker or a download, in the words the surface shows. */
    sealed interface Result {
        data class Apk(val file: File, val fromArchive: String?) : Result
        data class Refused(val message: String) : Result
    }

    private const val MAX_APK_BYTES = 512L * 1024 * 1024

    /**
     * Reads a ZIP and takes the first APK out of it.
     *
     * The APK is written to the app's cache, because the installer needs a file it can read and the
     * archive may be a stream that cannot be seeked. A ZIP with no APK in it is the case worth
     * naming: an agent that hands over its source instead of its build gets a sentence, not a
     * spinner that never ends.
     */
    suspend fun fromZip(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            ?: return@withContext Result.Refused("That file could not be opened.")
        stream.use { input ->
            val zip = runCatching { ZipInputStream(input) }.getOrNull()
                ?: return@withContext Result.Refused("That file is not a ZIP.")
            var entry = runCatching { zip.nextEntry }.getOrNull()
            var seen = 0
            var apks = 0
            while (entry != null) {
                seen++
                val name = entry.name.orEmpty()
                if (!entry.isDirectory && name.endsWith(".apk", ignoreCase = true)) {
                    apks++
                    if (apks == 1) {
                        val out = File(cacheDir(context), "installed.apk")
                        var written = 0L
                        out.outputStream().use { sink ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = zip.read(buffer)
                                if (read <= 0) break
                                written += read
                                if (written > MAX_APK_BYTES) {
                                    return@withContext Result.Refused(
                                        "The APK inside that archive is too large to install.",
                                    )
                                }
                                sink.write(buffer, 0, read)
                            }
                        }
                        if (written > 0) return@withContext Result.Apk(out, name)
                    }
                }
                entry = runCatching { zip.nextEntry }.getOrNull()
            }
            if (seen == 0) {
                Result.Refused("That archive is empty.")
            } else if (apks == 0) {
                // The sentence he asked for, in the words the person holding the phone needs.
                Result.Refused(
                    "That archive has no APK in it. It is a codebase, not a built app: " +
                        "uncomplace installs a built APK and does not build one on the phone.",
                )
            } else {
                Result.Refused("The APK inside that archive could not be read.")
            }
        }
    }

    /** A direct URL, because that is how an agent usually hands an APK over. */
    suspend fun fromUrl(context: Context, raw: String): Result = withContext(Dispatchers.IO) {
        val url = runCatching { URL(raw.trim()) }.getOrNull()
            ?: return@withContext Result.Refused("That is not a web address.")
        if (url.protocol != "https" && url.protocol != "http") {
            return@withContext Result.Refused("That is not a web address.")
        }
        val connection = runCatching { (url.openConnection() as HttpURLConnection) }.getOrNull()
            ?: return@withContext Result.Refused("That address could not be reached.")
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        connection.requestMethod = "GET"
        try {
            val code = runCatching { connection.responseCode }.getOrNull()
                ?: return@withContext Result.Refused("That address could not be reached.")
            if (code !in 200..299) {
                return@withContext Result.Refused("That address answered $code, so there was nothing to install.")
            }
            val name = connection.getHeaderField("Content-Disposition")
                ?.substringAfter("filename=", "")
                ?.trim('"', ' ', ';')
                ?.takeIf { it.endsWith(".apk", ignoreCase = true) }
            if (name == null && !url.path.orEmpty().endsWith(".apk", ignoreCase = true)) {
                // A ZIP from a URL is unzipped the same way a picked one is.
                val out = File(cacheDir(context), "downloaded.zip")
                var written = 0L
                connection.inputStream.use { input ->
                    out.outputStream().use { sink ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            written += read
                            if (written > MAX_APK_BYTES) {
                                return@withContext Result.Refused("That download is too large.")
                            }
                            sink.write(buffer, 0, read)
                        }
                    }
                }
                return@withContext fromZip(context, Uri.fromFile(out))
            }
            val out = File(cacheDir(context), "downloaded.apk")
            var written = 0L
            connection.inputStream.use { input ->
                out.outputStream().use { sink ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        written += read
                        if (written > MAX_APK_BYTES) {
                            return@withContext Result.Refused("That download is too large.")
                        }
                        sink.write(buffer, 0, read)
                    }
                }
            }
            if (written == 0L) Result.Refused("That address returned an empty file.")
            else Result.Apk(out, null)
        } finally {
            connection.disconnect()
        }
    }

    /** True when Android will let this app ask for an install at all. */
    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    /** The system screen where the user allows this app to install packages. */
    fun permissionIntent(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:" + context.packageName))

    /**
     * Hands the APK to the system installer in a session of its own.
     *
     * The session is the documented route: the package is written into it and committed, and
     * Android then shows its own confirmation sheet. There is no silent path here and there is not
     * meant to be: the user sees every install.
     */
    fun install(context: Context, apk: File, record: AgentApp? = null): String {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL,
        )
        params.setInstallReason(android.content.pm.PackageManager.INSTALL_REASON_USER)
        val sessionId = runCatching { installer.createSession(params) }.getOrElse {
            return "Android refused to open an install session: ${it.message ?: "no reason given"}"
        }
        return runCatching {
            val session = installer.openSession(sessionId)
            try {
                session.openWrite("uncomplace", 0, apk.length()).use { sink ->
                    apk.inputStream().use { input -> input.copyTo(sink) }
                }
                val callback = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    Intent(context, InstallResultReceiver::class.java)
                        .setAction(InstallResultReceiver.ACTION)
                        .putExtra(InstallResultReceiver.EXTRA_SESSION, sessionId),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(callback.intentSender)
                InstallResultReceiver.pending = record
            } finally {
                session.close()
            }
            "Android is asking you to confirm the install."
        }.getOrElse {
            runCatching { installer.abandonSession(sessionId) }
            "The install could not be started: ${it.message ?: "no reason given"}"
        }
    }

    /** A content URI the installer can read, for the fallback path. */
    fun uriFor(context: Context, apk: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".installed", apk)

    private fun cacheDir(context: Context): File =
        File(context.cacheDir, "install").apply { mkdirs() }
}
