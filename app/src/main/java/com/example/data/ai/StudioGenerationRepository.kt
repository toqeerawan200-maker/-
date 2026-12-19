package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.data.model.EditableSlide
import com.example.data.model.InfographicNode
import com.example.data.model.LibraryPassage
import com.example.data.model.StudioArtifact
import com.example.data.model.StudioArtifactType
import com.example.data.model.StudioInfographicData
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.util.UUID

/**
 * Generates NotebookLM-style Studio artifacts (Slide Decks, Visual Infographics,
 * Study Guides, FAQs, Briefing Docs, Timelines) strictly grounded in the user's
 * currently selected sources via Firebase AI Logic with safe fallback.
 */
class StudioGenerationRepository(private val context: Context) {

    companion object {
        private const val TAG = "StudioGenRepo"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 22_000L
        private const val FALLBACK_TIMEOUT_MS = 28_000L
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    }

    private val slideDeckSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "deck_title" to Schema.string(description = "Urdu presentation deck title"),
                "slides" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Short Urdu slide title"),
                            "bullets" to Schema.array(
                                items = Schema.string(),
                                description = "3 to 4 crisp Urdu bullet points grounded in the sources"
                            ),
                            "citation_label" to Schema.string(
                                description = "Exact source book/author reference from provided sources, or empty if general synthesis"
                            ),
                            "speaker_note" to Schema.string(
                                description = "1 to 2 sentence Urdu presenter note explaining this slide"
                            )
                        )
                    ),
                    description = "5 to 7 sequential scholarly slides"
                )
            )
        )
    }

    private val infographicSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string(description = "Urdu infographic title"),
                "subtitle" to Schema.string(description = "Short Urdu subtitle"),
                "key_takeaway" to Schema.string(description = "1 concise Urdu concluding takeaway"),
                "layout_type" to Schema.enumeration(
                    values = listOf("comparison", "flow", "pillars"),
                    description = "Best visual layout for this scholarly topic"
                ),
                "nodes" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Short card/node heading in Urdu"),
                            "subtitle" to Schema.string(description = "Key definition or position in Urdu"),
                            "badge" to Schema.string(description = "Short 1-2 word tag or citation"),
                            "detail" to Schema.string(description = "Concise supporting point or proof")
                        )
                    ),
                    description = "4 to 6 visual cards/nodes"
                )
            )
        )
    }

    private fun buildJsonModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.3f
                maxOutputTokens = 6144
                responseMimeType = "application/json"
                responseSchema = schema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text("آپ \"الجامع\" کے اسٹوڈیو ڈیزائنر اور اسلامی محقق ہیں۔ صرف فراہم کردہ منتخب سورسز کی روشنی میں خالص، مدلل، خوبصورت اردو مواد تیار کریں۔ فرضی صفحہ نمبر یا فرضی حوالہ ہرگز نہ بنائیں۔")
            }
        )

    private fun buildMarkdownModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.35f
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text("آپ \"الجامع\" کے NotebookLM اسٹوڈیو ایجنٹ ہیں۔ فراہم کردہ منتخب سورسز سے خوبصورت ساخت، `##` و `###` ہیڈنگز، بلٹس، اور ضرورت کے مطابق Markdown جدول کے ساتھ مستند اردو تحریر تیار کریں۔ کوئی رٹا رٹایا تمہیدی جملہ یا خام JSON نہ لکھیں۔")
            }
        )

    private suspend fun <T> runWithFailover(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Studio primary timed out; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            val nonTransient = "app check" in msg || (e is ServerException && NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg))
            val transient = e is RequestTimeoutException || e is QuotaExceededException || e is IOException ||
                e is UnknownException || (e is ServerException && (TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || "overloaded" in msg || "unavailable" in msg))
            if (nonTransient || !transient) throw e
            Log.w(TAG, "Studio primary hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
    }

    private suspend fun streamOrUnary(model: GenerativeModel, prompt: String): String {
        return try {
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { if (it.isNotEmpty()) sb.append(it) }
            }
            sb.toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is UnknownException || e is IOException) {
                currentCoroutineContext().ensureActive()
                model.generateContent(prompt).text.orEmpty()
            } else {
                throw e
            }
        }
    }

    suspend fun generateStudioArtifact(
        type: StudioArtifactType,
        topicHint: String,
        selectedPassages: List<LibraryPassage>,
        selectedSourceNames: List<String>
    ): Result<StudioArtifact> = withContext(Dispatchers.IO) {
        if (selectedSourceNames.isEmpty() && selectedPassages.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("براہِ کرم پہلے \"سورسز\" ٹیب میں کم از کم ایک سورس منتخب کریں۔")
            )
        }

        val sourceDigest = buildSourceDigest(selectedPassages, selectedSourceNames)
        val focusTopic = topicHint.trim().ifBlank {
            selectedSourceNames.firstOrNull() ?: "منتخب اسلامی سورسز کا تحقیقی خلاصہ"
        }

        if (!FirebaseSafetyHelper.isFirebaseAvailable(context)) {
            return@withContext Result.success(
                buildOfflineFallbackArtifact(type, focusTopic, selectedPassages, selectedSourceNames)
            )
        }

        try {
            val artifact = when (type) {
                StudioArtifactType.SLIDE_DECK -> generateSlides(focusTopic, sourceDigest, selectedPassages, selectedSourceNames)
                StudioArtifactType.INFOGRAPHIC -> generateInfographic(focusTopic, sourceDigest, selectedPassages, selectedSourceNames)
                StudioArtifactType.STUDY_GUIDE,
                StudioArtifactType.FAQ,
                StudioArtifactType.BRIEFING_DOC,
                StudioArtifactType.TIMELINE -> generateMarkdownDoc(type, focusTopic, sourceDigest, selectedPassages, selectedSourceNames)
            }
            Result.success(artifact)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Studio AI generation failed (${e.javaClass.simpleName}: ${e.message}); using verified source fallback")
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || (e is ServerException && NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg))) {
                Result.failure(e)
            } else {
                Result.success(
                    buildOfflineFallbackArtifact(type, focusTopic, selectedPassages, selectedSourceNames)
                )
            }
        }
    }

    private suspend fun generateSlides(
        topic: String,
        sourceDigest: String,
        passages: List<LibraryPassage>,
        sourceNames: List<String>
    ): StudioArtifact {
        val primary = buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, slideDeckSchema)
        val fallback = buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, slideDeckSchema)
        val prompt = """
            موضوع: $topic
            درج ذیل منتخب سورسز کی بنیاد پر 5 تا 7 جامع، خوبصورت اردو پریزنٹیشن سلائیڈز تیار کریں۔
            ہر سلائیڈ میں واضح عنوان، 3 تا 4 مختصر بلٹس، درست سورس حوالہ (`citation_label`) اور مختصر مقرر نوٹ شامل کریں۔

            منتخب سورسز:
            $sourceDigest
        """.trimIndent()

        val (rawJson, modelName) = runWithFailover(primary, fallback) { model, name ->
            streamOrUnary(model, prompt) to name
        }
        val parsed = runCatching { jsonParser.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
        val deckTitle = (parsed?.get("deck_title") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "پریزنٹیشن: $topic"
        val slidesArray = parsed?.get("slides") as? JsonArray
        val slides = slidesArray?.mapIndexedNotNull { idx, elem ->
            val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
            val title = (obj["title"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (title.isBlank()) return@mapIndexedNotNull null
            val bullets = (obj["bullets"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { b -> b.isNotBlank() } }
                .orEmpty()
            val citation = (obj["citation_label"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val note = (obj["speaker_note"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            EditableSlide(
                id = "slide_${UUID.randomUUID().toString().take(8)}_$idx",
                title = title,
                bullets = bullets,
                citationLabel = citation,
                speakerNote = note
            )
        }.orEmpty()

        if (slides.isEmpty()) {
            return buildOfflineFallbackArtifact(StudioArtifactType.SLIDE_DECK, topic, passages, sourceNames)
        }

        return StudioArtifact(
            id = "artifact_${UUID.randomUUID().toString().take(8)}",
            type = StudioArtifactType.SLIDE_DECK,
            title = deckTitle,
            slides = slides,
            selectedSourceCount = sourceNames.size,
            modelUsed = modelName
        )
    }

    private suspend fun generateInfographic(
        topic: String,
        sourceDigest: String,
        passages: List<LibraryPassage>,
        sourceNames: List<String>
    ): StudioArtifact {
        val primary = buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, infographicSchema)
        val fallback = buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, infographicSchema)
        val prompt = """
            موضوع: $topic
            منتخب سورسز سے ایک دلکش، علمی اردو انفوگرافک ڈیٹا تیار کریں۔
            موزوں `layout_type` منتخب کریں (`comparison` تقابل کے لیے، `flow` مراحل/ترتیب کے لیے، یا `pillars` بنیادی اصولوں کے لیے)۔
            4 تا 6 واضح بصری کارڈز/نوڈز بنائیں اور آخر میں ایک جاندار `key_takeaway` دیں۔

            منتخب سورسز:
            $sourceDigest
        """.trimIndent()

        val (rawJson, modelName) = runWithFailover(primary, fallback) { model, name ->
            streamOrUnary(model, prompt) to name
        }
        val parsed = runCatching { jsonParser.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
        val nodesArray = parsed?.get("nodes") as? JsonArray
        val nodes = nodesArray?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val title = (obj["title"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            InfographicNode(
                title = title,
                subtitle = (obj["subtitle"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty(),
                badge = (obj["badge"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty(),
                detail = (obj["detail"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            )
        }.orEmpty()

        if (nodes.isEmpty()) {
            return buildOfflineFallbackArtifact(StudioArtifactType.INFOGRAPHIC, topic, passages, sourceNames)
        }

        val info = StudioInfographicData(
            title = (parsed?.get("title") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: topic,
            subtitle = (parsed?.get("subtitle") as? JsonPrimitive)?.contentOrNull.orEmpty(),
            keyTakeaway = (parsed?.get("key_takeaway") as? JsonPrimitive)?.contentOrNull.orEmpty(),
            layoutType = (parsed?.get("layout_type") as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it in setOf("comparison", "flow", "pillars") } ?: "comparison",
            nodes = nodes
        )
        return StudioArtifact(
            id = "artifact_${UUID.randomUUID().toString().take(8)}",
            type = StudioArtifactType.INFOGRAPHIC,
            title = info.title,
            infographic = info,
            selectedSourceCount = sourceNames.size,
            modelUsed = modelName
        )
    }

    private suspend fun generateMarkdownDoc(
        type: StudioArtifactType,
        topic: String,
        sourceDigest: String,
        passages: List<LibraryPassage>,
        sourceNames: List<String>
    ): StudioArtifact {
        val primary = buildMarkdownModel(PRIMARY_MODEL, ThinkingLevel.LOW)
        val fallback = buildMarkdownModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
        val formatInstructions = when (type) {
            StudioArtifactType.STUDY_GUIDE -> """
                مطلوبہ فارمیٹ: **اسٹڈی گائیڈ (Study Guide)**
                - `## بنیادی تعارف اور محور`
                - `## کلیدی اصطلاحات کی لغت` (مختصر Markdown جدول کے ساتھ)
                - `## اہم علمی نکات و دلائل`
                - `## خود جائزہ و امتحانی سوالات` (5 معیاری سوالات)
            """.trimIndent()
            StudioArtifactType.FAQ -> """
                مطلوبہ فارمیٹ: **اکثر پوچھے گئے سوالات و جوابات (FAQ)**
                - 6 تا 8 اہم، تحقیقی اور اشکالاتی اردو سوالات (`### سوال: ...`) اور ان کے دوٹوک، مدلل جوابات۔
            """.trimIndent()
            StudioArtifactType.BRIEFING_DOC -> """
                مطلوبہ فارمیٹ: **تحقیقی بریفنگ دستاویز (Briefing Doc)**
                - `## ایگزیکٹو خلاصہ`
                - `## بنیادی علمی نتائج و شواہد`
                - `## مکاتبِ فکر / آراء کا تقابل`
                - `## حتمی سفارشات و نتیجہ`
            """.trimIndent()
            StudioArtifactType.TIMELINE -> """
                مطلوبہ فارمیٹ: **علمی و تاریخی ٹائم لائن (Timeline)**
                - منتخب سورسز کے مصنفین، ادوار اور مسائل کی ارتقائی ترتیب Markdown جدول اور بلٹس کی صورت میں بیان کریں۔
            """.trimIndent()
            else -> ""
        }

        val prompt = """
            موضوع: $topic
            $formatInstructions

            منتخب سورسز:
            $sourceDigest
        """.trimIndent()

        val (md, modelName) = runWithFailover(primary, fallback) { model, name ->
            streamOrUnary(model, prompt) to name
        }
        val cleanMd = ScholarlyAgentParser.ensureContextualHeadings(md)
        if (cleanMd.length < 40) {
            return buildOfflineFallbackArtifact(type, topic, passages, sourceNames)
        }
        return StudioArtifact(
            id = "artifact_${UUID.randomUUID().toString().take(8)}",
            type = type,
            title = "${type.labelUrdu}: $topic",
            contentMarkdown = cleanMd,
            selectedSourceCount = sourceNames.size,
            modelUsed = modelName
        )
    }

    private fun buildSourceDigest(passages: List<LibraryPassage>, sourceNames: List<String>): String = buildString {
        appendLine("منتخب سورسز کی فہرست (${sourceNames.size}): ${sourceNames.take(16).joinToString("، ")}")
        appendLine()
        passages.take(10).forEachIndexed { idx, p ->
            appendLine("[${idx + 1}] ${p.bookTitle} — ${p.author} (${p.volumeAndPage})")
            if (p.arabicSnippet.isNotBlank()) appendLine("نص: ${p.arabicSnippet.take(360)}")
            if (p.urduTranslation.isNotBlank()) appendLine("خلاصہ: ${p.urduTranslation.take(260)}")
            appendLine()
        }
    }

    private fun buildOfflineFallbackArtifact(
        type: StudioArtifactType,
        topic: String,
        passages: List<LibraryPassage>,
        sourceNames: List<String>
    ): StudioArtifact {
        val samplePassages = passages.take(5)
        return when (type) {
            StudioArtifactType.SLIDE_DECK -> {
                val slides = buildList {
                    add(
                        EditableSlide(
                            id = "slide_intro",
                            title = topic,
                            bullets = listOf(
                                "منتخب سورسز کی تعداد: ${sourceNames.size}",
                                "نمایاں کتب: ${sourceNames.take(3).joinToString("، ").ifBlank { "مقامی سورسز" }}",
                                "مقصد: اہم علمی دلائل اور حوالہ جات کا منظم جائزہ"
                            ),
                            citationLabel = "منتخب سورسز",
                            speakerNote = "یہ پریزنٹیشن منتخب کتب و دستاویزات سے براہِ راست تیار کی گئی ہے۔"
                        )
                    )
                    samplePassages.forEachIndexed { idx, p ->
                        add(
                            EditableSlide(
                                id = "slide_${idx + 1}",
                                title = p.bookTitle,
                                bullets = listOfNotNull(
                                    p.urduTranslation.take(160).takeIf { it.isNotBlank() },
                                    "مصنف: ${p.author}",
                                    "حوالہ: ${p.volumeAndPage}"
                                ),
                                citationLabel = "${p.bookTitle} (${p.volumeAndPage})",
                                speakerNote = p.arabicSnippet.take(140)
                            )
                        )
                    }
                }
                StudioArtifact(
                    id = "artifact_${UUID.randomUUID().toString().take(8)}",
                    type = type,
                    title = "سلائیڈ ڈیک: $topic",
                    slides = slides,
                    selectedSourceCount = sourceNames.size,
                    modelUsed = "local-sources"
                )
            }
            StudioArtifactType.INFOGRAPHIC -> {
                val nodes = samplePassages.map { p ->
                    InfographicNode(
                        title = p.bookTitle,
                        subtitle = p.author,
                        badge = p.volumeAndPage,
                        detail = p.urduTranslation.take(130)
                    )
                }.ifEmpty {
                    listOf(
                        InfographicNode(title = topic, subtitle = "منتخب سورسز", badge = "${sourceNames.size}", detail = sourceNames.take(3).joinToString("، "))
                    )
                }
                StudioArtifact(
                    id = "artifact_${UUID.randomUUID().toString().take(8)}",
                    type = type,
                    title = topic,
                    infographic = StudioInfographicData(
                        title = topic,
                        subtitle = "${sourceNames.size} منتخب سورسز کا بصری خلاصہ",
                        keyTakeaway = "یہ گرافک آپ کے منتخب کردہ سورسز کے اہم حوالہ جات کو یکجا کرتا ہے۔",
                        layoutType = "comparison",
                        nodes = nodes
                    ),
                    selectedSourceCount = sourceNames.size,
                    modelUsed = "local-sources"
                )
            }
            else -> {
                val md = buildString {
                    appendLine("## ${type.labelUrdu}: $topic")
                    appendLine()
                    if (samplePassages.isEmpty()) {
                        appendLine("منتخب سورسز: ${sourceNames.joinToString("، ")}")
                    } else {
                        samplePassages.forEachIndexed { idx, p ->
                            appendLine("### ${idx + 1}. ${p.bookTitle} (${p.author})")
                            if (p.urduTranslation.isNotBlank()) appendLine(p.urduTranslation)
                            appendLine("> حوالہ: ${p.volumeAndPage} • ${p.source.urduName}")
                            appendLine()
                        }
                    }
                }.trim()
                StudioArtifact(
                    id = "artifact_${UUID.randomUUID().toString().take(8)}",
                    type = type,
                    title = "${type.labelUrdu}: $topic",
                    contentMarkdown = md,
                    selectedSourceCount = sourceNames.size,
                    modelUsed = "local-sources"
                )
            }
        }
    }
}
