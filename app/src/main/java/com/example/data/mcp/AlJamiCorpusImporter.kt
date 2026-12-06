package com.example.data.mcp

import android.content.Context
import android.net.Uri
import com.example.data.local.PassageEntity
import com.example.data.local.ScholarlyDao
import com.example.data.model.BookCategory
import com.example.data.model.LibrarySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AlJamiCorpusImporter(
    private val context: Context,
    private val dao: ScholarlyDao
) {
    suspend fun importFromUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
                ?: throw IllegalStateException("فائل پڑھی نہیں جا سکی")
            importRawContent(
                rawContent = content,
                defaultBookTitle = "الجامع (اپ لوڈ کردہ کتاب)",
                defaultAuthor = "مستند علمی ماخذ"
            ).getOrThrow()
        }
    }

    suspend fun importRawContent(
        rawContent: String,
        defaultBookTitle: String,
        defaultAuthor: String,
        defaultCategory: BookCategory = BookCategory.FIQH
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawContent.trim()
            if (trimmed.isEmpty()) {
                throw IllegalArgumentException("اپ لوڈ کردہ مواد خالی ہے")
            }

            val entities = if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
                parseJsonRecords(trimmed, defaultBookTitle, defaultAuthor, defaultCategory)
            } else {
                parsePlainTextRecords(trimmed, defaultBookTitle, defaultAuthor, defaultCategory)
            }

            if (entities.isEmpty()) {
                throw IllegalArgumentException("کوئی قابلِ انڈیکس عبارت نہیں ملی")
            }

            dao.insertPassages(entities)
            entities.size
        }
    }

    private fun parseJsonRecords(
        jsonText: String,
        defaultBookTitle: String,
        defaultAuthor: String,
        defaultCategory: BookCategory
    ): List<PassageEntity> {
        val array = if (jsonText.startsWith("[")) {
            JSONArray(jsonText)
        } else {
            val obj = JSONObject(jsonText)
            obj.optJSONArray("records") ?: obj.optJSONArray("passages") ?: JSONArray().put(obj)
        }

        val result = mutableListOf<PassageEntity>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val book = obj.optString("bookTitle")
                .ifBlank { obj.optString("book_title") }
                .ifBlank { obj.optString("کتاب") }
                .ifBlank { defaultBookTitle }
            val author = obj.optString("author")
                .ifBlank { obj.optString("مصنف") }
                .ifBlank { defaultAuthor }
            val volPage = obj.optString("volumeAndPage")
                .ifBlank { obj.optString("volume_and_page") }
                .ifBlank { obj.optString("page") }
                .ifBlank { "صفحہ ${i + 1}" }
            val arabic = obj.optString("arabicSnippet")
                .ifBlank { obj.optString("arabic_snippet") }
                .ifBlank { obj.optString("arabic") }
                .ifBlank { obj.optString("text") }
            val urdu = obj.optString("urduTranslation")
                .ifBlank { obj.optString("urdu_translation") }
                .ifBlank { obj.optString("urdu") }
                .ifBlank { arabic }
            if (arabic.isBlank() && urdu.isBlank()) continue

            val categoryId = obj.optString("categoryId")
                .ifBlank { obj.optString("category") }
                .ifBlank { defaultCategory.id }
            val school = obj.optString("schoolOfThought")
                .ifBlank { obj.optString("school_of_thought") }
                .ifBlank { "الجامع الکبیر (مقامی انڈیکس)" }

            val keywordsList = mutableListOf<String>()
            val kwArr = obj.optJSONArray("keywords")
            if (kwArr != null) {
                for (k in 0 until kwArr.length()) {
                    val kw = kwArr.optString(k)
                    if (kw.isNotBlank()) keywordsList.add(kw)
                }
            }
            if (keywordsList.isEmpty()) {
                keywordsList.addAll((book + " " + urdu + " " + arabic).split(" ").filter { it.length >= 3 }.take(12))
            }

            result.add(
                PassageEntity(
                    id = obj.optString("id").ifBlank { "aj_upload_${UUID.randomUUID()}" },
                    sourceId = LibrarySource.AL_JAMI.id,
                    categoryId = BookCategory.fromId(categoryId).id,
                    schoolOfThought = school,
                    bookTitle = book,
                    author = author,
                    volumeAndPage = volPage,
                    arabicSnippet = arabic.ifBlank { urdu },
                    urduTranslation = urdu,
                    keywordsJoined = keywordsList.joinToString("|")
                )
            )
        }
        return result
    }

    private fun parsePlainTextRecords(
        text: String,
        defaultBookTitle: String,
        defaultAuthor: String,
        defaultCategory: BookCategory
    ): List<PassageEntity> {
        val chunks = text.split(Regex("(\\n\\s*---\\s*\\n|\\n{2,})"))
            .map { it.trim() }
            .filter { it.length >= 12 }

        return chunks.mapIndexed { idx, chunk ->
            val words = chunk.split(Regex("\\s+")).filter { it.length >= 3 }.distinct().take(15)
            PassageEntity(
                id = "aj_txt_${UUID.randomUUID()}",
                sourceId = LibrarySource.AL_JAMI.id,
                categoryId = defaultCategory.id,
                schoolOfThought = "الجامع الکبیر (اپ لوڈ کردہ متن)",
                bookTitle = defaultBookTitle,
                author = defaultAuthor,
                volumeAndPage = "اقتباس #${idx + 1}",
                arabicSnippet = chunk,
                urduTranslation = chunk,
                keywordsJoined = words.joinToString("|")
            )
        }
    }
}
