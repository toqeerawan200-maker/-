package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GoldHighlight

sealed interface AnswerBlock {
    data class Heading2(val text: String) : AnswerBlock
    data class Heading3(val text: String) : AnswerBlock
    data class BulletItem(val marker: String?, val text: String) : AnswerBlock
    data class BlockQuote(val text: String) : AnswerBlock
    data class Paragraph(val text: String) : AnswerBlock
}

object StructuredAnswerFormatter {
    private val JSON_FENCE_REGEX = Regex("```(?:json)?[\\s\\S]*?```", RegexOption.IGNORE_CASE)
    private val TRAILING_JSON_OBJECT_REGEX = Regex("\\{\\s*\"found\"\\s*:[\\s\\S]*\\}\\s*$")
    private val ORDERED_LIST_REGEX = Regex("^([0-9\u0660-\u0669\u06F0-\u06F9]+)[.)]\\s+(.+)$")

    fun sanitizeAnswerDisplayText(raw: String): String {
        var cleaned = raw.replace("\r\n", "\n").trim()
        cleaned = cleaned.replace(JSON_FENCE_REGEX, "").trim()
        cleaned = cleaned.replace(TRAILING_JSON_OBJECT_REGEX, "").trim()
        // Guard against accidental pure JSON payload slipping through
        if (cleaned.startsWith("{") && cleaned.contains("\"claims\"")) {
            return ""
        }
        return cleaned
    }

    fun stripTrailingReferencesSection(raw: String): String {
        val cleaned = sanitizeAnswerDisplayText(raw)
        if (cleaned.isBlank()) return ""
        val refHeadingRegex = Regex(
            pattern = "(?m)^#{2,3}\\s*(?:مستند\\s+کتب\\s+کے\\s+حوالے|حوالہ\\s*جات\\s+و\\s+لنکس|مستند\\s+حوالہ\\s*جات)[^\\n]*$"
        )
        val match = refHeadingRegex.find(cleaned) ?: return cleaned
        return cleaned.substring(0, match.range.first).trim()
    }

    fun parseBlocks(rawText: String): List<AnswerBlock> {
        val sanitized = sanitizeAnswerDisplayText(rawText)
        if (sanitized.isBlank()) return emptyList()

        val blocks = mutableListOf<AnswerBlock>()
        val paragraphBuffer = StringBuilder()

        fun flushParagraph() {
            val p = paragraphBuffer.toString().trim()
            if (p.isNotEmpty()) {
                blocks.add(AnswerBlock.Paragraph(p))
            }
            paragraphBuffer.clear()
        }

        sanitized.lines().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.isEmpty() -> {
                    flushParagraph()
                }
                line.startsWith("### ") -> {
                    flushParagraph()
                    blocks.add(AnswerBlock.Heading3(line.removePrefix("### ").trim()))
                }
                line.startsWith("## ") -> {
                    flushParagraph()
                    blocks.add(AnswerBlock.Heading2(line.removePrefix("## ").trim()))
                }
                line.startsWith("# ") -> {
                    flushParagraph()
                    blocks.add(AnswerBlock.Heading2(line.removePrefix("# ").trim()))
                }
                line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                    flushParagraph()
                    blocks.add(AnswerBlock.BulletItem(marker = null, text = line.drop(2).trim()))
                }
                ORDERED_LIST_REGEX.matches(line) -> {
                    flushParagraph()
                    val match = ORDERED_LIST_REGEX.matchEntire(line)!!
                    blocks.add(
                        AnswerBlock.BulletItem(
                            marker = "${match.groupValues[1]}.",
                            text = match.groupValues[2].trim()
                        )
                    )
                }
                line.startsWith("> ") -> {
                    flushParagraph()
                    blocks.add(AnswerBlock.BlockQuote(line.removePrefix("> ").trim()))
                }
                line == "---" || line == "***" -> {
                    flushParagraph()
                }
                else -> {
                    if (paragraphBuffer.isNotEmpty()) paragraphBuffer.append('\n')
                    paragraphBuffer.append(line)
                }
            }
        }
        flushParagraph()
        return blocks
    }
}

@Composable
fun StructuredScholarlyAnswerBody(
    markdownText: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blocks = remember(markdownText) { StructuredAnswerFormatter.parseBlocks(markdownText) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEachIndexed { idx, block ->
            when (block) {
                is AnswerBlock.Heading2 -> {
                    if (idx > 0) Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(primaryColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatInlineRichText(block.text, primaryColor, secondaryColor) { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = primaryColor
                        )
                    }
                    HorizontalDivider(color = GoldHighlight.copy(alpha = 0.4f))
                }

                is AnswerBlock.Heading3 -> {
                    if (idx > 0) Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = formatInlineRichText(block.text, primaryColor, secondaryColor) { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = primaryColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                is AnswerBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (block.marker != null) {
                            Text(
                                text = block.marker,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = primaryColor,
                                modifier = Modifier.padding(end = 8.dp, top = 1.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .padding(top = 9.dp, end = 10.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(primaryColor)
                            )
                        }
                        Text(
                            text = formatInlineRichText(block.text, primaryColor, secondaryColor) { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(
                                lineHeight = MaterialTheme.typography.bodyLarge.fontSize * 1.72f
                            ),
                            color = onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is AnswerBlock.BlockQuote -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GoldHighlight.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = formatInlineRichText(block.text, primaryColor, secondaryColor) { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(
                                lineHeight = MaterialTheme.typography.bodyLarge.fontSize * 1.72f
                            ),
                            color = onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                is AnswerBlock.Paragraph -> {
                    Text(
                        text = formatInlineRichText(block.text, primaryColor, secondaryColor) { url ->
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            lineHeight = MaterialTheme.typography.bodyLarge.fontSize * 1.75f
                        ),
                        color = onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private val INLINE_TOKEN_REGEX = Regex(
    """(\*\*[^*]+\*\*|\[[^\]]+]\(https?://[^)]+\)|https?://\S+|\[\d+])"""
)

private fun formatInlineRichText(
    input: String,
    primaryColor: androidx.compose.ui.graphics.Color,
    secondaryColor: androidx.compose.ui.graphics.Color,
    onOpenUrl: (String) -> Unit
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(input)) {
        if (match.range.first > cursor) {
            append(input.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primaryColor))
                append(token.substring(2, token.length - 2))
                pop()
            }
            token.startsWith("[") && token.contains("](") && token.endsWith(")") -> {
                val closeBracket = token.indexOf("](")
                val label = token.substring(1, closeBracket)
                val url = token.substring(closeBracket + 2, token.length - 1).trimEnd(')', '.', '،')
                pushLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = secondaryColor,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline
                            )
                        ),
                        linkInteractionListener = { onOpenUrl(url) }
                    )
                )
                append(label)
                pop()
            }
            token.startsWith("http://") || token.startsWith("https://") -> {
                val cleanUrl = token.trimEnd('.', ',', ')', '،', '؛')
                val trailing = token.substring(cleanUrl.length)
                pushLink(
                    LinkAnnotation.Url(
                        url = cleanUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = secondaryColor,
                                textDecoration = TextDecoration.Underline
                            )
                        ),
                        linkInteractionListener = { onOpenUrl(cleanUrl) }
                    )
                )
                append(cleanUrl)
                pop()
                if (trailing.isNotEmpty()) append(trailing)
            }
            token.startsWith("[") && token.endsWith("]") -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primaryColor))
                append(token)
                pop()
            }
            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < input.length) {
        append(input.substring(cursor))
    }
}
