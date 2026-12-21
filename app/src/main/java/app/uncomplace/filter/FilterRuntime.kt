package app.uncomplace.filter

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the filter is doing right now, as the service measured it. The settings page reads this
 * rather than guessing, so a number on screen is a number the overlay actually used.
 */
data class FilterRuntimeState(
    val serviceRunning: Boolean = false,
    val filterActive: Boolean = false,
    val dimPercent: Int = 0,
    val temperatureK: Int = FilterConfig.MAX_KELVIN,
    val redLight: Boolean = false,
    val reason: FilterReason = FilterReason.OFF,
    val foregroundPackage: String? = null,
    val veilOn: Boolean = false,
    val sunriseMinute: Int? = null,
    val sunsetMinute: Int? = null,
    /** The brightness read back from the system, 1 to 255, or null when it could not be read. */
    val systemBrightness: Int? = null,
    /** Epoch millis at which a running sleep timer turns the veil on. */
    val sleepTimerEndsAt: Long? = null,
)

/** One process-wide place for the service to publish what it is doing. */
object FilterRuntime {

    private val _state = MutableStateFlow(FilterRuntimeState())
    val state: StateFlow<FilterRuntimeState> = _state.asStateFlow()

    fun publish(next: FilterRuntimeState) {
        _state.value = next
    }

    fun clear() {
        _state.value = FilterRuntimeState()
    }
}
