package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ToggleOff
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.connectors.ScholarlyTextSanitizer
import com.example.data.model.BookCategory
import com.example.data.model.BookFormat
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryBookItem
import com.example.data.model.LibraryPassage
import com.example.ui.theme.ArabicUthmanicFontFamily
import com.example.ui.theme.LocalArabicFontSizeSp
import com.example.ui.theme.VerifiedBadgeBg
import com.example.ui.theme.VerifiedBadgeText

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourcesManagerTab(
    connectorStatuses: List<ConnectorStatus>,
    books: List<LibraryBookItem>,
    passages: List<LibraryPassage>,
    libraryImportStatus: String?,
    isImportingBook: Boolean = false,
    onToggleBookSelected: (LibraryBookItem) -> Unit,
    onSelectAllBooks: () -> Unit,
    onDeselectAllBooks: () -> Unit,
    onRenameBook: (LibraryBookItem, String) -> Unit,
    onAddWebsiteUrlSource: (url: String, title: String, category: BookCategory) -> Unit,
    onAddPastedTextSource: (title: String, content: String, author: String, category: BookCategory) -> Unit,
    onOpenBook: (LibraryBookItem) -> Unit,
    onDeleteBook: (LibraryBookItem) -> Unit,
    onImportBookUri: (Uri) -> Unit,
    onPassageClick: (LibraryPassage) -> Unit
) {
    val arabicFontSp = LocalArabicFontSizeSp.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<BookCategory?>(null) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var bookToRename by remember { mutableStateOf<LibraryBookItem?>(null) }
    var bookToDelete by remember { mutableStateOf<LibraryBookItem?>(null) }

    // Exclude link-only online placeholder books so Sources lists only clean readable/indexed sources
    val cleanBooks = remember(books) {
        books
            .filterNot { it.id.startsWith("online_") }
            .map { ScholarlyTextSanitizer.sanitizeBook(it) }
    }
    val selectedCount = remember(cleanBooks) { cleanBooks.count { it.isSelected } }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportBookUri(uri)
        }
    }

    val filteredBooks = remember(cleanBooks, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        cleanBooks.filter { book ->
            val catOk = selectedCategory == null || book.category == selectedCategory
            val qOk = q.isEmpty() ||
                book.title.lowercase().contains(q) ||
                book.author.lowercase().contains(q) ||
                book.schoolOfThought.lowercase().contains(q)
            catOk && qOk
        }
    }

    val filteredPassages = remember(passages, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty() && selectedCategory == null) emptyList()
        else passages.map { ScholarlyTextSanitizer.sanitizePassage(it) }.filter { p ->
            val catOk = selectedCategory == null || p.category == selectedCategory
            val qOk = q.isEmpty() ||
                p.bookTitle.lowercase().contains(q) ||
                p.author.lowercase().contains(q) ||
                p.arabicSnippet.lowercase().contains(q) ||
                p.urduTranslation.lowercase().contains(q)
            catOk && qOk
        }.take(20)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Selected Counter Badge
        item(key = "sources_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "سورسز",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "صرف فعال (آن) سورسز ہی تحقیق اور اسٹوڈیو میں استعمال ہوں گے",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = VerifiedBadgeBg,
                    shape = RoundedCornerShape(50.dp),
                    border = BorderStroke(1.dp, VerifiedBadgeText.copy(alpha = 0.25f)),
                    modifier = Modifier.testTag("sources_count_badge")
                ) {
                    Text(
                        text = "$selectedCount / ${cleanBooks.size} فعال",
                        style = MaterialTheme.typography.labelLarge,
                        color = VerifiedBadgeText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // NotebookLM-style 3 Distinct Add Options Card (Website URL, Files/Books, Pasted Text)
        item(key = "sources_actions_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "نیا سورس شامل کریں",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showUrlDialog = true },
                            enabled = !isImportingBook,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("add_website_url_source_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ویب لنک", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        FilledTonalButton(
                            onClick = {
                                documentPickerLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/epub+zip",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "application/vnd.oasis.opendocument.text",
                                        "application/json",
                                        "text/plain",
                                        "text/html",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !isImportingBook,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_book_document_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Filled.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("فائل / کتاب", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = { showPasteDialog = true },
                            enabled = !isImportingBook,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("paste_text_source_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("متن پیسٹ", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(
                            onClick = onSelectAllBooks,
                            modifier = Modifier.testTag("sources_select_all_chip"),
                            leadingIcon = {
                                Icon(Icons.Filled.ToggleOn, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            label = { Text("سب آن") }
                        )
                        AssistChip(
                            onClick = onDeselectAllBooks,
                            modifier = Modifier.testTag("sources_deselect_all_chip"),
                            leadingIcon = {
                                Icon(Icons.Filled.ToggleOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            label = { Text("سب آف") }
                        )
                    }

                    if (isImportingBook) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    libraryImportStatus?.let { status ->
                        Text(
                            text = ScholarlyTextSanitizer.cleanProseText(status).ifBlank { status },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Local Search inside added/indexed Sources & Passages
        item(key = "sources_search") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input"),
                placeholder = { Text("اپنے سورسز یا اقتباسات میں تلاش کریں…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "تلاش") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Clear, contentDescription = "صاف کریں")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        }

        // Category Filter Chips
        item(key = "sources_categories") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("تمام") }
                )
                BookCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.urduName) }
                    )
                }
            }
        }

        // Sources List Header
        item(key = "sources_list_label") {
            val activeConnectors = connectorStatuses.count { it.isConnected }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "آپ کے سورسز (${filteredBooks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (connectorStatuses.isNotEmpty()) {
                    Text(
                        text = "$activeConnectors متصل علمی ذرائع",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (filteredBooks.isEmpty()) {
            item(key = "sources_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("اس تلاش کے مطابق کوئی سورس نہیں ملا", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "اوپر بٹنوں سے ویب لنک، لوکل فائل/کتاب (PDF, EPUB, DOCX, TXT) یا پیسٹ شدہ متن شامل کریں۔",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredBooks, key = { it.id }) { book ->
                SourceItemCard(
                    book = book,
                    onToggleSelected = { onToggleBookSelected(book) },
                    onOpenReader = { onOpenBook(book) },
                    onRename = { bookToRename = book },
                    onDelete = { bookToDelete = book }
                )
            }
        }

        // Indexed Passage Hits when searching locally
        if (filteredPassages.isNotEmpty()) {
            item(key = "sources_passages_header") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "متعلقہ اقتباسات (${filteredPassages.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(filteredPassages, key = { "passage_${it.id}" }) { passage ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPassageClick(passage) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = passage.bookTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = passage.volumeAndPage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (passage.arabicSnippet.isNotBlank()) {
                            Text(
                                text = passage.arabicSnippet,
                                fontFamily = ArabicUthmanicFontFamily,
                                fontSize = (arabicFontSp - 1f).sp,
                                lineHeight = ((arabicFontSp - 1f) * 1.7f).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (passage.urduTranslation.isNotBlank()) {
                            Text(
                                text = passage.urduTranslation,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item(key = "sources_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showUrlDialog) {
        AddWebsiteUrlSourceDialog(
            onConfirm = { url, title, category ->
                onAddWebsiteUrlSource(url, title, category)
                showUrlDialog = false
            },
            onDismiss = { showUrlDialog = false }
        )
    }

    if (showPasteDialog) {
        PasteTextSourceDialog(
            onConfirm = { title, content, author, category ->
                onAddPastedTextSource(title, content, author, category)
                showPasteDialog = false
            },
            onDismiss = { showPasteDialog = false }
        )
    }

    bookToRename?.let { book ->
        RenameSourceDialog(
            currentTitle = book.title,
            onConfirm = { newTitle ->
                onRenameBook(book, newTitle)
                bookToRename = null
            },
            onDismiss = { bookToRename = null }
        )
    }

    bookToDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            title = { Text("سورس حذف کریں؟") },
            text = { Text("کیا آپ واقعی «${book.title}» کو سورسز سے حذف کرنا چاہتے ہیں؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBook(book)
                        bookToDelete = null
                    }
                ) { Text("حذف کریں") }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }) { Text("منسوخ") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceItemCard(
    book: LibraryBookItem,
    onToggleSelected: () -> Unit,
    onOpenReader: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val canDelete = book.format != BookFormat.CORPUS
    val formatLabel = when (book.format) {
        BookFormat.PDF -> "PDF"
        BookFormat.EPUB -> "EPUB"
        BookFormat.DOCX -> "DOCX"
        BookFormat.JSON -> "JSON"
        BookFormat.TEXT -> "TXT / دستاویز"
        BookFormat.URL -> "ویب لنک"
        BookFormat.PASTE -> "پیسٹ شدہ متن"
        BookFormat.NOTE -> "تحقیقی نوٹ"
        BookFormat.CORPUS -> "محفوظ کتاب"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_card_${book.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (book.isSelected) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        ),
        border = BorderStroke(
            width = if (book.isSelected) 1.2.dp else 1.dp,
            color = if (book.isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (book.isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${book.author} • ${book.category.urduName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = formatLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            color = if (book.isSelected) VerifiedBadgeBg else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (book.isSelected) "فعال" else "غیر فعال",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (book.isSelected) VerifiedBadgeText else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (book.totalPages > 0) {
                            Text(
                                text = "${book.totalPages} صفحات",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }

                Switch(
                    checked = book.isSelected,
                    onCheckedChange = { onToggleSelected() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics {
                            contentDescription = if (book.isSelected) {
                                "${book.title} بند کریں"
                            } else {
                                "${book.title} فعال کریں"
                            }
                        }
                        .testTag("source_toggle_${book.id}")
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(
                    onClick = onOpenReader,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("source_preview_${book.id}")
                ) {
                    Icon(
                        imageVector = if (book.format == BookFormat.CORPUS) {
                            Icons.Filled.Visibility
                        } else {
                            Icons.AutoMirrored.Filled.MenuBook
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("دیکھیں", maxLines = 1)
                }

                Spacer(modifier = Modifier.weight(1f))

                IconButton(
                    onClick = onRename,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("source_rename_${book.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "نام بدلیں",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("source_delete_${book.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "سورس حذف کریں",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddWebsiteUrlSourceDialog(
    onConfirm: (url: String, title: String, category: BookCategory) -> Unit,
    onDismiss: () -> Unit
) {
    var urlInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(BookCategory.FIQH) }

    val trimmedUrl = urlInput.trim()
    val isValidUrl = remember(trimmedUrl) {
        trimmedUrl.length > 6 && (
            trimmedUrl.startsWith("https://", ignoreCase = true) ||
                trimmedUrl.startsWith("http://", ignoreCase = true) ||
                (!trimmedUrl.contains(" ") && trimmedUrl.contains("."))
            )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ویب سائٹ لنک (URL) شامل کریں") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "ایپ صفحے کا متن حاصل کر کے خودکار طور پر انڈیکس کرے گی اور ایپ کے اندر کھولنے کے قابل بنائے گی۔",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("ویب سائٹ یا مضمون کا URL") },
                    placeholder = { Text("https://example.com/article") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("url_source_input")
                )
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("عنوان (اختیاری)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("url_source_title_input")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BookCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.urduName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(trimmedUrl, titleInput.trim(), category) },
                enabled = isValidUrl,
                modifier = Modifier.testTag("url_source_confirm_button")
            ) {
                Text("حاصل اور شامل کریں")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("منسوخ") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PasteTextSourceDialog(
    onConfirm: (title: String, content: String, author: String, category: BookCategory) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(BookCategory.FIQH) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("متن بطور سورس شامل کریں") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("سورس کا عنوان") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_source_title_input")
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("مصنف / ماخذ (اختیاری)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BookCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.urduName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("عربی یا اردو متن یہاں پیسٹ کریں") },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_source_content_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title.trim().ifBlank { "پیسٹ شدہ تحقیقی متن" },
                        content.trim(),
                        author.trim().ifBlank { "پیسٹ شدہ متن" },
                        category
                    )
                },
                enabled = content.trim().isNotEmpty(),
                modifier = Modifier.testTag("paste_source_confirm_button")
            ) {
                Text("شامل اور انڈیکس کریں")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("منسوخ") }
        }
    )
}

@Composable
private fun RenameSourceDialog(
    currentTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(currentTitle) { mutableStateOf(currentTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("سورس کا نام تبدیل کریں") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("نیا نام") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_source_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(draft.trim()) },
                enabled = draft.trim().isNotEmpty(),
                modifier = Modifier.testTag("rename_source_confirm_button")
            ) {
                Text("محفوظ کریں")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("منسوخ") }
        }
    )
}
