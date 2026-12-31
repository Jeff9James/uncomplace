package app.uncomplace.rules

/**
 * Does this rule's conditions hold for this notification, now?
 *
 * Every condition is a filter that can only narrow: a null means "do not care". A rule whose
 * conditions are all null matches everything, which is the "mute everything between 10pm and 6am"
 * rule.
 */
object Matcher {

    fun matches(conditions: Conditions, event: NotificationEvent, clock: Clock, device: DeviceState): Boolean {
        if (conditions.packages.isNotEmpty() && event.packageName !in conditions.packages) return false
        if (event.packageName in conditions.excludePackages) return false

        if (conditions.schedule != null && !conditions.schedule.contains(clock.minuteOfDay)) return false
        if (conditions.days.isNotEmpty() && clock.dayOfWeek !in conditions.days) return false

        conditions.screenOn?.let { if (it != device.screenOn) return false }
        conditions.dnd?.let { if (it != device.dnd) return false }
        conditions.ringer?.let { if (it != device.ringer) return false }
        conditions.charging?.let { if (it != device.charging) return false }
        conditions.headphones?.let { if (it != device.headphones) return false }
        conditions.mediaPlaying?.let { if (it != device.mediaPlaying) return false }
        conditions.orientation?.let { if (it != device.orientation) return false }
        conditions.batteryBelow?.let { if (device.battery >= it) return false }

        // Wi-Fi, Bluetooth and place. Each of these can be unreadable - no permission, no fix, a
        // radio that is off - and an unreadable state never satisfies a condition. A rule that
        // asks to mute only on the office Wi-Fi must not fire everywhere because the name was
        // missing; the rule row says why it cannot be judged instead.
        conditions.wifiConnected?.let { wanted ->
            if (!device.wifiKnown) return false
            if ((device.wifiSsid != null) != wanted) return false
        }
        conditions.wifi?.let { name ->
            val ssid = device.wifiSsid ?: return false
            if (!ssid.contains(name, ignoreCase = true)) return false
        }
        conditions.bluetoothConnected?.let { wanted ->
            if (!device.bluetoothKnown) return false
            if (device.bluetoothNames.isNotEmpty() != wanted) return false
        }
        conditions.bluetooth?.let { name ->
            if (!device.bluetoothKnown) return false
            if (device.bluetoothNames.none { it.contains(name, ignoreCase = true) }) return false
        }
        conditions.place?.let { place ->
            val latitude = device.latitude ?: return false
            val longitude = device.longitude ?: return false
            if (!place.contains(latitude, longitude)) return false
        }

        conditions.category?.let {
            if (!event.category.equals(it, ignoreCase = true)) return false
        }
        conditions.ongoing?.let { if (it != event.ongoing) return false }
        conditions.clearable?.let { if (it != event.clearable) return false }
        conditions.groupSummary?.let { if (it != event.groupSummary) return false }
        conditions.hasReply?.let { if (it != event.hasReply) return false }
        conditions.onlyOnUpdate?.let { if (it != event.isUpdate) return false }
        conditions.urgent?.let { if (it != event.urgent) return false }
        conditions.timerBelowMs?.let { limit ->
            val left = event.timerMs ?: return false
            if (left >= limit) return false
        }
        conditions.timerAboveMs?.let { limit ->
            val left = event.timerMs ?: return false
            if (left <= limit) return false
        }

        if (conditions.contacts.isNotEmpty() && !fromOneOf(conditions.contacts, event)) return false

        val filter = conditions.filter
        if (filter != null && !filter.matches(event.haystack(conditions.fields))) return false

        return true
    }

    /**
     * Per-contact rules. A messaging notification carries its sender in the person extras when
     * the app sets them, and otherwise in the title, so both are read. This is the honest limit:
     * an app that puts the group name in the title and the sender nowhere gives the rules nothing
     * to match a contact on.
     */
    fun fromOneOf(contacts: List<String>, event: NotificationEvent): Boolean {
        val names = buildList {
            addAll(event.people)
            add(event.title)
            add(event.subtext)
        }.filter { it.isNotBlank() }
        return contacts.any { contact ->
            contact.isNotBlank() && names.any { it.contains(contact, ignoreCase = true) }
        }
    }
}
