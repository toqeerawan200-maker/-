package com.example.data.connectors

import com.example.data.model.LibraryPassage
import com.example.data.model.SearchFilters
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

class VectorSearchRetriever(
    private val connectors: List<LibraryConnector>
) {
    private data class CachedPassageIndex(
        val contentHash: Int,
        val normKeywords: List<String>,
        val normBook: String,
        val normAuthor: String,
        val normCategory: String,
        val normUrdu: String,
        val normArabic: String,
        val docNgrams: Map<String, Int>
    )

    private val passageIndexCache = ConcurrentHashMap<String, CachedPassageIndex>()

    companion object {
        private const val STRICT_RELEVANCE_THRESHOLD = 0.22
        private val DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
        private val PUNCTUATION_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
        private val STOP_WORDS = setOf(
            "کا", "کی", "کے", "کو", "میں", "پر", "سے", "اور", "یا", "یہ", "وہ",
            "کیا", "ہے", "ہیں", "تھا", "تھی", "تھے", "ہو", "گا", "گی", "گے",
            "بارے", "حوالہ", "حوالہ جات", "بتائیں", "دیں", "بیان", "کریں", "کن", "کس",
            "فی", "من", "عن", "علی", "الی", "ما", "ہو", "ہی", "ان", "فی", "ال",
            "the", "is", "are", "what", "about", "in", "of", "and", "to"
        )
    }

    suspend fun retrieve(
        query: String,
        filters: SearchFilters
    ): List<LibraryPassage> = coroutineScope {
        val activeConnectors = if (filters.selectedSources.isEmpty()) {
            connectors
        } else {
            connectors.filter { it.source in filters.selectedSources }
        }

        val allCandidates = activeConnectors.map { connector ->
            async {
                connector.fetchCandidates(
                    categoryFilter = filters.selectedCategory,
                    authorFilter = filters.selectedAuthor
                )
            }
        }.awaitAll().flatten()

        val normalizedQuery = normalize(query)
        val queryTokens = tokenize(normalizedQuery)
        if (queryTokens.isEmpty() && normalizedQuery.isBlank()) {
            return@coroutineScope emptyList()
        }

        val queryNgrams = charNgrams(normalizedQuery)

        allCandidates
            .map { passage ->
                val score = computeRelevance(
                    normalizedQuery = normalizedQuery,
                    queryTokens = queryTokens,
                    queryNgrams = queryNgrams,
                    passage = passage
                )
                passage.copy(relevanceScore = score)
            }
            .filter { it.relevanceScore >= STRICT_RELEVANCE_THRESHOLD }
            .sortedByDescending { it.relevanceScore }
    }

    private fun getOrBuildIndex(passage: LibraryPassage): CachedPassageIndex {
        val hash = (passage.bookTitle.hashCode() * 31 + passage.arabicSnippet.hashCode()) * 31 +
            passage.urduTranslation.hashCode()
        val cached = passageIndexCache[passage.id]
        if (cached != null && cached.contentHash == hash) return cached

        val normKeywords = passage.keywords.map { normalize(it) }
        val normBook = normalize(passage.bookTitle)
        val normAuthor = normalize(passage.author)
        val normUrdu = normalize(passage.urduTranslation)
        val normArabic = normalize(passage.arabicSnippet)
        val normCategory = normalize(passage.category.urduName)
        val docCombined = "$normBook $normUrdu $normArabic ${normKeywords.joinToString(" ")}"
        val built = CachedPassageIndex(
            contentHash = hash,
            normKeywords = normKeywords,
            normBook = normBook,
            normAuthor = normAuthor,
            normCategory = normCategory,
            normUrdu = normUrdu,
            normArabic = normArabic,
            docNgrams = charNgrams(docCombined)
        )
        passageIndexCache[passage.id] = built
        return built
    }

    private fun computeRelevance(
        normalizedQuery: String,
        queryTokens: List<String>,
        queryNgrams: Map<String, Int>,
        passage: LibraryPassage
    ): Double {
        val idx = getOrBuildIndex(passage)

        var keywordHits = 0.0
        var textHits = 0.0

        for (token in queryTokens) {
            val matchedKeyword = idx.normKeywords.any { kw ->
                kw == token || (token.length >= 3 && (kw.contains(token) || token.contains(kw)))
            }
            if (matchedKeyword) {
                keywordHits += 1.0
            }
            if (idx.normBook.contains(token) || idx.normAuthor.contains(token) || idx.normCategory == token) {
                keywordHits += 0.8
            }
            if (idx.normUrdu.contains(token) || idx.normArabic.contains(token)) {
                textHits += 1.0
            }
        }

        val tokenDenominator = queryTokens.size.coerceAtLeast(1).toDouble()
        val lexicalScore = (keywordHits * 0.75 + textHits * 0.45) / tokenDenominator

        val cosine = cosineSimilarity(queryNgrams, idx.docNgrams)

        val exactPhraseBoost = if (normalizedQuery.length >= 6 &&
            (idx.normUrdu.contains(normalizedQuery) || idx.normArabic.contains(normalizedQuery))
        ) 0.4 else 0.0

        return (lexicalScore * 0.7 + cosine * 0.65 + exactPhraseBoost).coerceIn(0.0, 1.0)
    }

    fun normalize(input: String): String {
        return input
            .replace(DIACRITICS_REGEX, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ى', 'ی')
            .replace('ي', 'ی')
            .replace('ئ', 'ی')
            .replace('ة', 'ہ')
            .replace('ه', 'ہ')
            .replace('ھ', 'ہ')
            .replace('ك', 'ک')
            .replace('ؤ', 'و')
            .replace(PUNCTUATION_REGEX, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
    }

    private fun tokenize(normalized: String): List<String> {
        return normalized.split(" ")
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .distinct()
    }

    private fun charNgrams(text: String): Map<String, Int> {
        val clean = text.replace(" ", "")
        if (clean.length < 3) return emptyMap()
        val map = HashMap<String, Int>()
        for (i in 0..clean.length - 3) {
            val gram = clean.substring(i, i + 3)
            map[gram] = (map[gram] ?: 0) + 1
        }
        return map
    }

    private fun cosineSimilarity(a: Map<String, Int>, b: Map<String, Int>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for ((k, v) in a) {
            normA += v * v
            val bv = b[k]
            if (bv != null) dot += v * bv
        }
        for (v in b.values) {
            normB += v * v
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom == 0.0) 0.0 else dot / denom
    }
}
