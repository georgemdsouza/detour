package com.georgedsouza.detour.data

import com.georgedsouza.detour.core.AddressBar
import com.georgedsouza.detour.core.BlockState
import com.georgedsouza.detour.core.BlockStateEngine
import com.georgedsouza.detour.core.BlockedItem
import com.georgedsouza.detour.core.Edit
import com.georgedsouza.detour.core.FocusSession
import com.georgedsouza.detour.core.Group
import com.georgedsouza.detour.core.LockDecision
import com.georgedsouza.detour.core.LockPolicy
import com.georgedsouza.detour.core.Pause
import com.georgedsouza.detour.core.PauseOptions
import com.georgedsouza.detour.core.PausePolicy
import com.georgedsouza.detour.core.PauseRules
import com.georgedsouza.detour.core.Preset
import com.georgedsouza.detour.core.StatEvent
import com.georgedsouza.detour.core.StatKind
import com.georgedsouza.detour.core.Stats
import com.georgedsouza.detour.core.StatsSummary
import com.georgedsouza.detour.core.TimeBlock
import com.georgedsouza.detour.data.db.BlockedItemEntity
import com.georgedsouza.detour.data.db.DetourDao
import com.georgedsouza.detour.data.db.FocusSessionEntity
import com.georgedsouza.detour.data.db.GroupEntity
import com.georgedsouza.detour.data.db.PauseEntity
import com.georgedsouza.detour.data.db.StatEventEntity
import com.georgedsouza.detour.data.db.TimeBlockEntity
import com.georgedsouza.detour.data.db.VisitedSite
import com.georgedsouza.detour.system.logging.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Everything the blocking rules need, loaded from the database in one go. */
data class Snapshot(
    val groups: List<Group>,
    val activeGroup: Group?,
    val focusSessions: List<FocusSession>,
    val pauses: List<Pause>,
) {
    /** The running Focus now session; if several overlap, the one that ends last. */
    fun focusAt(now: LocalDateTime): FocusSession? = focusSessions.filter { it.covers(now) }.maxByOrNull { it.end }

    fun nameOf(group: Group): String = group.name

    fun group(id: String): Group? = groups.firstOrNull { it.id == id }

    /** The block state at [now]; null only before the database is seeded. */
    fun stateAt(now: LocalDateTime): BlockState? =
        activeGroup?.let { BlockStateEngine.evaluate(now, it, focusAt(now), pauses) }

    /** What the pause screen may offer at [now], or null when there's nothing to pause. */
    fun pauseOptionsAt(now: LocalDateTime): PauseOptions? {
        val state = stateAt(now) ?: return null
        if (!state.blocking) return null
        return PausePolicy.options(now, state.enforcingGroups, pauses)
    }
}

/** The Today / This week card. */
data class StatsCard(val today: StatsSummary, val week: StatsSummary)

class DetourRepository(private val dao: DetourDao) {

