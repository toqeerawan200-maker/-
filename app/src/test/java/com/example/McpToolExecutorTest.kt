package com.example

import com.example.data.local.BookMetaEntity
import com.example.data.local.BookPageEntity
import com.example.data.local.McpServerEntity
import com.example.data.local.PassageEntity
import com.example.data.local.ResearchHistoryEntity
import com.example.data.local.ScholarlyDao
import com.example.data.mcp.McpToolExecutor
import com.example.data.model.SearchFilters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class McpToolExecutorTest {

    private class FakeScholarlyDao : ScholarlyDao {
        private val passages = MutableStateFlow<List<PassageEntity>>(emptyList())
        private val books = MutableStateFlow<List<BookMetaEntity>>(emptyList())
        private val bookPages = MutableStateFlow<List<BookPageEntity>>(emptyList())
        private val history = MutableStateFlow<List<ResearchHistoryEntity>>(emptyList())
        private val servers = MutableStateFlow<List<McpServerEntity>>(emptyList())

        override fun observeAllPassages(): Flow<List<PassageEntity>> = passages

        override suspend fun getAllPassages(): List<PassageEntity> = passages.value

        override suspend fun getPassagesBySource(sourceId: String): List<PassageEntity> =
            passages.value.filter { it.sourceId == sourceId }

        override suspend fun getPassageById(id: String): PassageEntity? =
            passages.value.firstOrNull { it.id == id }

        override suspend fun countPassages(): Int = passages.value.size

        override suspend fun countBySource(sourceId: String): Int =
            passages.value.count { it.sourceId == sourceId }

        override suspend fun insertPassages(items: List<PassageEntity>) {
            val map = passages.value.associateBy { it.id }.toMutableMap()
            items.forEach { map[it.id] = it }
            passages.value = map.values.toList()
        }

        override fun observeAllBooks(): Flow<List<BookMetaEntity>> = books

        override suspend fun getBookById(bookId: String): BookMetaEntity? =
            books.value.firstOrNull { it.id == bookId }

        override suspend fun getBookByTitle(bookTitle: String): BookMetaEntity? =
            books.value.firstOrNull { it.title == bookTitle }

        override suspend fun countBooks(): Int = books.value.size

        override suspend fun upsertBookMeta(meta: BookMetaEntity) {
            val map = books.value.associateBy { it.id }.toMutableMap()
            map[meta.id] = meta
            books.value = map.values.toList()
        }

        override suspend fun insertBookPages(pages: List<BookPageEntity>) {
            val map = bookPages.value.associateBy { it.id }.toMutableMap()
            pages.forEach { map[it.id] = it }
            bookPages.value = map.values.toList()
        }

        override suspend fun getBookPage(bookId: String, pageNumber: Int): BookPageEntity? =
            bookPages.value.firstOrNull { it.bookId == bookId && it.pageNumber == pageNumber }

        override suspend fun getImportedBooks(): List<BookMetaEntity> =
            books.value.filter { it.formatId != "corpus" }

        override suspend fun searchBookPagesByKeyword(keyword: String, limit: Int): List<BookPageEntity> =
            bookPages.value.filter {
                it.arabicText.contains(keyword, ignoreCase = true) ||
                    it.urduText.contains(keyword, ignoreCase = true) ||
                    it.chapterTitle.contains(keyword, ignoreCase = true)
            }.take(limit)

        override suspend fun deletePagesForBook(bookId: String) {
            bookPages.value = bookPages.value.filterNot { it.bookId == bookId }
        }

        override suspend fun deleteBookMeta(bookId: String) {
            books.value = books.value.filterNot { it.id == bookId }
        }

        override fun observeHistory(): Flow<List<ResearchHistoryEntity>> =
            history.map { it.sortedByDescending { item -> item.timestampMillis }.take(20) }

        override suspend fun insertHistory(item: ResearchHistoryEntity) {
            val map = history.value.associateBy { it.id }.toMutableMap()
            map[item.id] = item
            history.value = map.values.toList()
        }

        override suspend fun deleteHistory(id: String) {
            history.value = history.value.filterNot { it.id == id }
        }

        override fun observeMcpServers(): Flow<List<McpServerEntity>> = servers

        override suspend fun getMcpServers(): List<McpServerEntity> =
            servers.value.sortedWith(
                compareByDescending<McpServerEntity> { it.isPrimaryDefault }.thenBy { it.nameUrdu }
            )

        override suspend fun countMcpServers(): Int = servers.value.size

        override suspend fun upsertMcpServer(server: McpServerEntity) {
            val map = servers.value.associateBy { it.id }.toMutableMap()
            map[server.id] = server
            servers.value = map.values.toList()
        }

        override suspend fun insertMcpServers(servers: List<McpServerEntity>) {
            val map = this.servers.value.associateBy { it.id }.toMutableMap()
            servers.forEach { map[it.id] = it }
            this.servers.value = map.values.toList()
        }

        override suspend fun updateBookSelected(bookId: String, isSelected: Boolean) {
            books.value = books.value.map { if (it.id == bookId) it.copy(isSelected = isSelected) else it }
        }

        override suspend fun updateAllBooksSelected(isSelected: Boolean) {
            books.value = books.value.map { it.copy(isSelected = isSelected) }
        }

        override suspend fun renameBookTitle(bookId: String, newTitle: String) {
            books.value = books.value.map { if (it.id == bookId) it.copy(title = newTitle) else it }
        }

        override suspend fun getSelectedBooks(): List<BookMetaEntity> =
            books.value.filter { it.isSelected }

        override suspend fun getPagesForBooks(bookIds: List<String>, limit: Int): List<BookPageEntity> =
            bookPages.value.filter { it.bookId in bookIds }.take(limit)

        override fun observeNotes(): Flow<List<com.example.data.local.NotebookNoteEntity>> =
            MutableStateFlow(emptyList())

        override suspend fun upsertNote(note: com.example.data.local.NotebookNoteEntity) {}

        override suspend fun deleteNote(id: String) {}

        override fun observeStudioArtifacts(): Flow<List<com.example.data.local.StudioArtifactEntity>> =
            MutableStateFlow(emptyList())

        override suspend fun upsertStudioArtifact(artifact: com.example.data.local.StudioArtifactEntity) {}

        override suspend fun deleteStudioArtifact(id: String) {}

        override suspend fun deleteCustomMcpServer(id: String) {
            servers.value = servers.value.filterNot { it.id == id && it.isCustom }
        }
    }

    private lateinit var dao: FakeScholarlyDao
    private lateinit var executor: McpToolExecutor

    @Before
    fun setup() = runTest {
        dao = FakeScholarlyDao()
        dao.insertPassages(
            listOf(
                PassageEntity(
                    id = "aj_shami_zakat_2",
                    sourceId = "al_jami",
                    categoryId = "fiqh",
                    schoolOfThought = "فقہِ حنفی",
                    bookTitle = "رد المحتار",
                    author = "علامہ ابن عابدین الشامی",
                    volumeAndPage = "ج 2، ص 258",
                    arabicSnippet = "شَرْطُ وُجُوبِ الزَّكَاةِ مِلْكُ النِّصَابِ",
                    urduTranslation = "زکوٰۃ کے وجوب کی شرائط میں نصاب کا مالک ہونا اور سال گزرنا شامل ہے۔",
                    keywordsJoined = "زکوۃ|زکوٰۃ|نصاب|وجوب"
                ),
                PassageEntity(
                    id = "sh_bukhari_1",
                    sourceId = "shamela",
                    categoryId = "hadith",
                    schoolOfThought = "محدثین",
                    bookTitle = "صحیح البخاری",
                    author = "امام محمد بن اسماعیل البخاری",
                    volumeAndPage = "ج 1، ص 6",
                    arabicSnippet = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ",
                    urduTranslation = "تمام اعمال کا دارومدار نیتوں پر ہے۔",
                    keywordsJoined = "نیت|اعمال|اخلاص"
                )
            )
        )
        executor = McpToolExecutor(dao)
        executor.ensureDefaultServersSeeded()
    }

    @Test
    fun `search_aljami and get_aljami_reference retrieve exact grounded citation`() = runTest {
        val searchOutcome = executor.executeToolCall(
            toolName = "search_aljami",
            arguments = mapOf("query" to "زکوٰۃ کا نصاب اور وجوب"),
            filters = SearchFilters()
        )
        assertTrue(searchOutcome.retrievedPassages.isNotEmpty())
        assertEquals("aj_shami_zakat_2", searchOutcome.retrievedPassages.first().id)
        assertTrue(searchOutcome.toolResult.payloadJson.contains("aj_shami_zakat_2"))

        val refOutcome = executor.executeToolCall(
            toolName = "get_aljami_reference",
            arguments = mapOf("reference_id" to "aj_shami_zakat_2"),
            filters = SearchFilters()
        )
        assertEquals(1, refOutcome.retrievedPassages.size)
        assertEquals("رد المحتار", refOutcome.retrievedPassages.first().bookTitle)
    }

    @Test
    fun `search_connected_libraries queries shamela and refuses unmatched queries`() = runTest {
        val connectedOutcome = executor.executeToolCall(
            toolName = "search_connected_libraries",
            arguments = mapOf("query" to "اعمال اور نیت"),
            filters = SearchFilters()
        )
        assertTrue(connectedOutcome.retrievedPassages.any { it.id == "sh_bukhari_1" })

        val emptyOutcome = executor.executeToolCall(
            toolName = "search_aljami",
            arguments = mapOf("query" to "unrelated quantum semiconductor lithography"),
            filters = SearchFilters()
        )
        assertTrue(emptyOutcome.retrievedPassages.isEmpty())
        assertEquals(0, emptyOutcome.toolResult.matchedCount)
    }

    @Test
    fun `search_connected_libraries retrieves Aqidah Kalam and imported PDF book pages`() = runTest {
        dao.insertPassages(
            listOf(
                PassageEntity(
                    id = "ak_tahawiyyah_test",
                    sourceId = "aqidah_kalam",
                    categoryId = "aqidah",
                    schoolOfThought = "عقائدِ اہلِ سنت",
                    bookTitle = "العقيدة الطحاوية",
                    author = "امام ابو جعفر الطحاوی",
                    volumeAndPage = "ص 14",
                    arabicSnippet = "إِنَّ اللَّهَ وَاحِدٌ لَا شَرِيكَ لَهُ",
                    urduTranslation = "اللہ تعالیٰ یکتا ہے، اس کا کوئی شریک نہیں۔",
                    keywordsJoined = "توحید|عقیدہ|طحاویہ"
                )
            )
        )
        dao.upsertBookMeta(
            BookMetaEntity(
                id = "pdf_kalam_1",
                title = "شرح العقائد النسفیہ (PDF)",
                author = "علامہ تفتازانی",
                sourceId = "user_books",
                categoryId = "aqidah",
                schoolOfThought = "ماتریدیہ",
                totalPages = 120,
                formatId = "pdf"
            )
        )
        dao.insertBookPages(
            listOf(
                BookPageEntity(
                    id = "pdf_kalam_1_p_42",
                    bookId = "pdf_kalam_1",
                    pageNumber = 42,
                    chapterTitle = "باب صفات الباری",
                    arabicText = "حقائق الأشياء ثابتة والعلم بها متحقق خلافا للسوفسطائية",
                    urduText = "اشیاء کے حقائق ثابت ہیں اور ان کا علم متحقق ہے۔",
                    volumeAndPage = "صفحہ 42 از 120"
                )
            )
        )

        val aqidahOutcome = executor.executeToolCall(
            toolName = "search_connected_libraries",
            arguments = mapOf("query" to "عقیدہ طحاویہ توحید"),
            filters = SearchFilters()
        )
        assertTrue(aqidahOutcome.retrievedPassages.any { it.id == "ak_tahawiyyah_test" })

        val pdfOutcome = executor.executeToolCall(
            toolName = "search_connected_libraries",
            arguments = mapOf("query" to "حقائق الأشياء السوفسطائية"),
            filters = SearchFilters()
        )
        assertTrue(pdfOutcome.retrievedPassages.any { it.id == "userpage_pdf_kalam_1_p_42" })
    }
}
