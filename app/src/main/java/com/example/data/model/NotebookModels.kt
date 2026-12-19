package com.example.data.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class NotebookNote(
    val id: String,
    val title: String,
    val contentMarkdown: String,
    val sourceRefLabel: String? = null,
    val sourceTags: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

enum class StudioArtifactType(
    val id: String,
    val labelUrdu: String,
    val subtitleUrdu: String
) {
    SLIDE_DECK(
        id = "slide_deck",
        labelUrdu = "سلائیڈز",
        subtitleUrdu = "قابلِ ایڈیٹ سلائیڈ بہ سلائیڈ پریزنٹیشن"
    ),
    INFOGRAPHIC(
        id = "infographic",
        labelUrdu = "انفوگرافک",
        subtitleUrdu = "بصری خاکہ، موازنہ و PNG ایکسپورٹ"
    ),
    STUDY_GUIDE(
        id = "study_guide",
        labelUrdu = "اسٹڈی گائیڈ",
        subtitleUrdu = "کلیدی نکات، اصطلاحات اور امتحانی سوالات"
    ),
    FAQ(
        id = "faq",
        labelUrdu = "سوالات و جوابات",
        subtitleUrdu = "اہم اشکالات اور مدلل مختصر جوابات"
    ),
    BRIEFING_DOC(
        id = "briefing_doc",
        labelUrdu = "بریفنگ دستاویز",
        subtitleUrdu = "جامع تحقیقی خلاصہ اور اہم شواہد"
    ),
    TIMELINE(
        id = "timeline",
        labelUrdu = "ٹائم لائن",
        subtitleUrdu = "تاریخی و علمی ارتقاء کا سلسلہ وار خاکہ"
    );

    companion object {
        fun fromId(id: String): StudioArtifactType =
            entries.firstOrNull { it.id == id } ?: BRIEFING_DOC
    }
}

/**
 * Curated scholarly visual palettes shared across Slide Deck live previews,
 * Infographic Studio preview cards, and 1080x1350 PNG exports.
 */
enum class StudioVisualTheme(
    val id: String,
    val labelUrdu: String,
    val bgStartArgb: Long,
    val bgEndArgb: Long,
    val accentArgb: Long,
    val cardBgArgb: Long,
    val onBgArgb: Long,
    val onCardArgb: Long,
    val onCardMutedArgb: Long,
    val footerBgArgb: Long,
    val pillBgArgb: Long,
    val isDark: Boolean
) {
    EMERALD(
        id = "emerald",
        labelUrdu = "زمردی کلاسک",
        bgStartArgb = 0xFF072A1F,
        bgEndArgb = 0xFF0E4A36,
        accentArgb = 0xFFE2BE68,
        cardBgArgb = 0xFFFBF8F1,
        onBgArgb = 0xFFFFFFFF,
        onCardArgb = 0xFF0B3C2D,
        onCardMutedArgb = 0xFF2B463C,
        footerBgArgb = 0xFF134B38,
        pillBgArgb = 0xFFE3F1EC,
        isDark = true
    ),
    ROYAL_GOLD(
        id = "royal_gold",
        labelUrdu = "شاہی سنہری",
        bgStartArgb = 0xFF2A1E0E,
        bgEndArgb = 0xFF4A3516,
        accentArgb = 0xFFF1CC6A,
        cardBgArgb = 0xFFFFFAF0,
        onBgArgb = 0xFFFFF8E8,
        onCardArgb = 0xFF3E2B10,
        onCardMutedArgb = 0xFF5A4527,
        footerBgArgb = 0xFF4E3818,
        pillBgArgb = 0xFFF7EED2,
        isDark = true
    ),
    IVORY_CLASSIC(
        id = "ivory_classic",
        labelUrdu = "عاجی کاغذ",
        bgStartArgb = 0xFFF5EFE4,
        bgEndArgb = 0xFFEAE1CF,
        accentArgb = 0xFF0B4D3C,
        cardBgArgb = 0xFFFFFFFF,
        onBgArgb = 0xFF103025,
        onCardArgb = 0xFF0B4D3C,
        onCardMutedArgb = 0xFF3A4E46,
        footerBgArgb = 0xFFE2EAE5,
        pillBgArgb = 0xFFE3F1EC,
        isDark = false
    ),
    MIDNIGHT_BLUE(
        id = "midnight_blue",
        labelUrdu = "شبِ نیل",
        bgStartArgb = 0xFF0D1B33,
        bgEndArgb = 0xFF18315A,
        accentArgb = 0xFFE8C468,
        cardBgArgb = 0xFFF5F8FD,
        onBgArgb = 0xFFFFFFFF,
        onCardArgb = 0xFF102447,
        onCardMutedArgb = 0xFF2C4266,
        footerBgArgb = 0xFF1D3B6B,
        pillBgArgb = 0xFFE4ECF8,
        isDark = true
    );

    companion object {
        fun fromId(id: String): StudioVisualTheme =
            entries.firstOrNull { it.id == id } ?: EMERALD
    }
}

data class EditableSlide(
    val id: String,
    val title: String,
    val bullets: List<String> = emptyList(),
    val citationLabel: String = "",
    val speakerNote: String = "",
    val layoutType: String = "bullets", // "title", "bullets", "quote", "two_column"
    val themeId: String = "emerald"
)

data class InfographicNode(
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val detail: String = ""
)

data class StudioInfographicData(
    val title: String,
    val subtitle: String = "",
    val keyTakeaway: String = "",
    val layoutType: String = "comparison", // "comparison", "flow", "pillars", "timeline"
    val nodes: List<InfographicNode> = emptyList(),
    val themeId: String = "emerald"
)

data class StudioArtifact(
    val id: String,
    val type: StudioArtifactType,
    val title: String,
    val contentMarkdown: String = "",
    val slides: List<EditableSlide> = emptyList(),
    val infographic: StudioInfographicData? = null,
    val selectedSourceCount: Int = 0,
    val modelUsed: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class TextStats(
    val words: Int,
    val chars: Int,
    val readingMinutes: Int
)

/**
 * Pure Kotlin helper for NotebookLM rich-note formatting, undo/redo history,
 * slide/node editing, live word counting, and Markdown export.
 */
object NotebookEditingHelper {

    enum class FormatAction {
        HEADING_2,
        HEADING_3,
        BOLD,
        ITALIC,
        BULLET,
        NUMBERED_LIST,
        BLOCK_QUOTE,
        DIVIDER,
        TABLE,
        CITATION
    }

    fun applyFormatting(
        currentText: String,
        selectionStart: Int,
        selectionEnd: Int,
        action: FormatAction
    ): String {
        val safeStart = selectionStart.coerceIn(0, currentText.length)
        val safeEnd = selectionEnd.coerceIn(safeStart, currentText.length)
        val selected = currentText.substring(safeStart, safeEnd)
        val before = currentText.substring(0, safeStart)
        val after = currentText.substring(safeEnd)
        val linePrefix = if (before.isEmpty() || before.endsWith("\n")) "" else "\n"

        val replacement = when (action) {
            FormatAction.BOLD -> if (selected.isNotBlank()) "**$selected**" else "**اہم نکتہ**"
            FormatAction.ITALIC -> if (selected.isNotBlank()) "*$selected*" else "*اصطلاح*"
            FormatAction.HEADING_2 -> {
                val content = selected.ifBlank { "نئی ہیڈنگ" }
                "$linePrefix## $content\n"
            }
            FormatAction.HEADING_3 -> {
                val content = selected.ifBlank { "ذیلی عنوان" }
                "$linePrefix### $content\n"
            }
            FormatAction.BULLET -> {
                val lines = selected.ifBlank { "نکتہ" }.lines()
                linePrefix + lines.joinToString("\n") { line ->
                    val trimmed = line.trimStart()
                    if (trimmed.startsWith("- ")) trimmed else "- $trimmed"
                }
            }
            FormatAction.NUMBERED_LIST -> {
                val lines = selected.ifBlank { "پہلا نکتہ\nدوسرا نکتہ" }.lines()
                linePrefix + lines.mapIndexed { idx, line ->
                    val trimmed = line.trimStart()
                    if (Regex("^\\d+\\.\\s+").containsMatchIn(trimmed)) trimmed else "${idx + 1}. $trimmed"
                }.joinToString("\n")
            }
            FormatAction.BLOCK_QUOTE -> {
                val lines = selected.ifBlank { "مستند اقتباس" }.lines()
                linePrefix + lines.joinToString("\n") { line ->
                    val trimmed = line.trimStart()
                    if (trimmed.startsWith("> ")) trimmed else "> $trimmed"
                }
            }
            FormatAction.DIVIDER -> "$linePrefix---\n"
            FormatAction.TABLE -> {
                "$linePrefix| عنوان / قول | وضاحت | دلیل / حوالہ |\n| --- | --- | --- |\n| نکتہ اول | مختصر بیان | کتاب، ج و ص |\n| نکتہ دوم | مختصر بیان | کتاب، ج و ص |\n"
            }
            FormatAction.CITATION -> {
                val cite = selected.ifBlank { "کتاب کا نام، مصنف، ج 1 ص 10" }
                " [$cite]"
            }
        }
        return before + replacement + after
    }

    fun countTextStats(text: String): TextStats {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return TextStats(words = 0, chars = 0, readingMinutes = 0)
        val words = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
        val chars = trimmed.length
        val minutes = ((words + 179) / 180).coerceAtLeast(1)
        return TextStats(words = words, chars = chars, readingMinutes = minutes)
    }

    fun moveSlide(slides: List<EditableSlide>, fromIndex: Int, toIndex: Int): List<EditableSlide> {
        if (fromIndex !in slides.indices || toIndex !in slides.indices || fromIndex == toIndex) {
            return slides
        }
        val mutable = slides.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }

    fun duplicateSlide(
        slides: List<EditableSlide>,
        index: Int,
        newId: String
    ): List<EditableSlide> {
        if (index !in slides.indices) return slides
        val source = slides[index]
        val copy = source.copy(
            id = newId,
            title = "${source.title} (کاپی)"
        )
        val mutable = slides.toMutableList()
        mutable.add(index + 1, copy)
        return mutable
    }

    fun moveNode(nodes: List<InfographicNode>, fromIndex: Int, toIndex: Int): List<InfographicNode> {
        if (fromIndex !in nodes.indices || toIndex !in nodes.indices || fromIndex == toIndex) {
            return nodes
        }
        val mutable = nodes.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }

    fun duplicateNode(nodes: List<InfographicNode>, index: Int): List<InfographicNode> {
        if (index !in nodes.indices) return nodes
        val source = nodes[index]
        val mutable = nodes.toMutableList()
        mutable.add(index + 1, source.copy(title = "${source.title} (کاپی)"))
        return mutable
    }

    fun exportSlidesToMarkdown(deckTitle: String, slides: List<EditableSlide>): String = buildString {
        appendLine("# $deckTitle")
        appendLine()
        slides.forEachIndexed { idx, slide ->
            appendLine("## سلائیڈ ${idx + 1}: ${slide.title}")
            slide.bullets.filter { it.isNotBlank() }.forEach { bullet ->
                appendLine("- ${bullet.trim()}")
            }
            if (slide.citationLabel.isNotBlank()) {
                appendLine("> حوالہ: ${slide.citationLabel}")
            }
            if (slide.speakerNote.isNotBlank()) {
                appendLine()
                appendLine("*مقرر کے نوٹس:* ${slide.speakerNote}")
            }
            appendLine()
        }
    }.trim()
}

/**
 * Pure Kotlin JSON codec using kotlinx.serialization.json AST builders so Room persistence
 * works reliably without requiring the Kotlin serialization compiler plugin.
 */
object NotebookJsonCodec {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun encodeSlides(slides: List<EditableSlide>): String {
        if (slides.isEmpty()) return ""
        val arr = buildJsonArray {
            slides.forEach { slide ->
                add(
                    buildJsonObject {
                        put("id", slide.id)
                        put("title", slide.title)
                        put("citationLabel", slide.citationLabel)
                        put("speakerNote", slide.speakerNote)
                        put("layoutType", slide.layoutType)
                        put("themeId", slide.themeId)
                        put(
                            "bullets",
                            buildJsonArray {
                                slide.bullets.forEach { add(JsonPrimitive(it)) }
                            }
                        )
                    }
                )
            }
        }
        return arr.toString()
    }

    fun decodeSlides(raw: String): List<EditableSlide> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = json.parseToJsonElement(raw).jsonArray
            arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val bullets = (obj["bullets"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    .orEmpty()
                EditableSlide(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "slide_${System.nanoTime()}" },
                    title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    bullets = bullets,
                    citationLabel = obj["citationLabel"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    speakerNote = obj["speakerNote"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    layoutType = obj["layoutType"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "bullets" },
                    themeId = obj["themeId"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "emerald" }
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeInfographic(data: StudioInfographicData?): String {
        if (data == null) return ""
        val obj = buildJsonObject {
            put("title", data.title)
            put("subtitle", data.subtitle)
            put("keyTakeaway", data.keyTakeaway)
            put("layoutType", data.layoutType)
            put("themeId", data.themeId)
            put(
                "nodes",
                buildJsonArray {
                    data.nodes.forEach { node ->
                        add(
                            buildJsonObject {
                                put("title", node.title)
                                put("subtitle", node.subtitle)
                                put("badge", node.badge)
                                put("detail", node.detail)
                            }
                        )
                    }
                }
            )
        }
        return obj.toString()
    }

    fun decodeInfographic(raw: String): StudioInfographicData? {
        if (raw.isBlank()) return null
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            val nodes = (obj["nodes"] as? JsonArray)?.mapNotNull { el ->
                val nObj = el as? JsonObject ?: return@mapNotNull null
                InfographicNode(
                    title = nObj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    subtitle = nObj["subtitle"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    badge = nObj["badge"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    detail = nObj["detail"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            }.orEmpty()
            StudioInfographicData(
                title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                subtitle = obj["subtitle"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                keyTakeaway = obj["keyTakeaway"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                layoutType = obj["layoutType"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "comparison" },
                nodes = nodes,
                themeId = obj["themeId"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "emerald" }
            )
        }.getOrNull()
    }
}
