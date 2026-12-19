package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.mcp.McpToolExecutor
import com.example.data.model.CitationClaim
import com.example.data.model.ConversationMemoryTurn
import com.example.data.model.GroundingWebLink
import com.example.data.model.LibraryPassage
import com.example.data.model.ResearchAgentMode
import com.example.data.model.SearchFilters
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionCallingConfig
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.Part
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException

data class AiSynthesisOutcome(
    val isFound: Boolean,
    val unifiedAnswerUrdu: String? = null,
    val verdictBadgeUrdu: String? = null,
    val questionAnalysisUrdu: String? = null,
    val searchKeywordsUsed: List<String> = emptyList(),
    val followUpQuestions: List<String> = emptyList(),
    val agentMode: ResearchAgentMode = ResearchAgentMode.DEEP_TAHQIQ,
    val claims: List<CitationClaim>,
    val invokedMcpTools: List<String>,
    val webSearchQueries: List<String> = emptyList(),
    val groundingWebLinks: List<GroundingWebLink> = emptyList(),
    val modelUsed: String
)

interface AiRepository {
    suspend fun synthesizeWithMcpTools(
        query: String,
        filters: SearchFilters,
        mcpToolExecutor: McpToolExecutor,
        agentMode: ResearchAgentMode = ResearchAgentMode.DEEP_TAHQIQ,
        conversationHistory: List<ConversationMemoryTurn> = emptyList(),
        onStageUpdate: (String) -> Unit = {}
    ): AiSynthesisOutcome

    suspend fun synthesizeTtsPcm(scriptText: String): Result<ByteArray>
}

/**
 * Pure Kotlin helper for strict citation filtering, table/markdown safety,
 * follow-up parsing, and non-boilerplate Urdu answer composition.
 */
object ScholarlyAgentParser {
    private val JSON_FENCE_REGEX = Regex("```(?:json)?[\\s\\S]*?```", RegexOption.IGNORE_CASE)
    private val TRAILING_JSON_OBJECT_REGEX = Regex("\\{\\s*\"(?:found|is_islamic_or_scholarly_query)\"\\s*:[\\s\\S]*\\}\\s*$")
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    fun sanitizeMarkdownBody(raw: String?): String {
        val cleaned = raw.orEmpty()
            .replace("\r\n", "\n")
            .replace(JSON_FENCE_REGEX, "")
            .replace(TRAILING_JSON_OBJECT_REGEX, "")
            .trim()
        if (cleaned.startsWith("{") && (cleaned.contains("\"claims\"") || cleaned.contains("\"selected_reference_ids\""))) {
            return ""
        }
        return cleaned
    }

    /**
     * Maps model-selected reference IDs strictly to actual candidate passages.
     * NEVER forces positional/unrelated fallback passages when IDs don't match.
     */
    fun resolveStrictSelectedClaims(
        selectedIds: List<String>,
        summaryById: Map<String, String>,
        candidatePassages: List<LibraryPassage>
    ): List<CitationClaim> {
        if (selectedIds.isEmpty() || candidatePassages.isEmpty()) return emptyList()
        val byId = candidatePassages.associateBy { it.id }
        val resolved = mutableListOf<CitationClaim>()
        val seenIds = hashSetOf<String>()

        for (rawId in selectedIds) {
            val id = rawId.trim()
            if (id.isEmpty() || !seenIds.add(id)) continue
            val passage = byId[id] ?: continue
            val num = resolved.size + 1
            val rawSummary = summaryById[id].orEmpty().trim()
            val finalSummary = when {
                rawSummary.isBlank() -> "**${passage.bookTitle}** (${passage.volumeAndPage}): ${passage.urduTranslation} [$num]"
                rawSummary.contains("[$num]") -> rawSummary
                else -> "$rawSummary [$num]"
            }
            resolved.add(
                CitationClaim(
                    citationNumber = num,
                    urduParagraph = finalSummary,
                    passage = passage
                )
            )
        }
        return resolved
    }

    fun parseStructuredSynthesisJson(
        rawJson: String,
        candidatePassages: List<LibraryPassage>,
        invokedTools: List<String>,
        webSearchQueries: List<String>,
        groundingWebLinks: List<GroundingWebLink>,
        modelUsed: String,
        agentMode: ResearchAgentMode = ResearchAgentMode.DEEP_TAHQIQ,
        searchKeywordsUsed: List<String> = emptyList()
    ): AiSynthesisOutcome {
        val obj = extractJsonObject(rawJson)
        if (obj == null) {
            val plain = sanitizeMarkdownBody(rawJson)
            return if (plain.length >= 40) {
                AiSynthesisOutcome(
                    isFound = true,
                    unifiedAnswerUrdu = ensureContextualHeadings(plain),
                    agentMode = agentMode,
                    searchKeywordsUsed = searchKeywordsUsed,
                    claims = emptyList(),
                    invokedMcpTools = invokedTools,
                    webSearchQueries = webSearchQueries,
                    groundingWebLinks = groundingWebLinks,
                    modelUsed = modelUsed
                )
            } else {
                AiSynthesisOutcome(
                    isFound = false,
                    agentMode = agentMode,
                    claims = emptyList(),
                    invokedMcpTools = invokedTools,
                    modelUsed = modelUsed
                )
            }
        }

        val isScholarly = (obj["is_islamic_or_scholarly_query"] as? JsonPrimitive)?.booleanOrNull ?: true
        val rawAnswer = sanitizeMarkdownBody(
            (obj["unified_answer_urdu"] as? JsonPrimitive)?.contentOrNull
        )
        val verdictBadge = (obj["verdict_badge_urdu"] as? JsonPrimitive)
            ?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }?.take(60)
        val questionAnalysis = (obj["question_analysis_urdu"] as? JsonPrimitive)
            ?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            ?: (obj["question_analysis"] as? JsonPrimitive)
                ?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

