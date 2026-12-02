package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDateTime
import java.time.LocalTime

class LockPolicyTest {

    private val instagram = BlockedItem.PresetItem(Preset.INSTAGRAM)
    private val work = Group(id = "work", blockedItems = listOf(instagram))
    private val weekend = Group(id = "weekend")

    private val idle = BlockState(enforcingGroups = emptyList(), until = null)
    private val workBlocking = BlockState(enforcingGroups = listOf(work), until = LocalDateTime.of(2026, 11, 30, 18, 0))

    @Test
    fun `outside a block every edit is allowed`() {
        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.RemoveBlockedItem(work, instagram), idle))
        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.SwitchActiveGroup(to = weekend), idle))
    }

    @Test
    fun `during a block an enforcing group can only get stricter`() {
        val youtube = BlockedItem.PresetItem(Preset.YOUTUBE)
        val fewerPauses = work.pauseRules.copy(dailyLimit = 1)
        val morePauses = work.pauseRules.copy(dailyLimit = 10)

        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.AddBlockedItem(work, youtube), workBlocking))
        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.ChangePauseRules(work, fewerPauses), workBlocking))
        assertTrue(LockPolicy.check(Edit.RemoveBlockedItem(work, instagram), workBlocking) is LockDecision.Refused)
        assertTrue(LockPolicy.check(Edit.ChangePauseRules(work, morePauses), workBlocking) is LockDecision.Refused)

        // A group that isn't blocking right now is free to edit.
        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.RemoveBlockedItem(weekend, instagram), workBlocking))
    }

    @Test
    fun `during a block the active group can't be switched and enforcing groups can't be deleted`() {
        assertTrue(LockPolicy.check(Edit.SwitchActiveGroup(to = weekend), workBlocking) is LockDecision.Refused)
        assertTrue(LockPolicy.check(Edit.DeleteGroup(work), workBlocking) is LockDecision.Refused)
        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.DeleteGroup(weekend), workBlocking))
    }

    private fun block(vararg days: java.time.DayOfWeek, from: String, to: String) =
        TimeBlock(days.toSet(), LocalTime.parse(from), LocalTime.parse(to))

    @Test
    fun `during a block time blocks can be added or widened but not removed or shortened`() {
        val weekdays = block(MONDAY, FRIDAY, from = "09:00", to = "18:00")

        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.AddTimeBlock(work, block(SATURDAY, from = "10:00", to = "12:00")), workBlocking))
        assertTrue(LockPolicy.check(Edit.RemoveTimeBlock(work, weekdays), workBlocking) is LockDecision.Refused)

        val longer = block(MONDAY, FRIDAY, SATURDAY, from = "08:00", to = "19:00")
        val shorter = block(MONDAY, FRIDAY, from = "09:00", to = "17:00")
        val fewerDays = block(MONDAY, from = "09:00", to = "18:00")
        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.ChangeTimeBlock(work, weekdays, longer), workBlocking))
        assertTrue(LockPolicy.check(Edit.ChangeTimeBlock(work, weekdays, shorter), workBlocking) is LockDecision.Refused)
        assertTrue(LockPolicy.check(Edit.ChangeTimeBlock(work, weekdays, fewerDays), workBlocking) is LockDecision.Refused)

        // Outside a block, or for a group that isn't blocking, anything goes.
        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.ChangeTimeBlock(work, weekdays, shorter), idle))
        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.RemoveTimeBlock(weekend, weekdays), workBlocking))
    }

    @Test
    fun `widening a time block across midnight counts as stricter`() {
        val sundayNight = block(SUNDAY, from = "23:00", to = "07:00")
        val longerNight = block(SUNDAY, from = "22:00", to = "08:00")
        // Same hours but starting Monday: no longer covers Sunday night into Monday.
        val mondayNight = block(MONDAY, from = "23:00", to = "07:00")

        assertEquals(LockDecision.Allowed, LockPolicy.check(Edit.ChangeTimeBlock(work, sundayNight, longerNight), workBlocking))
        assertTrue(LockPolicy.check(Edit.ChangeTimeBlock(work, sundayNight, mondayNight), workBlocking) is LockDecision.Refused)
    }
}
