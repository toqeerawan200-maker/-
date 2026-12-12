package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.ai.AiRepository
import com.example.data.ai.FirebaseAiSynthesisRepository
import com.example.data.local.McpServerEntity
import com.example.data.local.PassageEntity
import com.example.data.local.ResearchHistoryEntity
import com.example.data.local.ScholarlyDatabase
import com.example.data.mcp.AlJamiCorpusImporter
import com.example.data.mcp.McpClient
import com.example.data.mcp.McpConnectionState
import com.example.data.mcp.McpServerConfig
import com.example.data.mcp.McpToolExecutor
import com.example.data.model.BookCategory
import com.example.data.model.ConnectorStatus
import com.example.data.model.CorpusRecordDto
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.ResearchResult
import com.example.data.model.SamplePrompt
import com.example.data.model.SearchFilters
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class ResearchRepository(
    private val context: Context,
    private val database: ScholarlyDatabase = ScholarlyDatabase.getInstance(context),
    val aiRepository: AiRepository = FirebaseAiSynthesisRepository()
) {
    private val dao = database.scholarlyDao()
    private val mcpClient = McpClient()
    private val mcpToolExecutor = McpToolExecutor(dao, mcpClient)
    private val alJamiImporter = AlJamiCorpusImporter(context, dao)

    companion object {
        const val STRICT_REFUSAL_URDU =
            "متصل لائبریریوں (مکتبہ شاملہ / الجامع الکبیر) میں اس موضوع پر براہِ راست حوالہ نہیں ملا"
    }

    val samplePrompts: List<SamplePrompt> = listOf(
        SamplePrompt(
            id = "sample_niyyah",
            titleUrdu = "اعمال میں نیت اور اخلاص",
            queryText = "اعمال میں نیت کی شرعی حیثیت اور اخلاص کے حوالے سے احادیث اور فقہاء کی آراء کیا ہیں؟",
            category = BookCategory.HADITH,
            sourceHint = "الجامع الکبیر • صحیح البخاری • المجموع"
        ),
        SamplePrompt(
            id = "sample_riba",
            titleUrdu = "بیع اور ربا (سود) کی حرمت",
            queryText = "أحل الله البيع وحرم الربا — قرآن و فقہ میں ربا اور سود کی تعریف اور اقسام کیا ہیں؟",
            category = BookCategory.FIQH,
            sourceHint = "الجامع الکبیر • بدایۃ المجتہد • تفسیر القرطبی"
        ),
        SamplePrompt(
            id = "sample_zakat",
            titleUrdu = "زکوٰۃ کا نصاب اور مصارف",
            queryText = "زکوٰۃ کے وجوب کی شرائط، سونے چاندی کا نصاب اور آٹھ مصارفِ زکوٰۃ کن کتابوں میں مذکور ہیں؟",
            category = BookCategory.TAFSIR,
            sourceHint = "الجامع الکبیر • فتاویٰ شامی • تفسیر ابن کثیر"
        ),
        SamplePrompt(
            id = "sample_sabr_badr",
            titleUrdu = "صبر، شکر اور غزوہ بدر",
            queryText = "قرآن و حدیث میں صبر و شکر کی فضیلت اور غزوہ بدر یوم الفرقان کے تاریخی حوالہ جات بیان کریں",
            category = BookCategory.TARIKH,
            sourceHint = "الجامع الکبیر • صحیح مسلم • البدایہ والنہایہ"
        )
    )

    val allPassagesFlow: Flow<List<LibraryPassage>> =
        dao.observeAllPassages().map { list -> list.map { it.toDomain() } }

    val historyFlow: Flow<List<ResearchHistoryEntity>> = dao.observeHistory()

    val mcpServersFlow: Flow<List<McpServerConfig>> =
        dao.observeMcpServers().map { list -> list.map { it.toDomain() } }

    suspend fun ensureCorpusSynced() = withContext(Dispatchers.IO) {
        mcpToolExecutor.ensureDefaultServersSeeded()
        if (dao.countPassages() > 0) return@withContext
        val jsonText = context.assets.open("scholarly_corpus.json").bufferedReader().use { it.readText() }
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val type = Types.newParameterizedType(List::class.java, CorpusRecordDto::class.java)
        val adapter = moshi.adapter<List<CorpusRecordDto>>(type)
        val records = adapter.fromJson(jsonText).orEmpty()

        val entities = records.map { dto ->
            PassageEntity(
                id = dto.id,
                sourceId = dto.sourceId,
                categoryId = dto.categoryId,
                schoolOfThought = dto.schoolOfThought,
                bookTitle = dto.bookTitle,
                author = dto.author,
                volumeAndPage = dto.volumeAndPage,
                arabicSnippet = dto.arabicSnippet,
                urduTranslation = dto.urduTranslation,
                keywordsJoined = dto.keywords.joinToString("|")
            )
        }
        dao.insertPassages(entities)
    }

    suspend fun checkAllConnections(): List<ConnectorStatus> = withContext(Dispatchers.IO) {
        ensureCorpusSynced()
        val servers = dao.getMcpServers().map { it.toDomain() }
        servers.map { srv ->
            val count = dao.countBySource(srv.source.id)
            ConnectorStatus(
                source = srv.source,
                isConnected = srv.isEnabled && srv.connectionState != McpConnectionState.DISCONNECTED,
                indexedCount = count,
                modeLabel = srv.connectionState.urduLabel
            )
        }
    }

    suspend fun getAvailableAuthors(): List<String> = withContext(Dispatchers.IO) {
        ensureCorpusSynced()
        dao.getAllPassages().map { it.author }.distinct().sorted()
    }

    suspend fun testMcpServer(server: McpServerConfig): McpServerConfig {
        ensureCorpusSynced()
        return mcpToolExecutor.testServerConnection(server)
    }

    suspend fun saveMcpServer(server: McpServerConfig) = withContext(Dispatchers.IO) {
        ensureCorpusSynced()
        val updatedState = when {
            !server.isEnabled -> McpConnectionState.DISABLED
            server.endpointUrl.isBlank() -> McpConnectionState.LOCAL_INDEX
            else -> server.connectionState
        }
        val toSave = server.copy(connectionState = updatedState)
        dao.upsertMcpServer(McpServerEntity.fromDomain(toSave))
    }

    suspend fun deleteCustomMcpServer(serverId: String) = withContext(Dispatchers.IO) {
        dao.deleteCustomMcpServer(serverId)
    }

    suspend fun importAlJamiFromUri(uri: Uri): Result<Int> {
        ensureCorpusSynced()
        return alJamiImporter.importFromUri(uri)
    }

    suspend fun importAlJamiRawText(
        rawContent: String,
        bookTitle: String,
        author: String,
        category: BookCategory
    ): Result<Int> {
        ensureCorpusSynced()
        return alJamiImporter.importRawContent(rawContent, bookTitle, author, category)
    }

    suspend fun executeResearchQuery(
        query: String,
        filters: SearchFilters
    ): ResearchResult {
        ensureCorpusSynced()

        val synthesis = aiRepository.synthesizeWithMcpTools(
            query = query,
            filters = filters,
            mcpToolExecutor = mcpToolExecutor
        )

        val checkedSources = if (filters.selectedSources.isEmpty()) {
            listOf(LibrarySource.AL_JAMI, LibrarySource.SHAMELA, LibrarySource.ARCHIVES)
        } else {
            filters.selectedSources.toList()
        }

        if (!synthesis.isFound || synthesis.claims.isEmpty()) {
            val notFound = ResearchResult(
                query = query,
                isFound = false,
                refusalMessage = STRICT_REFUSAL_URDU,
                checkedSources = checkedSources,
                invokedMcpTools = synthesis.invokedMcpTools,
                modelUsed = synthesis.modelUsed
            )
            dao.insertHistory(
                ResearchHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    queryText = query,
                    isFound = false,
                    citationCount = 0,
                    topBookTitle = "حوالہ نہیں ملا",
                    timestampMillis = notFound.timestampMillis
                )
            )
            return notFound
        }

        val allPassages = synthesis.claims.map { it.passage }
        val groupedByBook = allPassages.groupBy { it.bookTitle }
        val groupedBySchool = allPassages.groupBy { it.schoolOfThought }

        val result = ResearchResult(
            query = query,
            isFound = true,
            refusalMessage = null,
            claims = synthesis.claims,
            groupedByBook = groupedByBook,
            groupedBySchool = groupedBySchool,
            checkedSources = checkedSources,
            invokedMcpTools = synthesis.invokedMcpTools,
            modelUsed = synthesis.modelUsed
        )

        dao.insertHistory(
            ResearchHistoryEntity(
                id = UUID.randomUUID().toString(),
                queryText = query,
                isFound = true,
                citationCount = synthesis.claims.size,
                topBookTitle = synthesis.claims.first().passage.bookTitle,
                timestampMillis = result.timestampMillis
            )
        )
        return result
    }

    suspend fun deleteHistoryItem(id: String) {
        dao.deleteHistory(id)
    }
}
