package com.example.data.connectors

import com.example.data.local.ScholarlyDao
import com.example.data.model.BookCategory
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Dedicated connector for Ahl al-Sunnah wa al-Jama'ah classical Aqidah & Ilm al-Kalam works
 * (Al-Tahawiyyah, Sharh al-Aqaid al-Nasafiyyah, Al-Ibanah, Al-Fiqh al-Akbar, Al-Iqtisad, Maturidi).
 */
class AqidahKalamConnector(
    private val dao: ScholarlyDao
) : LibraryConnector {
    override val source: LibrarySource = LibrarySource.AQIDAH_KALAM

    override suspend fun checkHealth(): ConnectorStatus = withContext(Dispatchers.IO) {
        val count = dao.countBySource(source.id)
        ConnectorStatus(
            source = source,
            isConnected = count > 0,
            indexedCount = count,
            modeLabel = "مکتبہ عقائد و علمِ کلام فعال"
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
