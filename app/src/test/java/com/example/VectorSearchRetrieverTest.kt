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

    @Test
    fun `ignores weak patronymic matches like Abu on unrelated historical queries`() = runTest {
        val passageWithAbuAuthor = LibraryPassage(
            id = "ak_ibanah_test",
            source = LibrarySource.AQIDAH_KALAM,
            category = BookCategory.AQIDAH,
            schoolOfThought = "اشاعرہ",
            bookTitle = "الإبانة",
            author = "امام ابو الحسن الاشعری",
            volumeAndPage = "ص 20",
            arabicSnippet = "التَّمَسُّكُ بِكِتَابِ اللَّهِ وَسُنَّةِ نَبِيِّنَا",
            urduTranslation = "ہمارا عقیدہ قرآن و سنت پر مضبوطی سے قائم رہنا ہے۔",
            keywords = listOf("اشعری", "عقیدہ", "قرآن")
        )
        val connector = object : LibraryConnector {
            override val source: LibrarySource = LibrarySource.AQIDAH_KALAM
            override suspend fun checkHealth() = ConnectorStatus(source, true, 1, "test")
            override suspend fun fetchCandidates(
                categoryFilter: BookCategory?,
                authorFilter: String?
            ) = listOf(passageWithAbuAuthor)
        }
        val retriever = VectorSearchRetriever(listOf(connector))
        val results = retriever.retrieve("کیا آل عمران سے ابو طالب مراد لینا درست ہے؟", SearchFilters())
        assertTrue("Weak patronymic 'ابو' must not drag unrelated authors", results.isEmpty())
    }

    @Test
    fun `suppresses stray single-word body matches on multi-concept definitional queries`() = runTest {
        val zakatPassage = LibraryPassage(
            id = "zakat_stray",
            source = LibrarySource.AL_JAMI,
            category = BookCategory.FIQH,
            schoolOfThought = "فقہِ حنفی",
            bookTitle = "المغني",
            author = "ابن قدامہ",
            volumeAndPage = "ج 2، ص 428",
            arabicSnippet = "نِصَابُ الذَّهَبِ عِشْرُونَ مِثْقَالًا",
            urduTranslation = "سونے اور چاندی پر سال گزرنے سے ڈھائی فیصد زکوٰۃ واجب ہے۔",
            keywords = listOf("زکوٰۃ", "سونا", "چاندی", "نصاب")
        )
        val connector = object : LibraryConnector {
            override val source: LibrarySource = LibrarySource.AL_JAMI
            override suspend fun checkHealth() = ConnectorStatus(source, true, 1, "test")
            override suspend fun fetchCandidates(
                categoryFilter: BookCategory?,
                authorFilter: String?
            ) = listOf(zakatPassage)
        }
        val retriever = VectorSearchRetriever(listOf(connector))
        val results = retriever.retrieve("واجب اور مکروہ کی تعریف کیا ہے؟", SearchFilters())
        assertTrue("Stray word 'واجب' inside Zakat text must not match Wajib/Makruh definitions", results.isEmpty())
    }

    @Test
    fun `matches Urdu term to Arabic equivalent and extracts compact live search keywords`() = runTest {
        val ribaPassage = LibraryPassage(
            id = "riba_ar",
            source = LibrarySource.SHAMELA,
            category = BookCategory.FIQH,
            schoolOfThought = "جمہور",
            bookTitle = "تفسير القرطبي",
            author = "القرطبي",
            volumeAndPage = "ج 3، ص 356",
            arabicSnippet = "وَأَحَلَّ اللَّهُ الْبَيْعَ وَحَرَّمَ الرِّبَا",
            urduTranslation = "اللہ نے بیع کو حلال اور ربا کو حرام قرار دیا۔",
            keywords = listOf("الربا", "البيع")
        )
        val connector = object : LibraryConnector {
            override val source: LibrarySource = LibrarySource.SHAMELA
            override suspend fun checkHealth() = ConnectorStatus(source, true, 1, "test")
            override suspend fun fetchCandidates(
                categoryFilter: BookCategory?,
                authorFilter: String?
            ) = listOf(ribaPassage)
        }
        val retriever = VectorSearchRetriever(listOf(connector))
        val results = retriever.retrieve("سود کی حرمت", SearchFilters())
        assertTrue("Urdu 'سود' must match Arabic 'الربا' passage", results.any { it.id == "riba_ar" })

        val compact = VectorSearchRetriever.extractCompactSearchKeywords("کیا نماز وتر کی شرعی حیثیت اور حکم کیا ہے؟")
        assertTrue(compact.isNotBlank())
        assertTrue(compact.split(" ").size <= 3)
        assertTrue(compact.contains("نماز"))
    }

    @Test
    fun `prioritizes Shamela over Turath over Al-Jami on equal relevance hits`() = runTest {
        fun makePassage(id: String, source: LibrarySource) = LibraryPassage(
            id = id,
            source = source,
            category = BookCategory.HADITH,
            schoolOfThought = "محدثین",
            bookTitle = "کتاب النیات",
            author = "امام محدث",
            volumeAndPage = "ج 1، ص 6",
            arabicSnippet = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ",
            urduTranslation = "تمام اعمال کا دارومدار نیتوں پر ہے۔",
            keywords = listOf("نیت", "اعمال")
        )
        val candidates = listOf(
            makePassage("aljami_hit", LibrarySource.AL_JAMI),
            makePassage("turath_hit", LibrarySource.TURATH),
            makePassage("shamela_hit", LibrarySource.SHAMELA)
        )
        val connector = object : LibraryConnector {
            override val source: LibrarySource = LibrarySource.SHAMELA
            override suspend fun checkHealth() = ConnectorStatus(source, true, 3, "test")
            override suspend fun fetchCandidates(
                categoryFilter: BookCategory?,
                authorFilter: String?
            ) = candidates
        }
        val retriever = VectorSearchRetriever(listOf(connector))
        val results = retriever.retrieve("اعمال نیت", SearchFilters())
        assertEquals(listOf("shamela_hit", "turath_hit", "aljami_hit"), results.map { it.id })
    }
}
