package com.example

import com.example.data.connectors.AlJamiConnector
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.connectors.ShamelaConnector
import com.example.data.connectors.TurathConnector
import com.example.data.local.BookMetaEntity
import com.example.data.local.BookPageEntity
import com.example.data.local.McpServerEntity
import com.example.data.local.PassageEntity
import com.example.data.local.ResearchHistoryEntity
import com.example.data.local.ScholarlyDao
import com.example.data.model.LibrarySource
import com.example.data.reader.BookLibraryRepository
import com.example.data.update.AppUpdateManager
import com.example.ui.components.AnswerBlock
import com.example.ui.components.StructuredAnswerFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppUpgradeAndReaderTest {

    private val dummyDao = object : ScholarlyDao {
        override fun observeAllPassages(): Flow<List<PassageEntity>> = emptyFlow()
        override suspend fun getAllPassages(): List<PassageEntity> = emptyList()
        override suspend fun getPassagesBySource(sourceId: String): List<PassageEntity> = emptyList()
        override suspend fun getPassageById(id: String): PassageEntity? = null
        override suspend fun countPassages(): Int = 0
        override suspend fun countBySource(sourceId: String): Int = 0
        override suspend fun insertPassages(items: List<PassageEntity>) {}
        override fun observeAllBooks(): Flow<List<BookMetaEntity>> = emptyFlow()
        override suspend fun getBookById(bookId: String): BookMetaEntity? = null
        override suspend fun getBookByTitle(bookTitle: String): BookMetaEntity? = null
        override suspend fun countBooks(): Int = 0
        override suspend fun upsertBookMeta(meta: BookMetaEntity) {}
        override suspend fun insertBookPages(pages: List<BookPageEntity>) {}
        override suspend fun getBookPage(bookId: String, pageNumber: Int): BookPageEntity? = null
        override suspend fun getImportedBooks(): List<BookMetaEntity> = emptyList()
        override suspend fun searchBookPagesByKeyword(keyword: String, limit: Int): List<BookPageEntity> = emptyList()
        override suspend fun deletePagesForBook(bookId: String) {}
        override suspend fun deleteBookMeta(bookId: String) {}
        override fun observeHistory(): Flow<List<ResearchHistoryEntity>> = emptyFlow()
        override suspend fun insertHistory(item: ResearchHistoryEntity) {}
        override suspend fun deleteHistory(id: String) {}
        override fun observeMcpServers(): Flow<List<McpServerEntity>> = emptyFlow()
        override suspend fun getMcpServers(): List<McpServerEntity> = emptyList()
        override suspend fun countMcpServers(): Int = 0
        override suspend fun upsertMcpServer(server: McpServerEntity) {}
        override suspend fun insertMcpServers(servers: List<McpServerEntity>) {}
        override suspend fun deleteCustomMcpServer(id: String) {}
    }

    @Test
    fun `paginateTextChunks splits heavy Arabic and Urdu text cleanly across pages without loss`() {
        val sampleParagraph = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ — تمام اعمال کا دارومدار نیتوں پر ہے۔\n"
        val longBookText = sampleParagraph.repeat(60)

        val pages = BookLibraryRepository.paginateTextChunks(longBookText, maxCharsPerPage = 400)
        assertTrue(pages.size > 5)
        assertTrue(pages.all { it.length <= 420 && it.isNotBlank() })
        val rejoinedLength = pages.sumOf { it.length }
        assertTrue(rejoinedLength >= longBookText.trim().length - pages.size * 2)
    }

    @Test
    fun `semantic and rolling GitHub release comparisons detect newer versions accurately`() {
        assertTrue(AppUpdateManager.compareSemanticVersions("v1.2.0", "1.0") > 0)
        assertEquals(0, AppUpdateManager.compareSemanticVersions("v1.0.0", "1.0"))
        assertTrue(AppUpdateManager.compareSemanticVersions("v1.0.1", "1.0.2") < 0)

        assertTrue(
            AppUpdateManager.isReleaseNewer(
                remoteTag = "v1.1",
                currentVersion = "1.0",
                remotePublishedAt = "2026-12-13T00:00:00Z",
                lastInstalledPublishedAt = ""
            )
        )
        assertFalse(
            AppUpdateManager.isReleaseNewer(
                remoteTag = "v1.0",
                currentVersion = "1.0",
                remotePublishedAt = "2026-12-13T00:00:00Z",
                lastInstalledPublishedAt = ""
            )
        )
        assertTrue(
            AppUpdateManager.isReleaseNewer(
                remoteTag = "debug-latest",
                currentVersion = "1.0",
                remotePublishedAt = "2026-12-13T08:00:00Z",
                lastInstalledPublishedAt = "2026-12-12T08:00:00Z"
            )
        )
        assertFalse(
            AppUpdateManager.isReleaseNewer(
                remoteTag = "debug-latest",
                currentVersion = "1.0",
                remotePublishedAt = "2026-12-13T08:00:00Z",
                lastInstalledPublishedAt = "2026-12-13T08:00:00Z"
            )
        )
    }

    @Test
    fun `turath api parser extracts cleaned Arabic snippet and verified turath io book url`() {
        val connector = TurathConnector(dummyDao)
        val sampleResponse = """
            {
              "data": [
                {
                  "book_id": 1234,
                  "page": 88,
                  "book_name": "شرح العقيدة الطحاوية",
                  "author_name": "ابن أبي العز الحنفي",
                  "text": "<span class='hl'>التوحيد</span> أصل الدين"
                }
              ]
            }
        """.trimIndent()

        val parsed = connector.parseTurathApiSearch(sampleResponse)
        assertEquals(1, parsed.size)
        val hit = parsed.first()
        assertEquals(LibrarySource.TURATH, hit.source)
        assertEquals("شرح العقيدة الطحاوية", hit.bookTitle)
        assertEquals("التوحيد أصل الدين", hit.arabicSnippet)
        assertEquals("https://app.turath.io/book/1234/88", hit.sourceUrl)
    }

    @Test
    fun `BookLinkSanitizer rejects bare library roots and preserves or generates book links`() {
        assertTrue(BookLinkSanitizer.isBareLibraryRootUrl("https://shamela.ws/"))
        assertTrue(BookLinkSanitizer.isBareLibraryRootUrl("https://aljam3.com"))
        assertTrue(BookLinkSanitizer.isBareLibraryRootUrl("https://app.turath.io/"))
        assertFalse(BookLinkSanitizer.isBareLibraryRootUrl("https://shamela.ws/book/1730"))
        assertFalse(BookLinkSanitizer.isBareLibraryRootUrl("https://aljam3.com/?s=abc"))

        val preserved = BookLinkSanitizer.buildDirectBookQueryUrl(
            LibrarySource.SHAMELA,
            "صحیح البخاری",
            "https://shamela.ws/book/1730"
        )
        assertEquals("https://shamela.ws/book/1730", preserved)

        val upgraded = BookLinkSanitizer.buildDirectBookQueryUrl(
            LibrarySource.AL_JAMI,
            "المجموع شرح المهذب",
            "https://aljam3.com/"
        )
        assertTrue(upgraded.startsWith("https://aljam3.com/?s="))
        assertEquals("1730", BookLinkSanitizer.extractShamelaBookId("https://shamela.ws/book/1730/5"))
        assertEquals(1234, BookLinkSanitizer.extractTurathBookId("https://app.turath.io/book/1234/88"))
    }

    @Test
    fun `turath full book metadata and page parsers extract page count and cleaned text`() {
        val connector = TurathConnector(dummyDao)
        val metaJson = """
            {
              "meta": {
                "name": "العقيدة الواسطية",
                "author": "ابن تيمية"
              },
              "indexes": {
                "page_bounds": [1, 142]
              }
            }
        """.trimIndent()
        val meta = connector.parseTurathBookMetaResponse(567, metaJson)
        assertNotNull(meta)
        assertEquals(142, meta!!.totalPages)
        assertEquals("العقيدة الواسطية", meta.title)
        assertEquals("https://app.turath.io/book/567/1", meta.directBookUrl)

        val pageJson = """
            {
              "text": "<p>الحمد لله الذي أرسل رسوله بالهدى ودين الحق</p><p>أما بعد فهذا اعتقاد الفرقة الناجية</p>",
              "meta": {
                "vol": "1",
                "page": "8",
                "heading": "مقدمة الكتاب"
              }
            }
        """.trimIndent()
        val page = connector.parseTurathPageResponse(567, 8, 142, pageJson)
        assertNotNull(page)
        assertEquals(142, page!!.totalPages)
        assertEquals("ج 1، ص 8", page.volumeAndPage)
        assertTrue(page.arabicText.contains("الحمد لله"))
        assertEquals("https://app.turath.io/book/567/8", page.pageUrl)
    }

    @Test
    fun `shamela page parser extracts book text, max pagination count, and direct book page url`() {
        val connector = ShamelaConnector(dummyDao)
        val sampleHtml = """
            <html>
              <head><title>صحيح البخاري - المكتبة الشاملة</title></head>
              <body>
                <h1>صحيح البخاري</h1>
                <div class='nass margin-top-10'>
                  <p>حدثنا الحميدي عبد الله بن الزبير قال حدثنا سفيان قال إنما الأعمال بالنيات</p>
                  <p>باب كيف كان بدء الوحي إلى رسول الله صلى الله عليه وسلم</p>
                </div>
                <div class="pagination">
                  <a href="/book/1730/2">التالي</a>
                  <a href="https://shamela.ws/book/1730/3240">الأخيرة</a>
                </div>
              </body>
            </html>
        """.trimIndent()

        val page = connector.parseShamelaPageHtml("1730", 1, sampleHtml)
        assertNotNull(page)
        assertEquals(3240, page!!.totalPages)
        assertEquals("https://shamela.ws/book/1730/1", page.pageUrl)
        assertTrue(page.arabicText.contains("إنما الأعمال بالنيات"))
    }

    @Test
    fun `aljami article parser splits long book text across pages with exact article url`() {
        val connector = AlJamiConnector(dummyDao)
        val longParagraph = "النية شرط في جميع العبادات المقصودة لذاتها ومحلها القلب عند جمهور العلماء. ".repeat(35)
        val html = """
            <html><body>
              <h1>المجموع شرح المهذب</h1>
              <div class="entry-content"><p>$longParagraph</p></div>
            </body></html>
        """.trimIndent()
        val url = "https://aljam3.com/al-majmu-sharh-al-muhadhdhab/"
        val pages = connector.parseAlJamiArticleHtml(url, "المجموع", html)
        assertTrue(pages.size >= 2)
        assertEquals("المجموع شرح المهذب", pages.first().chapterTitle)
        assertEquals(url, pages.first().pageUrl)
    }

    @Test
    fun `scholarly corpus json contains zero bare library root urls`() {
        val candidates = listOf(
            File("src/main/assets/scholarly_corpus.json"),
            File("app/src/main/assets/scholarly_corpus.json")
        )
        val corpusFile = candidates.firstOrNull { it.exists() }
        assertNotNull("scholarly_corpus.json not found for validation", corpusFile)
        val json = corpusFile!!.readText()
        val urlMatches = Regex(""""sourceUrl"\s*:\s*"([^"]+)"""").findAll(json).map { it.groupValues[1] }.toList()
        assertTrue(urlMatches.isNotEmpty())
        urlMatches.forEach { url ->
            assertFalse("Bare library URL found in corpus: $url", BookLinkSanitizer.isBareLibraryRootUrl(url))
        }
    }

    @Test
    fun `StructuredAnswerFormatter parses headings, bullets, blockquotes and strips raw json fences`() {
        val raw = """
            ```json
            {"found": true, "claims": []}
            ```
            ## علمی و تحقیقی خلاصہ
            اہلِ سنت کا موقف واضح دلائل پر مبنی ہے۔

            ### اہم علمی نکات و دلائل
            - **توحیدِ باری تعالیٰ**: قرآن و سنت سے ثابت ہے [صحیح البخاری](https://shamela.ws/book/1730/5)
            > إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ

            {"found": true, "answer": "trailing"}
        """.trimIndent()

        val sanitized = StructuredAnswerFormatter.sanitizeAnswerDisplayText(raw)
        assertFalse(sanitized.contains("\"claims\""))
        assertFalse(sanitized.contains("\"found\""))

        val blocks = StructuredAnswerFormatter.parseBlocks(raw)
        assertTrue(blocks.any { it is AnswerBlock.Heading2 && it.text == "علمی و تحقیقی خلاصہ" })
        assertTrue(blocks.any { it is AnswerBlock.Heading3 && it.text == "اہم علمی نکات و دلائل" })
        assertTrue(blocks.any { it is AnswerBlock.BulletItem && it.text.contains("https://shamela.ws/book/1730/5") })
        assertTrue(blocks.any { it is AnswerBlock.BlockQuote && it.text.contains("الأَعْمَالُ") })
    }

    @Test
    fun `BookLinkSanitizer extracts page numbers from Shamela, Turath and single-volume citations`() {
        assertEquals(42, BookLinkSanitizer.extractPageNumberFromUrl("https://shamela.ws/book/1730/42"))
        assertEquals(88, BookLinkSanitizer.extractPageNumberFromUrl("https://app.turath.io/book/1234/88"))
        assertEquals(15, BookLinkSanitizer.extractSingleVolumePageNumber("ج 1، ص 15"))
        assertEquals(null, BookLinkSanitizer.extractSingleVolumePageNumber("ج 3، ص 15"))
    }

    @Test
    fun `AppUpdateManager uses preconfigured default GitHub repo when user slug is blank or invalid`() {
        assertEquals("toqeerawan200-maker/AlBaheth", AppUpdateManager.DEFAULT_REPO_SLUG)
        assertEquals("toqeerawan200-maker/AlBaheth", AppUpdateManager.resolveEffectiveRepoSlug(""))
        assertEquals("toqeerawan200-maker/AlBaheth", AppUpdateManager.resolveEffectiveRepoSlug("invalid"))
        assertEquals(
            "toqeerawan200-maker/AlBaheth",
            AppUpdateManager.resolveEffectiveRepoSlug("https://github.com/toqeerawan200-maker/AlBaheth/")
        )
    }

    @Test
    fun `BookLinkSanitizer distinguishes direct book-page URLs from search query URLs`() {
        assertTrue(BookLinkSanitizer.isSearchQueryUrl("https://shamela.ws/search?term=abc"))
        assertTrue(BookLinkSanitizer.isSearchQueryUrl("https://aljam3.com/?s=abc"))
        assertTrue(BookLinkSanitizer.isSearchQueryUrl("https://app.turath.io/?q=abc"))
        assertFalse(BookLinkSanitizer.hasSpecificBookOrArticlePath("https://shamela.ws/search?term=abc"))
        assertFalse(BookLinkSanitizer.hasSpecificBookOrArticlePath("https://aljam3.com/"))
        assertTrue(BookLinkSanitizer.hasSpecificBookOrArticlePath("https://shamela.ws/book/1730"))
        assertTrue(BookLinkSanitizer.hasSpecificBookOrArticlePath("https://app.turath.io/book/1234/88"))
        assertTrue(BookLinkSanitizer.hasSpecificBookOrArticlePath("https://aljam3.com/al-majmu/"))
    }

    @Test
    fun `StructuredAnswerFormatter strips trailing references section cleanly for unified display`() {
        val essay = """
            ## علمی و تحقیقی خلاصہ
            مستند بیان۔

            ### اہم علمی نکات و دلائل
            - پہلا نکتہ [1]

            ### مستند کتب کے حوالے اور لنکس
            1. **صحیح البخاری**
        """.trimIndent()

        val stripped = StructuredAnswerFormatter.stripTrailingReferencesSection(essay)
        assertTrue(stripped.contains("## علمی و تحقیقی خلاصہ"))
        assertTrue(stripped.contains("پہلا نکتہ"))
        assertFalse(stripped.contains("### مستند کتب کے حوالے اور لنکس"))
    }
}
