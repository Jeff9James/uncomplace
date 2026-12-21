package app.uncomplace

import app.uncomplace.mini.ChargingRule
import app.uncomplace.mini.ConnectionRule
import app.uncomplace.mini.MiniEventKind
import app.uncomplace.mini.MiniEventVariant
import app.uncomplace.mini.Ringer
import app.uncomplace.mini.TemperatureRule
import app.uncomplace.mini.VolumeRule
import app.uncomplace.mini.percentOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The rules behind the six mini events: which fact turns into a notice, and which one does not.
 *
 * No Robolectric and no context: a rule that needs the phone to answer is a rule that cannot be
 * tested, and these are the part of the feature that can be wrong silently.
 */
class MiniEventRulesTest {

    // The volume mode indicator.

    @Test
    fun aRingerModeThatDidNotChangeSaysNothing() {
        val rule = VolumeRule()
        rule.seed(Ringer.NORMAL)
        assertNull(rule.ringerMode(Ringer.NORMAL))
    }

    @Test
    fun eachRingerModeIsItsOwnNoticeOnce() {
        val rule = VolumeRule()
        rule.seed(Ringer.NORMAL)

        val silent = rule.ringerMode(Ringer.SILENT)
        assertEquals(MiniEventKind.Volume, silent?.kind)
        assertEquals(MiniEventVariant.Silent, silent?.variant)
        assertNull("the same mode twice is one event", rule.ringerMode(Ringer.SILENT))

        assertEquals(MiniEventVariant.Vibrate, rule.ringerMode(Ringer.VIBRATE)?.variant)
        assertEquals(MiniEventVariant.Sound, rule.ringerMode(Ringer.NORMAL)?.variant)
    }

    @Test
    fun theMediaStreamsLevelIsAPercentageAndAnotherStreamIsNotNews() {
        val rule = VolumeRule()

        val level = rule.streamVolume(stream = 3, level = 8, max = 15)
        assertEquals(MiniEventVariant.Level, level?.variant)
        assertEquals(53, level?.number)
        assertNull("the same level twice is one event", rule.streamVolume(3, 8, 15))
        assertNull("the ring stream is not the media stream", rule.streamVolume(2, 8, 15))
    }

    @Test
    fun aLevelIsClampedToItsMaximum() {
        val rule = VolumeRule()
        assertEquals(100, rule.streamVolume(3, 40, 15)?.number)
        assertEquals(0, rule.streamVolume(3, -2, 15)?.number)
    }

    @Test
    fun aMaxThatIsNotThereDoesNotDivide() {
        assertEquals(0, percentOf(5, 0))
        assertEquals(0, percentOf(5, -1))
        assertEquals(50, percentOf(5, 10))
    }

    // Charging complete.

    @Test
    fun chargingIsNotCompleteUntilTheBatterySaysSo() {
        val rule = ChargingRule()
        assertNull("nothing plugged in", rule.battery(status = 3, plugged = 0, percent = 40))
        assertNull("still charging at 80", rule.battery(status = 2, plugged = 1, percent = 80))
    }

    @Test
    fun fullStatusAnnouncesOncePerCharge() {
        val rule = ChargingRule()
        assertNull(rule.battery(status = 2, plugged = 1, percent = 99))

        val complete = rule.battery(status = 5, plugged = 1, percent = 100)
        assertEquals(MiniEventKind.ChargingComplete, complete?.kind)
        assertEquals(MiniEventVariant.Complete, complete?.variant)
        assertEquals(100, complete?.number)

        assertNull("a phone held at full stays quiet", rule.battery(5, 1, 100))

        rule.battery(3, 0, 100)
        assertEquals(
            "the next charge ends with its own notice",
            100,
            rule.battery(5, 1, 100)?.number,
        )
    }

    @Test
    fun aDeviceThatStopsAt100WithoutReportingFullStillCounts() {
        val rule = ChargingRule()
        assertEquals(100, rule.battery(status = 4, plugged = 2, percent = 100)?.number)
    }

