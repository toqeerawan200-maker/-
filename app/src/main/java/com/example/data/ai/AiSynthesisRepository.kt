package com.example.data.ai

import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.mcp.McpToolExecutor
import com.example.data.model.BookCategory
import com.example.data.model.CitationClaim
import com.example.data.model.LibraryPassage
import com.example.data.model.LibrarySource
import com.example.data.model.SearchFilters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AiSynthesisOutcome(
    val isFound: Boolean,
    val claims: List<CitationClaim>,
    val invokedMcpTools: List<String>,
    val modelUsed: String
)

interface AiRepository {
    fun hasConfiguredApiKey(): Boolean

    suspend fun synthesizeWithMcpTools(
        query: String,
        filters: SearchFilters,
        mcpToolExecutor: McpToolExecutor
    ): AiSynthesisOutcome

    suspend fun synthesizeTtsPcm(scriptText: String): Result<ByteArray>
}

class GeminiDirectAiRepository : AiRepository {
    companion object {
        private const val TAG = "GeminiDirectAiRepo"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val TTS_PRIMARY_MODEL = "gemini-3.8-flash-tts"
        private const val TTS_FALLBACK_MODEL = "gemini-3.8-flash-lite-tts"
        private const val PRIMARY_TIMEOUT_MS = 28_000L
        private const val FALLBACK_TIMEOUT_MS = 32_000L
        private const val MAX_TOOL_ROUNDS = 4
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    override fun hasConfiguredApiKey(): Boolean {
        val key = BuildConfig.GEMINI_API_KEY.trim()
        return key.isNotEmpty() && key != "MY_GEMINI_API_KEY"
    }

    private fun requireApiKey(): String {
        val key = BuildConfig.GEMINI_API_KEY.trim()
        if (key.isEmpty() || key == "MY_GEMINI_API_KEY") {
            throw IllegalStateException(
                "براہِ کرم AI Studio کے Secrets پینل میں GEMINI_API_KEY شامل کریں تاکہ لائیو Gemini API اور MCP ٹولز کام کر سکیں۔"
            )
        }
        return key
    }

    override suspend fun synthesizeWithMcpTools(
        query: String,
        filters: SearchFilters,
        mcpToolExecutor: McpToolExecutor
    ): AiSynthesisOutcome = withContext(Dispatchers.IO) {
        val apiKey = requireApiKey()

        val conversationContents = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "user")
                    put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put("text", buildUserResearchPrompt(query, filters))
                        )
                    )
                }
            )
        }

        val invokedTools = mutableListOf<String>()
        val collectedPassages = mutableListOf<LibraryPassage>()
        var lastUsedModel = PRIMARY_MODEL
        var finalRawText = ""

        for (round in 0 until MAX_TOOL_ROUNDS) {
            val toolMode = if (round == 0) "ANY" else "AUTO"
            val (responseJson, modelUsed) = callWithFailover(
                apiKey = apiKey,
                contents = conversationContents,
                toolMode = toolMode
            )
            lastUsedModel = modelUsed

            val candidate = responseJson.optJSONArray("candidates")?.optJSONObject(0)
            val contentObj = candidate?.optJSONObject("content")
            val parts = contentObj?.optJSONArray("parts") ?: JSONArray()

            val functionCalls = mutableListOf<JSONObject>()
            val textBuilder = StringBuilder()

            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.has("functionCall")) {
                    functionCalls.add(part.getJSONObject("functionCall"))
                }
                val text = part.optString("text")
                if (text.isNotBlank()) {
                    textBuilder.append(text)
                }
            }

            if (functionCalls.isEmpty()) {
                finalRawText = textBuilder.toString().trim()
                break
            }

            // Record model's tool-call turn
            conversationContents.put(
                JSONObject().apply {
                    put("role", "model")
                    put("parts", parts)
                }
            )

            // Execute every MCP tool requested by Gemini and feed outputs back
            val responseParts = JSONArray()
            for (fc in functionCalls) {
                val toolName = fc.optString("name")
                val args = fc.optJSONObject("args") ?: JSONObject()
                invokedTools.add(toolName)

                val outcome = mcpToolExecutor.executeToolCall(
                    toolName = toolName,
                    arguments = args,
                    filters = filters
                )
                collectedPassages.addAll(outcome.retrievedPassages)

                responseParts.put(
                    JSONObject().apply {
                        put(
                            "functionResponse",
                            JSONObject().apply {
                                put("name", toolName)
                                put(
                                    "response",
                                    JSONObject().put("result", outcome.toolResult.payloadJson)
                                )
                            }
                        )
                    }
                )
            }

            conversationContents.put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", responseParts)
                }
            )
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

    override suspend fun synthesizeTtsPcm(scriptText: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val apiKey = requireApiKey()
                val cleanScript = scriptText.trim().take(3000)
                if (cleanScript.isEmpty()) {
                    throw IllegalArgumentException("آڈیو اسکرپٹ خالی ہے")
                }

                try {
                    withTimeout(PRIMARY_TIMEOUT_MS) {
                        callGenerateTts(apiKey, TTS_PRIMARY_MODEL, cleanScript)
                    }
                } catch (e: Exception) {
                    if (!isTransientFailure(e)) throw e
                    Log.w(TAG, "Primary TTS model failed transiently, failing over", e)
                    withTimeout(FALLBACK_TIMEOUT_MS) {
                        callGenerateTts(apiKey, TTS_FALLBACK_MODEL, cleanScript)
                    }
                }
            }
        }

    private suspend fun callWithFailover(
        apiKey: String,
        contents: JSONArray,
        toolMode: String
    ): Pair<JSONObject, String> {
        return try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                callGeminiWithTools(
                    apiKey = apiKey,
                    model = PRIMARY_MODEL,
                    thinkingLevel = "LOW",
                    contents = contents,
                    toolMode = toolMode
                ) to PRIMARY_MODEL
            }
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model failed transiently, failing over to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                callGeminiWithTools(
                    apiKey = apiKey,
                    model = FALLBACK_MODEL,
                    thinkingLevel = "MINIMAL",
                    contents = contents,
                    toolMode = toolMode
                ) to FALLBACK_MODEL
            }
        }
    }

    private fun callGeminiWithTools(
        apiKey: String,
        model: String,
        thinkingLevel: String,
        contents: JSONArray,
        toolMode: String
    ): JSONObject {
        val systemText = """
            آپ "الباحث" نامی ایک انتہائی محتاط، حوالہ لاک (Citation-Locked) اسلامی و علمی ریسرچ اسسٹنٹ ہیں۔
            آپ کا تمام انحصار صرف MCP (Model Context Protocol) ٹولز کے ذریعے ملنے والے نصوص پر ہے:
            1. ہر سوال کا جواب دینے سے پہلے لازماً `search_aljami` (الجامع الکبیر — بنیادی ڈیفالٹ ماخذ) اور ضرورت کے مطابق `search_connected_libraries` اور `get_aljami_reference` ٹولز کال کریں۔
            2. صرف وہی معلومات بیان کریں جو MCP ٹولز کے جواب میں موجود ہوں۔ اپنے ذہن یا عمومی یادداشت سے کوئی کتاب، جلد، صفحہ نمبر یا عربی عبارت ہرگز شامل نہ کریں۔
            3. اگر MCP ٹولز سے کوئی مماثل حوالہ نہ ملے (`total_matches: 0`) تو جواب میں `found: false` رکھیں۔
            4. آخری جواب خالص JSON فارمیٹ میں (بغیر markdown یا تمہید کے) اس ڈھانچے پر دیں:
            {
              "found": true,
              "claims": [
                {
                  "reference_id": "MCP ٹول سے ملنے والا reference_id",
                  "urduParagraph": "مستند اردو علمی خلاصہ [1]",
                  "bookTitle": "کتاب کا صحیح نام",
                  "author": "مصنف کا نام",
                  "volumeAndPage": "جلد و صفحہ نمبر",
                  "arabicSnippet": "اصل عربی عبارت مع حرکات",
                  "urduTranslation": "اردو ترجمہ",
                  "sourceId": "al_jami | shamela | archives",
                  "categoryId": "tafsir | hadith | fiqh | tarikh | lughat",
                  "schoolOfThought": "مکتبِ فکر"
                }
              ]
            }
        """.trimIndent()

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            )
            put("contents", contents)
            put("tools", buildMcpFunctionDeclarations())
            put(
                "toolConfig",
                JSONObject().put(
                    "functionCallingConfig",
                    JSONObject().put("mode", toolMode)
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.15)
                    put("maxOutputTokens", 4096)
                    put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))
                }
            )
        }

        val request = Request.Builder()
            .url("$BASE_URL/$model:generateContent?key=$apiKey")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyString = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw GeminiHttpException(response.code, extractApiError(bodyString, response.code))
            }
            return JSONObject(bodyString)
        }
    }

    private fun buildMcpFunctionDeclarations(): JSONArray {
        val searchAlJami = JSONObject().apply {
            put("name", "search_aljami")
            put(
                "description",
                "Search books, chapters, and exact Arabic/Urdu text snippets inside Al-Jami' (الجامع الکبیر), the primary default Islamic library MCP source."
            )
            put(
                "parameters",
                JSONObject().apply {
                    put("type", "OBJECT")
                    put(
                        "properties",
                        JSONObject().apply {
                            put(
                                "query",
                                JSONObject()
                                    .put("type", "STRING")
                                    .put("description", "Search query in Urdu or Arabic")
                            )
                            put(
                                "category",
                                JSONObject()
                                    .put("type", "STRING")
                                    .put("description", "Optional category: tafsir, hadith, fiqh, tarikh, lughat")
                            )
                            put(
                                "author",
                                JSONObject()
                                    .put("type", "STRING")
                                    .put("description", "Optional author name filter")
                            )
                        }
                    )
                    put("required", JSONArray().put("query"))
                }
            )
        }

        val getAlJamiRef = JSONObject().apply {
            put("name", "get_aljami_reference")
            put(
                "description",
                "Fetch full page context, volume, author, and metadata from Al-Jami' for a given reference_id or book_title."
            )
            put(
                "parameters",
                JSONObject().apply {
                    put("type", "OBJECT")
                    put(
                        "properties",
                        JSONObject().apply {
                            put(
                                "reference_id",
                                JSONObject()
                                    .put("type", "STRING")
                                    .put("description", "Exact reference_id returned by search_aljami")
                            )
                            put(
                                "book_title",
                                JSONObject()
                                    .put("type", "STRING")
                                    .put("description", "Book title to fetch full reference details")
                            )
                        }
                    )
                }
            )
        }

        val searchConnected = JSONObject().apply {
            put("name", "search_connected_libraries")
            put(
                "description",
                "Query additional connected MCP library servers simultaneously (Shamela, Hadith, Tafsir, and custom user MCP servers)."
            )
            put(
                "parameters",
                JSONObject().apply {
                    put("type", "OBJECT")
                    put(
                        "properties",
                        JSONObject().apply {
                            put(
                                "query",
                                JSONObject()
                                    .put("type", "STRING")
                                    .put("description", "Search query in Urdu or Arabic")
                            )
                            put(
                                "library_filter",
                                JSONObject()
                                    .put("type", "STRING")
                                    .put("description", "Optional library filter such as shamela or archives")
                            )
                        }
                    )
                    put("required", JSONArray().put("query"))
                }
            )
        }

        return JSONArray().put(
            JSONObject().put(
                "functionDeclarations",
                JSONArray()
                    .put(searchAlJami)
                    .put(getAlJamiRef)
                    .put(searchConnected)
            )
        )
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
        sb.appendLine("پہلے `search_aljami` اور ضرورت ہو تو `search_connected_libraries` اور `get_aljami_reference` استعمال کر کے حوالہ جات حاصل کریں، پھر صرف انہی کی بنیاد پر JSON جواب دیں۔")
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
            if (!found || claimsArray.length() == 0) {
                return AiSynthesisOutcome(
                    isFound = false,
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
                return AiSynthesisOutcome(
                    isFound = true,
                    claims = parsedClaims,
                    invokedMcpTools = invokedTools,
                    modelUsed = modelUsed
                )
            }
        }

        // Strict fallback: synthesize directly from verified MCP tool passages only
        val directClaims = mcpPassages.take(5).mapIndexed { index, p ->
            val num = index + 1
            CitationClaim(
                citationNumber = num,
                urduParagraph = "${p.bookTitle} (${p.volumeAndPage}) میں ${p.author} بیان کرتے ہیں: ${p.urduTranslation} [$num]",
                passage = p
            )
        }

        return AiSynthesisOutcome(
            isFound = directClaims.isNotEmpty(),
            claims = directClaims,
            invokedMcpTools = invokedTools,
            modelUsed = modelUsed
        )
    }

    private fun callGenerateTts(
        apiKey: String,
        model: String,
        scriptText: String
    ): ByteArray {
        val prompt = "Read the following scholarly Urdu and Arabic research summary clearly, respectfully, and at a steady educational pace:\n\n$scriptText"
        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                    put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", "Charon")
                            )
                        )
                    )
                }
            )
        }

        val request = Request.Builder()
            .url("$BASE_URL/$model:generateContent?key=$apiKey")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyString = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw GeminiHttpException(response.code, extractApiError(bodyString, response.code))
            }
            val json = JSONObject(bodyString)
            val candidates = json.optJSONArray("candidates")
                ?: throw IOException("TTS response missing candidates")
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IOException("TTS response missing content parts")

            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inlineData = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                val b64 = inlineData?.optString("data").orEmpty()
                if (b64.isNotEmpty()) {
                    return Base64.decode(b64, Base64.DEFAULT)
                }
            }
            throw IOException("Gemini TTS نے کوئی آڈیو ڈیٹا واپس نہیں کیا")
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

    private fun extractApiError(body: String, httpCode: Int): String {
        val parsedMsg = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")
        }.getOrNull()
        return if (!parsedMsg.isNullOrBlank()) {
            "Gemini API ($httpCode): $parsedMsg"
        } else {
            "Gemini API کی درخواست ناکام ہو گئی (کوڈ: $httpCode)"
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is kotlinx.coroutines.TimeoutCancellationException || e is IOException) {
            return true
        }
        if (e is GeminiHttpException) {
            return e.statusCode == 429 || e.statusCode == 503 || e.statusCode == 504
        }
        return false
    }
}

class GeminiHttpException(
    val statusCode: Int,
    override val message: String
) : Exception(message)
