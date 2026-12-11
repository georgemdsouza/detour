package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ArxivTest {

    private fun sample(): String = javaClass.getResource("/arxiv_sample.xml")!!.readText()

    @Test
    fun `parses entries with tidy whitespace and ids without version`() {
        val papers = ArxivAtomParser.parse(sample())

        assertEquals(2, papers.size)
        val first = papers[0]
        assertEquals("2412.01234", first.id)
        assertEquals("Faster Inference with Speculative Decoding", first.title)
        assertEquals("We show that draft models speed up decoding.", first.abstract)
        assertEquals(listOf("Ada Lovelace", "Alan Turing"), first.authors)
        assertEquals(LocalDate.of(2024, 12, 2), first.published)
        assertEquals("hep-th/9901001", papers[1].id)
    }

    @Test
    fun `an empty or broken response gives no papers instead of crashing`() {
        assertEquals(emptyList<Paper>(), ArxivAtomParser.parse(""))
        assertEquals(emptyList<Paper>(), ArxivAtomParser.parse("<html>rate limited</html>"))
    }

    @Test
    fun `query asks for any topic as a phrase, newest first`() {
        val url = ArxivQuery.url(listOf("speculative decoding", "RAG"), maxResults = 30)

        assertTrue(url.startsWith("https://export.arxiv.org/api/query?search_query="))
        assertTrue(url.contains("all%3A%22speculative+decoding%22+OR+all%3A%22RAG%22"))
        assertTrue(url.contains("sortBy=submittedDate&sortOrder=descending&max_results=30"))
    }

    @Test
    fun `reading links prefer the HTML version`() {
        assertEquals("https://arxiv.org/html/2412.01234", ArxivQuery.htmlUrl("2412.01234"))
        assertEquals("https://arxiv.org/pdf/2412.01234", ArxivQuery.pdfUrl("2412.01234"))
    }

    @Test
    fun `finds the paper id in arXiv abstract, PDF and HTML links`() {
        assertEquals("2412.01234", ArxivQuery.idFromUrl("https://arxiv.org/abs/2412.01234"))
        assertEquals("2412.01234", ArxivQuery.idFromUrl("https://arxiv.org/pdf/2412.01234v2"))
        assertEquals("2412.01234", ArxivQuery.idFromUrl("https://arxiv.org/pdf/2412.01234v2.pdf"))
        assertEquals("2412.01234", ArxivQuery.idFromUrl("https://www.arxiv.org/html/2412.01234v1#S3"))
        assertEquals("2412.01234", ArxivQuery.idFromUrl("http://export.arxiv.org/abs/2412.01234?context=cs"))
    }

    @Test
    fun `finds old-style ids that contain a slash`() {
        assertEquals("hep-th/9711200", ArxivQuery.idFromUrl("https://arxiv.org/abs/hep-th/9711200v3"))
        assertEquals("math.GT/0309136", ArxivQuery.idFromUrl("https://arxiv.org/pdf/math.GT/0309136"))
    }

    @Test
    fun `other links have no paper id`() {
        assertEquals(null, ArxivQuery.idFromUrl("https://example.com/abs/2412.01234"))
        assertEquals(null, ArxivQuery.idFromUrl("https://notarxiv.org/abs/2412.01234"))
        assertEquals(null, ArxivQuery.idFromUrl("https://arxiv.org/list/cs.LG/recent"))
        assertEquals(null, ArxivQuery.idFromUrl("not a url"))
    }
}
