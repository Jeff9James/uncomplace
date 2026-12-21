package app.uncomplace.data

/**
 * The apps the ring keeps out of. Sensu calls this stepping aside; the rule is one line, so it is
 * a pure function with the list kept in the setup, next to everything else the ring remembers.
 *
 * The list is a set of packages, compared case-insensitively because a package name is a
 * filesystem name and Android does not promise its case.
 */
object OneHandedStepAside {

    /** Whether the ring stays shut, given the app in front. An unknown foreground never blocks. */
    fun blocks(packages: List<String>, foreground: String?): Boolean {
        if (foreground.isNullOrBlank()) return false
        return packages.any { it.equals(foreground, ignoreCase = true) }
    }

    fun contains(packages: List<String>, packageName: String): Boolean =
        packages.any { it.equals(packageName, ignoreCase = true) }

    /** Adds the app to the list, or takes it out; the order it was added in is kept. */
    fun toggle(packages: List<String>, packageName: String): List<String> =
        if (contains(packages, packageName)) {
            packages.filterNot { it.equals(packageName, ignoreCase = true) }
        } else {
            packages + packageName
        }
}
