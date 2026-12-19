package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EditableSlide
import com.example.data.model.NotebookEditingHelper
import com.example.data.model.StudioInfographicData
import com.example.data.model.StudioVisualTheme
import com.example.data.model.TextStats

@Composable
fun MarkdownFormattingToolbar(
    onAction: (NotebookEditingHelper.FormatAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.HEADING_2) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_h2")
            ) { Text("H2", fontWeight = FontWeight.Bold) }
            TextButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.HEADING_3) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_h3")
            ) { Text("H3", fontWeight = FontWeight.SemiBold) }
            IconButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.BOLD) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_bold")
            ) { Icon(Icons.Filled.FormatBold, contentDescription = "جلی (Bold)") }
            IconButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.ITALIC) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_italic")
            ) { Icon(Icons.Filled.FormatItalic, contentDescription = "ترچھا (Italic)") }
            IconButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.BULLET) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_bullet")
            ) { Icon(Icons.Filled.FormatListBulleted, contentDescription = "بلٹ فہرست") }
            IconButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.NUMBERED_LIST) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_numbered")
            ) { Icon(Icons.Filled.FormatListNumbered, contentDescription = "نمبر شدہ فہرست") }
            IconButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.BLOCK_QUOTE) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_quote")
            ) { Icon(Icons.Filled.FormatQuote, contentDescription = "اقتباس") }
            IconButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.TABLE) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_table")
            ) { Icon(Icons.Filled.TableChart, contentDescription = "جدول شامل کریں") }
            IconButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.CITATION) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_citation")
            ) { Icon(Icons.Filled.MenuBook, contentDescription = "حوالہ شامل کریں") }
            IconButton(
                onClick = { onAction(NotebookEditingHelper.FormatAction.DIVIDER) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("fmt_divider")
            ) { Icon(Icons.Filled.HorizontalRule, contentDescription = "تقسیمی لکیر") }
        }
    }
}

@Composable
fun LiveTextStatsBar(
    stats: TextStats,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${stats.words} الفاظ",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "•",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            text = "${stats.chars} حروف",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "•",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            text = if (stats.readingMinutes > 0) "مطالعہ: ~${stats.readingMinutes} منٹ" else "خالی دستاویز",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioThemeSelectorRow(
    selectedThemeId: String,
    onSelectTheme: (StudioVisualTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        StudioVisualTheme.entries.forEach { theme ->
            val selected = selectedThemeId == theme.id
            FilterChip(
                selected = selected,
                onClick = { onSelectTheme(theme) },
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(theme.bgStartArgb))
                            .padding(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Color(theme.accentArgb))
                        )
                    }
                },
                label = { Text(theme.labelUrdu, style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(theme.bgStartArgb).copy(alpha = 0.14f)
                )
            )
        }
    }
}

/**
 * Live 16:9 rendered slide preview canvas matching the selected theme and layout.
 */
