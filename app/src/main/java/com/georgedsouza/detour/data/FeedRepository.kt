package com.georgedsouza.detour.data

import android.content.SharedPreferences
import com.georgedsouza.detour.core.AddressBar
import com.georgedsouza.detour.core.ArrangedFeed
import com.georgedsouza.detour.core.ArxivQuery
import com.georgedsouza.detour.core.Feed
import com.georgedsouza.detour.core.FeedPaper
import com.georgedsouza.detour.core.Paper
import com.georgedsouza.detour.core.SavedLink
import com.georgedsouza.detour.core.StatKind
import com.georgedsouza.detour.data.db.FeedDao
import com.georgedsouza.detour.data.db.PaperEntity
import com.georgedsouza.detour.data.db.SavedLinkEntity
import com.georgedsouza.detour.data.db.TopicEntity
import com.georgedsouza.detour.data.papers.PaperSource
import com.georgedsouza.detour.system.logging.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** How the last refresh went, for the feed screen to show. */
sealed interface RefreshResult {
    data object NoTopics : RefreshResult
    data object UpToDate : RefreshResult
    data class Fetched(val count: Int) : RefreshResult
    data class Failed(val message: String) : RefreshResult
}

class FeedRepository(
    private val dao: FeedDao,
    private val source: PaperSource,
    private val prefs: SharedPreferences,
    /** Where opened papers and links are counted for the stats card. */
    private val stats: DetourRepository,
) {

    val topics: Flow<List<TopicEntity>> = dao.topics()

    /** Saved links and papers, arranged for display. Re-emits on every change. */
    val feed: Flow<ArrangedFeed> = combine(dao.savedLinks(), dao.papers()) { linkRows, paperRows ->
        Feed.arrange(links = linkRows.map(::toLink), papers = paperRows.map(::toPaper))
    }

    /** Fetches from arXiv unless the cache is under an hour old. Pass [force] for pull-to-refresh. */
    suspend fun refresh(force: Boolean = false, now: LocalDateTime = LocalDateTime.now()): RefreshResult {
        val topics = dao.topicKeywords()
        if (topics.isEmpty()) return RefreshResult.NoTopics
        if (!force && !Feed.needsRefresh(lastFetched(), now)) return RefreshResult.UpToDate

        return try {
            val papers = source.search(topics)
            val fetchedAt = now.truncatedTo(ChronoUnit.SECONDS).toString()
            dao.insertPapers(papers.map { toRow(it, fetchedAt) })
            dao.deleteUntouchedPapersExcept(papers.map { it.id })
            prefs.edit().putString(KEY_LAST_FETCHED, fetchedAt).apply()
            AppLog.i("Feed", "Fetched ${papers.size} papers for ${topics.size} topics")
            RefreshResult.Fetched(papers.size)
        } catch (e: Exception) {
            AppLog.w("Feed", "arXiv fetch failed: ${e.javaClass.simpleName}: ${e.message}")
            RefreshResult.Failed("Couldn't reach arXiv. Check your connection and pull down to try again.")
        }
    }

    suspend fun addTopic(keyword: String) {
        val clean = keyword.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return
        dao.insertTopic(TopicEntity(keyword = clean))
        markStale()
    }

    suspend fun removeTopic(id: Long) {
        dao.deleteTopic(id)
        markStale()
    }

    /**
     * Saves [url] to read later. Returns false if it's already saved.
     *
     * An arXiv link (abstract, PDF or HTML page) is stored as the paper's HTML page with its id,
     * so the reader can fall back to the PDF when there is no HTML version, and a paper you
     * already starred counts as already saved.
     */
    suspend fun saveLink(url: String, title: String?, arxivId: String? = null, now: LocalDateTime = LocalDateTime.now()): Boolean {
        val paperId = arxivId ?: ArxivQuery.idFromUrl(url)
        val savedUrl = if (paperId != null) ArxivQuery.htmlUrl(paperId) else url
        if (dao.countLinks(savedUrl) > 0) return false
        val domain = AddressBar.domainOf(savedUrl)
        dao.insertLink(
            SavedLinkEntity(
                url = savedUrl,
                title = title?.takeIf { it.isNotBlank() } ?: domain?.removePrefix("www.") ?: url,
                addedAt = now.truncatedTo(ChronoUnit.SECONDS).toString(),
                arxivId = paperId,
            ),
        )
        AppLog.i("Feed", if (paperId != null) "Saved an arXiv paper" else "Saved a link from ${domain ?: "unknown site"}")
        return true
    }

    /** Star: moves an arXiv result into saved links. */
    suspend fun star(paper: Paper) = saveLink(ArxivQuery.htmlUrl(paper.id), paper.title, arxivId = paper.id)

    suspend fun dismiss(paperId: String) = dao.dismissPaper(paperId)

    suspend fun markPaperOpened(paperId: String) {
        dao.markPaperOpened(paperId)
        stats.recordStat(StatKind.READ, paperId)
        AppLog.i("Feed", "Opened paper $paperId")
    }

    suspend fun markLinkOpened(linkId: Long, url: String) {
        dao.markLinkOpened(linkId)
        stats.recordStat(StatKind.READ, AddressBar.domainOf(url) ?: "link")
    }

    suspend fun setDone(linkId: Long, done: Boolean) = dao.setLinkDone(linkId, done)

    suspend fun deleteLink(linkId: Long) = dao.deleteLink(linkId)

    private fun lastFetched(): LocalDateTime? = prefs.getString(KEY_LAST_FETCHED, null)?.let(LocalDateTime::parse)

    /** Topics changed: the next refresh should fetch, whatever the time. */
    private fun markStale() = prefs.edit().remove(KEY_LAST_FETCHED).apply()

    private fun toRow(paper: Paper, fetchedAt: String) = PaperEntity(
        arxivId = paper.id,
        title = paper.title,
        authors = paper.authors.joinToString("\n"),
        abstract = paper.abstract,
        published = paper.published.toString(),
        fetchedAt = fetchedAt,
    )

    private fun toPaper(row: PaperEntity) = FeedPaper(
        paper = Paper(
            id = row.arxivId,
            title = row.title,
            authors = row.authors.split("\n").filter(String::isNotBlank),
            abstract = row.abstract,
            published = LocalDate.parse(row.published),
        ),
        opened = row.opened,
        dismissed = row.dismissed,
    )

    private fun toLink(row: SavedLinkEntity) = SavedLink(
        id = row.id,
        url = row.url,
        title = row.title,
        addedAt = LocalDateTime.parse(row.addedAt),
        opened = row.opened,
        done = row.done,
        arxivId = row.arxivId,
    )

    companion object {
        private const val KEY_LAST_FETCHED = "lastFetched"
    }
}
