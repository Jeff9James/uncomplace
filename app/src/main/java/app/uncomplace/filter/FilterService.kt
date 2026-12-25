package app.uncomplace.filter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.uncomplace.MainActivity
import app.uncomplace.flow.FlowRuntime
import app.uncomplace.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * The screen filter itself: one dimming window, the veil, the floating button, the sensors, the
 * schedules and the notification that switches it all.
 *
 * It is a foreground service because the overlay has to outlive the launcher's own screen, and it
 * publishes what it is doing to [FilterRuntime] so the settings page can show the real numbers
 * instead of the ones it asked for.
 */
class FilterService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var store: FilterStore
    private lateinit var veil: VeilController
    private lateinit var sensors: SensorWatch

    private var overlay: FilterOverlayView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var sunTimes: SunTimes? = null
    private var sunDay: LocalDate? = null
    private var foregroundPackage: String? = null
    private var applied: ActiveFilter = ActiveFilter.Off
    private var brightnessBefore: Int? = null
    private var lastWrittenBrightness: Int? = null
    private var lastNotificationText: String? = null
    private var pocketVeil = false

    private val handler = Handler(Looper.getMainLooper())

    /**
     * The refresh that happens at a moment rather than because something changed: the next
     * schedule boundary, or the next sunrise or sunset. One shot, rescheduled to the following
     * boundary when it runs, so a phone with no schedule running has no timer at all.
     */
    private val boundary = Runnable { refreshNow() }

    override fun onBind(intent: Intent?): IBinder? = null

    // A setting changed: the filter's own preferences are the event, so nothing has to ask again.
    private val configListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            handler.post { refreshNow() }
        }

    // The app in front changed, from the accessibility service's window changes.
    private val foregroundListener: (String?) -> Unit = { packageName ->
        handler.post {
            foregroundPackage = packageName
            refreshNow()
        }
    }

    // The screen went off or came back: a schedule and a screen-state rule both care.
    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT ->
                    handler.post { refreshNow() }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        store = FilterStore(this)
        veil = VeilController(this, windowManager) { showing -> if (!showing) pocketVeil = false }
        sensors = SensorWatch(
            context = this,
            onShake = ::onShake,
            onPocketChanged = ::onPocketChanged,
        )
        createChannel()
        startForegroundWithNotification(buildNotification(ActiveFilter.Off))
        sensors.start(store.config.shakeToDisable, store.config.pocketMode)
        veil.showBubble(store.config.veil.floatingButton)
        getSharedPreferences(FilterStore.PREFS, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(configListener)
        FlowRuntime.addForegroundListener(foregroundListener)
        val screenFilter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            screenReceiver,
            screenFilter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refreshNow()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> toggleFilter()
            ACTION_DIM_UP -> nudgeDim(+STEP_DIM)
            ACTION_DIM_DOWN -> nudgeDim(-STEP_DIM)
            ACTION_DIM_UP_BIG -> nudgeDim(+FilterConfig.DIM_STEP_BIG)
            ACTION_DIM_DOWN_BIG -> nudgeDim(-FilterConfig.DIM_STEP_BIG)
            ACTION_VEIL -> if (veil.isShowing) veil.hide() else veil.show(store.config.veil, false)
            ACTION_UNVEIL -> veil.hide()
            ACTION_SLEEP_TIMER -> veil.startSleepTimer(store.config.veil.sleepTimerMinutes)
            ACTION_REFRESH -> Unit
        }
        refreshNow()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(boundary)
        runCatching {
            getSharedPreferences(FilterStore.PREFS, Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(configListener)
            unregisterReceiver(screenReceiver)
        }
        FlowRuntime.removeForegroundListener(foregroundListener)
        sensors.stop()
        veil.release()
        ShadeDim.clear()
        removeOverlay()
        restoreBrightness()
        FilterRuntime.clear()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- the loop

    /**
     * A change happened: a setting, the screen, the app in front, or a boundary. Read the config,
     * work out what applies now, draw it, and arm the next boundary.
     */
    private fun refreshNow() {
        refresh()
        armBoundary()
    }

    /**
     * The one shot that a filter on a schedule needs: it has to act at the minute it starts and
     * the minute it ends. Nothing else here is on a clock; with no enabled schedule this arms
     * nothing.
     */
    private fun armBoundary() {
        handler.removeCallbacks(boundary)
        val config = store.config
        if (!config.enabled || !ScheduleEngine.hasEnabledSchedule(config.schedules)) return
        val now = LocalDateTime.now()
        val minuteOfDay = now.hour * 60 + now.minute
        var soonest: Int? = null
        config.schedules.filter { it.enabled }.forEach { schedule ->
            listOfNotNull(
                ScheduleEngine.startMinute(schedule, sunTimes),
                ScheduleEngine.endMinute(schedule, sunTimes),
            ).forEach { minute ->
                var ahead = minute - minuteOfDay
                if (ahead <= 0) ahead += 1440
                if (soonest == null || ahead < soonest!!) soonest = ahead
            }
        }
        val minutes = soonest ?: return
        val delayMs = (minutes * 60_000L) - (now.second * 1_000L) - (now.nano / 1_000_000L)
        handler.postDelayed(boundary, delayMs.coerceIn(1_000L, 24L * 60L * 60_000L))
    }

    private fun refresh() {
        val config = store.config
        ensureSun(config)

        if (foregroundPackage == null) foregroundPackage = FlowRuntime.foregroundPackage
        val active = AppRuleEngine.effective(
            config = config,
            foregroundPackage = foregroundPackage,
            at = LocalDateTime.now(),
            sun = sunTimes,
        )
        applied = active
        renderOverlay(active)
        applyBrightness(active, config)
        publish(active, config)

        val text = notificationText(active, config)
        if (text != lastNotificationText) {
            lastNotificationText = text
            notify(buildNotification(active))
            // The home-screen widget and the tile say the same thing as the notification, so
            // they are brought up to date at the same moment rather than on their own clocks.
            FilterWidgetProvider.refresh(this, active, config)
        }
    }

    private fun ensureSun(config: FilterConfig) {
        val needsSun = config.schedules.any { it.enabled && it.kind == ScheduleKind.SUN }
        if (!needsSun) {
            sunTimes = null
            sunDay = null
            return
        }
        val today = LocalDate.now()
        if (sunTimes != null && sunDay == today) return
        val position = lastKnownPosition()
        if (position == null) {
            sunTimes = null
            return
        }
        val offset = ZonedDateTime.now().offset.totalSeconds / 60
        sunTimes = SolarTimes.forDate(today, position.first, position.second, offset)
        sunDay = today
    }

    private fun lastKnownPosition(): Pair<Double, Double>? {
        if (!FilterPermissions.canReadLocation(this)) return null
        val manager = getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        for (provider in providers) {
            val location = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            if (location != null) return location.latitude to location.longitude
        }
        return null
    }

    /**
     * Which app is in front, through usage access. It is polled rather than listened to because
     * Android offers no callback for it, and two seconds is fast enough for a rule that decides
     * whether a filter is on.
     */
    private fun currentForegroundPackage(): String? {
        if (!FilterPermissions.hasUsageAccess(this)) return null
        val usage = getSystemService(android.app.usage.UsageStatsManager::class.java) ?: return null
        val now = System.currentTimeMillis()
        val events = runCatching { usage.queryEvents(now - USAGE_WINDOW_MS, now) }.getOrNull()
            ?: return null
        var last: String? = null
        val event = android.app.usage.UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) {
                last = event.packageName
            }
        }
        return last
    }

    // ---------------------------------------------------------------- the overlay

    private fun renderOverlay(active: ActiveFilter) {
        // When the shade is dimmed too, the accessibility service paints the whole screen: its
        // window is the only one drawn above the shade. The ordinary overlay stands down, or the
        // screen would be dimmed twice.
        if (store.config.dimShade && ShadeDim.isAttached) {
            removeOverlay()
            ShadeDim.publish(
                active = active.active,
                dimPercent = active.dimPercent,
                tintColor = ColorTemperature.tintColor(store.config),
                tintAlpha = (ColorTemperature.tintAmount(store.config) * ColorTemperature.MAX_TINT_ALPHA)
                    .toInt(),
            )
            return
        }
        ShadeDim.clear()
        if (!active.active) {
            removeOverlay()
            return
        }
        if (!FilterPermissions.canDrawOverlays(this)) {
            removeOverlay()
            return
        }
        val view = overlay ?: createOverlay() ?: return
        view.render(
            store.config.copy(
                dimPercent = active.dimPercent,
                temperatureK = active.temperatureK,
                redLight = active.redLight,
            ),
        )
    }

    private fun createOverlay(): FilterOverlayView? {
        val view = FilterOverlayView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val added = runCatching { windowManager.addView(view, params) }.isSuccess
        if (!added) return null
        overlay = view
        overlayParams = params
        return view
    }

    private fun removeOverlay() {
        overlay?.let { runCatching { windowManager.removeView(it) } }
        overlay = null
        overlayParams = null
    }

    private fun applyBrightness(active: ActiveFilter, config: FilterConfig) {
        if (!config.applyBrightness) {
            restoreBrightness()
            return
        }
        if (!active.active) {
            restoreBrightness()
            return
        }
        if (!FilterPermissions.canWriteSettings(this)) return
        val level = config.brightnessLevel.coerceIn(FilterConfig.MIN_BRIGHTNESS, FilterConfig.MAX_BRIGHTNESS)
        if (level == lastWrittenBrightness) return
        if (brightnessBefore == null) brightnessBefore = FilterPermissions.readSystemBrightness(this)
        if (FilterPermissions.writeSystemBrightness(this, level)) {
            lastWrittenBrightness = level
        }
    }

    private fun restoreBrightness() {
        val previous = brightnessBefore ?: return
        if (FilterPermissions.canWriteSettings(this)) {
            FilterPermissions.writeSystemBrightness(this, previous)
        }
        brightnessBefore = null
        lastWrittenBrightness = null
    }

    // ---------------------------------------------------------------- the sensors

    private fun onShake() {
        val config = store.config
        if (!config.shakeToDisable) return
        if (!config.enabled && !config.manualOverride) return
        store.update { it.copy(enabled = false, manualOverride = false) }
        refresh()
    }

    private fun onPocketChanged(near: Boolean) {
        val config = store.config
        if (!config.pocketMode) return
        if (near) {
            pocketVeil = true
            veil.show(config.veil, dim = false)
        } else if (pocketVeil) {
            pocketVeil = false
            veil.hide()
        }
    }

    // ---------------------------------------------------------------- actions

    private fun toggleFilter() {
        val config = store.config
        if (config.enabled) {
            store.update { it.copy(enabled = false, manualOverride = false) }
        } else {
            val schedulesOn = ScheduleEngine.hasEnabledSchedule(config.schedules)
            store.update { it.copy(enabled = true, manualOverride = schedulesOn) }
        }
        refresh()
    }

    private fun nudgeDim(delta: Int) {
        store.update { it.withDim(it.dimPercent + delta) }
        refresh()
    }

    // ---------------------------------------------------------------- notification

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.filter_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.filter_channel_description)
                setShowBadge(false)
            },
        )
    }

    private fun startForegroundWithNotification(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun notify(notification: Notification) {
        if (!FilterPermissions.canPostNotifications(this)) return
        runCatching {
            getSystemService(NotificationManager::class.java)
                ?.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(active: ActiveFilter): Notification {
        val config = store.config
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.filter_notification_title))
            .setContentText(notificationText(active, config))
            .setOngoing(true)
            .setProgress(100, config.dimPercent.coerceIn(0, 100), false)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .addAction(0, getString(R.string.filter_action_dim_down), serviceIntent(ACTION_DIM_DOWN, 1))
            .addAction(0, getString(R.string.filter_action_dim_up), serviceIntent(ACTION_DIM_UP, 2))
            .addAction(
                0,
                getString(R.string.filter_action_toggle),
                serviceIntent(ACTION_TOGGLE, 3),
            )
            .addAction(0, getString(R.string.filter_action_veil), serviceIntent(ACTION_VEIL, 4))
        // The system's action row stops at three buttons, and the reference layout has five in one
        // row, so the controls are drawn by us. The actions above stay for anything that reads
        // them without drawing them, such as a watch.
        builder.setCustomContentView(notificationControls(config))
        if (config.veil.sleepTimerMinutes > 0) {
            builder.addAction(
                0,
                resources.getQuantityString(
                    R.plurals.filter_action_sleep_timer,
                    config.veil.sleepTimerMinutes,
                    config.veil.sleepTimerMinutes,
                ),
                serviceIntent(ACTION_SLEEP_TIMER, 5),
            )
        }
        return builder.build()
    }

    /**
     * The notification's own row: two step sizes on each side of the power switch, and the level
     * bar above them. Big steps are ten points, small steps are one, so the number the bar shows
     * is reachable exactly and quickly.
     */
    private fun notificationControls(config: FilterConfig): android.widget.RemoteViews {
        val views = android.widget.RemoteViews(packageName, R.layout.filter_notification)
        views.setProgressBar(R.id.filter_notification_level, 100, config.dimPercent.coerceIn(0, 100), false)
        views.setTextViewText(R.id.filter_notification_percent, config.dimPercent.coerceIn(0, 100).toString() + "%")
        views.setOnClickPendingIntent(R.id.filter_notification_down_big, serviceIntent(ACTION_DIM_DOWN_BIG, 11))
        views.setOnClickPendingIntent(R.id.filter_notification_down_small, serviceIntent(ACTION_DIM_DOWN, 12))
        views.setOnClickPendingIntent(R.id.filter_notification_power, serviceIntent(ACTION_TOGGLE, 13))
        views.setOnClickPendingIntent(R.id.filter_notification_up_small, serviceIntent(ACTION_DIM_UP, 14))
        views.setOnClickPendingIntent(R.id.filter_notification_up_big, serviceIntent(ACTION_DIM_UP_BIG, 15))
        return views
    }

    private fun serviceIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, FilterService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * The line under the title, built from the values in force. Nothing here is a placeholder:
     * the percentage is the dim layer's alpha and the kelvin is the tint's colour temperature.
     */
    private fun notificationText(active: ActiveFilter, config: FilterConfig): String = when {
        !FilterPermissions.canDrawOverlays(this) -> getString(R.string.filter_state_no_overlay)
        active.reason == FilterReason.APP_IGNORE -> getString(R.string.filter_state_ignored)
        active.active -> getString(
            R.string.filter_state_active,
            active.dimPercent,
            active.temperatureK,
        )

        config.enabled -> getString(R.string.filter_state_waiting)
        else -> getString(R.string.filter_state_off)
    }

    // ---------------------------------------------------------------- runtime state

    private fun publish(active: ActiveFilter, config: FilterConfig) {
        FilterRuntime.publish(
            FilterRuntimeState(
                serviceRunning = true,
                filterActive = active.active,
                dimPercent = active.dimPercent,
                temperatureK = active.temperatureK,
                redLight = active.redLight,
                reason = active.reason,
                foregroundPackage = foregroundPackage,
                veilOn = veil.isShowing,
                sunriseMinute = sunTimes?.sunriseMinute,
                sunsetMinute = sunTimes?.sunsetMinute,
                systemBrightness = FilterPermissions.readSystemBrightness(this),
                sleepTimerEndsAt = veil.sleepTimerEndsAt(),
            ),
        )
    }

    companion object {
        const val ACTION_START = "app.uncomplace.filter.START"
        const val ACTION_TOGGLE = "app.uncomplace.filter.TOGGLE"
        const val ACTION_DIM_UP = "app.uncomplace.filter.DIM_UP"
        const val ACTION_DIM_DOWN = "app.uncomplace.filter.DIM_DOWN"
        const val ACTION_DIM_UP_BIG = "app.uncomplace.filter.DIM_UP_BIG"
        const val ACTION_DIM_DOWN_BIG = "app.uncomplace.filter.DIM_DOWN_BIG"
        const val ACTION_VEIL = "app.uncomplace.filter.VEIL"
        const val ACTION_UNVEIL = "app.uncomplace.filter.UNVEIL"
        const val ACTION_SLEEP_TIMER = "app.uncomplace.filter.SLEEP_TIMER"
        const val ACTION_REFRESH = "app.uncomplace.filter.REFRESH"

        private const val CHANNEL_ID = "filter"
        private const val NOTIFICATION_ID = 41
        private const val USAGE_WINDOW_MS = 5_000L
        const val STEP_DIM = FilterConfig.DIM_STEP

        /** Time on the notification, e.g. 22:14, from the sun times that are in force. */
        val CLOCK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, FilterService::class.java).setAction(ACTION_START),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FilterService::class.java))
        }

        fun toggle(context: Context) {
            val config = FilterStore.read(context)
            val next = config.copy(enabled = !config.enabled, manualOverride = false)
            FilterStore.write(context, next)
            when {
                next.enabled -> start(context)
                FilterRuntime.state.value.serviceRunning -> send(context, ACTION_REFRESH)
                else -> Unit
            }
        }

        fun nudgeDim(context: Context, delta: Int) {
            val config = FilterStore.read(context)
            FilterStore.write(context, config.withDim(config.dimPercent + delta))
            if (FilterRuntime.state.value.serviceRunning) send(context, ACTION_REFRESH)
        }

        /** Sets the dim outright, which is what the widget's buttons and the tile use. */
        fun setDim(context: Context, percent: Int) {
            FilterStore.write(context, FilterStore.read(context).withDim(percent))
            if (FilterRuntime.state.value.serviceRunning) send(context, ACTION_REFRESH)
        }

        fun showVeil(context: Context) {
            start(context)
            send(context, ACTION_VEIL)
        }

        fun hideVeil(context: Context) {
            send(context, ACTION_UNVEIL)
        }

        fun startSleepTimer(context: Context) {
            start(context)
            send(context, ACTION_SLEEP_TIMER)
        }

        /** True when the filter should be running at all, which the boot receiver asks. */
        fun shouldRun(config: FilterConfig): Boolean =
            config.enabled || config.veil.floatingButton || config.pocketMode ||
                ScheduleEngine.hasEnabledSchedule(config.schedules)

        private fun send(context: Context, action: String) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, FilterService::class.java).setAction(action),
                )
            }
        }

        /** Formats a minute of the day the way a clock reads, for the sun times on screen. */
        fun clockLabel(minute: Int?): String? =
            minute?.let { "%02d:%02d".format(it / 60, it % 60) }

        /** Reads the brightness the system reports, so the UI shows a real number. */
        fun systemBrightnessLabel(context: Context): String? =
            FilterPermissions.readSystemBrightness(context)?.let { "$it/255" }

        /** Whether the overlay permission is in place, so a screen can say so plainly. */
        fun overlayReady(context: Context): Boolean = Settings.canDrawOverlays(context)
    }
}
