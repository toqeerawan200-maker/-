package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.mcp.McpConnectionState
import com.example.data.mcp.McpServerConfig
import com.example.data.model.BookCategory
import com.example.data.model.BookFormat
import com.example.data.model.LibraryBookItem
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scholarly_passages")
data class PassageEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    val categoryId: String,
    val schoolOfThought: String,
    val bookTitle: String,
    val author: String,
    val volumeAndPage: String,
    val arabicSnippet: String,
    val urduTranslation: String,
    val keywordsJoined: String,
    val sourceUrl: String? = null
) {
    fun toDomain(score: Double = 0.0): LibraryPassage = LibraryPassage(
        id = id,
        source = LibrarySource.fromId(sourceId),
        category = BookCategory.fromId(categoryId),
        schoolOfThought = schoolOfThought,
        bookTitle = bookTitle,
        author = author,
        volumeAndPage = volumeAndPage,
        arabicSnippet = arabicSnippet,
        urduTranslation = urduTranslation,
        keywords = keywordsJoined.split("|").filter { it.isNotBlank() },
        relevanceScore = score,
        sourceUrl = sourceUrl
    )
}

@Entity(tableName = "book_metas")
data class BookMetaEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val sourceId: String,
    val categoryId: String,
    val schoolOfThought: String,
    val totalPages: Int,
    val formatId: String,
    val localFilePath: String? = null,
    val sourceUrl: String? = null,
    val addedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): LibraryBookItem = LibraryBookItem(
        id = id,
        title = title,
        author = author,
        source = LibrarySource.fromId(sourceId),
        category = BookCategory.fromId(categoryId),
        schoolOfThought = schoolOfThought,
        totalPages = totalPages,
        format = BookFormat.fromId(formatId),
        localFilePath = localFilePath,
        sourceUrl = sourceUrl
    )
}

@Entity(
    tableName = "book_pages",
    indices = [Index(value = ["bookId", "pageNumber"])]
)
data class BookPageEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val pageNumber: Int,
    val chapterTitle: String,
    val arabicText: String,
    val urduText: String,
    val volumeAndPage: String,
    val sourceUrl: String? = null
)

@Entity(tableName = "research_history")
data class ResearchHistoryEntity(
    @PrimaryKey val id: String,
    val queryText: String,
    val isFound: Boolean,
    val citationCount: Int,
    val topBookTitle: String,
    val timestampMillis: Long
)

@Entity(tableName = "mcp_servers")
data class McpServerEntity(
    @PrimaryKey val id: String,
    val nameUrdu: String,
    val sourceId: String,
    val endpointUrl: String,
    val apiKey: String,
    val authHeaderName: String,
    val isEnabled: Boolean,
    val isPrimaryDefault: Boolean,
    val isCustom: Boolean,
    val connectionStateName: String,
    val lastStatusDetail: String
) {
    fun toDomain(): McpServerConfig = McpServerConfig(
        id = id,
        nameUrdu = nameUrdu,
        source = LibrarySource.fromId(sourceId),
        endpointUrl = endpointUrl,
        apiKey = apiKey,
        authHeaderName = authHeaderName,
        isEnabled = isEnabled,
        isPrimaryDefault = isPrimaryDefault,
        isCustom = isCustom,
        connectionState = runCatching {
            McpConnectionState.valueOf(connectionStateName)
        }.getOrDefault(McpConnectionState.LOCAL_INDEX),
        lastStatusDetail = lastStatusDetail
    )

    companion object {
        fun fromDomain(cfg: McpServerConfig): McpServerEntity = McpServerEntity(
            id = cfg.id,
            nameUrdu = cfg.nameUrdu,
            sourceId = cfg.source.id,
            endpointUrl = cfg.endpointUrl,
            apiKey = cfg.apiKey,
            authHeaderName = cfg.authHeaderName,
            isEnabled = cfg.isEnabled,
            isPrimaryDefault = cfg.isPrimaryDefault,
            isCustom = cfg.isCustom,
            connectionStateName = cfg.connectionState.name,
            lastStatusDetail = cfg.lastStatusDetail
        )
    }
}

