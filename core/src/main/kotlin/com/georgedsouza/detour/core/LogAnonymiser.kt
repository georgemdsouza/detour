package com.georgedsouza.detour.core

/**
 * Swaps site and app names in log lines for placeholders (site#1, app#2) when sharing logs
 * with "Hide sites and apps" on. The same name always gets the same placeholder within one
 * share, so the log still reads ("app#1 was blocked, then app#1 again").
 *
 * Names that start with [keepPrefixes] (Detour's own classes) and Java/Android/Kotlin
 * class names in stack traces are left alone.
 */
class LogAnonymiser(private val keepPrefixes: List<String> = emptyList()) {

    private val sites = mutableMapOf<String, String>()
    private val apps = mutableMapOf<String, String>()

    // Dotted lowercase names starting with a letter: "youtube.com", "com.android.chrome".
    private val namePattern = Regex("\\b[a-z][a-z0-9-]*(\\.[a-z0-9-]+)+\\b")

    fun anonymise(line: String): String = namePattern.replace(line) { match ->
        val name = match.value
        when {
            keepPrefixes.any { name.startsWith(it) } -> name
            standardPrefixes.any { name.startsWith(it) } -> name
            name.substringAfterLast('.') in siteEndings -> sites.getOrPut(name) { "site#${sites.size + 1}" }
            name.substringBefore('.') in appStarts -> apps.getOrPut(name) { "app#${apps.size + 1}" }
            else -> name
        }
    }

    private companion object {
        val standardPrefixes = listOf("java.", "javax.", "kotlin.", "kotlinx.", "android.", "androidx.", "dalvik.")

        /** Common last parts of website names. A site ending in something rarer stays visible. */
        val siteEndings = setOf(
            "com", "org", "net", "io", "co", "uk", "ai", "dev", "app", "me", "tv", "be", "it", "edu", "gov",
            "info", "news", "blog", "xyz", "de", "fr", "es", "nl", "us", "ca", "au", "in", "jp", "watch",
        )

        /** App package names start like reversed domains. */
        val appStarts = setOf("com", "org", "net", "io", "uk", "de", "fr", "app", "me", "tv", "co", "au", "in", "jp", "nl")
    }
}
