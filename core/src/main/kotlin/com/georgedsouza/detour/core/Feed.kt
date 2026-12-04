package com.georgedsouza.detour.core

import java.time.LocalDateTime

/** A link the user saved to read later (pasted, shared in, or starred from arXiv). */
data class SavedLink(
    val id: Long,
    val url: String,
    val title: String,
    val addedAt: LocalDateTime,
    val opened: Boolean = false,
    val done: Boolean = false,
    /** Set when the link was starred from an arXiv result. */
    val arxivId: String? = null,
)

/** An arXiv result and what the user has done with it. */
data class FeedPaper(
    val paper: Paper,
    val opened: Boolean = false,
    val dismissed: Boolean = false,
)

/** The feed as shown: saved links, then papers, plus the archive of done links. */
data class ArrangedFeed(
    val links: List<SavedLink>,
    val papers: List<FeedPaper>,
    val archive: List<SavedLink>,
)

object Feed {

    private const val REFRESH_AFTER_MINUTES = 60L

    /**
     * Saved links first, then papers. Within each, unread before read (opened items sink to
     * the bottom) and newest first. Dismissed papers, and papers already saved as links, are left out.
     */
    fun arrange(links: List<SavedLink>, papers: List<FeedPaper>): ArrangedFeed {
        val active = links.filter { !it.done }
        val savedPaperIds = links.mapNotNull { it.arxivId }.toSet()
        return ArrangedFeed(
            links = active.sortedWith(compareBy<SavedLink> { it.opened }.thenByDescending { it.addedAt }),
            papers = papers
                .filter { !it.dismissed && it.paper.id !in savedPaperIds }
                .sortedWith(compareBy<FeedPaper> { it.opened }.thenByDescending { it.paper.published }),
            archive = links.filter { it.done }.sortedByDescending { it.addedAt },
        )
    }

    /** arXiv results are cached; fetch again when there's nothing cached or it's over an hour old. */
    fun needsRefresh(lastFetched: LocalDateTime?, now: LocalDateTime): Boolean =
        lastFetched == null || lastFetched.isBefore(now.minusMinutes(REFRESH_AFTER_MINUTES))
}
