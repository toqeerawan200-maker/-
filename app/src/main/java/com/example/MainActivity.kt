package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.LibrarySource
import com.example.data.model.StudioArtifactType
import com.example.ui.ResearchUiState
import com.example.ui.ResearchViewModel
import com.example.ui.WorkspaceTab
import com.example.ui.components.AudioStudioSheet
import com.example.ui.components.BookReaderScreen
import com.example.ui.components.CitationDetailDialog
import com.example.ui.components.GroundedResearchResultView
import com.example.ui.components.InfographicEditorDialog
import com.example.ui.components.LiveSourceFetchBanner
import com.example.ui.components.MarkdownArtifactEditorDialog
import com.example.ui.components.McpConnectionsManagerView
import com.example.ui.components.ResearchHistoryView
import com.example.ui.components.RichNoteEditorDialog
import com.example.ui.components.SamplePromptsSection
import com.example.ui.components.ScholarlyBannerHeader
import com.example.ui.components.SearchAndFiltersPanel
import com.example.ui.components.SettingsScreen
import com.example.ui.components.SlideDeckEditorDialog
import com.example.ui.components.SourcesManagerTab
import com.example.ui.components.StudioTabScreen
import com.example.ui.components.UpdateCheckerDialog
import com.example.ui.components.VideoStudioDialog
import com.example.ui.theme.AlBahethTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val viewModel: ResearchViewModel = viewModel()
            val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
            AlBahethTheme(
                themeMode = appSettings.themeMode,
                fontSizeSp = appSettings.fontSizeSp,
                fontStyle = appSettings.fontStyle
            ) {
                AlBahethApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlBahethApp(
    viewModel: ResearchViewModel = viewModel()
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val queryInput by viewModel.queryInput.collectAsStateWithLifecycle()
    val followUpInput by viewModel.followUpInput.collectAsStateWithLifecycle()
    val agentMode by viewModel.agentMode.collectAsStateWithLifecycle()
    val conversationThread by viewModel.conversationThread.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val connectorStatuses by viewModel.connectorStatuses.collectAsStateWithLifecycle()
    val availableAuthors by viewModel.availableAuthors.collectAsStateWithLifecycle()
    val selectedCitation by viewModel.selectedCitation.collectAsStateWithLifecycle()
    val selectedLibraryPassage by viewModel.selectedLibraryPassage.collectAsStateWithLifecycle()
    val showAudioStudio by viewModel.showAudioStudio.collectAsStateWithLifecycle()
    val audioStudioState by viewModel.audioStudioState.collectAsStateWithLifecycle()
    val videoStudioState by viewModel.videoStudioState.collectAsStateWithLifecycle()
    val allLibraryPassages by viewModel.allLibraryPassages.collectAsStateWithLifecycle()
    val allBooks by viewModel.allBooks.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val studioArtifacts by viewModel.studioArtifacts.collectAsStateWithLifecycle()
    val generatingStudioType by viewModel.generatingStudioType.collectAsStateWithLifecycle()
    val studioMessage by viewModel.studioMessage.collectAsStateWithLifecycle()
    val activeNoteEditor by viewModel.activeNoteEditor.collectAsStateWithLifecycle()
    val activeStudioArtifact by viewModel.activeStudioArtifact.collectAsStateWithLifecycle()
    val showMcpManagerOverlay by viewModel.showMcpManagerOverlay.collectAsStateWithLifecycle()
    val isExportingInfographic by viewModel.isExportingInfographic.collectAsStateWithLifecycle()
    val researchHistory by viewModel.researchHistory.collectAsStateWithLifecycle()
    val mcpServers by viewModel.mcpServers.collectAsStateWithLifecycle()
    val testingMcpServerId by viewModel.testingMcpServerId.collectAsStateWithLifecycle()
    val mcpUploadStatus by viewModel.mcpUploadStatus.collectAsStateWithLifecycle()
    val libraryImportStatus by viewModel.libraryImportStatus.collectAsStateWithLifecycle()
    val isImportingBook by viewModel.isImportingBook.collectAsStateWithLifecycle()
    val cacheStatusMessage by viewModel.cacheStatusMessage.collectAsStateWithLifecycle()
    val isRefreshingApis by viewModel.isRefreshingApis.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val bookReaderState by viewModel.bookReaderState.collectAsStateWithLifecycle()
    val updateDialogState by viewModel.updateDialogState.collectAsStateWithLifecycle()

    val cleanSourceBooks = remember(allBooks) { allBooks.filterNot { it.id.startsWith("online_") } }
    val selectedSourceCount = remember(cleanSourceBooks) { cleanSourceBooks.count { it.isSelected } }
    val lastResearchResult = remember(uiState, conversationThread) {
        (uiState as? ResearchUiState.ResultReady)?.result?.takeIf { it.isFound }
            ?: conversationThread.lastOrNull()?.result?.takeIf { it.isFound }
    }

    LaunchedEffect(studioMessage) {
        val msg = studioMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStudioMessage()
    }

    if (bookReaderState.isOpen) {
        BookReaderScreen(
            state = bookReaderState,
            onPreviousPage = viewModel::previousBookPage,
            onNextPage = viewModel::nextBookPage,
            onJumpToPage = viewModel::jumpToBookPage,
            onRetryFullBook = viewModel::retryFullBookResolution,
            onClose = viewModel::closeBookReader
        )
        return
    }

    if (activeTab == WorkspaceTab.RESEARCH && uiState !is ResearchUiState.Idle) {
        BackHandler {
            viewModel.resetToHome()
        }
    }

    if (activeTab != WorkspaceTab.RESEARCH) {
        BackHandler {
            viewModel.selectTab(WorkspaceTab.RESEARCH)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 640.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar {
                        WorkspaceTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                modifier = Modifier.testTag("nav_tab_${tab.name}"),
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.titleUrdu
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.titleUrdu,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        WorkspaceTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.titleUrdu
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.titleUrdu,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                    ) {
                        when (activeTab) {
                            WorkspaceTab.RESEARCH -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    item(key = "research_banner") {
                                        ScholarlyBannerHeader(
                                            connectorStatuses = connectorStatuses,
                                            onOpenMcpManager = viewModel::openMcpManager,
                                            onCheckForUpdates = { viewModel.checkForUpdates() }
                                        )
                                    }
                                    item(key = "research_search") {
                                        SearchAndFiltersPanel(
                                            query = queryInput,
                                            filters = filters,
                                            availableAuthors = availableAuthors,
                                            agentMode = agentMode,
                                            selectedSourceCount = selectedSourceCount,
                                            totalSourceCount = cleanSourceBooks.size,
                                            onOpenSourcesTab = { viewModel.selectTab(WorkspaceTab.SOURCES) },
                                            onSelectAgentMode = viewModel::selectAgentMode,
                                            onQueryChange = viewModel::updateQuery,
                                            onSubmit = { viewModel.submitQuery() },
                                            onToggleSource = viewModel::toggleSourceFilter,
                                            onSelectCategory = viewModel::selectCategoryFilter,
                                            onSelectAuthor = viewModel::selectAuthorFilter,
                                            onClearFilters = viewModel::clearFilters
                                        )
                                    }
                                    item(key = "research_body") {
                                        when (val state = uiState) {
                                            is ResearchUiState.Idle -> {
                                                SamplePromptsSection(
                                                    prompts = viewModel.samplePrompts,
                                                    onSelectPrompt = viewModel::runSamplePrompt
                                                )
                                            }

                                            is ResearchUiState.Fetching -> {
                                                LiveSourceFetchBanner(statusMessage = state.statusMessage)
                                            }

                                            is ResearchUiState.ResultReady -> {
                                                GroundedResearchResultView(
                                                    result = state.result,
                                                    conversationTurns = conversationThread,
                                                    followUpInput = followUpInput,
                                                    onFollowUpInputChange = viewModel::updateFollowUpInput,
                                                    onSubmitFollowUp = viewModel::submitFollowUp,
                                                    onCitationClick = viewModel::openCitation,
                                                    onPassageClick = viewModel::openLibraryPassage,
                                                    onOpenInReader = viewModel::openCitationInReader,
                                                    onOpenAudioStudio = { viewModel.openAudioStudio(state.result) },
                                                    onOpenVideoStudio = { viewModel.openVideoStudio(state.result) },
                                                    onSaveToNote = { viewModel.saveResearchResultToNote(state.result) },
                                                    onNewSearch = viewModel::resetToHome
                                                )
                                            }

                                            is ResearchUiState.Error -> {
                                                Card(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    colors = CardDefaults.cardColors(
                                                        containerColor = MaterialTheme.colorScheme.errorContainer
                                                    )
                                                ) {
                                                    Column(modifier = Modifier.padding(16.dp)) {
                                                        Text(
                                                            text = state.message,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            style = MaterialTheme.typography.bodyLarge
                                                        )
                                                        Spacer(modifier = Modifier.height(8.dp))
                                                        OutlinedButton(onClick = viewModel::resetToHome) {
                                                            Text("واپس جائیں")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    item(key = "research_bottom_spacer") {
                                        Spacer(modifier = Modifier.height(16.dp))
                                    }
                                }
                            }

                            WorkspaceTab.SOURCES -> {
                                SourcesManagerTab(
                                    connectorStatuses = connectorStatuses,
                                    books = allBooks,
                                    passages = allLibraryPassages,
                                    libraryImportStatus = libraryImportStatus,
                                    isImportingBook = isImportingBook,
                                    onToggleBookSelected = viewModel::toggleBookSelected,
                                    onSelectAllBooks = viewModel::selectAllBooks,
                                    onDeselectAllBooks = viewModel::deselectAllBooks,
                                    onRenameBook = viewModel::renameBook,
                                    onAddWebsiteUrlSource = viewModel::addWebsiteUrlSource,
                                    onAddPastedTextSource = viewModel::addPastedTextSource,
                                    onOpenBook = { book -> viewModel.openBookReader(book) },
                                    onDeleteBook = viewModel::deleteBook,
                                    onImportBookUri = viewModel::importBookDocument,
                                    onPassageClick = viewModel::openLibraryPassage
                                )
                            }

                            WorkspaceTab.STUDIO -> {
                                StudioTabScreen(
                                    selectedSourceCount = selectedSourceCount,
                                    totalSourceCount = cleanSourceBooks.size,
                                    generatingType = generatingStudioType,
                                    artifacts = studioArtifacts,
                                    notes = notes,
                                    hasLastResearchResult = lastResearchResult != null,
                                    onOpenSourcesTab = { viewModel.selectTab(WorkspaceTab.SOURCES) },
                                    onGenerateArtifact = viewModel::generateStudioArtifact,
                                    onOpenArtifact = viewModel::openStudioArtifact,
                                    onDeleteArtifact = viewModel::deleteStudioArtifact,
                                    onOpenNewNote = viewModel::openNewNoteEditor,
                                    onOpenNote = viewModel::openNoteEditor,
                                    onDuplicateNote = viewModel::duplicateNote,
                                    onDeleteNote = viewModel::deleteNote,
                                    onOpenAudioStudio = {
                                        lastResearchResult?.let(viewModel::openAudioStudio)
                                    },
                                    onOpenVideoStudio = {
                                        lastResearchResult?.let(viewModel::openVideoStudio)
                                    }
                                )
                            }

                            WorkspaceTab.HISTORY -> {
                                ResearchHistoryView(
                                    historyItems = researchHistory,
                                    onSelectHistory = viewModel::runHistoryQuery,
                                    onDeleteHistory = viewModel::deleteHistory
                                )
                            }

                            WorkspaceTab.SETTINGS -> {
                                SettingsScreen(
                                    settings = appSettings,
                                    isFirebaseReady = viewModel.isFirebaseReady,
                                    connectorStatuses = connectorStatuses,
                                    cacheStatusMessage = cacheStatusMessage,
                                    isRefreshingApis = isRefreshingApis,
                                    onRefreshLiveApis = viewModel::refreshLiveConnections,
                                    onThemeModeChange = viewModel::setThemeMode,
                                    onFontSizeChange = viewModel::setFontSizeSp,
                                    onFontStyleChange = viewModel::setFontStyle,
                                    onCheckForUpdate = viewModel::checkForUpdates,
                                    onClearCache = viewModel::clearCacheAndDownloads
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedCitation?.let { claim ->
        CitationDetailDialog(
            passage = claim.passage,
            citationNumber = claim.citationNumber,
            onOpenInReader = viewModel::openCitationInReader,
            onDismiss = viewModel::closeCitation
        )
    }

    selectedLibraryPassage?.let { passage ->
        CitationDetailDialog(
            passage = passage,
            citationNumber = null,
            onOpenInReader = viewModel::openCitationInReader,
            onDismiss = viewModel::closeLibraryPassage
        )
    }

    activeNoteEditor?.let { note ->
        RichNoteEditorDialog(
            note = note,
            onSave = viewModel::saveNote,
            onDuplicate = viewModel::duplicateNote,
            onDelete = viewModel::deleteNote,
            onConvertToSource = viewModel::convertNoteToSource,
            onShareText = viewModel::sharePlainText,
            onDismiss = viewModel::closeNoteEditor
        )
    }

    activeStudioArtifact?.let { artifact ->
        when (artifact.type) {
            StudioArtifactType.SLIDE_DECK -> {
                SlideDeckEditorDialog(
                    artifact = artifact,
                    onSave = viewModel::saveStudioArtifact,
                    onSaveToNote = viewModel::saveArtifactToNote,
                    onShareText = viewModel::sharePlainText,
                    onDismiss = viewModel::closeStudioArtifact
                )
            }
            StudioArtifactType.INFOGRAPHIC -> {
                InfographicEditorDialog(
                    artifact = artifact,
                    isExporting = isExportingInfographic,
                    onSave = viewModel::saveStudioArtifact,
                    onExportPng = viewModel::exportAndShareInfographic,
                    onSaveToNote = viewModel::saveArtifactToNote,
                    onDismiss = viewModel::closeStudioArtifact
                )
            }
            else -> {
                MarkdownArtifactEditorDialog(
                    artifact = artifact,
                    onSave = viewModel::saveStudioArtifact,
                    onSaveToNote = viewModel::saveArtifactToNote,
                    onShareText = viewModel::sharePlainText,
                    onDismiss = viewModel::closeStudioArtifact
                )
            }
        }
    }

    if (showMcpManagerOverlay) {
        Dialog(
            onDismissRequest = viewModel::closeMcpManager,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("لائبریری روابط و کنیکشنز") },
                        navigationIcon = {
                            IconButton(onClick = viewModel::closeMcpManager) {
                                Icon(Icons.Filled.Close, contentDescription = "بند کریں")
                            }
                        }
                    )
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "mcp_manager_overlay") {
                        val alJamiCount = allLibraryPassages.count { it.source == LibrarySource.AL_JAMI }
                        McpConnectionsManagerView(
                            servers = mcpServers,
                            testingServerId = testingMcpServerId,
                            alJamiIndexedCount = alJamiCount,
                            uploadStatusMessage = mcpUploadStatus,
                            onToggleServer = viewModel::toggleMcpServer,
                            onTestServer = viewModel::testMcpServer,
                            onSaveServer = viewModel::saveMcpServer,
                            onDeleteServer = viewModel::deleteCustomMcpServer,
                            onImportFileUri = viewModel::importAlJamiFile,
                            onImportRawText = viewModel::importAlJamiRawText
                        )
                    }
                }
            }
        }
    }

    if (showAudioStudio) {
        AudioStudioSheet(
            state = audioStudioState,
            audioManager = viewModel.audioManager,
            onExportAudio = viewModel::exportAudio,
            onDismiss = viewModel::closeAudioStudio
        )
    }

    if (videoStudioState.isOpen) {
        VideoStudioDialog(
            state = videoStudioState,
            audioState = audioStudioState,
            videoGenerator = viewModel.videoGenerator,
            onSelectFormat = viewModel::setVideoFormat,
            onSelectScene = viewModel::setVideoSceneIndex,
            onTogglePlay = viewModel::toggleVideoPreviewPlayback,
            onExportVideo = viewModel::exportVideo,
            onDismiss = viewModel::closeVideoStudio
        )
    }

    UpdateCheckerDialog(
        state = updateDialogState,
        onDownloadAndInstall = viewModel::downloadAndInstallUpdate,
        onInstallDownloadedFile = viewModel::installDownloadedApk,
        onRetryCheck = viewModel::checkForUpdates,
        onDismiss = viewModel::dismissUpdateDialog
    )
}

private fun tabIcon(tab: WorkspaceTab, selected: Boolean) = when (tab) {
    WorkspaceTab.RESEARCH -> Icons.AutoMirrored.Filled.MenuBook
    WorkspaceTab.SOURCES -> if (selected) Icons.AutoMirrored.Filled.LibraryBooks else Icons.AutoMirrored.Outlined.LibraryBooks
    WorkspaceTab.STUDIO -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    WorkspaceTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
    WorkspaceTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}
