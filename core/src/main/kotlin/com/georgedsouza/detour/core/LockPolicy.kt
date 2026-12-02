package com.georgedsouza.detour.core

/** A change the user wants to make to their groups. */
sealed interface Edit {
    data class AddBlockedItem(val group: Group, val item: BlockedItem) : Edit
    data class RemoveBlockedItem(val group: Group, val item: BlockedItem) : Edit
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
        fun refuse(group: Group) = LockDecision.Refused("${group.id} is blocking right now. Try again after the block ends.")

        return when (edit) {
            is Edit.AddBlockedItem -> LockDecision.Allowed
            is Edit.RemoveBlockedItem ->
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
}
