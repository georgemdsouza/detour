package com.georgedsouza.detour.blocking

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Recognises screens that could switch Detour off during a block: its App info page,
 * its Accessibility page, and the uninstall dialog (which comes from the package
 * installer, not Settings, when started from the home screen).
 */
object SettingsGuard {

    private val settingsPackages = setOf("com.android.settings")
    private val installerPackages = setOf("com.google.android.packageinstaller", "com.android.packageinstaller")
    val guardedPackages: Set<String> = settingsPackages + installerPackages

    private const val NODE_LIMIT = 400

    /** True when the screen mentions [appLabel] and is one of the pages that could disable it. */
    fun isGuardedScreen(root: AccessibilityNodeInfo, pkg: String, appLabel: String): Boolean {
        val texts = visibleTexts(root).map { it.lowercase() }
        val label = appLabel.lowercase()
        if (texts.none { it.contains(label) }) return false
        if (pkg in installerPackages) return true

        // Settings lists Detour in many places; only its own detail pages are dangerous.
        val markers = listOf("uninstall", "force stop", "use $label")
        return texts.any { text -> markers.any { text.contains(it) } }
    }

    private fun visibleTexts(root: AccessibilityNodeInfo): List<String> {
        val texts = mutableListOf<String>()
        val queue = ArrayDeque(listOf(root))
        var visited = 0
        while (queue.isNotEmpty() && visited++ < NODE_LIMIT) {
            val node = queue.removeFirst()
            node.text?.let { texts += it.toString() }
            node.contentDescription?.let { texts += it.toString() }
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        return texts
    }
}
