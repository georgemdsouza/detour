package com.georgedsouza.detour.core

/** Something the user just opened. */
sealed interface Target {
    data class App(val packageName: String) : Target
    data class Site(val domain: String) : Target
}

/** Why a target is blocked: which group, and which rule in its list. */
data class Match(val group: Group, val item: BlockedItem)

object Matcher {

    /** The first rule in [groups] that blocks [target], or null if it's allowed. */
    fun match(target: Target, groups: List<Group>): Match? {
        for (group in groups) {
            val item = group.blockedItems.firstOrNull { blocks(it, target) }
            if (item != null) return Match(group, item)
        }
        return null
    }

    private fun blocks(item: BlockedItem, target: Target): Boolean = when (target) {
        is Target.App -> when (item) {
            is BlockedItem.PresetItem -> target.packageName in item.preset.packages
            is BlockedItem.App -> target.packageName == item.packageName
            is BlockedItem.Domain -> false
        }
        is Target.Site -> when (item) {
            is BlockedItem.PresetItem -> item.preset.domains.any { isSameOrSubdomain(target.domain, it) }
            is BlockedItem.App -> false
            is BlockedItem.Domain -> isSameOrSubdomain(target.domain, item.domain)
        }
    }

    /** `m.youtube.com` is covered by `youtube.com`; `notyoutube.com` is not. */
    private fun isSameOrSubdomain(domain: String, rule: String): Boolean =
        domain == rule || domain.endsWith(".$rule")
}
