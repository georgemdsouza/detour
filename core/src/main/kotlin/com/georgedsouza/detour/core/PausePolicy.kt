package com.georgedsouza.detour.core

import java.time.LocalDateTime

/** What the pause screen may offer right now. */
data class PauseOptions(
    val durationsMinutes: List<Int>,
    val countdownSeconds: Int,
    val remainingToday: Int,
) {
    val canPause: Boolean get() = remainingToday > 0
}

object PausePolicy {

    /**
     * The pause terms while [enforcingGroups] are blocking. With several groups the
     * stricter rule wins on each setting. The daily count is shared by all groups.
     */
    fun options(now: LocalDateTime, enforcingGroups: List<Group>, pauses: List<Pause>): PauseOptions {
        val rules = enforcingGroups.map { it.pauseRules }
        val longestAllowed = rules.minOf { it.durationsMinutes.max() }
        val usedToday = pauses.count { it.start.toLocalDate() == now.toLocalDate() }

        return PauseOptions(
            durationsMinutes = rules.flatMap { it.durationsMinutes }.distinct().sorted().filter { it <= longestAllowed },
            countdownSeconds = rules.maxOf { it.countdownSeconds },
            remainingToday = (rules.minOf { it.dailyLimit } - usedToday).coerceAtLeast(0),
        )
    }
}
