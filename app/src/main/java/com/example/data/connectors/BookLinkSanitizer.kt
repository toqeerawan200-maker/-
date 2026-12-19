package com.example.data.connectors

import com.example.data.model.LibrarySource
import java.net.URLEncoder

/**
 * Ensures book and citation URLs point directly to a specific book or book-title query,
 * never to a bare library homepage such as https://shamela.ws/ or https://aljam3.com/.
 */
object BookLinkSanitizer {
    private val BARE_HOSTS = setOf(
        "aljam3.com",
        "www.aljam3.com",
        "shamela.ws",
        "www.shamela.ws",
        "app.turath.io",
        "turath.io"
    )

    fun isBareLibraryRootUrl(url: String?): Boolean {
        val raw = url?.trim().orEmpty()
        if (raw.isBlank()) return true
        val normalized = raw
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
            .lowercase()
        return normalized in BARE_HOSTS
    }

    fun isSearchQueryUrl(url: String?): Boolean {
        val raw = url?.trim()?.lowercase().orEmpty()
        if (raw.isBlank()) return true
        return raw.contains("/search?term=") ||
            raw.contains("/?s=") ||
            raw.contains("/?q=")
    }

    fun hasSpecificBookOrArticlePath(url: String?): Boolean {
        val raw = url?.trim().orEmpty()
        if (raw.isBlank()) return false
        return !isBareLibraryRootUrl(raw) && !isSearchQueryUrl(raw)
    }

    fun compactHostPathLabel(url: String?): String {
        val raw = url?.trim().orEmpty()
        if (raw.isBlank()) return ""
        return raw.removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .trimEnd('/')
    }

    fun cleanCoreBookTitle(bookTitle: String): String {
        val sanitized = ScholarlyTextSanitizer.cleanBookTitle(bookTitle, bookTitle)
        return sanitized
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { sanitized.trim() }
    }

    /**
     * Resolves the most accurate verified URL without ever fabricating a fake page number like `/1`.
     * ReturnsPair(url, isExactPageVerified).
     */
    fun resolveVerifiedBookOrPageUrl(
        source: LibrarySource,
        bookTitle: String,
        fallbackUrl: String? = null,
        volumeAndPage: String? = null
    ): Pair<String, Boolean> {
        val existing = fallbackUrl?.trim().orEmpty()
        val hasExplicitPageInUrl = extractPageNumberFromUrl(existing) != null
        if (hasSpecificBookOrArticlePath(existing)) {
            if (hasExplicitPageInUrl) {
                return existing to true
            }
            val singleVolPage = extractSingleVolumePageNumber(volumeAndPage)
            val shamelaId = extractShamelaBookId(existing)
            if (shamelaId != null && singleVolPage != null && singleVolPage > 0) {
                return "https://shamela.ws/book/$shamelaId/$singleVolPage" to true
            }
            val turathId = extractTurathBookId(existing)
            if (turathId != null && singleVolPage != null && singleVolPage > 0) {
                return "https://app.turath.io/book/$turathId/$singleVolPage" to true
            }
            return existing to false
        }
        return buildDirectBookQueryUrl(source, bookTitle, fallbackUrl) to false
    }

    fun buildDirectBookQueryUrl(source: LibrarySource, bookTitle: String, fallbackUrl: String? = null): String {
        val existing = fallbackUrl?.trim()
        if (!existing.isNullOrBlank() && !isBareLibraryRootUrl(existing)) {
            return existing
        }
        val coreTitle = cleanCoreBookTitle(bookTitle)
        val encoded = runCatching { URLEncoder.encode(coreTitle, "UTF-8") }.getOrDefault(coreTitle)

        val hostHint = existing?.lowercase().orEmpty()
        return when {
            hostHint.contains("shamela.ws") || source == LibrarySource.SHAMELA || source == LibrarySource.ARCHIVES ->
                "https://shamela.ws/search?term=$encoded"
            hostHint.contains("turath.io") || source == LibrarySource.TURATH ->
                "https://app.turath.io/?q=$encoded"
            hostHint.contains("aljam3.com") || source == LibrarySource.AL_JAMI ->
                "https://aljam3.com/?s=$encoded"
            source == LibrarySource.AQIDAH_KALAM ->
                "https://shamela.ws/search?term=$encoded"
            else ->
                "https://shamela.ws/search?term=$encoded"
        }
    }

    fun extractShamelaBookId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return Regex("""shamela\.ws/book/(\d+)""", RegexOption.IGNORE_CASE)
            .find(url)
            ?.groupValues
            ?.getOrNull(1)
    }

    fun extractTurathBookId(url: String?): Int? {
        if (url.isNullOrBlank()) return null
        return Regex("""(?:app\.)?turath\.io/book/(\d+)""", RegexOption.IGNORE_CASE)
            .find(url)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
    }

    fun extractPageNumberFromUrl(url: String?): Int? {
        if (url.isNullOrBlank()) return null
        val shamelaPage = Regex("""shamela\.ws/book/\d+/(\d+)""", RegexOption.IGNORE_CASE)
            .find(url)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
        if (shamelaPage != null && shamelaPage > 0) return shamelaPage

        val turathPage = Regex("""(?:app\.)?turath\.io/book/\d+/(\d+)""", RegexOption.IGNORE_CASE)
            .find(url)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
        return turathPage?.takeIf { it > 0 }
    }

    fun extractSingleVolumePageNumber(volumeAndPage: String?): Int? {
        if (volumeAndPage.isNullOrBlank()) return null
        val volMatch = Regex("""(?:ج|جلد)\s*(\d+)""").find(volumeAndPage)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (volMatch != null && volMatch > 1) return null
        return Regex("""(?:ص|صفحہ)\s*(\d+)""")
            .find(volumeAndPage)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?.takeIf { it > 0 }
    }
}
