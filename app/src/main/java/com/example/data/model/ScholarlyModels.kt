package com.example.data.model

import com.squareup.moshi.JsonClass

enum class LibrarySource(
    val id: String,
    val urduName: String,
    val arabicName: String,
    val endpointLabel: String
) {
    AL_JAMI(
        id = "al_jami",
        urduName = "الجامع الکبیر",
        arabicName = "الجامع الكبير",
        endpointLabel = "aljam3.com"
    ),
    SHAMELA(
        id = "shamela",
        urduName = "مکتبہ شاملہ",
        arabicName = "المكتبة الشاملة",
        endpointLabel = "shamela.ws"
    ),
    TURATH(
        id = "turath",
        urduName = "التراث لائبریری",
        arabicName = "مكتبة التراث",
        endpointLabel = "turath.io"
    ),
    AQIDAH_KALAM(
        id = "aqidah_kalam",
        urduName = "مکتبہ عقائد و علمِ کلام",
        arabicName = "مكتبة العقيدة وعلم الكلام",
        endpointLabel = "اہلِ سنت و الجماعت"
    ),
    ARCHIVES(
        id = "archives",
        urduName = "متصل علمی ذخائر",
        arabicName = "المستودعات العلمية",
        endpointLabel = "islamic.archives"
    ),
    USER_BOOKS(
        id = "user_books",
        urduName = "شامل کردہ کتب (PDF/دستاویزات)",
        arabicName = "الكتب المضافة",
        endpointLabel = "مقامی کتب خانہ"
    ),
    GOOGLE_GROUNDING(
        id = "google_grounding",
        urduName = "گوگل سرچ گراؤنڈنگ",
        arabicName = "المصادر الموثقة على الويب",
        endpointLabel = "google.search"
    );

    companion object {
        fun fromId(id: String): LibrarySource = entries.firstOrNull { it.id == id } ?: SHAMELA
    }
}

enum class BookCategory(val id: String, val urduName: String) {
    AQIDAH("aqidah", "عقائد و علمِ کلام"),
    TAFSIR("tafsir", "تفسیر"),
    HADITH("hadith", "حدیث"),
    FIQH("fiqh", "فقہ"),
    TARIKH("tarikh", "تاریخ"),
    LUGHAT("lughat", "لغت");

    companion object {
        fun fromId(id: String): BookCategory = entries.firstOrNull { it.id == id } ?: HADITH
    }
}

enum class BookFormat(val id: String, val urduLabel: String) {
    CORPUS("corpus", "کتب خانہ نص"),
    PDF("pdf", "PDF دستاویز"),
    EPUB("epub", "EPUB کتاب"),
    DOCX("docx", "Word / DOCX"),
    TEXT("text", "متنی سورس (TXT)"),
    PASTE("paste", "پیسٹ شدہ متن"),
    NOTE("note", "نوٹ سورس"),
    URL("url", "ویب لنک"),
    JSON("json", "JSON انڈیکس");

    companion object {
        fun fromId(id: String): BookFormat = entries.firstOrNull { it.id == id } ?: CORPUS
    }
}

data class LibraryBookItem(
    val id: String,
    val title: String,
    val author: String,
    val source: LibrarySource,
    val category: BookCategory,
    val schoolOfThought: String,
    val totalPages: Int,
    val format: BookFormat,
    val localFilePath: String? = null,
    val sourceUrl: String? = null,
    val isSelected: Boolean = true,
    val sourceStatus: String = "انڈیکس شدہ"
)

data class BookPageContent(
    val bookId: String,
    val pageNumber: Int,
    val totalPages: Int,
    val chapterTitle: String,
    val arabicText: String,
    val urduText: String,
    val volumeAndPage: String,
    val sourceUrl: String? = null
)

data class CatalogSearchHit(
    val id: String,
    val title: String,
    val subtitle: String,
    val source: LibrarySource,
    val webUrl: String,
    val localBook: LibraryBookItem? = null
)

