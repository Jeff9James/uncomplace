package app.uncomplace

/** Facts the About section needs, kept in one place. */
object BuildInfo {

    /**
     * The version as the APK actually carries it. This used to be a constant in this file, which
     * meant the About row said 0.2.0 on every build after it, and a screenshot could not tell
     * anyone which build was running. [BuildConfig] is generated from `versionName` and
     * `versionCode`, so it cannot drift.
     */
    val VERSION_LABEL = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    const val REPO_URL = "https://github.com/Jeff9James/uncomplace"
}
