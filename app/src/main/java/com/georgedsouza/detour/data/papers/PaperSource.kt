package com.georgedsouza.detour.data.papers

import com.georgedsouza.detour.core.ArxivAtomParser
import com.georgedsouza.detour.core.ArxivQuery
import com.georgedsouza.detour.core.Paper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Somewhere papers come from. arXiv for now; Semantic Scholar etc. would be other implementations. */
interface PaperSource {
    /** Recent papers matching any of [topics], newest first. Throws IOException when offline or the source fails. */
    suspend fun search(topics: List<String>): List<Paper>
}

class ArxivSource : PaperSource {

    override suspend fun search(topics: List<String>): List<Paper> = withContext(Dispatchers.IO) {
        val connection = URL(ArxivQuery.url(topics, MAX_RESULTS)).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            // arXiv asks API users to identify themselves.
            connection.setRequestProperty("User-Agent", "Detour/0.1 (personal reading app)")
            val code = connection.responseCode
            if (code != 200) throw IOException("arXiv returned HTTP $code")
            ArxivAtomParser.parse(connection.inputStream.bufferedReader().readText())
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val MAX_RESULTS = 30
        private const val TIMEOUT_MS = 15_000
    }
}
