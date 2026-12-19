package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.connectors.ScholarlyTextSanitizer
import com.example.data.model.BookFormat
import com.example.data.model.BookPageContent
import com.example.data.model.LibraryBookItem
import com.example.ui.theme.ArabicUthmanicFontFamily
import com.example.ui.theme.LocalArabicFontSizeSp

data class BookReaderUiState(
    val isOpen: Boolean = false,
    val book: LibraryBookItem? = null,
    val currentPage: Int = 1,
    val isLoadingPage: Boolean = false,
    val isResolvingFullBook: Boolean = false,
    val pageContent: BookPageContent? = null,
    val pdfBitmap: Bitmap? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookReaderScreen(
    state: BookReaderUiState,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onJumpToPage: (Int) -> Unit,
    onRetryFullBook: () -> Unit = {},
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val book = state.book ?: return
    val totalPages = book.totalPages.coerceAtLeast(1)
    val arabicFontSp = LocalArabicFontSizeSp.current
    var showJumpDialog by remember { mutableStateOf(false) }

    val safeTitle = remember(book.title) { ScholarlyTextSanitizer.cleanBookTitle(book.title, "مستند کتاب") }
    val safeAuthor = remember(book.author) { ScholarlyTextSanitizer.cleanAuthor(book.author, book.source.urduName) }

    val directBookUrl = remember(book, state.pageContent?.sourceUrl, state.pageContent?.volumeAndPage) {
        if (book.format == BookFormat.CORPUS) {
            BookLinkSanitizer.resolveVerifiedBookOrPageUrl(
                source = book.source,
                bookTitle = safeTitle,
                fallbackUrl = state.pageContent?.sourceUrl ?: book.sourceUrl,
                volumeAndPage = state.pageContent?.volumeAndPage
            ).first
        } else {
            (state.pageContent?.sourceUrl ?: book.sourceUrl)
                ?.takeIf { !BookLinkSanitizer.isBareLibraryRootUrl(it) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = safeTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$safeAuthor • صفحہ ${state.currentPage} از $totalPages",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reader_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "کتب خانہ پر واپس جائیں"
                        )
                    }
                },
                actions = {
                    if (!directBookUrl.isNullOrBlank()) {
                        IconButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(directBookUrl)))
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "متعلقہ لائبریری میں اصل کتاب کھولیں"
                            )
                        }
                    }
                    IconButton(
                        onClick = { showJumpDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reader_jump_page_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Numbers,
                            contentDescription = "صفحہ نمبر پر جائیں"
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPreviousPage,
                        enabled = state.currentPage > 1 && !state.isLoadingPage,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reader_prev_page")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("پچھلا صفحہ")
                    }

                    OutlinedButton(
                        onClick = { showJumpDialog = true },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("${state.currentPage} / $totalPages")
                    }

                    Button(
                        onClick = onNextPage,
                        enabled = state.currentPage < totalPages && !state.isLoadingPage,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reader_next_page")
                    ) {
                        Text("اگلا صفحہ")
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            when {
                state.isLoadingPage -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (state.isResolvingFullBook) {
                                "متعلقہ لائبریری سے مکمل کتاب لوڈ کی جا رہی ہے…"
                            } else {
                                "صفحہ لوڈ کیا جا رہا ہے…"
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                state.errorMessage != null -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = state.errorMessage,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onRetryFullBook) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("دوبارہ لوڈ کریں")
                                }
                                if (!directBookUrl.isNullOrBlank()) {
                                    Button(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(directBookUrl)))
                                            }
                                        }
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("متعلقہ لائبریری میں کتاب کھولیں")
                                    }
                                }
                            }
                        }
                    }
                }

                book.format == BookFormat.PDF && state.pdfBitmap != null -> {
                    val bmp = state.pdfBitmap
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            color = Color.White
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "${book.title} صفحہ ${state.currentPage}",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                                    .background(Color.White)
                            )
                        }
                    }
                }

                state.pageContent != null -> {
                    val page = state.pageContent
                    val cleanChapter = remember(page.chapterTitle) {
                        ScholarlyTextSanitizer.cleanHeading(page.chapterTitle, safeTitle)
                    }
                    val cleanVolPage = remember(page.volumeAndPage) {
                        ScholarlyTextSanitizer.cleanVolumeAndPage(null, null, page.volumeAndPage)
                            .ifBlank { "صفحہ ${page.pageNumber}" }
                    }
                    val cleanArabic = remember(page.arabicText) {
                        ScholarlyTextSanitizer.cleanSnippet(page.arabicText)
                    }
                    val cleanUrdu = remember(page.urduText) {
                        ScholarlyTextSanitizer.cleanProseText(page.urduText)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Filled.MenuBook,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "$cleanChapter • $cleanVolPage",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (!directBookUrl.isNullOrBlank()) {
                                    TextButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(directBookUrl)))
                                            }
                                        }
                                    ) {
                                        Text("اصل کتاب کھولیں")
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (book.format == BookFormat.CORPUS && totalPages == 1) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "مکمل کتاب آن لائن لائبریری سے پڑھنے کے لیے لوڈ کریں یا براہِ راست کتاب کے صفحے پر جائیں:",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = onRetryFullBook,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("مکمل کتاب لوڈ کریں", maxLines = 1)
                                        }
                                        if (!directBookUrl.isNullOrBlank()) {
                                            Button(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(directBookUrl)))
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("لائبریری میں کتاب", maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (cleanArabic.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = cleanArabic,
                                    fontFamily = ArabicUthmanicFontFamily,
                                    fontSize = arabicFontSp.sp,
                                    lineHeight = (arabicFontSp * 1.85f).sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                )
                            }
                        }

                        if (cleanUrdu.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(
                                    text = cleanUrdu,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        var pageInput by remember { mutableStateOf(state.currentPage.toString()) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("صفحہ نمبر پر جائیں (1 تا $totalPages)") },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("صفحہ نمبر") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pageInput.toIntOrNull()?.coerceIn(1, totalPages) ?: state.currentPage
                        showJumpDialog = false
                        onJumpToPage(target)
                    }
                ) {
                    Text("کھولیں")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) {
                    Text("منسوخ کریں")
                }
            }
        )
    }
}
