package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDateTime
import java.time.LocalTime

class BlockStateEngineTest {

    // 2026-11-30 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 11, day, hour, minute)

    private val work = Group(
        id = "work",
        timeBlocks = listOf(TimeBlock(setOf(MONDAY, TUESDAY), LocalTime.of(9, 0), LocalTime.of(18, 0))),
    )

    @Test
    fun `active group is enforcing while one of its time blocks covers now`() {
        val state = BlockStateEngine.evaluate(now = at(30, 10, 30), activeGroup = work)

        assertTrue(state.blocking)
        assertEquals(listOf(work), state.enforcingGroups)
        assertEquals(at(30, 18), state.until)
    }

    @Test
    fun `nothing is enforcing outside the time blocks`() {
        val state = BlockStateEngine.evaluate(now = at(30, 8, 59), activeGroup = work)

        assertFalse(state.blocking)
        assertEquals(emptyList<Group>(), state.enforcingGroups)
    }

    @Test
    fun `a window crossing midnight belongs to the day it starts`() {
        val night = Group(
            id = "night",
            timeBlocks = listOf(TimeBlock(setOf(MONDAY), LocalTime.of(23, 0), LocalTime.of(7, 0))),
        )

        val tuesdayEarly = BlockStateEngine.evaluate(now = LocalDateTime.of(2026, 12, 1, 2, 0), activeGroup = night)
        val mondayEarly = BlockStateEngine.evaluate(now = at(30, 2), activeGroup = night)

        assertTrue(tuesdayEarly.blocking)
        assertEquals(LocalDateTime.of(2026, 12, 1, 7, 0), tuesdayEarly.until)
        assertFalse(mondayEarly.blocking)
    }

    @Test
    fun `focus now on another group enforces alongside the scheduled block`() {
        val deepFocus = Group(id = "deep-focus")
        val focus = FocusSession(group = deepFocus, start = at(30, 17), end = at(30, 19))

        val state = BlockStateEngine.evaluate(now = at(30, 17, 30), activeGroup = work, focus = focus)

        assertEquals(listOf(work, deepFocus), state.enforcingGroups)
        assertEquals(at(30, 19), state.until)
    }

    @Test
    fun `an active pause stops blocking but groups stay enforcing for the lock rules`() {
        val pause = Pause(start = at(30, 10, 0), end = at(30, 10, 15))

        val during = BlockStateEngine.evaluate(now = at(30, 10, 5), activeGroup = work, pauses = listOf(pause))
        val after = BlockStateEngine.evaluate(now = at(30, 10, 15), activeGroup = work, pauses = listOf(pause))

        assertFalse(during.blocking)
        assertEquals(listOf(work), during.enforcingGroups)
        assertEquals(at(30, 10, 15), during.pausedUntil)
        assertTrue(after.blocking)
    }

    @Test
    fun `next change is the end of the current block`() {
        assertEquals(at(30, 18), BlockStateEngine.nextChange(now = at(30, 10), activeGroup = work))
    }

    @Test
    fun `next change outside a block is the next time block start, even days away`() {
        // Tuesday evening: Monday's and Tuesday's blocks are over, so the next one is next Monday.
        val tuesdayEvening = LocalDateTime.of(2026, 12, 1, 20, 0)

        assertEquals(LocalDateTime.of(2026, 12, 7, 9, 0), BlockStateEngine.nextChange(now = tuesdayEvening, activeGroup = work))
        assertEquals(at(30, 9), BlockStateEngine.nextChange(now = at(30, 8), activeGroup = work))
    }

    @Test
    fun `next change during a pause is when the pause ends`() {
        val pause = Pause(start = at(30, 10, 0), end = at(30, 10, 15))

        assertEquals(at(30, 10, 15), BlockStateEngine.nextChange(now = at(30, 10, 5), activeGroup = work, pauses = listOf(pause)))
    }

    @Test
    fun `no next change for a group without time blocks`() {
        assertEquals(null, BlockStateEngine.nextChange(now = at(30, 10), activeGroup = Group(id = "empty")))
    }
}
