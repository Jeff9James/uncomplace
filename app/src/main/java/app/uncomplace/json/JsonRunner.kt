package app.uncomplace.json

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.ThemesetStore

/**
 * Everything a JSON document is allowed to do, done.
 *
 * The runner is the only place a document's actions reach the phone, and every action passes two
 * checks first: it is in the vocabulary (already checked when the document was validated), and
 * the capability it needs was granted to this app by the user and is held by uncomplace. A
 * refused action says so on screen instead of failing silently, because a feature that quietly
 * does nothing is worse than one that says why.
 */
class JsonRunner(
    private val context: Context,
    private val settings: SettingsStore,
    private val themes: ThemesetStore?,
    private val capabilities: Set<String>,
    private val onState: (key: String, value: String) -> Unit = { _, _ -> },
    private val onNavigate: (screen: String) -> Unit = {},
    private val onClose: () -> Unit = {},
) {
    fun run(actions: List<JsonAction>) {
        actions.forEach(::run)
    }

    fun run(action: JsonAction) {
        val needed = action.capability
        if (needed != null && needed.id !in capabilities) {
            toast("Not granted: " + needed.title.lowercase())
            return
        }
        when (action) {
            is JsonAction.Launch -> launch(action.packageName)
            is JsonAction.Open -> open(action.url)
            is JsonAction.OpenSettings -> openSettings(action.screen)
            is JsonAction.ApplyTheme -> {
                val applied = themes?.all()?.firstOrNull { it.id == action.id }
                if (applied == null) {
                    toast("No themeset " + action.id + " on this phone")
                } else {
                    themes.select(applied.id)
                }
            }
            is JsonAction.SetSetting -> applySetting(action.key, action.value)
            is JsonAction.Toast -> toast(action.text)
            is JsonAction.Notify -> notify(action.title, action.body)
            is JsonAction.SetState -> onState(action.key, action.value)
            is JsonAction.Navigate -> onNavigate(action.screen)
            JsonAction.Close -> onClose()
        }
    }

    private fun launch(packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) {
            toast(packageName + " is not installed")
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        start(intent)
    }

    private fun open(url: String) {
        start(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun openSettings(screen: String) {
        val action = when (screen) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "home" -> Settings.ACTION_HOME_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "nfc" -> Settings.ACTION_NFC_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        start(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun applySetting(key: String, value: String) {
        when (key) {
            "wallpaperBlur" -> settings.updateWallpaperBlur(value.toBoolean())
            "widgetsOnHome" -> settings.updateWidgetsOnHome(value.toBoolean())
            "gridColumns" ->
                settings.updateGridColumns(value.toIntOrNull() ?: SettingsStore.COLUMNS_AUTO)
            "iconSizeDp" ->
                settings.updateIconSizeDp(value.toIntOrNull() ?: SettingsStore.DEFAULT_ICON_SIZE)
            "labelLines" ->
                settings.updateLabelLines(value.toIntOrNull() ?: SettingsStore.DEFAULT_LABEL_LINES)
        }
    }

    private fun notify(title: String, body: String) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "JSON apps", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(title.hashCode(), notification)
        }.onFailure { toast("This phone refused the notification") }
    }

    private fun start(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            toast("Nothing on this phone handles that")
        }
    }

    private fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val CHANNEL = "json-apps"
    }
}
