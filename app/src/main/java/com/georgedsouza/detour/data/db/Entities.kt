package com.georgedsouza.detour.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Database rows. Values are stored as plain strings and numbers so the tables
// stay easy to read; DetourRepository converts them to the :core models.

@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isActive: Boolean,
    /** Comma-separated minutes, e.g. "5,15,30". */
    val pauseDurations: String,
    val pauseCountdownSeconds: Int,
    val pauseDailyLimit: Int,
)

@Entity(
    tableName = "time_blocks",
    foreignKeys = [ForeignKey(GroupEntity::class, ["id"], ["groupId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("groupId")],
)
data class TimeBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: String,
    /** Comma-separated day names, e.g. "MONDAY,TUESDAY". */
    val days: String,
    /** "HH:mm" */
    val start: String,
    /** "HH:mm" */
    val end: String,
)

@Entity(
    tableName = "blocked_items",
    foreignKeys = [ForeignKey(GroupEntity::class, ["id"], ["groupId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("groupId")],
)
data class BlockedItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: String,
    /** "preset", "app" or "domain". */
    val type: String,
    /** Preset name, package name or domain. */
    val value: String,
)

@Entity(
    tableName = "focus_sessions",
    foreignKeys = [ForeignKey(GroupEntity::class, ["id"], ["groupId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("groupId")],
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: String,
    /** ISO local date-time, e.g. "2026-12-02T09:00". */
    val start: String,
    val end: String,
)

/** One row per domain per day, for the Visited sites screen. Never full URLs. */
@Entity(tableName = "domain_visits", primaryKeys = ["domain", "day"])
data class DomainVisitEntity(
    val domain: String,
    /** ISO date, e.g. "2026-12-02". */
    val day: String,
    val count: Int,
    /** ISO local date-time. */
    val lastVisited: String,
)

@Entity(tableName = "pauses")
data class PauseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** ISO local date-time. */
    val start: String,
    val end: String,
)

/** A row of the Visited sites screen: not a table, just the shape of [DetourDao.visitedSites]'s result. */
data class VisitedSite(
    val domain: String,
    val weekVisits: Int,
    val totalVisits: Int,
    /** ISO local date-time. */
    val lastVisited: String,
)

/** A keyword searched on arXiv, e.g. "speculative decoding". */
@Entity(tableName = "topics", indices = [Index(value = ["keyword"], unique = true)])
data class TopicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
)

/** A cached arXiv result. Kept after it's read or dismissed so it doesn't come back as new. */
@Entity(tableName = "papers")
data class PaperEntity(
    @PrimaryKey val arxivId: String,
    val title: String,
    /** One name per line (names can contain commas). */
    val authors: String,
    val abstract: String,
    /** ISO date. */
    val published: String,
    /** ISO local date-time. */
    val fetchedAt: String,
    val opened: Boolean = false,
    val dismissed: Boolean = false,
)

/** A link saved to read later. */
@Entity(tableName = "saved_links")
data class SavedLinkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    /** ISO local date-time. */
    val addedAt: String,
    val opened: Boolean = false,
    val done: Boolean = false,
    /** Set when starred from an arXiv result. */
    val arxivId: String? = null,
)

/** One blocked attempt or one opened paper/link, for the Today / This week card. */
@Entity(tableName = "stat_events", indices = [Index("at")])
data class StatEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** ISO local date-time. */
    val at: String,
    /** "blocked" or "read". */
    val kind: String,
    /** Package name or domain for blocks; arXiv id or domain for reads. Never full URLs. */
    val target: String,
)
