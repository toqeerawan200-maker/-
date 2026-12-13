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

class AlJamiConnector(
    private val dao: ScholarlyDao
) : LibraryConnector {
    companion object {
        private const val TAG = "AlJamiConnector"
        const val BASE_URL = "https://aljam3.com"
        const val MCP_URL = "https://aljam3.com/mcp"
        private val ARTICLE_LINK_REGEX = Regex(
            """<a[^>]+href=["'](https?://(?:www\.)?aljam3\.com/[^"'#?]+)["'][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val ARTICLE_CONTENT_REGEX = Regex(
            """<(?:div[^>]+class=["'][^"']*(?:entry-content|post-content|article-content|the-content)[^"']*["']|article\b[^>]*)>(.*?)</(?:div|article)>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val TITLE_REGEX = Regex("""<h1[^>]*>(.*?)</h1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    }

    override val source: LibrarySource = LibrarySource.AL_JAMI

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
            Log.w(TAG, "Al-Jami live health check offline/skipped safely: ${err.message}")
        }.getOrDefault(false)

        ConnectorStatus(
            source = source,
            isConnected = localCount > 0 || liveReachable,
            indexedCount = localCount,
            modeLabel = if (liveReachable) "لائیو (aljam3.com) + مقامی انڈیکس" else "مقامی انڈیکس (آف لائن محفوظ)"
        )
    }

    suspend fun searchLiveVerifiedLinks(query: String): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val trimmed = BookLinkSanitizer.cleanCoreBookTitle(query)
            if (trimmed.length < 2) return@withContext emptyList()
            runCatching {
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val req = Request.Builder()
                    .url("$BASE_URL/?s=$encoded")
                    .header("User-Agent", "Mozilla/5.0 (Android; AlBaheth Research App)")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching emptyList()
                    val html = resp.body?.string().orEmpty().take(160_000)
                    ARTICLE_LINK_REGEX.findAll(html)
                        .map { match ->
                            val url = match.groupValues[1].trim()
                            val title = ShamelaConnector.decodeHtmlEntities(
                                match.groupValues[2]
                                    .replace(Regex("<[^>]+>"), " ")
                                    .replace(Regex("\\s+"), " ")
                                    .trim()
                            )
                            title to url
                        }
                        .filter { (title, url) ->
                            title.length >= 4 &&
                                !BookLinkSanitizer.isBareLibraryRootUrl(url) &&
                                !url.endsWith("/wp-login.php") &&
                                !url.contains("/wp-content/") &&
                                !url.contains("/feed") &&
                                !url.contains("/category/") &&
                                !url.contains("/tag/")
                        }
                        .distinctBy { it.second }
                        .take(8)
                        .toList()
                }
            }.onFailure { err ->
                Log.w(TAG, "Safe Al-Jami live search skipped: ${err.message}")
            }.getOrDefault(emptyList())
        }

    suspend fun fetchPageSafe(url: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = url.trim()
            require(trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
                "ناجائز ویب لنک"
            }
            val req = Request.Builder()
                .url(trimmed)
                .header("User-Agent", "AlBaheth-Android/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                resp.body?.string().orEmpty()
            }
        }
    }

    suspend fun fetchBookPagesFromArticle(articleUrl: String, fallbackTitle: String): List<LiveRemoteBookPage> =
        withContext(Dispatchers.IO) {
            if (BookLinkSanitizer.isBareLibraryRootUrl(articleUrl)) return@withContext emptyList()
            val html = fetchPageSafe(articleUrl).getOrNull() ?: return@withContext emptyList()
            parseAlJamiArticleHtml(articleUrl, fallbackTitle, html)
        }

    fun parseAlJamiArticleHtml(articleUrl: String, fallbackTitle: String, html: String): List<LiveRemoteBookPage> {
        if (html.isBlank()) return emptyList()
        val bodyHtml = ARTICLE_CONTENT_REGEX.find(html)?.groupValues?.get(1) ?: html
        val cleaned = ShamelaConnector.decodeHtmlEntities(
            bodyHtml
                .replace(Regex("<(script|style|nav|header|footer)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                .replace(Regex("</?(?:p|div|br|li|h[1-6])[^>]*>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("[ \\t]+"), " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
        )
        if (cleaned.length < 80) return emptyList()

        val heading = TITLE_REGEX.find(html)?.groupValues?.get(1)
            ?.replace(Regex("<[^>]+>"), " ")
            ?.let { ShamelaConnector.decodeHtmlEntities(it).trim() }
            ?.takeIf { it.isNotBlank() }
            ?: fallbackTitle

        val chunks = splitTextIntoPages(cleaned, 1500)
        val total = chunks.size.coerceAtLeast(1)
        return chunks.mapIndexed { idx, chunk ->
            val pNum = idx + 1
            LiveRemoteBookPage(
                pageNumber = pNum,
                totalPages = total,
                chapterTitle = heading,
                arabicText = chunk,
                volumeAndPage = "صفحہ $pNum از $total",
                pageUrl = articleUrl
            )
        }
    }

    private fun splitTextIntoPages(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val pages = mutableListOf<String>()
        var cursor = 0
        while (cursor < text.length) {
            val end = (cursor + maxChars).coerceAtMost(text.length)
            val splitAt = if (end < text.length) {
                val nl = text.lastIndexOf('\n', end)
                val sp = text.lastIndexOf(' ', end)
                when {
                    nl > cursor + maxChars / 2 -> nl + 1
                    sp > cursor + maxChars / 2 -> sp + 1
                    else -> end
                }
            } else end
            val slice = text.substring(cursor, splitAt).trim()
            if (slice.isNotEmpty()) pages.add(slice)
            cursor = if (splitAt <= cursor) end else splitAt
        }
        return pages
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
            Log.e(TAG, "Error loading Al-Jami candidates safely", err)
        }.getOrDefault(emptyList())
    }
}
