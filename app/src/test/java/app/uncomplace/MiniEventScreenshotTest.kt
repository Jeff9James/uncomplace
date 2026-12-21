package app.uncomplace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.uncomplace.mini.MiniEvent
import app.uncomplace.mini.MiniEventKind
import app.uncomplace.mini.MiniEventNotice
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The six mini events, rendered by the code the phone runs.
 *
 * The words are the ones the string resources carry, so a notice that reads badly here reads
 * badly on the phone. The screenshot is the only place this component can be seen without a
 * device: nothing on main draws it yet.
 *
 *     ./gradlew testDebugUnitTest --tests '*MiniEventScreenshotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
class MiniEventScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theSixMiniEvents() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        MiniEventNotice(
                            MiniEvent(
                                id = 1,
                                kind = MiniEventKind.Volume,
                                title = "Media volume",
                                detail = "40%",
                                progress = 40,
                                postedAtMillis = 0L,
                                shownForMillis = 2_500L,
                            ),
                            Modifier.width(300.dp),
                        )
                        MiniEventNotice(
                            MiniEvent(
                                id = 2,
                                kind = MiniEventKind.Volume,
                                title = "Vibrate",
                                detail = "Ringer on vibrate",
                                progress = null,
                                postedAtMillis = 0L,
                                shownForMillis = 3_500L,
                            ),
                            Modifier.width(300.dp),
                        )
                        MiniEventNotice(
                            MiniEvent(
                                id = 3,
                                kind = MiniEventKind.ChargingComplete,
                                title = "Charging complete",
                                detail = "Battery at 100%",
                                progress = null,
                                postedAtMillis = 0L,
                                shownForMillis = 6_000L,
                            ),
                            Modifier.width(300.dp),
                        )
                        MiniEventNotice(
                            MiniEvent(
                                id = 4,
                                kind = MiniEventKind.BatteryTemperature,
                                title = "Battery warm",
                                detail = "41.2 °C",
                                progress = null,
                                postedAtMillis = 0L,
                                shownForMillis = 6_000L,
                            ),
                            Modifier.width(300.dp),
                        )
                        MiniEventNotice(
                            MiniEvent(
                                id = 5,
                                kind = MiniEventKind.Bluetooth,
                                title = "Bluetooth connected",
                                detail = "WH-1000XM4",
                                progress = null,
                                postedAtMillis = 0L,
                                shownForMillis = 4_500L,
                            ),
                            Modifier.width(300.dp),
                        )
                        MiniEventNotice(
                            MiniEvent(
                                id = 6,
                                kind = MiniEventKind.Wifi,
                                title = "Wi-Fi connected",
                                detail = "Home",
                                progress = null,
                                postedAtMillis = 0L,
                                shownForMillis = 4_500L,
                            ),
                            Modifier.width(300.dp),
                        )
                        MiniEventNotice(
                            MiniEvent(
                                id = 7,
                                kind = MiniEventKind.Usb,
                                title = "USB connected",
                                detail = "SanDisk Ultra",
                                progress = null,
                                postedAtMillis = 0L,
                                shownForMillis = 4_500L,
                            ),
                            Modifier.width(300.dp),
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/mini-events.png")
    }
}
