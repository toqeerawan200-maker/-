package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.NotebookNote
import com.example.data.model.StudioArtifact
import com.example.data.model.StudioArtifactType
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.VerifiedBadgeBg
import com.example.ui.theme.VerifiedBadgeText

@Composable
fun StudioTabScreen(
    selectedSourceCount: Int,
    totalSourceCount: Int,
    generatingType: StudioArtifactType?,
    artifacts: List<StudioArtifact>,
    notes: List<NotebookNote>,
    hasLastResearchResult: Boolean,
    onOpenSourcesTab: () -> Unit,
    onGenerateArtifact: (StudioArtifactType, String) -> Unit,
    onOpenArtifact: (StudioArtifact) -> Unit,
    onDeleteArtifact: (String) -> Unit,
    onOpenNewNote: () -> Unit,
    onOpenNote: (NotebookNote) -> Unit,
    onDuplicateNote: (NotebookNote) -> Unit,
    onDeleteNote: (String) -> Unit,
    onOpenAudioStudio: () -> Unit,
    onOpenVideoStudio: () -> Unit
) {
    var topicHint by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Selected Sources Chip
        item(key = "studio_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "اسٹوڈیو و نوٹس",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "منتخب سورسز سے سلائیڈز، انفوگرافک اور نوٹس تیار کریں",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    onClick = onOpenSourcesTab,
                    color = VerifiedBadgeBg,
                    shape = RoundedCornerShape(50.dp),
                    border = BorderStroke(1.dp, VerifiedBadgeText.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("studio_sources_badge")
                ) {
                    Text(
                        text = "$selectedSourceCount / $totalSourceCount سورسز",
                        style = MaterialTheme.typography.labelMedium,
                        color = VerifiedBadgeText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Optional Topic Focus Input
        item(key = "studio_topic_input") {
            OutlinedTextField(
                value = topicHint,
                onValueChange = { topicHint = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_topic_hint_input"),
                label = { Text("موضوع یا فوکس (اختیاری)") },
                placeholder = { Text("مثلاً: نمازِ جنازہ کے احکام، واجب اور فرض کا فرق…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        }

        // 2×3 Studio Generator Grid
        item(key = "studio_grid") {
            val rows = StudioArtifactType.entries.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { type ->
                            val isGeneratingThis = generatingType == type
                            StudioGeneratorTile(
                                type = type,
                                isLoading = isGeneratingThis,
                                enabled = generatingType == null && selectedSourceCount > 0,
                                onClick = { onGenerateArtifact(type, topicHint.trim()) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (selectedSourceCount == 0) {
            item(key = "studio_no_sources_hint") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "مواد بنانے کے لیے کم از کم ایک سورس منتخب کریں",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = onOpenSourcesTab) {
                            Text("سورسز کھولیں")
                        }
                    }
                }
            }
        }

        // Audio / Video Studio Quick Row
        item(key = "studio_media_row") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                ),
                border = BorderStroke(1.dp, GoldHighlight.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "آڈیو و ویڈیو اسٹوڈیو (آخری تحقیقی جواب سے)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenAudioStudio,
                            enabled = hasLastResearchResult,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("studio_audio_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("آڈیو خلاصہ")
                        }
                        OutlinedButton(
                            onClick = onOpenVideoStudio,
                            enabled = hasLastResearchResult,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("studio_video_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ویڈیو لیکچر")
                        }
                    }
                    if (!hasLastResearchResult) {
                        Text(
                            text = "آڈیو یا ویڈیو لیکچر تیار کرنے کے لیے پہلے «تحقیق» ٹیب میں کوئی سوال تلاش کریں۔",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Saved Studio Artifacts
        item(key = "studio_artifacts_header") {
            Text(
                text = "تیار شدہ اسٹوڈیو مواد (${artifacts.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (artifacts.isEmpty()) {
            item(key = "studio_artifacts_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "ابھی کوئی سلائیڈ ڈیک، انفوگرافک یا گائیڈ تیار نہیں ہوا۔ اوپر کسی کارڈ پر کلک کریں۔",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(artifacts, key = { "art_${it.id}" }) { artifact ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenArtifact(artifact) }
                        .testTag("studio_artifact_card_${artifact.id}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = studioTypeIcon(artifact.type),
                                    contentDescription = artifact.type.labelUrdu,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artifact.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${artifact.type.labelUrdu} • ${artifact.selectedSourceCount} سورسز" +
                                    if (artifact.slides.isNotEmpty()) " • ${artifact.slides.size} سلائیڈز" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDeleteArtifact(artifact.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "حذف کریں",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Saved Notes Section
        item(key = "studio_notes_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "میرے نوٹس (${notes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Button(
                    onClick = onOpenNewNote,
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("studio_new_note_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("نیا نوٹ")
                }
            }
        }

        if (notes.isEmpty()) {
            item(key = "studio_notes_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "تحقیقی جوابات کو «نوٹ میں محفوظ کریں» سے یہاں لا کر ایڈٹ کریں یا نیا نوٹ لکھیں۔",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(notes, key = { "note_${it.id}" }) { note ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenNote(note) }
                        .testTag("studio_note_card_${note.id}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldHighlight.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.NoteAlt,
                            contentDescription = "نوٹ",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = note.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = note.contentMarkdown.replace(Regex("[#>*_]"), "").trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onDuplicateNote(note) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = "کاپی بنائیں",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteNote(note.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "نوٹ حذف کریں",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "studio_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StudioGeneratorTile(
    type: StudioArtifactType,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(114.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("studio_gen_${type.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isLoading) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isLoading) 1.5.dp else 1.dp,
            color = if (isLoading) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = studioTypeIcon(type),
                                contentDescription = type.labelUrdu,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isLoading) "تیار ہو رہا ہے…" else type.labelUrdu,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = type.subtitleUrdu,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun studioTypeIcon(type: StudioArtifactType): ImageVector = when (type) {
    StudioArtifactType.SLIDE_DECK -> Icons.Filled.Slideshow
    StudioArtifactType.INFOGRAPHIC -> Icons.Filled.Insights
    StudioArtifactType.STUDY_GUIDE -> Icons.Filled.MenuBook
    StudioArtifactType.FAQ -> Icons.Filled.QuestionAnswer
    StudioArtifactType.BRIEFING_DOC -> Icons.AutoMirrored.Filled.Article
    StudioArtifactType.TIMELINE -> Icons.Filled.Timeline
}
