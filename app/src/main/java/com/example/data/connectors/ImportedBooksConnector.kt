package com.example.data.connectors

import com.example.data.local.ScholarlyDao
import com.example.data.model.BookCategory
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Searches user-imported documents (PDF, EPUB, DOCX, ODT, TXT, HTML, JSON) stored page-by-page
 * in Room's `book_pages` table using indexed SQLite queries so heavy books never load into RAM.
 */
class ImportedBooksConnector(
    private val dao: ScholarlyDao
) {
    companion object {
        private val STOP_WORDS = setOf(
            "کا", "کی", "کے", "کو", "میں", "پر", "سے", "اور", "یا", "یہ", "وہ",
            "کیا", "ہے", "ہیں", "تھا", "تھی", "تھے", "ہو", "گا", "گی", "گے",
            "کیوں", "کب", "کہاں", "کیسے", "کون", "درست", "غلط", "صحیح",
            "مراد", "لینا", "لیا", "جانا", "جائے", "سکتا", "سکتی", "سکتے",
            "والا", "والی", "والے", "لیے", "طرح", "مطلب", "تعریف", "اقسام",
            "وضاحت", "تفصیل", "تحقیق", "ثابت", "دلائل", "موازنہ", "فرق",
            "حکم", "شرعی", "اسلامی", "حیثیت", "مسئلہ", "مسائل", "نزدیک", "مطابق",
            "بارے", "حوالہ", "حوالہ جات", "بتائیں", "دیں", "بیان", "کریں", "کن", "کس",
            "ابو", "ابی", "بن", "ابن", "آل",
            "فی", "من", "عن", "علی", "الی", "ما", "the", "is", "are", "of", "and", "in"
        )
    }

    suspend fun searchImportedBooks(query: String): List<LibraryPassage> = withContext(Dispatchers.IO) {
        val importedMetas = dao.getImportedBooks()
        if (importedMetas.isEmpty()) return@withContext emptyList()

        val metaById = importedMetas.associateBy { it.id }
        val tokens = query.trim()
            .split(Regex("\\s+"))
            .map { it.trim(',', '.', '؟', '?', '!', '،', '؛', ':', '"', '\'') }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .distinct()
            .take(5)

        if (tokens.isEmpty()) return@withContext emptyList()

        val hitCounts = linkedMapOf<String, Int>()
        val pageMap = linkedMapOf<String, com.example.data.local.BookPageEntity>()

        for (token in tokens) {
            val matchedPages = dao.searchBookPagesByKeyword(token, limit = 15)
            for (page in matchedPages) {
                if (page.bookId !in metaById) continue
                pageMap[page.id] = page
                hitCounts[page.id] = (hitCounts[page.id] ?: 0) + 1
            }
        }

        val minHitsRequired = if (tokens.size >= 3) 2 else 1
        pageMap.values
            .filter { (hitCounts[it.id] ?: 0) >= minHitsRequired }
            .sortedByDescending { hitCounts[it.id] ?: 0 }
            .take(5)
            .mapNotNull { page ->
                val book = metaById[page.bookId] ?: return@mapNotNull null
                val rawText = page.arabicText.ifBlank { page.urduText }.trim()
                if (rawText.isBlank()) return@mapNotNull null
                val excerpt = rawText.take(650)
                LibraryPassage(
                    id = "userpage_${book.id}_p_${page.pageNumber}",
                    source = LibrarySource.USER_BOOKS,
                    category = BookCategory.fromId(book.categoryId),
                    schoolOfThought = book.schoolOfThought,
                    bookTitle = book.title,
                    author = book.author,
                    volumeAndPage = "صفحہ ${page.pageNumber} از ${book.totalPages}",
                    arabicSnippet = excerpt,
                    urduTranslation = "آپ کی شامل کردہ کتاب «${book.title}» (صفحہ ${page.pageNumber}) سے حاصل شدہ اقتباس:\n$excerpt",
                    keywords = tokens,
                    relevanceScore = ((hitCounts[page.id] ?: 1).toDouble() / tokens.size.toDouble()).coerceIn(0.4, 1.0),
                    sourceUrl = book.sourceUrl
                )
            }
    }
}
