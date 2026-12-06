package com.example.data.connectors

import com.example.data.local.ScholarlyDao
import com.example.data.model.BookCategory
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ScholarlyArchiveConnector(
    private val dao: ScholarlyDao
) : LibraryConnector {
    override val source: LibrarySource = LibrarySource.ARCHIVES

    override suspend fun checkHealth(): ConnectorStatus = withContext(Dispatchers.IO) {
        val localCount = dao.countBySource(source.id)
        ConnectorStatus(
            source = source,
            isConnected = localCount > 0,
            indexedCount = localCount,
            modeLabel = "مستند علمی آرکائیو"
        )
    }

    override suspend fun fetchCandidates(
        categoryFilter: BookCategory?,
        authorFilter: String?
    ): List<LibraryPassage> = withContext(Dispatchers.IO) {
        dao.getPassagesBySource(source.id)
            .map { it.toDomain() }
            .filter { passage ->
                (categoryFilter == null || passage.category == categoryFilter) &&
                    (authorFilter.isNullOrBlank() || passage.author == authorFilter)
            }
    }
}
