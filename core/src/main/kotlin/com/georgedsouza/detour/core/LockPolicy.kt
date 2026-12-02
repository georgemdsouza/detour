package com.georgedsouza.detour.core

import java.time.LocalDateTime

/** A change the user wants to make to their groups. */
sealed interface Edit {
    data class AddBlockedItem(val group: Group, val item: BlockedItem) : Edit
    data class RemoveBlockedItem(val group: Group, val item: BlockedItem) : Edit
    data class AddTimeBlock(val group: Group, val block: TimeBlock) : Edit
    data class ChangeTimeBlock(val group: Group, val old: TimeBlock, val new: TimeBlock) : Edit
    data class RemoveTimeBlock(val group: Group, val block: TimeBlock) : Edit
    data class ChangePauseRules(val group: Group, val newRules: PauseRules) : Edit
    data class SwitchActiveGroup(val to: Group) : Edit
    data class DeleteGroup(val group: Group) : Edit
}

sealed interface LockDecision {
    data object Allowed : LockDecision
    data class Refused(val reason: String) : LockDecision
}

/** During a block, enforcing groups may only become stricter. */
object LockPolicy {

    fun check(edit: Edit, state: BlockState): LockDecision {
        fun isEnforcing(group: Group) = state.enforcingGroups.any { it.id == group.id }
        fun refuse(group: Group) = LockDecision.Refused("${group.name} is blocking right now: you can only make it stricter until the block ends.")

        return when (edit) {
            is Edit.AddBlockedItem -> LockDecision.Allowed
            is Edit.RemoveBlockedItem ->
                if (isEnforcing(edit.group)) refuse(edit.group) else LockDecision.Allowed
            is Edit.AddTimeBlock -> LockDecision.Allowed
            is Edit.ChangeTimeBlock ->
                if (isEnforcing(edit.group) && !coversAtLeast(edit.new, edit.old)) refuse(edit.group) else LockDecision.Allowed
            is Edit.RemoveTimeBlock ->
                if (isEnforcing(edit.group)) refuse(edit.group) else LockDecision.Allowed
            is Edit.ChangePauseRules ->
                if (isEnforcing(edit.group) && !isStricterOrSame(edit.newRules, edit.group.pauseRules)) {
                    refuse(edit.group)
                } else {
                    LockDecision.Allowed
                }
            is Edit.SwitchActiveGroup ->
                if (state.enforcingGroups.isNotEmpty()) {
                    LockDecision.Refused("You can switch groups after the current block ends.")
                } else {
                    LockDecision.Allowed
                }
            is Edit.DeleteGroup ->
                if (isEnforcing(edit.group)) refuse(edit.group) else LockDecision.Allowed
        }
    }

    /** Fewer pauses, a longer countdown and no longer durations count as stricter. */
    private fun isStricterOrSame(new: PauseRules, old: PauseRules): Boolean =
        new.dailyLimit <= old.dailyLimit &&
            new.countdownSeconds >= old.countdownSeconds &&
            new.durationsMinutes.max() <= old.durationsMinutes.max()

    /**
     * True when [new] blocks at every minute of the week that [old] blocks. Checking each
     * minute of one sample week is slow-looking but simple, and handles midnight-crossing
     * windows without special cases. (10,080 checks; only runs when you save an edit.)
     */
    private fun coversAtLeast(new: TimeBlock, old: TimeBlock): Boolean {
        val monday = LocalDateTime.of(2026, 11, 30, 0, 0)
        var minute = monday
        while (minute < monday.plusWeeks(1)) {
            if (old.endIfCovering(minute) != null && new.endIfCovering(minute) == null) return false
            minute = minute.plusMinutes(1)
        }
        return true
    }
}
