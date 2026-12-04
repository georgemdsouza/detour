package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class FeedTest {

    private val now = LocalDateTime.of(2026, 12, 4, 12, 0)

    private fun paper(id: String, day: Int, opened: Boolean = false, dismissed: Boolean = false) =
        FeedPaper(Paper(id, "T$id", listOf("A"), "abs", LocalDate.of(2026, 12, day)), opened = opened, dismissed = dismissed)

    private fun link(id: Long, addedHour: Int, opened: Boolean = false, done: Boolean = false) =
        SavedLink(id, "https://example.com/$id", "L$id", now.withHour(addedHour), opened = opened, done = done)

    @Test
    fun `saved links come first, then papers, unread before read and newest first within each`() {
        val feed = Feed.arrange(
            links = listOf(link(1, 8), link(2, 9, opened = true), link(3, 10), link(4, 11, done = true)),
            papers = listOf(paper("a", 1), paper("b", 3, opened = true), paper("c", 2), paper("d", 4, dismissed = true)),
        )

        assertEquals(listOf(3L, 1L, 2L), feed.links.map { it.id })
        assertEquals(listOf("c", "a", "b"), feed.papers.map { it.paper.id })
        assertEquals(listOf(4L), feed.archive.map { it.id })
    }

    @Test
    fun `papers already saved as links are not shown twice`() {
        val saved = link(1, 8).copy(arxivId = "a")

        val feed = Feed.arrange(links = listOf(saved), papers = listOf(paper("a", 1), paper("b", 2)))

        assertEquals(listOf("b"), feed.papers.map { it.paper.id })
    }

    @Test
    fun `refresh when never fetched or older than an hour`() {
        assertTrue(Feed.needsRefresh(lastFetched = null, now = now))
        assertTrue(Feed.needsRefresh(lastFetched = now.minusMinutes(61), now = now))
        assertFalse(Feed.needsRefresh(lastFetched = now.minusMinutes(59), now = now))
    }
}
