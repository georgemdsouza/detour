package com.georgedsouza.detour.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Topics, cached papers and saved links for the reading feed. */
@Dao
interface FeedDao {

    @Query("SELECT * FROM topics ORDER BY keyword")
    fun topics(): Flow<List<TopicEntity>>

    @Query("SELECT keyword FROM topics")
    suspend fun topicKeywords(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTopic(topic: TopicEntity)

    @Query("DELETE FROM topics WHERE id = :id")
    suspend fun deleteTopic(id: Long)

    @Query("SELECT * FROM papers")
    fun papers(): Flow<List<PaperEntity>>

    /** New papers are added; ones already cached keep their read and dismissed marks. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPapers(papers: List<PaperEntity>)

    /** Drops cached results that are no longer returned and that the user never touched. */
    @Query("DELETE FROM papers WHERE opened = 0 AND dismissed = 0 AND arxivId NOT IN (:keep)")
    suspend fun deleteUntouchedPapersExcept(keep: List<String>)

    @Query("UPDATE papers SET opened = 1 WHERE arxivId = :id")
    suspend fun markPaperOpened(id: String)

    @Query("UPDATE papers SET dismissed = 1 WHERE arxivId = :id")
    suspend fun dismissPaper(id: String)

    @Query("SELECT * FROM saved_links")
    fun savedLinks(): Flow<List<SavedLinkEntity>>

    @Insert
    suspend fun insertLink(link: SavedLinkEntity)

    @Query("SELECT COUNT(*) FROM saved_links WHERE url = :url")
    suspend fun countLinks(url: String): Int

    @Query("UPDATE saved_links SET opened = 1 WHERE id = :id")
    suspend fun markLinkOpened(id: Long)

    @Query("UPDATE saved_links SET done = :done WHERE id = :id")
    suspend fun setLinkDone(id: Long, done: Boolean)

    @Query("DELETE FROM saved_links WHERE id = :id")
    suspend fun deleteLink(id: Long)
}
