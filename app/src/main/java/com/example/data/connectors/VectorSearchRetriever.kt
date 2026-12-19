package com.example.data.connectors

import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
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
        val keywordSet: Set<String>,
        val normBook: String,
        val normAuthor: String,
        val normCategory: String,
        val normUrdu: String,
        val normArabic: String,
        val docTokens: Set<String>,
        val docNgrams: Map<String, Int>
    )

    private val passageIndexCache = ConcurrentHashMap<String, CachedPassageIndex>()

    companion object {
        private const val STRICT_RELEVANCE_THRESHOLD = 0.22
        private val DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
        private val PUNCTUATION_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val STOP_WORDS = setOf(
            "کا", "کی", "کے", "کو", "میں", "پر", "سے", "اور", "یا", "یہ", "وہ",
            "کیا", "ہے", "ہیں", "تھا", "تھی", "تھے", "ہو", "گا", "گی", "گے",
            "کیوں", "کب", "کہاں", "کیسے", "کون", "درست", "غلط", "صحیح",
            "مراد", "لینا", "لیا", "جانا", "جائے", "سکتا", "سکتی", "سکتے",
            "والا", "والی", "والے", "لیے", "طرح", "مطلب", "تعریف", "اقسام",
            "وضاحت", "تفصیل", "تحقیق", "ثابت", "دلائل", "موازنہ", "فرق",
            "حکم", "شرعی", "اسلامی", "حیثیت", "مسئلہ", "مسائل", "نزدیک", "مطابق",
            "بارے", "حوالہ", "حوالہ جات", "بتائیں", "دیں", "بیان", "کریں", "کن", "کس",
            "فی", "من", "عن", "علی", "الی", "ما", "ہی", "ان", "ال",
            "the", "is", "are", "what", "about", "in", "of", "and", "to"
        )
        private val WEAK_PATRONYMIC_TOKENS = setOf(
            "ابو", "ابی", "بن", "ابن", "بنت", "ام", "آل", "ال", "ذو", "ذی", "عبد"
        )

        // Curated Urdu <-> Arabic normalized scholarly equivalents for faster cross-lingual recall
        private val BILINGUAL_EQUIVALENTS: Map<String, List<String>> = mapOf(
            "نماز" to listOf("صلاہ", "صلاه", "صلوہ", "صلاة"),
            "صلاہ" to listOf("نماز", "صلوہ"),
            "صلوہ" to listOf("نماز", "صلاہ"),
            "روزہ" to listOf("صوم", "صیام"),
            "صوم" to listOf("روزہ", "صیام"),
            "صیام" to listOf("روزہ", "صوم"),
            "زکوہ" to listOf("زکاہ"),
            "زکاہ" to listOf("زکوہ"),
            "سود" to listOf("ربا"),
            "ربا" to listOf("سود"),
            "وراثت" to listOf("میراث", "فرائض"),
            "میراث" to listOf("وراثت", "فرائض"),
            "نیت" to listOf("نیات", "اخلاص"),
            "نیات" to listOf("نیت"),
            "قربانی" to listOf("اضحیہ", "اضاحی"),
            "اضحیہ" to listOf("قربانی"),
            "صدقہ" to listOf("صدقات"),
            "تیمم" to listOf("تیمم"),
            "غسل" to listOf("جنابت"),
            "تفسیر" to listOf("مفسر", "تفاسیر"),
            "حدیث" to listOf("احادیث", "سنت", "روایت"),
            "احادیث" to listOf("حدیث", "سنت"),
            "عقیدہ" to listOf("عقائد", "ایمان"),
            "عقائد" to listOf("عقیدہ", "کلام")
        )

        fun extractCompactSearchKeywords(rawQuery: String, maxWords: Int = 3): String {
            val cleaned = rawQuery
                .replace(DIACRITICS_REGEX, "")
                .replace(PUNCTUATION_REGEX, " ")
                .replace(WHITESPACE_REGEX, " ")
                .trim()
            if (cleaned.isEmpty()) return ""
            val tokens = cleaned.split(" ")
                .map { it.trim() }
                .filter { it.length >= 2 && it.lowercase() !in STOP_WORDS && it !in WEAK_PATRONYMIC_TOKENS }
                .distinct()
            return if (tokens.isEmpty()) cleaned.split(" ").take(maxWords).joinToString(" ")
            else tokens.take(maxWords).joinToString(" ")
        }

        /**
         * Explicit scholarly research priority requested by the user:
         * 1. Maktaba Shamela (shamela.ws)
         * 2. Turath (turath.io)
         * 3. Al-Jami' Al-Kabir (aljam3.com)
         */
        fun sourcePriorityRank(source: LibrarySource): Int = when (source) {
            LibrarySource.USER_BOOKS -> 0
            LibrarySource.SHAMELA -> 1
            LibrarySource.TURATH -> 2
            LibrarySource.AL_JAMI -> 3
            LibrarySource.AQIDAH_KALAM -> 4
            LibrarySource.ARCHIVES -> 5
            LibrarySource.GOOGLE_GROUNDING -> 6
        }

        private fun sourcePriorityBonus(source: LibrarySource): Double = when (source) {
            LibrarySource.SHAMELA -> 0.09
            LibrarySource.USER_BOOKS -> 0.06
            LibrarySource.TURATH -> 0.05
            LibrarySource.AL_JAMI -> 0.01
            else -> 0.0
        }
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

        val expandedTokenGroups = queryTokens.map { token ->
            val variants = linkedSetOf(token)
            if (token.startsWith("ال") && token.length >= 5) {
                variants.add(token.substring(2))
            }
            BILINGUAL_EQUIVALENTS[token]?.forEach { eq ->
                variants.add(normalize(eq))
            }
            variants.toList()
        }

        val queryNgrams = charNgrams(normalizedQuery)

        allCandidates
            .mapNotNull { passage ->
                val score = computeRelevance(
                    normalizedQuery = normalizedQuery,
                    queryTokens = queryTokens,
                    expandedGroups = expandedTokenGroups,
                    queryNgrams = queryNgrams,
                    passage = passage
                )
                if (score >= STRICT_RELEVANCE_THRESHOLD) {
                    val boosted = (score + sourcePriorityBonus(passage.source)).coerceIn(0.0, 1.0)
                    passage.copy(relevanceScore = boosted)
                } else {
                    null
                }
            }
            .sortedWith(
                compareByDescending<LibraryPassage> { it.relevanceScore }
                    .thenBy { sourcePriorityRank(it.source) }
            )
    }

    private fun getOrBuildIndex(passage: LibraryPassage): CachedPassageIndex {
        val hash = ((passage.bookTitle.hashCode() * 31 + passage.arabicSnippet.hashCode()) * 31 +
            passage.urduTranslation.hashCode()) * 31 + passage.keywords.hashCode()
        val cached = passageIndexCache[passage.id]
        if (cached != null && cached.contentHash == hash) return cached

        val normKeywords = passage.keywords.map { normalize(it) }.filter { it.isNotBlank() }
        val keywordSet = normKeywords.toSet()
        val normBook = normalize(passage.bookTitle)
        val normAuthor = normalize(passage.author)
        val normUrdu = normalize(passage.urduTranslation)
        val normArabic = normalize(passage.arabicSnippet)
        val normCategory = normalize(passage.category.urduName)
        val docCombined = "$normBook $normUrdu $normArabic ${normKeywords.joinToString(" ")}"
        val docTokens = docCombined.split(" ").filter { it.length >= 2 }.toHashSet()
        val built = CachedPassageIndex(
            contentHash = hash,
            normKeywords = normKeywords,
            keywordSet = keywordSet,
            normBook = normBook,
            normAuthor = normAuthor,
            normCategory = normCategory,
            normUrdu = normUrdu,
            normArabic = normArabic,
            docTokens = docTokens,
            docNgrams = charNgrams(docCombined)
        )
        passageIndexCache[passage.id] = built
        return built
    }

    private fun computeRelevance(
        normalizedQuery: String,
        queryTokens: List<String>,
        expandedGroups: List<List<String>>,
        queryNgrams: Map<String, Int>,
        passage: LibraryPassage
    ): Double {
        val idx = getOrBuildIndex(passage)

        var keywordHits = 0.0
        var textHits = 0.0
        var primaryTokenCount = 0
        var primaryHitCount = 0

        for (i in queryTokens.indices) {
            val token = queryTokens[i]
            val variants = expandedGroups[i]
            val isWeakToken = token in WEAK_PATRONYMIC_TOKENS
            if (!isWeakToken) primaryTokenCount++

            val matchedKeyword = variants.any { v ->
                v in idx.keywordSet || idx.normKeywords.any { kw ->
                    v.length >= 3 && (kw.contains(v) || v.contains(kw))
                }
            }
            val matchedMeta = variants.any { v ->
                (v in idx.docTokens && idx.normBook.contains(v)) ||
                    idx.normBook.contains(v) ||
                    (!isWeakToken && idx.normAuthor.contains(v)) ||
                    idx.normCategory == v
            }
            val matchedBody = variants.any { v ->
                v in idx.docTokens ||
                    (v.length >= 3 && (idx.normUrdu.contains(v) || idx.normArabic.contains(v)))
            }

            if (isWeakToken) {
                if (matchedKeyword || matchedBody) {
                    textHits += 0.1
                }
                continue
            }

            if (matchedKeyword) keywordHits += 1.0
            if (matchedMeta) keywordHits += 0.8
            if (matchedBody) textHits += 1.0

            if (matchedKeyword || matchedMeta || matchedBody) {
                primaryHitCount++
            }
        }

        val exactPhraseBoost = if (normalizedQuery.length >= 6 &&
            (idx.normUrdu.contains(normalizedQuery) || idx.normArabic.contains(normalizedQuery))
        ) 0.4 else 0.0

        // Never let pure character 3-gram similarity pass without real lexical overlap
        if (primaryHitCount == 0 && exactPhraseBoost == 0.0) {
            return 0.0
        }

        val tokenDenominator = primaryTokenCount.coerceAtLeast(queryTokens.size).coerceAtLeast(1).toDouble()
        val lexicalScore = (keywordHits * 0.75 + textHits * 0.45) / tokenDenominator
        val cosine = cosineSimilarity(queryNgrams, idx.docNgrams)
        val rawScore = (lexicalScore * 0.7 + cosine * 0.65 + exactPhraseBoost).coerceIn(0.0, 1.0)

        // Suppress stray single-word body coincidences on multi-concept questions (e.g. "واجب" in Zakat vs "واجب و مکروہ")
        if (primaryTokenCount >= 2 && primaryHitCount == 1 && keywordHits == 0.0 && exactPhraseBoost == 0.0) {
            return (rawScore * 0.55).coerceIn(0.0, 1.0)
        }
        return rawScore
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
            .replace(WHITESPACE_REGEX, " ")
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
        val map = HashMap<String, Int>(clean.length)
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
