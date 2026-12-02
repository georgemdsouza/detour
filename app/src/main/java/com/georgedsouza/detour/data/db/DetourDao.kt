package com.georgedsouza.detour.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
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
}
