package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class StatsTest {

    private val today = LocalDate.of(2026, 12, 4) // a Friday
    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0)

    private val events = listOf(
        StatEvent(at(4, 9), StatKind.BLOCKED, "com.instagram.android"),
        StatEvent(at(4, 10), StatKind.BLOCKED, "com.instagram.android"),
        StatEvent(at(4, 11), StatKind.BLOCKED, "youtube.com"),
        StatEvent(at(4, 12), StatKind.READ, "2412.01234"),
        StatEvent(at(1, 9), StatKind.BLOCKED, "youtube.com"),
        // Last week: outside both ranges.
        StatEvent(LocalDateTime.of(2026, 11, 20, 9, 0), StatKind.BLOCKED, "youtube.com"),
    )
    private val pauses = listOf(
        Pause(at(4, 13), at(4, 13).plusMinutes(15)),
        Pause(at(2, 13), at(2, 13).plusMinutes(5)),
    )

    @Test
    fun `today counts only today's blocks, pauses and reads`() {
        val summary = Stats.summarise(events, pauses, from = today, to = today)

        assertEquals(3, summary.blocked)
        assertEquals(listOf("com.instagram.android" to 2, "youtube.com" to 1), summary.mostBlocked)
        assertEquals(1, summary.pauses)
        assertEquals(15, summary.minutesPaused)
        assertEquals(1, summary.read)
    }

    @Test
    fun `this week runs from Monday to today`() {
        val summary = Stats.summarise(events, pauses, from = Stats.weekStart(today), to = today)

        assertEquals(LocalDate.of(2026, 11, 30), Stats.weekStart(today))
        assertEquals(4, summary.blocked)
        // Ties are listed by name.
        assertEquals(listOf("com.instagram.android" to 2, "youtube.com" to 2), summary.mostBlocked)
        assertEquals(2, summary.pauses)
        assertEquals(20, summary.minutesPaused)
    }
}
