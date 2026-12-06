package com.example

import com.example.data.connectors.LibraryConnector
import com.example.data.connectors.VectorSearchRetriever
import com.example.data.model.BookCategory
import com.example.data.model.ConnectorStatus
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.SearchFilters
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VectorSearchRetrieverTest {

    private val samplePassages = listOf(
        LibraryPassage(
            id = "sh_bukhari_1",
            source = LibrarySource.SHAMELA,
            category = BookCategory.HADITH,
            schoolOfThought = "محدثین",
            bookTitle = "صحیح البخاری",
            author = "امام محمد بن اسماعیل البخاری",
            volumeAndPage = "ج 1، ص 6",
            arabicSnippet = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ",
            urduTranslation = "تمام اعمال کا دارومدار نیتوں پر ہے۔",
            keywords = listOf("نیت", "اعمال", "اخلاص", "النيات")
        ),
        LibraryPassage(
            id = "aj_shami_zakat_2",
            source = LibrarySource.AL_JAMI,
            category = BookCategory.FIQH,
            schoolOfThought = "فقہِ حنفی",
            bookTitle = "رد المحتار",
            author = "علامہ ابن عابدین الشامی",
            volumeAndPage = "ج 2، ص 258",
            arabicSnippet = "شَرْطُ وُجُوبِ الزَّكَاةِ مِلْكُ النِّصَابِ",
            urduTranslation = "زکوٰۃ کے وجوب کے لیے نصاب کا مالک ہونا اور سال گزرنا شرط ہے۔",
            keywords = listOf("زکوۃ", "زکوٰۃ", "نصاب", "وجوب")
        )
    )

    private val fakeConnector = object : LibraryConnector {
        override val source: LibrarySource = LibrarySource.SHAMELA
        override suspend fun checkHealth() = ConnectorStatus(source, true, samplePassages.size, "test")
        override suspend fun fetchCandidates(
            categoryFilter: BookCategory?,
            authorFilter: String?
        ): List<LibraryPassage> = samplePassages.filter {
            (categoryFilter == null || it.category == categoryFilter) &&
                (authorFilter == null || it.author == authorFilter)
        }
    }

    @Test
    fun `matches Urdu and Arabic niyyah query to Bukhari`() = runTest {
        val retriever = VectorSearchRetriever(listOf(fakeConnector))
        val results = retriever.retrieve("اعمال میں نیت کی شرعی حیثیت", SearchFilters())
        assertTrue(results.isNotEmpty())
        assertEquals("sh_bukhari_1", results.first().id)
    }

    @Test
    fun `enforces strict refusal on out of scope topic`() = runTest {
        val retriever = VectorSearchRetriever(listOf(fakeConnector))
        val results = retriever.retrieve("quantum computing silicon chip fabrication", SearchFilters())
        assertTrue(results.isEmpty())
    }
}