    // Battery temperature.

    @Test
    fun aWarmBatteryIsAnnouncedOnceAndItsCoolingIsAnnouncedToo() {
        val rule = TemperatureRule()
        rule.seed(35f)

        assertNull("39.9 is not warm", rule.temperature(39.9f, nowMillis = 1_000))

        val hot = rule.temperature(40.0f, nowMillis = 2_000)
        assertEquals(MiniEventVariant.Hot, hot?.variant)
        assertEquals(400, hot?.number)

        assertNull("41 is the same warm", rule.temperature(41.0f, nowMillis = 3_000))
        assertNull("between the two thresholds nothing changes", rule.temperature(38.5f, 4_000))

        val cool = rule.temperature(37.9f, nowMillis = 5_000)
        assertEquals(MiniEventVariant.Cool, cool?.variant)
        assertEquals(379, cool?.number)

        assertNull("cool is said once", rule.temperature(37.0f, 6_000))
    }

    @Test
    fun aBatteryThatStaysWarmSaysSoAgainNoMoreOftenThanTheWindow() {
        val rule = TemperatureRule()
        assertEquals(MiniEventVariant.Hot, rule.temperature(41f, nowMillis = 0)?.variant)
        assertNull(rule.temperature(41f, nowMillis = 60_000))
        assertEquals(
            MiniEventVariant.Hot,
            rule.temperature(41f, nowMillis = TemperatureRule.HOT_REPEAT_MILLIS)?.variant,
        )
    }

    @Test
    fun aBatteryThatStartsWarmDoesNotAnnounceItselfOnTheFirstReading() {
        val rule = TemperatureRule()
        rule.seed(42f)
        assertNull(rule.temperature(42f, nowMillis = 1_000))
        assertEquals(MiniEventVariant.Cool, rule.temperature(37f, nowMillis = 2_000)?.variant)
    }

    // Bluetooth, Wi-Fi and USB share one rule.

    @Test
    fun aConnectionIsAnnouncedOnTheChangeNotOnTheState() {
        val rule = ConnectionRule(MiniEventKind.Bluetooth)
        rule.seed(false)

        val connected = rule.changed(on = true, label = "WH-1000XM4", nowMillis = 1_000)
        assertEquals(MiniEventKind.Bluetooth, connected?.kind)
        assertEquals(MiniEventVariant.Connected, connected?.variant)
        assertEquals("WH-1000XM4", connected?.label)

        assertNull("already connected", rule.changed(true, "WH-1000XM4", nowMillis = 2_000))
    }

    @Test
    fun aConnectionThatFlapsInsideTheWindowIsOneEvent() {
        val rule = ConnectionRule(MiniEventKind.Wifi, debounceMillis = 3_000)
        rule.seed(false)

        assertEquals(
            MiniEventVariant.Connected,
            rule.changed(true, "Home", nowMillis = 1_000)?.variant,
        )
        assertNull("dropped a second later: a flap", rule.changed(false, "", nowMillis = 2_000))
        assertNull("and back again inside the window", rule.changed(true, "Home", nowMillis = 3_000))

        val later = rule.changed(false, "", nowMillis = 20_000)
        assertEquals(MiniEventVariant.Disconnected, later?.variant)
    }

    @Test
    fun aUsbDeviceIsOneNoticeForTheAttachAndOneForTheRemoval() {
        val rule = ConnectionRule(MiniEventKind.Usb, debounceMillis = 2_000)
        rule.seed(false)

        assertEquals(MiniEventVariant.Connected, rule.changed(true, "SanDisk", 1_000)?.variant)
        assertNull(rule.changed(true, "SanDisk", 1_200))
        assertEquals(MiniEventVariant.Disconnected, rule.changed(false, "SanDisk", 9_000)?.variant)
    }
}