@Dao
interface ScholarlyDao {
    @Query("SELECT * FROM scholarly_passages")
    fun observeAllPassages(): Flow<List<PassageEntity>>

    @Query("SELECT * FROM scholarly_passages")
    suspend fun getAllPassages(): List<PassageEntity>

    @Query("SELECT * FROM scholarly_passages WHERE sourceId = :sourceId")
    suspend fun getPassagesBySource(sourceId: String): List<PassageEntity>

    @Query("SELECT * FROM scholarly_passages WHERE id = :id LIMIT 1")
    suspend fun getPassageById(id: String): PassageEntity?

    @Query("SELECT COUNT(*) FROM scholarly_passages")
    suspend fun countPassages(): Int

    @Query("SELECT COUNT(*) FROM scholarly_passages WHERE sourceId = :sourceId")
    suspend fun countBySource(sourceId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPassages(items: List<PassageEntity>)

    // Paginated Book Library & Reader queries (prevents loading whole books in memory)
    @Query("SELECT * FROM book_metas ORDER BY addedAtMillis DESC, title ASC")
    fun observeAllBooks(): Flow<List<BookMetaEntity>>

    @Query("SELECT * FROM book_metas WHERE id = :bookId LIMIT 1")
    suspend fun getBookById(bookId: String): BookMetaEntity?

    @Query("SELECT * FROM book_metas WHERE title = :bookTitle LIMIT 1")
    suspend fun getBookByTitle(bookTitle: String): BookMetaEntity?

    @Query("SELECT COUNT(*) FROM book_metas")
    suspend fun countBooks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookMeta(meta: BookMetaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookPages(pages: List<BookPageEntity>)

    @Query("SELECT * FROM book_pages WHERE bookId = :bookId AND pageNumber = :pageNumber LIMIT 1")
    suspend fun getBookPage(bookId: String, pageNumber: Int): BookPageEntity?

    @Query("SELECT * FROM book_metas WHERE formatId != 'corpus' ORDER BY addedAtMillis DESC")
    suspend fun getImportedBooks(): List<BookMetaEntity>

    @Query("SELECT * FROM book_pages WHERE arabicText LIKE '%' || :keyword || '%' OR urduText LIKE '%' || :keyword || '%' OR chapterTitle LIKE '%' || :keyword || '%' LIMIT :limit")
    suspend fun searchBookPagesByKeyword(keyword: String, limit: Int = 20): List<BookPageEntity>

    @Query("DELETE FROM book_pages WHERE bookId = :bookId")
    suspend fun deletePagesForBook(bookId: String)

    @Query("DELETE FROM book_metas WHERE id = :bookId")
    suspend fun deleteBookMeta(bookId: String)

    @Query("SELECT * FROM research_history ORDER BY timestampMillis DESC LIMIT 20")
    fun observeHistory(): Flow<List<ResearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(item: ResearchHistoryEntity)

    @Query("DELETE FROM research_history WHERE id = :id")
    suspend fun deleteHistory(id: String)

    @Query("SELECT * FROM mcp_servers ORDER BY isPrimaryDefault DESC, nameUrdu ASC")
    fun observeMcpServers(): Flow<List<McpServerEntity>>

    @Query("SELECT * FROM mcp_servers ORDER BY isPrimaryDefault DESC, nameUrdu ASC")
    suspend fun getMcpServers(): List<McpServerEntity>

    @Query("SELECT COUNT(*) FROM mcp_servers")
    suspend fun countMcpServers(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMcpServer(server: McpServerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMcpServers(servers: List<McpServerEntity>)

    @Query("DELETE FROM mcp_servers WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustomMcpServer(id: String)
}

@Database(
    entities = [
        PassageEntity::class,
        BookMetaEntity::class,
        BookPageEntity::class,
        ResearchHistoryEntity::class,
        McpServerEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class ScholarlyDatabase : RoomDatabase() {
    abstract fun scholarlyDao(): ScholarlyDao

    companion object {
        @Volatile
        private var INSTANCE: ScholarlyDatabase? = null

        fun getInstance(context: Context): ScholarlyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScholarlyDatabase::class.java,
                    "al_baheth_scholarly.db"
                )
                    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
