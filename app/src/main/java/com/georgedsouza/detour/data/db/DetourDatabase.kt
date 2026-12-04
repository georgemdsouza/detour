package com.georgedsouza.detour.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GroupEntity::class,
        TimeBlockEntity::class,
        BlockedItemEntity::class,
        FocusSessionEntity::class,
        PauseEntity::class,
        DomainVisitEntity::class,
        TopicEntity::class,
        PaperEntity::class,
        SavedLinkEntity::class,
    ],
    version = 3,
    // Schema files in app/schemas/ record each version, so migrations can be checked against them.
    exportSchema = true,
)
abstract class DetourDatabase : RoomDatabase() {

    abstract fun dao(): DetourDao

    abstract fun feedDao(): FeedDao

    companion object {
        fun create(context: Context): DetourDatabase =
            Room.databaseBuilder(context, DetourDatabase::class.java, "detour.db")
                .addMigrations(MIGRATION_2_3)
                // Last resort if a migration is ever missing: start fresh rather than crash,
                // so blocking keeps working. Every schema change should add a migration above.
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()

        /**
         * Version 3 adds the reading feed. Existing groups, history and pauses are kept.
         * The SQL is copied from app/schemas/.../3.json, which Room generates from the entities.
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `topics` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `keyword` TEXT NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_topics_keyword` ON `topics` (`keyword`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `papers` (`arxivId` TEXT NOT NULL, `title` TEXT NOT NULL, `authors` TEXT NOT NULL, " +
                        "`abstract` TEXT NOT NULL, `published` TEXT NOT NULL, `fetchedAt` TEXT NOT NULL, `opened` INTEGER NOT NULL, " +
                        "`dismissed` INTEGER NOT NULL, PRIMARY KEY(`arxivId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_links` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `url` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `addedAt` TEXT NOT NULL, `opened` INTEGER NOT NULL, `done` INTEGER NOT NULL, `arxivId` TEXT)",
                )
            }
        }
    }
}
