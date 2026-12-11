package com.georgedsouza.detour.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

enum class StatKind { BLOCKED, READ }

/** Something worth counting: a blocked attempt (app package or domain) or an opened paper/link. */
data class StatEvent(val at: LocalDateTime, val kind: StatKind, val target: String)

/** The numbers on the Today / This week card. */
data class StatsSummary(
    val blocked: Int,
    /** Most-blocked apps and sites with their counts, most first (ties by name). */
    val mostBlocked: List<Pair<String, Int>>,
    val pauses: Int,
    val minutesPaused: Int,
    val read: Int,
)

object Stats {

    /** Totals for the days [from]..[to], both included. */
    fun summarise(events: List<StatEvent>, pauses: List<Pause>, from: LocalDate, to: LocalDate): StatsSummary {
        fun inRange(time: LocalDateTime) = time.toLocalDate() in from..to

        val blocks = events.filter { it.kind == StatKind.BLOCKED && inRange(it.at) }
        val pausesInRange = pauses.filter { inRange(it.start) }
        return StatsSummary(
            blocked = blocks.size,
            mostBlocked = blocks.groupingBy { it.target }.eachCount().toList()
                .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }),
            pauses = pausesInRange.size,
            minutesPaused = pausesInRange.sumOf { Duration.between(it.start, it.end).toMinutes() }.toInt(),
            read = events.count { it.kind == StatKind.READ && inRange(it.at) },
        )
    }

    /** The Monday of [day]'s week. */
    fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}
