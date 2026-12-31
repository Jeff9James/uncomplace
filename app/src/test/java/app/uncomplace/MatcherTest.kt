package app.uncomplace

import app.uncomplace.rules.Clock
import app.uncomplace.rules.Conditions
import app.uncomplace.rules.DeviceState
import app.uncomplace.rules.Field
import app.uncomplace.rules.Filter
import app.uncomplace.rules.MatchOp
import app.uncomplace.rules.Matcher
import app.uncomplace.rules.NotificationEvent
import app.uncomplace.rules.Place
import app.uncomplace.rules.RingerMode
import app.uncomplace.rules.TimeWindow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The phrase groups are the part of BuzzKill people actually write by hand, and the four group
 * types are easy to get subtly wrong: "doesn't contain all of" is not "doesn't contain any of".
 * These tests pin each one to the definition in BuzzKill's own help page.
 */
class MatcherTest {

    private val clock = Clock(now = 1_000_000L, minuteOfDay = 12 * 60, dayOfWeek = 3)

    private fun event(
        title: String = "",
        text: String = "",
        subtext: String = "",
        people: List<String> = emptyList(),
        packageName: String = "com.example.chat",
        appLabel: String = "Chat",
    ) = NotificationEvent(
        packageName = packageName,
        appLabel = appLabel,
        id = 1,
        title = title,
        text = text,
        subtext = subtext,
        people = people,
    )

    private fun phrase(text: String) = Filter.Text(text)

    private fun group(op: MatchOp, vararg children: Filter) = Filter.Words(op, children.toList())

    @Test
    fun `a phrase matches as a substring and ignores case`() {
        assertTrue(phrase("john").matches("John Smith"))
        assertTrue(phrase("Smith").matches("John Smith"))
        assertFalse(phrase("mary").matches("John Smith"))
        assertFalse(Filter.Text("John", caseSensitive = true).matches("john smith"))
    }

    @Test
    fun `contains all of needs every phrase`() {
        val filter = group(MatchOp.AllOf, phrase("john"), phrase("fishing"))
        assertTrue(filter.matches("John is going fishing"))
        assertFalse(filter.matches("John is going home"))
    }

    @Test
    fun `contains any of needs one phrase`() {
        val filter = group(MatchOp.AnyOf, phrase("emergency"), phrase("help"))
        assertTrue(filter.matches("need help now"))
        assertFalse(filter.matches("all quiet"))
    }

    @Test
    fun `doesn't contain all of matches when one phrase is missing`() {
        val filter = group(MatchOp.NotAllOf, phrase("john"), phrase("fishing"))
        assertTrue(filter.matches("John is going home"))
        assertFalse(filter.matches("John is going fishing"))
    }

    @Test
    fun `doesn't contain any of matches when no phrase is there`() {
        val filter = group(MatchOp.NoneOf, phrase("john"), phrase("jane"))
        assertTrue(filter.matches("the group is quiet"))
        assertFalse(filter.matches("jane is here"))
    }

    @Test
    fun `a group of groups reads like the help page example`() {
        // Alarm if it says emergency or help, and it is from the wife or the dad.
        val filter = group(
            MatchOp.AllOf,
            group(MatchOp.AnyOf, phrase("emergency"), phrase("help")),
            group(MatchOp.AnyOf, phrase("Wife"), phrase("Dad")),
        )
        assertTrue(filter.matches("Wife: emergency at home"))
        assertTrue(filter.matches("Dad: can you help"))
        assertFalse(filter.matches("Wife: dinner is ready"))
        assertFalse(filter.matches("Boss: emergency"))
    }

    @Test
    fun `an empty group never matches`() {
        assertFalse(Filter.Words(MatchOp.AllOf, emptyList()).matches("anything"))
        assertFalse(Filter.Words(MatchOp.NoneOf, emptyList()).matches("anything"))
    }

    @Test
    fun `the filter only reads the fields the rule asks for`() {
        val onlyTitle = Conditions(filter = phrase("fishing"), fields = setOf(Field.Title))
        val onlyText = Conditions(filter = phrase("fishing"), fields = setOf(Field.Text))
        val notification = event(title = "John", text = "gone fishing")
        assertFalse(Matcher.matches(onlyTitle, notification, clock, DeviceState()))
        assertTrue(Matcher.matches(onlyText, notification, clock, DeviceState()))
    }

    @Test
    fun `a package condition narrows to that app`() {
        val conditions = Conditions(packages = listOf("com.example.chat"))
        assertTrue(Matcher.matches(conditions, event(), clock, DeviceState()))
        assertFalse(
            Matcher.matches(conditions, event(packageName = "com.other"), clock, DeviceState()),
        )
    }

    @Test
    fun `a contact condition reads the person extras and the title`() {
        val conditions = Conditions(contacts = listOf("Mum"))
        assertTrue(
            Matcher.matches(conditions, event(title = "Mum", text = "call me"), clock, DeviceState()),
        )
        assertTrue(
            Matcher.matches(
                conditions,
                event(title = "Family", people = listOf("Mum")),
                clock,
                DeviceState(),
            ),
        )
        assertFalse(
            Matcher.matches(conditions, event(title = "Family", text = "dinner"), clock, DeviceState()),
        )
    }

