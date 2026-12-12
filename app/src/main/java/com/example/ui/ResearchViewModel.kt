package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import com.example.data.local.ResearchHistoryEntity
import com.example.data.mcp.McpServerConfig
import com.example.data.model.BookCategory
import com.example.data.model.CitationClaim
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.ResearchResult
import com.example.data.model.SamplePrompt
import com.example.data.model.SearchFilters
import com.example.data.repository.ResearchRepository
import com.example.studio.AudioNarrationManager
import com.example.studio.AudioStudioState
import com.example.studio.VideoAspectFormat
import com.example.studio.VideoLectureGenerator
import com.example.studio.VideoSlideScene
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class WorkspaceTab(val titleUrdu: String) {
    RESEARCH("تحقیق"),
    LIBRARIES("کتب خانہ"),
    MCP("MCP کنکشنز"),
    HISTORY("محفوظ تاریخ")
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
    val audioManager = AudioNarrationManager(application, repository.aiRepository, viewModelScope)
    val videoGenerator = VideoLectureGenerator(application)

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

    val samplePrompts: List<SamplePrompt> = repository.samplePrompts

    val allLibraryPassages: StateFlow<List<LibraryPassage>> = repository.allPassagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val researchHistory: StateFlow<List<ResearchHistoryEntity>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mcpServers: StateFlow<List<McpServerConfig>> = repository.mcpServersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        initializeConnectors()
    }

    private fun initializeConnectors() {
        viewModelScope.launch {
            repository.ensureCorpusSynced()
            refreshStatuses()
        }
    }

    private suspend fun refreshStatuses() {
        _connectorStatuses.value = repository.checkAllConnections()
        _availableAuthors.value = repository.getAvailableAuthors()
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
                statusMessage = "الجامع (Al-Jami') اور متصل MCP لائبریریوں سے ٹولز کے ذریعے حوالہ جات تلاش کیے جا رہے ہیں…"
            )
            try {
                val result = repository.executeResearchQuery(trimmed, _filters.value)
                _uiState.value = ResearchUiState.ResultReady(result)
            } catch (e: TimeoutCancellationException) {
                Log.e("ResearchViewModel", "Firebase AI research query timed out", e)
                _uiState.value = ResearchUiState.Error(
                    "لائیو Gemini AI سے جواب موصول ہونے میں وقت زیادہ لگ گیا، براہِ کرم دوبارہ کوشش کریں۔"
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
