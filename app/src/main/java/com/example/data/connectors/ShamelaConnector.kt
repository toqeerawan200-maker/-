package com.example.data.connectors

import android.util.Log
import com.example.data.local.ScholarlyDao
import com.example.data.model.BookCategory
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder

class ShamelaConnector(
    private val dao: ScholarlyDao
) : LibraryConnector {
    companion object {
        private const val TAG = "ShamelaConnector"
        const val BASE_URL = "https://shamela.ws"
        private val BOOK_LINK_REGEX = Regex(
            """<a[^>]+href=["'](https?://shamela\.ws/book/\d+[^"']*|/book/\d+[^"']*)["'][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val TITLE_REGEX = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val H1_REGEX = Regex("""<h1[^>]*>(.*?)</h1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val NASS_DIV_REGEX = Regex(
            """<div[^>]+class=["'][^"']*\bnass\b[^"']*["'][^>]*>(.*?)</div>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val PARAGRAPH_REGEX = Regex("""<p[^>]*>(.*?)</p>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val NUMERIC_ENTITY_REGEX = Regex("""&#(\d+);""")

        fun decodeHtmlEntities(input: String): String {
            val base = input
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&laquo;", "«")
                .replace("&raquo;", "»")
            return NUMERIC_ENTITY_REGEX.replace(base) { match ->
                match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: match.value
            }
        }
    }

    override val source: LibrarySource = LibrarySource.SHAMELA

    private val client get() = AppNetworkClient.fastApiClient

    override suspend fun checkHealth(): ConnectorStatus = withContext(Dispatchers.IO) {
        val localCount = dao.countBySource(source.id)
        val liveReachable = runCatching {
            val req = Request.Builder()
                .url(BASE_URL)
                .header("User-Agent", "AlBaheth-Android/1.0")
                .head()
                .build()
            client.newCall(req).execute().use { it.isSuccessful || it.code in 200..499 }
        }.onFailure { err ->
            Log.w(TAG, "Shamela live health check offline/skipped safely: ${err.message}")
        }.getOrDefault(false)

        ConnectorStatus(
            source = source,
            isConnected = localCount > 0 || liveReachable,
            indexedCount = localCount,
            modeLabel = if (liveReachable) "لائیو (shamela.ws) + مقامی انڈیکس" else "مقامی انڈیکس (آف لائن محفوظ)"
        )
    }

    /**
     * Error-safe live lookup on shamela.ws that only extracts verified book URLs actually returned
     * by the Shamela HTML response; never fabricates URLs or page numbers if unreachable.
     */
    suspend fun searchLiveVerifiedLinks(query: String): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val trimmed = BookLinkSanitizer.cleanCoreBookTitle(query)
            if (trimmed.isBlank()) return@withContext emptyList()
            runCatching {
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val req = Request.Builder()
                    .url("$BASE_URL/search?term=$encoded")
                    .header("User-Agent", "Mozilla/5.0 (Android; AlBaheth Research App)")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching emptyList()
                    val html = resp.body?.string().orEmpty().take(160_000)
                    BOOK_LINK_REGEX.findAll(html)
                        .map { match ->
                            val rawHref = match.groupValues[1].trim()
                            val fullUrl = if (rawHref.startsWith("/")) "$BASE_URL$rawHref" else rawHref
                            val title = decodeHtmlEntities(
                                match.groupValues[2]
                                    .replace(Regex("<[^>]+>"), " ")
                                    .replace(Regex("\\s+"), " ")
                                    .trim()
                            )
                            title to fullUrl
                        }
                        .filter { it.first.length >= 3 && it.second.startsWith("https://shamela.ws/book/") }
                        .distinctBy { it.second }
                        .take(8)
                        .toList()
                }
            }.onFailure { err ->
                Log.w(TAG, "Safe Shamela live search skipped: ${err.message}")
            }.getOrDefault(emptyList())
        }

    suspend fun fetchBookPage(bookId: String, pageNumber: Int): LiveRemoteBookPage? =
        withContext(Dispatchers.IO) {
            val safeId = bookId.filter { it.isDigit() }
            if (safeId.isBlank()) return@withContext null
            val safePage = pageNumber.coerceAtLeast(1)
            val pageUrl = if (safePage == 1) "$BASE_URL/book/$safeId/1" else "$BASE_URL/book/$safeId/$safePage"

            runCatching {
                val req = Request.Builder()
                    .url(pageUrl)
                    .header("User-Agent", "Mozilla/5.0 (Android; AlBaheth Research App)")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val html = resp.body?.string().orEmpty()
                    parseShamelaPageHtml(safeId, safePage, html)
                }
            }.onFailure { err ->
                Log.w(TAG, "Safe Shamela book page fetch skipped for $safeId/$safePage: ${err.message}")
            }.getOrNull()
        }

    fun parseShamelaPageHtml(bookId: String, pageNumber: Int, html: String): LiveRemoteBookPage? {
        if (html.isBlank()) return null

        val nassBlock = NASS_DIV_REGEX.find(html)?.groupValues?.get(1)
        val rawBody = when {
            !nassBlock.isNullOrBlank() -> nassBlock
            else -> {
                val paras = PARAGRAPH_REGEX.findAll(html)
                    .map { it.groupValues[1] }
                    .filter { it.length > 25 && !it.contains("shamela", ignoreCase = true) }
                    .joinToString("\n")
                paras
            }
        }

        val cleanedText = decodeHtmlEntities(
            rawBody
                .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                .replace(Regex("</?(?:p|div|br|li|h[1-6])[^>]*>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("[ \\t]+"), " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
        )
        if (cleanedText.isBlank()) return null

        val pageIdRegex = Regex("""(?:shamela\.ws)?/book/$bookId/(\d+)""", RegexOption.IGNORE_CASE)
        val discoveredMaxPage = pageIdRegex.findAll(html)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .maxOrNull() ?: pageNumber

        val rawTitle = H1_REGEX.find(html)?.groupValues?.get(1)
            ?: TITLE_REGEX.find(html)?.groupValues?.get(1)
            ?: "مکتبہ شاملہ"
        val cleanTitle = decodeHtmlEntities(
            rawTitle.replace(Regex("<[^>]+>"), " ")
                .substringBefore(" - المكتبة الشاملة")
                .substringBefore("|")
                .replace(Regex("\\s+"), " ")
                .trim()
        ).ifBlank { "مکتبہ شاملہ" }

        val totalPages = maxOf(discoveredMaxPage, pageNumber)
        return LiveRemoteBookPage(
            pageNumber = pageNumber,
            totalPages = totalPages,
            chapterTitle = cleanTitle,
            arabicText = cleanedText,
            volumeAndPage = "صفحہ $pageNumber از $totalPages",
            pageUrl = "$BASE_URL/book/$bookId/$pageNumber"
        )
    }

    override suspend fun fetchCandidates(
        categoryFilter: BookCategory?,
        authorFilter: String?
    ): List<LibraryPassage> = withContext(Dispatchers.IO) {
        runCatching {
            dao.getPassagesBySource(source.id)
                .map { it.toDomain() }
                .filter { passage ->
                    (categoryFilter == null || passage.category == categoryFilter) &&
                        (authorFilter.isNullOrBlank() || passage.author == authorFilter)
                }
        }.onFailure { err ->
            Log.e(TAG, "Error loading Shamela candidates safely", err)
        }.getOrDefault(emptyList())
    }
}
