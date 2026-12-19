package com.example.data.connectors

import android.util.Log
import com.example.data.local.ScholarlyDao
import com.example.data.model.BookCategory
import com.example.data.model.CatalogSearchHit
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder

data class LiveRemoteBookPage(
    val pageNumber: Int,
    val totalPages: Int,
    val chapterTitle: String,
    val arabicText: String,
    val volumeAndPage: String,
    val pageUrl: String
)

data class TurathBookMeta(
    val bookId: Int,
    val title: String,
    val author: String?,
    val totalPages: Int,
    val directBookUrl: String
)

class TurathConnector(
    private val dao: ScholarlyDao
) : LibraryConnector {
    companion object {
        private const val TAG = "TurathConnector"
        const val WEB_BASE_URL = "https://app.turath.io"
        const val API_BASE_URL = "https://api.turath.io"
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val BREAK_TAG_REGEX = Regex("</?(?:p|div|br|li|h[1-6])[^>]*>", RegexOption.IGNORE_CASE)
        private val ARABIC_DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
        private val jsonParser = Json { ignoreUnknownKeys = true }

        fun cleanHtmlBody(raw: String): String {
            return raw
                .replace(BREAK_TAG_REGEX, "\n")
                .replace(HTML_TAG_REGEX, " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&laquo;", "«")
                .replace("&raquo;", "»")
                .replace(Regex("[ \\t]+"), " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
        }

        fun normalizeArabicForMatch(text: String): String {
            return text
                .replace(ARABIC_DIACRITICS_REGEX, "")
                .replace('أ', 'ا')
                .replace('إ', 'ا')
                .replace('آ', 'ا')
                .replace('ى', 'ي')
                .replace('ة', 'ه')
                .replace('ک', 'ك')
                .replace('ی', 'ي')
                .replace(Regex("[^\\p{L}\\p{Nd}\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .lowercase()
        }
    }

    override val source: LibrarySource = LibrarySource.TURATH

    private val client get() = AppNetworkClient.fastApiClient

    override suspend fun checkHealth(): ConnectorStatus = withContext(Dispatchers.IO) {
        val localCount = dao.countBySource(source.id)
        val liveReachable = runCatching {
            val req = Request.Builder()
                .url(WEB_BASE_URL)
                .header("User-Agent", "AlBaheth-Android/1.0")
                .head()
                .build()
            client.newCall(req).execute().use { it.isSuccessful || it.code in 200..499 }
        }.onFailure { err ->
            Log.w(TAG, "Turath health check skipped safely: ${err.message}")
        }.getOrDefault(false)

        ConnectorStatus(
            source = source,
            isConnected = localCount > 0 || liveReachable,
            indexedCount = localCount,
            modeLabel = if (liveReachable) "لائیو (turath.io) + مقامی انڈیکس" else "مقامی انڈیکس (آف لائن محفوظ)"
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
            Log.e(TAG, "Error loading Turath local candidates safely", err)
        }.getOrDefault(emptyList())
    }

    suspend fun searchLivePassages(query: String): List<LibraryPassage> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val req = Request.Builder()
                .url("$API_BASE_URL/search?q=$encoded")
                .header("Accept", "application/json")
                .header("User-Agent", "AlBaheth-Android/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val raw = resp.body?.string().orEmpty()
                parseTurathApiSearch(raw)
            }
        }.onFailure { err ->
            Log.w(TAG, "Turath live API search skipped safely: ${err.message}")
        }.getOrDefault(emptyList())
    }

    suspend fun searchLiveCatalogHits(query: String): List<CatalogSearchHit> =
        searchLivePassages(query).map { p ->
            CatalogSearchHit(
                id = "turath_cat_${p.id}",
                title = p.bookTitle,
                subtitle = "التراث (turath.io) • ${p.volumeAndPage}",
                source = LibrarySource.TURATH,
                webUrl = p.sourceUrl ?: "$WEB_BASE_URL/?q=${URLEncoder.encode(query, "UTF-8")}"
            )
        }

    suspend fun findBookByTitle(bookTitle: String): TurathBookMeta? = withContext(Dispatchers.IO) {
        val coreTitle = BookLinkSanitizer.cleanCoreBookTitle(bookTitle)
        if (coreTitle.length < 2) return@withContext null
        val targetNorm = normalizeArabicForMatch(coreTitle)

        // Try exact book title search on Turath
        val candidates = searchLivePassages(coreTitle)
        val ranked = candidates.mapNotNull { passage ->
            val bId = BookLinkSanitizer.extractTurathBookId(passage.sourceUrl) ?: return@mapNotNull null
            val candNorm = normalizeArabicForMatch(passage.bookTitle)
            val titleScore = when {
                candNorm == targetNorm -> 100
                candNorm.contains(targetNorm) || targetNorm.contains(candNorm) -> 70
                else -> {
                    val targetWords = targetNorm.split(' ').filter { it.length >= 2 }.toSet()
                    val candWords = candNorm.split(' ').filter { it.length >= 2 }.toSet()
                    val overlap = targetWords.intersect(candWords).size
                    overlap * 20
                }
            }
            Triple(bId, passage, titleScore)
        }.sortedByDescending { it.third }

        val bestMatch = ranked.firstOrNull { it.third >= 20 } ?: ranked.firstOrNull() ?: return@withContext null
        val meta = fetchBookMeta(bestMatch.first)
        meta ?: TurathBookMeta(
            bookId = bestMatch.first,
            title = ScholarlyTextSanitizer.cleanBookTitle(bestMatch.second.bookTitle, "التراث کتاب"),
            author = ScholarlyTextSanitizer.cleanAuthor(bestMatch.second.author, "التراث ڈیجیٹل مکتبہ"),
            totalPages = 10,
            directBookUrl = "$WEB_BASE_URL/book/${bestMatch.first}"
        )
    }

    suspend fun fetchBookMeta(bookId: Int): TurathBookMeta? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$API_BASE_URL/book?id=$bookId&ver=3")
                .header("Accept", "application/json")
                .header("User-Agent", "AlBaheth-Android/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.string().orEmpty()
                parseTurathBookMetaResponse(bookId, raw)
            }
        }.onFailure { err ->
            Log.w(TAG, "Turath fetchBookMeta skipped for $bookId: ${err.message}")
        }.getOrNull()
    }

    suspend fun fetchBookPage(
        bookId: Int,
        pageNumber: Int,
        knownTotalPages: Int = 1
    ): LiveRemoteBookPage? = withContext(Dispatchers.IO) {
        runCatching {
            val safePage = pageNumber.coerceAtLeast(1)
            val req = Request.Builder()
                .url("$API_BASE_URL/page?book_id=$bookId&pg=$safePage&ver=3")
                .header("Accept", "application/json")
                .header("User-Agent", "AlBaheth-Android/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.string().orEmpty()
                parseTurathPageResponse(bookId, safePage, knownTotalPages, raw)
            }
        }.onFailure { err ->
            Log.w(TAG, "Turath fetchBookPage skipped for $bookId pg $pageNumber: ${err.message}")
        }.getOrNull()
    }

    fun parseTurathBookMetaResponse(bookId: Int, rawJson: String): TurathBookMeta? {
        return runCatching {
            val root = jsonParser.parseToJsonElement(rawJson) as? JsonObject ?: return null
            val meta = root["meta"] as? JsonObject
            val indexes = root["indexes"] as? JsonObject

            val title = meta?.get("name")?.jsonPrimitive?.contentOrNull
                ?: root["name"]?.jsonPrimitive?.contentOrNull
                ?: "التراث کتاب #$bookId"
            val author = meta?.get("author")?.jsonPrimitive?.contentOrNull
                ?: meta?.get("author_name")?.jsonPrimitive?.contentOrNull

            var maxPages = meta?.get("pages_count")?.jsonPrimitive?.intOrNull
                ?: root["pages_count"]?.jsonPrimitive?.intOrNull
                ?: 0

            val pageBounds = indexes?.get("page_bounds") as? JsonArray
            if (pageBounds != null && pageBounds.size >= 2) {
                val upper = pageBounds[1].jsonPrimitive.intOrNull ?: 0
                if (upper > maxPages) maxPages = upper
            }

            val volumeBounds = indexes?.get("volume_bounds") as? JsonObject
            volumeBounds?.values?.forEach { elem ->
                val arr = elem as? JsonArray
                val upper = arr?.getOrNull(1)?.jsonPrimitive?.intOrNull ?: 0
                if (upper > maxPages) maxPages = upper
            }

            val headings = indexes?.get("headings") as? JsonArray
            headings?.forEach { elem ->
                val obj = elem as? JsonObject
                val pg = obj?.get("page")?.jsonPrimitive?.intOrNull ?: 0
                if (pg > maxPages) maxPages = pg
            }

            if (maxPages <= 0) {
                val pagesObj = root["pages"] as? JsonObject
                if (pagesObj != null && pagesObj.isNotEmpty()) {
                    maxPages = pagesObj.size
                }
            }

            TurathBookMeta(
                bookId = bookId,
                title = ScholarlyTextSanitizer.cleanBookTitle(title, "التراث کتاب #$bookId"),
                author = author?.let { ScholarlyTextSanitizer.cleanAuthor(it, "التراث ڈیجیٹل مکتبہ") },
                totalPages = maxPages.coerceAtLeast(1),
                directBookUrl = "$WEB_BASE_URL/book/$bookId"
            )
        }.getOrNull()
    }

    fun parseTurathPageResponse(
        bookId: Int,
        pageNumber: Int,
        knownTotalPages: Int,
        rawJson: String
    ): LiveRemoteBookPage? {
        return runCatching {
            val root = jsonParser.parseToJsonElement(rawJson) as? JsonObject ?: return null
            val rawText = (root["text"] as? JsonPrimitive)?.contentOrNull
                ?: ((root["data"] as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
                ?: return null
            val cleanedText = cleanHtmlBody(rawText)
            if (cleanedText.isBlank()) return null

            val metaObj = root["meta"] as? JsonObject
            val vol = metaObj?.get("vol")?.jsonPrimitive?.contentOrNull
                ?: metaObj?.get("volume")?.jsonPrimitive?.contentOrNull
            val pageLabel = metaObj?.get("page")?.jsonPrimitive?.contentOrNull ?: pageNumber.toString()
            val heading = metaObj?.get("heading")?.jsonPrimitive?.contentOrNull
                ?: metaObj?.get("book_name")?.jsonPrimitive?.contentOrNull
                ?: "التراث لائبریری"

            val volAndPage = ScholarlyTextSanitizer.cleanVolumeAndPage(vol, pageLabel.toIntOrNull() ?: pageNumber)
                .ifBlank { "صفحہ $pageNumber" }
            LiveRemoteBookPage(
                pageNumber = pageNumber,
                totalPages = maxOf(knownTotalPages, pageNumber),
                chapterTitle = ScholarlyTextSanitizer.cleanHeading(heading, "التراث لائبریری"),
                arabicText = ScholarlyTextSanitizer.cleanSnippet(cleanedText),
                volumeAndPage = volAndPage,
                pageUrl = "$WEB_BASE_URL/book/$bookId/$pageNumber"
            )
        }.getOrNull()
    }

    fun parseTurathApiSearch(rawJson: String): List<LibraryPassage> {
        return runCatching {
            val root = jsonParser.parseToJsonElement(rawJson) as? JsonObject ?: return emptyList()
            val dataArray = (root["data"] as? JsonArray)
                ?: ((root["results"] as? JsonObject)?.get("data") as? JsonArray)
                ?: return emptyList()

            val results = mutableListOf<LibraryPassage>()
            for (index in 0 until minOf(dataArray.size, 8)) {
                val item = dataArray[index] as? JsonObject ?: continue
                val bookId = item["book_id"]?.jsonPrimitive?.intOrNull
                    ?: item["book_id"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()

                // Properly decode item["meta"] whether it is a JSON object or a JSON-encoded string
                val parsedMeta = when (val metaElem = item["meta"]) {
                    is JsonObject -> ScholarlyTextSanitizer.parseTurathMetaObject(metaElem)
                    is JsonPrimitive -> ScholarlyTextSanitizer.parseTurathMetaJson(metaElem.contentOrNull)
                    else -> null
                }

                val explicitPageNum = (item["page"] as? JsonPrimitive)?.intOrNull
                    ?: (item["page"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                    ?: (item["page_id"] as? JsonPrimitive)?.intOrNull
                    ?: (item["page_id"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                    ?: parsedMeta?.pageNumber
                val validPageNum = explicitPageNum?.takeIf { it > 0 }

                val rawText = ScholarlyTextSanitizer.cleanSnippet(
                    cleanHtmlBody((item["text"] as? JsonPrimitive)?.contentOrNull.orEmpty())
                )

                val rawBookName = (item["k_name"] as? JsonPrimitive)?.contentOrNull
                    ?: (item["book_name"] as? JsonPrimitive)?.contentOrNull
                    ?: parsedMeta?.bookName
                    ?: parsedMeta?.heading
                val bookName = ScholarlyTextSanitizer.cleanBookTitle(
                    rawBookName,
                    fallback = if (bookId != null) "التراث کتاب #$bookId" else "التراث لائبریری"
                )

                val rawAuthor = (item["author_name"] as? JsonPrimitive)?.contentOrNull
                    ?: (item["author"] as? JsonPrimitive)?.contentOrNull
                    ?: parsedMeta?.authorName
                val authorName = ScholarlyTextSanitizer.cleanAuthor(rawAuthor, "التراث ڈیجیٹل مکتبہ")

                val rawVol = (item["vol"] as? JsonPrimitive)?.contentOrNull ?: parsedMeta?.volume
                val volAndPage = ScholarlyTextSanitizer.cleanVolumeAndPage(
                    volume = rawVol,
                    pageNumber = validPageNum,
                    rawLabel = parsedMeta?.heading
                ).ifBlank { "التراث مکتبہ" }

                if (rawText.isBlank() && bookId == null) continue

                val verifiedUrl = when {
                    bookId != null && validPageNum != null -> "$WEB_BASE_URL/book/$bookId/$validPageNum"
                    bookId != null -> "$WEB_BASE_URL/book/$bookId"
                    else -> BookLinkSanitizer.buildDirectBookQueryUrl(LibrarySource.TURATH, bookName)
                }

                val headingLabel = parsedMeta?.heading?.takeIf { it.isNotBlank() && it != bookName }
                val cleanUrduDesc = buildString {
                    append("التراث لائبریری (")
                    append(bookName)
                    if (volAndPage.isNotBlank()) append("، $volAndPage")
                    append(")")
                    if (!headingLabel.isNullOrBlank()) append(" — عنوان: $headingLabel")
                    append(" سے منقول عبارت۔")
                }

                results.add(
                    LibraryPassage(
                        id = "turath_live_${bookId ?: index}_${validPageNum ?: "book"}",
                        source = LibrarySource.TURATH,
                        category = BookCategory.HADITH,
                        schoolOfThought = "التراث لائبریری (اہلِ سنت و تراثِ اسلامی)",
                        bookTitle = bookName,
                        author = authorName,
                        volumeAndPage = volAndPage,
                        arabicSnippet = rawText.take(650),
                        urduTranslation = cleanUrduDesc,
                        keywords = emptyList(),
                        relevanceScore = 0.85,
                        sourceUrl = verifiedUrl
                    )
                )
            }
            results
        }.getOrDefault(emptyList())
    }
}
