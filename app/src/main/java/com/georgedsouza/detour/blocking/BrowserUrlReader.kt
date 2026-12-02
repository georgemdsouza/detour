package com.georgedsouza.detour.blocking

import android.view.accessibility.AccessibilityNodeInfo
import com.georgedsouza.detour.core.AddressBar
import com.georgedsouza.detour.system.logging.AppLog

/** What a browser's address bar currently shows. */
sealed interface AddressBarReading {
    data class Site(val domain: String) : AddressBarReading
    /** The user is typing, or the bar shows a search term: not a page yet. */
    data object NotASite : AddressBarReading
    /** No address bar found: the browser may have renamed its view ID. */
    data object NotFound : AddressBarReading
}

/**
 * Reads the address bar of supported browsers. Browser updates can rename these IDs;
 * when that happens we fall back to the first editable field that holds a URL.
 */
object BrowserUrlReader {

    private val addressBarIds: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
        "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
        "org.mozilla.firefox" to listOf("org.mozilla.firefox:id/mozac_browser_toolbar_url_view"),
        "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
        "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
    )

    /** Screens with no page loaded, e.g. Chrome's New Tab page, which has a search box instead. */
    private val noPageIds: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf("com.android.chrome:id/search_box_text"),
    )

    val supportedBrowsers: Set<String> = addressBarIds.keys

    private const val FALLBACK_NODE_LIMIT = 300

    fun read(root: AccessibilityNodeInfo, browserPackage: String): AddressBarReading {
        val onNoPageScreen = noPageIds[browserPackage].orEmpty()
            .any { id -> root.findAccessibilityNodeInfosByViewId(id).isNotEmpty() }
        if (onNoPageScreen) return AddressBarReading.NotASite

        val bar = addressBarIds[browserPackage].orEmpty()
            .firstNotNullOfOrNull { id -> root.findAccessibilityNodeInfosByViewId(id).firstOrNull() }
            ?: findEditableUrlField(root)
            ?: return AddressBarReading.NotFound

        val text = bar.text?.toString().orEmpty()
        // Detailed logging only, and domain-level: never log the full text, it may be a search or a URL path.
        AppLog.d("Browser", "Read $browserPackage: focused=${bar.isFocused} domain=${AddressBar.domainOf(text)}")

        // While the bar has focus the user is typing; wait for the page to load.
        if (bar.isFocused) return AddressBarReading.NotASite

        val domain = AddressBar.domainOf(text)
        return if (domain != null) AddressBarReading.Site(domain) else AddressBarReading.NotASite
    }

    /** Breadth-first search for an editable field whose text looks like a URL. */
    private fun findEditableUrlField(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque(listOf(root))
        var visited = 0
        while (queue.isNotEmpty() && visited++ < FALLBACK_NODE_LIMIT) {
            val node = queue.removeFirst()
            if (node.isEditable && AddressBar.domainOf(node.text?.toString().orEmpty()) != null) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        return null
    }
}
