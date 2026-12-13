package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.mcp.McpToolExecutor
import com.example.data.model.CitationClaim
import com.example.data.model.LibraryPassage
import com.example.data.model.SearchFilters
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionCallingConfig
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.InlineDataPart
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
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class AiSynthesisOutcome(
    val isFound: Boolean,
    val unifiedAnswerUrdu: String? = null,
    val claims: List<CitationClaim>,
    val invokedMcpTools: List<String>,
    val modelUsed: String
)

interface AiRepository {
    suspend fun synthesizeWithMcpTools(
        query: String,
        filters: SearchFilters,
        mcpToolExecutor: McpToolExecutor
    ): AiSynthesisOutcome

    suspend fun synthesizeTtsPcm(scriptText: String): Result<ByteArray>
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
        private const val PRIMARY_TIMEOUT_MS = 20_000L
        private const val FALLBACK_TIMEOUT_MS = 25_000L
        private const val MAX_TOOL_ROUNDS = 4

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

    private val systemInstructionText = """
        آپ "الباحث" نامی ایک مستند، محققانہ اور حوالہ لاک (Citation-Locked) اسلامی علمی ریسرچ اسسٹنٹ ہیں۔
        آپ کا تمام انحصار صرف متصل کتب خانوں (`search_aljami`, `search_connected_libraries`, `get_aljami_reference` — بشمول الجامع الکبیر، مکتبہ شاملہ، التراث، مکتبہ عقائد و علمِ کلامِ اہلِ سنت، اور صارف کی شامل کردہ PDF/کتب) سے ملنے والے نصوص پر ہے:
        1. ہر سوال کا جواب دینے سے پہلے لازماً کتب خانوں کی سرچ کال کریں اور ضرورت کے مطابق `get_aljami_reference` سے مکمل عبارت حاصل کریں۔
        2. اہلِ سنت والجماعت کی معتبر کتبِ عقائد و علمِ کلام، صحاحِ ستہ، شروحِ حدیث، تفاسیر، فقہ اور التراث کو بنیادی مرجع بنائیں۔
        3. صرف وہی معلومات بیان کریں جو کتب خانوں کے جواب میں موجود ہوں۔ اپنے ذہن سے کوئی کتاب، جلد، صفحہ نمبر، عربی عبارت یا فرضی ویب لنک ہرگز شامل نہ کریں۔
        4. اگر کوئی مماثل حوالہ نہ ملے (`total_matches: 0`) تو جواب میں `found: false` رکھیں۔
        5. `unifiedAnswerUrdu` کو کبھی بھی ایک لمبے یا جڑے ہوئے پیراگراف میں نہ لکھیں، بلکہ لازماً درج ذیل واضح Markdown ساخت میں لکھیں:
           - `## علمی و تحقیقی خلاصہ` (2 تا 3 سطروں میں جامع مقدمہ)
           - `### اہم علمی نکات و دلائل` (مختصر بلٹ پوائنٹس `- **نکتہ:** تفصیل (حوالہ [1])`)
           - `### اصطلاحی و فقہی فرق کی وضاحت` (اہم اصطلاحات یا مکاتبِ فکر/فقہی آراء کا واضح فرق الگ پیراگراف یا بلٹس میں)
           - `### مستند کتب کے حوالے اور لنکس` (ہر قول/کتاب کا نام، مصنف، جلد، صفحہ نمبر اور ٹول سے ملا براہِ راست لنک)
        6. آخری جواب خالص JSON فارمیٹ میں (بغیر کسی اضافی تمہید یا فالتو متن کے) اس ڈھانچے پر دیں:
        {
          "found": true,
          "unifiedAnswerUrdu": "## علمی و تحقیقی خلاصہ\n...\n\n### اہم علمی نکات و دلائل\n- ...\n\n### اصطلاحی و فقہی فرق کی وضاحت\n...\n\n### مستند کتب کے حوالے اور لنکس\n- ...",
          "claims": [
            {
              "reference_id": "ٹول سے ملنے والا reference_id",
              "urduParagraph": "حوالہ کا علمی خلاصہ و وضاحت [1]",
              "bookTitle": "کتاب کا صحیح نام",
              "author": "مصنف کا نام",
              "volumeAndPage": "جلد و صفحہ نمبر",
              "arabicSnippet": "اصل عربی عبارت مع حرکات",
              "urduTranslation": "اردو ترجمہ",
              "sourceId": "al_jami | shamela | turath | aqidah_kalam | user_books | archives",
              "categoryId": "aqidah | tafsir | hadith | fiqh | tarikh | lughat",
              "schoolOfThought": "مکتبِ فکر"
            }
          ]
        }
    """.trimIndent()

