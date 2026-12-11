package com.georgedsouza.detour.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DetourDao {

    // Each Flow re-emits whenever its table changes.

    @Query("SELECT * FROM groups")
    fun groups(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM time_blocks")
    fun timeBlocks(): Flow<List<TimeBlockEntity>>

    @Query("SELECT * FROM blocked_items")
    fun blockedItems(): Flow<List<BlockedItemEntity>>

    @Query("SELECT * FROM focus_sessions")
    fun focusSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM pauses")
    fun pauses(): Flow<List<PauseEntity>>

    @Query("SELECT COUNT(*) FROM groups")
    suspend fun groupCount(): Int

    @Insert
    suspend fun insertGroup(group: GroupEntity)

    @Query("UPDATE groups SET name = :name WHERE id = :id")
    suspend fun renameGroup(id: String, name: String)

    @Query("UPDATE groups SET pauseDurations = :durations, pauseCountdownSeconds = :countdownSeconds, pauseDailyLimit = :dailyLimit WHERE id = :id")
    suspend fun updatePauseRules(id: String, durations: String, countdownSeconds: Int, dailyLimit: Int)

    @Query("UPDATE groups SET isActive = (id = :id)")
    suspend fun setActiveGroup(id: String)

    // Deleting a group also deletes its time blocks, blocked items and focus sessions
    // (the ForeignKey.CASCADE in Entities.kt).
    @Query("DELETE FROM groups WHERE id = :id")
    suspend fun deleteGroup(id: String)

    @Insert
    suspend fun insertTimeBlock(block: TimeBlockEntity)

    @Update
    suspend fun updateTimeBlock(block: TimeBlockEntity)

    @Query("DELETE FROM time_blocks WHERE id = :id")
    suspend fun deleteTimeBlock(id: Long)

    @Insert
    suspend fun insertBlockedItem(item: BlockedItemEntity)

    @Query("SELECT COUNT(*) FROM blocked_items WHERE groupId = :groupId AND type = :type AND value = :value")
    suspend fun countBlockedItem(groupId: String, type: String, value: String): Int

    @Query("DELETE FROM blocked_items WHERE groupId = :groupId AND type = :type AND value = :value")
    suspend fun deleteBlockedItem(groupId: String, type: String, value: String)

    @Insert
    suspend fun insertFocusSession(session: FocusSessionEntity)

    @Insert
    suspend fun insertPause(pause: PauseEntity)

    @Query("UPDATE domain_visits SET count = count + 1, lastVisited = :time WHERE domain = :domain AND day = :day")
    suspend fun incrementVisit(domain: String, day: String, time: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVisit(visit: DomainVisitEntity)

    /** Adds one visit to today's row for [domain], creating the row if needed. */
    @Transaction
    suspend fun recordVisit(domain: String, day: String, time: String) {
        if (incrementVisit(domain, day, time) == 0) insertVisit(DomainVisitEntity(domain, day, count = 1, lastVisited = time))
    }

    @Query("DELETE FROM domain_visits WHERE day < :day")
    suspend fun deleteVisitsBefore(day: String)

    @Insert
    suspend fun insertStatEvent(event: StatEventEntity)

    /** Events since [since] (ISO date-time), for the stats card. */
    @Query("SELECT * FROM stat_events WHERE at >= :since")
    fun statEventsSince(since: String): Flow<List<StatEventEntity>>

    @Query("DELETE FROM stat_events WHERE at < :before")
    suspend fun deleteStatEventsBefore(before: String)

    @Query("DELETE FROM pauses WHERE `end` < :before")
    suspend fun deletePausesBefore(before: String)

    @Query("DELETE FROM domain_visits")
    suspend fun deleteAllVisits()

    /** One row per domain, most visited since [weekStart] first. */
    @Query(
        """
        SELECT domain,
               SUM(CASE WHEN day >= :weekStart THEN count ELSE 0 END) AS weekVisits,
               SUM(count) AS totalVisits,
               MAX(lastVisited) AS lastVisited
        FROM domain_visits
        GROUP BY domain
        ORDER BY weekVisits DESC, totalVisits DESC
        """,
    )
    fun visitedSites(weekStart: String): Flow<List<VisitedSite>>
}
