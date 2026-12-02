package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class PausePolicyTest {

    private val now = LocalDateTime.of(2026, 11, 30, 15, 0)

    private val relaxed = Group(id = "work", pauseRules = PauseRules(listOf(5, 15, 30), countdownSeconds = 20, dailyLimit = 3))
    private val strict = Group(id = "exam", pauseRules = PauseRules(listOf(5, 10), countdownSeconds = 60, dailyLimit = 1))

    @Test
    fun `with two enforcing groups the stricter pause rules apply`() {
        val yesterday = Pause(start = now.minusDays(1), end = now.minusDays(1).plusMinutes(5))

        val options = PausePolicy.options(now, listOf(relaxed, strict), pauses = listOf(yesterday))

        assertEquals(PauseOptions(durationsMinutes = listOf(5, 10), countdownSeconds = 60, remainingToday = 1), options)
    }

    @Test
    fun `no pause is offered once today's limit is used up`() {
        val earlier = (9..11).map { hour -> Pause(start = now.withHour(hour), end = now.withHour(hour).plusMinutes(5)) }

        val options = PausePolicy.options(now, listOf(relaxed), pauses = earlier)

        assertEquals(0, options.remainingToday)
        assertEquals(false, options.canPause)
    }
}
