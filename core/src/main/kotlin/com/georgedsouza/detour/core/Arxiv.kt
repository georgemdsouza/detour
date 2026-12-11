package com.georgedsouza.detour.core

import java.net.URLEncoder
import java.time.LocalDate
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** A research paper, from any source. */
data class Paper(
    /** arXiv id without version, e.g. "2412.01234". */
    val id: String,
    val title: String,
    val authors: List<String>,
    val abstract: String,
    val published: LocalDate,
)

/** Builds arXiv API requests and reading links. */
object ArxivQuery {

    /** Papers matching any of [topics] as a phrase, newest first. */
    fun url(topics: List<String>, maxResults: Int): String {
        val query = topics.joinToString(" OR ") { "all:\"${it.trim()}\"" }
        return "https://export.arxiv.org/api/query?search_query=${URLEncoder.encode(query, "UTF-8")}" +
            "&sortBy=submittedDate&sortOrder=descending&max_results=$maxResults"
    }

    fun htmlUrl(id: String) = "https://arxiv.org/html/$id"

    fun pdfUrl(id: String) = "https://arxiv.org/pdf/$id"

    // arxiv.org/abs|pdf|html/<id>, where <id> is new-style "2412.01234" or old-style
    // "hep-th/9711200", optionally followed by a version ("v2") and ".pdf".
    private val paperLink = Regex(
        """^https?://(?:www\.|export\.)?arxiv\.org/(?:abs|pdf|html)/([a-z-]+(?:\.[a-z]{2})?/\d{7}|\d{4}\.\d{4,5})(?:v\d+)?(?:\.pdf)?(?:[/?#].*)?$""",
        RegexOption.IGNORE_CASE,
    )

    /** The paper id in an arXiv link (abstract, PDF or HTML page), or null for any other link. */
    fun idFromUrl(url: String): String? = paperLink.find(url.trim())?.groupValues?.get(1)
}

/** Reads the Atom XML the arXiv API returns. */
object ArxivAtomParser {

    /** The papers in [xml]; empty if it isn't a feed (e.g. an error page). */
    fun parse(xml: String): List<Paper> {
        val document = runCatching {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
        }.getOrNull() ?: return emptyList()

        val entries = document.getElementsByTagName("entry")
        val papers = mutableListOf<Paper>()
        for (i in 0 until entries.length) {
            val entry = entries.item(i) as Element
            val idUrl = entry.text("id") ?: continue
            val authorNodes = entry.getElementsByTagName("name")
            papers += Paper(
                id = idUrl.substringAfter("/abs/").replace(Regex("v\\d+$"), ""),
                title = tidy(entry.text("title").orEmpty()),
                authors = (0 until authorNodes.length).map { tidy(authorNodes.item(it).textContent) },
                abstract = tidy(entry.text("summary").orEmpty()),
                published = LocalDate.parse(entry.text("published").orEmpty().take(10)),
            )
        }
        return papers
    }

    /** Text of the first direct child named [tag]. */
    private fun Element.text(tag: String): String? {
        val nodes = getElementsByTagName(tag)
        return if (nodes.length == 0) null else nodes.item(0).textContent
    }

    /** arXiv wraps titles and abstracts across lines; join them back into single-spaced text. */
    private fun tidy(text: String) = text.trim().replace(Regex("\\s+"), " ")
}