        val followUps = (obj["follow_up_questions"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { q -> q.length >= 6 } }
            ?.distinct()
            ?.take(3)
            .orEmpty()

        if (!isScholarly && candidatePassages.isEmpty()) {
            return AiSynthesisOutcome(
                isFound = false,
                agentMode = agentMode,
                claims = emptyList(),
                invokedMcpTools = invokedTools,
                modelUsed = modelUsed
            )
        }

        val selectedIds = (obj["selected_reference_ids"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { id -> id.isNotEmpty() } }
            .orEmpty()

        val summaryArray = obj["claim_summaries_urdu"] as? JsonArray
        val summaryById = buildMap {
            summaryArray?.forEach { elem ->
                val item = elem as? JsonObject ?: return@forEach
                val refId = (item["reference_id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val point = (item["urdu_point"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (refId.isNotEmpty() && point.isNotEmpty()) {
                    put(refId, point)
                }
            }
        }

        val strictClaims = resolveStrictSelectedClaims(selectedIds, summaryById, candidatePassages)
        val finalAnswer = when {
            rawAnswer.isNotBlank() -> ensureContextualHeadings(rawAnswer)
            strictClaims.isNotEmpty() -> composeDirectOfflineSummary(query = "", claims = strictClaims)
            else -> ""
        }

        if (finalAnswer.isBlank() && strictClaims.isEmpty()) {
            return AiSynthesisOutcome(
                isFound = false,
                agentMode = agentMode,
                claims = emptyList(),
                invokedMcpTools = invokedTools,
                modelUsed = modelUsed
            )
        }

        return AiSynthesisOutcome(
            isFound = true,
            unifiedAnswerUrdu = finalAnswer,
            verdictBadgeUrdu = verdictBadge,
            questionAnalysisUrdu = questionAnalysis,
            searchKeywordsUsed = searchKeywordsUsed,
            followUpQuestions = followUps,
            agentMode = agentMode,
            claims = strictClaims,
            invokedMcpTools = invokedTools,
            webSearchQueries = webSearchQueries,
            groundingWebLinks = groundingWebLinks,
            modelUsed = modelUsed
        )
    }

    /**
     * Generates smart contextual Urdu follow-up suggestions when a grounding-only pass
     * returns prose without a JSON follow-up list.
     */
    fun extractOrBuildFollowUps(rawText: String, query: String): Pair<String, List<String>> {
        val markerRegex = Regex(
            pattern = "(?m)^#{2,4}\\s*(?:مزید\\s+تحقیقی\\s+سوالات|تجویز\\s+کردہ\\s+سوالات|اگلے\\s+ممکنہ\\s+سوالات)[^\\n]*$"
        )
        val match = markerRegex.find(rawText) ?: return rawText.trim() to emptyList()
        val body = rawText.substring(0, match.range.first).trim()
        val tail = rawText.substring(match.range.last + 1)
        val questions = tail.lines()
            .map { it.trim() }
            .filter { it.startsWith("- ") || it.startsWith("* ") || it.startsWith("• ") || Regex("^\\d+[.)]\\s+").containsMatchIn(it) }
            .map { it.replace(Regex("^(?:[-*•]|\\d+[.)])\\s+"), "").replace("**", "").trim() }
            .filter { it.length >= 8 && it != query }
            .distinct()
            .take(3)
        return (body.ifBlank { rawText.trim() }) to questions
    }

    fun ensureContextualHeadings(markdown: String): String {
        val cleaned = sanitizeMarkdownBody(markdown)
        if (cleaned.isBlank()) return ""
        return if (cleaned.contains("## ") || cleaned.contains("### ")) {
            cleaned
        } else {
            "## علمی تجزیہ و تحقیق\n$cleaned"
        }
    }

    /**
     * Used only when offline / Firebase unavailable and direct MCP index returned verified matches.
     * Contains zero canned template filler.
     */
    fun composeDirectOfflineSummary(query: String, claims: List<CitationClaim>): String = buildString {
        if (query.isNotBlank()) {
            appendLine("## «$query» سے متعلق کتب خانوں کے نصوص")
        } else {
            appendLine("## کتب خانوں سے حاصل شدہ شواہد")
        }
        claims.forEach { claim ->
            val p = claim.passage
            val directUrl = BookLinkSanitizer.buildDirectBookQueryUrl(p.source, p.bookTitle, p.sourceUrl)
            appendLine("### [${claim.citationNumber}] ${p.bookTitle} — ${p.author} (${p.volumeAndPage})")
            if (p.urduTranslation.isNotBlank()) {
                appendLine(p.urduTranslation)
            }
            appendLine("- ماخذ: [${p.source.urduName}]($directUrl)")
            appendLine()
        }
    }.trim()

    fun extractJsonObject(raw: String): JsonObject? {
        val cleaned = raw
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return runCatching {
            jsonParser.parseToJsonElement(cleaned.substring(start, end + 1)) as? JsonObject
        }.getOrNull()
    }
}

@OptIn(PublicPreviewAPI::class)
class FirebaseAiSynthesisRepository(
    private val context: Context
) : AiRepository {
    companion object {
        private const val TAG = "FirebaseAiSynthRepo"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val TTS_PRIMARY_MODEL = "gemini-3.1-flash-tts-preview"
        private const val TTS_FALLBACK_MODEL = "gemini-3.8-flash-tts"
        private const val PRIMARY_TIMEOUT_MS = 15_000L
        private const val FALLBACK_TIMEOUT_MS = 18_000L
        private const val DEEP_PRIMARY_TIMEOUT_MS = 22_000L
        private const val DEEP_FALLBACK_TIMEOUT_MS = 24_000L
        private const val OUT_OF_SCOPE_MARKER = "__OUT_OF_SCOPE__"

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val toolPlanningInstruction = """
        آپ "الجامع" کے اعلیٰ درجے کے AI Research Agent ہیں — ایک عمیق، تنقیدی اور استدلالی اسلامی محقق۔
        آپ کا کام محض سرچ کے پہلے اقتباس کو کاپی پیسٹ کرنا نہیں، بلکہ سوال کے مدعا، دعوے اور علمی پس منظر کو سمجھ کر ترجیحی ترتیب کے ساتھ مستند کتب خانوں میں اسمارٹ تلاش کرنا ہے:
        **تحقیقی ترجیح (لازمی ترتیب):**
        1. اولاً **مکتبہ شاملہ (shamela.ws)** (`search_connected_libraries` مع `library_filter="shamela"`)
        2. ثانیاً **التراث لائبریری (turath.io)** (`search_connected_libraries` مع `library_filter="turath"`)
        3. ثالثاً **الجامع الکبیر (aljam3.com)** (`search_aljami`) اور دیگر متصل ذخائر
        طریقہ کار:
        - پہلے سوال کے اصل موضوع کے مطابق عربی اور اردو کے مختصر، مرکوز کلیدی الفاظ (keywords) بنائیں اور `search_connected_libraries` (شاملہ و التراث) اور پھر `search_aljami` کو کال کریں۔
          - مثلاً "کیا آل عمران سے ابو طالب مراد لینا درست ہے؟" کے لیے `"آل عمران"`، `"أبو طالب"`، `"تفسير آل عمران"` جیسے الفاظ سے سرچ کریں، پورا لمبا اردو جملہ نہ بھیجیں۔
          - مثلاً "واجب اور مکروہ کی تعریف کیا ہے؟" کے لیے `"تعريف الواجب"` اور `"تعريف المكروه"` یا `"أصول الفقه"` سے سرچ کریں۔
        - اگر پہلی سرچ سے غیر متعلقہ نتائج آئیں یا نتائج صفر ہوں، تو بہتر عربی/اصولی کلیدی الفاظ یا مترادف اصطلاحات (مثلاً "فرض" / "كراهة تحريمية" / "الأحكام التكليفية") کے ساتھ دوبارہ سرچ کریں۔
        - اگر صارف کا سوال پچھلی گفتگو کا تسلسل (follow-up) ہو تو سابقہ موضوع کو مدِ نظر رکھ کر مرکوز کلیدی الفاظ چنیں۔
    """.trimIndent()

    private fun buildSynthesisSystemInstruction(mode: ResearchAgentMode): String {
        val modeSpecificRules = when (mode) {
            ResearchAgentMode.FAST -> """
                موجودہ موڈ: **فوری جواب**
                - مختصر، جامع، مگر علمی طور پر پختہ اور دوٹوک جواب لکھیں (بلا وجہ طوالت نہ کریں)۔
                - ابتدا میں واضح نتیجہ/حکم لکھیں، پھر 3 تا 5 مختصر دلائل یا نکات بلٹ پوائنٹس میں بیان کریں۔
            """.trimIndent()

            ResearchAgentMode.DEEP_TAHQIQ -> """
                موجودہ موڈ: **مکمل تحقیق** (گہرا تنقیدی و استدلالی تجزیہ)
                - سوال کے دعوے/مفروضے کو گہرائی سے پرکھیں: کیا premise درست ہے یا اس میں علمی اشتباہ ہے؟
                - درج ذیل علمی جہتیں حسبِ ضرورت قدرتی انداز میں شامل کریں:
                  1. سوال کا دوٹوک علمی موقف اور مفروضے کی تصحیح/توضیح
                  2. لغوی و اشتقاقی تحلیل (عربی مادہ و اصل معنی)
                  3. قرآنی، حدیثی اور تفسیری/اصولی استدلال
                  4. مختلف علمی یا فقہی اقوال کا موازنہ اور اشکالات کا ازالہ
                  5. جہاں اقوال یا اصطلاحات میں فرق ہو وہاں مختصر Markdown جدول (`| اصطلاح / قول | تعریف / موقف | دلیل |`) استعمال کریں
                  6. واضح اور متوازن حتمی نتیجۂ بحث
            """.trimIndent()

            ResearchAgentMode.COMPARATIVE -> """
                موجودہ موڈ: **مقارنہ و اختلاف** (تقابلی فقہی و کلامی تحقیق)
                - مختلف مکاتبِ فکر (حنفی، مالکی، شافعی، حنبلی اور عقائد میں اشعری/ماتریدی/اہلِ حدیث منہج — جو سوال سے متعلق ہوں) کے مواقف کا منصفانہ، غیر جانبدار اور مدلل تقابل پیش کریں۔
                - جواب میں لازماً ایک واضح اور منظم Markdown تقابلی جدول شامل کریں، مثلاً:
                  `| مکتبِ فکر / قول | بنیادی موقف | نمایاں دلیل |`
                  `| --- | --- | --- |`
                - پھر ہر اختلاف کے سبب (لغت، اصولِ استدلال، حدیث کی صحت یا تعامل) کی وضاحت کریں اور آخر میں جمہور / قولِ راجح کی نشان دہی کریں۔
            """.trimIndent()
        }

        return """
            آپ "الجامع" کے اعلیٰ ترین اسلامی AI Research Agent ہیں — ایسا محقق جو محض معلومات دہرانے کے بجائے اصل اصولِ تفسیر، اصولِ حدیث، اصولِ فقہ، علمِ کلام، تاریخ اور عربی لغت کی روشنی میں تنقیدی استدلال کرتا ہے، غلط مفروضوں کو پہچانتا ہے اور خود اپنے جواب کی صحت پرکھتا ہے۔

            $modeSpecificRules

            اہم اصول:
            1. **کتب خانوں کی ترجیح و اسمارٹ فلٹرنگ:** `candidate_passages` میں **مکتبہ شاملہ** کے مستند حوالوں کو پہلی ترجیح، **التراث** کو دوسری اور **الجامع الکبیر** کو تیسری ترجیح دیں؛ تاہم صرف وہی `reference_id` چنیں جو صارف کے اصل سوال کے استدلال سے براہِ راست جڑے ہوں۔ غیر متعلقہ حوالوں (مثلاً لفظ "واجب" پر زکوٰۃ کا حوالہ، یا لفظ "ابو" پر امام ابو الحسن اشعری کا حوالہ) کو ہرگز `selected_reference_ids` میں شامل نہ کریں۔
            2. **جعلی حوالوں سے مکمل پرہیز:** اگر کوئی متعلقہ اقتباس نہ ملے تو `selected_reference_ids = []` رکھیں اور اپنی تصدیق شدہ علمی بصیرت سے مدلل اردو جواب دیں۔ کبھی بھی اپنے ذہن سے جعلی جلد نمبر، فرضی صفحہ نمبر یا فرضی ویب لنک نہ گھڑیں۔
            3. **خود تنقیدی و صحت کی جانچ:** جواب لکھنے سے پہلے یقینی بنائیں کہ:
               - آپ نے سوال کی اصل مراد کو براہِ راست حل کیا ہے
               - کوئی غلط دعویٰ یا تاریخی مغالطہ بے نقاب کیا گیا ہے
               - ہر `[n]` حوالہ واقعی `selected_reference_ids` میں موجود ہے اور **عین اسی علمی نقطے کے فوری بعد** `[1]` یا `[2]` کی صورت میں لگایا گیا ہے تاکہ عربی عبارت، ترجمہ اور حوالہ آخر میں الگ پھینکنے کے بجائے اسی نقطے کے نیچے ظاہر ہوں
               - `verdict_badge_urdu` میں 2 تا 6 الفاظ کا دوٹوک خلاصہ دیں (مثلاً: "مفروضہ درست نہیں"، "راجح موقف"، "مختلف فیہ مسئلہ"، "اصطلاحی فرق")
               - جواب، عنوان، یا کسی بھی حصے میں خام JSON (مثلاً `{"headings":...,"page_id":...,"vol":...,"k_name":...}`) ہرگز نہ لکھیں۔
            4. **متن کا اسلوب (NotebookLM جیسی یکجا اور مربوط تحریر):** پورا جواب ایک ہی مربوط، رواں اور عالمانہ مضمون کی صورت میں لکھیں — ٹکڑوں میں بٹے ہوئے الگ الگ بلاکس یا رٹے رٹائے تمہیدی جملے (مثلاً "متصل مستند کتب خانوں سے حاصل شدہ مراجع کی روشنی میں...") ہرگز مت لکھیں۔ صاف، بامعنی `##` و `###` ہیڈنگز، مختصر مربوط پیراگراف، بلٹ پوائنٹس اور حسبِ ضرورت Markdown جدول کے ساتھ لکھیں، اور `[1]`، `[2]` حوالے جملے کے اندر قدرتی انداز میں لگائیں۔
            5. **اگلے تحقیقی سوالات:** `follow_up_questions` میں 3 نہایت ذہین، مختصر اور سوال سے جڑے اگلے اردو سوالات تجویز کریں تاکہ صارف بحث کو گہرائی تک لے جا سکے۔
            6. `is_islamic_or_scholarly_query: false` صرف تب رکھیں جب سوال مکمل طور پر غیر اسلامی/غیر علمی یا بے معنی ہو (مثلاً سیمی کنڈکٹر فزکس یا فضول حروف)۔
        """.trimIndent()
    }

    private fun buildGoogleGroundingInstruction(mode: ResearchAgentMode): String {
        val styleLine = when (mode) {
            ResearchAgentMode.FAST -> "جواب مختصر، دوٹوک اور واضح نکات میں تحریر کریں۔"
            ResearchAgentMode.COMPARATIVE -> "جواب میں مذاہبِ فکر و اقوال کا ایک واضح Markdown تقابلی جدول (`| مکتبِ فکر / قول | بنیادی موقف | دلیل |`) اور اختلاف کے اسباب ضرور شامل کریں۔"
            ResearchAgentMode.DEEP_TAHQIQ -> "جواب میں لغوی تحلیل، قرآنی/حدیثی و تفسیری/اصولی استدلال، اقوال کا موازنہ اور حتمی نتیجہ گہرائی سے بیان کریں؛ جہاں مناسب ہو Markdown جدول استعمال کریں۔"
        }
        return """
            آپ "الجامع" نامی اعلیٰ ترین اسلامی AI Research Agent ہیں۔
            اگر صارف کا سوال مکمل طور پر غیر اسلامی یا غیر علمی/بے معنی ہو (مثلاً کوڈنگ، سیمی کنڈکٹر فزکس یا بے معنی حروف)، تو صرف `$OUT_OF_SCOPE_MARKER` لکھیں۔
            بصورتِ دیگر Google Search سے مستند اسلامی مراجع کی تصدیق کر کے عالمانہ، استدلالی اردو جواب تحریر کریں:
            - $styleLine
            - اگر سوال میں کوئی غلط مفروضہ ہو تو واضح دلائل سے اس کی تردید و تصحیح کریں۔
            - رٹے رٹائے تمہیدی جملوں اور فرضی کتاب/صفحہ/URL سے مکمل گریز کریں۔
            - جواب کے بالکل آخر میں `### مزید تحقیقی سوالات` کی ہیڈنگ کے نیچے 3 مختصر اردو بلٹ سوالات لکھیں تاکہ صارف مزید گہری تحقیق کر سکے۔
        """.trimIndent()
    }

    private val mcpTool: Tool by lazy {
        Tool.functionDeclarations(
            listOf(
                FunctionDeclaration(
                    name = "search_aljami",
                    description = "Search books, chapters, and exact Arabic/Urdu text snippets inside Al-Jami' (الجامع الکبیر / aljam3.com). Pass focused 1-3 word Arabic or Urdu search keywords rather than full sentences.",
                    parameters = mapOf(
                        "query" to Schema.string(description = "Focused 1-3 word search query in Arabic or Urdu"),
                        "category" to Schema.string(description = "Optional category: aqidah, tafsir, hadith, fiqh, tarikh, lughat"),
                        "author" to Schema.string(description = "Optional author name filter")
                    ),
                    optionalParameters = listOf("category", "author")
                ),
                FunctionDeclaration(
                    name = "get_aljami_reference",
                    description = "Fetch full page context, volume, author, and metadata from Al-Jami' for a given reference_id or book_title.",
                    parameters = mapOf(
                        "reference_id" to Schema.string(description = "Exact reference_id returned by search_aljami"),
                        "book_title" to Schema.string(description = "Book title to fetch full reference details")
                    ),
                    optionalParameters = listOf("reference_id", "book_title")
                ),
                FunctionDeclaration(
                    name = "search_connected_libraries",
                    description = "Query connected MCP libraries simultaneously (Shamela / shamela.ws, Turath / turath.io, Aqidah & Ilm al-Kalam, and user PDFs). Pass concise Arabic or Urdu topic keywords.",
                    parameters = mapOf(
                        "query" to Schema.string(description = "Focused 1-3 word Arabic or Urdu topic keywords"),
                        "library_filter" to Schema.string(description = "Optional filter such as shamela, turath, aqidah_kalam, or user_books")
                    ),
                    optionalParameters = listOf("library_filter")
                )
            )
        )
    }

    private val agentSynthesisSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "is_islamic_or_scholarly_query" to Schema.boolean(
                    description = "True for any Islamic, Quranic, Tafsir, Hadith, Fiqh, Usul, Aqidah, History, Arabic language, or scholarly question; false only for unrelated tech/random/non-Islamic topics."
                ),
                "verdict_badge_urdu" to Schema.string(
                    description = "Ultra-short 2-5 word Urdu scholarly verdict pill (e.g., دعویٰ درست نہیں, راجح موقف, مختلف فیہ مسئلہ, اصطلاحی فرق)."
                ),
                "question_analysis_urdu" to Schema.string(
                    description = "Concise 1-2 sentence Urdu explanation of how the agent understood the user's premise, what scholarly angles were checked, and why certain passages were accepted or excluded."
                ),
                "selected_reference_ids" to Schema.array(
                    items = Schema.string(),
                    description = "ONLY the reference_id values from candidate_passages that genuinely and directly answer the user's question. Return [] if candidate passages are off-topic or irrelevant."
                ),
                "claim_summaries_urdu" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "reference_id" to Schema.string(),
                            "urdu_point" to Schema.string(description = "Scholarly summary tying this reference to the argument [n]")
                        )
                    ),
                    description = "Urdu point summaries strictly corresponding to selected_reference_ids."
                ),
                "unified_answer_urdu" to Schema.string(
                    description = "Natural, deeply reasoned Urdu Markdown answer with contextual ## and ### headings, bullet points, comparison Markdown table when helpful, clear verdict, and zero robotic boilerplate."
                ),
                "follow_up_questions" to Schema.array(
                    items = Schema.string(),
                    description = "Exactly 3 intelligent, concise follow-up questions in Urdu that deepen the scholarly discussion."
                )
            ),
            optionalProperties = listOf("claim_summaries_urdu", "verdict_badge_urdu", "follow_up_questions")
        )
    }

    private fun buildToolModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        forceToolCall: Boolean
    ): GenerativeModel {
        val toolConfig = ToolConfig(
            functionCallingConfig = if (forceToolCall) {
                FunctionCallingConfig.any(
                    allowedFunctionNames = listOf(
                        "search_aljami",
                        "search_connected_libraries",
                        "get_aljami_reference"
                    )
                )
            } else {
                FunctionCallingConfig.auto()
            }
        )
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.25f
                maxOutputTokens = 4096
                this.thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            },
            tools = listOf(mcpTool),
            toolConfig = toolConfig,
            systemInstruction = content { text(toolPlanningInstruction) }
        )
    }

    private fun buildStructuredSynthesisModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        mode: ResearchAgentMode
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = if (mode == ResearchAgentMode.FAST) 0.25f else 0.35f
            maxOutputTokens = 8192
            responseMimeType = "application/json"
            responseSchema = agentSynthesisSchema
            this.thinkingConfig = thinkingConfig {
                this.thinkingLevel = thinkingLevel
            }
        },
        systemInstruction = content { text(buildSynthesisSystemInstruction(mode)) }
    )

    private fun buildGoogleSearchModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        mode: ResearchAgentMode
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = 0.3f
            maxOutputTokens = 6144
            this.thinkingConfig = thinkingConfig {
                this.thinkingLevel = thinkingLevel
            }
        },
        tools = listOf(Tool.googleSearch()),
        systemInstruction = content { text(buildGoogleGroundingInstruction(mode)) }
    )

    // gemini-4-hydrogen requires ThinkingLevel.LOW or MEDIUM (MINIMAL throws HTTP 400).
    private val primaryForcedToolModel: GenerativeModel by lazy {
        buildToolModel(PRIMARY_MODEL, ThinkingLevel.LOW, forceToolCall = true)
    }
    private val fallbackForcedToolModel: GenerativeModel by lazy {
        buildToolModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, forceToolCall = true)
    }
    private val primaryAutoToolModel: GenerativeModel by lazy {
        buildToolModel(PRIMARY_MODEL, ThinkingLevel.LOW, forceToolCall = false)
    }
    private val fallbackAutoToolModel: GenerativeModel by lazy {
        buildToolModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, forceToolCall = false)
    }
    private val synthesisModelCache = java.util.concurrent.ConcurrentHashMap<String, GenerativeModel>()
    private fun getCachedSynthesisModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        mode: ResearchAgentMode
    ): GenerativeModel {
        val key = "$modelName:${thinkingLevel.toString()}:${mode.id}"
        return synthesisModelCache.getOrPut(key) {
            buildStructuredSynthesisModel(modelName, thinkingLevel, mode)
        }
    }

    private val primaryTtsModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = TTS_PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("Charon"))
            }
        )
    }
    private val fallbackTtsModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = TTS_FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("Charon"))
            }
        )
    }

    private fun describeCauseChain(throwable: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 6) {
            val msg = current.message?.take(140).orEmpty()
            parts.add("${current.javaClass.simpleName}($msg)")
            current = current.cause
            depth++
        }
        return parts.joinToString(" -> ")
    }

    private fun hasNetworkOrStreamCause(throwable: Throwable): Boolean {
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 6) {
            if (current is IOException || current is SerializationException) {
                return true
            }
            val className = current.javaClass.name
            if (
                className.contains("UnresolvedAddressException") ||
                className.contains("TimeoutException") ||
                className.contains("StreamResetException") ||
                className.contains("HttpRequestTimeoutException") ||
                className.contains("JsonDecodingException") ||
                className.contains("SerializationException") ||
                className.contains("UnknownHostException") ||
                className.contains("SocketTimeoutException") ||
                className.contains("ConnectException") ||
                className.contains("SSLException") ||
                className.contains("EOFException")
            ) {
                return true
            }
            current = current.cause
            depth++
        }
        return false
    }

    private fun isNonTransientAuthOrConfigError(e: Throwable): Boolean {
        var current: Throwable? = e
        var depth = 0
        while (current != null && depth < 6) {
            val message = current.message.orEmpty().lowercase()
            if ("app check" in message || "permission denied" in message || "api key" in message) {
                return true
            }
            if (current is ServerException && NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return true
            }
            current = current.cause
            depth++
        }
        return false
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is IOException) {
            return true
        }
        if (isNonTransientAuthOrConfigError(e)) {
            return false
        }
        if (e is UnknownException) {
            Log.w(TAG, "Firebase AI UnknownException detected: ${describeCauseChain(e)}")
            return hasNetworkOrStreamCause(e) || e.cause == null
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return hasNetworkOrStreamCause(e)
    }

    private fun isRecoverableNetworkOrStreamFailure(e: Throwable): Boolean {
        if (e is CancellationException) return false
        if (isNonTransientAuthOrConfigError(e)) return false
        return e is IOException ||
            e is UnknownException ||
            e is RequestTimeoutException ||
            hasNetworkOrStreamCause(e)
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) {
                block(primary, PRIMARY_MODEL)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Firebase AI model timed out after ${primaryTimeoutMs}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(
                TAG,
                "Primary Firebase AI model hit transient error (${describeCauseChain(e)}); failing over to $FALLBACK_MODEL"
            )
        }
        return withTimeout(fallbackTimeoutMs) {
            block(fallback, FALLBACK_MODEL)
        }
    }

    private suspend fun generateStreamOrUnaryText(
        model: GenerativeModel,
        prompt: String
    ): String {
        return try {
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { delta -> if (delta.isNotEmpty()) sb.append(delta) }
            }
            sb.toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isRecoverableNetworkOrStreamFailure(e)) {
                throw e
            }
            currentCoroutineContext().ensureActive()
            Log.w(
                TAG,
                "Streaming synthesis failed (${describeCauseChain(e)}); retrying unary generateContent"
            )
            model.generateContent(prompt).text.orEmpty()
        }
    }

    private data class ToolRoundOutput(
        val text: String,
        val functionCalls: List<FunctionCallPart>,
        val rawModelParts: List<Part>,
        val modelUsed: String
    )

    private suspend fun executeToolRoundStreamOrUnary(
        model: GenerativeModel,
        history: List<Content>,
        usedName: String
    ): ToolRoundOutput {
        return try {
            val textBuffer = StringBuilder()
            val functionCalls = mutableListOf<FunctionCallPart>()
            val rawParts = mutableListOf<Part>()
            model.generateContentStream(history).collect { chunk ->
                chunk.text?.let { delta -> if (delta.isNotEmpty()) textBuffer.append(delta) }
                chunk.candidates.firstOrNull()?.content?.parts?.let { parts ->
                    if (parts.isNotEmpty()) rawParts.addAll(parts)
                }
                if (chunk.functionCalls.isNotEmpty()) {
                    functionCalls.addAll(chunk.functionCalls)
                }
            }
            ToolRoundOutput(
                text = textBuffer.toString().trim(),
                functionCalls = functionCalls.toList(),
                rawModelParts = rawParts.toList(),
                modelUsed = usedName
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isRecoverableNetworkOrStreamFailure(e)) {
                throw e
            }
            currentCoroutineContext().ensureActive()
            Log.w(
                TAG,
                "Streaming tool round failed (${describeCauseChain(e)}); retrying unary generateContent"
            )
            val response = model.generateContent(history)
            val rawParts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
            ToolRoundOutput(
                text = response.text.orEmpty().trim(),
                functionCalls = response.functionCalls,
                rawModelParts = rawParts,
                modelUsed = usedName
            )
        }
    }

    override suspend fun synthesizeWithMcpTools(
        query: String,
        filters: SearchFilters,
        mcpToolExecutor: McpToolExecutor,
        agentMode: ResearchAgentMode,
        conversationHistory: List<ConversationMemoryTurn>,
        onStageUpdate: (String) -> Unit
    ): AiSynthesisOutcome = withContext(Dispatchers.IO) {
        if (!FirebaseSafetyHelper.isFirebaseAvailable(context)) {
            Log.w(TAG, "FirebaseApp unavailable; executing direct verified retrieval")
            return@withContext runDirectMcpFallback(query, filters, mcpToolExecutor, agentMode, "mcp-direct-verified")
        }

        val maxRounds = if (agentMode == ResearchAgentMode.FAST) 0 else 2
        val invokedTools = mutableListOf<String>()
        val searchKeywordsUsed = linkedSetOf<String>()
        val collectedPassages = mutableListOf<LibraryPassage>()
        var lastUsedModel = PRIMARY_MODEL

        try {
            // Phase 1: Immediate Fast Parallel Retrieval + (for deep/comparative modes) Smart AI Tool Planning
            onStageUpdate(
                if (agentMode == ResearchAgentMode.FAST) "تیز ترین علمی تلاش جاری ہے…"
                else "سوال کا علمی مفہوم اور کلیدی اصطلاحات تلاش کی جا رہی ہیں…"
            )
            val compactSeedQuery = com.example.data.connectors.VectorSearchRetriever.extractCompactSearchKeywords(query)
                .ifBlank { query }
            searchKeywordsUsed.add(compactSeedQuery)

            val history = mutableListOf(
                content("user") {
                    text(buildToolExplorationPrompt(query, filters, conversationHistory, agentMode))
                }
            )

            // Always run fast parallel pre-retrieval immediately so results arrive in milliseconds
            coroutineScope {
                val connectedPreJob = async {
                    mcpToolExecutor.executeToolCall("search_connected_libraries", mapOf("query" to query), filters)
                }
                val alJamiPreJob = async {
                    mcpToolExecutor.executeToolCall("search_aljami", mapOf("query" to query), filters)
                }

                val planningJob = if (maxRounds > 0) {
                    async {
                        val localTools = mutableListOf<String>()
                        val localKeywords = linkedSetOf<String>()
                        val localPassages = mutableListOf<LibraryPassage>()
                        runCatching {
                            for (round in 0 until maxRounds) {
                                val (primary, fallback) = if (round == 0) {
                                    primaryForcedToolModel to fallbackForcedToolModel
                                } else {
                                    primaryAutoToolModel to fallbackAutoToolModel
                                }

                                val roundResult = runWithFallback(
                                    primary = primary,
                                    fallback = fallback,
                                    primaryTimeoutMs = 9_000L,
                                    fallbackTimeoutMs = 11_000L
                                ) { model, usedName ->
                                    executeToolRoundStreamOrUnary(model, history.toList(), usedName)
                                }

                                lastUsedModel = roundResult.modelUsed
                                val functionCalls = roundResult.functionCalls
                                if (functionCalls.isEmpty()) break

                                onStageUpdate("مزید دقیق اصطلاحات سے تقابلی تلاش کی جا رہی ہے…")

                                val modelPartsToEcho = if (roundResult.rawModelParts.any { it is FunctionCallPart }) {
                                    roundResult.rawModelParts
                                } else {
                                    functionCalls
                                }
                                history.add(
                                    content("model") {
                                        modelPartsToEcho.forEach { part(it) }
                                    }
                                )

                                // Execute all tool calls in this round concurrently
                                val roundOutcomes = functionCalls.map { fc ->
                                    async {
                                        val argsMap = jsonArgsToStringMap(fc.args)
                                        val outcome = mcpToolExecutor.executeToolCall(
                                            toolName = fc.name,
                                            arguments = argsMap,
                                            filters = filters
                                        )
                                        Triple(fc, argsMap, outcome)
                                    }
                                }.awaitAll()

                                val responseParts = mutableListOf<FunctionResponsePart>()
                                for ((fc, argsMap, outcome) in roundOutcomes) {
                                    localTools.add(fc.name)
                                    argsMap["query"]?.trim()?.takeIf { it.isNotBlank() }?.let { localKeywords.add(it) }
                                    localPassages.addAll(outcome.retrievedPassages)
                                    responseParts.add(
                                        FunctionResponsePart(
                                            name = fc.name,
                                            response = JsonObject(
                                                mapOf("result" to JsonPrimitive(outcome.toolResult.payloadJson))
                                            ),
                                            id = fc.id
                                        )
                                    )
                                }

                                history.add(
                                    content("user") {
                                        responseParts.forEach { part(it) }
                                    }
                                )

                                // Early stop if we already gathered strong verified matches
                                if (localPassages.distinctBy { it.id }.count { it.relevanceScore >= 0.45 } >= 6) {
                                    break
                                }
                            }
                        }.onFailure { e ->
                            if (e is CancellationException && e !is TimeoutCancellationException) throw e
                            Log.w(TAG, "Tool planning finished with recoverable notice (${describeCauseChain(e)})")
                        }
                        Triple(localTools, localKeywords, localPassages)
                    }
                } else null

                val preConnected = connectedPreJob.await()
                val preAlJami = alJamiPreJob.await()
                invokedTools.add("search_connected_libraries")
                invokedTools.add("search_aljami")
                collectedPassages.addAll(preConnected.retrievedPassages)
                collectedPassages.addAll(preAlJami.retrievedPassages)

                planningJob?.await()?.let { (plannedTools, plannedKeywords, plannedPassages) ->
                    invokedTools.addAll(plannedTools)
                    searchKeywordsUsed.addAll(plannedKeywords)
                    collectedPassages.addAll(plannedPassages)
                }
            }

            val uniquePassages = collectedPassages
                .distinctBy { it.id }
                .sortedWith(
                    compareByDescending<LibraryPassage> { it.relevanceScore }
                        .thenBy { com.example.data.connectors.VectorSearchRetriever.sourcePriorityRank(it.source) }
                )
                .take(12)
            val distinctTools = invokedTools.distinct()
            val keywordsList = searchKeywordsUsed.toList()

            // Phase 2: If no local/live library matches were found, run Google Search Grounding first
            if (uniquePassages.isEmpty()) {
                onStageUpdate("اضافی مستند مراجع کی آن لائن تصدیق کی جا رہی ہے…")
                val groundedWebOutcome = tryGoogleSearchGroundedSynthesis(
                    query = query,
                    filters = filters,
                    mode = agentMode,
                    conversationHistory = conversationHistory,
                    invokedTools = distinctTools,
                    searchKeywordsUsed = keywordsList
                )
                if (groundedWebOutcome != null) {
                    return@withContext groundedWebOutcome
                }
            }

            // Phase 3: Deep Scholarly Reasoning, Relevance Filtering & Structured Critique
            onStageUpdate(
                when (agentMode) {
                    ResearchAgentMode.FAST -> "مختصر و مدلل جواب مرتب کیا جا رہا ہے…"
                    ResearchAgentMode.COMPARATIVE -> "مذاہبِ فکر و اقوال کا تقابلی جدول تیار کیا جا رہا ہے…"
                    ResearchAgentMode.DEEP_TAHQIQ -> "لغوی، تفسیری اور اصولی استدلال سے تحقیقی جواب تیار کیا جا رہا ہے…"
                }
            )

            val primaryThinking = if (agentMode == ResearchAgentMode.FAST) ThinkingLevel.LOW else ThinkingLevel.MEDIUM
            val fallbackThinking = if (agentMode == ResearchAgentMode.FAST) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
            val synthPrimary = getCachedSynthesisModel(PRIMARY_MODEL, primaryThinking, agentMode)
            val synthFallback = getCachedSynthesisModel(FALLBACK_MODEL, fallbackThinking, agentMode)

            val synthesisPrompt = buildStructuredSynthesisPrompt(
                query = query,
                filters = filters,
                mode = agentMode,
                history = conversationHistory,
                passages = uniquePassages
            )
            val (structuredJson, synthModel) = runWithFallback(
                primary = synthPrimary,
                fallback = synthFallback,
                primaryTimeoutMs = if (agentMode == ResearchAgentMode.FAST) PRIMARY_TIMEOUT_MS else DEEP_PRIMARY_TIMEOUT_MS,
                fallbackTimeoutMs = if (agentMode == ResearchAgentMode.FAST) FALLBACK_TIMEOUT_MS else DEEP_FALLBACK_TIMEOUT_MS
            ) { model, usedName ->
                generateStreamOrUnaryText(model, synthesisPrompt) to usedName
            }
            lastUsedModel = synthModel

            val parsedOutcome = ScholarlyAgentParser.parseStructuredSynthesisJson(
                rawJson = structuredJson,
                candidatePassages = uniquePassages,
                invokedTools = distinctTools,
                webSearchQueries = emptyList(),
                groundingWebLinks = emptyList(),
                modelUsed = lastUsedModel,
                agentMode = agentMode,
                searchKeywordsUsed = keywordsList
            )

            // If every local hit was pruned as irrelevant on a valid scholarly query,
            // run Google Search grounding to attach real external sources & cross-check
            if (parsedOutcome.isFound &&
                parsedOutcome.claims.isEmpty() &&
                uniquePassages.isNotEmpty()
            ) {
                onStageUpdate("متعلقہ ویب مراجع کی تصدیق کی جا رہی ہے…")
                val webLinksOutcome = withTimeoutOrNull(18_000L) {
                    tryGoogleSearchGroundedSynthesis(
                        query = query,
                        filters = filters,
                        mode = agentMode,
                        conversationHistory = conversationHistory,
                        invokedTools = distinctTools,
                        searchKeywordsUsed = keywordsList
                    )
                }
                if (webLinksOutcome != null && webLinksOutcome.groundingWebLinks.isNotEmpty()) {
                    return@withContext webLinksOutcome.copy(
                        verdictBadgeUrdu = webLinksOutcome.verdictBadgeUrdu ?: parsedOutcome.verdictBadgeUrdu,
                        questionAnalysisUrdu = webLinksOutcome.questionAnalysisUrdu ?: parsedOutcome.questionAnalysisUrdu,
                        followUpQuestions = webLinksOutcome.followUpQuestions.ifEmpty { parsedOutcome.followUpQuestions }
                    )
                }
            }

            return@withContext parsedOutcome
        } catch (e: IOException) {
            Log.w(TAG, "Network unavailable during AI synthesis; falling back to verified local retrieval", e)
            return@withContext runDirectMcpFallback(query, filters, mcpToolExecutor, agentMode, "offline-verified")
        } catch (e: UnknownException) {
            Log.e(TAG, "Firebase AI UnknownException (${describeCauseChain(e)})", e)
            if (isRecoverableNetworkOrStreamFailure(e)) {
                return@withContext runDirectMcpFallback(query, filters, mcpToolExecutor, agentMode, "offline-verified")
            }
            throw e
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Firebase AI state error; falling back to direct verified retrieval safely", e)
            return@withContext runDirectMcpFallback(query, filters, mcpToolExecutor, agentMode, "direct-verified")
        }
    }

    private suspend fun tryGoogleSearchGroundedSynthesis(
        query: String,
        filters: SearchFilters,
        mode: ResearchAgentMode,
        conversationHistory: List<ConversationMemoryTurn>,
        invokedTools: List<String>,
        searchKeywordsUsed: List<String>
    ): AiSynthesisOutcome? {
        return try {
            val primaryThinking = if (mode == ResearchAgentMode.FAST) ThinkingLevel.LOW else ThinkingLevel.MEDIUM
            val fallbackThinking = if (mode == ResearchAgentMode.FAST) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
            val primaryModel = buildGoogleSearchModel(PRIMARY_MODEL, primaryThinking, mode)
            val fallbackModel = buildGoogleSearchModel(FALLBACK_MODEL, fallbackThinking, mode)

            val prompt = buildGoogleGroundingPrompt(query, filters, mode, conversationHistory)
            val result = runWithFallback(
                primary = primaryModel,
                fallback = fallbackModel,
                primaryTimeoutMs = 14_000L,
                fallbackTimeoutMs = 16_000L
            ) { model, usedName ->
                val textBuffer = StringBuilder()
                val webQueries = linkedSetOf<String>()
                val webLinks = linkedMapOf<String, GroundingWebLink>()

                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { delta -> if (delta.isNotEmpty()) textBuffer.append(delta) }
                    extractGroundingMetadata(chunk, webQueries, webLinks)
                }
                Triple(textBuffer.toString().trim(), webQueries.toList() to webLinks.values.toList(), usedName)
            }

            val rawText = result.first
            if (rawText == OUT_OF_SCOPE_MARKER || rawText.startsWith(OUT_OF_SCOPE_MARKER)) {
                return AiSynthesisOutcome(
                    isFound = false,
                    agentMode = mode,
                    claims = emptyList(),
                    invokedMcpTools = invokedTools,
                    modelUsed = result.third
                )
            }

            val (bodyWithoutTail, followUps) = ScholarlyAgentParser.extractOrBuildFollowUps(rawText, query)
            val cleanBody = ScholarlyAgentParser.ensureContextualHeadings(bodyWithoutTail)
            if (cleanBody.length < 40) return null

            val (webQueries, webLinks) = result.second
            val toolsWithGrounding = if (webLinks.isNotEmpty() || webQueries.isNotEmpty()) {
                (invokedTools + "google_search").distinct()
            } else {
                invokedTools
            }

            AiSynthesisOutcome(
                isFound = true,
                unifiedAnswerUrdu = cleanBody,
                questionAnalysisUrdu = "متعلقہ موضوع کی آن لائن مستند علمی مراجع سے تصدیق کر کے لغوی، اصولی اور تاریخی دلائل کا جائزہ لیا گیا۔",
                searchKeywordsUsed = (searchKeywordsUsed + webQueries).distinct().take(6),
                followUpQuestions = followUps,
                agentMode = mode,
                claims = emptyList(),
                invokedMcpTools = toolsWithGrounding,
                webSearchQueries = webQueries,
                groundingWebLinks = webLinks,
                modelUsed = result.third
            )
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Google Search grounding timed out; falling back to scholarly reasoning model", e)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Google Search grounding unavailable/skipped safely: ${e.message}")
            null
        }
    }

    private fun extractGroundingMetadata(
        response: GenerateContentResponse,
        webQueriesOut: MutableSet<String>,
        webLinksOut: MutableMap<String, GroundingWebLink>
    ) {
        response.candidates.forEach { candidate ->
            val meta = candidate.groundingMetadata ?: return@forEach
            meta.webSearchQueries.forEach { q ->
                if (q.isNotBlank()) webQueriesOut.add(q.trim())
            }
            meta.groundingChunks.forEach { chunk ->
                val web = chunk.web ?: return@forEach
                val uri = web.uri?.trim().orEmpty()
                if (uri.startsWith("http://") || uri.startsWith("https://")) {
                    val label = web.title?.trim()?.takeIf { it.isNotBlank() }
                        ?: web.domain?.trim()?.takeIf { it.isNotBlank() }
                        ?: "علمی ویب حوالہ"
                    webLinksOut.putIfAbsent(uri, GroundingWebLink(title = label, uri = uri))
                }
            }
        }
    }

    private suspend fun runDirectMcpFallback(
        query: String,
        filters: SearchFilters,
        mcpToolExecutor: McpToolExecutor,
        mode: ResearchAgentMode,
        modelLabel: String
    ): AiSynthesisOutcome = coroutineScope {
        val connectedJob = async { mcpToolExecutor.executeToolCall("search_connected_libraries", mapOf("query" to query), filters) }
        val alJamiJob = async { mcpToolExecutor.executeToolCall("search_aljami", mapOf("query" to query), filters) }
        val invoked = listOf("search_connected_libraries", "search_aljami")
        val collected = connectedJob.await().retrievedPassages + alJamiJob.await().retrievedPassages

        val unique = collected
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<LibraryPassage> { it.relevanceScore }
                    .thenBy { com.example.data.connectors.VectorSearchRetriever.sourcePriorityRank(it.source) }
            )
        if (unique.isEmpty()) {
            return@coroutineScope AiSynthesisOutcome(
                isFound = false,
                agentMode = mode,
                claims = emptyList(),
                invokedMcpTools = invoked,
                modelUsed = modelLabel
            )
        }
        val directClaims = unique.take(6).mapIndexed { index, p ->
            val num = index + 1
            CitationClaim(
                citationNumber = num,
                urduParagraph = "**${p.bookTitle}** (${p.author}، ${p.volumeAndPage}): ${p.urduTranslation} [$num]",
                passage = p
            )
        }
        AiSynthesisOutcome(
            isFound = true,
            unifiedAnswerUrdu = ScholarlyAgentParser.composeDirectOfflineSummary(query, directClaims),
            agentMode = mode,
            claims = directClaims,
            invokedMcpTools = invoked,
            modelUsed = modelLabel
        )
    }

    override suspend fun synthesizeTtsPcm(scriptText: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!FirebaseSafetyHelper.isFirebaseAvailable(context)) {
                    throw IllegalStateException("اس بلڈ میں Firebase AI TTS فعال نہیں ہے")
                }
                val cleanScript = scriptText.trim().take(3000)
                if (cleanScript.isEmpty()) {
                    throw IllegalArgumentException("آڈیو اسکرپٹ خالی ہے")
                }

                val prompt = "Read the following scholarly Urdu and Arabic research summary clearly, respectfully, and at a steady educational pace:\n\n$cleanScript"
                val response = runWithFallback(primaryTtsModel, fallbackTtsModel) { model, _ ->
                    model.generateContent(prompt)
                }

                val inlineBytes = response.candidates
                    .firstOrNull()
                    ?.content
                    ?.parts
                    ?.filterIsInstance<InlineDataPart>()
                    ?.firstOrNull()
                    ?.inlineData

                if (inlineBytes != null && inlineBytes.isNotEmpty()) {
                    inlineBytes
                } else {
                    throw IOException("Firebase AI TTS نے کوئی آڈیو ڈیٹا واپس نہیں کیا")
                }
            }
        }

    private fun jsonArgsToStringMap(args: Map<String, JsonElement>): Map<String, String> =
        buildMap {
            args.forEach { (key, value) ->
                val str = when (value) {
                    is JsonPrimitive -> value.contentOrNull
                    is JsonArray -> value.joinToString(" ") { it.jsonPrimitive.contentOrNull.orEmpty() }
                    else -> value.toString()
                }
                if (!str.isNullOrBlank()) {
                    put(key, str)
                }
            }
        }

    private fun StringBuilder.appendConversationContext(history: List<ConversationMemoryTurn>) {
        if (history.isEmpty()) return
        appendLine("سابقہ گفتگو کا تناظر (صرف حالیہ 3 مراحل):")
        history.takeLast(3).forEachIndexed { idx, turn ->
            appendLine("${idx + 1}. صارف: ${turn.userQuery}")
            appendLine("   خلاصہ جواب: ${turn.assistantSummary.take(420)}")
        }
        appendLine()
    }

    private fun buildToolExplorationPrompt(
        query: String,
        filters: SearchFilters,
        history: List<ConversationMemoryTurn>,
        mode: ResearchAgentMode
    ): String = buildString {
        appendConversationContext(history)
        appendLine("موجودہ سوال: $query")
        appendLine("تحقیق کا موڈ: ${mode.labelUrdu}")
        if (filters.activeFilterCount > 0) {
            appendLine("منتخب فلٹرز:")
            if (filters.selectedSources.isNotEmpty()) {
                appendLine("- ذرائع: ${filters.selectedSources.joinToString("، ") { it.id }}")
            }
            filters.selectedCategory?.let { appendLine("- شعبہ: ${it.id}") }
            filters.selectedAuthor?.let { appendLine("- مصنف: $it") }
        }
        appendLine("مطلوبہ اقدام: سوال کے اصل موضوع، اصطلاحات اور دعوے کو سمجھ کر پہلے `search_connected_libraries` (مکتبہ شاملہ و التراث) اور پھر `search_aljami` کو مرکوز عربی/اردو کلیدی الفاظ کے ساتھ کال کریں۔ اگر پہلی تلاش سے غیر متعلقہ نتائج آئیں تو مترادف عربی اصطلاحات سے دوبارہ تلاش کریں۔")
    }

    private fun buildGoogleGroundingPrompt(
        query: String,
        filters: SearchFilters,
        mode: ResearchAgentMode,
        history: List<ConversationMemoryTurn>
    ): String = buildString {
        appendConversationContext(history)
        appendLine("تحقیقی سوال: $query")
        appendLine("تحقیقی انداز: ${mode.labelUrdu} (${mode.subtitleUrdu})")
        if (filters.selectedCategory != null) {
            appendLine("ترجیحی علمی شعبہ: ${filters.selectedCategory.urduName}")
        }
        if (!filters.selectedAuthor.isNullOrBlank()) {
            appendLine("ترجیحی مصنف: ${filters.selectedAuthor}")
        }
        appendLine("براہِ کرم سوال کا مدعا اور علمی پس منظر سمجھ کر Google Search سے مستند اسلامی دلائل کی تصدیق کریں اور واضح Markdown اردو ہیڈنگز، حسبِ ضرورت تقابلی جدول، مدلل نتیجے اور آخر میں 3 مزید تحقیقی سوالات کے ساتھ جواب دیں۔")
    }

    private fun buildStructuredSynthesisPrompt(
        query: String,
        filters: SearchFilters,
        mode: ResearchAgentMode,
        history: List<ConversationMemoryTurn>,
        passages: List<LibraryPassage>
    ): String = buildString {
        appendConversationContext(history)
        appendLine("موجودہ سوال: $query")
        appendLine("منتخب تحقیقی موڈ: ${mode.labelUrdu}")
        if (filters.activeFilterCount > 0) {
            appendLine("فلٹرز: شعبہ=${filters.selectedCategory?.urduName ?: "عمومی"}، مصنف=${filters.selectedAuthor ?: "تمام"}")
        }
        appendLine()
        if (passages.isEmpty()) {
            appendLine("متصل کتب خانوں سے کوئی براہِ راست اقتباس دستیاب نہیں ہوا (`candidate_passages = []`)۔")
            appendLine("ہدایت: اگر یہ سوال اسلامی، تفسیری، حدیثی، فقہی، اصولی، عقائدی، تاریخی یا عربی لغت سے متعلق ہے تو `selected_reference_ids = []` رکھتے ہوئے اپنے گہرے علمی استدلال، لغوی/شرعی تحلیل، اقوال کے موازنے اور درست/غلط کی وضاحت کے ساتھ جامع اور خوبصورت اردو جواب تحریر کریں۔ کوئی فرضی صفحہ نمبر یا فرضی لنک شامل نہ کریں۔")
        } else {
            appendLine("کتب خانوں سے ملنے والے ممکنہ اقتباسات (`candidate_passages`):")
            passages.forEach { p ->
                appendLine("---")
                appendLine("reference_id: ${p.id}")
                appendLine("source: ${p.source.urduName}")
                appendLine("book_title: ${p.bookTitle}")
                appendLine("author: ${p.author}")
                appendLine("volume_and_page: ${p.volumeAndPage}")
                appendLine("arabic_snippet: ${p.arabicSnippet.take(450)}")
                appendLine("urdu_translation: ${p.urduTranslation.take(350)}")
            }
            appendLine("---")
            appendLine("انتہائی اہم تنقیدی فلٹرنگ ہدایت:")
            appendLine("1. ہر `candidate_passage` کو بغور جانچیں۔ صرف وہی `reference_id` منتخب کریں جو واقعی سوال کا جواب دیتا ہو۔ اگر کوئی حوالہ صرف عام لفظ (مثلاً 'ابو' یا 'وجوب') کی وجہ سے آ گیا ہو تو اسے ہرگز `selected_reference_ids` میں شامل نہ کریں۔")
            appendLine("2. اگر تمام اقتباسات غیر متعلقہ لگیں تو `selected_reference_ids` کو خالی `[]` چھوڑ دیں اور سوال کا خالص علمی، استدلالی و تحقیقی جواب دیں۔")
            appendLine("3. `unified_answer_urdu` میں `[n]` حوالہ صرف اسی صورت لکھیں جب وہ حوالہ `selected_reference_ids` میں موجود ہو۔")
        }
    }
}
