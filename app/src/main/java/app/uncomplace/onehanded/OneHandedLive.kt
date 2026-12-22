package app.uncomplace.onehanded

import android.Manifest
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Process
import android.provider.CalendarContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import app.uncomplace.capsule.CapsuleRuntime
import app.uncomplace.data.OneHandedNeeds
import app.uncomplace.data.OneHandedRing
import app.uncomplace.data.OneHandedRingKind
import app.uncomplace.data.OneHandedSliceKind
import app.uncomplace.filter.FilterPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.regex.Pattern

/** What is playing, as the capsule's own media session reports it. */
data class OneHandedNowPlaying(
    val track: String,
    val artist: String,
    val positionMs: Long,
    val durationMs: Long,
    val playing: Boolean,
    /**
     * The album art the playing app published, when it published any. The module draws it in the
     * slice; a session with no art gets the app's own icon instead, and one with neither gets the
     * drawn music glyph, which is what every ring drew before this existed.
     */
    val artwork: ImageBitmap? = null,
    /** The playing app's icon, for the sessions that carry no art of their own. */
    val appIcon: ImageBitmap? = null,
    val appLabel: String = "",
) {
    /** How far through the track, 0 to 1, which is what the ring's arc fills with. */
    val fraction: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    /** "Artist - Track", or whichever of the two there is. */
    val label: String
        get() = listOf(artist, track).filter { it.isNotBlank() }.joinToString(" - ")
}

/**
 * One thing in the calendar.
 *
 * [joinUrl] is pulled out of the event's own text, which is where a calendar puts a Meet, Zoom or
 * Teams link: Android's calendar provider has no conference column a third-party app may read, so
 * the link is read from the description and the location, which is where the person can see it too.
 */
data class OneHandedEvent(
    val startMillis: Long,
    val title: String,
    val eventId: Long,
    val endMillis: Long = 0L,
    val joinUrl: String = "",
    val location: String = "",
)

/** The app in front, as usage access last reported it. */
data class OneHandedApp(val packageName: String, val label: String, val icon: ImageBitmap?)

/** One of an app's own launcher shortcuts. */
data class OneHandedShortcut(
    val packageName: String,
    val id: String,
    val label: String,
    val icon: ImageBitmap?,
    /** The platform's own handle on the shortcut, which is what starts it. */
    val info: ShortcutInfo,
)

/**
 * The live content the ring can show: what is playing, what is next in the calendar, which app is
 * in front, and where the track has got to.
 *
 * Two rules shape this file. **Nothing here opens a media session of its own**: it reads the one
 * the capsule's music card already holds, because two listeners on the same session is how a
 * phone ends up with two things fighting over a play button. And **nothing here is called during
 * composition**: every read is a binder call to another app, so the ring asks for them after it
 * is open and draws an empty slice until they answer.
 */
object OneHandedLive {

    const val CALENDAR_PERMISSION: String = Manifest.permission.READ_CALENDAR

    /** A ring of one app's own shortcuts is named by this prefix; see [packageOfShortcutRing]. */
    const val SHORTCUT_RING_PREFIX = "shortcuts:"

    private const val USAGE_WINDOW_MS = 10_000L
    private const val EVENT_WINDOW_MS = 24L * 60L * 60L * 1000L
    private const val ICON_PX = 96

    /** How far back the whole phone's recent apps are read. A day is what "recent" means here. */
    private const val RECENT_WINDOW_MS = 24L * 60L * 60L * 1000L

    /** The meeting hosts a calendar link is looked for on. */
    private val JOIN_HOSTS = listOf(
        "meet.google.com",
        "zoom.us",
        "teams.microsoft.com",
        "teams.live.com",
        "whereby.com",
        "meet.jit.si",
    )

    /** Any http(s) link in a piece of text; the host decides whether it is a meeting. */
    private val URL: Pattern = Pattern.compile("https?://[^\\s\"'<>]+", Pattern.CASE_INSENSITIVE)

    fun shortcutRingId(packageName: String): String = SHORTCUT_RING_PREFIX + packageName

    fun packageOfShortcutRing(ringId: String): String? =
        if (ringId.startsWith(SHORTCUT_RING_PREFIX)) {
            ringId.removePrefix(SHORTCUT_RING_PREFIX)
        } else {
            null
        }

