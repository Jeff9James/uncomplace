package app.uncomplace.flow

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import android.view.accessibility.AccessibilityEvent

/**
 * The only component that can do the things a launcher cannot: press the system's own Back, Home
 * and Recents, take a screenshot, scroll another app, and see which app came to the front.
 *
 * It reads no screen content. It listens for two things, which is what the Play policy line on the
 * store listing has to be able to say truthfully: which window changed, and that text was
 * selected (the moment a copy probably happened, so the clipboard can be read once). Nothing it
 * sees leaves the phone.
 */
class FlowAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    // The lock screen tab. It is drawn by this service because an accessibility overlay is the
    // only window type that can sit over the keyguard, and one service holds that capability for
    // the whole app: a second one would be a second permission grant on the phone.
    private val lockTab by lazy { app.uncomplace.lock.LockTab(this) }
    private var clipboardPoll: Runnable? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> report(FlowEvent(FlowEvent.SCREEN, state = "off"))
                Intent.ACTION_SCREEN_ON -> report(FlowEvent(FlowEvent.SCREEN, state = "on"))
                Intent.ACTION_USER_PRESENT -> report(FlowEvent(FlowEvent.SCREEN, state = "unlock"))
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        FlowRuntime.attach(this)
        lockTab.attach()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        // Target 36 on an Android 14 phone: a receiver of the service's own has to say whether
        // it is exported. Nothing outside this app sends these; the system does.
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val packageName = event.packageName?.toString().orEmpty()
                if (packageName.isBlank() || packageName == this.packageName) return
                if (packageName != FlowRuntime.foregroundPackage) {
                    FlowRuntime.setForeground(packageName)
                    report(FlowEvent(FlowEvent.APP, packageName = packageName))
                }
                // A window change is the moment the keyguard's state may have changed, so the
                // lock tab re-checks it then rather than polling.
                lockTab.refresh()
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED -> {
                // A selection changing is the moment before a copy. Waiting a beat and reading the
                // clipboard once is cheaper than polling it all day.
                clipboardPoll?.let { handler.removeCallbacks(it) }
                val poll = Runnable { recordClipboard() }
                clipboardPoll = poll
                handler.postDelayed(poll, CLIPBOARD_DELAY_MS)
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        lockTab.detach()
        clipboardPoll?.let { handler.removeCallbacks(it) }
        clipboardPoll = null
        runCatching { unregisterReceiver(screenReceiver) }
        FlowRuntime.detach(this)
    }

    private fun recordClipboard() {
        val history = ClipboardHistory(this)
        if (!history.enabled) return
        val manager = getSystemService(ClipboardManager::class.java) ?: return
        val clip = manager.primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
        history.record(text)
    }

    private fun report(event: FlowEvent) {
        FlowRuntime.dispatch(this, event)
    }

    private companion object {
        const val CLIPBOARD_DELAY_MS = 400L
    }
}

/**
 * The one trigger that cannot come from a service that is already running: a device that just
 * booted has nothing of ours in memory yet.
 */
class FlowBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        FlowRuntime.dispatch(context, FlowEvent(FlowEvent.BOOT))
    }
}
