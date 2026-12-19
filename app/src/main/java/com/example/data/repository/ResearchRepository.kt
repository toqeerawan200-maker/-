package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.ai.AiRepository
import com.example.data.ai.FirebaseAiSynthesisRepository
import com.example.data.ai.StudioGenerationRepository
import com.example.data.connectors.AlJamiConnector
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.connectors.ShamelaConnector
import com.example.data.connectors.TurathConnector
import com.example.data.local.McpServerEntity
import com.example.data.local.NotebookNoteEntity
import com.example.data.local.PassageEntity
import com.example.data.local.ResearchHistoryEntity
import com.example.data.local.ScholarlyDatabase
import com.example.data.local.StudioArtifactEntity
import com.example.data.mcp.AlJamiCorpusImporter
import com.example.data.mcp.McpClient
import com.example.data.mcp.McpConnectionState
import com.example.data.mcp.McpServerConfig
import com.example.data.mcp.McpToolExecutor
import com.example.data.model.BookCategory
import com.example.data.model.BookFormat
import com.example.data.model.BookPageContent
import com.example.data.model.CatalogSearchHit
import com.example.data.model.ConnectorStatus
import com.example.data.model.CorpusRecordDto
import com.example.data.model.LibraryBookItem
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.NotebookNote
import com.example.data.model.ResearchResult
import com.example.data.model.SamplePrompt
import com.example.data.model.SearchFilters
import com.example.data.model.StudioArtifact
import com.example.data.model.StudioArtifactType
import com.example.data.reader.BookLibraryRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder
import java.util.UUID