@Composable
fun SlideLivePreviewCanvas(
    slide: EditableSlide,
    slideNumber: Int,
    totalSlides: Int,
    theme: StudioVisualTheme,
    modifier: Modifier = Modifier
) {
    val bgStart = Color(theme.bgStartArgb)
    val bgEnd = Color(theme.bgEndArgb)
    val accent = Color(theme.accentArgb)
    val onBg = Color(theme.onBgArgb)
    val cardBg = Color(theme.cardBgArgb)
    val onCard = Color(theme.onCardArgb)
    val mutedOnBg = onBg.copy(alpha = 0.85f)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.8f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(bgStart, bgEnd)))
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "الجامع • سلائیڈ $slideNumber از $totalSlides",
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = accent.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Text(
                            text = when (slide.layoutType) {
                                "title" -> "سرورق"
                                "quote" -> "اقتباس"
                                "two_column" -> "دو کالم"
                                else -> "نکات"
                            },
                            color = if (theme.isDark) accent else onBg,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // Main content tailored by layout
                val activeBullets = slide.bullets.filter { it.isNotBlank() }
                when (slide.layoutType) {
                    "title" -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(2.5.dp)
                                    .background(accent, RoundedCornerShape(50.dp))
                            )
                            Text(
                                text = slide.title.ifBlank { "پریزنٹیشن کا عنوان" },
                                color = onBg,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            activeBullets.firstOrNull()?.let { sub ->
                                Text(
                                    text = sub,
                                    color = mutedOnBg,
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    "quote" -> {
                        Surface(
                            color = cardBg.copy(alpha = if (theme.isDark) 0.14f else 0.9f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = slide.title.ifBlank { "مستند اقتباس" },
                                    color = accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "«${activeBullets.joinToString(" ").ifBlank { "یہاں اہم عبارت یا قول درج کریں" }}»",
                                    color = if (theme.isDark) onBg else onCard,
                                    fontSize = 12.sp,
                                    fontStyle = FontStyle.Italic,
                                    lineHeight = 17.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    "two_column" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = slide.title.ifBlank { "تقابلی جائزہ" },
                                color = accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val mid = (activeBullets.size + 1) / 2
                            val col1 = activeBullets.take(mid)
                            val col2 = activeBullets.drop(mid)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(col1, col2).forEach { col ->
                                    Surface(
                                        color = cardBg.copy(alpha = if (theme.isDark) 0.12f else 0.85f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(7.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            col.take(3).forEach { b ->
                                                Text(
                                                    text = "• $b",
                                                    color = if (theme.isDark) onBg else onCard,
                                                    fontSize = 10.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (col.isEmpty()) {
                                                Text("—", color = mutedOnBg, fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = slide.title.ifBlank { "سلائیڈ عنوان" },
                                color = accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            activeBullets.take(4).forEach { bullet ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 5.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(accent)
                                    )
                                    Text(
                                        text = bullet,
                                        color = onBg,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Footer citation line
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = slide.citationLabel.ifBlank { "مستند سورسز پر مبنی خلاصہ" },
                        color = mutedOnBg,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(2.dp)
                            .background(accent)
                    )
                }
            }
        }
    }
}

@Composable
fun InfographicPreviewCard(
    data: StudioInfographicData,
    modifier: Modifier = Modifier
) {
    val theme = StudioVisualTheme.fromId(data.themeId)
    val bgStart = Color(theme.bgStartArgb)
    val bgEnd = Color(theme.bgEndArgb)
    val accent = Color(theme.accentArgb)
    val cardBg = Color(theme.cardBgArgb)
    val onBg = Color(theme.onBgArgb)
    val onCard = Color(theme.onCardArgb)
    val onCardMuted = Color(theme.onCardMutedArgb)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.85f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(bgStart, bgEnd)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = data.title.ifBlank { "تحقیقی انفوگرافک" },
                    color = accent,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                if (data.subtitle.isNotBlank()) {
                    Text(
                        text = data.subtitle,
                        color = onBg.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
            }

            when (data.layoutType) {
                "flow" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.nodes.forEachIndexed { idx, node ->
                            Surface(
                                color = cardBg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(bgEnd),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("${idx + 1}", color = accent, fontWeight = FontWeight.Bold)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(node.title, color = onCard, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                                        if (node.detail.isNotBlank()) {
                                            Text(node.detail, color = onCardMuted, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                            if (idx < data.nodes.lastIndex) {
                                Text(
                                    text = "▼",
                                    color = accent,
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                )
                            }
                        }
                    }
                }

                "timeline" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        data.nodes.forEachIndexed { idx, node ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            color = if (theme.isDark) bgStart else Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (idx < data.nodes.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(18.dp)
                                                .background(accent.copy(alpha = 0.7f))
                                        )
                                    }
                                }
                                Surface(
                                    color = cardBg,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        if (node.badge.isNotBlank()) {
                                            Text(
                                                text = node.badge,
                                                color = onCard.copy(alpha = 0.8f),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = node.title,
                                            color = onCard,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        if (node.detail.isNotBlank()) {
                                            Text(
                                                text = node.detail,
                                                color = onCardMuted,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    val rows = data.nodes.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { node ->
                                    Surface(
                                        color = cardBg,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(11.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (node.badge.isNotBlank()) {
                                                Text(
                                                    text = node.badge,
                                                    color = onCard.copy(alpha = 0.85f),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Text(
                                                text = node.title,
                                                color = onCard,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            if (node.detail.isNotBlank()) {
                                                Text(
                                                    text = node.detail,
                                                    color = onCardMuted,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                    }
                                }
                                if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (data.keyTakeaway.isNotBlank()) {
                Surface(
                    color = accent.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "خلاصہ: ${data.keyTakeaway}",
                        color = onBg,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}
