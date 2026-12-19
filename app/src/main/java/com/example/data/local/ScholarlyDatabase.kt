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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.connectors.ScholarlyTextSanitizer
import com.example.data.mcp.McpConnectionState
import com.example.data.mcp.McpServerConfig
import com.example.data.model.BookCategory
import com.example.data.model.BookFormat
import com.example.data.model.EditableSlide
import com.example.data.model.LibraryBookItem
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.NotebookJsonCodec
import com.example.data.model.NotebookNote
import com.example.data.model.StudioArtifact
import com.example.data.model.StudioArtifactType
import com.example.data.model.StudioInfographicData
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
    fun toDomain(score: Double = 0.0): LibraryPassage = ScholarlyTextSanitizer.sanitizePassage(
        LibraryPassage(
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
    val addedAtMillis: Long = System.currentTimeMillis(),
    val isSelected: Boolean = true,
    val sourceStatus: String = "انڈیکس شدہ"
) {
    fun toDomain(): LibraryBookItem = ScholarlyTextSanitizer.sanitizeBook(
        LibraryBookItem(
            id = id,
            title = title,
            author = author,
            source = LibrarySource.fromId(sourceId),
            category = BookCategory.fromId(categoryId),
            schoolOfThought = schoolOfThought,
            totalPages = totalPages,
            format = BookFormat.fromId(formatId),
            localFilePath = localFilePath,
            sourceUrl = sourceUrl,
            isSelected = isSelected,
            sourceStatus = sourceStatus
        )
    )
}

@Entity(tableName = "notebook_notes")
data class NotebookNoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val contentMarkdown: String,
    val sourceRefLabel: String? = null,
    val sourceTagsJoined: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): NotebookNote = NotebookNote(
        id = id,
        title = title,
        contentMarkdown = contentMarkdown,
        sourceRefLabel = sourceRefLabel,
        sourceTags = sourceTagsJoined.split("|").filter { it.isNotBlank() },
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    companion object {
        fun fromDomain(note: NotebookNote): NotebookNoteEntity = NotebookNoteEntity(
            id = note.id,
            title = note.title,
            contentMarkdown = note.contentMarkdown,
            sourceRefLabel = note.sourceRefLabel,
            sourceTagsJoined = note.sourceTags.joinToString("|"),
            createdAtMillis = note.createdAtMillis,
            updatedAtMillis = note.updatedAtMillis
        )
    }
}

@Entity(tableName = "notebook_studio_artifacts")
data class StudioArtifactEntity(
    @PrimaryKey val id: String,
    val typeId: String,
    val title: String,
    val contentMarkdown: String = "",
    val slidesJson: String = "",
    val infographicJson: String = "",
    val selectedSourceCount: Int = 0,
    val modelUsed: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): StudioArtifact {
        val slides = NotebookJsonCodec.decodeSlides(slidesJson)
        val infographic = NotebookJsonCodec.decodeInfographic(infographicJson)
        return StudioArtifact(
            id = id,
            type = StudioArtifactType.fromId(typeId),
            title = title,
            contentMarkdown = contentMarkdown,
            slides = slides,
            infographic = infographic,
            selectedSourceCount = selectedSourceCount,
            modelUsed = modelUsed,
            updatedAtMillis = updatedAtMillis
        )
    }

    companion object {
        fun fromDomain(artifact: StudioArtifact): StudioArtifactEntity = StudioArtifactEntity(
            id = artifact.id,
            typeId = artifact.type.id,
            title = artifact.title,
            contentMarkdown = artifact.contentMarkdown,
            slidesJson = NotebookJsonCodec.encodeSlides(artifact.slides),
            infographicJson = NotebookJsonCodec.encodeInfographic(artifact.infographic),
            selectedSourceCount = artifact.selectedSourceCount,
            modelUsed = artifact.modelUsed,
            updatedAtMillis = artifact.updatedAtMillis
        )
    }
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

    @Query("UPDATE book_metas SET isSelected = :isSelected WHERE id = :bookId")
    suspend fun updateBookSelected(bookId: String, isSelected: Boolean)

    @Query("UPDATE book_metas SET isSelected = :isSelected")
    suspend fun updateAllBooksSelected(isSelected: Boolean)

    @Query("UPDATE book_metas SET title = :newTitle WHERE id = :bookId")
    suspend fun renameBookTitle(bookId: String, newTitle: String)

    @Query("SELECT * FROM book_metas WHERE isSelected = 1")
    suspend fun getSelectedBooks(): List<BookMetaEntity>

    @Query("SELECT * FROM book_pages WHERE bookId IN (:bookIds) LIMIT :limit")
    suspend fun getPagesForBooks(bookIds: List<String>, limit: Int = 24): List<BookPageEntity>

    @Query("SELECT * FROM notebook_notes ORDER BY updatedAtMillis DESC")
    fun observeNotes(): Flow<List<NotebookNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NotebookNoteEntity)

    @Query("DELETE FROM notebook_notes WHERE id = :id")
    suspend fun deleteNote(id: String)

    @Query("SELECT * FROM notebook_studio_artifacts ORDER BY updatedAtMillis DESC")
    fun observeStudioArtifacts(): Flow<List<StudioArtifactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudioArtifact(artifact: StudioArtifactEntity)

    @Query("DELETE FROM notebook_studio_artifacts WHERE id = :id")
    suspend fun deleteStudioArtifact(id: String)

    @Query("DELETE FROM mcp_servers WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustomMcpServer(id: String)
}

@Database(
    entities = [
        PassageEntity::class,
        BookMetaEntity::class,
        BookPageEntity::class,
        ResearchHistoryEntity::class,
        McpServerEntity::class,
        NotebookNoteEntity::class,
        StudioArtifactEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class ScholarlyDatabase : RoomDatabase() {
    abstract fun scholarlyDao(): ScholarlyDao

    companion object {
        @Volatile
        private var INSTANCE: ScholarlyDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE book_metas ADD COLUMN isSelected INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE book_metas ADD COLUMN sourceStatus TEXT NOT NULL DEFAULT 'انڈیکس شدہ'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notebook_notes (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        contentMarkdown TEXT NOT NULL,
                        sourceRefLabel TEXT,
                        sourceTagsJoined TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notebook_studio_artifacts (
                        id TEXT NOT NULL PRIMARY KEY,
                        typeId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        contentMarkdown TEXT NOT NULL,
                        slidesJson TEXT NOT NULL,
                        infographicJson TEXT NOT NULL,
                        selectedSourceCount INTEGER NOT NULL,
                        modelUsed TEXT NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): ScholarlyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScholarlyDatabase::class.java,
                    "al_baheth_scholarly.db"
                )
                    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
