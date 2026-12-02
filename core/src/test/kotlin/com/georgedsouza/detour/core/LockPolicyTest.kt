package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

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
}