    /** Re-emits a fresh snapshot whenever any table changes. */
    val snapshots: Flow<Snapshot> = combine(
        dao.groups(),
        dao.timeBlocks(),
        dao.blockedItems(),
        dao.focusSessions(),
        dao.pauses(),
    ) { groupRows, blockRows, itemRows, focusRows, pauseRows ->
        val groups = groupRows.sortedBy { it.name.lowercase() }.map { row ->
            Group(
                id = row.id,
                name = row.name,
                timeBlocks = blockRows.filter { it.groupId == row.id }.map {
                    TimeBlock(
                        days = it.days.split(",").filter(String::isNotBlank).map(DayOfWeek::valueOf).toSet(),
                        start = LocalTime.parse(it.start),
                        end = LocalTime.parse(it.end),
                        id = it.id,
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
        dao.insertGroup(newGroupRow(id = DEFAULT_GROUP_ID, name = "Default", isActive = true))
        listOf(Preset.INSTAGRAM, Preset.FACEBOOK, Preset.YOUTUBE).forEach {
            dao.insertBlockedItem(BlockedItemEntity(groupId = DEFAULT_GROUP_ID, type = "preset", value = it.name))
        }
        AppLog.i("Repository", "Seeded Default group")
    }

    // ---- Edits ----------------------------------------------------------------------------

    /**
     * The one way to change a group's schedule, blocked list or pause rules, switch the active
     * group or delete a group. LockPolicy decides first; a refused edit changes nothing.
     */
    suspend fun apply(edit: Edit, now: LocalDateTime = LocalDateTime.now()): LockDecision {
        val snap = snapshots.first()
        // The screen may hold an older copy of the group; check against what's saved now.
        val fresh = refresh(edit, snap) ?: return LockDecision.Refused("That group no longer exists.")
        val state = snap.stateAt(now) ?: BlockState(enforcingGroups = emptyList(), until = null)

        if (fresh is Edit.DeleteGroup && fresh.group.id == snap.activeGroup?.id) {
            return LockDecision.Refused("Make another group active before deleting this one.")
        }
        val decision = LockPolicy.check(fresh, state)
        if (decision is LockDecision.Refused) {
            AppLog.i("Locks", "Refused ${describe(fresh)} (enforcing: ${state.enforcingGroups.joinToString { it.name }})")
            return decision
        }

        when (fresh) {
            is Edit.AddBlockedItem -> {
                val (type, value) = columnsOf(fresh.item)
                if (dao.countBlockedItem(fresh.group.id, type, value) == 0) {
                    dao.insertBlockedItem(BlockedItemEntity(groupId = fresh.group.id, type = type, value = value))
                }
            }
            is Edit.RemoveBlockedItem -> {
                val (type, value) = columnsOf(fresh.item)
                dao.deleteBlockedItem(fresh.group.id, type, value)
            }
            is Edit.AddTimeBlock -> dao.insertTimeBlock(rowOf(fresh.group.id, fresh.block))
            is Edit.ChangeTimeBlock -> dao.updateTimeBlock(rowOf(fresh.group.id, fresh.new.copy(id = fresh.old.id)))
            is Edit.RemoveTimeBlock -> dao.deleteTimeBlock(fresh.block.id)
            is Edit.ChangePauseRules -> dao.updatePauseRules(
                id = fresh.group.id,
                durations = fresh.newRules.durationsMinutes.sorted().joinToString(","),
                countdownSeconds = fresh.newRules.countdownSeconds,
                dailyLimit = fresh.newRules.dailyLimit,
            )
            is Edit.SwitchActiveGroup -> dao.setActiveGroup(fresh.to.id)
            is Edit.DeleteGroup -> dao.deleteGroup(fresh.group.id)
        }
        AppLog.i("Edit", describe(fresh))
        return decision
    }

    /** Swaps the groups (and the old time block) in [edit] for the saved versions. */
    private fun refresh(edit: Edit, snap: Snapshot): Edit? = when (edit) {
        is Edit.AddBlockedItem -> snap.group(edit.group.id)?.let { edit.copy(group = it) }
        is Edit.RemoveBlockedItem -> snap.group(edit.group.id)?.let { edit.copy(group = it) }
        is Edit.AddTimeBlock -> snap.group(edit.group.id)?.let { edit.copy(group = it) }
        is Edit.ChangeTimeBlock -> snap.group(edit.group.id)?.let { group ->
            group.timeBlocks.firstOrNull { it.id == edit.old.id }?.let { old -> edit.copy(group = group, old = old) }
        }
        is Edit.RemoveTimeBlock -> snap.group(edit.group.id)?.let { group ->
            group.timeBlocks.firstOrNull { it.id == edit.block.id }?.let { block -> edit.copy(group = group, block = block) }
        }
        is Edit.ChangePauseRules -> snap.group(edit.group.id)?.let { edit.copy(group = it) }
        is Edit.SwitchActiveGroup -> snap.group(edit.to.id)?.let { edit.copy(to = it) }
        is Edit.DeleteGroup -> snap.group(edit.group.id)?.let { edit.copy(group = it) }
    }

    /** Adds [domain] to each of [groupIds]. Adding is always stricter, so this works mid-block. */
    suspend fun addDomainToGroups(domain: String, groupIds: Collection<String>) {
        val snap = snapshots.first()
        for (id in groupIds) {
            val group = snap.group(id) ?: continue
            apply(Edit.AddBlockedItem(group, BlockedItem.Domain(domain)))
        }
    }

    /** Creating or renaming a group never loosens a block, so these skip LockPolicy. */
    suspend fun createGroup(name: String): String {
        val id = UUID.randomUUID().toString()
        dao.insertGroup(newGroupRow(id = id, name = name.trim(), isActive = false))
        AppLog.i("Edit", "Created group ${name.trim()}")
        return id
    }

    suspend fun renameGroup(id: String, name: String) {
        dao.renameGroup(id, name.trim())
        AppLog.i("Edit", "Renamed group $id to ${name.trim()}")
    }

    // ---- Focus now and pauses -------------------------------------------------------------

    /** Starts a Focus now session. Refused while one is already running, so sessions never overlap. */
    suspend fun startFocus(
        groupId: String,
        minutes: Long,
        now: LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS),
    ): LockDecision {
        val snap = snapshots.first()
        val running = snap.focusAt(now)
        if (running != null) {
            return LockDecision.Refused("Focus now is already running until ${running.end.toLocalTime().truncatedTo(ChronoUnit.MINUTES)}.")
        }
        val group = snap.group(groupId) ?: return LockDecision.Refused("That group no longer exists.")
        val end = now.plusMinutes(minutes)
        dao.insertFocusSession(FocusSessionEntity(groupId = groupId, start = now.toString(), end = end.toString()))
        AppLog.i("Focus", "Started $minutes min on ${group.name} until $end")
        return LockDecision.Allowed
    }

    /** Starts a pause after the countdown. Checked again here in case the rules changed meanwhile. */
    suspend fun startPause(
        minutes: Int,
        now: LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS),
    ): LockDecision {
        val snap = snapshots.first()
        val options = snap.pauseOptionsAt(now) ?: return LockDecision.Refused("Nothing is blocking right now.")
        if (!options.canPause) return LockDecision.Refused("No pauses left today.")
        if (minutes !in options.durationsMinutes) return LockDecision.Refused("$minutes minutes isn't allowed right now.")

        val end = now.plusMinutes(minutes.toLong())
        dao.insertPause(PauseEntity(start = now.toString(), end = end.toString()))
        val enforcing = snap.stateAt(now)?.enforcingGroups.orEmpty().joinToString { it.name }
        AppLog.i("Pause", "Started $minutes min until $end (enforcing: $enforcing; ${options.remainingToday - 1} left today)")
        return LockDecision.Allowed
    }

    // ---- Visited sites --------------------------------------------------------------------

    suspend fun recordVisit(domain: String, now: LocalDateTime = LocalDateTime.now()) {
        dao.recordVisit(domain, day = now.toLocalDate().toString(), time = now.truncatedTo(ChronoUnit.SECONDS).toString())
    }

    /** Domains visited in the last 30 days, most visited in the last 7 days first. */
    fun visitedSites(today: LocalDate = LocalDate.now()): Flow<List<VisitedSite>> =
        dao.visitedSites(weekStart = today.minusDays(6).toString())

    /** Visit history is kept for 30 days; stats and old pauses for 60. */
    suspend fun pruneOldData(today: LocalDate = LocalDate.now()) {
        dao.deleteVisitsBefore(today.minusDays(VISIT_HISTORY_DAYS).toString())
        val statsCutoff = today.minusDays(STATS_DAYS).atStartOfDay().toString()
        dao.deleteStatEventsBefore(statsCutoff)
        dao.deletePausesBefore(statsCutoff)
    }

    // ---- Stats ----------------------------------------------------------------------------

    /** Counts a blocked attempt or an opened paper/link. [target] is a package name, domain or arXiv id. */
    suspend fun recordStat(kind: StatKind, target: String, now: LocalDateTime = LocalDateTime.now()) {
        dao.insertStatEvent(
            StatEventEntity(at = now.truncatedTo(ChronoUnit.SECONDS).toString(), kind = kind.name.lowercase(), target = target),
        )
    }

    /** Today's and this week's numbers, updated as things happen. */
    fun stats(today: LocalDate = LocalDate.now()): Flow<StatsCard> {
        val weekStart = Stats.weekStart(today)
        return combine(dao.statEventsSince(weekStart.atStartOfDay().toString()), dao.pauses()) { rows, pauseRows ->
            val events = rows.mapNotNull { row ->
                val kind = StatKind.entries.firstOrNull { it.name.equals(row.kind, ignoreCase = true) } ?: return@mapNotNull null
                StatEvent(LocalDateTime.parse(row.at), kind, row.target)
            }
            val pauses = pauseRows.map { Pause(LocalDateTime.parse(it.start), LocalDateTime.parse(it.end)) }
            StatsCard(
                today = Stats.summarise(events, pauses, from = today, to = today),
                week = Stats.summarise(events, pauses, from = weekStart, to = today),
            )
        }
    }

    suspend fun clearVisits() {
        dao.deleteAllVisits()
        AppLog.i("History", "Cleared visited sites")
    }

    // ---- Conversions ----------------------------------------------------------------------

    private fun newGroupRow(id: String, name: String, isActive: Boolean): GroupEntity {
        val defaults = PauseRules()
        return GroupEntity(
            id = id,
            name = name,
            isActive = isActive,
            pauseDurations = defaults.durationsMinutes.joinToString(","),
            pauseCountdownSeconds = defaults.countdownSeconds,
            pauseDailyLimit = defaults.dailyLimit,
        )
    }

    private fun rowOf(groupId: String, block: TimeBlock) = TimeBlockEntity(
        id = block.id,
        groupId = groupId,
        days = block.days.sorted().joinToString(",") { it.name },
        start = block.start.toString(),
        end = block.end.toString(),
    )

    private fun columnsOf(item: BlockedItem): Pair<String, String> = when (item) {
        is BlockedItem.PresetItem -> "preset" to item.preset.name
        is BlockedItem.App -> "app" to item.packageName
        is BlockedItem.Domain -> "domain" to item.domain
    }

    private fun toBlockedItem(row: BlockedItemEntity): BlockedItem? = when (row.type) {
        "preset" -> Preset.entries.firstOrNull { it.name == row.value }?.let { BlockedItem.PresetItem(it) }
        "app" -> BlockedItem.App(row.value)
        "domain" -> BlockedItem.Domain(row.value)
        else -> null
    }

    /** For log lines: names and domains only. */
    private fun describe(edit: Edit): String = when (edit) {
        is Edit.AddBlockedItem -> "add ${columnsOf(edit.item).second} to ${edit.group.name}"
        is Edit.RemoveBlockedItem -> "remove ${columnsOf(edit.item).second} from ${edit.group.name}"
        is Edit.AddTimeBlock -> "add time block ${edit.block.start}–${edit.block.end} to ${edit.group.name}"
        is Edit.ChangeTimeBlock -> "change time block ${edit.old.start}–${edit.old.end} to ${edit.new.start}–${edit.new.end} in ${edit.group.name}"
        is Edit.RemoveTimeBlock -> "remove time block ${edit.block.start}–${edit.block.end} from ${edit.group.name}"
        is Edit.ChangePauseRules -> "change pause rules of ${edit.group.name} to ${edit.newRules}"
        is Edit.SwitchActiveGroup -> "switch active group to ${edit.to.name}"
        is Edit.DeleteGroup -> "delete group ${edit.group.name}"
    }

    companion object {
        const val DEFAULT_GROUP_ID = "default"
        private const val VISIT_HISTORY_DAYS = 30L
        private const val STATS_DAYS = 60L

        /**
         * Turns what the user typed ("https://www.Reddit.com/r/x", "reddit.com") into a domain
         * rule ("reddit.com"), or null if it isn't one. "www." is dropped so the rule covers the
         * whole site, since subdomains are matched too.
         */
        fun normaliseDomain(text: String): String? = AddressBar.domainOf(text)?.removePrefix("www.")
    }
}
