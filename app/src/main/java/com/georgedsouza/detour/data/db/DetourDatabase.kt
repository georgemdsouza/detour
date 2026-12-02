package com.georgedsouza.detour.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        GroupEntity::class,
        TimeBlockEntity::class,
        BlockedItemEntity::class,
        FocusSessionEntity::class,
        PauseEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class DetourDatabase : RoomDatabase() {

    abstract fun dao(): DetourDao

    companion object {
        fun create(context: Context): DetourDatabase =
            Room.databaseBuilder(context, DetourDatabase::class.java, "detour.db").build()
    }
}
