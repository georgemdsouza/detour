package com.georgedsouza.detour.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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

    @Insert
    suspend fun insertTimeBlock(block: TimeBlockEntity)

    @Insert
    suspend fun insertBlockedItem(item: BlockedItemEntity)

    @Insert
    suspend fun insertFocusSession(session: FocusSessionEntity)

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
}