@JsonClass(generateAdapter = true)
data class CorpusRecordDto(
    val id: String,
    val sourceId: String,
    val categoryId: String,
    val schoolOfThought: String,
    val bookTitle: String,
    val author: String,
    val volumeAndPage: String,
    val arabicSnippet: String,
    val urduTranslation: String,
    val keywords: List<String>,
    val sourceUrl: String? = null
)

data class LibraryPassage(
    val id: String,
    val source: LibrarySource,
    val category: BookCategory,
    val schoolOfThought: String,
    val bookTitle: String,
    val author: String,
    val volumeAndPage: String,
    val arabicSnippet: String,
    val urduTranslation: String,
    val keywords: List<String>,
    val relevanceScore: Double = 0.0,
    val sourceUrl: String? = null
)

data class GroundingWebLink(
    val title: String,
    val uri: String
)

data class CitationClaim(
    val citationNumber: Int,
    val urduParagraph: String,
    val passage: LibraryPassage
)

data class ConnectorStatus(
    val source: LibrarySource,
    val isConnected: Boolean,
    val indexedCount: Int,
    val modeLabel: String
)

enum class ResearchAgentMode(
    val id: String,
    val labelUrdu: String,
    val subtitleUrdu: String
) {
    FAST(
        id = "fast",
        labelUrdu = "فوری جواب",
        subtitleUrdu = "مختصر و دوٹوک علمی خلاصہ"
    ),
    DEEP_TAHQIQ(
        id = "deep_tahqiq",
        labelUrdu = "مکمل تحقیق",
        subtitleUrdu = "گہرا لغوی، تفسیری اور اصولی استدلال"
    ),
    COMPARATIVE(
        id = "comparative",
        labelUrdu = "مقارنہ و اختلاف",
        subtitleUrdu = "مذاہبِ اربعہ و اقوال کا تقابلی جدول"
    );

    companion object {
        fun fromId(id: String): ResearchAgentMode =
            entries.firstOrNull { it.id == id } ?: DEEP_TAHQIQ
    }
}

data class ConversationMemoryTurn(
    val userQuery: String,
    val assistantSummary: String
)

data class ResearchConversationItem(
    val id: String,
    val userQuery: String,
    val mode: ResearchAgentMode,
    val result: ResearchResult
)

data class ResearchResult(
    val query: String,
    val isFound: Boolean,
    val refusalMessage: String? = null,
    val unifiedAnswerUrdu: String? = null,
    val verdictBadgeUrdu: String? = null,
    val questionAnalysisUrdu: String? = null,
    val searchKeywordsUsed: List<String> = emptyList(),
    val followUpQuestions: List<String> = emptyList(),
    val agentMode: ResearchAgentMode = ResearchAgentMode.DEEP_TAHQIQ,
    val claims: List<CitationClaim> = emptyList(),
    val groupedByBook: Map<String, List<LibraryPassage>> = emptyMap(),
    val groupedBySchool: Map<String, List<LibraryPassage>> = emptyMap(),
    val checkedSources: List<LibrarySource> = emptyList(),
    val invokedMcpTools: List<String> = emptyList(),
    val webSearchQueries: List<String> = emptyList(),
    val groundingWebLinks: List<GroundingWebLink> = emptyList(),
    val modelUsed: String = "gemini-4-hydrogen",
    val timestampMillis: Long = System.currentTimeMillis()
)

data class SamplePrompt(
    val id: String,
    val titleUrdu: String,
    val queryText: String,
    val category: BookCategory,
    val sourceHint: String
)

data class SearchFilters(
    val selectedSources: Set<LibrarySource> = emptySet(),
    val selectedCategory: BookCategory? = null,
    val selectedAuthor: String? = null,
    val selectedBookTitles: Set<String> = emptySet(),
    val restrictToSelectedSources: Boolean = false
) {
    val activeFilterCount: Int
        get() = selectedSources.size +
            (if (selectedCategory != null) 1 else 0) +
            (if (!selectedAuthor.isNullOrBlank()) 1 else 0)
}
