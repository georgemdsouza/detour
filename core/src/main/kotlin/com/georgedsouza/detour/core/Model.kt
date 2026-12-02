package com.georgedsouza.detour.core

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/** A profile: its own schedule and blocked list. Only one group is active at a time. */
data class Group(
    val id: String,
    val name: String = id,
    val timeBlocks: List<TimeBlock> = emptyList(),
    val blockedItems: List<BlockedItem> = emptyList(),
    val pauseRules: PauseRules = PauseRules(),
)

/** How a group lets you take a break. */
data class PauseRules(
    val durationsMinutes: List<Int> = listOf(5, 15, 30),
    val countdownSeconds: Int = 20,
    val dailyLimit: Int = 3,
)

/** One entry in a group's blocked list. */
sealed interface BlockedItem {
    data class PresetItem(val preset: Preset) : BlockedItem
    data class App(val packageName: String) : BlockedItem
    data class Domain(val domain: String) : BlockedItem
}

/** A manual, uncancellable "Focus now" block using [group]'s rules. */
data class FocusSession(
    val group: Group,
    val start: LocalDateTime,
    val end: LocalDateTime,
) {
    fun covers(now: LocalDateTime): Boolean = now >= start && now < end
}

/** A timed break from blocking. Shared across all groups. */
data class Pause(
    val start: LocalDateTime,
    val end: LocalDateTime,
) {
    fun covers(now: LocalDateTime): Boolean = now >= start && now < end
}

/** A repeating window, e.g. Mon–Fri 09:00–18:00. */
data class TimeBlock(
    val days: Set<DayOfWeek>,
    val start: LocalTime,
    val end: LocalTime,
    /** Database row id, so the editor can change this exact block. 0 for a block not saved yet. */
    val id: Long = 0,
) {
    private val crossesMidnight: Boolean get() = end <= start

    /** When this block ends if it covers [now], otherwise null. */
    fun endIfCovering(now: LocalDateTime): LocalDateTime? {
        // A window crossing midnight belongs to the day it starts, so it may have started yesterday.
        val candidateDays = listOf(now.toLocalDate(), now.toLocalDate().minusDays(1))
        for (day in candidateDays) {
            if (day.dayOfWeek !in days) continue
            val windowStart = day.atTime(start)
            val windowEnd = if (crossesMidnight) day.plusDays(1).atTime(end) else day.atTime(end)
            if (now >= windowStart && now < windowEnd) return windowEnd
        }
        return null
    }

    /** The next time this block starts after [now], or null if it has no days. */
    fun nextStartAfter(now: LocalDateTime): LocalDateTime? {
        // Eight days, so a block starting later today is also found a week from now.
        for (offset in 0L..7L) {
            val day = now.toLocalDate().plusDays(offset)
            if (day.dayOfWeek !in days) continue
            val windowStart = day.atTime(start)
            if (windowStart > now) return windowStart
        }
        return null
    }
}
