package app.uncomplace.rules

/**
 * The one rule worth having on the first day: mute one app, for ten minutes, and be done.
 *
 * It is a normal rule, not a special case: the same conditions and the same mute action, with
 * `expiresAt` set so it switches itself off when the ten minutes are up. Nothing is invented
 * on screen: the name is the app's own label and the minutes are the minutes.
 */
object QuickRules {

    const val TEN_MINUTES = 10

    /**
     * One mute rule for [packageName], off by itself after [minutes]. The id is derived from the
     * package, so muting the same app again replaces the rule rather than stacking a second one.
     */
    fun muteApp(packageName: String, appLabel: String, minutes: Int = TEN_MINUTES, now: Long): Rule {
        val window = minutes.coerceAtLeast(1)
        return Rule(
            id = "mute-" + packageName,
            name = "Mute $appLabel for $window minutes",
            enabled = true,
            priority = 0,
            conditions = Conditions(packages = listOf(packageName)),
            actions = listOf(Action(ActionType.Mute)),
            expiresAt = now + window * 60_000L,
        )
    }
}