    // ------------------------------------------------------------------ now playing

    /** The session the capsule already listens to, or null when it is not there. */
    fun nowPlaying(context: Context): OneHandedNowPlaying? {
        val controller = CapsuleRuntime.mediaController() ?: return null
        val metadata = runCatching { controller.metadata }.getOrNull() ?: return null
        val state = runCatching { controller.playbackState }.getOrNull()
        val track = metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        if (track.isBlank() && artist.isBlank()) return null
        val packageName = controller.packageName
        return OneHandedNowPlaying(
            track = track,
            artist = artist,
            positionMs = state?.position ?: 0L,
            durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION),
            playing = state?.state == PlaybackState.STATE_PLAYING,
            artwork = artworkOf(metadata),
            appIcon = appIconOf(context, packageName),
            appLabel = appLabelOf(context, packageName),
        )
    }

    /** The art the session published, as the smallest of the three keys it may use. */
    private fun artworkOf(metadata: MediaMetadata): ImageBitmap? = runCatching {
        val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        bitmap?.asImageBitmap()
    }.getOrNull()

    private fun appIconOf(context: Context, packageName: String): ImageBitmap? = runCatching {
        if (packageName.isBlank()) return null
        context.packageManager.getApplicationIcon(packageName)
            .toBitmap(width = ICON_PX, height = ICON_PX)
            .asImageBitmap()
    }.getOrNull()

    private fun appLabelOf(context: Context, packageName: String): String = runCatching {
        if (packageName.isBlank()) return ""
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault("")

    /** Play or pause the session the capsule holds. */
    fun togglePlay(): Boolean {
        val controller = CapsuleRuntime.mediaController() ?: return false
        return runCatching {
            if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
            true
        }.getOrDefault(false)
    }

    /** Seek to a fraction of the track. The ring writes this while a finger drags its arc. */
    fun seekTo(fraction: Float): Boolean {
        val controller = CapsuleRuntime.mediaController() ?: return false
        val duration = runCatching {
            controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
        }.getOrNull() ?: return false
        if (duration <= 0L) return false
        val target = (fraction.coerceIn(0f, 1f) * duration).toLong()
        return runCatching { controller.transportControls.seekTo(target) }.isSuccess
    }

    /** "1:23": the position as a value, for the slice that shows it. */
    fun formatMillis(millis: Long): String {
        val total = (millis / 1000).coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    fun positionText(nowPlaying: OneHandedNowPlaying?): String =
        formatMillis(nowPlaying?.positionMs ?: 0L)

    // ------------------------------------------------------------------ calendar

    fun canReadCalendar(context: Context): Boolean =
        context.checkSelfPermission(CALENDAR_PERMISSION) == PackageManager.PERMISSION_GRANTED

    /**
     * The next few days, soonest first: what the calendar module lists.
     *
     * Instances rather than events, so a repeating meeting that is already in the diary counts as
     * the next thing rather than as something in the past. [days] is how far ahead to look and
     * [limit] is how many the ring can hold.
     */
    fun events(context: Context, days: Int = 3, limit: Int = 6): List<OneHandedEvent> {
        if (!canReadCalendar(context)) return emptyList()
        val now = System.currentTimeMillis()
        val until = now + days.coerceIn(1, 14) * EVENT_WINDOW_MS
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(now.toString())
            .appendPath(until.toString())
            .build()
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.DESCRIPTION,
                    CalendarContract.Instances.EVENT_LOCATION,
                ),
                null,
                null,
                CalendarContract.Instances.BEGIN + " ASC",
            )?.use { cursor ->
                val found = ArrayList<OneHandedEvent>(limit)
                while (cursor.moveToNext() && found.size < limit) {
                    val description = cursor.getString(4).orEmpty()
                    val location = cursor.getString(5).orEmpty()
                    found += OneHandedEvent(
                        startMillis = cursor.getLong(2),
                        title = cursor.getString(1).orEmpty(),
                        eventId = cursor.getLong(0),
                        endMillis = cursor.getLong(3),
                        joinUrl = joinUrl(description).ifBlank { joinUrl(location) },
                        location = location,
                    )
                }
                found
            }
        }.getOrDefault(emptyList())
    }

    /** The next event, which is the first of [events]. */
    fun nextEvent(context: Context): OneHandedEvent? = events(context, days = 1, limit = 1).firstOrNull()

    /**
     * The call link in a piece of event text, or "" when there is none.
     *
     * The three services the vendor names are the ones looked for, plus the two open meeting
     * rooms that show up in the same place. The host is what decides, not the path, so a
     * `zoom.us` link in a description that also mentions a website picks the meeting.
     */
    fun joinUrl(text: String): String {
        if (text.isBlank()) return ""
        val matcher = URL.matcher(text)
        while (matcher.find()) {
            val url = matcher.group().trimEnd('.', ',', ';', ')', ']')
            val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
            if (host.isBlank()) continue
            if (JOIN_HOSTS.any { host.equals(it, ignoreCase = true) || host.endsWith(".$it", ignoreCase = true) }) {
                return url
            }
        }
        return ""
    }

    /** Open a link, which is how a call is joined: the meeting app answers its own URL. */
    fun openUrl(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrDefault(false)
    }

    /** The event's time in the phone's own clock format. */
    fun eventTimeText(context: Context, startMillis: Long): String = runCatching {
        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(startMillis))
    }.getOrDefault("")

    /** Open the event itself, which every calendar app answers. */
    fun openEvent(context: Context, eventId: Long): Boolean {
        if (eventId <= 0L) return false
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        val intent = Intent(Intent.ACTION_VIEW, uri)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    // ------------------------------------------------------------------ the app in front

    /**
     * Which app is in front, through usage access. It is polled rather than listened to, because
     * Android offers no callback for it; the window is short, so the last app that came forward is
     * the one still in front. This is the same path the screen filter's per-app rules use.
     */
    fun foreground(context: Context): OneHandedApp? {
        if (!FilterPermissions.hasUsageAccess(context)) return null
        val usage = context.getSystemService(UsageStatsManager::class.java) ?: return null
        val now = System.currentTimeMillis()
        val events = runCatching { usage.queryEvents(now - USAGE_WINDOW_MS, now) }.getOrNull()
            ?: return null
        var last: String? = null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                last = event.packageName
            }
        }
        val packageName = last ?: return null
        // The home screen is what is in front when the ring opens, and "you are here" is not news.
        if (packageName == context.packageName) return null
        return app(context, packageName)
    }

    fun app(context: Context, packageName: String): OneHandedApp? = runCatching {
        val manager = context.packageManager
        val info = manager.getApplicationInfo(packageName, 0)
        OneHandedApp(
            packageName = packageName,
            label = manager.getApplicationLabel(info).toString(),
            icon = manager.getApplicationIcon(info)
                .toBitmap(width = ICON_PX, height = ICON_PX)
                .asImageBitmap(),
        )
    }.getOrNull()

    /**
     * The apps the whole phone used lately, most recent first.
     *
     * This is the one thing the launcher's own record cannot know: the apps opened from another
     * launcher, from a notification, or from the app itself. Usage access is what makes it
     * readable, and it is the grant the screen filter already asks for, so nothing new is
     * requested for it. Empty when the grant is missing, which is what sends the recent ring back
     * to the launcher's own list rather than to an empty ring.
     */
    fun recentPackages(context: Context, limit: Int = 12): List<String> {
        if (!FilterPermissions.hasUsageAccess(context)) return emptyList()
        val usage = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        val now = System.currentTimeMillis()
        val stats = runCatching {
            usage.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - RECENT_WINDOW_MS, now)
        }.getOrNull().orEmpty()
        val manager = context.packageManager
        return stats.asSequence()
            .filter { it.lastTimeUsed > 0L }
            .sortedByDescending { it.lastTimeUsed }
            .map { it.packageName }
            .filter { it.isNotBlank() && it != context.packageName }
            .filter { runCatching { manager.getLaunchIntentForPackage(it) != null }.getOrDefault(false) }
            .distinct()
            .take(limit)
            .toList()
    }

    // ------------------------------------------------------------------ that app's shortcuts

    /** The app's own shortcuts: the ones it publishes, plus the ones the person pinned. */
    fun shortcuts(context: Context, packageName: String): List<OneHandedShortcut> {
        val service = context.getSystemService(LauncherApps::class.java) ?: return emptyList()
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(packageName)
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )
        }
        val density = context.resources.displayMetrics.densityDpi
        return runCatching {
            service.getShortcuts(query, Process.myUserHandle()).orEmpty().map { shortcut ->
                OneHandedShortcut(
                    packageName = packageName,
                    id = shortcut.id,
                    info = shortcut,
                    label = (shortcut.shortLabel ?: shortcut.longLabel ?: shortcut.id).toString(),
                    icon = runCatching {
                        service.getShortcutBadgedIconDrawable(shortcut, density)
                            ?.toBitmap(width = ICON_PX, height = ICON_PX)
                            ?.asImageBitmap()
                    }.getOrNull(),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun launchShortcut(context: Context, shortcut: ShortcutInfo): Boolean = runCatching {
        val service = context.getSystemService(LauncherApps::class.java) ?: return false
        service.startShortcut(shortcut, null, null)
        true
    }.getOrDefault(false)

    /** Open an app by package, for the shortcut ring's fallback when an app publishes none. */
    fun launchApp(context: Context, packageName: String): Boolean = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

/**
 * What the ring's live slices are showing right now.
 *
 * Compose state, so a source that answers a moment after the ring opened still draws. Every read
 * happens off the main thread and only for a source this ring asked for, which is what keeps the
 * ring's own opening time free of another app's binder.
 */
class OneHandedLiveState {

    var nowPlaying by mutableStateOf<OneHandedNowPlaying?>(null)
        private set

    /** The next few days, soonest first: what the calendar module lists. */
    var events by mutableStateOf<List<OneHandedEvent>>(emptyList())
        private set

    var nextEvent by mutableStateOf<OneHandedEvent?>(null)
        private set

    var foreground by mutableStateOf<OneHandedApp?>(null)
        private set

    /** The whole phone's recent apps, most recent first. Empty without usage access. */
    var recentPackages by mutableStateOf<List<String>>(emptyList())
        private set

    var shortcuts by mutableStateOf<List<OneHandedShortcut>>(emptyList())
        private set

    /** The next event as the ring says it: its time in the phone's format, then its title. */
    var eventLabel by mutableStateOf("")
        private set

    private var shortcutsOf: String = ""

    suspend fun refresh(context: Context, needs: OneHandedNeeds) {
        if (needs.followsTheSession) {
            nowPlaying = withContext(Dispatchers.IO) { OneHandedLive.nowPlaying(context) }
        }
        if (needs.calendar) {
            val found = withContext(Dispatchers.IO) { OneHandedLive.events(context) }
            events = found
            nextEvent = found.firstOrNull()
            eventLabel = found.firstOrNull()?.let {
                "${OneHandedLive.eventTimeText(context, it.startMillis)} ${it.title}".trim()
            }.orEmpty()
        }
        if (needs.foreground) {
            foreground = withContext(Dispatchers.IO) { OneHandedLive.foreground(context) }
        }
        if (needs.recent) {
            recentPackages = withContext(Dispatchers.IO) { OneHandedLive.recentPackages(context) }
        }
    }

    suspend fun refreshShortcuts(context: Context, packageName: String) {
        if (shortcutsOf == packageName) return
        shortcuts = withContext(Dispatchers.IO) { OneHandedLive.shortcuts(context, packageName) }
        shortcutsOf = packageName
    }

    /**
     * Fill the state in without asking the phone. Only the render fixture uses this: it draws the
     * ring with every source already answered, which is the frame that shows the slices' glyphs.
     */
    internal fun seed(
        nowPlaying: OneHandedNowPlaying? = null,
        eventLabel: String = "",
        foreground: OneHandedApp? = null,
        events: List<OneHandedEvent> = emptyList(),
    ) {
        this.nowPlaying = nowPlaying
        this.eventLabel = eventLabel
        this.foreground = foreground
        if (events.isNotEmpty()) {
            this.events = events
            this.nextEvent = events.first()
        }
    }

    /** The session moves while the ring is open, so the position slice follows it. */
    suspend fun tick(context: Context) {
        nowPlaying = withContext(Dispatchers.IO) { OneHandedLive.nowPlaying(context) }
    }
}