class ResearchRepository(
    private val context: Context,
    private val database: ScholarlyDatabase = ScholarlyDatabase.getInstance(context),
    val aiRepository: AiRepository = FirebaseAiSynthesisRepository(context)
) {
    private val dao = database.scholarlyDao()
    private val mcpClient = McpClient()
    private val mcpToolExecutor = McpToolExecutor(dao, mcpClient)
    private val alJamiImporter = AlJamiCorpusImporter(context, dao)
    private val bookLibraryRepository = BookLibraryRepository(context, dao)
    private val alJamiConnector = AlJamiConnector(dao)
    private val shamelaConnector = ShamelaConnector(dao)
    private val turathConnector = TurathConnector(dao)
    private val studioGenRepo = StudioGenerationRepository(context)
    private val moshi: Moshi by lazy {
        Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    }
    private val corpusSyncMutex = Mutex()
    private val verifiedBookLinkCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    @Volatile
    private var isCorpusSynced: Boolean = false

    companion object {
        const val STRICT_REFUSAL_URDU =
            "متصل لائبریریوں (مکتبہ شاملہ / التراث / الجامع الکبیر) میں اس موضوع پر براہِ راست حوالہ نہیں ملا"
    }

    val samplePrompts: List<SamplePrompt> = listOf(
        SamplePrompt(
            id = "sample_aqidah_kalam",
            titleUrdu = "عقائدِ اہلِ سنت اور علمِ کلام",
            queryText = "اہلِ سنت والجماعت کے نزدیک توحید، صفاتِ الٰہیہ اور عقیدہ طحاویہ و نسفیہ کے بنیادی اصول کیا ہیں؟",
            category = BookCategory.AQIDAH,
            sourceHint = "عقیدہ طحاویہ • شرح العقائد النسفیہ • الاقتصاد فی الاعتقاد"
        ),
        SamplePrompt(
            id = "sample_niyyah",
            titleUrdu = "اعمال میں نیت اور اخلاص",
            queryText = "اعمال میں نیت کی شرعی حیثیت اور اخلاص کے حوالے سے احادیث اور فقہاء کی آراء کیا ہیں؟",
            category = BookCategory.HADITH,
            sourceHint = "مکتبہ شاملہ • التراث • صحیح البخاری • المجموع"
        ),
        SamplePrompt(
            id = "sample_riba",
            titleUrdu = "بیع اور ربا (سود) کی حرمت",
            queryText = "أحل الله البيع وحرم الربا — قرآن و فقہ میں ربا اور سود کی تعریف اور اقسام کیا ہیں؟",
            category = BookCategory.FIQH,
            sourceHint = "مکتبہ شاملہ • التراث • بدایۃ المجتہد • تفسیر القرطبی"
        ),
        SamplePrompt(
            id = "sample_zakat",
            titleUrdu = "زکوٰۃ کا نصاب اور مصارف",
            queryText = "زکوٰۃ کے وجوب کی شرائط، سونے چاندی کا نصاب اور آٹھ مصارفِ زکوٰۃ کن کتابوں میں مذکور ہیں؟",
            category = BookCategory.TAFSIR,
            sourceHint = "مکتبہ شاملہ • فتاویٰ شامی • تفسیر ابن کثیر • الجامع"
        ),
        SamplePrompt(
            id = "sample_sabr_badr",
            titleUrdu = "صبر، شکر اور غزوہ بدر",
            queryText = "قرآن و حدیث میں صبر و شکر کی فضیلت اور غزوہ بدر یوم الفرقان کے تاریخی حوالہ جات بیان کریں",
            category = BookCategory.TARIKH,
            sourceHint = "مکتبہ شاملہ • التراث • صحیح مسلم • البدایہ والنہایہ"
        )
    )

    val allPassagesFlow: Flow<List<LibraryPassage>> =
        dao.observeAllPassages().map { list -> list.map { it.toDomain() } }

    val allBooksFlow: Flow<List<LibraryBookItem>> = bookLibraryRepository.allBooksFlow

    val notesFlow: Flow<List<NotebookNote>> =
        dao.observeNotes().map { list -> list.map { it.toDomain() } }

    val studioArtifactsFlow: Flow<List<StudioArtifact>> =
        dao.observeStudioArtifacts().map { list -> list.map { it.toDomain() } }

    val historyFlow: Flow<List<ResearchHistoryEntity>> = dao.observeHistory()

    val mcpServersFlow: Flow<List<McpServerConfig>> =
        dao.observeMcpServers().map { list -> list.map { it.toDomain() } }

    suspend fun ensureCorpusSynced() = withContext(Dispatchers.IO) {
        if (isCorpusSynced) return@withContext
        corpusSyncMutex.withLock {
            if (isCorpusSynced) return@withLock
            mcpToolExecutor.ensureDefaultServersSeeded()
            val jsonText = context.assets.open("scholarly_corpus.json").bufferedReader().use { it.readText() }
            val type = Types.newParameterizedType(List::class.java, CorpusRecordDto::class.java)
            val adapter = moshi.adapter<List<CorpusRecordDto>>(type)
            val records = adapter.fromJson(jsonText).orEmpty()

            val existingPassages = dao.getAllPassages().associateBy { it.id }
            val toUpsert = mutableListOf<PassageEntity>()
            for (dto in records) {
                val existing = existingPassages[dto.id]
                val cleanUrl = BookLinkSanitizer.buildDirectBookQueryUrl(
                    source = LibrarySource.fromId(dto.sourceId),
                    bookTitle = dto.bookTitle,
                    fallbackUrl = dto.sourceUrl
                )
                if (existing == null || BookLinkSanitizer.isBareLibraryRootUrl(existing.sourceUrl)) {
                    toUpsert.add(
                        PassageEntity(
                            id = dto.id,
                            sourceId = dto.sourceId,
                            categoryId = dto.categoryId,
                            schoolOfThought = dto.schoolOfThought,
                            bookTitle = dto.bookTitle,
                            author = dto.author,
                            volumeAndPage = dto.volumeAndPage,
                            arabicSnippet = dto.arabicSnippet,
                            urduTranslation = dto.urduTranslation,
                            keywordsJoined = dto.keywords.joinToString("|"),
                            sourceUrl = cleanUrl
                        )
                    )
                }
            }
            if (toUpsert.isNotEmpty()) {
                dao.insertPassages(toUpsert)
            }
            bookLibraryRepository.syncCorpusBooksIfNeeded()
            isCorpusSynced = true
        }
    }

    suspend fun checkAllConnections(): List<ConnectorStatus> = withContext(Dispatchers.IO) {
        ensureCorpusSynced()
        val servers = dao.getMcpServers().map { it.toDomain() }
        val importedCount = dao.getImportedBooks().size
        servers.map { srv ->
            val count = if (srv.source == LibrarySource.USER_BOOKS) {
                importedCount
            } else {
                dao.countBySource(srv.source.id)
            }
            ConnectorStatus(
                source = srv.source,
                isConnected = srv.isEnabled && srv.connectionState != McpConnectionState.DISCONNECTED,
                indexedCount = count,
                modeLabel = srv.connectionState.urduLabel
            )
        }
    }

    suspend fun checkLiveApiConnections(): List<ConnectorStatus> = withContext(Dispatchers.IO) {
        ensureCorpusSynced()
        coroutineScope {
            val liveJobs = listOf(
                async { shamelaConnector.checkHealth() },
                async { turathConnector.checkHealth() },
                async { alJamiConnector.checkHealth() }
            )
            val liveMap = liveJobs.awaitAll().associateBy { it.source }
            val base = checkAllConnections()
            base.map { status ->
                liveMap[status.source] ?: status
            }
        }
    }

    suspend fun getAvailableAuthors(): List<String> = withContext(Dispatchers.IO) {
        ensureCorpusSynced()
        dao.getAllPassages().map { it.author }.distinct().sorted()
    }

    suspend fun testMcpServer(server: McpServerConfig): McpServerConfig {
        ensureCorpusSynced()
        return mcpToolExecutor.testServerConnection(server)
    }

    suspend fun saveMcpServer(server: McpServerConfig) = withContext(Dispatchers.IO) {
        ensureCorpusSynced()
        val updatedState = when {
            !server.isEnabled -> McpConnectionState.DISABLED
            server.endpointUrl.isBlank() -> McpConnectionState.LOCAL_INDEX
            else -> server.connectionState
        }
        val toSave = server.copy(connectionState = updatedState)
        dao.upsertMcpServer(McpServerEntity.fromDomain(toSave))
    }

    suspend fun deleteCustomMcpServer(serverId: String) = withContext(Dispatchers.IO) {
        dao.deleteCustomMcpServer(serverId)
    }

    suspend fun importAlJamiFromUri(uri: Uri): Result<Int> {
        ensureCorpusSynced()
        return alJamiImporter.importFromUri(uri).also {
            bookLibraryRepository.syncCorpusBooksIfNeeded()
        }
    }

    suspend fun importAlJamiRawText(
        rawContent: String,
        bookTitle: String,
        author: String,
        category: BookCategory
    ): Result<Int> {
        ensureCorpusSynced()
        return alJamiImporter.importRawContent(rawContent, bookTitle, author, category).also {
            bookLibraryRepository.syncCorpusBooksIfNeeded()
        }
    }

    suspend fun importBookDocument(uri: Uri): Result<LibraryBookItem> {
        ensureCorpusSynced()
        return bookLibraryRepository.importDocument(uri)
    }

    suspend fun deleteImportedBook(book: LibraryBookItem) {
        bookLibraryRepository.deleteImportedBook(book)
    }

    suspend fun setBookSelected(bookId: String, isSelected: Boolean) {
        bookLibraryRepository.setBookSelected(bookId, isSelected)
    }

    suspend fun setAllBooksSelected(isSelected: Boolean) {
        bookLibraryRepository.setAllBooksSelected(isSelected)
    }

    suspend fun renameBook(bookId: String, newTitle: String) {
        bookLibraryRepository.renameBook(bookId, newTitle)
    }

    suspend fun addPastedTextSource(
        title: String,
        content: String,
        author: String = "پیسٹ شدہ متن",
        category: BookCategory = BookCategory.FIQH
    ): Result<LibraryBookItem> {
        ensureCorpusSynced()
        return bookLibraryRepository.createTextSource(title, content, BookFormat.PASTE, author, category)
    }

    suspend fun addWebsiteUrlSource(
        url: String,
        customTitle: String = "",
        category: BookCategory = BookCategory.FIQH
    ): Result<LibraryBookItem> {
        ensureCorpusSynced()
        return bookLibraryRepository.addWebsiteUrlSource(url, customTitle, category)
    }

    suspend fun convertNoteToSource(note: NotebookNote): Result<LibraryBookItem> {
        ensureCorpusSynced()
        return bookLibraryRepository.createTextSource(
            title = note.title,
            contentText = note.contentMarkdown,
            format = BookFormat.NOTE,
            author = "نوٹ بک سورس",
            category = BookCategory.FIQH
        )
    }

    suspend fun saveNote(note: NotebookNote) = withContext(Dispatchers.IO) {
        dao.upsertNote(NotebookNoteEntity.fromDomain(note.copy(updatedAtMillis = System.currentTimeMillis())))
    }

    suspend fun deleteNote(noteId: String) = withContext(Dispatchers.IO) {
        dao.deleteNote(noteId)
    }

    suspend fun saveStudioArtifact(artifact: StudioArtifact) = withContext(Dispatchers.IO) {
        dao.upsertStudioArtifact(StudioArtifactEntity.fromDomain(artifact.copy(updatedAtMillis = System.currentTimeMillis())))
    }

    suspend fun deleteStudioArtifact(artifactId: String) = withContext(Dispatchers.IO) {
        dao.deleteStudioArtifact(artifactId)
    }

    suspend fun generateStudioArtifact(
        type: StudioArtifactType,
        topicHint: String
    ): Result<StudioArtifact> = withContext(Dispatchers.IO) {
        ensureCorpusSynced()
        val selectedBooks = dao.getSelectedBooks()
        if (selectedBooks.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("براہِ کرم پہلے \"سورسز\" میں کم از کم ایک سورس منتخب کریں۔")
            )
        }
        val selectedTitles = selectedBooks.map { it.title }.toSet()
        val selectedIds = selectedBooks.map { it.id }

        val passages = dao.getAllPassages()
            .filter { it.bookTitle in selectedTitles }
            .map { it.toDomain() }
            .toMutableList()

        // Also include excerpts from selected imported PDF/EPUB/TXT/PASTE/NOTE books
        val pageSamples = dao.getPagesForBooks(selectedIds.take(12), limit = 16)
        val bookById = selectedBooks.associateBy { it.id }
        pageSamples.forEach { pg ->
            val meta = bookById[pg.bookId] ?: return@forEach
            if (passages.none { it.bookTitle == meta.title && it.arabicSnippet.take(40) == pg.arabicText.take(40) }) {
                passages.add(
                    LibraryPassage(
                        id = "sel_${pg.id}",
                        source = LibrarySource.fromId(meta.sourceId),
                        category = BookCategory.fromId(meta.categoryId),
                        schoolOfThought = meta.schoolOfThought,
                        bookTitle = meta.title,
                        author = meta.author,
                        volumeAndPage = pg.volumeAndPage,
                        arabicSnippet = pg.arabicText.take(500),
                        urduTranslation = pg.urduText.ifBlank { pg.arabicText.take(400) },
                        keywords = emptyList(),
                        sourceUrl = meta.sourceUrl
                    )
                )
            }
        }

        val generated = studioGenRepo.generateStudioArtifact(
            type = type,
            topicHint = topicHint,
            selectedPassages = passages.take(14),
            selectedSourceNames = selectedBooks.map { it.title }
        )
        generated.onSuccess { artifact ->
            dao.upsertStudioArtifact(StudioArtifactEntity.fromDomain(artifact))
        }
        generated
    }

    suspend fun resolveBookForReader(
        book: LibraryBookItem,
        forceRefresh: Boolean = false
    ): LibraryBookItem = bookLibraryRepository.resolveFullCorpusBookIfNeeded(book, forceRefresh)

    suspend fun upgradeCorpusBookLinksInBackground() {
        bookLibraryRepository.upgradeCorpusBookLinksInBackground()
    }

    suspend fun resolveDirectBookUrl(book: LibraryBookItem): String =
        bookLibraryRepository.resolveDirectBookUrlForBook(book)

    suspend fun prepareCatalogHitForReader(hit: CatalogSearchHit): Pair<LibraryBookItem, Int> =
        bookLibraryRepository.prepareCatalogHitForReader(hit)

    suspend fun getBookPage(bookId: String, pageNumber: Int): BookPageContent? =
        bookLibraryRepository.getBookPage(bookId, pageNumber)

    suspend fun renderPdfPageBitmap(
        localFilePath: String,
        pageNumber: Int,
        targetWidthPx: Int
    ): Result<Bitmap> = bookLibraryRepository.renderPdfPageBitmap(localFilePath, pageNumber, targetWidthPx)

    suspend fun findBookAndPageForPassage(passage: LibraryPassage): Pair<LibraryBookItem, Int> {
        ensureCorpusSynced()
        return bookLibraryRepository.preparePassageForReader(passage)
    }

    suspend fun searchOnlineLibraryCatalog(query: String): List<CatalogSearchHit> =
        withContext(Dispatchers.IO) {
            ensureCorpusSynced()
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext emptyList()
            val encoded = URLEncoder.encode(trimmed, "UTF-8")

            coroutineScope {
                val alJamiDeferred = async { alJamiConnector.searchLiveVerifiedLinks(trimmed) }
                val shamelaDeferred = async { shamelaConnector.searchLiveVerifiedLinks(trimmed) }
                val turathDeferred = async { turathConnector.searchLiveCatalogHits(trimmed) }

                val hits = mutableListOf<CatalogSearchHit>()

                // Local verified Al-Jami', Shamela, Turath & Aqidah books matching query
                val qLower = trimmed.lowercase()
                dao.getAllPassages()
                    .asSequence()
                    .filter { p ->
                        !p.sourceUrl.isNullOrBlank() && (
                            p.bookTitle.lowercase().contains(qLower) ||
                                p.author.lowercase().contains(qLower) ||
                                p.keywordsJoined.lowercase().contains(qLower) ||
                                p.arabicSnippet.lowercase().contains(qLower)
                            )
                    }
                    .distinctBy { it.bookTitle }
                    .take(5)
                    .forEach { entity ->
                        val src = LibrarySource.fromId(entity.sourceId)
                        val bookItem = bookLibraryRepository.findBookByTitle(entity.bookTitle)
                        hits.add(
                            CatalogSearchHit(
                                id = "local_url_${entity.id}",
                                title = entity.bookTitle,
                                subtitle = "${entity.author} • ${src.urduName}",
                                source = src,
                                webUrl = BookLinkSanitizer.buildDirectBookQueryUrl(src, entity.bookTitle, entity.sourceUrl),
                                localBook = bookItem
                            )
                        )
                    }

                // Live Shamela search hits (#1 priority)
                shamelaDeferred.await().forEachIndexed { idx, (bookTitle, url) ->
                    hits.add(
                        CatalogSearchHit(
                            id = "shamela_live_$idx",
                            title = bookTitle,
                            subtitle = "مکتبہ شاملہ (shamela.ws) — براہِ راست کتاب",
                            source = LibrarySource.SHAMELA,
                            webUrl = url
                        )
                    )
                }

                // Live Turath API search hits (#2 priority)
                hits.addAll(turathDeferred.await())

                // Live Al-Jami' search hits (#3 priority)
                alJamiDeferred.await().forEachIndexed { idx, (articleTitle, url) ->
                    hits.add(
                        CatalogSearchHit(
                            id = "aljami_live_$idx",
                            title = articleTitle,
                            subtitle = "الجامع الکبیر (aljam3.com) — براہِ راست صفحہ",
                            source = LibrarySource.AL_JAMI,
                            webUrl = url
                        )
                    )
                }

                // Guaranteed direct library search portal links in priority order: Shamela -> Turath -> Al-Jami'
                hits.add(
                    CatalogSearchHit(
                        id = "portal_shamela",
                        title = "«$trimmed» کو مکتبہ شاملہ (shamela.ws) میں کھولیں",
                        subtitle = "المکتبہ الشاملہ سرچ رزلٹس",
                        source = LibrarySource.SHAMELA,
                        webUrl = "https://shamela.ws/search?term=$encoded"
                    )
                )
                hits.add(
                    CatalogSearchHit(
                        id = "portal_turath",
                        title = "«$trimmed» کو التراث (turath.io) میں کھولیں",
                        subtitle = "مکتبہ التراث براہِ راست تلاش",
                        source = LibrarySource.TURATH,
                        webUrl = "https://app.turath.io/?q=$encoded"
                    )
                )
                hits.add(
                    CatalogSearchHit(
                        id = "portal_aljami",
                        title = "«$trimmed» کو الجامع الکبیر (aljam3.com) پر تلاش کریں",
                        subtitle = "الجامع الکبیر براہِ راست لائبریری پورٹل",
                        source = LibrarySource.AL_JAMI,
                        webUrl = "https://aljam3.com/?s=$encoded"
                    )
                )

                hits.distinctBy { it.webUrl }
            }
        }

    suspend fun executeResearchQuery(
        query: String,
        filters: SearchFilters,
        agentMode: com.example.data.model.ResearchAgentMode = com.example.data.model.ResearchAgentMode.DEEP_TAHQIQ,
        conversationHistory: List<com.example.data.model.ConversationMemoryTurn> = emptyList(),
        onStageUpdate: (String) -> Unit = {}
    ): ResearchResult {
        ensureCorpusSynced()

        val synthesis = aiRepository.synthesizeWithMcpTools(
            query = query,
            filters = filters,
            mcpToolExecutor = mcpToolExecutor,
            agentMode = agentMode,
            conversationHistory = conversationHistory,
            onStageUpdate = onStageUpdate
        )

        val checkedSources = if (filters.selectedSources.isEmpty()) {
            listOf(
                LibrarySource.SHAMELA,
                LibrarySource.TURATH,
                LibrarySource.AL_JAMI,
                LibrarySource.AQIDAH_KALAM,
                LibrarySource.ARCHIVES
            )
        } else {
            filters.selectedSources.toList()
        }

        if (!synthesis.isFound || (synthesis.claims.isEmpty() && synthesis.unifiedAnswerUrdu.isNullOrBlank())) {
            val notFound = ResearchResult(
                query = query,
                isFound = false,
                refusalMessage = STRICT_REFUSAL_URDU,
                agentMode = agentMode,
                checkedSources = checkedSources,
                invokedMcpTools = synthesis.invokedMcpTools,
                modelUsed = synthesis.modelUsed
            )
            dao.insertHistory(
                ResearchHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    queryText = query,
                    isFound = false,
                    citationCount = 0,
                    topBookTitle = "حوالہ نہیں ملا",
                    timestampMillis = notFound.timestampMillis
                )
            )
            return notFound
        }

        // Safely enrich Shamela/Turath/Al-Jami URLs in parallel with session caching & tight timeout
        val enrichedClaims = coroutineScope {
            synthesis.claims.map { claim ->
                async(Dispatchers.IO) {
                    val p = claim.passage
                    val rawUrl = p.sourceUrl
                    val finalUrl = if (BookLinkSanitizer.hasSpecificBookOrArticlePath(rawUrl)) {
                        rawUrl!!
                    } else {
                        val cacheKey = "${p.source.id}:${p.bookTitle}"
                        val cached = verifiedBookLinkCache[cacheKey]
                        val resolved = cached ?: kotlinx.coroutines.withTimeoutOrNull(2000L) {
                            when (p.source) {
                                LibrarySource.SHAMELA -> {
                                    shamelaConnector.searchLiveVerifiedLinks(p.bookTitle)
                                        .firstOrNull { (title, url) ->
                                            BookLinkSanitizer.hasSpecificBookOrArticlePath(url) &&
                                                (title.contains(p.bookTitle.take(8)) || p.bookTitle.contains(title.take(8)))
                                        }?.second
                                        ?: turathConnector.findBookByTitle(p.bookTitle)?.directBookUrl
                                }
                                LibrarySource.TURATH -> {
                                    turathConnector.findBookByTitle(p.bookTitle)?.directBookUrl
                                        ?: shamelaConnector.searchLiveVerifiedLinks(p.bookTitle)
                                            .firstOrNull { BookLinkSanitizer.hasSpecificBookOrArticlePath(it.second) }?.second
                                }
                                LibrarySource.AL_JAMI -> {
                                    alJamiConnector.searchLiveVerifiedLinks(p.bookTitle)
                                        .firstOrNull { BookLinkSanitizer.hasSpecificBookOrArticlePath(it.second) }?.second
                                        ?: shamelaConnector.searchLiveVerifiedLinks(p.bookTitle)
                                            .firstOrNull { BookLinkSanitizer.hasSpecificBookOrArticlePath(it.second) }?.second
                                        ?: turathConnector.findBookByTitle(p.bookTitle)?.directBookUrl
                                }
                                else -> {
                                    turathConnector.findBookByTitle(p.bookTitle)?.directBookUrl
                                        ?: shamelaConnector.searchLiveVerifiedLinks(p.bookTitle)
                                            .firstOrNull { BookLinkSanitizer.hasSpecificBookOrArticlePath(it.second) }?.second
                                }
                            }
                        }?.also { foundUrl ->
                            if (BookLinkSanitizer.hasSpecificBookOrArticlePath(foundUrl)) {
                                verifiedBookLinkCache[cacheKey] = foundUrl
                            }
                        }
                        resolved ?: BookLinkSanitizer.buildDirectBookQueryUrl(p.source, p.bookTitle, rawUrl)
                    }
                    if (finalUrl != p.sourceUrl) {
                        claim.copy(passage = p.copy(sourceUrl = finalUrl))
                    } else {
                        claim
                    }
                }
            }.awaitAll()
        }

        val allPassages = enrichedClaims.map { it.passage }
        val groupedByBook = allPassages.groupBy { it.bookTitle }
        val groupedBySchool = allPassages.groupBy { it.schoolOfThought }
        val effectiveSources = buildList {
            addAll(checkedSources)
            if (synthesis.groundingWebLinks.isNotEmpty() && LibrarySource.GOOGLE_GROUNDING !in checkedSources) {
                add(LibrarySource.GOOGLE_GROUNDING)
            }
        }

        val result = ResearchResult(
            query = query,
            isFound = true,
            refusalMessage = null,
            unifiedAnswerUrdu = synthesis.unifiedAnswerUrdu,
            verdictBadgeUrdu = synthesis.verdictBadgeUrdu,
            questionAnalysisUrdu = synthesis.questionAnalysisUrdu,
            searchKeywordsUsed = synthesis.searchKeywordsUsed,
            followUpQuestions = synthesis.followUpQuestions,
            agentMode = synthesis.agentMode,
            claims = enrichedClaims,
            groupedByBook = groupedByBook,
            groupedBySchool = groupedBySchool,
            checkedSources = effectiveSources,
            invokedMcpTools = synthesis.invokedMcpTools,
            webSearchQueries = synthesis.webSearchQueries,
            groundingWebLinks = synthesis.groundingWebLinks,
            modelUsed = synthesis.modelUsed
        )

        dao.insertHistory(
            ResearchHistoryEntity(
                id = UUID.randomUUID().toString(),
                queryText = query,
                isFound = true,
                citationCount = enrichedClaims.size + synthesis.groundingWebLinks.size,
                topBookTitle = enrichedClaims.firstOrNull()?.passage?.bookTitle
                    ?: synthesis.groundingWebLinks.firstOrNull()?.title
                    ?: "تحقیقی و استدلالی تجزیہ",
                timestampMillis = result.timestampMillis
            )
        )
        return result
    }

    suspend fun clearCacheAndDownloads(): Long = withContext(Dispatchers.IO) {
        var bytesFreed = 0L
        val dirs = listOfNotNull(
            context.cacheDir,
            File(context.filesDir, "audio_exports").takeIf { it.exists() },
            File(context.filesDir, "video_exports").takeIf { it.exists() }
        )
        dirs.forEach { dir ->
            dir.walkBottomUp().forEach { file ->
                if (file.isFile && file != dir) {
                    bytesFreed += file.length()
                    file.delete()
                }
            }
        }
        bytesFreed
    }

    suspend fun deleteHistoryItem(id: String) {
        dao.deleteHistory(id)
    }
}
