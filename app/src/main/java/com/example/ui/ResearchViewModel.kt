package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.ai.FirebaseSafetyHelper
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.local.ResearchHistoryEntity
import com.example.data.mcp.McpServerConfig
import com.example.data.model.BookCategory
import com.example.data.model.BookFormat
import com.example.data.model.CatalogSearchHit
import com.example.data.model.CitationClaim
import com.example.data.model.ConnectorStatus
import com.example.data.model.ConversationMemoryTurn
import com.example.data.model.LibraryBookItem
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.NotebookNote
import com.example.data.model.ResearchAgentMode
import com.example.data.model.ResearchConversationItem
import com.example.data.model.ResearchResult
import com.example.data.model.SamplePrompt
import com.example.data.model.SearchFilters
import com.example.data.model.StudioArtifact
import com.example.data.model.StudioArtifactType
import com.example.data.model.StudioInfographicData
import com.example.data.repository.ResearchRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.FontStyleOption
import com.example.data.settings.SettingsRepository
import com.example.data.settings.ThemeMode
import com.example.data.update.AppUpdateManager
import com.example.data.update.GithubReleaseInfo
import com.example.data.update.InstallLaunchResult
import com.example.data.update.UpdateCheckResult
import com.google.firebase.ai.type.UnknownException
import com.example.studio.AudioNarrationManager
import com.example.studio.AudioStudioState
import com.example.studio.InfographicExporter
import com.example.studio.VideoAspectFormat
import com.example.studio.VideoLectureGenerator
import com.example.studio.VideoSlideScene
import com.example.ui.components.BookReaderUiState
import com.example.ui.components.UpdateDialogState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class WorkspaceTab(val titleUrdu: String) {
    RESEARCH("تحقیق"),
    SOURCES("سورسز"),
    STUDIO("اسٹوڈیو"),
    HISTORY("تاریخ"),
    SETTINGS("سیٹنگز")
}

sealed interface ResearchUiState {
    data object Idle : ResearchUiState
    data class Fetching(val query: String, val statusMessage: String) : ResearchUiState
    data class ResultReady(val result: ResearchResult) : ResearchUiState
    data class Error(val message: String) : ResearchUiState
}

data class VideoStudioState(
    val isOpen: Boolean = false,
    val format: VideoAspectFormat = VideoAspectFormat.YOUTUBE_16_9,
    val scenes: List<VideoSlideScene> = emptyList(),
    val currentSceneIndex: Int = 0,
    val isPreviewPlaying: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val exportedUri: Uri? = null,
    val exportMessage: String? = null
)

class ResearchViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ResearchRepository(application)
    private val settingsRepository = SettingsRepository(application)
    private val updateManager = AppUpdateManager(application)

    val audioManager = AudioNarrationManager(application, repository.aiRepository, viewModelScope)
    val videoGenerator = VideoLectureGenerator(application)
    val infographicExporter = InfographicExporter(application)

    val isFirebaseReady: Boolean = FirebaseSafetyHelper.isFirebaseAvailable(application)

    private val _activeTab = MutableStateFlow(WorkspaceTab.RESEARCH)
    val activeTab: StateFlow<WorkspaceTab> = _activeTab.asStateFlow()

    private val _queryInput = MutableStateFlow("")
    val queryInput: StateFlow<String> = _queryInput.asStateFlow()

    private val _followUpInput = MutableStateFlow("")
    val followUpInput: StateFlow<String> = _followUpInput.asStateFlow()

    private val _agentMode = MutableStateFlow(ResearchAgentMode.DEEP_TAHQIQ)
    val agentMode: StateFlow<ResearchAgentMode> = _agentMode.asStateFlow()

    private val _conversationThread = MutableStateFlow<List<ResearchConversationItem>>(emptyList())
    val conversationThread: StateFlow<List<ResearchConversationItem>> = _conversationThread.asStateFlow()

    private val _filters = MutableStateFlow(SearchFilters())
    val filters: StateFlow<SearchFilters> = _filters.asStateFlow()

    private val _uiState = MutableStateFlow<ResearchUiState>(ResearchUiState.Idle)
    val uiState: StateFlow<ResearchUiState> = _uiState.asStateFlow()

    private val _connectorStatuses = MutableStateFlow<List<ConnectorStatus>>(emptyList())
    val connectorStatuses: StateFlow<List<ConnectorStatus>> = _connectorStatuses.asStateFlow()

    private val _availableAuthors = MutableStateFlow<List<String>>(emptyList())
    val availableAuthors: StateFlow<List<String>> = _availableAuthors.asStateFlow()

    private val _selectedCitation = MutableStateFlow<CitationClaim?>(null)
    val selectedCitation: StateFlow<CitationClaim?> = _selectedCitation.asStateFlow()

    private val _selectedLibraryPassage = MutableStateFlow<LibraryPassage?>(null)
    val selectedLibraryPassage: StateFlow<LibraryPassage?> = _selectedLibraryPassage.asStateFlow()

    private val _showAudioStudio = MutableStateFlow(false)
    val showAudioStudio: StateFlow<Boolean> = _showAudioStudio.asStateFlow()

    val audioStudioState: StateFlow<AudioStudioState> = audioManager.state

    private val _videoStudioState = MutableStateFlow(VideoStudioState())
    val videoStudioState: StateFlow<VideoStudioState> = _videoStudioState.asStateFlow()

    private val _testingMcpServerId = MutableStateFlow<String?>(null)
    val testingMcpServerId: StateFlow<String?> = _testingMcpServerId.asStateFlow()

    private val _mcpUploadStatus = MutableStateFlow<String?>(null)
    val mcpUploadStatus: StateFlow<String?> = _mcpUploadStatus.asStateFlow()

    private val _libraryImportStatus = MutableStateFlow<String?>(null)
    val libraryImportStatus: StateFlow<String?> = _libraryImportStatus.asStateFlow()

    private val _isImportingBook = MutableStateFlow(false)
    val isImportingBook: StateFlow<Boolean> = _isImportingBook.asStateFlow()

    private val _catalogSearchHits = MutableStateFlow<List<CatalogSearchHit>>(emptyList())
    val catalogSearchHits: StateFlow<List<CatalogSearchHit>> = _catalogSearchHits.asStateFlow()

    private val _isSearchingCatalog = MutableStateFlow(false)
    val isSearchingCatalog: StateFlow<Boolean> = _isSearchingCatalog.asStateFlow()

    private val _cacheStatusMessage = MutableStateFlow<String?>(null)
    val cacheStatusMessage: StateFlow<String?> = _cacheStatusMessage.asStateFlow()

    private val _isRefreshingApis = MutableStateFlow(false)
    val isRefreshingApis: StateFlow<Boolean> = _isRefreshingApis.asStateFlow()

    private val _bookReaderState = MutableStateFlow(BookReaderUiState())
    val bookReaderState: StateFlow<BookReaderUiState> = _bookReaderState.asStateFlow()

    private val _updateDialogState = MutableStateFlow(UpdateDialogState())
    val updateDialogState: StateFlow<UpdateDialogState> = _updateDialogState.asStateFlow()

    private val _generatingStudioType = MutableStateFlow<StudioArtifactType?>(null)
    val generatingStudioType: StateFlow<StudioArtifactType?> = _generatingStudioType.asStateFlow()

    private val _studioMessage = MutableStateFlow<String?>(null)
    val studioMessage: StateFlow<String?> = _studioMessage.asStateFlow()

    private val _activeNoteEditor = MutableStateFlow<NotebookNote?>(null)
    val activeNoteEditor: StateFlow<NotebookNote?> = _activeNoteEditor.asStateFlow()

    private val _activeStudioArtifact = MutableStateFlow<StudioArtifact?>(null)
    val activeStudioArtifact: StateFlow<StudioArtifact?> = _activeStudioArtifact.asStateFlow()

    private val _showMcpManagerOverlay = MutableStateFlow(false)
    val showMcpManagerOverlay: StateFlow<Boolean> = _showMcpManagerOverlay.asStateFlow()

    private val _isExportingInfographic = MutableStateFlow(false)
    val isExportingInfographic: StateFlow<Boolean> = _isExportingInfographic.asStateFlow()

    val samplePrompts: List<SamplePrompt> = repository.samplePrompts

    val appSettings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val allLibraryPassages: StateFlow<List<LibraryPassage>> = repository.allPassagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBooks: StateFlow<List<LibraryBookItem>> = repository.allBooksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<NotebookNote>> = repository.notesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val studioArtifacts: StateFlow<List<StudioArtifact>> = repository.studioArtifactsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val researchHistory: StateFlow<List<ResearchHistoryEntity>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mcpServers: StateFlow<List<McpServerConfig>> = repository.mcpServersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        initializeConnectors()
        checkForUpdatesSilently()
    }

    private fun initializeConnectors() {
        viewModelScope.launch {
            repository.ensureCorpusSynced()
            refreshStatuses()
            launch {
                runCatching {
                    _connectorStatuses.value = repository.checkLiveApiConnections()
                }
            }
            launch {
                runCatching {
                    repository.upgradeCorpusBookLinksInBackground()
                }
            }
        }
    }

    private fun checkForUpdatesSilently() {
        viewModelScope.launch {
            runCatching {
                val res = updateManager.checkForUpdate(
                    repoSlug = BuildConfig.GITHUB_REPO_SLUG,
                    lastInstalledPublishedAt = appSettings.value.lastInstalledReleasePublishedAt
                )
                if (res is UpdateCheckResult.UpdateAvailable && !_updateDialogState.value.isVisible) {
                    _updateDialogState.value = UpdateDialogState(
                        isVisible = true,
                        isChecking = false,
                        availableRelease = res.release
                    )
                }
            }
        }
    }

    private suspend fun refreshStatuses() {
        _connectorStatuses.value = repository.checkAllConnections()
        _availableAuthors.value = repository.getAvailableAuthors()
    }

    fun refreshLiveConnections() {
        viewModelScope.launch {
            _isRefreshingApis.value = true
            runCatching {
                _connectorStatuses.value = repository.checkLiveApiConnections()
                _availableAuthors.value = repository.getAvailableAuthors()
            }
            _isRefreshingApis.value = false
        }
    }

    fun selectTab(tab: WorkspaceTab) {
        _activeTab.value = tab
    }

    fun updateQuery(newQuery: String) {
        _queryInput.value = newQuery
    }

    fun updateFollowUpInput(newQuery: String) {
        _followUpInput.value = newQuery
    }

    fun selectAgentMode(mode: ResearchAgentMode) {
        _agentMode.value = mode
    }

    fun toggleSourceFilter(source: LibrarySource) {
        val current = _filters.value.selectedSources.toMutableSet()
        if (source in current) current.remove(source) else current.add(source)
        _filters.value = _filters.value.copy(selectedSources = current)
    }

    fun selectCategoryFilter(category: BookCategory?) {
        _filters.value = _filters.value.copy(
            selectedCategory = if (_filters.value.selectedCategory == category) null else category
        )
    }

    fun selectAuthorFilter(author: String?) {
        _filters.value = _filters.value.copy(
            selectedAuthor = if (_filters.value.selectedAuthor == author) null else author
        )
    }

    fun clearFilters() {
        _filters.value = SearchFilters()
    }

    fun runSamplePrompt(prompt: SamplePrompt) {
        _queryInput.value = prompt.queryText
        _activeTab.value = WorkspaceTab.RESEARCH
        _conversationThread.value = emptyList()
        submitQuery(prompt.queryText, isFollowUp = false)
    }

    fun runHistoryQuery(queryText: String) {
        _queryInput.value = queryText
        _activeTab.value = WorkspaceTab.RESEARCH
        _conversationThread.value = emptyList()
        submitQuery(queryText, isFollowUp = false)
    }

    fun submitFollowUp(question: String = _followUpInput.value) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        _followUpInput.value = ""
        _queryInput.value = trimmed
        submitQuery(trimmed, isFollowUp = true)
    }

    fun submitQuery(
        customQuery: String = _queryInput.value,
        isFollowUp: Boolean = false
    ) {
        val trimmed = customQuery.trim()
        if (trimmed.isEmpty()) return

        val currentMode = _agentMode.value
        val memoryTurns = if (isFollowUp) {
            _conversationThread.value.takeLast(3).map { item ->
                ConversationMemoryTurn(
                    userQuery = item.userQuery,
                    assistantSummary = item.result.unifiedAnswerUrdu
                        .orEmpty()
                        .take(500)
                )
            }
        } else {
            emptyList()
        }

        if (!isFollowUp) {
            _conversationThread.value = emptyList()
        }

        viewModelScope.launch {
            _uiState.value = ResearchUiState.Fetching(
                query = trimmed,
                statusMessage = when (currentMode) {
                    ResearchAgentMode.FAST -> "فوری علمی تجزیہ جاری ہے…"
                    ResearchAgentMode.COMPARATIVE -> "مذاہبِ فکر و اقوال کا تقابل کیا جا رہا ہے…"
                    ResearchAgentMode.DEEP_TAHQIQ -> "گہرا تفسیری و اصولی استدلال جاری ہے…"
                }
            )
            try {
                val booksSnapshot = allBooks.value
                val selectedBooks = booksSnapshot.filter { it.isSelected }
                val effectiveFilters = if (booksSnapshot.isNotEmpty() && selectedBooks.size < booksSnapshot.size) {
                    _filters.value.copy(
                        restrictToSelectedSources = true,
                        selectedBookTitles = selectedBooks.map { it.title }.toSet()
                    )
                } else {
                    _filters.value
                }
                val result = repository.executeResearchQuery(
                    query = trimmed,
                    filters = effectiveFilters,
                    agentMode = currentMode,
                    conversationHistory = memoryTurns,
                    onStageUpdate = { stageMessage ->
                        if (_uiState.value is ResearchUiState.Fetching) {
                            _uiState.value = ResearchUiState.Fetching(
                                query = trimmed,
                                statusMessage = stageMessage
                            )
                        }
                    }
                )
                if (result.isFound) {
                    val newItem = ResearchConversationItem(
                        id = "${result.timestampMillis}_${_conversationThread.value.size}",
                        userQuery = trimmed,
                        mode = currentMode,
                        result = result
                    )
                    _conversationThread.value = (_conversationThread.value + newItem).takeLast(12)
                }
                _uiState.value = ResearchUiState.ResultReady(result)
            } catch (e: TimeoutCancellationException) {
                Log.e("ResearchViewModel", "Firebase AI research query timed out", e)
                _uiState.value = ResearchUiState.Error(
                    "لائیو AI سے جواب موصول ہونے میں وقت زیادہ لگ گیا، براہِ کرم دوبارہ کوشش کریں یا 'فوری جواب' موڈ منتخب کریں۔"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val causeInfo = e.cause?.let { " | cause=${it.javaClass.simpleName}: ${it.message}" }.orEmpty()
                Log.e("ResearchViewModel", "Research query failed$causeInfo", e)
                val friendlyMessage = when {
                    e is UnknownException ||
                        e.localizedMessage.orEmpty().contains("Something unexpected happened", ignoreCase = true) ->
                        "نیٹ ورک یا لائیو AI سروس سے رابطے میں عارضی رکاوٹ پیش آئی۔ براہِ کرم انٹرنیٹ چیک کریں اور دوبارہ کوشش کریں۔"
                    !e.localizedMessage.isNullOrBlank() -> e.localizedMessage!!
                    else -> "تحقیقی تلاش کے دوران خرابی پیش آئی۔ براہِ کرم دوبارہ کوشش کریں۔"
                }
                _uiState.value = ResearchUiState.Error(friendlyMessage)
            }
        }
    }

    fun searchOnlineCatalog(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _catalogSearchHits.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearchingCatalog.value = true
            runCatching {
                repository.searchOnlineLibraryCatalog(trimmed)
            }.onSuccess { hits ->
                _catalogSearchHits.value = hits
            }.onFailure { err ->
                Log.w("ResearchViewModel", "Online catalog search warning", err)
            }
            _isSearchingCatalog.value = false
        }
    }

    fun clearCatalogSearch() {
        _catalogSearchHits.value = emptyList()
    }

    // Book Reader & Document Import
    fun importBookDocument(uri: Uri) {
        viewModelScope.launch {
            _isImportingBook.value = true
            _libraryImportStatus.value = "دستاویز پسِ منظر میں پڑھی اور تلاش کے قابل (انڈیکس) بنائی جا رہی ہے…"
            val res = repository.importBookDocument(uri)
            res.fold(
                onSuccess = { book ->
                    _libraryImportStatus.value = "«${book.title}» (${book.totalPages} صفحات) کامیابی سے شامل اور سرچ کے قابل ہو گئی!"
                    refreshStatuses()
                },
                onFailure = { err ->
                    _libraryImportStatus.value = "دستاویز شامل کرنے میں خرابی: ${err.localizedMessage ?: "نامعلوم خرابی"}"
                }
            )
            _isImportingBook.value = false
        }
    }

    fun deleteBook(book: LibraryBookItem) {
        viewModelScope.launch {
            repository.deleteImportedBook(book)
            if (_bookReaderState.value.book?.id == book.id) {
                closeBookReader()
            }
            refreshStatuses()
        }
    }

    fun openBookInRespectiveLibrary(
        book: LibraryBookItem,
        onUrlResolved: (String) -> Unit
    ) {
        val currentUrl = book.sourceUrl?.trim()
        if (BookLinkSanitizer.hasSpecificBookOrArticlePath(currentUrl)) {
            onUrlResolved(currentUrl!!)
            return
        }
        viewModelScope.launch {
            val resolvedUrl = runCatching {
                repository.resolveDirectBookUrl(book)
            }.getOrElse {
                BookLinkSanitizer.buildDirectBookQueryUrl(book.source, book.title, currentUrl)
            }
            onUrlResolved(resolvedUrl)
        }
    }

    fun openBookReader(book: LibraryBookItem, initialPage: Int = 1) {
        val safePage = initialPage.coerceIn(1, book.totalPages.coerceAtLeast(1))
        _bookReaderState.value = BookReaderUiState(
            isOpen = true,
            book = book,
            currentPage = safePage,
            isLoadingPage = true,
            isResolvingFullBook = book.format == BookFormat.CORPUS && book.totalPages <= 3
        )
        viewModelScope.launch {
            val activeBook = if (book.format == BookFormat.CORPUS) {
                repository.resolveBookForReader(book)
            } else {
                book
            }
            val clampedPage = safePage.coerceIn(1, activeBook.totalPages.coerceAtLeast(1))
            _bookReaderState.value = _bookReaderState.value.copy(
                book = activeBook,
                currentPage = clampedPage,
                isResolvingFullBook = false
            )
            loadBookPageInternal(activeBook, clampedPage)
        }
    }

    fun retryFullBookResolution() {
        val current = _bookReaderState.value
        val book = current.book ?: return
        _bookReaderState.value = current.copy(
            isLoadingPage = true,
            isResolvingFullBook = true,
            errorMessage = null
        )
        viewModelScope.launch {
            val resolved = repository.resolveBookForReader(book, forceRefresh = true)
            val clamped = current.currentPage.coerceIn(1, resolved.totalPages.coerceAtLeast(1))
            _bookReaderState.value = _bookReaderState.value.copy(
                book = resolved,
                currentPage = clamped,
                isResolvingFullBook = false
            )
            loadBookPageInternal(resolved, clamped)
        }
    }

    fun openCatalogHitInReader(hit: CatalogSearchHit) {
        _bookReaderState.value = BookReaderUiState(
            isOpen = true,
            book = LibraryBookItem(
                id = "loading_${hit.id}",
                title = hit.title,
                author = hit.source.urduName,
                source = hit.source,
                category = BookCategory.HADITH,
                schoolOfThought = hit.source.urduName,
                totalPages = 1,
                format = BookFormat.CORPUS,
                sourceUrl = hit.webUrl
            ),
            currentPage = 1,
            isLoadingPage = true,
            isResolvingFullBook = true
        )
        viewModelScope.launch {
            val (book, page) = repository.prepareCatalogHitForReader(hit)
            _bookReaderState.value = _bookReaderState.value.copy(
                book = book,
                currentPage = page,
                isResolvingFullBook = false
            )
            loadBookPageInternal(book, page)
        }
    }

    fun openCitationInReader(passage: LibraryPassage) {
        _selectedCitation.value = null
        _selectedLibraryPassage.value = null
        val initialTargetPage = BookLinkSanitizer.extractPageNumberFromUrl(passage.sourceUrl)
            ?: BookLinkSanitizer.extractSingleVolumePageNumber(passage.volumeAndPage)
            ?: 1
        val cleanUrl = BookLinkSanitizer.buildDirectBookQueryUrl(
            source = passage.source,
            bookTitle = passage.bookTitle,
            fallbackUrl = passage.sourceUrl
        )
        _bookReaderState.value = BookReaderUiState(
            isOpen = true,
            book = LibraryBookItem(
                id = "resolving_${passage.id}",
                title = passage.bookTitle,
                author = passage.author,
                source = passage.source,
                category = passage.category,
                schoolOfThought = passage.schoolOfThought,
                totalPages = maxOf(initialTargetPage, 1),
                format = BookFormat.CORPUS,
                sourceUrl = cleanUrl
            ),
            currentPage = initialTargetPage,
            isLoadingPage = true,
            isResolvingFullBook = true
        )
        viewModelScope.launch {
            try {
                val (book, targetPage) = repository.findBookAndPageForPassage(passage)
                _bookReaderState.value = _bookReaderState.value.copy(
                    book = book,
                    currentPage = targetPage,
                    isResolvingFullBook = false
                )
                loadBookPageInternal(book, targetPage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bookReaderState.value = _bookReaderState.value.copy(
                    isLoadingPage = false,
                    isResolvingFullBook = false,
                    errorMessage = e.localizedMessage ?: "کتاب کا مطلوبہ صفحہ لوڈ نہیں ہو سکا"
                )
            }
        }
    }

    fun nextBookPage() {
        val current = _bookReaderState.value
        val book = current.book ?: return
        if (current.currentPage < book.totalPages) {
            val target = current.currentPage + 1
            _bookReaderState.value = current.copy(currentPage = target, isLoadingPage = true, errorMessage = null)
            loadBookPage(book, target)
        }
    }

    fun previousBookPage() {
        val current = _bookReaderState.value
        val book = current.book ?: return
        if (current.currentPage > 1) {
            val target = current.currentPage - 1
            _bookReaderState.value = current.copy(currentPage = target, isLoadingPage = true, errorMessage = null)
            loadBookPage(book, target)
        }
    }

    fun jumpToBookPage(pageNumber: Int) {
        val current = _bookReaderState.value
        val book = current.book ?: return
        val target = pageNumber.coerceIn(1, book.totalPages.coerceAtLeast(1))
        _bookReaderState.value = current.copy(currentPage = target, isLoadingPage = true, errorMessage = null)
        loadBookPage(book, target)
    }

    fun closeBookReader() {
        _bookReaderState.value = BookReaderUiState()
    }

    private fun loadBookPage(book: LibraryBookItem, pageNumber: Int) {
        viewModelScope.launch {
            loadBookPageInternal(book, pageNumber)
        }
    }

    private suspend fun loadBookPageInternal(book: LibraryBookItem, pageNumber: Int) {
        if (book.format == BookFormat.PDF && !book.localFilePath.isNullOrBlank()) {
            val res = repository.renderPdfPageBitmap(book.localFilePath, pageNumber, targetWidthPx = 1080)
            res.fold(
                onSuccess = { bmp ->
                    _bookReaderState.value = _bookReaderState.value.copy(
                        isLoadingPage = false,
                        pdfBitmap = bmp,
                        pageContent = null,
                        errorMessage = null
                    )
                },
                onFailure = { err ->
                    _bookReaderState.value = _bookReaderState.value.copy(
                        isLoadingPage = false,
                        errorMessage = err.localizedMessage ?: "PDF صفحہ لوڈ نہیں ہو سکا"
                    )
                }
            )
        } else {
            val content = repository.getBookPage(book.id, pageNumber)
            val refreshedBook = if (content != null) {
                book.copy(
                    totalPages = maxOf(book.totalPages, content.totalPages),
                    sourceUrl = book.sourceUrl ?: content.sourceUrl
                )
            } else {
                book
            }
            _bookReaderState.value = _bookReaderState.value.copy(
                book = refreshedBook,
                isLoadingPage = false,
                pageContent = content,
                pdfBitmap = null,
                errorMessage = if (content == null) "صفحہ کا متن لوڈ نہیں ہو سکا — آپ براہِ راست لائبریری میں کتاب کھول سکتے ہیں" else null
            )
        }
    }

    // Settings Actions
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setFontSizeSp(sizeSp: Float) {
        viewModelScope.launch { settingsRepository.setFontSizeSp(sizeSp) }
    }

    fun setFontStyle(style: FontStyleOption) {
        viewModelScope.launch { settingsRepository.setFontStyle(style) }
    }

    fun clearCacheAndDownloads() {
        viewModelScope.launch {
            val freed = repository.clearCacheAndDownloads()
            val kb = freed / 1024f
            _cacheStatusMessage.value = "کیش اور عارضی ڈاؤن لوڈز صاف ہو گئے (${String.format("%.1f KB", kb)} جگہ خالی ہوئی)"
        }
    }

    // Zero-Config In-App GitHub Update Actions
    fun checkForUpdates() {
        viewModelScope.launch {
            _updateDialogState.value = UpdateDialogState(
                isVisible = true,
                isChecking = true
            )
            when (
                val res = updateManager.checkForUpdate(
                    repoSlug = BuildConfig.GITHUB_REPO_SLUG,
                    lastInstalledPublishedAt = appSettings.value.lastInstalledReleasePublishedAt
                )
            ) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateDialogState.value = UpdateDialogState(
                        isVisible = true,
                        isChecking = false,
                        availableRelease = res.release
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateDialogState.value = UpdateDialogState(
                        isVisible = true,
                        isChecking = false,
                        upToDateRelease = res.latest
                    )
                }
                is UpdateCheckResult.Error -> {
                    _updateDialogState.value = UpdateDialogState(
                        isVisible = true,
                        isChecking = false,
                        errorMessage = res.message
                    )
                }
            }
        }
    }

    fun downloadAndInstallUpdate(release: GithubReleaseInfo) {
        val url = release.apkDownloadUrl ?: return
        viewModelScope.launch {
            _updateDialogState.value = _updateDialogState.value.copy(
                isDownloading = true,
                downloadProgress = 0f,
                errorMessage = null,
                statusMessage = null
            )
            val downloadRes = updateManager.downloadApk(url, release.apkFileName) { progress ->
                _updateDialogState.value = _updateDialogState.value.copy(downloadProgress = progress)
            }
            downloadRes.fold(
                onSuccess = { apkFile ->
                    if (release.publishedAt.isNotBlank()) {
                        settingsRepository.setLastInstalledReleasePublishedAt(release.publishedAt)
                    }
                    _updateDialogState.value = _updateDialogState.value.copy(
                        isDownloading = false,
                        downloadProgress = 1f,
                        downloadedApkFile = apkFile,
                        statusMessage = "APK ڈاؤن لوڈ مکمل ہو گئی!"
                    )
                    installDownloadedApk(apkFile)
                },
                onFailure = { err ->
                    _updateDialogState.value = _updateDialogState.value.copy(
                        isDownloading = false,
                        errorMessage = err.localizedMessage ?: "APK ڈاؤن لوڈ ناکام رہی"
                    )
                }
            )
        }
    }

    fun installDownloadedApk(file: File) {
        when (val result = updateManager.installApk(file)) {
            InstallLaunchResult.InstallerOpened -> {
                _updateDialogState.value = _updateDialogState.value.copy(
                    statusMessage = "APK انسٹالر کھول دیا گیا ہے۔"
                )
            }
            InstallLaunchResult.PermissionSettingsOpened -> {
                _updateDialogState.value = _updateDialogState.value.copy(
                    statusMessage = "براہِ کرم سیٹنگز میں اس ایپ سے APK انسٹال کرنے کی اجازت دیں، پھر 'APK انسٹال کریں' دبائیں۔"
                )
            }
            is InstallLaunchResult.Failed -> {
                _updateDialogState.value = _updateDialogState.value.copy(
                    errorMessage = result.message
                )
            }
        }
    }

    fun dismissUpdateDialog() {
        if (!_updateDialogState.value.isDownloading) {
            _updateDialogState.value = UpdateDialogState()
        }
    }

    // MCP Server Management
    fun toggleMcpServer(server: McpServerConfig, enabled: Boolean) {
        viewModelScope.launch {
            repository.saveMcpServer(server.copy(isEnabled = enabled))
            refreshStatuses()
        }
    }

    fun testMcpServer(server: McpServerConfig) {
        viewModelScope.launch {
            _testingMcpServerId.value = server.id
            repository.testMcpServer(server)
            refreshStatuses()
            _testingMcpServerId.value = null
        }
    }

    fun saveMcpServer(server: McpServerConfig) {
        viewModelScope.launch {
            repository.saveMcpServer(server)
            if (server.endpointUrl.isNotBlank()) {
                _testingMcpServerId.value = server.id
                repository.testMcpServer(server)
                _testingMcpServerId.value = null
            }
            refreshStatuses()
        }
    }

    fun deleteCustomMcpServer(serverId: String) {
        viewModelScope.launch {
            repository.deleteCustomMcpServer(serverId)
            refreshStatuses()
        }
    }

    fun importAlJamiFile(uri: Uri) {
        viewModelScope.launch {
            val res = repository.importAlJamiFromUri(uri)
            res.fold(
                onSuccess = { count ->
                    _mcpUploadStatus.value = "الجامع انڈیکس میں $count نئے حوالہ جات شامل ہو گئے!"
                    refreshStatuses()
                },
                onFailure = { err ->
                    _mcpUploadStatus.value = "فائل انڈیکس کرنے میں خرابی: ${err.localizedMessage}"
                }
            )
        }
    }

    fun importAlJamiRawText(
        rawText: String,
        bookTitle: String,
        author: String,
        category: BookCategory
    ) {
        viewModelScope.launch {
            val res = repository.importAlJamiRawText(rawText, bookTitle, author, category)
            res.fold(
                onSuccess = { count ->
                    _mcpUploadStatus.value = "الجامع انڈیکس میں $count نئے اقتباسات شامل ہو گئے!"
                    refreshStatuses()
                },
                onFailure = { err ->
                    _mcpUploadStatus.value = "متن انڈیکس کرنے میں خرابی: ${err.localizedMessage}"
                }
            )
        }
    }

    fun resetToHome() {
        _uiState.value = ResearchUiState.Idle
        _queryInput.value = ""
        _followUpInput.value = ""
        _conversationThread.value = emptyList()
    }

    fun openCitation(claim: CitationClaim) {
        _selectedCitation.value = claim
    }

    fun closeCitation() {
        _selectedCitation.value = null
    }

    fun openLibraryPassage(passage: LibraryPassage) {
        _selectedLibraryPassage.value = passage
    }

    fun closeLibraryPassage() {
        _selectedLibraryPassage.value = null
    }

    fun openAudioStudio(result: ResearchResult) {
        _showAudioStudio.value = true
        audioManager.prepareAndStart(result, autoPlay = true)
    }

    fun closeAudioStudio() {
        audioManager.stop()
        _showAudioStudio.value = false
    }

    fun exportAudio() {
        viewModelScope.launch {
            audioManager.exportAudioFile()
        }
    }

    fun openVideoStudio(result: ResearchResult) {
        val scenes = videoGenerator.buildScenes(result)
        _videoStudioState.value = VideoStudioState(
            isOpen = true,
            format = VideoAspectFormat.YOUTUBE_16_9,
            scenes = scenes,
            currentSceneIndex = 0,
            isPreviewPlaying = true
        )
        audioManager.prepareAndStart(result, autoPlay = true)
    }

    fun closeVideoStudio() {
        audioManager.stop()
        _videoStudioState.value = _videoStudioState.value.copy(
            isOpen = false,
            isPreviewPlaying = false
        )
    }

    fun setVideoFormat(format: VideoAspectFormat) {
        _videoStudioState.value = _videoStudioState.value.copy(
            format = format,
            exportedUri = null,
            exportMessage = null
        )
    }

    fun setVideoSceneIndex(index: Int) {
        val scenes = _videoStudioState.value.scenes
        if (index in scenes.indices) {
            _videoStudioState.value = _videoStudioState.value.copy(currentSceneIndex = index)
        }
    }

    fun toggleVideoPreviewPlayback() {
        val next = !_videoStudioState.value.isPreviewPlaying
        _videoStudioState.value = _videoStudioState.value.copy(isPreviewPlaying = next)
        if (!next) {
            if (audioManager.state.value.isPlaying) {
                audioManager.togglePlayPause()
            }
        } else {
            if (!audioManager.state.value.isPlaying && !audioManager.state.value.isGeneratingAudio) {
                audioManager.togglePlayPause()
            }
        }
    }

    fun exportVideo() {
        val state = _videoStudioState.value
        if (state.isExporting || state.scenes.isEmpty()) return

        viewModelScope.launch {
            _videoStudioState.value = state.copy(
                isExporting = true,
                exportProgress = 0f,
                exportMessage = "MP4 ویڈیو رینڈر کی جا رہی ہے…",
                exportedUri = null
            )
            val result = videoGenerator.exportMp4Video(
                scenes = state.scenes,
                format = state.format,
                onProgress = { progress ->
                    _videoStudioState.value = _videoStudioState.value.copy(exportProgress = progress)
                }
            )
            result.fold(
                onSuccess = { uri ->
                    _videoStudioState.value = _videoStudioState.value.copy(
                        isExporting = false,
                        exportProgress = 1f,
                        exportedUri = uri,
                        exportMessage = "ویڈیو کامیابی سے محفوظ ہو گئی (${state.format.labelUrdu})"
                    )
                },
                onFailure = { err ->
                    _videoStudioState.value = _videoStudioState.value.copy(
                        isExporting = false,
                        exportMessage = "ویڈیو محفوظ کرنے میں دشواری: ${err.localizedMessage ?: "نامعلوم خرابی"}"
                    )
                }
            )
        }
    }

    fun openMcpManager() {
        _showMcpManagerOverlay.value = true
    }

    fun closeMcpManager() {
        _showMcpManagerOverlay.value = false
    }

    fun toggleBookSelected(book: LibraryBookItem) {
        viewModelScope.launch {
            repository.setBookSelected(book.id, !book.isSelected)
        }
    }

    fun selectAllBooks() {
        viewModelScope.launch {
            repository.setAllBooksSelected(true)
            _libraryImportStatus.value = "تمام سورسز منتخب کر لیے گئے"
        }
    }

    fun deselectAllBooks() {
        viewModelScope.launch {
            repository.setAllBooksSelected(false)
            _libraryImportStatus.value = "تمام سورسز غیر منتخب کر دیے گئے"
        }
    }

    fun renameBook(book: LibraryBookItem, newTitle: String) {
        viewModelScope.launch {
            repository.renameBook(book.id, newTitle)
            _libraryImportStatus.value = "سورس کا نام «${newTitle.trim()}» کر دیا گیا"
        }
    }

    fun addPastedTextSource(
        title: String,
        content: String,
        author: String = "پیسٹ شدہ متن",
        category: BookCategory = BookCategory.FIQH
    ) {
        viewModelScope.launch {
            _isImportingBook.value = true
            val res = repository.addPastedTextSource(title, content, author, category)
            _libraryImportStatus.value = res.fold(
                onSuccess = { "«${it.title}» بطور سورس شامل اور انڈیکس ہو گیا" },
                onFailure = { "سورس شامل کرنے میں خرابی: ${it.localizedMessage}" }
            )
            refreshStatuses()
            _isImportingBook.value = false
        }
    }

    fun addWebsiteUrlSource(
        url: String,
        title: String = "",
        category: BookCategory = BookCategory.FIQH
    ) {
        viewModelScope.launch {
            _isImportingBook.value = true
            _libraryImportStatus.value = "ویب لنک سے متن پڑھا اور انڈیکس کیا جا رہا ہے…"
            val res = repository.addWebsiteUrlSource(url, title, category)
            _libraryImportStatus.value = res.fold(
                onSuccess = { "ویب سورس «${it.title}» شامل اور انڈیکس ہو گیا!" },
                onFailure = { "ویب لنک شامل کرنے میں خرابی: ${it.localizedMessage}" }
            )
            refreshStatuses()
            _isImportingBook.value = false
        }
    }

    fun saveResearchResultToNote(result: ResearchResult) {
        val body = buildString {
            appendLine(result.unifiedAnswerUrdu.orEmpty().trim())
            if (result.claims.isNotEmpty()) {
                appendLine()
                appendLine("### مستند حوالہ جات")
                result.claims.sortedBy { it.citationNumber }.forEach { c ->
                    appendLine("- [${c.citationNumber}] ${c.passage.bookTitle} (${c.passage.author}، ${c.passage.volumeAndPage})")
                }
            }
        }.trim()
        val note = NotebookNote(
            id = "note_${UUID.randomUUID().toString().take(8)}",
            title = result.query.take(80).ifBlank { "تحقیقی نوٹ" },
            contentMarkdown = body,
            sourceRefLabel = result.verdictBadgeUrdu ?: result.agentMode.labelUrdu,
            sourceTags = result.claims.map { it.passage.bookTitle }.distinct().take(5)
        )
        viewModelScope.launch {
            repository.saveNote(note)
            _studioMessage.value = "جواب «میرے نوٹس» میں محفوظ ہو گیا — ایڈٹ کرنے کے لیے کھولا گیا"
            _activeNoteEditor.value = note
        }
    }

    fun openNewNoteEditor() {
        _activeNoteEditor.value = NotebookNote(
            id = "note_${UUID.randomUUID().toString().take(8)}",
            title = "نیا تحقیقی نوٹ",
            contentMarkdown = "## موضوع\n- اہم نکتہ\n"
        )
    }

    fun openNoteEditor(note: NotebookNote) {
        _activeNoteEditor.value = note
    }

    fun closeNoteEditor() {
        _activeNoteEditor.value = null
    }

    fun saveNote(note: NotebookNote) {
        viewModelScope.launch {
            repository.saveNote(note)
            _activeNoteEditor.value = note.copy(updatedAtMillis = System.currentTimeMillis())
            _studioMessage.value = "نوٹ محفوظ ہو گیا"
        }
    }

    fun duplicateNote(note: NotebookNote) {
        val copy = note.copy(
            id = "note_${UUID.randomUUID().toString().take(8)}",
            title = "${note.title} (کاپی)",
            createdAtMillis = System.currentTimeMillis(),
            updatedAtMillis = System.currentTimeMillis()
        )
        viewModelScope.launch {
            repository.saveNote(copy)
            _activeNoteEditor.value = copy
            _studioMessage.value = "نوٹ کی کاپی بنا دی گئی"
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
            if (_activeNoteEditor.value?.id == noteId) {
                _activeNoteEditor.value = null
            }
            _studioMessage.value = "نوٹ حذف ہو گیا"
        }
    }

    fun convertNoteToSource(note: NotebookNote) {
        viewModelScope.launch {
            repository.saveNote(note)
            val res = repository.convertNoteToSource(note)
            _studioMessage.value = res.fold(
                onSuccess = { "نوٹ «${it.title}» بطور سورس انڈیکس اور منتخب ہو گیا!" },
                onFailure = { "سورس میں تبدیلی ناکام: ${it.localizedMessage}" }
            )
            refreshStatuses()
        }
    }

    fun clearStudioMessage() {
        _studioMessage.value = null
    }

    fun generateStudioArtifact(type: StudioArtifactType, topicHint: String) {
        if (_generatingStudioType.value != null) return
        viewModelScope.launch {
            _generatingStudioType.value = type
            _studioMessage.value = "منتخب سورسز سے ${type.labelUrdu} تیار کی جا رہی ہے…"
            val res = repository.generateStudioArtifact(type, topicHint)
            res.fold(
                onSuccess = { artifact ->
                    _activeStudioArtifact.value = artifact
                    _studioMessage.value = "${type.labelUrdu} تیار ہو گئی (${artifact.selectedSourceCount} سورسز)"
                },
                onFailure = { err ->
                    _studioMessage.value = err.localizedMessage ?: "مواد تیار کرنے میں خرابی پیش آئی"
                }
            )
            _generatingStudioType.value = null
        }
    }

    fun openStudioArtifact(artifact: StudioArtifact) {
        _activeStudioArtifact.value = artifact
    }

    fun closeStudioArtifact() {
        _activeStudioArtifact.value = null
    }

    fun saveStudioArtifact(artifact: StudioArtifact) {
        viewModelScope.launch {
            repository.saveStudioArtifact(artifact)
            _activeStudioArtifact.value = artifact
            _studioMessage.value = "تبدیلیاں محفوظ ہو گئیں"
        }
    }

    fun deleteStudioArtifact(artifactId: String) {
        viewModelScope.launch {
            repository.deleteStudioArtifact(artifactId)
            if (_activeStudioArtifact.value?.id == artifactId) {
                _activeStudioArtifact.value = null
            }
            _studioMessage.value = "اسٹوڈیو دستاویز حذف ہو گئی"
        }
    }

    fun saveArtifactToNote(title: String, markdownContent: String) {
        val note = NotebookNote(
            id = "note_${UUID.randomUUID().toString().take(8)}",
            title = title.take(80).ifBlank { "اسٹوڈیو نوٹ" },
            contentMarkdown = markdownContent,
            sourceRefLabel = "اسٹوڈیو"
        )
        viewModelScope.launch {
            repository.saveNote(note)
            _activeStudioArtifact.value = null
            _activeNoteEditor.value = note
            _studioMessage.value = "اسٹوڈیو مواد نوٹ میں منتقل ہو گیا"
        }
    }

    fun exportAndShareInfographic(data: StudioInfographicData) {
        if (_isExportingInfographic.value) return
        viewModelScope.launch {
            _isExportingInfographic.value = true
            _studioMessage.value = "انفوگرافک PNG تصویر تیار کی جا رہی ہے…"
            val res = infographicExporter.exportInfographicPng(data)
            res.fold(
                onSuccess = { uri ->
                    _studioMessage.value = "انفوگرافک تیار ہے — شیئر مینو کھولا جا رہا ہے"
                    infographicExporter.sharePngUri(uri, data.title)
                },
                onFailure = { err ->
                    _studioMessage.value = "تصویر برآمد کرنے میں دشواری: ${err.localizedMessage}"
                }
            )
            _isExportingInfographic.value = false
        }
    }

    fun sharePlainText(text: String, title: String) {
        infographicExporter.sharePlainText(text, title)
    }

    fun deleteHistory(id: String) {
        viewModelScope.launch {
            repository.deleteHistoryItem(id)
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioManager.release()
    }
}
