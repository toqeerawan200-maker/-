package com.example.data.connectors

import com.example.data.model.BookCategory
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource

interface LibraryConnector {
    val source: LibrarySource

    suspend fun checkHealth(): ConnectorStatus

    suspend fun fetchCandidates(
        categoryFilter: BookCategory? = null,
        authorFilter: String? = null
    ): List<LibraryPassage>
}
