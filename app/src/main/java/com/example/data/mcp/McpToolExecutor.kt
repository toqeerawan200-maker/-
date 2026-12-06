package com.example.data.mcp

import com.example.data.connectors.AlJamiConnector
import com.example.data.connectors.LibraryConnector
import com.example.data.connectors.ScholarlyArchiveConnector
import com.example.data.connectors.ShamelaConnector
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
import org.json.JSONObject

class McpToolExecutor(
    private val dao: ScholarlyDao,
    private val mcpClient: McpClient = McpClient()
) {
    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )
    private val alJamiConnector = AlJamiConnector(dao)
    private val secondaryConnectors: List<LibraryConnector> = listOf(
        ShamelaConnector(dao),
        ScholarlyArchiveConnector(dao)
    )
    private val alJamiRetriever = VectorSearchRetriever(listOf(alJamiConnector))
    private val secondaryRetriever = VectorSearchRetriever(secondaryConnectors)

    suspend fun ensureDefaultServersSeeded() = withContext(Dispatchers.IO) {
        if (dao.countMcpServers() > 0) return@withContext
        val defaults = listOf(
            McpServerEntity(
                id = "mcp_al_jami_default",
                nameUrdu = "الجامع الکبیر (Al-Jami')",
                sourceId = LibrarySource.AL_JAMI.id,
                endpointUrl = "",
                apiKey = "",
                authHeaderName = "Authorization",
                isEnabled = true,
                isPrimaryDefault = true,
                isCustom = false,
                connectionStateName = McpConnectionState.LOCAL_INDEX.name,
                lastStatusDetail = "بنیادی ڈیفالٹ MCP ماخذ (مقامی انڈیکس فعال)"
            ),
            McpServerEntity(
                id = "mcp_shamela_default",
                nameUrdu = "مکتبہ شاملہ (Shamela MCP)",
                sourceId = LibrarySource.SHAMELA.id,
                endpointUrl = "",
                apiKey = "",
                authHeaderName = "Authorization",
                isEnabled = true,
                isPrimaryDefault = false,
                isCustom = false,
                connectionStateName = McpConnectionState.LOCAL_INDEX.name,
                lastStatusDetail = "مقامی شاملہ انڈیکس فعال"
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
        )
        dao.insertMcpServers(defaults)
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

        val handshake = mcpClient.testAndDiscoverTools(server)
        val updated = server.copy(
            connectionState = if (handshake.reachable) {
                McpConnectionState.CONNECTED
            } else {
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

        when (toolName) {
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
    }

    private suspend fun executeSearchAlJami(
        arguments: Map<String, String>,
        servers: List<McpServerConfig>,
        filters: SearchFilters
    ): McpToolExecutionOutcome {
        val query = arguments["query"].orEmpty().trim()
        val categoryStr = arguments["category"]?.trim()?.takeIf { it.isNotBlank() }
        val authorStr = arguments["author"]?.trim()?.takeIf { it.isNotBlank() }

        val alJamiServer = servers.firstOrNull { it.isPrimaryDefault || it.source == LibrarySource.AL_JAMI }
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

        // 1. Try active external MCP endpoint if configured
        if (alJamiServer.endpointUrl.isNotBlank()) {
            val remoteArgs = JSONObject().apply {
                put("query", query)
                categoryStr?.let { put("category", it) }
                authorStr?.let { put("author", it) }
            }
            val remoteCall = mcpClient.callTool(alJamiServer, "search_aljami", remoteArgs)
            if (remoteCall.isSuccess) {
                val rawText = remoteCall.getOrThrow()
                updateServerStatus(alJamiServer, McpConnectionState.CONNECTED, "لائیو MCP جواب موصول ہوا")
                val parsed = parsePassagesFromMcpPayload(rawText, LibrarySource.AL_JAMI)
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
            } else {
                updateServerStatus(
                    alJamiServer,
                    McpConnectionState.DISCONNECTED,
                    "ریموٹ MCP ناکام — مقامی انڈیکس استعمال ہوا"
                )
            }
        }

        // 2. Fallback / Local Room MCP Al-Jami' index
        val effectiveCategory = filters.selectedCategory
            ?: categoryStr?.let { BookCategory.entries.firstOrNull { c -> c.id == it || c.urduName == it } }
        val effectiveAuthor = filters.selectedAuthor ?: authorStr
        val matches = alJamiRetriever.retrieve(
            query = query,
            filters = SearchFilters(
                selectedSources = setOf(LibrarySource.AL_JAMI),
                selectedCategory = effectiveCategory,
                selectedAuthor = effectiveAuthor
            )
        )
        return McpToolExecutionOutcome(
            toolResult = McpToolCallResult(
                toolName = "search_aljami",
                serverName = alJamiServer.nameUrdu,
                isRemote = false,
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
        val alJamiServer = servers.firstOrNull { it.isPrimaryDefault || it.source == LibrarySource.AL_JAMI }

        if (alJamiServer != null && alJamiServer.isEnabled && alJamiServer.endpointUrl.isNotBlank()) {
            val remoteArgs = JSONObject().apply {
                arguments.forEach { (k, v) -> put(k, v) }
            }
            val remoteCall = mcpClient.callTool(alJamiServer, "get_aljami_reference", remoteArgs)
            if (remoteCall.isSuccess) {
                val raw = remoteCall.getOrThrow()
                val parsed = parsePassagesFromMcpPayload(raw, LibrarySource.AL_JAMI)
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
            it.isEnabled && !it.isPrimaryDefault && it.id != "mcp_al_jami_default"
        }.filter { server ->
            libraryFilter.isBlank() ||
                server.source.id.equals(libraryFilter, ignoreCase = true) ||
                server.nameUrdu.contains(libraryFilter)
        }

        val remoteResults = otherServers
            .filter { it.endpointUrl.isNotBlank() }
            .map { server ->
                async {
                    val toolArgs = JSONObject().put("query", query)
                    val res = mcpClient.callTool(server, "search_connected_libraries", toolArgs)
                    if (res.isSuccess) {
                        updateServerStatus(server, McpConnectionState.CONNECTED, "لائیو MCP جواب موصول ہوا")
                        parsePassagesFromMcpPayload(res.getOrThrow(), server.source)
                    } else {
                        updateServerStatus(server, McpConnectionState.DISCONNECTED, "ریموٹ رابطہ منقطع")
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

        val localMatches = if (effectiveSources.isNotEmpty()) {
            secondaryRetriever.retrieve(
                query = query,
                filters = filters.copy(selectedSources = effectiveSources)
            )
        } else {
            emptyList()
        }

        val combined = (remoteResults + localMatches).distinctBy { it.id }

        McpToolExecutionOutcome(
            toolResult = McpToolCallResult(
                toolName = "search_connected_libraries",
                serverName = "متصل MCP لائبریریاں",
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
                p.sourceUrl?.let { put("source_url", it) }
            }
        }
        return mapAdapter.toJson(
            mapOf(
                "tool" to toolName,
                "total_matches" to passages.size,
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
                        sourceUrl = item.optString("source_url").takeIf { it.isNotBlank() }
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
