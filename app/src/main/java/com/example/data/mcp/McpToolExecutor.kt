package com.example.data.mcp

import com.example.data.connectors.AlJamiConnector
import com.example.data.connectors.AqidahKalamConnector
import com.example.data.connectors.ImportedBooksConnector
import com.example.data.connectors.LibraryConnector
import com.example.data.connectors.ScholarlyArchiveConnector
import com.example.data.connectors.ShamelaConnector
import com.example.data.connectors.TurathConnector
import com.example.data.connectors.VectorSearchRetriever
import com.example.data.local.McpServerEntity
import com.example.data.local.ScholarlyDao
import com.example.data.model.BookCategory
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.SearchFilters
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class McpToolExecutor(
    private val dao: ScholarlyDao,
    private val mcpClient: McpClient = McpClient()
) {
    companion object {
        private val CONTAINS_ARABIC_SCRIPT = Regex("\\p{InArabic}")
    }

    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )
    private val shamelaConnector = ShamelaConnector(dao)
    private val alJamiConnector = AlJamiConnector(dao)
    private val turathConnector = TurathConnector(dao)
    private val aqidahKalamConnector = AqidahKalamConnector(dao)
    private val importedBooksConnector = ImportedBooksConnector(dao)
    private val secondaryConnectors: List<LibraryConnector> = listOf(
        shamelaConnector,
        turathConnector,
        aqidahKalamConnector,
        ScholarlyArchiveConnector(dao)
    )
    private val alJamiRetriever = VectorSearchRetriever(listOf(alJamiConnector))
    private val secondaryRetriever = VectorSearchRetriever(secondaryConnectors)
    private val unreachableRemoteMcpCache = ConcurrentHashMap<String, Boolean>()
    @Volatile
    private var serversSeeded = false

    suspend fun ensureDefaultServersSeeded() = withContext(Dispatchers.IO) {
        if (serversSeeded) return@withContext
        val existingServers = dao.getMcpServers()
        val existingIds = existingServers.map { it.id }.toSet()
        val defaults = listOf(
            McpServerEntity(
                id = "mcp_shamela_default",
                nameUrdu = "مکتبہ شاملہ (shamela.ws)",
                sourceId = LibrarySource.SHAMELA.id,
                endpointUrl = "",
                apiKey = "",
                authHeaderName = "Authorization",
                isEnabled = true,
                isPrimaryDefault = true,
                isCustom = false,
                connectionStateName = McpConnectionState.LOCAL_INDEX.name,
                lastStatusDetail = "اولین ترجیح #1 • شاملہ ویب و مقامی انڈیکس فعال"
            ),
            McpServerEntity(
                id = "mcp_turath_default",
                nameUrdu = "التراث لائبریری (turath.io)",
                sourceId = LibrarySource.TURATH.id,
                endpointUrl = "",
                apiKey = "",
                authHeaderName = "Authorization",
                isEnabled = true,
                isPrimaryDefault = false,
                isCustom = false,
                connectionStateName = McpConnectionState.LOCAL_INDEX.name,
                lastStatusDetail = "دوسری ترجیح #2 • التراث (turath.io) لائیو و مقامی انڈیکس فعال"
            ),
            McpServerEntity(
                id = "mcp_al_jami_default",
                nameUrdu = "الجامع الکبیر (aljam3.com)",
                sourceId = LibrarySource.AL_JAMI.id,
                endpointUrl = AlJamiConnector.MCP_URL,
                apiKey = "",
                authHeaderName = "Authorization",
                isEnabled = true,
                isPrimaryDefault = false,
                isCustom = false,
                connectionStateName = McpConnectionState.LOCAL_INDEX.name,
                lastStatusDetail = "تیسری ترجیح #3 • الجامع الکبیر (aljam3.com + مقامی انڈیکس)"
            ),
            McpServerEntity(
                id = "mcp_aqidah_default",
                nameUrdu = "مکتبہ عقائد و علمِ کلام (اہلِ سنت)",
                sourceId = LibrarySource.AQIDAH_KALAM.id,
                endpointUrl = "",
                apiKey = "",
                authHeaderName = "Authorization",
                isEnabled = true,
                isPrimaryDefault = false,
                isCustom = false,
                connectionStateName = McpConnectionState.LOCAL_INDEX.name,
                lastStatusDetail = "عقائدِ طحاویہ، نسفیہ، الابانہ و کتبِ علمِ کلام فعال"
            ),
            McpServerEntity(
                id = "mcp_archives_default",
                nameUrdu = "کتبِ حدیث و تفسیر ذخائر",
                sourceId = LibrarySource.ARCHIVES.id,
                endpointUrl = "",
                apiKey = "",
                authHeaderName = "Authorization",
                isEnabled = true,
                isPrimaryDefault = false,
                isCustom = false,
                connectionStateName = McpConnectionState.LOCAL_INDEX.name,
                lastStatusDetail = "متصل علمی ذخائر فعال"
            )
        ).filter { it.id !in existingIds }

        if (defaults.isNotEmpty()) {
            dao.insertMcpServers(defaults)
        }

        // Upgrade existing installs so Shamela is primary default (#1), Turath #2, Al-Jami #3
        existingServers.firstOrNull { it.id == "mcp_shamela_default" && !it.isPrimaryDefault }?.let { srv ->
            dao.upsertMcpServer(
                srv.copy(
                    isPrimaryDefault = true,
                    lastStatusDetail = "اولین ترجیح #1 • شاملہ ویب و مقامی انڈیکس فعال"
                )
            )
        }
        existingServers.firstOrNull { it.id == "mcp_turath_default" && !it.lastStatusDetail.contains("#2") }?.let { srv ->
            dao.upsertMcpServer(
                srv.copy(lastStatusDetail = "دوسری ترجیح #2 • التراث (turath.io) لائیو و مقامی انڈیکس فعال")
            )
        }
        existingServers.firstOrNull { it.id == "mcp_al_jami_default" && it.isPrimaryDefault }?.let { srv ->
            dao.upsertMcpServer(
                srv.copy(
                    isPrimaryDefault = false,
                    lastStatusDetail = "تیسری ترجیح #3 • الجامع الکبیر (aljam3.com + مقامی انڈیکس)"
                )
            )
        }
        serversSeeded = true
    }

    suspend fun testServerConnection(server: McpServerConfig): McpServerConfig {
        if (!server.isEnabled) {
            val updated = server.copy(
                connectionState = McpConnectionState.DISABLED,
                lastStatusDetail = "سرور غیر فعال ہے"
            )
            dao.upsertMcpServer(McpServerEntity.fromDomain(updated))
            return updated
        }

        if (server.endpointUrl.isBlank()) {
            val localCount = dao.countBySource(server.source.id)
            val updated = server.copy(
                connectionState = McpConnectionState.LOCAL_INDEX,
                lastStatusDetail = "مقامی انڈیکس فعال ($localCount نصوص)"
            )
            dao.upsertMcpServer(McpServerEntity.fromDomain(updated))
            return updated
        }

        unreachableRemoteMcpCache.remove(server.endpointUrl.trim())
        val handshake = mcpClient.testAndDiscoverTools(server)
        val updated = server.copy(
            connectionState = if (handshake.reachable) {
                McpConnectionState.CONNECTED
            } else {
                unreachableRemoteMcpCache[server.endpointUrl.trim()] = true
                McpConnectionState.DISCONNECTED
            },
            lastStatusDetail = handshake.detailMessage,
            discoveredTools = handshake.tools
        )
        dao.upsertMcpServer(McpServerEntity.fromDomain(updated))
        return updated
    }

    suspend fun executeToolCall(
        toolName: String,
        arguments: JSONObject,
        filters: SearchFilters
    ): McpToolExecutionOutcome {
        val argsMap = buildMap<String, String> {
            val keys = arguments.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = arguments.optString(k)
                if (v.isNotBlank()) put(k, v)
            }
        }
        return executeToolCall(toolName, argsMap, filters)
    }

    suspend fun executeToolCall(
        toolName: String,
        arguments: Map<String, String>,
        filters: SearchFilters
    ): McpToolExecutionOutcome = withContext(Dispatchers.IO) {
        ensureDefaultServersSeeded()
        val servers = dao.getMcpServers().map { it.toDomain() }

        val outcome = when (toolName) {
            "search_aljami" -> executeSearchAlJami(arguments, servers, filters)
            "get_aljami_reference" -> executeGetAlJamiReference(arguments, servers)
            "search_connected_libraries" -> executeSearchConnectedLibraries(arguments, servers, filters)
            else -> McpToolExecutionOutcome(
                toolResult = McpToolCallResult(
                    toolName = toolName,
                    serverName = "MCP Router",
                    isRemote = false,
                    success = false,
                    payloadJson = mapAdapter.toJson(mapOf("error" to "Unknown MCP tool: $toolName")),
                    matchedCount = 0
                ),
                retrievedPassages = emptyList()
            )
        }
        if (filters.restrictToSelectedSources) {
            val filtered = outcome.retrievedPassages.filter { it.bookTitle in filters.selectedBookTitles }
            outcome.copy(
                retrievedPassages = filtered,
                toolResult = outcome.toolResult.copy(matchedCount = filtered.size)
            )
        } else {
            outcome
        }
    }

    private suspend fun executeSearchAlJami(
        arguments: Map<String, String>,
        servers: List<McpServerConfig>,
        filters: SearchFilters
    ): McpToolExecutionOutcome {
        val query = arguments["query"].orEmpty().trim()
        val categoryStr = arguments["category"]?.trim()?.takeIf { it.isNotBlank() }
        val authorStr = arguments["author"]?.trim()?.takeIf { it.isNotBlank() }

        val alJamiServer = servers.firstOrNull { it.source == LibrarySource.AL_JAMI }
        if (alJamiServer == null || !alJamiServer.isEnabled) {
            return McpToolExecutionOutcome(
                toolResult = McpToolCallResult(
                    toolName = "search_aljami",
                    serverName = "الجامع الکبیر",
                    isRemote = false,
                    success = true,
                    payloadJson = mapAdapter.toJson(
                        mapOf("status" to "disabled", "matches" to emptyList<Any>())
                    ),
                    matchedCount = 0
                ),
                retrievedPassages = emptyList()
            )
        }

        // 1. Try active external MCP endpoint only if not already cached as unreachable this session
        val endpoint = alJamiServer.endpointUrl.trim()
        if (endpoint.isNotBlank() && query.isNotBlank() && unreachableRemoteMcpCache[endpoint] != true) {
            val remoteArgs = buildMap<String, String> {
                put("query", query)
                categoryStr?.let { put("category", it) }
                authorStr?.let { put("author", it) }
            }
            val remoteCall = withTimeoutOrNull(2200L) {
                mcpClient.callTool(alJamiServer, "search_aljami", remoteArgs)
            }

            if (remoteCall != null && remoteCall.isSuccess) {
                val rawText = remoteCall.getOrThrow()
                updateServerStatus(alJamiServer, McpConnectionState.CONNECTED, "لائیو جواب موصول ہوا")
                val parsed = parsePassagesFromMcpPayload(rawText, LibrarySource.AL_JAMI)
                if (parsed.isNotEmpty()) {
                    return McpToolExecutionOutcome(
                        toolResult = McpToolCallResult(
                            toolName = "search_aljami",
                            serverName = alJamiServer.nameUrdu,
                            isRemote = true,
                            success = true,
                            payloadJson = rawText,
                            matchedCount = parsed.size
                        ),
                        retrievedPassages = parsed
                    )
                }
            } else {
                unreachableRemoteMcpCache[endpoint] = true
                updateServerStatus(
                    alJamiServer,
                    McpConnectionState.LOCAL_INDEX,
                    "مقامی تیز انڈیکس + aljam3.com ویب لنکس فعال"
                )
            }
        }

        // 2. Fallback / Local Room MCP Al-Jami' index
        val effectiveCategory = filters.selectedCategory
            ?: categoryStr?.let { BookCategory.entries.firstOrNull { c -> c.id == it || c.urduName == it } }
        val effectiveAuthor = filters.selectedAuthor ?: authorStr
        val localMatches = alJamiRetriever.retrieve(
            query = query,
            filters = SearchFilters(
                selectedSources = setOf(LibrarySource.AL_JAMI),
                selectedCategory = effectiveCategory,
                selectedAuthor = effectiveAuthor
            )
        )

        val liveAlJamiPassages = if (localMatches.size < 2 && query.length >= 3 && CONTAINS_ARABIC_SCRIPT.containsMatchIn(query)) {
            val compactQuery = VectorSearchRetriever.extractCompactSearchKeywords(query)
            withTimeoutOrNull(1800L) {
                val links = alJamiConnector.searchLiveVerifiedLinks(compactQuery.ifBlank { query }).take(2)
                links.mapIndexedNotNull { idx, (articleTitle, articleUrl) ->
                    val pages = alJamiConnector.fetchBookPagesFromArticle(articleUrl, articleTitle)
                    val firstPage = pages.firstOrNull()
                    val snippet = firstPage?.arabicText?.take(550).orEmpty()
                    if (snippet.isBlank()) null
                    else LibraryPassage(
                        id = "aljami_live_${articleUrl.hashCode()}_$idx",
                        source = LibrarySource.AL_JAMI,
                        category = effectiveCategory ?: BookCategory.FIQH,
                        schoolOfThought = "الجامع الکبیر (aljam3.com)",
                        bookTitle = articleTitle,
                        author = "الجامع الکبیر",
                        volumeAndPage = firstPage?.volumeAndPage ?: "مضمون / صفحہ",
                        arabicSnippet = snippet,
                        urduTranslation = "الجامع الکبیر ($articleTitle) سے حاصل شدہ لائیو اقتباس۔",
                        keywords = emptyList(),
                        relevanceScore = 0.72,
                        sourceUrl = articleUrl
                    )
                }
            }.orEmpty()
        } else {
            emptyList()
        }

        val matches = (localMatches + liveAlJamiPassages).distinctBy { it.id }
        return McpToolExecutionOutcome(
            toolResult = McpToolCallResult(
                toolName = "search_aljami",
                serverName = alJamiServer.nameUrdu,
                isRemote = liveAlJamiPassages.isNotEmpty(),
                success = true,
                payloadJson = passagesToJsonPayload("search_aljami", matches),
                matchedCount = matches.size
            ),
            retrievedPassages = matches
        )
    }

    private suspend fun executeGetAlJamiReference(
        arguments: Map<String, String>,
        servers: List<McpServerConfig>
    ): McpToolExecutionOutcome {
        val referenceId = arguments["reference_id"].orEmpty().trim()
        val bookTitle = arguments["book_title"].orEmpty().trim()
        val alJamiServer = servers.firstOrNull { it.source == LibrarySource.AL_JAMI }

        if (alJamiServer != null && alJamiServer.isEnabled && alJamiServer.endpointUrl.isNotBlank()) {
            val remoteCall = mcpClient.callTool(alJamiServer, "get_aljami_reference", arguments)
            if (remoteCall.isSuccess) {
                val raw = remoteCall.getOrThrow()
                val parsed = parsePassagesFromMcpPayload(raw, LibrarySource.AL_JAMI)
                if (parsed.isNotEmpty()) {
                    return McpToolExecutionOutcome(
                        toolResult = McpToolCallResult(
                            toolName = "get_aljami_reference",
                            serverName = alJamiServer.nameUrdu,
                            isRemote = true,
                            success = true,
                            payloadJson = raw,
                            matchedCount = parsed.size
                        ),
                        retrievedPassages = parsed
                    )
                }
            }
        }

        val foundEntity = if (referenceId.isNotBlank()) {
            dao.getPassageById(referenceId)
        } else null

        val matches = when {
            foundEntity != null -> listOf(foundEntity.toDomain(1.0))
            bookTitle.isNotBlank() -> dao.getAllPassages()
                .filter { it.bookTitle.contains(bookTitle, ignoreCase = true) }
                .map { it.toDomain(1.0) }
            else -> emptyList()
        }

        return McpToolExecutionOutcome(
            toolResult = McpToolCallResult(
                toolName = "get_aljami_reference",
                serverName = alJamiServer?.nameUrdu ?: "الجامع الکبیر",
                isRemote = false,
                success = matches.isNotEmpty(),
                payloadJson = passagesToJsonPayload("get_aljami_reference", matches),
                matchedCount = matches.size
            ),
            retrievedPassages = matches
        )
    }

    private suspend fun executeSearchConnectedLibraries(
        arguments: Map<String, String>,
        servers: List<McpServerConfig>,
        filters: SearchFilters
    ): McpToolExecutionOutcome = coroutineScope {
        val query = arguments["query"].orEmpty().trim()
        val libraryFilter = arguments["library_filter"].orEmpty().trim()

        val otherServers = servers.filter {
            it.isEnabled && it.id != "mcp_al_jami_default"
        }.filter { server ->
            libraryFilter.isBlank() ||
                server.source.id.equals(libraryFilter, ignoreCase = true) ||
                server.nameUrdu.contains(libraryFilter)
        }

        val remoteResults = otherServers
            .filter { it.endpointUrl.isNotBlank() && unreachableRemoteMcpCache[it.endpointUrl.trim()] != true }
            .map { server ->
                async {
                    val res = withTimeoutOrNull(2200L) {
                        mcpClient.callTool(server, "search_connected_libraries", mapOf("query" to query))
                    }
                    if (res != null && res.isSuccess) {
                        updateServerStatus(server, McpConnectionState.CONNECTED, "لائیو جواب موصول ہوا")
                        parsePassagesFromMcpPayload(res.getOrThrow(), server.source)
                    } else {
                        unreachableRemoteMcpCache[server.endpointUrl.trim()] = true
                        updateServerStatus(server, McpConnectionState.LOCAL_INDEX, "مقامی انڈیکس فعال")
                        emptyList()
                    }
                }
            }.awaitAll().flatten()

        val enabledLocalSources = otherServers.map { it.source }.toSet()
        val effectiveSources = if (filters.selectedSources.isNotEmpty()) {
            filters.selectedSources.intersect(enabledLocalSources)
        } else {
            enabledLocalSources
        }

        val localMatchesAsync = async {
            if (effectiveSources.isNotEmpty()) {
                secondaryRetriever.retrieve(
                    query = query,
                    filters = filters.copy(selectedSources = effectiveSources)
                )
            } else {
                emptyList()
            }
        }

        val shamelaLiveAsync = async {
            val shamelaEnabled = LibrarySource.SHAMELA in enabledLocalSources &&
                (filters.selectedSources.isEmpty() || LibrarySource.SHAMELA in filters.selectedSources)
            val compactQuery = VectorSearchRetriever.extractCompactSearchKeywords(query)
            if (shamelaEnabled && compactQuery.length >= 2 && CONTAINS_ARABIC_SCRIPT.containsMatchIn(compactQuery)) {
                withTimeoutOrNull(2000L) {
                    val links = shamelaConnector.searchLiveVerifiedLinks(compactQuery).take(2)
                    links.mapIndexedNotNull { idx, (bookTitle, bookUrl) ->
                        val bookId = Regex("""/book/(\d+)""").find(bookUrl)?.groupValues?.get(1)
                        val page = bookId?.let { shamelaConnector.fetchBookPage(it, 1) }
                        val snippet = page?.arabicText?.take(520).orEmpty()
                        if (snippet.isBlank()) null
                        else LibraryPassage(
                            id = "shamela_live_${bookUrl.hashCode()}_$idx",
                            source = LibrarySource.SHAMELA,
                            category = filters.selectedCategory ?: BookCategory.FIQH,
                            schoolOfThought = "مکتبہ شاملہ (shamela.ws)",
                            bookTitle = bookTitle,
                            author = "المکتبہ الشاملہ",
                            volumeAndPage = page?.volumeAndPage ?: "مکتبہ شاملہ کتاب",
                            arabicSnippet = snippet,
                            urduTranslation = "مکتبہ شاملہ ($bookTitle) سے حاصل شدہ لائیو حوالہ۔",
                            keywords = emptyList(),
                            relevanceScore = 0.78,
                            sourceUrl = page?.pageUrl ?: bookUrl
                        )
                    }
                }.orEmpty()
            } else {
                emptyList()
            }
        }

        val turathLiveAsync = async {
            val turathEnabled = LibrarySource.TURATH in enabledLocalSources &&
                (filters.selectedSources.isEmpty() || LibrarySource.TURATH in filters.selectedSources)
            val compactQuery = VectorSearchRetriever.extractCompactSearchKeywords(query)
            if (turathEnabled && compactQuery.length >= 2 && CONTAINS_ARABIC_SCRIPT.containsMatchIn(compactQuery)) {
                withTimeoutOrNull(2200L) {
                    turathConnector.searchLivePassages(compactQuery)
                }.orEmpty()
            } else {
                emptyList()
            }
        }

        val importedBooksAsync = async {
            val userBooksAllowed = filters.selectedSources.isEmpty() ||
                LibrarySource.USER_BOOKS in filters.selectedSources
            if (userBooksAllowed && query.isNotBlank()) {
                importedBooksConnector.searchImportedBooks(query)
            } else {
                emptyList()
            }
        }

        // Priority order: User Books -> Shamela (#1) -> Turath (#2) -> Local/Remote others
        val merged = (
            importedBooksAsync.await() +
                shamelaLiveAsync.await() +
                localMatchesAsync.await() +
                turathLiveAsync.await() +
                remoteResults
            ).distinctBy { it.id }
            .sortedWith(
                compareByDescending<LibraryPassage> { it.relevanceScore }
                    .thenBy { VectorSearchRetriever.sourcePriorityRank(it.source) }
            )
        val combined = merged

        McpToolExecutionOutcome(
            toolResult = McpToolCallResult(
                toolName = "search_connected_libraries",
                serverName = "متصل لائبریریاں",
                isRemote = remoteResults.isNotEmpty(),
                success = true,
                payloadJson = passagesToJsonPayload("search_connected_libraries", combined),
                matchedCount = combined.size
            ),
            retrievedPassages = combined
        )
    }

    private suspend fun updateServerStatus(
        server: McpServerConfig,
        state: McpConnectionState,
        detail: String
    ) {
        val updated = server.copy(connectionState = state, lastStatusDetail = detail)
        dao.upsertMcpServer(McpServerEntity.fromDomain(updated))
    }

    private fun passagesToJsonPayload(toolName: String, passages: List<LibraryPassage>): String {
        val matchesList = passages.map { p ->
            buildMap<String, Any?> {
                put("reference_id", p.id)
                put("source", p.source.urduName)
                put("source_id", p.source.id)
                put("category", p.category.urduName)
                put("category_id", p.category.id)
                put("school_of_thought", p.schoolOfThought)
                put("book_title", p.bookTitle)
                put("author", p.author)
                put("volume_and_page", p.volumeAndPage)
                put("arabic_snippet", p.arabicSnippet)
                put("urdu_translation", p.urduTranslation)
                put("relevance_score", String.format("%.2f", p.relevanceScore))
                p.sourceUrl?.let { put("source_url", it) }
            }
        }
        return mapAdapter.toJson(
            mapOf(
                "tool" to toolName,
                "total_matches" to passages.size,
                "relevance_guidance" to "صرف وہی حوالہ منتخب کریں جو صارف کے اصل سوال سے براہِ راست جڑا ہو؛ غیر متعلقہ نتائج کو ہرگز جواب یا حوالہ جات میں شامل نہ کریں۔",
                "matches" to matchesList
            )
        )
    }

    private fun parsePassagesFromMcpPayload(raw: String, fallbackSource: LibrarySource): List<LibraryPassage> {
        return runCatching {
            val trimmed = raw.trim()
            val array = when {
                trimmed.startsWith("[") -> org.json.JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("matches") ?: obj.optJSONArray("results") ?: org.json.JSONArray().put(obj)
                }
                else -> return emptyList()
            }
            val list = mutableListOf<LibraryPassage>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val book = item.optString("book_title").ifBlank { item.optString("bookTitle") }
                val arabic = item.optString("arabic_snippet").ifBlank { item.optString("arabicSnippet") }
                val urdu = item.optString("urdu_translation").ifBlank {
                    item.optString("urduTranslation").ifBlank { item.optString("text") }
                }
                if (book.isBlank() && arabic.isBlank() && urdu.isBlank()) continue
                list.add(
                    LibraryPassage(
                        id = item.optString("reference_id").ifBlank { "remote_mcp_${fallbackSource.id}_$i" },
                        source = fallbackSource,
                        category = BookCategory.fromId(item.optString("category_id", "hadith")),
                        schoolOfThought = item.optString("school_of_thought", "مستند MCP ماخذ"),
                        bookTitle = book.ifBlank { fallbackSource.urduName },
                        author = item.optString("author", "مصنف"),
                        volumeAndPage = item.optString("volume_and_page").ifBlank { item.optString("page", "MCP") },
                        arabicSnippet = arabic.ifBlank { urdu },
                        urduTranslation = urdu.ifBlank { arabic },
                        keywords = emptyList(),
                        relevanceScore = 1.0,
                        sourceUrl = item.optString("source_url")
                            .ifBlank { item.optString("url") }
                            .ifBlank { item.optString("link") }
                            .takeIf { it.startsWith("http://") || it.startsWith("https://") }
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }
}

data class McpToolExecutionOutcome(
    val toolResult: McpToolCallResult,
    val retrievedPassages: List<LibraryPassage>
)
