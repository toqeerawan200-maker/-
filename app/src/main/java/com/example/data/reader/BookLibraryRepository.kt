package com.example.data.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Xml
import com.example.data.connectors.AlJamiConnector
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.connectors.LiveRemoteBookPage
import com.example.data.connectors.ShamelaConnector
import com.example.data.connectors.TurathConnector
import com.example.data.local.BookMetaEntity
import com.example.data.local.BookPageEntity
import com.example.data.local.PassageEntity
import com.example.data.local.ScholarlyDao
import com.example.data.model.BookCategory
import com.example.data.model.BookFormat
import com.example.data.model.BookPageContent
import com.example.data.model.CatalogSearchHit
import com.example.data.model.LibraryBookItem
import com.example.data.model.LibrarySource
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.StringReader
import java.util.UUID
import java.util.zip.ZipInputStream

class BookLibraryRepository(
    private val context: Context,
    private val dao: ScholarlyDao
) {
    private val shamelaConnector = ShamelaConnector(dao)
    private val turathConnector = TurathConnector(dao)
    private val alJamiConnector = AlJamiConnector(dao)

    companion object {
        private const val CHUNK_CHARS = 1600
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val SCRIPT_STYLE_REGEX = Regex("<(script|style)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        fun paginateTextChunks(text: String, maxCharsPerPage: Int = CHUNK_CHARS): List<String> {
            val normalized = text.replace("\r\n", "\n").trim()
            if (normalized.isEmpty()) return emptyList()
            if (normalized.length <= maxCharsPerPage) return listOf(normalized)

            val pages = mutableListOf<String>()
            var cursor = 0
            while (cursor < normalized.length) {
                val endCandidate = (cursor + maxCharsPerPage).coerceAtMost(normalized.length)
                val splitAt = if (endCandidate < normalized.length) {
                    val lastNewline = normalized.lastIndexOf('\n', endCandidate)
                    val lastSpace = normalized.lastIndexOf(' ', endCandidate)
                    when {
                        lastNewline > cursor + maxCharsPerPage / 2 -> lastNewline + 1
                        lastSpace > cursor + maxCharsPerPage / 2 -> lastSpace + 1
                        else -> endCandidate
                    }
                } else {
                    endCandidate
                }
                val slice = normalized.substring(cursor, splitAt).trim()
                if (slice.isNotEmpty()) pages.add(slice)
                cursor = if (splitAt <= cursor) endCandidate else splitAt
            }
            return pages
        }
    }

    @Volatile
    private var pdfBoxInitialized = false
    private val pdfRenderMutex = Mutex()
    private val pdfBitmapCache = object : LruCache<String, Bitmap>(3) {
        override fun entryRemoved(evicted: Boolean, key: String?, oldValue: Bitmap?, newValue: Bitmap?) {
            // Let GC reclaim evicted bitmaps safely rather than forcing immediate recycle while Compose draws
        }
    }

    val allBooksFlow: Flow<List<LibraryBookItem>> =
        dao.observeAllBooks().map { list -> list.map { it.toDomain() } }

    suspend fun syncCorpusBooksIfNeeded() = withContext(Dispatchers.IO) {
        val passages = dao.getAllPassages()
        if (passages.isEmpty()) return@withContext
        val grouped = passages.groupBy { it.bookTitle }
        for ((title, items) in grouped) {
            val bookId = "corpus_${title.hashCode().toUInt()}"
            val first = items.first()
            val primarySource = LibrarySource.fromId(first.sourceId)
            val bestNonBareUrl = items.firstNotNullOfOrNull { p ->
                p.sourceUrl?.takeIf { !BookLinkSanitizer.isBareLibraryRootUrl(it) }
            } ?: BookLinkSanitizer.buildDirectBookQueryUrl(primarySource, title)

            val existing = dao.getBookById(bookId)
            if (existing != null) {
                // Upgrade stale bare library homepage URLs cleanly without wiping multi-page live books
                if (BookLinkSanitizer.isBareLibraryRootUrl(existing.sourceUrl)) {
                    dao.upsertBookMeta(existing.copy(sourceUrl = bestNonBareUrl))
                    val p1 = dao.getBookPage(bookId, 1)
                    if (p1 != null && BookLinkSanitizer.isBareLibraryRootUrl(p1.sourceUrl)) {
                        dao.insertBookPages(listOf(p1.copy(sourceUrl = bestNonBareUrl)))
                    }
                }
                if (existing.totalPages >= items.size) continue
            }

            val meta = BookMetaEntity(
                id = bookId,
                title = title,
                author = first.author,
                sourceId = first.sourceId,
                categoryId = first.categoryId,
                schoolOfThought = first.schoolOfThought,
                totalPages = maxOf(existing?.totalPages ?: 0, items.size),
                formatId = BookFormat.CORPUS.id,
                localFilePath = null,
                sourceUrl = existing?.sourceUrl?.takeIf { !BookLinkSanitizer.isBareLibraryRootUrl(it) } ?: bestNonBareUrl,
                addedAtMillis = 0L
            )
            dao.upsertBookMeta(meta)
            val pages = items.mapIndexed { idx, p ->
                val pageUrl = p.sourceUrl?.takeIf { !BookLinkSanitizer.isBareLibraryRootUrl(it) } ?: bestNonBareUrl
                BookPageEntity(
                    id = "${bookId}_p_${idx + 1}",
                    bookId = bookId,
                    pageNumber = idx + 1,
                    chapterTitle = "${LibrarySource.fromId(p.sourceId).urduName} • ${p.volumeAndPage}",
                    arabicText = p.arabicSnippet,
                    urduText = p.urduTranslation,
                    volumeAndPage = p.volumeAndPage,
                    sourceUrl = pageUrl
                )
            }
            dao.insertBookPages(pages)
        }
    }

    /**
     * Resolves a full book from Shamela / Turath / Al-Jami' when opening a built-in book in Reader
     * so users read the actual multi-page book inside the app (and get an exact book URL),
     * rather than stopping at a 1-page snippet or a bare library homepage.
     */
    suspend fun resolveFullCorpusBookIfNeeded(
        book: LibraryBookItem,
        forceRefresh: Boolean = false
    ): LibraryBookItem = withContext(Dispatchers.IO) {
        if (book.format != BookFormat.CORPUS) return@withContext book

        val currentMeta = dao.getBookById(book.id) ?: return@withContext book
        val sanitizedUrl = BookLinkSanitizer.buildDirectBookQueryUrl(
            source = book.source,
            bookTitle = book.title,
            fallbackUrl = currentMeta.sourceUrl
        )

        val existingShamelaId = BookLinkSanitizer.extractShamelaBookId(sanitizedUrl)
        val existingTurathId = BookLinkSanitizer.extractTurathBookId(sanitizedUrl)

        if (!forceRefresh && currentMeta.totalPages > 5 && (existingShamelaId != null || existingTurathId != null)) {
            if (currentMeta.sourceUrl != sanitizedUrl) {
                val updated = currentMeta.copy(sourceUrl = sanitizedUrl)
                dao.upsertBookMeta(updated)
                return@withContext updated.toDomain()
            }
            return@withContext currentMeta.toDomain()
        }

        // 1. If we already have a verified Shamela /book/{id} URL, fetch page 1 + true totalPages
        if (existingShamelaId != null) {
            val page1 = withTimeoutOrNull(5000L) {
                shamelaConnector.fetchBookPage(existingShamelaId, 1)
            }
            if (page1 != null) {
                val updated = persistResolvedRemotePage(currentMeta, page1, "$BASE_SHAMELA/book/$existingShamelaId")
                return@withContext updated.toDomain()
            }
        }

        // 2. If we already have a verified Turath /book/{id} URL, fetch full book meta + page 1
        if (existingTurathId != null) {
            val turathMeta = withTimeoutOrNull(4500L) {
                turathConnector.fetchBookMeta(existingTurathId)
            }
            val knownTotal = turathMeta?.totalPages ?: currentMeta.totalPages
            val page1 = withTimeoutOrNull(4500L) {
                turathConnector.fetchBookPage(existingTurathId, 1, knownTotal)
            }
            if (page1 != null) {
                val updated = persistResolvedRemotePage(
                    currentMeta,
                    page1.copy(totalPages = maxOf(knownTotal, page1.totalPages)),
                    "https://app.turath.io/book/$existingTurathId"
                )
                return@withContext updated.toDomain()
            }
        }

        // 3. No verified book-ID URL yet (or needs resolution): query live libraries by exact book title
        val resolvedMeta = when (book.source) {
            LibrarySource.TURATH, LibrarySource.AQIDAH_KALAM -> {
                resolveViaTurathFirst(currentMeta) ?: resolveViaShamelaFirst(currentMeta)
            }
            LibrarySource.AL_JAMI -> {
                resolveViaAlJami(currentMeta) ?: resolveViaTurathFirst(currentMeta) ?: resolveViaShamelaFirst(currentMeta)
            }
            else -> {
                resolveViaShamelaFirst(currentMeta) ?: resolveViaTurathFirst(currentMeta)
            }
        }

        if (resolvedMeta != null) {
            return@withContext resolvedMeta.toDomain()
        }

        // 4. Offline / no remote match: ensure the stored URL is at least a direct book-title link, never bare root
        if (currentMeta.sourceUrl != sanitizedUrl) {
            val cleaned = currentMeta.copy(sourceUrl = sanitizedUrl)
            dao.upsertBookMeta(cleaned)
            return@withContext cleaned.toDomain()
        }
        currentMeta.toDomain()
    }

    suspend fun upgradeCorpusBookLinksInBackground() = withContext(Dispatchers.IO) {
        syncCorpusBooksIfNeeded()
        val corpusTitles = dao.getAllPassages().map { it.bookTitle }.distinct()
        for (title in corpusTitles) {
            val bookId = "corpus_${title.hashCode().toUInt()}"
            val meta = dao.getBookById(bookId) ?: continue
            if (meta.formatId != BookFormat.CORPUS.id) continue
            if (BookLinkSanitizer.hasSpecificBookOrArticlePath(meta.sourceUrl)) continue

            val domainBook = meta.toDomain()
            runCatching {
                val upgradedUrl = when (domainBook.source) {
                    LibrarySource.TURATH, LibrarySource.AQIDAH_KALAM -> {
                        resolveViaTurathFirst(meta)?.sourceUrl
                            ?: resolveViaShamelaFirst(meta)?.sourceUrl
                    }
                    LibrarySource.AL_JAMI -> {
                        alJamiConnector.searchLiveVerifiedLinks(meta.title)
                            .firstOrNull { BookLinkSanitizer.hasSpecificBookOrArticlePath(it.second) }
                            ?.second
                            ?: resolveViaShamelaFirst(meta)?.sourceUrl
                            ?: resolveViaTurathFirst(meta)?.sourceUrl
                    }
                    else -> {
                        resolveViaShamelaFirst(meta)?.sourceUrl
                            ?: resolveViaTurathFirst(meta)?.sourceUrl
                    }
                }
                if (!upgradedUrl.isNullOrBlank() && BookLinkSanitizer.hasSpecificBookOrArticlePath(upgradedUrl)) {
                    val latest = dao.getBookById(bookId) ?: meta
                    dao.upsertBookMeta(latest.copy(sourceUrl = upgradedUrl))
                }
            }
        }
    }

    suspend fun resolveDirectBookUrlForBook(book: LibraryBookItem): String = withContext(Dispatchers.IO) {
        val current = book.sourceUrl?.trim()
        if (BookLinkSanitizer.hasSpecificBookOrArticlePath(current)) {
            return@withContext current!!
        }
        val resolved = withTimeoutOrNull(2200L) {
            resolveFullCorpusBookIfNeeded(book)
        }
        BookLinkSanitizer.buildDirectBookQueryUrl(
            source = book.source,
            bookTitle = book.title,
            fallbackUrl = resolved?.sourceUrl ?: current
        )
    }

    private suspend fun resolveViaTurathFirst(currentMeta: BookMetaEntity): BookMetaEntity? {
        val found = withTimeoutOrNull(5000L) {
            turathConnector.findBookByTitle(currentMeta.title)
        } ?: return null
        val page1 = withTimeoutOrNull(4500L) {
            turathConnector.fetchBookPage(found.bookId, 1, found.totalPages)
        }
        return if (page1 != null) {
            persistResolvedRemotePage(
                currentMeta,
                page1.copy(totalPages = maxOf(found.totalPages, page1.totalPages)),
                found.directBookUrl
            )
        } else {
            val updated = currentMeta.copy(
                totalPages = maxOf(currentMeta.totalPages, found.totalPages),
                sourceUrl = found.directBookUrl
            )
            dao.upsertBookMeta(updated)
            updated
        }
    }

    private suspend fun resolveViaShamelaFirst(currentMeta: BookMetaEntity): BookMetaEntity? {
        val links = withTimeoutOrNull(4500L) {
            shamelaConnector.searchLiveVerifiedLinks(currentMeta.title)
        }.orEmpty()
        if (links.isEmpty()) return null

        val targetNorm = TurathConnector.normalizeArabicForMatch(BookLinkSanitizer.cleanCoreBookTitle(currentMeta.title))
        val bestUrl = links.maxByOrNull { (candTitle, _) ->
            val candNorm = TurathConnector.normalizeArabicForMatch(candTitle)
            when {
                candNorm == targetNorm -> 100
                candNorm.contains(targetNorm) || targetNorm.contains(candNorm) -> 75
                else -> {
                    val tw = targetNorm.split(' ').filter { it.length >= 2 }.toSet()
                    val cw = candNorm.split(' ').filter { it.length >= 2 }.toSet()
                    tw.intersect(cw).size * 15
                }
            }
        }?.second ?: links.first().second

        val shamelaId = BookLinkSanitizer.extractShamelaBookId(bestUrl) ?: return null
        val page1 = withTimeoutOrNull(4500L) {
            shamelaConnector.fetchBookPage(shamelaId, 1)
        }
        return if (page1 != null) {
            persistResolvedRemotePage(currentMeta, page1, "$BASE_SHAMELA/book/$shamelaId")
        } else {
            val updated = currentMeta.copy(sourceUrl = "$BASE_SHAMELA/book/$shamelaId")
            dao.upsertBookMeta(updated)
            updated
        }
    }

    private suspend fun resolveViaAlJami(currentMeta: BookMetaEntity): BookMetaEntity? {
        val links = withTimeoutOrNull(4500L) {
            alJamiConnector.searchLiveVerifiedLinks(currentMeta.title)
        }.orEmpty()
        val bestUrl = links.firstOrNull { !BookLinkSanitizer.isBareLibraryRootUrl(it.second) }?.second ?: return null
        val pages = withTimeoutOrNull(5000L) {
            alJamiConnector.fetchBookPagesFromArticle(bestUrl, currentMeta.title)
        }.orEmpty()
        if (pages.isEmpty()) return null

        val existingPage1 = dao.getBookPage(currentMeta.id, 1)
        val entities = pages.map { p ->
            BookPageEntity(
                id = "${currentMeta.id}_p_${p.pageNumber}",
                bookId = currentMeta.id,
                pageNumber = p.pageNumber,
                chapterTitle = p.chapterTitle,
                arabicText = p.arabicText,
                urduText = if (p.pageNumber == 1) existingPage1?.urduText.orEmpty() else "",
                volumeAndPage = p.volumeAndPage,
                sourceUrl = p.pageUrl
            )
        }
        dao.insertBookPages(entities)
        val updated = currentMeta.copy(
            totalPages = maxOf(currentMeta.totalPages, pages.size),
            sourceUrl = bestUrl
        )
        dao.upsertBookMeta(updated)
        return updated
    }

    private suspend fun persistResolvedRemotePage(
        currentMeta: BookMetaEntity,
        remotePage: LiveRemoteBookPage,
        canonicalBookUrl: String
    ): BookMetaEntity {
        val existingPage = dao.getBookPage(currentMeta.id, remotePage.pageNumber)
        val newTotal = maxOf(currentMeta.totalPages, remotePage.totalPages)
        val entity = BookPageEntity(
            id = "${currentMeta.id}_p_${remotePage.pageNumber}",
            bookId = currentMeta.id,
            pageNumber = remotePage.pageNumber,
            chapterTitle = "${remotePage.chapterTitle} • مکمل صفحہ",
            arabicText = remotePage.arabicText,
            urduText = existingPage?.urduText.orEmpty(),
            volumeAndPage = remotePage.volumeAndPage,
            sourceUrl = remotePage.pageUrl
        )
        dao.insertBookPages(listOf(entity))
        val updatedMeta = currentMeta.copy(
            totalPages = newTotal,
            sourceUrl = canonicalBookUrl
        )
        dao.upsertBookMeta(updatedMeta)
        return updatedMeta
    }

    /**
     * Converts any online search hit (from Turath, Shamela, Al-Jami') into a readable LibraryBookItem
     * and opens its initial page directly inside the Reader.
     */
    suspend fun prepareCatalogHitForReader(hit: CatalogSearchHit): Pair<LibraryBookItem, Int> =
        withContext(Dispatchers.IO) {
            if (hit.localBook != null) {
                val resolved = resolveFullCorpusBookIfNeeded(hit.localBook)
                return@withContext resolved to 1
            }

            val shamelaId = BookLinkSanitizer.extractShamelaBookId(hit.webUrl)
            val turathId = BookLinkSanitizer.extractTurathBookId(hit.webUrl)
            val requestedPage = when {
                shamelaId != null -> Regex("""shamela\.ws/book/\d+/(\d+)""").find(hit.webUrl)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
                turathId != null -> Regex("""turath\.io/book/\d+/(\d+)""").find(hit.webUrl)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
                else -> 1
            }

            val bookId = "online_${hit.source.id}_${hit.title.hashCode().toUInt()}"
            val cleanUrl = BookLinkSanitizer.buildDirectBookQueryUrl(hit.source, hit.title, hit.webUrl)
            val existing = dao.getBookById(bookId)
            val baseMeta = existing ?: BookMetaEntity(
                id = bookId,
                title = hit.title,
                author = hit.source.urduName,
                sourceId = hit.source.id,
                categoryId = BookCategory.HADITH.id,
                schoolOfThought = hit.source.urduName,
                totalPages = maxOf(requestedPage, 1),
                formatId = BookFormat.CORPUS.id,
                localFilePath = null,
                sourceUrl = cleanUrl,
                addedAtMillis = System.currentTimeMillis()
            )
            dao.upsertBookMeta(baseMeta)
            val resolved = resolveFullCorpusBookIfNeeded(baseMeta.toDomain())
            resolved to requestedPage.coerceIn(1, resolved.totalPages.coerceAtLeast(1))
        }

    /**
     * Always resolves a LibraryPassage to an actual LibraryBookItem + exact target page number
     * (whether user-imported PDF/EPUB/DOCX, local corpus book, or live Turath/Shamela/Al-Jami' hit)
     * so clicking a citation opens the book/page directly instead of dropping back to the library list.
     */
    suspend fun preparePassageForReader(passage: com.example.data.model.LibraryPassage): Pair<LibraryBookItem, Int> =
        withContext(Dispatchers.IO) {
            syncCorpusBooksIfNeeded()

            if (passage.id.startsWith("userpage_") && passage.id.contains("_p_")) {
                val bookId = passage.id.substringAfter("userpage_").substringBeforeLast("_p_")
                val pageNum = passage.id.substringAfterLast("_p_").toIntOrNull() ?: 1
                val userBook = dao.getBookById(bookId)?.toDomain()
                if (userBook != null) {
                    return@withContext userBook to pageNum.coerceIn(1, userBook.totalPages.coerceAtLeast(1))
                }
            }

            val existing = findBookByTitle(passage.bookTitle)
            if (existing != null) {
                val resolved = resolveFullCorpusBookIfNeeded(existing)
                val urlPage = BookLinkSanitizer.extractPageNumberFromUrl(passage.sourceUrl)
                val singleVolPage = BookLinkSanitizer.extractSingleVolumePageNumber(passage.volumeAndPage)
                val matchingPassages = dao.getAllPassages().filter { it.bookTitle == passage.bookTitle }
                val corpusIdx = matchingPassages.indexOfFirst { it.id == passage.id }

                // Exact phrase search inside loaded book pages when URL lacks an explicit page number
                val snippetPage = if (urlPage == null && passage.arabicSnippet.length >= 12) {
                    val probe = passage.arabicSnippet
                        .replace(Regex("[^\\p{L}\\s]"), " ")
                        .split(Regex("\\s+"))
                        .filter { it.length >= 3 }
                        .take(3)
                        .joinToString(" ")
                        .trim()
                    if (probe.length >= 6) {
                        dao.searchBookPagesByKeyword(probe, limit = 10)
                            .firstOrNull { it.bookId == resolved.id }
                            ?.pageNumber
                    } else null
                } else null

                val desiredPage = when {
                    urlPage != null -> urlPage
                    snippetPage != null -> snippetPage
                    resolved.totalPages > 5 && singleVolPage != null && singleVolPage <= resolved.totalPages -> singleVolPage
                    corpusIdx >= 0 -> corpusIdx + 1
                    else -> 1
                }.coerceIn(1, resolved.totalPages.coerceAtLeast(1))
                return@withContext resolved to desiredPage
            }

            // Live citation not yet in local book_metas (e.g., Turath / Shamela / Al-Jami' online hit)
            val urlPage = BookLinkSanitizer.extractPageNumberFromUrl(passage.sourceUrl) ?: 1
            val bookId = "online_${passage.source.id}_${passage.bookTitle.hashCode().toUInt()}"
            val cleanUrl = BookLinkSanitizer.buildDirectBookQueryUrl(
                source = passage.source,
                bookTitle = passage.bookTitle,
                fallbackUrl = passage.sourceUrl
            )
            val existingOnline = dao.getBookById(bookId)
            val baseMeta = existingOnline ?: BookMetaEntity(
                id = bookId,
                title = passage.bookTitle,
                author = passage.author,
                sourceId = passage.source.id,
                categoryId = passage.category.id,
                schoolOfThought = passage.schoolOfThought,
                totalPages = maxOf(urlPage, 1),
                formatId = BookFormat.CORPUS.id,
                localFilePath = null,
                sourceUrl = cleanUrl,
                addedAtMillis = System.currentTimeMillis()
            )
            dao.upsertBookMeta(baseMeta)
            // Seed page if offline so the reader still displays the verified snippet cleanly
            if (dao.getBookPage(bookId, urlPage) == null) {
                dao.insertBookPages(
                    listOf(
                        BookPageEntity(
                            id = "${bookId}_p_$urlPage",
                            bookId = bookId,
                            pageNumber = urlPage,
                            chapterTitle = "${passage.source.urduName} • ${passage.volumeAndPage}",
                            arabicText = passage.arabicSnippet,
                            urduText = passage.urduTranslation,
                            volumeAndPage = passage.volumeAndPage,
                            sourceUrl = cleanUrl
                        )
                    )
                )
            }
            val resolved = resolveFullCorpusBookIfNeeded(baseMeta.toDomain())
            resolved to urlPage.coerceIn(1, resolved.totalPages.coerceAtLeast(1))
        }

    suspend fun findBookForPassage(passage: PassageEntity): LibraryBookItem? = withContext(Dispatchers.IO) {
        syncCorpusBooksIfNeeded()
        val corpusId = "corpus_${passage.bookTitle.hashCode().toUInt()}"
        (dao.getBookById(corpusId) ?: dao.getBookByTitle(passage.bookTitle))?.toDomain()
    }

    suspend fun findBookByTitle(bookTitle: String): LibraryBookItem? = withContext(Dispatchers.IO) {
        syncCorpusBooksIfNeeded()
        val corpusId = "corpus_${bookTitle.hashCode().toUInt()}"
        (dao.getBookById(corpusId) ?: dao.getBookByTitle(bookTitle))?.toDomain()
    }

    suspend fun getBookPage(bookId: String, pageNumber: Int): BookPageContent? = withContext(Dispatchers.IO) {
        var meta = dao.getBookById(bookId) ?: return@withContext null
        val safePage = pageNumber.coerceIn(1, meta.totalPages.coerceAtLeast(1))
        var pageEntity = dao.getBookPage(bookId, safePage)

        // Fetch on-demand from Shamela or Turath if page is not yet cached or page 1 is only a short excerpt
        val needsRemoteFetch = meta.formatId == BookFormat.CORPUS.id && (
            pageEntity == null ||
                (safePage == 1 && !pageEntity.chapterTitle.contains("مکمل صفحہ") && pageEntity.arabicText.length < 450)
            )
        if (needsRemoteFetch) {
            val shamelaId = BookLinkSanitizer.extractShamelaBookId(meta.sourceUrl)
            val turathId = BookLinkSanitizer.extractTurathBookId(meta.sourceUrl)
            val remotePage = when {
                shamelaId != null -> withTimeoutOrNull(5000L) {
                    shamelaConnector.fetchBookPage(shamelaId, safePage)
                }
                turathId != null -> withTimeoutOrNull(4500L) {
                    turathConnector.fetchBookPage(turathId, safePage, meta.totalPages)
                }
                else -> null
            }
            if (remotePage != null) {
                meta = persistResolvedRemotePage(
                    meta,
                    remotePage,
                    meta.sourceUrl ?: remotePage.pageUrl
                )
                pageEntity = dao.getBookPage(bookId, safePage)
            }
        }

        val resolvedUrl = BookLinkSanitizer.buildDirectBookQueryUrl(
            source = LibrarySource.fromId(meta.sourceId),
            bookTitle = meta.title,
            fallbackUrl = pageEntity?.sourceUrl ?: meta.sourceUrl
        )

        if (pageEntity == null) return@withContext null

        BookPageContent(
            bookId = bookId,
            pageNumber = safePage,
            totalPages = meta.totalPages.coerceAtLeast(1),
            chapterTitle = pageEntity.chapterTitle,
            arabicText = pageEntity.arabicText,
            urduText = pageEntity.urduText,
            volumeAndPage = pageEntity.volumeAndPage,
            sourceUrl = resolvedUrl
        )
    }

    suspend fun renderPdfPageBitmap(
        localFilePath: String,
        pageNumber: Int,
        targetWidthPx: Int
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        val cacheKey = "${localFilePath}_${pageNumber}_${targetWidthPx}"
        pdfBitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext Result.success(cached)
        }

        pdfRenderMutex.withLock {
            pdfBitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withContext Result.success(cached)
            }
            runCatching {
                val file = File(localFilePath)
                require(file.exists()) { "PDF فائل موجود نہیں ہے" }
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val pageIdx = (pageNumber - 1).coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                        renderer.openPage(pageIdx).use { page ->
                            val safeWidth = targetWidthPx.coerceIn(480, 1440)
                            val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                            val targetHeight = (safeWidth * ratio).toInt().coerceIn(480, 2400)
                            val bmp = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pdfBitmapCache.put(cacheKey, bmp)
                            bmp
                        }
                    }
                }
            }
        }
    }

    suspend fun importDocument(uri: Uri): Result<LibraryBookItem> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveFileName(uri)
            val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val bookId = "book_${UUID.randomUUID()}"
            val displayTitle = fileName.substringBeforeLast('.').ifBlank { "محفوظ کتاب" }

            val booksDir = File(context.filesDir, "books").apply { mkdirs() }

            when {
                ext == "pdf" || mimeType.contains("pdf") -> {
                    val destFile = File(booksDir, "$bookId.pdf")
                    copyUriToFile(uri, destFile)
                    val pageCount = ParcelFileDescriptor.open(destFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { it.pageCount.coerceAtLeast(1) }
                    }
                    val meta = BookMetaEntity(
                        id = bookId,
                        title = displayTitle,
                        author = "صارف کی شامل کردہ PDF",
                        sourceId = LibrarySource.USER_BOOKS.id,
                        categoryId = BookCategory.AQIDAH.id,
                        schoolOfThought = "ذاتی کتب خانہ (PDF)",
                        totalPages = pageCount,
                        formatId = BookFormat.PDF.id,
                        localFilePath = destFile.absolutePath,
                        sourceUrl = null
                    )
                    dao.upsertBookMeta(meta)
                    extractPdfPagesToDatabase(destFile, bookId, displayTitle, pageCount)
                    meta.toDomain()
                }

                ext == "epub" || mimeType.contains("epub") -> {
                    val destFile = File(booksDir, "$bookId.epub")
                    copyUriToFile(uri, destFile)
                    val pages = parseEpubToPages(destFile, bookId)
                    require(pages.isNotEmpty()) { "EPUB فائل میں پڑھنے کے قابل متن نہیں ملا" }
                    savePaginatedTextBook(
                        bookId = bookId,
                        title = displayTitle,
                        author = "صارف کی شامل کردہ EPUB",
                        format = BookFormat.EPUB,
                        localFilePath = destFile.absolutePath,
                        pages = pages
                    )
                }

                ext == "docx" || mimeType.contains("wordprocessingml") -> {
                    val destFile = File(booksDir, "$bookId.docx")
                    copyUriToFile(uri, destFile)
                    val pages = parseDocxOrOdtToPages(destFile, bookId, isOdt = false)
                    require(pages.isNotEmpty()) { "DOCX دستاویز میں متن نہیں ملا" }
                    savePaginatedTextBook(
                        bookId = bookId,
                        title = displayTitle,
                        author = "Word دستاویز",
                        format = BookFormat.DOCX,
                        localFilePath = destFile.absolutePath,
                        pages = pages
                    )
                }

                ext == "odt" -> {
                    val destFile = File(booksDir, "$bookId.odt")
                    copyUriToFile(uri, destFile)
                    val pages = parseDocxOrOdtToPages(destFile, bookId, isOdt = true)
                    require(pages.isNotEmpty()) { "ODT دستاویز میں متن نہیں ملا" }
                    savePaginatedTextBook(
                        bookId = bookId,
                        title = displayTitle,
                        author = "ODT دستاویز",
                        format = BookFormat.DOCX,
                        localFilePath = destFile.absolutePath,
                        pages = pages
                    )
                }

                ext == "json" || mimeType.contains("json") -> {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("فائل پڑھی نہیں جا سکی")
                    val pages = parseJsonToPages(text, bookId)
                    require(pages.isNotEmpty()) { "JSON فائل میں کوئی درست ریکارڈ نہیں ملا" }
                    savePaginatedTextBook(
                        bookId = bookId,
                        title = displayTitle,
                        author = "JSON کتاب انڈیکس",
                        format = BookFormat.JSON,
                        localFilePath = null,
                        pages = pages
                    )
                }

                else -> {
                    val pages = context.contentResolver.openInputStream(uri)?.use { stream ->
                        parseStreamedPlainTextToPages(stream, bookId, stripHtml = ext == "html" || ext == "htm")
                    } ?: throw IllegalStateException("فائل پڑھی نہیں جا سکی")
                    require(pages.isNotEmpty()) { "دستاویز خالی ہے یا اس میں پڑھنے کا متن موجود نہیں" }
                    savePaginatedTextBook(
                        bookId = bookId,
                        title = displayTitle,
                        author = "متنی دستاویز",
                        format = BookFormat.TEXT,
                        localFilePath = null,
                        pages = pages
                    )
                }
            }
        }
    }

    suspend fun deleteImportedBook(book: LibraryBookItem) = withContext(Dispatchers.IO) {
        if (book.format == BookFormat.CORPUS && !book.id.startsWith("online_")) return@withContext
        book.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deletePagesForBook(book.id)
        dao.deleteBookMeta(book.id)
    }

    private suspend fun extractPdfPagesToDatabase(
        pdfFile: File,
        bookId: String,
        bookTitle: String,
        totalPages: Int
    ) {
        runCatching {
            if (!pdfBoxInitialized) {
                PDFBoxResourceLoader.init(context.applicationContext)
                pdfBoxInitialized = true
            }
            PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val stripper = PDFTextStripper()
                val batch = ArrayList<BookPageEntity>(40)
                val maxExtractPages = doc.numberOfPages.coerceAtMost(totalPages)
                for (p in 1..maxExtractPages) {
                    yield()
                    stripper.startPage = p
                    stripper.endPage = p
                    val extracted = runCatching { stripper.getText(doc) }.getOrDefault("").trim()
                    if (extracted.isNotBlank()) {
                        batch.add(
                            BookPageEntity(
                                id = "${bookId}_p_$p",
                                bookId = bookId,
                                pageNumber = p,
                                chapterTitle = "$bookTitle • صفحہ $p",
                                arabicText = extracted.take(4000),
                                urduText = "",
                                volumeAndPage = "صفحہ $p از $totalPages"
                            )
                        )
                    }
                    if (batch.size >= 40) {
                        dao.insertBookPages(batch.toList())
                        batch.clear()
                    }
                }
                if (batch.isNotEmpty()) {
                    dao.insertBookPages(batch.toList())
                }
            }
        }
    }

    private suspend fun savePaginatedTextBook(
        bookId: String,
        title: String,
        author: String,
        format: BookFormat,
        localFilePath: String?,
        pages: List<BookPageEntity>
    ): LibraryBookItem {
        val meta = BookMetaEntity(
            id = bookId,
            title = title,
            author = author,
            sourceId = LibrarySource.USER_BOOKS.id,
            categoryId = BookCategory.FIQH.id,
            schoolOfThought = "ذاتی کتب خانہ (${format.urduLabel})",
            totalPages = pages.size,
            formatId = format.id,
            localFilePath = localFilePath,
            sourceUrl = null
        )
        dao.upsertBookMeta(meta)
        pages.chunked(30).forEach { batch ->
            yield()
            dao.insertBookPages(batch)
        }
        return meta.toDomain()
    }

    suspend fun createTextSource(
        title: String,
        contentText: String,
        format: BookFormat,
        author: String = "صارف کا شامل کردہ سورس",
        category: BookCategory = BookCategory.FIQH
    ): Result<LibraryBookItem> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = title.trim().ifBlank { "تحقیقی متن (${System.currentTimeMillis() % 10000})" }
            val cleanBody = contentText.trim()
            require(cleanBody.isNotBlank()) { "متن خالی ہے، براہِ کرم کچھ تحریر شامل کریں۔" }

            val bookId = "${format.id}_${UUID.randomUUID().toString().take(8)}"
            val chunks = paginateTextChunks(cleanBody, CHUNK_CHARS).ifEmpty { listOf(cleanBody) }
            val pages = chunks.mapIndexed { idx, chunk ->
                val pageNum = idx + 1
                BookPageEntity(
                    id = "${bookId}_p_$pageNum",
                    bookId = bookId,
                    pageNumber = pageNum,
                    chapterTitle = if (chunks.size == 1) cleanTitle else "صفحہ $pageNum",
                    arabicText = chunk,
                    urduText = "",
                    volumeAndPage = "صفحہ $pageNum"
                )
            }
            val meta = BookMetaEntity(
                id = bookId,
                title = cleanTitle,
                author = author.trim().ifBlank { "ذاتی سورس" },
                sourceId = LibrarySource.USER_BOOKS.id,
                categoryId = category.id,
                schoolOfThought = format.urduLabel,
                totalPages = pages.size,
                formatId = format.id,
                localFilePath = null,
                sourceUrl = null,
                isSelected = true,
                sourceStatus = "انڈیکس شدہ"
            )
            dao.upsertBookMeta(meta)
            pages.chunked(30).forEach { batch ->
                yield()
                dao.insertBookPages(batch)
            }
            // Also index top excerpt as a searchable passage so inline citations work immediately
            val firstChunk = chunks.first().take(700)
            dao.insertPassages(
                listOf(
                    PassageEntity(
                        id = "src_${bookId}_p1",
                        sourceId = LibrarySource.USER_BOOKS.id,
                        categoryId = category.id,
                        schoolOfThought = format.urduLabel,
                        bookTitle = cleanTitle,
                        author = meta.author,
                        volumeAndPage = "صفحہ 1 از ${pages.size}",
                        arabicSnippet = firstChunk,
                        urduTranslation = firstChunk.take(500),
                        keywordsJoined = cleanTitle.split(Regex("\\s+")).filter { it.length >= 2 }.joinToString("|"),
                        sourceUrl = null
                    )
                )
            )
            meta.toDomain()
        }
    }

    suspend fun addWebsiteUrlSource(
        rawUrl: String,
        customTitle: String = "",
        category: BookCategory = BookCategory.FIQH
    ): Result<LibraryBookItem> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = rawUrl.trim().let { u ->
                when {
                    u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true) -> u
                    else -> "https://$u"
                }
            }
            require(normalizedUrl.contains('.') && normalizedUrl.length >= 10) {
                "براہِ کرم درست ویب سائٹ لنک (URL) درج کریں"
            }

            var fetchedTitle = ""
            var fetchedBody = ""
            runCatching {
                val req = okhttp3.Request.Builder()
                    .url(normalizedUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AlBaheth/1.0")
                    .get()
                    .build()
                com.example.data.connectors.AppNetworkClient.fastApiClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val html = resp.body?.string().orEmpty()
                        fetchedTitle = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                            .find(html)?.groupValues?.getOrNull(1)
                            ?.let { stripHtmlToText(it) }
                            ?.take(120)
                            .orEmpty()
                        fetchedBody = stripHtmlToText(html).take(24000)
                    }
                }
            }

            val hostLabel = normalizedUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore("/")
            val finalTitle = customTitle.trim()
                .ifBlank { fetchedTitle }
                .ifBlank { hostLabel }
            val finalBody = fetchedBody.ifBlank {
                "ویب ماخذ: $finalTitle\nلنک: $normalizedUrl\n(مکمل متن آف لائن دستیاب نہیں تھا، براہِ راست لنک بطور حوالہ محفوظ ہے)"
            }
            val bookId = "url_${UUID.randomUUID().toString().take(8)}"
            val chunks = paginateTextChunks(finalBody, CHUNK_CHARS).ifEmpty { listOf(finalBody) }
            val pages = chunks.mapIndexed { idx, chunk ->
                val pageNum = idx + 1
                BookPageEntity(
                    id = "${bookId}_p_$pageNum",
                    bookId = bookId,
                    pageNumber = pageNum,
                    chapterTitle = if (chunks.size == 1) finalTitle else "$finalTitle • صفحہ $pageNum",
                    arabicText = chunk,
                    urduText = "",
                    volumeAndPage = "صفحہ $pageNum از ${chunks.size}",
                    sourceUrl = normalizedUrl
                )
            }
            val meta = BookMetaEntity(
                id = bookId,
                title = finalTitle,
                author = hostLabel,
                sourceId = LibrarySource.USER_BOOKS.id,
                categoryId = category.id,
                schoolOfThought = "ویب ماخذ",
                totalPages = pages.size,
                formatId = BookFormat.URL.id,
                localFilePath = null,
                sourceUrl = normalizedUrl,
                isSelected = true,
                sourceStatus = if (fetchedBody.isNotBlank()) "انڈیکس شدہ" else "لنک محفوظ"
            )
            dao.upsertBookMeta(meta)
            pages.chunked(30).forEach { batch ->
                yield()
                dao.insertBookPages(batch)
            }
            val firstChunk = chunks.first().take(700)
            dao.insertPassages(
                listOf(
                    PassageEntity(
                        id = "src_${bookId}_p1",
                        sourceId = LibrarySource.USER_BOOKS.id,
                        categoryId = category.id,
                        schoolOfThought = "ویب ماخذ",
                        bookTitle = finalTitle,
                        author = hostLabel,
                        volumeAndPage = "ویب صفحہ",
                        arabicSnippet = firstChunk,
                        urduTranslation = firstChunk.take(500),
                        keywordsJoined = finalTitle.split(Regex("\\s+")).filter { it.length >= 2 }.joinToString("|"),
                        sourceUrl = normalizedUrl
                    )
                )
            )
            meta.toDomain()
        }
    }

    suspend fun setBookSelected(bookId: String, isSelected: Boolean) = withContext(Dispatchers.IO) {
        dao.updateBookSelected(bookId, isSelected)
    }

    suspend fun setAllBooksSelected(isSelected: Boolean) = withContext(Dispatchers.IO) {
        dao.updateAllBooksSelected(isSelected)
    }

    suspend fun renameBook(bookId: String, newTitle: String) = withContext(Dispatchers.IO) {
        val cleaned = newTitle.trim()
        if (cleaned.isNotEmpty()) {
            dao.renameBookTitle(bookId, cleaned)
        }
    }

    private fun parseStreamedPlainTextToPages(
        stream: InputStream,
        bookId: String,
        stripHtml: Boolean
    ): List<BookPageEntity> {
        val pages = mutableListOf<BookPageEntity>()
        val buffer = StringBuilder()
        var pageNum = 1
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            var line: String? = reader.readLine()
            while (line != null) {
                val cleanLine = if (stripHtml) stripHtmlToText(line) else line
                if (cleanLine.isNotBlank()) {
                    buffer.appendLine(cleanLine)
                }
                if (buffer.length >= CHUNK_CHARS) {
                    val content = buffer.toString().trim()
                    pages.add(
                        BookPageEntity(
                            id = "${bookId}_p_$pageNum",
                            bookId = bookId,
                            pageNumber = pageNum,
                            chapterTitle = "صفحہ $pageNum",
                            arabicText = content,
                            urduText = "",
                            volumeAndPage = "صفحہ $pageNum"
                        )
                    )
                    pageNum++
                    buffer.clear()
                }
                line = reader.readLine()
            }
        }
        if (buffer.isNotBlank()) {
            val content = buffer.toString().trim()
            pages.add(
                BookPageEntity(
                    id = "${bookId}_p_$pageNum",
                    bookId = bookId,
                    pageNumber = pageNum,
                    chapterTitle = "صفحہ $pageNum",
                    arabicText = content,
                    urduText = "",
                    volumeAndPage = "صفحہ $pageNum"
                )
            )
        }
        return pages
    }

    private fun parseEpubToPages(epubFile: File, bookId: String): List<BookPageEntity> {
        val htmlEntries = linkedMapOf<String, String>()
        var opfPath: String? = null
        val spineOrder = mutableListOf<String>()

        ZipInputStream(epubFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name
                    val lower = name.lowercase()
                    when {
                        lower == "meta-inf/container.xml" -> {
                            val xml = zis.bufferedReader().readText()
                            opfPath = Regex("""full-path=["']([^"']+)["']""").find(xml)?.groupValues?.get(1)
                        }
                        lower.endsWith(".opf") -> {
                            val opfXml = zis.bufferedReader().readText()
                            spineOrder.addAll(extractOpfSpineHrefs(opfXml, name))
                        }
                        lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm") -> {
                            val text = stripHtmlToText(zis.bufferedReader().readText())
                            if (text.isNotBlank()) {
                                htmlEntries[name] = text
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val orderedChapters = if (spineOrder.isNotEmpty()) {
            val matched = spineOrder.mapNotNull { href ->
                htmlEntries[href] ?: htmlEntries.entries.firstOrNull { it.key.endsWith(href) }?.value
            }
            if (matched.isNotEmpty()) matched else htmlEntries.values.toList()
        } else {
            htmlEntries.values.toList()
        }

        val pages = mutableListOf<BookPageEntity>()
        var pageNum = 1
        orderedChapters.forEachIndexed { chIdx, chapterText ->
            val chunks = paginateTextChunks(chapterText, CHUNK_CHARS)
            chunks.forEach { chunk ->
                pages.add(
                    BookPageEntity(
                        id = "${bookId}_p_$pageNum",
                        bookId = bookId,
                        pageNumber = pageNum,
                        chapterTitle = "باب ${chIdx + 1}",
                        arabicText = chunk,
                        urduText = "",
                        volumeAndPage = "صفحہ $pageNum"
                    )
                )
                pageNum++
            }
        }
        return pages
    }

    private fun extractOpfSpineHrefs(opfXml: String, opfEntryName: String): List<String> {
        val baseDir = opfEntryName.substringBeforeLast('/', "")
        val idToHref = mutableMapOf<String, String>()
        val spineIds = mutableListOf<String>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(opfXml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "item" -> {
                            val id = parser.getAttributeValue(null, "id")
                            val href = parser.getAttributeValue(null, "href")
                            if (!id.isNullOrBlank() && !href.isNullOrBlank()) {
                                idToHref[id] = if (baseDir.isBlank()) href else "$baseDir/$href"
                            }
                        }
                        "itemref" -> {
                            val idref = parser.getAttributeValue(null, "idref")
                            if (!idref.isNullOrBlank()) spineIds.add(idref)
                        }
                    }
                }
                event = parser.next()
            }
        }
        return spineIds.mapNotNull { idToHref[it] }
    }

    private fun parseDocxOrOdtToPages(file: File, bookId: String, isOdt: Boolean): List<BookPageEntity> {
        val targetXmlPath = if (isOdt) "content.xml" else "word/document.xml"
        var xmlContent: String? = null
        ZipInputStream(file.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.equals(targetXmlPath, ignoreCase = true)) {
                    xmlContent = zis.bufferedReader().readText()
                    break
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val rawXml = xmlContent ?: return emptyList()
        val sb = StringBuilder()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(rawXml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.TEXT -> sb.append(parser.text)
                    XmlPullParser.END_TAG -> {
                        if (parser.name.endsWith(":p") || parser.name == "p" || parser.name == "text:p") {
                            sb.append('\n')
                        }
                    }
                }
                event = parser.next()
            }
        }
        val chunks = paginateTextChunks(sb.toString(), CHUNK_CHARS)
        return chunks.mapIndexed { idx, chunk ->
            val pNum = idx + 1
            BookPageEntity(
                id = "${bookId}_p_$pNum",
                bookId = bookId,
                pageNumber = pNum,
                chapterTitle = "صفحہ $pNum",
                arabicText = chunk,
                urduText = "",
                volumeAndPage = "صفحہ $pNum"
            )
        }
    }

    private fun parseJsonToPages(jsonText: String, bookId: String): List<BookPageEntity> {
        val trimmed = jsonText.trim()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("records") ?: obj.optJSONArray("passages") ?: JSONArray().put(obj)
        }
        val pages = mutableListOf<BookPageEntity>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val arabic = item.optString("arabicSnippet").ifBlank { item.optString("arabic_snippet") }
                .ifBlank { item.optString("text") }
            val urdu = item.optString("urduTranslation").ifBlank { item.optString("urdu_translation") }
            val volPage = item.optString("volumeAndPage").ifBlank { item.optString("volume_and_page") }
                .ifBlank { "صفحہ ${i + 1}" }
            val title = item.optString("bookTitle").ifBlank { item.optString("book_title") }
                .ifBlank { "صفحہ ${i + 1}" }
            val url = item.optString("sourceUrl").ifBlank { item.optString("source_url") }
                .takeIf { !BookLinkSanitizer.isBareLibraryRootUrl(it) && (it.startsWith("http://") || it.startsWith("https://")) }
            if (arabic.isBlank() && urdu.isBlank()) continue
            val pNum = pages.size + 1
            pages.add(
                BookPageEntity(
                    id = "${bookId}_p_$pNum",
                    bookId = bookId,
                    pageNumber = pNum,
                    chapterTitle = title,
                    arabicText = arabic.ifBlank { urdu },
                    urduText = if (arabic.isNotBlank()) urdu else "",
                    volumeAndPage = volPage,
                    sourceUrl = url
                )
            )
        }
        return pages
    }

    private fun stripHtmlToText(html: String): String {
        return html
            .replace(SCRIPT_STYLE_REGEX, " ")
            .replace(Regex("</(p|div|h1|h2|h3|h4|li|br|tr)>", RegexOption.IGNORE_CASE), "\n")
            .replace(HTML_TAG_REGEX, " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun copyUriToFile(uri: Uri, dest: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("فائل تک رسائی ممکن نہیں ہو سکی")
        input.use { src ->
            dest.outputStream().use { out ->
                src.copyTo(out, bufferSize = 65536)
            }
        }
    }

    private fun resolveFileName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "document_${System.currentTimeMillis()}.txt"
    }
}

private const val BASE_SHAMELA = "https://shamela.ws"
