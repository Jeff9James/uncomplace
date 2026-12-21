package app.uncomplace.mini

import android.content.Context
import app.uncomplace.R
import java.util.Locale

/** A mini event's words, and how long they stay. */
internal data class MiniEventWords(
    val title: String,
    val detail: String,
    val progress: Int? = null,
    val shownForMillis: Long,
)

/**
 * The words for a signal. Kept apart from the rules so the rules stay testable without a context,
 * and apart from the sources so a broadcast never has to know how to phrase itself.
 */
internal object MiniEventText {

    fun describe(context: Context, signal: MiniEventSignal): MiniEventWords = when (signal.kind) {
        MiniEventKind.Volume -> volume(context, signal)
        MiniEventKind.ChargingComplete -> MiniEventWords(
            title = context.getString(R.string.mini_charging_complete),
            detail = context.getString(R.string.mini_battery_full, signal.number ?: 100),
            shownForMillis = CHARGING_MILLIS,
        )

        MiniEventKind.BatteryTemperature -> MiniEventWords(
            title = context.getString(
                if (signal.variant == MiniEventVariant.Cool) {
                    R.string.mini_battery_cooled
                } else {
                    R.string.mini_battery_warm
                },
            ),
            detail = context.getString(R.string.mini_celsius, celsius(signal.number ?: 0)),
            shownForMillis = TEMPERATURE_MILLIS,
        )

        MiniEventKind.Usb -> connected(
            context = context,
            on = signal.variant == MiniEventVariant.Connected,
            titleOn = R.string.mini_usb_connected,
            titleOff = R.string.mini_usb_disconnected,
            fallback = R.string.mini_usb_device,
            label = signal.label,
            shownForMillis = DEVICE_MILLIS,
        )

        MiniEventKind.Bluetooth -> connected(
            context = context,
            on = signal.variant == MiniEventVariant.Connected,
            titleOn = R.string.mini_bluetooth_connected,
            titleOff = R.string.mini_bluetooth_disconnected,
            fallback = R.string.mini_bluetooth_device,
            label = signal.label,
            shownForMillis = DEVICE_MILLIS,
        )

        MiniEventKind.Wifi -> MiniEventWords(
            title = context.getString(
                if (signal.variant == MiniEventVariant.Connected) {
                    R.string.mini_wifi_connected
                } else {
                    R.string.mini_wifi_disconnected
                },
            ),
            detail = signal.label,
            shownForMillis = DEVICE_MILLIS,
        )
    }

    private fun volume(context: Context, signal: MiniEventSignal): MiniEventWords =
        when (signal.variant) {
            MiniEventVariant.Silent -> MiniEventWords(
                context.getString(R.string.mini_volume_silent),
                context.getString(R.string.mini_volume_silent_detail),
                shownForMillis = MODE_MILLIS,
            )

            MiniEventVariant.Vibrate -> MiniEventWords(
                context.getString(R.string.mini_volume_vibrate),
                context.getString(R.string.mini_volume_vibrate_detail),
                shownForMillis = MODE_MILLIS,
            )

            MiniEventVariant.Sound -> MiniEventWords(
                context.getString(R.string.mini_volume_sound),
                context.getString(R.string.mini_volume_sound_detail),
                shownForMillis = MODE_MILLIS,
            )

            else -> {
                val percent = (signal.number ?: 0).coerceIn(0, 100)
                MiniEventWords(
                    title = context.getString(R.string.mini_volume_media),
                    detail = context.getString(R.string.mini_percent, percent),
                    progress = percent,
                    shownForMillis = LEVEL_MILLIS,
                )
            }
        }

    private fun connected(
        context: Context,
        on: Boolean,
        titleOn: Int,
        titleOff: Int,
        fallback: Int,
        label: String,
        shownForMillis: Long,
    ): MiniEventWords {
        val detail = when {
            label.isNotBlank() -> label
            on -> context.getString(fallback)
            else -> ""
        }
        return MiniEventWords(
            title = context.getString(if (on) titleOn else titleOff),
            detail = detail,
            shownForMillis = shownForMillis,
        )
    }

    /** Tenths of a degree, as Android reports it, to one decimal. */
    private fun celsius(tenths: Int): String =
        String.format(Locale.getDefault(), "%.1f", tenths / 10f)

    /** The volume panel is on screen for about this long; the notice goes with it. */
    private const val LEVEL_MILLIS = 2_500L
    private const val MODE_MILLIS = 3_500L
    private const val CHARGING_MILLIS = 6_000L
    private const val TEMPERATURE_MILLIS = 6_000L
    private const val DEVICE_MILLIS = 4_500L
}
