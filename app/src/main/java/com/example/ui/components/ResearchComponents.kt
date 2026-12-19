package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.connectors.ScholarlyTextSanitizer
import com.example.data.model.BookCategory
import com.example.data.model.CitationClaim
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.ResearchAgentMode
import com.example.data.model.ResearchConversationItem
import com.example.data.model.ResearchResult
import com.example.data.model.SamplePrompt
import com.example.data.model.SearchFilters
import com.example.ui.theme.ArabicUthmanicFontFamily
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LocalArabicFontSizeSp
import com.example.ui.theme.RefusalBg
import com.example.ui.theme.RefusalBorder
import com.example.ui.theme.RefusalText
import com.example.ui.theme.UrduNastaliqFontFamily
import com.example.ui.theme.VerifiedBadgeBg
import com.example.ui.theme.VerifiedBadgeText

@Composable
fun ScholarlyBannerHeader(
    connectorStatuses: List<ConnectorStatus>,
    onOpenMcpManager: () -> Unit,
    onCheckForUpdates: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_library_banner),
                contentDescription = "اسلامی علمی کتب خانے کا پس منظر",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEC072A1F),
                                Color(0xCC0B4635),
                                Color(0x9907241A)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "الجامع علمی ریسرچ",
                            fontFamily = UrduNastaliqFontFamily,
                            fontSize = 24.sp,
                            color = Color.White
                        )
                        Text(
                            text = "مکتبہ شاملہ • التراث • الجامع الکبیر • عقائد و علمِ کلام",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFF3DE9B)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = onCheckForUpdates,
                            color = Color(0x2EFFFFFF),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GoldHighlight.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("banner_check_update_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = "اپڈیٹ چیک کریں",
                                    tint = GoldHighlight,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "اپڈیٹ",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                        Surface(
                            onClick = onOpenMcpManager,
                            color = Color(0x2EFFFFFF),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GoldHighlight.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = "لائبریری روابط کھولیں",
                                    tint = GoldHighlight,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "روابط",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val statuses = if (connectorStatuses.isEmpty()) {
                        LibrarySource.entries.map {
                            ConnectorStatus(it, true, 0, "جُڑا ہوا")
                        }
                    } else connectorStatuses

                    statuses.forEach { status ->
                        val dotColor = if (status.isConnected) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                        val label = if (status.source == LibrarySource.GOOGLE_GROUNDING) {
                            if (status.isConnected) "گوگل سرچ گراؤنڈنگ (لائیو)" else "گوگل سرچ (کلید درکار)"
                        } else {
                            "${status.source.urduName} (${status.indexedCount})"
                        }
                        Surface(
                            color = Color(0x33000000),
                            shape = RoundedCornerShape(50.dp),
                            border = BorderStroke(1.dp, Color(0x55D4AF37))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchAndFiltersPanel(
    query: String,
    filters: SearchFilters,
    availableAuthors: List<String>,
    agentMode: ResearchAgentMode = ResearchAgentMode.DEEP_TAHQIQ,
    selectedSourceCount: Int = 0,
    totalSourceCount: Int = 0,
    onOpenSourcesTab: () -> Unit = {},
    onSelectAgentMode: (ResearchAgentMode) -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onToggleSource: (LibrarySource) -> Unit,
    onSelectCategory: (BookCategory?) -> Unit,
    onSelectAuthor: (String?) -> Unit,
    onClearFilters: () -> Unit
) {
    var filtersExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("research_query_input"),
                placeholder = {
                    Text(
                        text = "اپنا علمی سوال اردو یا عربی میں لکھیں…",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "تلاش",
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = "تحریر صاف کریں"
                            )
                        }
                    }
                },
                singleLine = false,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            AgentModeSelectorRow(
                selectedMode = agentMode,
                onSelectMode = onSelectAgentMode
            )

            if (totalSourceCount > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    Surface(
                        onClick = onOpenSourcesTab,
                        color = VerifiedBadgeBg,
                        shape = RoundedCornerShape(50.dp),
                        border = BorderStroke(1.dp, VerifiedBadgeText.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("research_sources_scope_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                                contentDescription = "سورسز کا انتخاب",
                                tint = VerifiedBadgeText,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "منتخب سورسز: $selectedSourceCount / $totalSourceCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = VerifiedBadgeText
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onSubmit,
                    enabled = query.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("research_submit_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("لائیو تحقیقی تلاش کریں", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = { filtersExpanded = !filtersExpanded },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("toggle_filters_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterList,
                        contentDescription = "فلٹرز",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val countLabel = if (filters.activeFilterCount > 0) " (${filters.activeFilterCount})" else ""
                    Text("فلٹر$countLabel", style = MaterialTheme.typography.labelLarge)
                }
            }

            AnimatedVisibility(visible = filtersExpanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "لائبریری ذرائع",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (filters.activeFilterCount > 0) {
                            TextButton(onClick = onClearFilters) {
                                Text("تمام فلٹر ہٹائیں")
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LibrarySource.entries.forEach { src ->
                            val selected = src in filters.selectedSources
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleSource(src) },
                                label = { Text(src.urduName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "علمی شعبہ جات",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BookCategory.entries.forEach { cat ->
                            val selected = filters.selectedCategory == cat
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCategory(cat) },
                                label = { Text(cat.urduName) }
                            )
                        }
                    }

                    if (availableAuthors.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "مصنف منتخب کریں",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableAuthors.forEach { author ->
                                val selected = filters.selectedAuthor == author
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectAuthor(author) },
                                    label = { Text(author, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SamplePromptsSection(
    prompts: List<SamplePrompt>,
    onSelectPrompt: (SamplePrompt) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "نمونہ تحقیقی سوالات (فوری آزمائش)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        prompts.forEach { prompt ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPrompt(prompt) }
                    .testTag("sample_prompt_${prompt.id}"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = prompt.titleUrdu,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = prompt.category.urduName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = prompt.queryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = prompt.sourceHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun LiveSourceFetchBanner(statusMessage: String) {
    val infiniteTransition = rememberInfiniteTransition(label = "fetch_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_fetch_banner"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.alpha(pulseAlpha)) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "بیک گراؤنڈ تلاش: الجامع الکبیر • مکتبہ شاملہ • التراث • عقائد و علمِ کلام • شامل کردہ کتب",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroundedResearchResultView(
    result: ResearchResult,
    conversationTurns: List<ResearchConversationItem> = emptyList(),
    followUpInput: String = "",
    onFollowUpInputChange: (String) -> Unit = {},
    onSubmitFollowUp: (String) -> Unit = {},
    onCitationClick: (CitationClaim) -> Unit,
    onPassageClick: (LibraryPassage) -> Unit,
    onOpenInReader: (LibraryPassage) -> Unit,
    onOpenAudioStudio: () -> Unit,
    onOpenVideoStudio: () -> Unit,
    onSaveToNote: () -> Unit = {},
    onNewSearch: () -> Unit
) {
    val context = LocalContext.current
    val arabicFontSp = LocalArabicFontSizeSp.current
    var groupBySchool by remember { mutableStateOf(false) }
    var reasoningExpanded by remember(result.timestampMillis) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (conversationTurns.size > 1) {
            ActiveConversationStrip(
                turns = conversationTurns,
                onNewSearch = onNewSearch
            )
        }
        if (!result.isFound) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("strict_refusal_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = RefusalBg),
                border = BorderStroke(1.5.dp, RefusalBorder)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "حوالہ نہیں ملا",
                            tint = RefusalText,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "حوالہ لاک پالیسی (Strict Grounding)",
                            style = MaterialTheme.typography.titleMedium,
                            color = RefusalText
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = result.refusalMessage.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        color = RefusalText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "مقامی کتب خانے اور گوگل سرچ گراؤنڈنگ دونوں میں اس سوال پر کوئی براہِ راست مستند حوالہ نہیں ملا۔",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RefusalText.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = onNewSearch) {
                        Text("نیا تحقیقی سوال تلاش کریں")
                    }
                }
            }
            return
        }

        // Single Unified NotebookLM-style Research Answer Document
        val clipboard = LocalClipboardManager.current
        var fullAnswerCopied by remember { mutableStateOf(false) }
        var crossRefsExpanded by remember(result.timestampMillis) { mutableStateOf(false) }

        val cohesiveEssay = remember(result) {
            result.unifiedAnswerUrdu?.takeIf { it.isNotBlank() }
                ?: result.claims.joinToString("\n\n") { it.urduParagraph }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("unified_research_answer_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Clean NotebookLM document header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.AutoStories,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "تحقیقی جواب",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!result.verdictBadgeUrdu.isNullOrBlank()) {
                            Surface(
                                modifier = Modifier.testTag("verdict_badge_pill"),
                                color = GoldHighlight.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(50.dp)
                            ) {
                                Text(
                                    text = result.verdictBadgeUrdu,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val cleanBody = StructuredAnswerFormatter.stripTrailingReferencesSection(cohesiveEssay)
                                val fullText = buildString {
                                    appendLine(cleanBody)
                                    if (result.claims.isNotEmpty()) {
                                        appendLine()
                                        appendLine("— ترتیب وار مستند حوالہ جات —")
                                        result.claims.sortedBy { it.citationNumber }.forEach { c ->
                                            val p = ScholarlyTextSanitizer.sanitizePassage(c.passage)
                                            val (directUrl, _) = BookLinkSanitizer.resolveVerifiedBookOrPageUrl(
                                                p.source,
                                                p.bookTitle,
                                                p.sourceUrl,
                                                p.volumeAndPage
                                            )
                                            appendLine("${c.citationNumber}. ${p.bookTitle} (${p.author}، ${p.volumeAndPage}) — $directUrl")
                                        }
                                    }
                                    if (result.groundingWebLinks.isNotEmpty()) {
                                        appendLine()
                                        appendLine("— ویب ذرائع —")
                                        result.groundingWebLinks.forEachIndexed { idx, link ->
                                            appendLine("${idx + 1}. ${link.title} — ${link.uri}")
                                        }
                                    }
                                }
                                clipboard.setText(AnnotatedString(fullText))
                                fullAnswerCopied = true
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (fullAnswerCopied) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                                contentDescription = "پورا جواب کاپی کریں",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Subtle inline metadata + collapsible reasoning trace
                val hasReasoningTrace = !result.questionAnalysisUrdu.isNullOrBlank() ||
                    result.searchKeywordsUsed.isNotEmpty() ||
                    result.webSearchQueries.isNotEmpty()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = result.agentMode.labelUrdu,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val sourceSummary = when {
                        result.claims.isNotEmpty() -> "• ${result.claims.size} حوالہ جات"
                        result.groundingWebLinks.isNotEmpty() -> "• ${result.groundingWebLinks.size} ویب ذرائع"
                        else -> "• علمی تجزیہ"
                    }
                    Text(
                        text = sourceSummary,
                        style = MaterialTheme.typography.labelMedium,
                        color = VerifiedBadgeText
                    )
                    if (hasReasoningTrace) {
                        Text(
                            text = if (reasoningExpanded) "• طریقۂ کار چھپائیں" else "• طریقۂ کار دیکھیں",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable { reasoningExpanded = !reasoningExpanded }
                                .testTag("reasoning_trace_toggle")
                        )
                    }
                }

                AnimatedVisibility(visible = reasoningExpanded && hasReasoningTrace) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!result.questionAnalysisUrdu.isNullOrBlank()) {
                            Text(
                                text = result.questionAnalysisUrdu,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        val combinedTerms = (result.searchKeywordsUsed + result.webSearchQueries)
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                            .distinct()
                            .take(8)
                        if (combinedTerms.isNotEmpty()) {
                            Text(
                                text = "کلیدی اصطلاحات: ${combinedTerms.joinToString(" • ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))

                // Seamless unified written prose with inline Arabic quotes, translations & clickable [n] citations
                val bodyEssayForDisplay = remember(cohesiveEssay) {
                    StructuredAnswerFormatter.stripTrailingReferencesSection(cohesiveEssay)
                }
                StructuredScholarlyAnswerBody(
                    markdownText = bodyEssayForDisplay,
                    modifier = Modifier.fillMaxWidth(),
                    claims = result.claims,
                    onCitationClick = { citeNum ->
                        result.claims.firstOrNull { it.citationNumber == citeNum }?.let(onCitationClick)
                    },
                    onOpenClaimInReader = onOpenInReader
                )

                // Compact borderless ordered bibliography right at the foot of the same document
                if (result.claims.isNotEmpty()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 4.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                    )
                    Text(
                        text = "حوالہ جات",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )

                    val orderedClaims = remember(result.claims) {
                        result.claims.sortedBy { it.citationNumber }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        orderedClaims.forEach { claim ->
                            val p = remember(claim.passage) { ScholarlyTextSanitizer.sanitizePassage(claim.passage) }
                            val (directCitationUrl, isExactPageVerified) = remember(p) {
                                BookLinkSanitizer.resolveVerifiedBookOrPageUrl(
                                    source = p.source,
                                    bookTitle = p.bookTitle,
                                    fallbackUrl = p.sourceUrl,
                                    volumeAndPage = p.volumeAndPage
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCitationClick(claim) }
                                    .padding(vertical = 3.dp)
                                    .testTag("ordered_citation_card_${claim.citationNumber}"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${claim.citationNumber}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${p.bookTitle} — ${p.author} (${p.volumeAndPage})",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "ایپ میں پڑھیں",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clickable { onOpenInReader(p) }
                                                .testTag("citation_reader_open_${claim.citationNumber}")
                                        )
                                        if (BookLinkSanitizer.hasSpecificBookOrArticlePath(directCitationUrl)) {
                                            Text(
                                                text = if (isExactPageVerified) "مطلوبہ صفحہ (${p.source.urduName})" else "تصدیق شدہ کتاب (${p.source.urduName})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier
                                                    .clickable {
                                                        runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(directCitationUrl)))
                                                        }
                                                    }
                                                    .testTag("citation_direct_link_${claim.citationNumber}")
                                            )
                                        }
                                        Text(
                                            text = "عبارت",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .clickable { onCitationClick(claim) }
                                                .testTag("citation_badge_${claim.citationNumber}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline web source strip inside the same answer sheet
                if (result.groundingWebLinks.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                    Text(
                        text = "متصل ویب ذرائع",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        result.groundingWebLinks.forEach { link ->
                            AssistChip(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.uri)))
                                    }
                                },
                                label = {
                                    Text(
                                        text = link.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "ویب لنک کھولیں",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                // Optional collapsible cross-reference grouping inside the same document
                val groupedMap = if (groupBySchool) result.groupedBySchool else result.groupedByBook
                if (groupedMap.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { crossRefsExpanded = !crossRefsExpanded }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "بلحاظ کتاب و مکتبِ فکر دیکھیں",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (crossRefsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    AnimatedVisibility(visible = crossRefsExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !groupBySchool,
                                    onClick = { groupBySchool = false },
                                    label = { Text("بلحاظ کتاب") }
                                )
                                FilterChip(
                                    selected = groupBySchool,
                                    onClick = { groupBySchool = true },
                                    label = { Text("بلحاظ مکتبِ فکر") }
                                )
                            }
                            groupedMap.forEach { (groupTitle, passages) ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "$groupTitle (${passages.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    passages.forEach { passage ->
                                        Text(
                                            text = "• ${passage.source.urduName} — ${passage.volumeAndPage} (${passage.author})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onPassageClick(passage) }
                                                .padding(vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact single-row action strip directly below the answer sheet
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onSaveToNote,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("save_answer_to_note_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.NoteAdd,
                    contentDescription = "نوٹ میں محفوظ کریں",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("نوٹ", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
                onClick = onOpenAudioStudio,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("generate_audio_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = "آڈیو تیار کریں",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("آڈیو", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
                onClick = onOpenVideoStudio,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("generate_video_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MovieCreation,
                    contentDescription = "ویڈیو بنائیں",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("ویڈیو", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }
        }

        // Clickable AI-Suggested Follow-up Questions
        if (result.followUpQuestions.isNotEmpty()) {
            FollowUpSuggestionsSection(
                questions = result.followUpQuestions,
                onSelectQuestion = onSubmitFollowUp
            )
        }

        // Inline Multi-Turn Follow-up Composer
        FollowUpComposerCard(
            input = followUpInput,
            onInputChange = onFollowUpInputChange,
            onSubmit = {
                val trimmed = followUpInput.trim()
                if (trimmed.isNotEmpty()) onSubmitFollowUp(trimmed)
            },
            onNewSearch = onNewSearch
        )
    }
}

private fun agentModeIcon(mode: ResearchAgentMode) = when (mode) {
    ResearchAgentMode.FAST -> Icons.Filled.Bolt
    ResearchAgentMode.DEEP_TAHQIQ -> Icons.Filled.Psychology
    ResearchAgentMode.COMPARATIVE -> Icons.AutoMirrored.Filled.CompareArrows
}

@Composable
private fun AgentModeSelectorRow(
    selectedMode: ResearchAgentMode,
    onSelectMode: (ResearchAgentMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResearchAgentMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectMode(mode) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("agent_mode_${mode.id}"),
                    label = {
                        Text(
                            text = mode.labelUrdu,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = agentModeIcon(mode),
                            contentDescription = mode.labelUrdu,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
        Text(
            text = selectedMode.subtitleUrdu,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun ActiveConversationStrip(
    turns: List<ResearchConversationItem>,
    onNewSearch: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_conversation_strip"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.QuestionAnswer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "فعال تحقیقی مکالمہ (${turns.size} سوالات)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(
                    onClick = onNewSearch,
                    modifier = Modifier.testTag("new_conversation_strip_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("نئی بحث", style = MaterialTheme.typography.labelMedium)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                turns.forEachIndexed { idx, turn ->
                    Surface(
                        color = if (idx == turns.lastIndex) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(50.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                    ) {
                        Text(
                            text = "${idx + 1}. ${turn.userQuery}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FollowUpSuggestionsSection(
    questions: List<String>,
    onSelectQuestion: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("follow_up_suggestions_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.QuestionAnswer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "مزید تحقیقی سوالات",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            questions.forEachIndexed { idx, question ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectQuestion(question) }
                        .testTag("follow_up_chip_$idx"),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = question,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "یہ سوال پوچھیں",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FollowUpComposerCard(
    input: String,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onNewSearch: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("follow_up_composer_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "اسی موضوع پر مزید سوال پوچھیں",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("follow_up_input"),
                placeholder = {
                    Text(
                        text = "وضاحت، دلیل یا مختلف مذہب کا موقف پوچھیں…",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                trailingIcon = {
                    if (input.isNotEmpty()) {
                        IconButton(
                            onClick = { onInputChange("") },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = "تحریر صاف کریں"
                            )
                        }
                    }
                },
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSubmit() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onSubmit,
                    enabled = input.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("follow_up_send_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("جاری سوال بھیجیں", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onNewSearch,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("new_search_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("نئی بحث", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun CitationDetailDialog(
    passage: LibraryPassage,
    citationNumber: Int?,
    onOpenInReader: ((LibraryPassage) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val arabicFontSp = LocalArabicFontSizeSp.current
    var copied by remember { mutableStateOf(false) }
    val cleanPassage = remember(passage) { ScholarlyTextSanitizer.sanitizePassage(passage) }
    val (directPassageUrl, isExactPage) = remember(cleanPassage) {
        BookLinkSanitizer.resolveVerifiedBookOrPageUrl(
            source = cleanPassage.source,
            bookTitle = cleanPassage.bookTitle,
            fallbackUrl = cleanPassage.sourceUrl,
            volumeAndPage = cleanPassage.volumeAndPage
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (citationNumber != null) "مستند حوالہ #$citationNumber" else "اصل لائبریری ماخذ",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Text(
                        text = cleanPassage.source.urduName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(text = cleanPassage.bookTitle, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "مصنف: ${cleanPassage.author}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "حوالہ: ${cleanPassage.volumeAndPage} • ${cleanPassage.schoolOfThought}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(14.dp))
                if (cleanPassage.arabicSnippet.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = cleanPassage.arabicSnippet,
                            fontFamily = ArabicUthmanicFontFamily,
                            fontSize = (arabicFontSp + 2f).sp,
                            lineHeight = ((arabicFontSp + 2f) * 1.8f).sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Text(
                    text = cleanPassage.urduTranslation,
                    style = MaterialTheme.typography.bodyLarge
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenInReader != null) {
                        TextButton(onClick = { onOpenInReader(cleanPassage) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("صفحہ ریڈر میں")
                        }
                    }
                    if (BookLinkSanitizer.hasSpecificBookOrArticlePath(directPassageUrl)) {
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(directPassageUrl)))
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isExactPage) "مطلوبہ صفحہ کھولیں" else "تصدیق شدہ کتاب")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val fullCitation = "${cleanPassage.bookTitle} (${cleanPassage.author}، ${cleanPassage.volumeAndPage})\n${cleanPassage.arabicSnippet}\n${cleanPassage.urduTranslation}"
                            clipboard.setText(AnnotatedString(fullCitation))
                            copied = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "نقل کریں",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (copied) "کاپی ہو گیا" else "حوالہ کاپی کریں")
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("بند کریں")
                    }
                }
            }
        }
    }
}
