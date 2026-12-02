package com.georgedsouza.detour.data

import com.georgedsouza.detour.core.BlockedItem
import com.georgedsouza.detour.core.FocusSession
import com.georgedsouza.detour.core.Group
import com.georgedsouza.detour.core.Pause
import com.georgedsouza.detour.core.PauseRules
import com.georgedsouza.detour.core.Preset
import com.georgedsouza.detour.core.TimeBlock
import com.georgedsouza.detour.data.db.BlockedItemEntity
import com.georgedsouza.detour.data.db.DetourDao
import com.georgedsouza.detour.data.db.FocusSessionEntity
import com.georgedsouza.detour.data.db.GroupEntity
import com.georgedsouza.detour.system.logging.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Everything the blocking rules need, loaded from the database in one go. */
data class Snapshot(
    val groups: List<Group>,
    val groupNames: Map<String, String>,
    val activeGroup: Group?,
    val focusSessions: List<FocusSession>,
    val pauses: List<Pause>,
) {
    /** The running Focus now session; if several overlap, the one that ends last. */
    fun focusAt(now: LocalDateTime): FocusSession? = focusSessions.filter { it.covers(now) }.maxByOrNull { it.end }
    fun nameOf(group: Group): String = groupNames[group.id] ?: group.id
}

class DetourRepository(private val dao: DetourDao) {

    /** Re-emits a fresh snapshot whenever any table changes. */
    val snapshots: Flow<Snapshot> = combine(
        dao.groups(),
        dao.timeBlocks(),
        dao.blockedItems(),
        dao.focusSessions(),
        dao.pauses(),
    ) { groupRows, blockRows, itemRows, focusRows, pauseRows ->
        val groups = groupRows.map { row ->
            Group(
                id = row.id,
                timeBlocks = blockRows.filter { it.groupId == row.id }.map {
                    TimeBlock(
                        days = it.days.split(",").filter(String::isNotBlank).map(DayOfWeek::valueOf).toSet(),
                        start = LocalTime.parse(it.start),
                        end = LocalTime.parse(it.end),
                    )
                },
                blockedItems = itemRows.filter { it.groupId == row.id }.mapNotNull(::toBlockedItem),
                pauseRules = PauseRules(
                    durationsMinutes = row.pauseDurations.split(",").map(String::toInt),
                    countdownSeconds = row.pauseCountdownSeconds,
                    dailyLimit = row.pauseDailyLimit,
                ),
            )
        }
        val byId = groups.associateBy { it.id }
        Snapshot(
            groups = groups,
            groupNames = groupRows.associate { it.id to it.name },
            activeGroup = groupRows.firstOrNull { it.isActive }?.let { byId[it.id] },
            focusSessions = focusRows.mapNotNull { row ->
                byId[row.groupId]?.let { FocusSession(it, LocalDateTime.parse(row.start), LocalDateTime.parse(row.end)) }
            },
            pauses = pauseRows.map { Pause(LocalDateTime.parse(it.start), LocalDateTime.parse(it.end)) },
        )
    }

    /** First launch: create the "Default" group blocking Instagram, Facebook and YouTube. */
    suspend fun ensureSeeded() {
        if (dao.groupCount() > 0) return
        dao.insertGroup(
            GroupEntity(
                id = DEFAULT_GROUP_ID,
                name = "Default",
                isActive = true,
                pauseDurations = "5,15,30",
                pauseCountdownSeconds = 20,
                pauseDailyLimit = 3,
            ),
        )
        listOf(Preset.INSTAGRAM, Preset.FACEBOOK, Preset.YOUTUBE).forEach {
            dao.insertBlockedItem(BlockedItemEntity(groupId = DEFAULT_GROUP_ID, type = "preset", value = it.name))
        }
        AppLog.i("Repository", "Seeded Default group")
    }

    suspend fun startFocus(groupId: String, minutes: Long, now: LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)) {
        val end = now.plusMinutes(minutes)
        dao.insertFocusSession(FocusSessionEntity(groupId = groupId, start = now.toString(), end = end.toString()))
        AppLog.i("Focus", "Started $minutes min on $groupId until $end")
    }

    suspend fun recordVisit(domain: String, now: LocalDateTime = LocalDateTime.now()) {
        dao.recordVisit(domain, day = now.toLocalDate().toString(), time = now.truncatedTo(ChronoUnit.SECONDS).toString())
    }

    /** Visit history is kept for 30 days. */
    suspend fun pruneVisits(today: LocalDate = LocalDate.now()) {
        dao.deleteVisitsBefore(today.minusDays(VISIT_HISTORY_DAYS).toString())
    }

    private fun toBlockedItem(row: BlockedItemEntity): BlockedItem? = when (row.type) {
        "preset" -> Preset.entries.firstOrNull { it.name == row.value }?.let { BlockedItem.PresetItem(it) }
        "app" -> BlockedItem.App(row.value)
        "domain" -> BlockedItem.Domain(row.value)
        else -> null
    }

    companion object {
        const val DEFAULT_GROUP_ID = "default"
        private const val VISIT_HISTORY_DAYS = 30L
    }
}
