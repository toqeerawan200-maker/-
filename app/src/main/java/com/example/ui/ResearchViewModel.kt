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
import com.example.data.model.LibraryBookItem
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.ResearchResult
import com.example.data.model.SamplePrompt
import com.example.data.model.SearchFilters
import com.example.data.repository.ResearchRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.FontStyleOption
import com.example.data.settings.SettingsRepository
import com.example.data.settings.ThemeMode
import com.example.data.update.AppUpdateManager
import com.example.data.update.GithubReleaseInfo
import com.example.data.update.InstallLaunchResult
import com.example.data.update.UpdateCheckResult
import com.example.studio.AudioNarrationManager
import com.example.studio.AudioStudioState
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

enum class WorkspaceTab(val titleUrdu: String) {
    RESEARCH("تحقیق"),
    LIBRARIES("کتب خانہ"),
    MCP("روابط"),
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

    val isFirebaseReady: Boolean = FirebaseSafetyHelper.isFirebaseAvailable(application)

    private val _activeTab = MutableStateFlow(WorkspaceTab.RESEARCH)
    val activeTab: StateFlow<WorkspaceTab> = _activeTab.asStateFlow()

    private val _queryInput = MutableStateFlow("")
    val queryInput: StateFlow<String> = _queryInput.asStateFlow()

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

    val samplePrompts: List<SamplePrompt> = repository.samplePrompts

    val appSettings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val allLibraryPassages: StateFlow<List<LibraryPassage>> = repository.allPassagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBooks: StateFlow<List<LibraryBookItem>> = repository.allBooksFlow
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
        submitQuery(prompt.queryText)
    }

    fun runHistoryQuery(queryText: String) {
        _queryInput.value = queryText
        _activeTab.value = WorkspaceTab.RESEARCH
        submitQuery(queryText)
    }

    fun submitQuery(customQuery: String = _queryInput.value) {
        val trimmed = customQuery.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            _uiState.value = ResearchUiState.Fetching(
                query = trimmed,
                statusMessage = "مستند اسلامی کتب خانوں میں تحقیق جاری ہے…"
            )
            try {
                val result = repository.executeResearchQuery(trimmed, _filters.value)
                _uiState.value = ResearchUiState.ResultReady(result)
            } catch (e: TimeoutCancellationException) {
                Log.e("ResearchViewModel", "Firebase AI research query timed out", e)
                _uiState.value = ResearchUiState.Error(
                    "لائیو AI سے جواب موصول ہونے میں وقت زیادہ لگ گیا، براہِ کرم دوبارہ کوشش کریں۔"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ResearchViewModel", "Research query failed", e)
                _uiState.value = ResearchUiState.Error(
                    e.localizedMessage ?: "تحقیقی تلاش کے دوران خرابی پیش آئی"
                )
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
