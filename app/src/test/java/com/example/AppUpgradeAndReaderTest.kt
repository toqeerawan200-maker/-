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
        override suspend fun updateBookSelected(bookId: String, isSelected: Boolean) {}
        override suspend fun updateAllBooksSelected(isSelected: Boolean) {}
        override suspend fun renameBookTitle(bookId: String, newTitle: String) {}
        override suspend fun getSelectedBooks(): List<BookMetaEntity> = emptyList()
        override suspend fun getPagesForBooks(bookIds: List<String>, limit: Int): List<BookPageEntity> = emptyList()
        override fun observeNotes(): Flow<List<com.example.data.local.NotebookNoteEntity>> = emptyFlow()
        override suspend fun upsertNote(note: com.example.data.local.NotebookNoteEntity) {}
        override suspend fun deleteNote(id: String) {}
        override fun observeStudioArtifacts(): Flow<List<com.example.data.local.StudioArtifactEntity>> = emptyFlow()
        override suspend fun upsertStudioArtifact(artifact: com.example.data.local.StudioArtifactEntity) {}
        override suspend fun deleteStudioArtifact(id: String) {}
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
        assertEquals("https://app.turath.io/book/567", meta.directBookUrl)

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

    @Test
    fun `ScholarlyAgentParser rejects unreferenced passages and supports reasoned answers without forced citations`() {
        val unrelatedPassage = com.example.data.model.LibraryPassage(
            id = "zakat_unrelated",
            source = LibrarySource.AL_JAMI,
            category = com.example.data.model.BookCategory.FIQH,
            schoolOfThought = "فقہِ حنفی",
            bookTitle = "رد المحتار",
            author = "ابن عابدین",
            volumeAndPage = "ج 2، ص 258",
            arabicSnippet = "شَرْطُ وُجُوبِ الزَّكَاةِ",
            urduTranslation = "زکوٰۃ کے وجوب کی شرائط۔",
            keywords = listOf("زکوٰۃ")
        )

        val reasonedJson = """
            {
              "is_islamic_or_scholarly_query": true,
              "question_analysis": "Evaluate misconception on Aal-e-Imran vs Abu Talib",
              "selected_reference_ids": [],
              "claim_summaries_urdu": [],
              "unified_answer_urdu": "## سوال کا علمی تجزیہ\nقرآنِ کریم میں آلِ عمران سے مراد ابو طالب لینا تفسیری و نسبی اعتبار سے درست نہیں۔\n\n### قرآنی و تفسیری دلائل\n- سورہ آل عمران آیت 33 میں حضرت عمران (والدِ مریم علیہا السلام یا والدِ موسیٰ و ہارون علیہم السلام) مراد ہیں۔"
            }
        """.trimIndent()

        val outcome = com.example.data.ai.ScholarlyAgentParser.parseStructuredSynthesisJson(
            rawJson = reasonedJson,
            candidatePassages = listOf(unrelatedPassage),
            invokedTools = listOf("search_aljami"),
            webSearchQueries = emptyList(),
            groundingWebLinks = emptyList(),
            modelUsed = "gemini-4-hydrogen"
        )

        assertTrue(outcome.isFound)
        assertTrue("Unselected unrelated passage must not be forced into claims", outcome.claims.isEmpty())
        val answerText = checkNotNull(outcome.unifiedAnswerUrdu)
        assertTrue(answerText.contains("آلِ عمران"))
        assertFalse(answerText.contains("متصل مستند کتب خانوں"))
        assertFalse(answerText.contains("پیش کردہ حوالہ جات لغوی"))

        val outOfScopeJson = """
            {
              "is_islamic_or_scholarly_query": false,
              "question_analysis": "Off-topic tech query",
              "selected_reference_ids": [],
              "unified_answer_urdu": ""
            }
        """.trimIndent()
        val refused = com.example.data.ai.ScholarlyAgentParser.parseStructuredSynthesisJson(
            rawJson = outOfScopeJson,
            candidatePassages = emptyList(),
            invokedTools = listOf("search_aljami"),
            webSearchQueries = emptyList(),
            groundingWebLinks = emptyList(),
            modelUsed = "gemini-4-hydrogen"
        )
        assertFalse(refused.isFound)
    }

    @Test
    fun `ScholarlyAgentParser composeDirectOfflineSummary avoids canned template phrases`() {
        val passage = com.example.data.model.LibraryPassage(
            id = "sh_bukhari_1",
            source = LibrarySource.SHAMELA,
            category = com.example.data.model.BookCategory.HADITH,
            schoolOfThought = "محدثین",
            bookTitle = "صحیح البخاری",
            author = "امام بخاری",
            volumeAndPage = "ج 1، ص 6",
            arabicSnippet = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ",
            urduTranslation = "تمام اعمال کا دارومدار نیتوں پر ہے۔",
            keywords = listOf("نیت")
        )
        val claims = listOf(
            com.example.data.model.CitationClaim(
                citationNumber = 1,
                urduParagraph = "تمام اعمال کا دارومدار نیتوں پر ہے [1]",
                passage = passage
            )
        )
        val prose = com.example.data.ai.ScholarlyAgentParser.composeDirectOfflineSummary("اعمال میں نیت", claims)
        assertTrue(prose.contains("صحیح البخاری"))
        assertFalse(prose.contains("متصل مستند کتب خانوں"))
        assertFalse(prose.contains("پیش کردہ حوالہ جات لغوی"))
    }

    @Test
    fun `StructuredAnswerFormatter parses Markdown comparison tables and h4 headings cleanly`() {
        val md = """
            ## مذاہبِ اربعہ کا تقابلی جائزہ

            #### نمازِ وتر کا حکم

            | مذہب | حکم | بنیادی دلیل |
            | --- | --- | --- |
            | حنفی | `واجب` | حدیثِ وتر و احتیاط |
            | شافعی | سنتِ مؤکدہ | حدیثِ خمس صلوات |
        """.trimIndent()

        val blocks = StructuredAnswerFormatter.parseBlocks(md)
        val table = blocks.filterIsInstance<com.example.ui.components.AnswerBlock.Table>().single()
        assertEquals(listOf("مذہب", "حکم", "بنیادی دلیل"), table.headers)
        assertEquals(2, table.rows.size)
        assertEquals("حنفی", table.rows[0][0])
        assertTrue(blocks.any { it is com.example.ui.components.AnswerBlock.Heading3 && it.text.contains("وتر") })
    }

    @Test
    fun `ScholarlyAgentParser extracts verdict badge analysis mode keywords and follow-ups`() {
        val json = """
            {
              "is_islamic_or_scholarly_query": true,
              "verdict_badge_urdu": "جمہور کے نزدیک سنتِ مؤکدہ",
              "question_analysis_urdu": "سوال میں وتر کی فرضیت اور وجوب کا فرق پوچھا گیا ہے۔",
              "selected_reference_ids": [],
              "claim_summaries_urdu": [],
              "unified_answer_urdu": "## علمی خلاصہ\nوتر کے حکم میں احناف اور جمہور کا معروف فقہی اختلاف ہے۔",
              "follow_up_questions": [
                "دعائے قنوت کے الفاظ پر چاروں مذاہب کا کیا موقف ہے؟",
                "وتر میں قضا کب واجب یا مسنون ہوتی ہے؟",
                "صلاۃ الوتر اور تہجد میں کیا فرق ہے؟",
                "چوتھا اضافی سوال جو تین کی حد سے باہر ہے؟"
              ]
            }
        """.trimIndent()

        val outcome = com.example.data.ai.ScholarlyAgentParser.parseStructuredSynthesisJson(
            rawJson = json,
            candidatePassages = emptyList(),
            invokedTools = emptyList(),
            webSearchQueries = emptyList(),
            groundingWebLinks = emptyList(),
            modelUsed = "gemini-4-hydrogen",
            agentMode = com.example.data.model.ResearchAgentMode.COMPARATIVE,
            searchKeywordsUsed = listOf("وتر", "واجب", "سنت مؤکدہ")
        )

        assertTrue(outcome.isFound)
        assertEquals("جمہور کے نزدیک سنتِ مؤکدہ", outcome.verdictBadgeUrdu)
        assertEquals("سوال میں وتر کی فرضیت اور وجوب کا فرق پوچھا گیا ہے۔", outcome.questionAnalysisUrdu)
        assertEquals(com.example.data.model.ResearchAgentMode.COMPARATIVE, outcome.agentMode)
        assertEquals(3, outcome.followUpQuestions.size)
        assertEquals(listOf("وتر", "واجب", "سنت مؤکدہ"), outcome.searchKeywordsUsed)
    }

    @Test
    fun `ScholarlyAgentParser extractOrBuildFollowUps separates trailing follow-up section`() {
        val prose = """
            ## علمی جواب
            یہ اصل تحقیقی جواب ہے۔

            ### مزید تحقیقی سوالات
            - اس مسئلے میں امام شافعی کی دلیل کیا ہے؟
            - کیا صحابہ کا عمل اس پر مروی ہے؟
            - متاخرین حنفیہ نے اس پر کیا ترجیح دی؟
        """.trimIndent()

        val (body, followUps) = com.example.data.ai.ScholarlyAgentParser.extractOrBuildFollowUps(prose, "اصل سوال")
        assertTrue(body.contains("یہ اصل تحقیقی جواب ہے۔"))
        assertFalse(body.contains("مزید تحقیقی سوالات"))
        assertEquals(3, followUps.size)
        assertEquals("اس مسئلے میں امام شافعی کی دلیل کیا ہے؟", followUps[0])
    }

    @Test
    fun `NotebookEditingHelper applies rich markdown formatting and reorders slides cleanly`() {
        val bolded = com.example.data.model.NotebookEditingHelper.applyFormatting(
            currentText = "اہم دلیل یہاں ہے۔",
            selectionStart = 0,
            selectionEnd = 8,
            action = com.example.data.model.NotebookEditingHelper.FormatAction.BOLD
        )
        assertEquals("**اہم دلیل** یہاں ہے۔", bolded)

        val headed = com.example.data.model.NotebookEditingHelper.applyFormatting(
            currentText = "متن",
            selectionStart = 3,
            selectionEnd = 3,
            action = com.example.data.model.NotebookEditingHelper.FormatAction.HEADING_2
        )
        assertTrue(headed.contains("\n## نئی ہیڈنگ\n"))

        val quoted = com.example.data.model.NotebookEditingHelper.applyFormatting(
            currentText = "پہلی سطر\nدوسری سطر",
            selectionStart = 0,
            selectionEnd = 17,
            action = com.example.data.model.NotebookEditingHelper.FormatAction.BLOCK_QUOTE
        )
        assertEquals("> پہلی سطر\n> دوسری سطر", quoted)

        val s1 = com.example.data.model.EditableSlide(id = "1", title = "تعارف", bullets = listOf("نکتہ اول"))
        val s2 = com.example.data.model.EditableSlide(id = "2", title = "دلائل", bullets = listOf("نکتہ دوم"), citationLabel = "صحیح البخاری")
        val moved = com.example.data.model.NotebookEditingHelper.moveSlide(listOf(s1, s2), 0, 1)
        assertEquals(listOf("2", "1"), moved.map { it.id })

        val md = com.example.data.model.NotebookEditingHelper.exportSlidesToMarkdown("علمی پریزنٹیشن", moved)
        assertTrue(md.contains("# علمی پریزنٹیشن"))
        assertTrue(md.contains("## سلائیڈ 1: دلائل"))
        assertTrue(md.contains("> حوالہ: صحیح البخاری"))
    }

    @Test
    fun `NotebookJsonCodec round-trips slides and infographic data without reflection plugin`() {
        val slides = listOf(
            com.example.data.model.EditableSlide(
                id = "sl_1",
                title = "واجب اور فرض کا فرق",
                bullets = listOf("فرض دلیلِ قطعی سے ثابت ہے", "واجب دلیلِ ظنی سے ثابت ہے"),
                citationLabel = "اصول الشاشی، ص 45",
                speakerNote = "مثال کے طور پر نمازِ وتر"
            )
        )
        val decodedSlides = com.example.data.model.NotebookJsonCodec.decodeSlides(
            com.example.data.model.NotebookJsonCodec.encodeSlides(slides)
        )
        assertEquals(slides, decodedSlides)

        val infographic = com.example.data.model.StudioInfographicData(
            title = "احکامِ خمسہ",
            subtitle = "اصولِ فقہ کا خلاصہ",
            keyTakeaway = "عمل کی نوعیت کے لحاظ سے احکام مختلف ہیں۔",
            layoutType = "pillars",
            nodes = listOf(
                com.example.data.model.InfographicNode(title = "فرض", badge = "قطعی", detail = "انکار کفر"),
                com.example.data.model.InfographicNode(title = "واجب", badge = "ظنی", detail = "ترک گناہ")
            )
        )
        val decodedInfo = com.example.data.model.NotebookJsonCodec.decodeInfographic(
            com.example.data.model.NotebookJsonCodec.encodeInfographic(infographic)
        )
        assertEquals(infographic, decodedInfo)
    }

    @Test
    fun `turath api parser decodes stringified meta json cleanly without leaking raw json or fake page 1`() {
        val connector = TurathConnector(dummyDao)
        val stringifiedMeta = """
            {
              "data": [
                {
                  "book_id": 777,
                  "meta": "{\"headings\":[\"باب التوحيد\"],\"page_id\":42,\"vol\":\"2\",\"k_name\":\"شرح العقيدة الطحاوية\",\"author_name\":\"ابن أبي العز\"}",
                  "text": "<b>التوحيد</b> حق الله على العبيد"
                },
                {
                  "book_id": 888,
                  "meta": "{\"k_name\":\"الأصول الثلاثة\",\"author_name\":\"محمد بن عبد الوهاب\"}",
                  "text": "الأصل الأول معرفة العبد ربه"
                }
              ]
            }
        """.trimIndent()

        val hits = connector.parseTurathApiSearch(stringifiedMeta)
        assertEquals(2, hits.size)

        val first = hits[0]
        assertFalse(first.bookTitle.contains("{"))
        assertFalse(first.bookTitle.contains("headings"))
        assertEquals("شرح العقيدة الطحاوية", first.bookTitle)
        assertEquals("ابن أبي العز", first.author)
        assertEquals("ج 2، ص 42", first.volumeAndPage)
        assertEquals("https://app.turath.io/book/777/42", first.sourceUrl)

        val second = hits[1]
        assertEquals("الأصول الثلاثة", second.bookTitle)
        assertEquals("محمد بن عبد الوهاب", second.author)
        assertEquals("https://app.turath.io/book/888", second.sourceUrl)
        assertFalse("Must never fabricate fake /1 page number", second.sourceUrl!!.endsWith("/1"))
    }

    @Test
    fun `ScholarlyTextSanitizer strips raw Turath json metadata from titles authors passages and prose`() {
        val rawMeta = """{"headings":["کتاب الصلوٰۃ"],"page_id":19,"vol":"1","k_name":"سنن أبي داود","author_name":"أبو داود السجستاني"}"""
        assertTrue(com.example.data.connectors.ScholarlyTextSanitizer.looksLikeRawJson(rawMeta))
        assertEquals("سنن أبي داود", com.example.data.connectors.ScholarlyTextSanitizer.cleanBookTitle(rawMeta))
        assertEquals("أبو داود السجستاني", com.example.data.connectors.ScholarlyTextSanitizer.cleanAuthor(rawMeta))

        val prose = "حوالہ: $rawMeta — یہ حدیث مستند ہے۔"
        val cleanedProse = com.example.data.connectors.ScholarlyTextSanitizer.stripEmbeddedJsonBlobs(prose)
        assertFalse(cleanedProse.contains("headings"))
        assertFalse(cleanedProse.contains("page_id"))
        assertTrue(cleanedProse.contains("سنن أبي داود"))

        val dirtyPassage = com.example.data.model.LibraryPassage(
            id = "p_dirty",
            source = LibrarySource.TURATH,
            category = com.example.data.model.BookCategory.HADITH,
            schoolOfThought = "محدثین",
            bookTitle = rawMeta,
            author = "",
            volumeAndPage = "",
            arabicSnippet = "إِنَّمَا الأَعْمَالُ",
            urduTranslation = rawMeta,
            keywords = emptyList()
        )
        val clean = com.example.data.connectors.ScholarlyTextSanitizer.sanitizePassage(dirtyPassage)
        assertEquals("سنن أبي داود", clean.bookTitle)
        assertEquals("أبو داود السجستاني", clean.author)
        assertEquals("ج 1، ص 19", clean.volumeAndPage)
        assertFalse(clean.urduTranslation.contains("headings"))
    }

    @Test
    fun `BookLinkSanitizer resolveVerifiedBookOrPageUrl never fabricates fake page 1`() {
        val (exactUrl, isExact) = BookLinkSanitizer.resolveVerifiedBookOrPageUrl(
            source = LibrarySource.TURATH,
            bookTitle = "شرح العقيدة الطحاوية",
            fallbackUrl = "https://app.turath.io/book/777/42",
            volumeAndPage = "ج 2، ص 42"
        )
        assertEquals("https://app.turath.io/book/777/42", exactUrl)
        assertTrue(isExact)

        val (singleVolUrl, singleVolExact) = BookLinkSanitizer.resolveVerifiedBookOrPageUrl(
            source = LibrarySource.SHAMELA,
            bookTitle = "الأصول الثلاثة",
            fallbackUrl = "https://shamela.ws/book/1234",
            volumeAndPage = "ج 1، ص 15"
        )
        assertEquals("https://shamela.ws/book/1234/15", singleVolUrl)
        assertTrue(singleVolExact)

        val (multiVolBookOnly, multiVolExact) = BookLinkSanitizer.resolveVerifiedBookOrPageUrl(
            source = LibrarySource.SHAMELA,
            bookTitle = "المجموع",
            fallbackUrl = "https://shamela.ws/book/2186",
            volumeAndPage = "ج 3، ص 55"
        )
        assertEquals("https://shamela.ws/book/2186", multiVolBookOnly)
        assertFalse(multiVolExact)
    }

    @Test
    fun `Studio pro editing helpers handle extended formatting, duplicate, reorder, stats, and theme codec`() {
        val numbered = com.example.data.model.NotebookEditingHelper.applyFormatting(
            currentText = "اول\nدوم",
            selectionStart = 0,
            selectionEnd = 7,
            action = com.example.data.model.NotebookEditingHelper.FormatAction.NUMBERED_LIST
        )
        assertEquals("1. اول\n2. دوم", numbered)

        val table = com.example.data.model.NotebookEditingHelper.applyFormatting(
            currentText = "خلاصہ",
            selectionStart = 5,
            selectionEnd = 5,
            action = com.example.data.model.NotebookEditingHelper.FormatAction.TABLE
        )
        assertTrue(table.contains("| عنوان / قول |"))
        assertTrue(table.contains("| --- |"))

        val divider = com.example.data.model.NotebookEditingHelper.applyFormatting(
            currentText = "حصہ اول",
            selectionStart = 7,
            selectionEnd = 7,
            action = com.example.data.model.NotebookEditingHelper.FormatAction.DIVIDER
        )
        assertTrue(divider.contains("---"))

        val cite = com.example.data.model.NotebookEditingHelper.applyFormatting(
            currentText = "دلیل",
            selectionStart = 4,
            selectionEnd = 4,
            action = com.example.data.model.NotebookEditingHelper.FormatAction.CITATION
        )
        assertTrue(cite.contains("[کتاب کا نام"))

        val stats = com.example.data.model.NotebookEditingHelper.countTextStats("یہ ایک علمی تحقیقی جملہ ہے")
        assertEquals(6, stats.words)
        assertEquals(1, stats.readingMinutes)

        val slides = listOf(
            com.example.data.model.EditableSlide(
                id = "a",
                title = "عنوان",
                bullets = listOf("نکتہ"),
                layoutType = "quote",
                themeId = "royal_gold"
            )
        )
        val duped = com.example.data.model.NotebookEditingHelper.duplicateSlide(slides, 0, "b")
        assertEquals(2, duped.size)
        assertEquals("b", duped[1].id)
        assertEquals("royal_gold", duped[1].themeId)
        assertEquals("quote", duped[1].layoutType)

        val decodedSlides = com.example.data.model.NotebookJsonCodec.decodeSlides(
            com.example.data.model.NotebookJsonCodec.encodeSlides(duped)
        )
        assertEquals("royal_gold", decodedSlides.first().themeId)
        assertEquals("quote", decodedSlides.first().layoutType)

        val nodes = listOf(
            com.example.data.model.InfographicNode(title = "پہلا", badge = "1", detail = "تفصیل 1"),
            com.example.data.model.InfographicNode(title = "دوسرا", badge = "2", detail = "تفصیل 2")
        )
        val movedNodes = com.example.data.model.NotebookEditingHelper.moveNode(nodes, 0, 1)
        assertEquals(listOf("دوسرا", "پہلا"), movedNodes.map { it.title })
        val dupedNodes = com.example.data.model.NotebookEditingHelper.duplicateNode(movedNodes, 0)
        assertEquals(3, dupedNodes.size)

        val info = com.example.data.model.StudioInfographicData(
            title = "ٹائم لائن خاکہ",
            layoutType = "timeline",
            themeId = "midnight_blue",
            nodes = dupedNodes
        )
        val decodedInfo = com.example.data.model.NotebookJsonCodec.decodeInfographic(
            com.example.data.model.NotebookJsonCodec.encodeInfographic(info)
        )
        assertEquals("midnight_blue", decodedInfo?.themeId)
        assertEquals("timeline", decodedInfo?.layoutType)
    }
}
