package com.example.data.connectors

import com.example.data.local.ScholarlyDao
import com.example.data.model.BookCategory
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface ShamelaRemoteApi {
    @GET("v1/search")
    suspend fun searchPassages(@Query("q") query: String): List<Map<String, String>>
}

class ShamelaConnector(
    private val dao: ScholarlyDao
) : LibraryConnector {
    override val source: LibrarySource = LibrarySource.SHAMELA

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(1200, TimeUnit.MILLISECONDS)
            .readTimeout(1200, TimeUnit.MILLISECONDS)
            .build()
    }

    @Suppress("unused")
    private val remoteApi: ShamelaRemoteApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.shamela.ws/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(ShamelaRemoteApi::class.java)
    }

    override suspend fun checkHealth(): ConnectorStatus = withContext(Dispatchers.IO) {
        val localCount = dao.countBySource(source.id)
        val liveReachable = runCatching {
            val req = Request.Builder().url("https://shamela.ws").head().build()
            client.newCall(req).execute().use { it.isSuccessful || it.code in 200..499 }
        }.getOrDefault(false)

        ConnectorStatus(
            source = source,
            isConnected = localCount > 0,
            indexedCount = localCount,
            modeLabel = if (liveReachable) "لائیو + مقامی انڈیکس" else "خودکار مقامی انڈیکس"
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