    @Test
    fun `a schedule that runs past midnight covers both sides of it`() {
        val quiet = TimeWindow(22 * 60, 6 * 60)
        assertTrue(quiet.contains(23 * 60))
        assertTrue(quiet.contains(1 * 60))
        assertFalse(quiet.contains(12 * 60))

        val daytime = TimeWindow(9 * 60, 17 * 60)
        assertTrue(daytime.contains(12 * 60))
        assertFalse(daytime.contains(18 * 60))
    }

    @Test
    fun `device conditions read the phone`() {
        val silent = Conditions(screenOn = false, ringer = RingerMode.Silent)
        assertTrue(
            Matcher.matches(silent, event(), clock, DeviceState(screenOn = false, ringer = RingerMode.Silent)),
        )
        assertFalse(Matcher.matches(silent, event(), clock, DeviceState(screenOn = true, ringer = RingerMode.Silent)))
    }

    @Test
    fun `a rule with no conditions matches everything`() {
        assertTrue(Matcher.matches(Conditions(), event(title = "anything"), clock, DeviceState()))
    }

    @Test
    fun `is urgent reads the app's own claim, and a notification without one is not urgent`() {
        val onlyUrgent = Conditions(urgent = true)
        val plain = NotificationEvent(packageName = "com.example.chat", appLabel = "Chat", id = 1)
        val claimed = plain.copy(urgent = true)
        assertTrue(Matcher.matches(onlyUrgent, claimed, clock, DeviceState()))
        assertFalse(Matcher.matches(onlyUrgent, plain, clock, DeviceState()))
    }

    @Test
    fun `a timer below a minute matches only a countdown that is really below it`() {
        val below = Conditions(timerBelowMs = 60_000L)
        val base = NotificationEvent(packageName = "com.example.timer", appLabel = "Timer", id = 1)
        assertTrue(Matcher.matches(below, base.copy(timerMs = 30_000L), clock, DeviceState()))
        assertFalse(Matcher.matches(below, base.copy(timerMs = 90_000L), clock, DeviceState()))
        // A notification with no countdown is not a timer at zero: it does not match either way.
        assertFalse(Matcher.matches(below, base, clock, DeviceState()))
        assertFalse(Matcher.matches(Conditions(timerAboveMs = 60_000L), base, clock, DeviceState()))
        assertTrue(Matcher.matches(Conditions(timerAboveMs = 60_000L), base.copy(timerMs = 90_000L), clock, DeviceState()))
    }

    @Test
    fun `a Wi-Fi condition matches the network name, and not being on Wi-Fi is not the same as not knowing`() {
        val onOffice = Conditions(wifi = "office")
        val anything = Conditions(wifiConnected = true)
        val offWifi = Conditions(wifiConnected = false)
        val plain = NotificationEvent(packageName = "com.example.chat", appLabel = "Chat", id = 1)
        val office = DeviceState(wifiSsid = "Office-5G", wifiKnown = true)
        val mobile = DeviceState(wifiSsid = null, wifiKnown = true)
        val unreadable = DeviceState(wifiSsid = null, wifiKnown = false)

        assertTrue(Matcher.matches(onOffice, plain, clock, office))
        assertFalse(Matcher.matches(onOffice, plain, clock, mobile))
        // A name that was never read does not match, and it does not count as "off Wi-Fi" either.
        assertFalse(Matcher.matches(onOffice, plain, clock, unreadable))
        assertTrue(Matcher.matches(anything, plain, clock, office))
        assertTrue(Matcher.matches(offWifi, plain, clock, mobile))
        assertFalse(Matcher.matches(offWifi, plain, clock, unreadable))
    }

    @Test
    fun `a Bluetooth condition reads the connected devices, and an unreadable list matches nothing`() {
        val onCar = Conditions(bluetooth = "car")
        val anyDevice = Conditions(bluetoothConnected = true)
        val none = Conditions(bluetoothConnected = false)
        val plain = NotificationEvent(packageName = "com.example.chat", appLabel = "Chat", id = 1)
        val car = DeviceState(bluetoothNames = listOf("Car Audio"), bluetoothKnown = true)
        val bare = DeviceState(bluetoothNames = emptyList(), bluetoothKnown = true)
        val unreadable = DeviceState(bluetoothNames = emptyList(), bluetoothKnown = false)

        assertTrue(Matcher.matches(onCar, plain, clock, car))
        assertFalse(Matcher.matches(onCar, plain, clock, bare))
        assertFalse(Matcher.matches(onCar, plain, clock, unreadable))
        assertTrue(Matcher.matches(anyDevice, plain, clock, car))
        assertTrue(Matcher.matches(none, plain, clock, bare))
        assertFalse(Matcher.matches(none, plain, clock, unreadable))
    }

    @Test
    fun `a place condition is a circle, and no fix never matches`() {
        // The Gateway of India, and a point about 2.5 km away.
        val gateway = Place(name = "Gateway", latitude = 18.9220, longitude = 72.8347, radiusMetres = 150)
        val near = Conditions(place = gateway)
        val plain = NotificationEvent(packageName = "com.example.chat", appLabel = "Chat", id = 1)
        val inside = DeviceState(latitude = 18.92205, longitude = 72.83475)
        val outside = DeviceState(latitude = 18.9400, longitude = 72.8350)

        assertTrue(Matcher.matches(near, plain, clock, inside))
        assertFalse(Matcher.matches(near, plain, clock, outside))
        assertFalse(Matcher.matches(near, plain, clock, DeviceState()))
        assertTrue(gateway.contains(18.92205, 72.83475))
        assertFalse(gateway.contains(18.9400, 72.8350))
    }
}
