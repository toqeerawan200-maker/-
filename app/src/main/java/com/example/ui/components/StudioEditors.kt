package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.EditableSlide
import com.example.data.model.InfographicNode
import com.example.data.model.NotebookEditingHelper
import com.example.data.model.NotebookNote
import com.example.data.model.StudioArtifact
import com.example.data.model.StudioInfographicData
import com.example.data.model.StudioVisualTheme
import java.util.UUID

// ---------------------------------------------------------------------------
// 1. Rich Note Editor Pro (Extended toolbar + Undo/Redo + Live Stats + Preview)
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RichNoteEditorDialog(
    note: NotebookNote,
    onSave: (NotebookNote) -> Unit,
    onDuplicate: (NotebookNote) -> Unit,
    onDelete: (String) -> Unit,
    onConvertToSource: (NotebookNote) -> Unit,
    onShareText: (text: String, title: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(note.id) { mutableStateOf(note.title) }
    var bodyField by remember(note.id) { mutableStateOf(TextFieldValue(note.contentMarkdown)) }
    val undoStack = remember(note.id) { mutableStateListOf<String>() }
    val redoStack = remember(note.id) { mutableStateListOf<String>() }
    var previewMode by remember(note.id) { mutableStateOf(false) }
    val stats by remember(bodyField.text) {
        derivedStateOf { NotebookEditingHelper.countTextStats(bodyField.text) }
    }

    fun currentNote(): NotebookNote = note.copy(
        title = title.trim().ifBlank { "تحقیقی نوٹ" },
        contentMarkdown = bodyField.text,
        updatedAtMillis = System.currentTimeMillis()
    )

    fun pushUndo(previous: String) {
        if (undoStack.lastOrNull() != previous) {
            undoStack.add(previous)
            if (undoStack.size > 50) undoStack.removeAt(0)
            redoStack.clear()
        }
    }

    fun applyFormat(action: NotebookEditingHelper.FormatAction) {
        val prev = bodyField.text
        pushUndo(prev)
        val updated = NotebookEditingHelper.applyFormatting(
            currentText = prev,
            selectionStart = bodyField.selection.start,
            selectionEnd = bodyField.selection.end,
            action = action
        )
        bodyField = TextFieldValue(text = updated, selection = TextRange(updated.length))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("پرو نوٹ ایڈیٹر", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بند کریں")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { onShareText("${title.trim()}\n\n${bodyField.text}", title.trim()) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "شیئر کریں")
                        }
                        Button(
                            onClick = { onSave(currentNote()) },
                            modifier = Modifier.padding(end = 8.dp).testTag("note_editor_save_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("محفوظ")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("نوٹ کا عنوان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("note_editor_title_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !previewMode,
                        onClick = { previewMode = false },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("ترمیم") },
                        modifier = Modifier.testTag("note_edit_mode_chip")
                    )
                    FilterChip(
                        selected = previewMode,
                        onClick = { previewMode = true },
                        leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("پیش نظارہ") },
                        modifier = Modifier.testTag("note_preview_mode_chip")
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(bodyField.text)
                                bodyField = TextFieldValue(undoStack.removeAt(undoStack.lastIndex))
                            }
                        },
                        enabled = undoStack.isNotEmpty(),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("note_undo_button")
                    ) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "واپس (Undo)") }
                    IconButton(
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                undoStack.add(bodyField.text)
                                bodyField = TextFieldValue(redoStack.removeAt(redoStack.lastIndex))
                            }
                        },
                        enabled = redoStack.isNotEmpty(),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("note_redo_button")
                    ) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "دوبارہ (Redo)") }
                }

                if (!previewMode) {
                    MarkdownFormattingToolbar(onAction = ::applyFormat)
                    OutlinedTextField(
                        value = bodyField,
                        onValueChange = { next ->
                            if (next.text != bodyField.text) pushUndo(bodyField.text)
                            bodyField = next
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f).testTag("note_editor_body_input"),
                        placeholder = { Text("اپنے تحقیقی نکات، دلائل، جدول اور حوالہ جات یہاں لکھیں…") }
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp)
                        ) {
                            StructuredScholarlyAnswerBody(markdownText = bodyField.text)
                        }
                    }
                }

                LiveTextStatsBar(stats = stats)

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onConvertToSource(currentNote()) },
                        modifier = Modifier.testTag("note_convert_to_source_button")
                    ) {
                        Icon(Icons.Filled.LibraryAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("سورس بنائیں")
                    }
                    OutlinedButton(
                        onClick = { onDuplicate(currentNote()) },
                        modifier = Modifier.testTag("note_duplicate_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("کاپی")
                    }
                    TextButton(
                        onClick = { onDelete(note.id) },
                        modifier = Modifier.testTag("note_delete_button")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("حذف", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Slide Deck Studio Pro (Themes + Live 16:9 Preview + Layouts + Duplicate + Reorder)
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SlideDeckEditorDialog(
    artifact: StudioArtifact,
    onSave: (StudioArtifact) -> Unit,
    onSaveToNote: (title: String, markdown: String) -> Unit,
    onShareText: (text: String, title: String) -> Unit,
    onDismiss: () -> Unit
) {
    var deckTitle by remember(artifact.id) { mutableStateOf(artifact.title) }
    var slides by remember(artifact.id) {
        mutableStateOf(
            artifact.slides.ifEmpty {
                listOf(
                    EditableSlide(
                        id = "s_${UUID.randomUUID().toString().take(6)}",
                        title = "تعارف و پس منظر",
                        bullets = listOf("اہم نکتہ یہاں لکھیں"),
                        layoutType = "title"
                    )
                )
            }
        )
    }
    var activeThemeId by remember(artifact.id) {
        mutableStateOf(artifact.slides.firstOrNull()?.themeId ?: StudioVisualTheme.EMERALD.id)
    }
    val activeTheme = StudioVisualTheme.fromId(activeThemeId)

    fun buildUpdatedArtifact() = artifact.copy(
        title = deckTitle.trim().ifBlank { "تحقیقی سلائیڈز" },
        slides = slides.map { it.copy(themeId = activeThemeId) },
        contentMarkdown = NotebookEditingHelper.exportSlidesToMarkdown(deckTitle, slides),
        updatedAtMillis = System.currentTimeMillis()
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("سلائیڈز اسٹوڈیو (${slides.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "بند کریں")
                        }
                    },
                    actions = {
                        Button(
                            onClick = { onSave(buildUpdatedArtifact()) },
                            modifier = Modifier.padding(end = 8.dp).testTag("slides_save_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("محفوظ")
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "deck_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = deckTitle,
                            onValueChange = { deckTitle = it },
                            label = { Text("پریزنٹیشن کا عنوان") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "رنگ اور ڈیزائن تھیم",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        StudioThemeSelectorRow(
                            selectedThemeId = activeThemeId,
                            onSelectTheme = { picked ->
                                activeThemeId = picked.id
                                slides = slides.map { it.copy(themeId = picked.id) }
                            }
                        )
                    }
                }

                itemsIndexed(slides, key = { _, s -> s.id }) { idx, slide ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            // Top controls row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(50.dp)
                                ) {
                                    Text(
                                        text = "سلائیڈ ${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { slides = NotebookEditingHelper.moveSlide(slides, idx, idx - 1) },
                                        enabled = idx > 0,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) { Icon(Icons.Filled.ArrowUpward, contentDescription = "اوپر لے جائیں") }
                                    IconButton(
                                        onClick = { slides = NotebookEditingHelper.moveSlide(slides, idx, idx + 1) },
                                        enabled = idx < slides.lastIndex,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) { Icon(Icons.Filled.ArrowDownward, contentDescription = "نیچے لے جائیں") }
                                    IconButton(
                                        onClick = {
                                            slides = NotebookEditingHelper.duplicateSlide(
                                                slides = slides,
                                                index = idx,
                                                newId = "s_${UUID.randomUUID().toString().take(6)}"
                                            )
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("slide_duplicate_$idx")
                                    ) { Icon(Icons.Filled.ContentCopy, contentDescription = "سلائیڈ کی کاپی بنائیں") }
                                    IconButton(
                                        onClick = { if (slides.size > 1) slides = slides.filterIndexed { i, _ -> i != idx } },
                                        enabled = slides.size > 1,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "سلائیڈ حذف کریں",
                                            tint = if (slides.size > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                                        )
                                    }
                                }
                            }

                            // Live 16:9 Slide Canvas Preview
                            SlideLivePreviewCanvas(
                                slide = slide,
                                slideNumber = idx + 1,
                                totalSlides = slides.size,
                                theme = activeTheme
                            )

                            // Per-slide Layout Picker
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    "title" to "سرورق",
                                    "bullets" to "اہم نکات",
                                    "quote" to "اقتباس",
                                    "two_column" to "دو کالم"
                                ).forEach { (layoutId, label) ->
                                    FilterChip(
                                        selected = slide.layoutType == layoutId,
                                        onClick = {
                                            slides = slides.toMutableList().also { it[idx] = slide.copy(layoutType = layoutId) }
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = slide.title,
                                onValueChange = { next ->
                                    slides = slides.toMutableList().also { it[idx] = slide.copy(title = next) }
                                },
                                label = { Text("سلائیڈ کا عنوان") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = slide.bullets.joinToString("\n"),
                                onValueChange = { next ->
                                    slides = slides.toMutableList().also { it[idx] = slide.copy(bullets = next.lines()) }
                                },
                                label = { Text("نکات / عبارت (ہر لائن ایک نکتہ)") },
                                minLines = 3,
                                maxLines = 7,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = slide.citationLabel,
                                onValueChange = { next ->
                                    slides = slides.toMutableList().also { it[idx] = slide.copy(citationLabel = next) }
                                },
                                label = { Text("حوالہ (اختیاری)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = slide.speakerNote,
                                onValueChange = { next ->
                                    slides = slides.toMutableList().also { it[idx] = slide.copy(speakerNote = next) }
                                },
                                label = { Text("مقرر کے نوٹس (اختیاری)") },
                                minLines = 1,
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item(key = "slides_actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                slides = slides + EditableSlide(
                                    id = "s_${UUID.randomUUID().toString().take(6)}",
                                    title = "نئی سلائیڈ ${slides.size + 1}",
                                    bullets = listOf("اہم نکتہ"),
                                    layoutType = "bullets",
                                    themeId = activeThemeId
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("slides_add_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("نئی سلائیڈ شامل کریں")
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    val md = NotebookEditingHelper.exportSlidesToMarkdown(deckTitle, slides)
                                    onShareText(md, deckTitle)
                                }
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ایکسپورٹ / شیئر")
                            }
                            OutlinedButton(
                                onClick = {
                                    val md = NotebookEditingHelper.exportSlidesToMarkdown(deckTitle, slides)
                                    onSaveToNote(deckTitle, md)
                                }
                            ) {
                                Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("نوٹ میں محفوظ کریں")
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Infographic Studio Pro (Themes + 4 Layouts + Reorder/Duplicate + PNG Export)
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InfographicEditorDialog(
    artifact: StudioArtifact,
    isExporting: Boolean,
    onSave: (StudioArtifact) -> Unit,
    onExportPng: (StudioInfographicData) -> Unit,
    onSaveToNote: (title: String, markdown: String) -> Unit,
    onDismiss: () -> Unit
) {
    var data by remember(artifact.id) {
        mutableStateOf(
            artifact.infographic ?: StudioInfographicData(
                title = artifact.title,
                subtitle = "منتخب مستند سورسز کا بصری خلاصہ",
                keyTakeaway = "یہاں کلیدی تحقیقی نتیجہ درج کریں",
                layoutType = "comparison",
                nodes = listOf(
                    InfographicNode(title = "نکتہ اول", badge = "1", detail = "اہم تفصیل"),
                    InfographicNode(title = "نکتہ دوم", badge = "2", detail = "اہم تفصیل")
                ),
                themeId = StudioVisualTheme.EMERALD.id
            )
        )
    }

    fun toMarkdown(): String = buildString {
        appendLine("# ${data.title}")
        if (data.subtitle.isNotBlank()) appendLine("*${data.subtitle}*")
        appendLine()
        data.nodes.forEachIndexed { idx, node ->
            appendLine("### ${idx + 1}. ${node.title}")
            if (node.detail.isNotBlank()) appendLine(node.detail)
            if (node.badge.isNotBlank()) appendLine("> ${node.badge}")
            appendLine()
        }
        if (data.keyTakeaway.isNotBlank()) {
            appendLine("## کلیدی نتیجہ")
            appendLine(data.keyTakeaway)
        }
    }.trim()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("انفوگرافک اسٹوڈیو پرو", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "بند کریں")
                        }
                    },
                    actions = {
                        Button(
                            onClick = {
                                onSave(
                                    artifact.copy(
                                        title = data.title.ifBlank { artifact.title },
                                        infographic = data,
                                        contentMarkdown = toMarkdown(),
                                        updatedAtMillis = System.currentTimeMillis()
                                    )
                                )
                            },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("محفوظ")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InfographicPreviewCard(data = data)

                Text(
                    text = "تھیم کا انتخاب",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                StudioThemeSelectorRow(
                    selectedThemeId = data.themeId,
                    onSelectTheme = { picked -> data = data.copy(themeId = picked.id) }
                )

                Text(
                    text = "لے آؤٹ ڈیزائن",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "comparison" to "موازنہ کارڈز",
                        "flow" to "فلو چارٹ",
                        "pillars" to "بنیادی ستون",
                        "timeline" to "ٹائم لائن"
                    ).forEach { (id, label) ->
                        FilterChip(
                            selected = data.layoutType == id,
                            onClick = { data = data.copy(layoutType = id) },
                            label = { Text(label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onExportPng(data) },
                        enabled = !isExporting,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("infographic_export_png_button")
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isExporting) "تیاری…" else "PNG شیئر / سیو")
                    }
                    OutlinedButton(
                        onClick = { onSaveToNote(data.title, toMarkdown()) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("نوٹ")
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = data.title,
                    onValueChange = { data = data.copy(title = it) },
                    label = { Text("عنوان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = data.subtitle,
                    onValueChange = { data = data.copy(subtitle = it) },
                    label = { Text("ذیلی عنوان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = data.keyTakeaway,
                    onValueChange = { data = data.copy(keyTakeaway = it) },
                    label = { Text("کلیدی نتیجہ") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "بصری خانے (${data.nodes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                data.nodes.forEachIndexed { idx, node ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("خانہ ${idx + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { data = data.copy(nodes = NotebookEditingHelper.moveNode(data.nodes, idx, idx - 1)) },
                                        enabled = idx > 0,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) { Icon(Icons.Filled.ArrowUpward, contentDescription = "خانہ اوپر لے جائیں") }
                                    IconButton(
                                        onClick = { data = data.copy(nodes = NotebookEditingHelper.moveNode(data.nodes, idx, idx + 1)) },
                                        enabled = idx < data.nodes.lastIndex,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) { Icon(Icons.Filled.ArrowDownward, contentDescription = "خانہ نیچے لے جائیں") }
                                    IconButton(
                                        onClick = { data = data.copy(nodes = NotebookEditingHelper.duplicateNode(data.nodes, idx)) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) { Icon(Icons.Filled.ContentCopy, contentDescription = "خانہ کاپی کریں") }
                                    if (data.nodes.size > 1) {
                                        IconButton(
                                            onClick = {
                                                data = data.copy(nodes = data.nodes.filterIndexed { i, _ -> i != idx })
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف کریں", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = node.title,
                                onValueChange = { v ->
                                    data = data.copy(nodes = data.nodes.toMutableList().also { it[idx] = node.copy(title = v) })
                                },
                                label = { Text("سرخی") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = node.badge,
                                onValueChange = { v ->
                                    data = data.copy(nodes = data.nodes.toMutableList().also { it[idx] = node.copy(badge = v) })
                                },
                                label = { Text("مختصر بیج / تاریخ / حوالہ") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = node.detail,
                                onValueChange = { v ->
                                    data = data.copy(nodes = data.nodes.toMutableList().also { it[idx] = node.copy(detail = v) })
                                },
                                label = { Text("تفصیل") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        data = data.copy(
                            nodes = data.nodes + InfographicNode(
                                title = "نیا نکتہ ${data.nodes.size + 1}",
                                badge = "${data.nodes.size + 1}",
                                detail = "اہم تفصیل یہاں لکھیں"
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("نیا خانہ شامل کریں")
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Markdown Document Editor Pro (Study Guide, FAQ, Briefing Doc, Timeline)
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MarkdownArtifactEditorDialog(
    artifact: StudioArtifact,
    onSave: (StudioArtifact) -> Unit,
    onSaveToNote: (title: String, markdown: String) -> Unit,
    onShareText: (text: String, title: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(artifact.id) { mutableStateOf(artifact.title) }
    var bodyField by remember(artifact.id) { mutableStateOf(TextFieldValue(artifact.contentMarkdown)) }
    val undoStack = remember(artifact.id) { mutableStateListOf<String>() }
    val redoStack = remember(artifact.id) { mutableStateListOf<String>() }
    var editMode by remember(artifact.id) { mutableStateOf(false) }
    val stats by remember(bodyField.text) {
        derivedStateOf { NotebookEditingHelper.countTextStats(bodyField.text) }
    }

    fun pushUndo(previous: String) {
        if (undoStack.lastOrNull() != previous) {
            undoStack.add(previous)
            if (undoStack.size > 50) undoStack.removeAt(0)
            redoStack.clear()
        }
    }

    fun applyFormat(action: NotebookEditingHelper.FormatAction) {
        val prev = bodyField.text
        pushUndo(prev)
        val updated = NotebookEditingHelper.applyFormatting(
            currentText = prev,
            selectionStart = bodyField.selection.start,
            selectionEnd = bodyField.selection.end,
            action = action
        )
        bodyField = TextFieldValue(text = updated, selection = TextRange(updated.length))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(artifact.type.labelUrdu, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "بند کریں")
                        }
                    },
                    actions = {
                        Button(
                            onClick = {
                                onSave(
                                    artifact.copy(
                                        title = title.trim().ifBlank { artifact.type.labelUrdu },
                                        contentMarkdown = bodyField.text,
                                        updatedAtMillis = System.currentTimeMillis()
                                    )
                                )
                            },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("محفوظ")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("دستاویز کا عنوان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !editMode,
                        onClick = { editMode = false },
                        leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("پیش نظارہ") }
                    )
                    FilterChip(
                        selected = editMode,
                        onClick = { editMode = true },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("ترمیم") }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(bodyField.text)
                                bodyField = TextFieldValue(undoStack.removeAt(undoStack.lastIndex))
                            }
                        },
                        enabled = undoStack.isNotEmpty(),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "واپس (Undo)") }
                    IconButton(
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                undoStack.add(bodyField.text)
                                bodyField = TextFieldValue(redoStack.removeAt(redoStack.lastIndex))
                            }
                        },
                        enabled = redoStack.isNotEmpty(),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "دوبارہ (Redo)") }
                }

                if (editMode) {
                    MarkdownFormattingToolbar(onAction = ::applyFormat)
                    OutlinedTextField(
                        value = bodyField,
                        onValueChange = { next ->
                            if (next.text != bodyField.text) pushUndo(bodyField.text)
                            bodyField = next
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        label = { Text("متن") }
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp)
                        ) {
                            StructuredScholarlyAnswerBody(markdownText = bodyField.text)
                        }
                    }
                }

                LiveTextStatsBar(stats = stats)

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(onClick = { onShareText("${title.trim()}\n\n${bodyField.text}", title.trim()) }) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("شیئر / ایکسپورٹ")
                    }
                    OutlinedButton(onClick = { onSaveToNote(title.trim(), bodyField.text) }) {
                        Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("نوٹ میں محفوظ کریں")
                    }
                }
            }
        }
    }
}
