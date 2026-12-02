package com.georgedsouza.detour.core

object AddressBar {

    private val domainPattern = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)+$")

    /**
     * The domain shown in a browser's address bar, e.g. "https://m.youtube.com/watch?v=1"
     * gives "m.youtube.com". Returns null for search terms or anything that isn't a URL.
     */
    fun domainOf(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.contains(' ')) return null

        val host = trimmed
            .substringAfter("://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .lowercase()

        return host.takeIf { domainPattern.matches(it) }
    }
}
