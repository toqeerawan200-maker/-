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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.model.BookCategory
import com.example.data.model.CitationClaim
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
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
                            text = "الباحث علمی ریسرچ",
                            fontFamily = UrduNastaliqFontFamily,
                            fontSize = 24.sp,
                            color = Color.White
                        )
                        Text(
                            text = "الجامع • مکتبہ شاملہ • التراث • عقائد و علمِ کلام",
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
    onCitationClick: (CitationClaim) -> Unit,
    onPassageClick: (LibraryPassage) -> Unit,
    onOpenInReader: (LibraryPassage) -> Unit,
    onOpenAudioStudio: () -> Unit,
    onOpenVideoStudio: () -> Unit,
    onNewSearch: () -> Unit
) {
    val context = LocalContext.current
    val arabicFontSp = LocalArabicFontSizeSp.current
    var groupBySchool by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

        // Studio Action Buttons (Audio & Video)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onOpenAudioStudio,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("generate_audio_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("آڈیو تیار کریں", style = MaterialTheme.typography.labelLarge)
            }

            Button(
                onClick = onOpenVideoStudio,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("generate_video_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.MovieCreation,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("ویڈیو بنائیں", style = MaterialTheme.typography.labelLarge)
            }
        }

        // Single Unified Scholarly Answer Card
        val clipboard = LocalClipboardManager.current
        var fullAnswerCopied by remember { mutableStateOf(false) }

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
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "مستند علمی جواب و تحقیقی تجزیہ",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = VerifiedBadgeBg,
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = VerifiedBadgeText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${result.claims.size} حوالہ جات",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VerifiedBadgeText
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val cleanBody = StructuredAnswerFormatter.stripTrailingReferencesSection(cohesiveEssay)
                                val fullText = buildString {
                                    appendLine(cleanBody)
                                    appendLine()
                                    appendLine("— ترتیب وار مستند حوالہ جات —")
                                    result.claims.sortedBy { it.citationNumber }.forEach { c ->
                                        val p = c.passage
                                        val directUrl = BookLinkSanitizer.buildDirectBookQueryUrl(p.source, p.bookTitle, p.sourceUrl)
                                        appendLine("${c.citationNumber}. ${p.bookTitle} (${p.author}، ${p.volumeAndPage}) — $directUrl")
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

                HorizontalDivider(color = GoldHighlight.copy(alpha = 0.45f))

                val bodyEssayForDisplay = remember(cohesiveEssay) {
                    StructuredAnswerFormatter.stripTrailingReferencesSection(cohesiveEssay)
                }

                // Structured Urdu headings, bullet points, distinctions inside unified card
                StructuredScholarlyAnswerBody(
                    markdownText = bodyEssayForDisplay,
                    modifier = Modifier.fillMaxWidth()
                )

                // Classical Arabic primary texts section within the same unified card
                val arabicClaims = result.claims.filter { it.passage.arabicSnippet.isNotBlank() }
                if (arabicClaims.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Text(
                        text = "اصل عربی نصوص و مستند شواہد",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            arabicClaims.forEachIndexed { idx, claim ->
                                val p = claim.passage
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onCitationClick(claim) },
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = p.arabicSnippet,
                                        fontFamily = ArabicUthmanicFontFamily,
                                        fontSize = (arabicFontSp + 1f).sp,
                                        lineHeight = ((arabicFontSp + 1f) * 1.85f).sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "[${claim.citationNumber}] ${p.bookTitle} • ${p.volumeAndPage}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (idx < arabicClaims.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                }
                            }
                        }
                    }
                }

                // Unified, Ordered Bibliography & Direct Verified Book-Page Links at the end of the answer
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Text(
                    text = "ترتیب وار مستند حوالہ جات اور متعلقہ لائبریری صفحات",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                val orderedClaims = remember(result.claims) {
                    result.claims.sortedBy { it.citationNumber }
                }
                orderedClaims.forEach { claim ->
                    val p = claim.passage
                    val directCitationUrl = remember(p) {
                        BookLinkSanitizer.buildDirectBookQueryUrl(p.source, p.bookTitle, p.sourceUrl)
                    }
                    val compactPath = remember(directCitationUrl) {
                        BookLinkSanitizer.compactHostPathLabel(directCitationUrl)
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ordered_citation_card_${claim.citationNumber}"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${claim.citationNumber}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = p.bookTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "مصنف: ${p.author}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "حوالہ: ${p.volumeAndPage} • مکتبہ: ${p.source.urduName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (BookLinkSanitizer.hasSpecificBookOrArticlePath(directCitationUrl)) {
                                Text(
                                    text = compactPath,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(directCitationUrl)))
                                        }
                                    },
                                    modifier = Modifier.testTag("citation_direct_link_${claim.citationNumber}"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "متعلقہ لائبریری میں کتاب کا صفحہ کھولیں",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${p.source.urduName} میں کتاب کا صفحہ کھولیں",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }

                                AssistChip(
                                    onClick = { onCitationClick(claim) },
                                    modifier = Modifier.testTag("citation_badge_${claim.citationNumber}"),
                                    label = { Text("تفصیل و عربی عبارت", style = MaterialTheme.typography.labelMedium) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.AutoStories,
                                            contentDescription = "حوالہ کی تفصیل",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Google Search Grounding Attributions
        if (result.groundingWebLinks.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = "گوگل سرچ گراؤنڈنگ",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "لائیو گوگل سرچ گراؤنڈنگ ویب ذرائع",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                        overflow = TextOverflow.Ellipsis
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
            }
        }

        // Cross-Reference Grouping Section
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "کراس ریفرنس درجہ بندی",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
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
        }

        val groupedMap = if (groupBySchool) result.groupedBySchool else result.groupedByBook
        groupedMap.forEach { (groupTitle, passages) ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.LibraryBooks,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$groupTitle (${passages.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    passages.forEach { passage ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPassageClick(passage) }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${passage.source.urduName} • ${passage.volumeAndPage}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = passage.author,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "مکمل عبارت دیکھیں",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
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
                        text = passage.source.urduName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(text = passage.bookTitle, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "مصنف: ${passage.author}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "حوالہ: ${passage.volumeAndPage} • ${passage.schoolOfThought}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = passage.arabicSnippet,
                        fontFamily = ArabicUthmanicFontFamily,
                        fontSize = (arabicFontSp + 2f).sp,
                        lineHeight = ((arabicFontSp + 2f) * 1.8f).sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = passage.urduTranslation,
                    style = MaterialTheme.typography.bodyLarge
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenInReader != null) {
                        TextButton(onClick = { onOpenInReader(passage) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ریڈر میں کھولیں")
                        }
                    }
                    val directPassageUrl = remember(passage) {
                        BookLinkSanitizer.buildDirectBookQueryUrl(passage.source, passage.bookTitle, passage.sourceUrl)
                    }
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
                        Text("براہِ راست کتاب کھولیں")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val fullCitation = "${passage.bookTitle} (${passage.author}، ${passage.volumeAndPage})\n${passage.arabicSnippet}\n${passage.urduTranslation}"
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
