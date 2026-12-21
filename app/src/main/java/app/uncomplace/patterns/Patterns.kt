package app.uncomplace.patterns

import kotlin.text.Regex

/**
 * Every regular expression the app owns, in one place.
 *
 * Android 16 moved java.util.regex onto a stricter engine, and it rejects patterns that the older
 * one accepted. The launcher died on exactly that: a pattern that escaped its opening brace and
 * left the closing one bare was fine for years, and threw from a static initializer on the first
 * frame of the first launch on his phone.
 *
 * The patterns live here so a test can compile every one of them in CI, where a rejection is a
 * red build, rather than in a companion object nobody exercises until the app is on a phone. The
 * rule for anything added: escape both braces, escape both brackets, and never leave a bare
 * brace or bracket in a pattern.
 */
object Patterns {

    /** A `{binding}` token inside a json document's text node. */
    val TOKEN: Regex = Regex("""\{([A-Za-z0-9_.]+)\}""")

    /** A json document's id. */
    val ID: Regex = Regex("[A-Za-z0-9._-]{1,64}")

    /** A colour literal, six or eight hex digits. */
    val HEX: Regex = Regex("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})")

    /** An action url: a scheme, then anything. */
    val URL: Regex = Regex("[A-Za-z][A-Za-z0-9+.-]*://.*")

    /** A theme block's id. */
    val THEME_BLOCK_ID: Regex = Regex("[a-z0-9][a-z0-9._-]{0,63}")

    /** A one time code in a notification: four to eight digits. */
    val CODE_DIGITS: Regex = Regex("""\b(\d{4,8})\b""")

    /** A one time code with a dash. */
    val CODE_DASHED: Regex = Regex("""\b([A-Z0-9]{4}-[A-Z0-9]{4})\b""")

    /** A one time code in two groups of three. */
    val CODE_SPACED: Regex = Regex("""\b(\d{3}[ -]\d{3})\b""")

    /**
     * Every pattern, so the test can compile all of them.
     *
     * Reading this list initialises this object, which compiles every pattern above. A pattern the
     * phone's engine rejects therefore throws here first, in CI, instead of on a launch.
     */
    val all: List<Regex> = listOf(
        TOKEN, ID, HEX, URL, THEME_BLOCK_ID, CODE_DIGITS, CODE_DASHED, CODE_SPACED,
    )
}
