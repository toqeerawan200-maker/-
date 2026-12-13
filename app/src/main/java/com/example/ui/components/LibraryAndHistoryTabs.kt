package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ResearchHistoryEntity
import com.example.data.model.BookCategory
import com.example.data.model.BookFormat
import com.example.data.model.CatalogSearchHit
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryBookItem
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.ui.theme.ArabicUthmanicFontFamily
import com.example.ui.theme.LocalArabicFontSizeSp
import com.example.ui.theme.VerifiedBadgeBg
import com.example.ui.theme.VerifiedBadgeText
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibrariesCatalogView(
    connectorStatuses: List<ConnectorStatus>,
    books: List<LibraryBookItem>,
    passages: List<LibraryPassage>,
    libraryImportStatus: String?,
    isImportingBook: Boolean = false,
    catalogSearchHits: List<CatalogSearchHit> = emptyList(),
    isSearchingCatalog: Boolean = false,
    onSearchOnlineCatalog: (String) -> Unit = {},
    onClearCatalogSearch: () -> Unit = {},
    onOpenCatalogHitInReader: (CatalogSearchHit) -> Unit = {},
    onOpenBook: (LibraryBookItem) -> Unit,
    onOpenBookInLibrary: (LibraryBookItem) -> Unit = {},
    onDeleteBook: (LibraryBookItem) -> Unit,
    onImportBookUri: (Uri) -> Unit,
    onPassageClick: (LibraryPassage) -> Unit
) {
    val context = LocalContext.current
    val arabicFontSp = LocalArabicFontSizeSp.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<BookCategory?>(null) }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportBookUri(uri)
        }
    }

    val filteredBooks = remember(books, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        books.filter { book ->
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
        passages.filter { p ->
            val catOk = selectedCategory == null || p.category == selectedCategory
            val qOk = q.isEmpty() ||
                p.bookTitle.lowercase().contains(q) ||
                p.author.lowercase().contains(q) ||
                p.arabicSnippet.lowercase().contains(q) ||
                p.urduTranslation.lowercase().contains(q)
            catOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "lib_header") {
            Text(
                text = "کتب خانہ و متصل ذخائر",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Document Import Action (PDF, EPUB, DOCX, ODT, TXT, JSON)
        item(key = "lib_import_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "اپنی کتاب یا تحقیقی دستاویز شامل کریں",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "PDF، EPUB، Word (DOCX/ODT)، HTML، TXT یا JSON کتابیں بغیر ہینگ ہوئے شامل کریں اور براہِ راست ریسرچ میں استعمال کریں۔",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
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
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("import_book_document_button")
                    ) {
                        Icon(Icons.Filled.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isImportingBook) "پسِ منظر میں انڈیکسنگ جاری ہے…" else "کتاب / دستاویز منتخب کریں")
                    }
                    if (isImportingBook) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                        )
                    }
                    libraryImportStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Library Search Engine (Local Books + Direct Search on Al-Jami', Shamela & Turath)
        item(key = "lib_search") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        if (it.isBlank()) onClearCatalogSearch()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input"),
                    placeholder = { Text("کتاب کا نام، مصنف یا موضوع تلاش کریں (الجامع / شاملہ / التراث)…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "تلاش") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    searchQuery = ""
                                    onClearCatalogSearch()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "صاف کریں")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchOnlineCatalog(searchQuery) }),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )

                Button(
                    onClick = { onSearchOnlineCatalog(searchQuery) },
                    enabled = searchQuery.isNotBlank() && !isSearchingCatalog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("library_online_search_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("الجامع، مکتبہ شاملہ اور التراث میں براہِ راست تلاش کریں")
                }

                // Quick direct portal chips taking user straight to Al-Jami', Shamela & Turath
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val encoded = remember(searchQuery) {
                        runCatching { URLEncoder.encode(searchQuery.trim(), "UTF-8") }.getOrDefault("")
                    }
                    AssistChip(
                        onClick = {
                            val url = if (encoded.isBlank()) "https://aljam3.com/" else "https://aljam3.com/?s=$encoded"
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        },
                        label = { Text("الجامع (aljam3.com)") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                    )
                    AssistChip(
                        onClick = {
                            val url = if (encoded.isBlank()) "https://shamela.ws/" else "https://shamela.ws/search?term=$encoded"
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        },
                        label = { Text("مکتبہ شاملہ (shamela.ws)") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                    )
                    AssistChip(
                        onClick = {
                            val url = if (encoded.isBlank()) "https://app.turath.io/" else "https://app.turath.io/?q=$encoded"
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        },
                        label = { Text("التراث (turath.io)") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                    )
                }

                if (isSearchingCatalog) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = "الجامع، شاملہ اور التراث میں کتب تلاش کی جا رہی ہیں…",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (catalogSearchHits.isNotEmpty()) {
            item(key = "catalog_online_heading") {
                Text(
                    text = "آن لائن کتب خانوں کے براہِ راست روابط (${catalogSearchHits.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(catalogSearchHits, key = { "cathit_${it.id}_${it.webUrl}" }) { hit ->
                val isBookHit = !hit.id.startsWith("portal_")
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(hit.webUrl)))
                            }
                        },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = hit.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = hit.subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(hit.webUrl)))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isBookHit) "${hit.source.urduName} میں کتاب کھولیں" else hit.source.urduName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Connected Library Statuses
        items(connectorStatuses, key = { "conn_${it.source.id}" }) { status ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${status.source.urduName} (${status.source.arabicName})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${status.modeLabel} • ${status.source.endpointLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = VerifiedBadgeBg,
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = VerifiedBadgeText,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            val badgeLabel = if (status.source == LibrarySource.GOOGLE_GROUNDING) {
                                if (status.isConnected) "لائیو" else "اختیاری"
                            } else {
                                "${status.indexedCount} حوالہ جات"
                            }
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = VerifiedBadgeText
                            )
                        }
                    }
                }
            }
        }

        // Category filter chips
        item(key = "lib_category_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("تمام علوم (${books.size} کتب)") }
                )
                BookCategory.entries.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = {
                            selectedCategory = if (selectedCategory == category) null else category
                        },
                        label = { Text(category.urduName) }
                    )
                }
            }
        }

        item(key = "lib_books_heading") {
            Text(
                text = "دستیاب کتب و دستاویزات (${filteredBooks.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        items(filteredBooks, key = { "book_${it.id}" }) { book ->
            val isLibraryBook = book.format == BookFormat.CORPUS
            val directBookUrl = remember(book) {
                if (isLibraryBook) {
                    com.example.data.connectors.BookLinkSanitizer.buildDirectBookQueryUrl(
                        source = book.source,
                        bookTitle = book.title,
                        fallbackUrl = book.sourceUrl
                    )
                } else {
                    book.sourceUrl?.takeIf {
                        !com.example.data.connectors.BookLinkSanitizer.isBareLibraryRootUrl(it)
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (isLibraryBook) {
                            onOpenBookInLibrary(book)
                        } else {
                            onOpenBook(book)
                        }
                    }
                    .testTag("library_book_${book.id}"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            val badgeText = if (isLibraryBook) {
                                book.source.urduName
                            } else {
                                "${book.format.urduLabel} • ${book.totalPages} صفحات"
                            }
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = "${book.author} • ${book.schoolOfThought}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isLibraryBook && !directBookUrl.isNullOrBlank()) {
                        val compactPath = remember(directBookUrl) {
                            com.example.data.connectors.BookLinkSanitizer.compactHostPathLabel(directBookUrl)
                        }
                        if (compactPath.isNotBlank() && com.example.data.connectors.BookLinkSanitizer.hasSpecificBookOrArticlePath(directBookUrl)) {
                            Text(
                                text = compactPath,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isLibraryBook) {
                            OutlinedButton(
                                onClick = { onOpenBookInLibrary(book) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("library_book_link_${book.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "متعلقہ لائبریری میں کتاب کھولیں",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${book.source.urduName} میں کتاب کھولیں",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Button(
                                onClick = { onOpenBook(book) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("دستاویز کھولیں")
                            }
                        }

                        if (!isLibraryBook || book.id.startsWith("online_")) {
                            IconButton(
                                onClick = { onDeleteBook(book) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "کتاب حذف کریں",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filteredPassages.isNotEmpty()) {
            item(key = "lib_passages_heading") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "انڈیکس شدہ ابواب و نصوص (${filteredPassages.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            items(filteredPassages, key = { "passage_${it.id}" }) { passage ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPassageClick(passage) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = passage.bookTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${passage.source.urduName} • ${passage.category.urduName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${passage.author} • ${passage.volumeAndPage}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = passage.arabicSnippet,
                            fontFamily = ArabicUthmanicFontFamily,
                            fontSize = arabicFontSp.sp,
                            lineHeight = (arabicFontSp * 1.65f).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item(key = "lib_bottom_spacer") {
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
fun ResearchHistoryView(
    historyItems: List<ResearchHistoryEntity>,
    onSelectHistory: (String) -> Unit,
    onDeleteHistory: (String) -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd MMM • hh:mm a", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "history_header") {
            Text(
                text = "سابقہ علمی تحقیقات",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (historyItems.isEmpty()) {
            item(key = "history_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "ابھی تک کوئی تحقیق محفوظ نہیں ہوئی",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "جب آپ کسی علمی سوال پر تحقیق کریں گے تو اس کے حوالہ جات یہاں محفوظ ہو جائیں گے۔",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(historyItems, key = { it.id }) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectHistory(item.queryText) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LibraryBooks,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.queryText,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val statusText = if (item.isFound) {
                                "${item.citationCount} حوالہ جات • ${item.topBookTitle}"
                            } else {
                                "متصل لائبریریوں میں حوالہ نہیں ملا"
                            }
                            Text(
                                text = "$statusText • ${formatter.format(Date(item.timestampMillis))}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDeleteHistory(item.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "حذف کریں",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
