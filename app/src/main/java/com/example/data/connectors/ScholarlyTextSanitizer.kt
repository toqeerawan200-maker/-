package com.example.data.connectors

import com.example.data.model.LibraryBookItem
import com.example.data.model.LibraryPassage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

data class ParsedTurathMeta(
    val bookName: String? = null,
    val authorName: String? = null,
    val volume: String? = null,
    val pageNumber: Int? = null,
    val heading: String? = null
)

/**
 * Pure Kotlin sanitizer guaranteeing raw JSON metadata (especially Turath/Shamela API payloads
 * like {"headings":...,"page_id":...,"vol":...,"k_name":...,"author_name":...}) NEVER appears
 * in UI cards, badges, titles, translations, citations, or reader screens.
 */
object ScholarlyTextSanitizer {
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    private val JSON_FENCE_REGEX = Regex("```(?:json)?[\\s\\S]*?```", RegexOption.IGNORE_CASE)
    private val TURATH_KEYS_REGEX = Regex(
        """"(?:headings|page_id|k_name|author_name|book_name|book_id|vol|selected_reference_ids|is_islamic_or_scholarly_query|claim_summaries_urdu)"\s*:"""
    )
    private val EMBEDDED_JSON_OBJECT_REGEX = Regex(
        """\{[^{}]*"(?:headings|page_id|k_name|author_name|book_name|book_id|vol|page|meta|text)"\s*:[^{}]*\}"""
    )
    private val NESTED_TURATH_JSON_REGEX = Regex(
        """\{\s*"headings"\s*:\s*\[[^\]]*]\s*,\s*"[^"]*"\s*:[\s\S]*?\}"""
    )
    private val HTML_TAG_REGEX = Regex("<[^>]+>")

    fun looksLikeRawJson(raw: String?): Boolean {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return false
        if ((text.startsWith("{") && text.contains("\"") && text.contains(":")) ||
            (text.startsWith("[{") && text.contains("\":"))
        ) {
            return true
        }
        return TURATH_KEYS_REGEX.containsMatchIn(text)
    }

