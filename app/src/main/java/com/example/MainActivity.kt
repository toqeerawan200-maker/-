package com.example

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
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.LibrarySource
import com.example.ui.ResearchUiState
import com.example.ui.ResearchViewModel
import com.example.ui.WorkspaceTab
import com.example.ui.components.AudioStudioSheet
import com.example.ui.components.CitationDetailDialog
import com.example.ui.components.GroundedResearchResultView
import com.example.ui.components.LibrariesCatalogView
import com.example.ui.components.LiveSourceFetchBanner
import com.example.ui.components.McpConnectionsManagerView
import com.example.ui.components.ResearchHistoryView
import com.example.ui.components.SamplePromptsSection
import com.example.ui.components.ScholarlyBannerHeader
import com.example.ui.components.SearchAndFiltersPanel
import com.example.ui.components.VideoStudioDialog
import com.example.ui.theme.AlBahethTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            AlBahethTheme {
                AlBahethApp()
            }
        }
    }
}

@Composable
fun AlBahethApp(
    viewModel: ResearchViewModel = viewModel()
) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val queryInput by viewModel.queryInput.collectAsStateWithLifecycle()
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
    val researchHistory by viewModel.researchHistory.collectAsStateWithLifecycle()
    val mcpServers by viewModel.mcpServers.collectAsStateWithLifecycle()
    val testingMcpServerId by viewModel.testingMcpServerId.collectAsStateWithLifecycle()
    val mcpUploadStatus by viewModel.mcpUploadStatus.collectAsStateWithLifecycle()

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
                                label = { Text(tab.titleUrdu) }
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
                                label = { Text(tab.titleUrdu) }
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
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (activeTab) {
                            WorkspaceTab.RESEARCH -> {
                                item {
                                    ScholarlyBannerHeader(
                                        connectorStatuses = connectorStatuses,
                                        onOpenMcpManager = { viewModel.selectTab(WorkspaceTab.MCP) }
                                    )
                                }
                                item {
                                    SearchAndFiltersPanel(
                                        query = queryInput,
                                        filters = filters,
                                        availableAuthors = availableAuthors,
                                        onQueryChange = viewModel::updateQuery,
                                        onSubmit = { viewModel.submitQuery() },
                                        onToggleSource = viewModel::toggleSourceFilter,
                                        onSelectCategory = viewModel::selectCategoryFilter,
                                        onSelectAuthor = viewModel::selectAuthorFilter,
                                        onClearFilters = viewModel::clearFilters
                                    )
                                }
                                item {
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
                                                onCitationClick = viewModel::openCitation,
                                                onPassageClick = viewModel::openLibraryPassage,
                                                onOpenAudioStudio = { viewModel.openAudioStudio(state.result) },
                                                onOpenVideoStudio = { viewModel.openVideoStudio(state.result) },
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
                            }

                            WorkspaceTab.LIBRARIES -> {
                                item {
                                    LibrariesCatalogView(
                                        connectorStatuses = connectorStatuses,
                                        passages = allLibraryPassages,
                                        onPassageClick = viewModel::openLibraryPassage
                                    )
                                }
                            }

                            WorkspaceTab.MCP -> {
                                item {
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

                            WorkspaceTab.HISTORY -> {
                                item {
                                    ResearchHistoryView(
                                        historyItems = researchHistory,
                                        onSelectHistory = viewModel::runHistoryQuery,
                                        onDeleteHistory = viewModel::deleteHistory
                                    )
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    selectedCitation?.let { claim ->
        CitationDetailDialog(
            passage = claim.passage,
            citationNumber = claim.citationNumber,
            onDismiss = viewModel::closeCitation
        )
    }

    selectedLibraryPassage?.let { passage ->
        CitationDetailDialog(
            passage = passage,
            citationNumber = null,
            onDismiss = viewModel::closeLibraryPassage
        )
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
}

private fun tabIcon(tab: WorkspaceTab, selected: Boolean) = when (tab) {
    WorkspaceTab.RESEARCH -> Icons.AutoMirrored.Filled.MenuBook
    WorkspaceTab.LIBRARIES -> if (selected) Icons.AutoMirrored.Filled.LibraryBooks else Icons.AutoMirrored.Outlined.LibraryBooks
    WorkspaceTab.MCP -> if (selected) Icons.Filled.Hub else Icons.Outlined.Hub
    WorkspaceTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
}