    private val mcpTool: Tool by lazy {
        Tool.functionDeclarations(
            listOf(
                FunctionDeclaration(
                    name = "search_aljami",
                    description = "Search books, chapters, and exact Arabic/Urdu text snippets inside Al-Jami' (الجامع الکبیر / aljam3.com), the primary default Islamic library MCP source.",
                    parameters = mapOf(
                        "query" to Schema.string(description = "Search query in Urdu or Arabic"),
                        "category" to Schema.string(description = "Optional category: tafsir, hadith, fiqh, tarikh, lughat"),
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
                    description = "Query additional connected MCP library servers simultaneously (Shamela / shamela.ws, Hadith, Tafsir, and custom user MCP servers).",
                    parameters = mapOf(
                        "query" to Schema.string(description = "Search query in Urdu or Arabic"),
                        "library_filter" to Schema.string(description = "Optional library filter such as shamela or archives")
                    ),
                    optionalParameters = listOf("library_filter")
                )
            )
        )
    }

    private fun buildTextModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        forceToolCall: Boolean
    ): GenerativeModel {
        val toolConfig = ToolConfig(
            functionCallingConfig = if (forceToolCall) {
                FunctionCallingConfig.any(
                    allowedFunctionNames = listOf(
                        "search_aljami",
                        "get_aljami_reference",
                        "search_connected_libraries"
                    )
                )
            } else {
                FunctionCallingConfig.auto()
            }
        )
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 8192
                this.thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            },
            tools = listOf(mcpTool),
            toolConfig = toolConfig,
            systemInstruction = content { text(systemInstructionText) }
        )
    }

    // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL throws HTTP 400).
    private val primaryForcedToolModel: GenerativeModel by lazy {
        buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, forceToolCall = true)
    }

    private val fallbackForcedToolModel: GenerativeModel by lazy {
        buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, forceToolCall = true)
    }

    private val primaryAutoModel: GenerativeModel by lazy {
        buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, forceToolCall = false)
    }

    private val fallbackAutoModel: GenerativeModel by lazy {
        buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, forceToolCall = false)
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

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is IOException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primary, PRIMARY_MODEL)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Firebase AI model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary Firebase AI model hit transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallback, FALLBACK_MODEL)
        }
    }

    override suspend fun synthesizeWithMcpTools(
        query: String,
        filters: SearchFilters,
        mcpToolExecutor: McpToolExecutor
    ): AiSynthesisOutcome = withContext(Dispatchers.IO) {
        if (!FirebaseSafetyHelper.isFirebaseAvailable(context)) {
            Log.w(TAG, "FirebaseApp unavailable; executing direct verified MCP retrieval without LLM synthesis")
            return@withContext runDirectMcpFallback(query, filters, mcpToolExecutor, modelLabel = "mcp-direct-verified")
        }

        val history = mutableListOf(
            content("user") {
                text(buildUserResearchPrompt(query, filters))
            }
        )

        val invokedTools = mutableListOf<String>()
        val collectedPassages = mutableListOf<LibraryPassage>()
        var lastUsedModel = PRIMARY_MODEL
        var finalRawText = ""

        try {
            for (round in 0 until MAX_TOOL_ROUNDS) {
                val (primary, fallback) = if (round == 0) {
                    primaryForcedToolModel to fallbackForcedToolModel
                } else {
                    primaryAutoModel to fallbackAutoModel
                }

                val roundResult = runWithFallback(primary, fallback) { model, usedName ->
                    val textBuffer = StringBuilder()
                    val functionCalls = mutableListOf<FunctionCallPart>()

                    model.generateContentStream(history.toList()).collect { chunk ->
                        chunk.text?.let { delta ->
                            if (delta.isNotEmpty()) textBuffer.append(delta)
                        }
                        if (chunk.functionCalls.isNotEmpty()) {
                            functionCalls.addAll(chunk.functionCalls)
                        }
                    }
                    Triple(textBuffer.toString().trim(), functionCalls.toList(), usedName)
                }

                lastUsedModel = roundResult.third
                val functionCalls = roundResult.second

                if (functionCalls.isEmpty()) {
                    finalRawText = roundResult.first
                    break
                }

                history.add(
                    content("model") {
                        functionCalls.forEach { part(it) }
                    }
                )

                val responseParts = mutableListOf<FunctionResponsePart>()
                for (fc in functionCalls) {
                    invokedTools.add(fc.name)
                    val argsMap = jsonArgsToStringMap(fc.args)
                    val outcome = mcpToolExecutor.executeToolCall(
                        toolName = fc.name,
                        arguments = argsMap,
                        filters = filters
                    )
                    collectedPassages.addAll(outcome.retrievedPassages)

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
            }
        } catch (e: IOException) {
            Log.w(TAG, "Network unavailable during AI synthesis; falling back to verified local library retrieval", e)
            return@withContext runDirectMcpFallback(query, filters, mcpToolExecutor, modelLabel = "offline-verified")
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Firebase AI state error; falling back to direct verified retrieval safely", e)
            return@withContext runDirectMcpFallback(query, filters, mcpToolExecutor, modelLabel = "direct-verified")
        }

        // Strict Citation Lock: Refuse to answer if MCP tools returned zero grounded matches
        val uniquePassages = collectedPassages.distinctBy { it.id }
        if (uniquePassages.isEmpty()) {
            return@withContext AiSynthesisOutcome(
                isFound = false,
                claims = emptyList(),
                invokedMcpTools = invokedTools.distinct(),
                modelUsed = lastUsedModel
            )
        }

        parseMcpGroundedAnswer(
            rawText = finalRawText,
            mcpPassages = uniquePassages,
            invokedTools = invokedTools.distinct(),
            modelUsed = lastUsedModel
        )
    }

    private suspend fun runDirectMcpFallback(
        query: String,
        filters: SearchFilters,
        mcpToolExecutor: McpToolExecutor,
        modelLabel: String
    ): AiSynthesisOutcome {
        val invoked = mutableListOf<String>()
        val collected = mutableListOf<LibraryPassage>()

        val alJami = mcpToolExecutor.executeToolCall("search_aljami", mapOf("query" to query), filters)
        invoked.add("search_aljami")
        collected.addAll(alJami.retrievedPassages)

        val connected = mcpToolExecutor.executeToolCall("search_connected_libraries", mapOf("query" to query), filters)
        invoked.add("search_connected_libraries")
        collected.addAll(connected.retrievedPassages)

        val unique = collected.distinctBy { it.id }
        if (unique.isEmpty()) {
            return AiSynthesisOutcome(
                isFound = false,
                claims = emptyList(),
                invokedMcpTools = invoked,
                modelUsed = modelLabel
            )
        }
        return parseMcpGroundedAnswer(
            rawText = "",
            mcpPassages = unique,
            invokedTools = invoked,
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

    private fun buildUserResearchPrompt(query: String, filters: SearchFilters): String {
        val sb = StringBuilder()
        sb.appendLine("تحقیقی سوال: $query")
        if (filters.activeFilterCount > 0) {
            sb.appendLine("فلٹرز:")
            if (filters.selectedSources.isNotEmpty()) {
                sb.appendLine("- لائبریری ذرائع: ${filters.selectedSources.joinToString("، ") { it.id }}")
            }
            filters.selectedCategory?.let { sb.appendLine("- شعبہ: ${it.id}") }
            filters.selectedAuthor?.let { sb.appendLine("- مصنف: $it") }
        }
        sb.appendLine("ہدایات:")
        sb.appendLine("- پہلے `search_aljami` اور `search_connected_libraries` (اور ضرورت کے مطابق `get_aljami_reference`) کال کر کے مستند حوالہ جات حاصل کریں۔")
        sb.appendLine("- اہلِ سنت والجماعت کی معتبر کتبِ تفسیر، حدیث، شروح، عقائد اور فقہی مراجع کو ترجیح دیتے ہوئے مفصل، تحقیقی اور تدقیقی جواب JSON فارمیٹ میں پیش کریں۔")
        sb.appendLine("- ہر جواب میں واضح `##` اور `###` ہیڈنگز، مختصر بلٹ پوائنٹس، اصطلاحی و فقہی فرق کی وضاحت، اور آخر میں الگ `### مستند کتب کے حوالے اور لنکس` سیکشن ضرور رکھیں تاکہ ہر نئی بات کا آغاز اور حوالہ بالکل واضح ہو۔")
        return sb.toString()
    }

    private fun parseMcpGroundedAnswer(
        rawText: String,
        mcpPassages: List<LibraryPassage>,
        invokedTools: List<String>,
        modelUsed: String
    ): AiSynthesisOutcome {
        val jsonObj = extractJsonObject(rawText)
        if (jsonObj != null) {
            val found = jsonObj.optBoolean("found", false)
            val claimsArray = jsonObj.optJSONArray("claims") ?: JSONArray()
            val unifiedAnswer = jsonObj.optString("unifiedAnswerUrdu").trim().takeIf { it.isNotBlank() }
            if (!found || claimsArray.length() == 0) {
                return AiSynthesisOutcome(
                    isFound = false,
                    unifiedAnswerUrdu = null,
                    claims = emptyList(),
                    invokedMcpTools = invokedTools,
                    modelUsed = modelUsed
                )
            }

            val parsedClaims = mutableListOf<CitationClaim>()
            for (i in 0 until claimsArray.length()) {
                val obj = claimsArray.optJSONObject(i) ?: continue
                val refId = obj.optString("reference_id").trim()
                val bookTitle = obj.optString("bookTitle").trim()
                val urduParagraph = obj.optString("urduParagraph").trim()
                if (urduParagraph.isBlank()) continue

                val matchedPassage = mcpPassages.firstOrNull { it.id == refId }
                    ?: mcpPassages.firstOrNull {
                        bookTitle.isNotBlank() &&
                            (it.bookTitle == bookTitle || it.bookTitle.contains(bookTitle))
                    }
                    ?: mcpPassages.getOrNull(i)

                if (matchedPassage == null) continue

                val num = parsedClaims.size + 1
                val labeledParagraph = if (urduParagraph.contains("[$num]")) {
                    urduParagraph
                } else {
                    "$urduParagraph [$num]"
                }
                parsedClaims.add(
                    CitationClaim(
                        citationNumber = num,
                        urduParagraph = labeledParagraph,
                        passage = matchedPassage
                    )
                )
            }

            if (parsedClaims.isNotEmpty()) {
                val composedAnswer = ensureStructuredAnswerFormatting(unifiedAnswer, parsedClaims)
                return AiSynthesisOutcome(
                    isFound = true,
                    unifiedAnswerUrdu = composedAnswer,
                    claims = parsedClaims,
                    invokedMcpTools = invokedTools,
                    modelUsed = modelUsed
                )
            }
        }

        // Strict fallback: synthesize a clean, structured Urdu scholarly article directly from verified passages
        val directClaims = mcpPassages.take(6).mapIndexed { index, p ->
            val num = index + 1
            val summary = buildString {
                append("**${p.bookTitle}** (${p.author}، ${p.volumeAndPage}): ")
                append("${p.urduTranslation} [$num]")
            }
            CitationClaim(
                citationNumber = num,
                urduParagraph = summary,
                passage = p
            )
        }

        return AiSynthesisOutcome(
            isFound = directClaims.isNotEmpty(),
            unifiedAnswerUrdu = if (directClaims.isNotEmpty()) buildUnifiedProseFromClaims(directClaims) else null,
            claims = directClaims,
            invokedMcpTools = invokedTools,
            modelUsed = modelUsed
        )
    }

    private fun ensureStructuredAnswerFormatting(
        rawUnified: String?,
        claims: List<CitationClaim>
    ): String {
        val candidate = rawUnified?.trim().orEmpty()
        if (candidate.isBlank()) {
            return buildUnifiedProseFromClaims(claims)
        }

        val hasHeadings = candidate.contains("## ") || candidate.contains("### ")
        val hasRefSection = candidate.contains("حوالے") && candidate.contains("### ")

        return if (hasHeadings && hasRefSection) {
            candidate
        } else if (hasHeadings) {
            buildString {
                appendLine(candidate)
                appendLine()
                appendStructuredReferencesSection(claims)
            }.trim()
        } else {
            // Convert unstructured single-block prose into clear ## and ### headings + bullets + references
            buildString {
                appendLine("## علمی و تحقیقی خلاصہ")
                appendLine(candidate)
                appendLine()
                appendLine("### اہم علمی نکات و دلائل")
                claims.forEach { c ->
                    val p = c.passage
                    appendLine("- **${p.bookTitle}** (${p.volumeAndPage}): ${c.urduParagraph}")
                }
                appendLine()
                appendDistinctionSection(claims)
                appendLine()
                appendStructuredReferencesSection(claims)
            }.trim()
        }
    }

    private fun buildUnifiedProseFromClaims(claims: List<CitationClaim>): String = buildString {
        appendLine("## علمی و تحقیقی خلاصہ")
        appendLine("متصل مستند کتب خانوں (الجامع الکبیر، مکتبہ شاملہ، التراث اور کتبِ عقائد و علمِ کلامِ اہلِ سنت) سے حاصل شدہ ${claims.size} تصدیق شدہ مراجع کی روشنی میں درج ذیل منظم تحقیقی نکات پیش کیے جاتے ہیں:")
        appendLine()
        appendLine("### اہم علمی نکات و دلائل")
        claims.forEach { claim ->
            val p = claim.passage
            appendLine("- **${p.bookTitle}** — ${p.author} (${p.volumeAndPage}): ${p.urduTranslation} [${claim.citationNumber}]")
        }
        appendLine()
        appendDistinctionSection(claims)
        appendLine()
        appendStructuredReferencesSection(claims)
    }.trim()

    private fun StringBuilder.appendDistinctionSection(claims: List<CitationClaim>) {
        appendLine("### اصطلاحی و فقہی فرق کی وضاحت")
        val bySchool = claims.groupBy { it.passage.schoolOfThought }
        if (bySchool.size > 1) {
            bySchool.forEach { (school, list) ->
                val refs = list.joinToString("، ") { "[${it.citationNumber}] ${it.passage.bookTitle}" }
                appendLine("- **$school:** اس منہج/علمی شعبے کے مراجع ($refs) میں اس مسئلے کے اصولی و شرعی پہلوؤں کی صراحت موجود ہے۔")
            }
        } else {
            val first = claims.firstOrNull()?.passage
            if (first != null) {
                appendLine("- **منہج و استدلال (${first.schoolOfThought}):** پیش کردہ حوالہ جات لغوی، نصّی اور شرعی ضوابط کی روشنی میں بنیادی حکم اور اس کی شرائط کو واضح کرتے ہیں۔")
            }
        }
    }

    private fun StringBuilder.appendStructuredReferencesSection(claims: List<CitationClaim>) {
        appendLine("### مستند کتب کے حوالے اور لنکس")
        claims.forEach { claim ->
            val p = claim.passage
            val directUrl = BookLinkSanitizer.buildDirectBookQueryUrl(p.source, p.bookTitle, p.sourceUrl)
            appendLine("${claim.citationNumber}. **${p.bookTitle}** — مصنف: ${p.author} (${p.volumeAndPage}) — [${p.source.urduName} میں صفحہ کھولیں]($directUrl)")
        }
    }

    private fun extractJsonObject(raw: String): JSONObject? {
        val cleaned = raw
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return runCatching { JSONObject(cleaned.substring(start, end + 1)) }.getOrNull()
    }
}