    /**
     * Parses a Turath `meta` field whether delivered as a JsonObject or as a JSON-encoded string.
     */
    fun parseTurathMetaJson(rawMeta: String?): ParsedTurathMeta? {
        val trimmed = rawMeta?.trim().orEmpty()
        if (!trimmed.startsWith("{")) return null
        val obj = runCatching { jsonParser.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
            ?: return null
        return parseTurathMetaObject(obj)
    }

    fun parseTurathMetaObject(obj: JsonObject): ParsedTurathMeta {
        val bookName = (obj["k_name"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["book_name"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["name"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["book"] as? JsonPrimitive)?.contentOrNull
        val authorName = (obj["author_name"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["author"] as? JsonPrimitive)?.contentOrNull
        val volume = (obj["vol"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["volume"] as? JsonPrimitive)?.contentOrNull
        val pageNum = (obj["page"] as? JsonPrimitive)?.intOrNull
            ?: (obj["page_id"] as? JsonPrimitive)?.intOrNull
            ?: (obj["page"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            ?: (obj["page_id"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        val headingFromArray = (obj["headings"] as? JsonArray)
            ?.firstOrNull()
            ?.let { el ->
                when (el) {
                    is JsonPrimitive -> el.contentOrNull
                    is JsonObject -> (el["title"] as? JsonPrimitive)?.contentOrNull
                        ?: (el["name"] as? JsonPrimitive)?.contentOrNull
                    else -> null
                }
            }
        val heading = (obj["heading"] as? JsonPrimitive)?.contentOrNull ?: headingFromArray

        return ParsedTurathMeta(
            bookName = bookName?.trim()?.takeIf { it.isNotBlank() && !looksLikeRawJson(it) },
            authorName = authorName?.trim()?.takeIf { it.isNotBlank() && !looksLikeRawJson(it) },
            volume = volume?.trim()?.takeIf { it.isNotBlank() && it != "0" && it.lowercase() != "null" },
            pageNumber = pageNum?.takeIf { it > 0 },
            heading = heading?.trim()?.takeIf { it.isNotBlank() && !looksLikeRawJson(it) }
        )
    }

    fun stripEmbeddedJsonBlobs(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw.replace("\r\n", "\n")
        text = text.replace(JSON_FENCE_REGEX, " ")

        // Replace nested Turath meta objects like {"headings":[...],"page_id":...,"k_name":"..."}
        text = NESTED_TURATH_JSON_REGEX.replace(text) { match ->
            val parsed = parseTurathMetaJson(match.value)
            parsed?.bookName ?: parsed?.heading ?: ""
        }

        // Replace remaining single-level metadata JSON objects
        text = EMBEDDED_JSON_OBJECT_REGEX.replace(text) { match ->
            val parsed = parseTurathMetaJson(match.value)
            parsed?.bookName ?: parsed?.heading ?: ""
        }

        text = text.replace(HTML_TAG_REGEX, " ")
        text = text.replace(Regex("[ \\t]{2,}"), " ")
        text = text.replace(Regex("\\(\\s*\\)"), "")
        text = text.replace(Regex("\\n{3,}"), "\n\n")
        return text.trim()
    }

    fun cleanBookTitle(raw: String?, fallback: String = "مستند اسلامی کتاب"): String {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return fallback
        if (looksLikeRawJson(text)) {
            val parsed = parseTurathMetaJson(text)
            if (!parsed?.bookName.isNullOrBlank()) return parsed!!.bookName!!
            if (!parsed?.heading.isNullOrBlank()) return parsed!!.heading!!
            val stripped = stripEmbeddedJsonBlobs(text)
            if (stripped.isNotBlank() && !looksLikeRawJson(stripped)) return stripped
            return fallback
        }
        val stripped = stripEmbeddedJsonBlobs(text)
        return stripped.ifBlank { fallback }
    }

    fun cleanAuthor(raw: String?, fallback: String = "متقدمین و محققین"): String {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return fallback
        if (looksLikeRawJson(text)) {
            val parsed = parseTurathMetaJson(text)
            if (!parsed?.authorName.isNullOrBlank()) return parsed!!.authorName!!
            return fallback
        }
        val stripped = stripEmbeddedJsonBlobs(text)
        return stripped.ifBlank { fallback }
    }

    fun cleanHeading(raw: String?, fallback: String = "عنوان"): String {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return fallback
        if (looksLikeRawJson(text)) {
            val parsed = parseTurathMetaJson(text)
            return parsed?.heading ?: parsed?.bookName ?: fallback
        }
        return stripEmbeddedJsonBlobs(text).ifBlank { fallback }
    }

    fun cleanVolumeAndPage(volume: String?, pageNumber: Int?, rawLabel: String? = null): String {
        val cleanVol = volume?.trim()?.takeIf { it.isNotBlank() && it != "0" && it.lowercase() != "null" && !looksLikeRawJson(it) }
        val cleanPage = pageNumber?.takeIf { it > 0 }
        if (cleanVol != null && cleanPage != null) return "ج $cleanVol، ص $cleanPage"
        if (cleanPage != null) return "صفحہ $cleanPage"
        if (cleanVol != null) return "جلد $cleanVol"
        val fallback = rawLabel?.trim().orEmpty()
        if (fallback.isNotBlank() && !looksLikeRawJson(fallback)) {
            return stripEmbeddedJsonBlobs(fallback)
        }
        return ""
    }

    fun cleanSnippet(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        if (trimmed.startsWith("{") && TURATH_KEYS_REGEX.containsMatchIn(trimmed)) {
            val parsed = parseTurathMetaJson(trimmed)
            if (parsed != null) return parsed.heading.orEmpty()
        }
        return stripEmbeddedJsonBlobs(trimmed)
    }

    fun cleanProseText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        // Drop standalone JSON payloads
        if (trimmed.startsWith("{") && (trimmed.contains("\"headings\"") || trimmed.contains("\"page_id\"") || trimmed.contains("\"k_name\""))) {
            return ""
        }
        return stripEmbeddedJsonBlobs(trimmed)
    }

    fun sanitizePassage(passage: LibraryPassage): LibraryPassage {
        val rawTitle = passage.bookTitle
        val metaFromTitle = if (looksLikeRawJson(rawTitle)) parseTurathMetaJson(rawTitle) else null
        val cleanTitle = cleanBookTitle(rawTitle, "مستند کتاب")
        val cleanAuth = cleanAuthor(
            passage.author.takeIf { it.isNotBlank() && !looksLikeRawJson(it) } ?: metaFromTitle?.authorName,
            passage.source.urduName
        )
        val cleanVolPage = cleanVolumeAndPage(
            volume = metaFromTitle?.volume,
            pageNumber = metaFromTitle?.pageNumber,
            rawLabel = passage.volumeAndPage
        ).ifBlank { "متعلقہ مقام" }
        val cleanArabic = cleanSnippet(passage.arabicSnippet)
        val cleanUrdu = cleanProseText(passage.urduTranslation).ifBlank {
            if (cleanArabic.isNotBlank()) "«$cleanTitle» ($cleanVolPage) سے منقول عبارت۔" else ""
        }
        return passage.copy(
            bookTitle = cleanTitle,
            author = cleanAuth,
            volumeAndPage = cleanVolPage,
            arabicSnippet = cleanArabic,
            urduTranslation = cleanUrdu
        )
    }

    fun sanitizeBook(book: LibraryBookItem): LibraryBookItem {
        val metaFromTitle = if (looksLikeRawJson(book.title)) parseTurathMetaJson(book.title) else null
        return book.copy(
            title = cleanBookTitle(book.title, "مستند کتاب"),
            author = cleanAuthor(
                book.author.takeIf { it.isNotBlank() && !looksLikeRawJson(it) } ?: metaFromTitle?.authorName,
                book.source.urduName
            ),
            schoolOfThought = cleanHeading(book.schoolOfThought, book.source.urduName)
        )
    }
}
