package com.example

import com.example.data.local.McpServerEntity
import com.example.data.local.PassageEntity
import com.example.data.local.ResearchHistoryEntity
import com.example.data.local.ScholarlyDao
import com.example.data.mcp.McpToolExecutor
import com.example.data.model.SearchFilters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class McpToolExecutorTest {

    private class FakeScholarlyDao : ScholarlyDao {
        private val passages = MutableStateFlow<List<PassageEntity>>(emptyList())
        private val history = MutableStateFlow<List<ResearchHistoryEntity>>(emptyList())
        private val servers = MutableStateFlow<List<McpServerEntity>>(emptyList())

        override fun observeAllPassages(): Flow<List<PassageEntity>> = passages

        override suspend fun getAllPassages(): List<PassageEntity> = passages.value

        override suspend fun getPassagesBySource(sourceId: String): List<PassageEntity> =
            passages.value.filter { it.sourceId == sourceId }

        override suspend fun getPassageById(id: String): PassageEntity? =
            passages.value.firstOrNull { it.id == id }

        override suspend fun countPassages(): Int = passages.value.size

        override suspend fun countBySource(sourceId: String): Int =
            passages.value.count { it.sourceId == sourceId }

        override suspend fun insertPassages(items: List<PassageEntity>) {
            val map = passages.value.associateBy { it.id }.toMutableMap()
            items.forEach { map[it.id] = it }
            passages.value = map.values.toList()
        }

        override fun observeHistory(): Flow<List<ResearchHistoryEntity>> =
            history.map { it.sortedByDescending { item -> item.timestampMillis }.take(20) }

        override suspend fun insertHistory(item: ResearchHistoryEntity) {
            val map = history.value.associateBy { it.id }.toMutableMap()
            map[item.id] = item
            history.value = map.values.toList()
        }

        override suspend fun deleteHistory(id: String) {
            history.value = history.value.filterNot { it.id == id }
        }

        override fun observeMcpServers(): Flow<List<McpServerEntity>> = servers

        override suspend fun getMcpServers(): List<McpServerEntity> =
            servers.value.sortedWith(
                compareByDescending<McpServerEntity> { it.isPrimaryDefault }.thenBy { it.nameUrdu }
            )

        override suspend fun countMcpServers(): Int = servers.value.size

        override suspend fun upsertMcpServer(server: McpServerEntity) {
            val map = servers.value.associateBy { it.id }.toMutableMap()
            map[server.id] = server
            servers.value = map.values.toList()
        }

        override suspend fun insertMcpServers(servers: List<McpServerEntity>) {
            val map = this.servers.value.associateBy { it.id }.toMutableMap()
            servers.forEach { map[it.id] = it }
            this.servers.value = map.values.toList()
        }

        override suspend fun deleteCustomMcpServer(id: String) {
            servers.value = servers.value.filterNot { it.id == id && it.isCustom }
        }
    }

    private lateinit var dao: FakeScholarlyDao
    private lateinit var executor: McpToolExecutor

    @Before
    fun setup() = runTest {
        dao = FakeScholarlyDao()
        dao.insertPassages(
            listOf(
                PassageEntity(
                    id = "aj_shami_zakat_2",
                    sourceId = "al_jami",
                    categoryId = "fiqh",
                    schoolOfThought = "فقہِ حنفی",
                    bookTitle = "رد المحتار",
                    author = "علامہ ابن عابدین الشامی",
                    volumeAndPage = "ج 2، ص 258",
                    arabicSnippet = "شَرْطُ وُجُوبِ الزَّكَاةِ مِلْكُ النِّصَابِ",
                    urduTranslation = "زکوٰۃ کے وجوب کی شرائط میں نصاب کا مالک ہونا اور سال گزرنا شامل ہے۔",
                    keywordsJoined = "زکوۃ|زکوٰۃ|نصاب|وجوب"
                ),
                PassageEntity(
                    id = "sh_bukhari_1",
                    sourceId = "shamela",
                    categoryId = "hadith",
                    schoolOfThought = "محدثین",
                    bookTitle = "صحیح البخاری",
                    author = "امام محمد بن اسماعیل البخاری",
                    volumeAndPage = "ج 1، ص 6",
                    arabicSnippet = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ",
                    urduTranslation = "تمام اعمال کا دارومدار نیتوں پر ہے۔",
                    keywordsJoined = "نیت|اعمال|اخلاص"
                )
            )
        )
        executor = McpToolExecutor(dao)
        executor.ensureDefaultServersSeeded()
    }

    @Test
    fun `search_aljami and get_aljami_reference retrieve exact grounded citation`() = runTest {
        val searchOutcome = executor.executeToolCall(
            toolName = "search_aljami",
            arguments = mapOf("query" to "زکوٰۃ کا نصاب اور وجوب"),
            filters = SearchFilters()
        )
        assertTrue(searchOutcome.retrievedPassages.isNotEmpty())
        assertEquals("aj_shami_zakat_2", searchOutcome.retrievedPassages.first().id)
        assertTrue(searchOutcome.toolResult.payloadJson.contains("aj_shami_zakat_2"))

        val refOutcome = executor.executeToolCall(
            toolName = "get_aljami_reference",
            arguments = mapOf("reference_id" to "aj_shami_zakat_2"),
            filters = SearchFilters()
        )
        assertEquals(1, refOutcome.retrievedPassages.size)
        assertEquals("رد المحتار", refOutcome.retrievedPassages.first().bookTitle)
    }

    @Test
    fun `search_connected_libraries queries shamela and refuses unmatched queries`() = runTest {
        val connectedOutcome = executor.executeToolCall(
            toolName = "search_connected_libraries",
            arguments = mapOf("query" to "اعمال اور نیت"),
            filters = SearchFilters()
        )
        assertTrue(connectedOutcome.retrievedPassages.any { it.id == "sh_bukhari_1" })

        val emptyOutcome = executor.executeToolCall(
            toolName = "search_aljami",
            arguments = mapOf("query" to "unrelated quantum semiconductor lithography"),
            filters = SearchFilters()
        )
        assertTrue(emptyOutcome.retrievedPassages.isEmpty())
        assertEquals(0, emptyOutcome.toolResult.matchedCount)
    }
}
