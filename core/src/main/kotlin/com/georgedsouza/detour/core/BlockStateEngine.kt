package com.georgedsouza.detour.core

import java.time.LocalDateTime

/** The answer to "am I blocking right now, and with which groups?" */
data class BlockState(
    val enforcingGroups: List<Group>,
    /** When the current block ends, or null when no group is enforcing. */
    val until: LocalDateTime?,
    /** When the active pause ends, or null when not paused. */
    val pausedUntil: LocalDateTime? = null,
) {
    /** True when apps and sites should actually be blocked. Locks still apply while paused. */
    val blocking: Boolean get() = enforcingGroups.isNotEmpty() && pausedUntil == null
}

/**
 * Works out the block state from the clock and the settings.
 * Nothing is stored: call it again whenever you need the answer.
 */
object BlockStateEngine {

    fun evaluate(
        now: LocalDateTime,
        activeGroup: Group,
        focus: FocusSession? = null,
        pauses: List<Pause> = emptyList(),
    ): BlockState {
        val enforcing = mutableListOf<Group>()
        val ends = mutableListOf<LocalDateTime>()

        val scheduledEnd = activeGroup.timeBlocks.mapNotNull { it.endIfCovering(now) }.maxOrNull()
        if (scheduledEnd != null) {
            enforcing += activeGroup
            ends += scheduledEnd
        }

        if (focus != null && focus.covers(now)) {
            if (focus.group !in enforcing) enforcing += focus.group
            ends += focus.end
        }

        val pausedUntil = if (enforcing.isEmpty()) null else pauses.firstOrNull { it.covers(now) }?.end

        return BlockState(enforcingGroups = enforcing, until = ends.maxOrNull(), pausedUntil = pausedUntil)
    }
}
