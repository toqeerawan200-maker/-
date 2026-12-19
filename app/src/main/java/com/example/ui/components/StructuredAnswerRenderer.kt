package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.data.connectors.BookLinkSanitizer
import com.example.data.connectors.ScholarlyTextSanitizer
import com.example.data.model.CitationClaim
import com.example.data.model.LibraryPassage
import com.example.ui.theme.ArabicUthmanicFontFamily
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LocalArabicFontSizeSp

sealed interface AnswerBlock {
    data class Heading2(val text: String) : AnswerBlock
    data class Heading3(val text: String) : AnswerBlock
    data class BulletItem(val marker: String?, val text: String) : AnswerBlock
    data class BlockQuote(val text: String) : AnswerBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : AnswerBlock
    data class Paragraph(val text: String) : AnswerBlock
}

object StructuredAnswerFormatter {
    private val JSON_FENCE_REGEX = Regex("```(?:json)?[\\s\\S]*?```", RegexOption.IGNORE_CASE)
    private val TRAILING_JSON_OBJECT_REGEX = Regex("\\{\\s*\"(?:found|is_islamic_or_scholarly_query)\"\\s*:[\\s\\S]*\\}\\s*$")
    private val ORDERED_LIST_REGEX = Regex("^([0-9\u0660-\u0669\u06F0-\u06F9]+)[.)]\\s+(.+)$")
    private val TABLE_SEPARATOR_REGEX = Regex("^\\|?(?:\\s*:?-{2,}:?\\s*\\|)+\\s*:?-{2,}:?\\s*\\|?$")

    fun sanitizeAnswerDisplayText(raw: String): String {
        var cleaned = raw.replace("\r\n", "\n").trim()
        cleaned = cleaned.replace(JSON_FENCE_REGEX, "").trim()
        cleaned = cleaned.replace(TRAILING_JSON_OBJECT_REGEX, "").trim()
        cleaned = ScholarlyTextSanitizer.stripEmbeddedJsonBlobs(cleaned)
        if (cleaned.startsWith("{") && (cleaned.contains("\"claims\"") || cleaned.contains("\"selected_reference_ids\"") || cleaned.contains("\"headings\""))) {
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

    private fun parseTableCells(line: String): List<String> =
        line.trim()
            .removePrefix("|")
            .removeSuffix("|")
            .split("|")
            .map { it.trim() }

    private fun isTableRowCandidate(line: String): Boolean {
        val trimmed = line.trim()
        return trimmed.count { it == '|' } >= 2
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

        val lines = sanitized.lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            val nextLine = lines.getOrNull(i + 1)?.trim().orEmpty()

            // Native Markdown Table Detection (Header + Separator + Rows)
            if (isTableRowCandidate(line) && nextLine.isNotEmpty() && TABLE_SEPARATOR_REGEX.matches(nextLine)) {
                flushParagraph()
                val headers = parseTableCells(line)
                val rows = mutableListOf<List<String>>()
                i += 2
                while (i < lines.size) {
                    val rowLine = lines[i].trim()
                    if (!isTableRowCandidate(rowLine)) break
                    val cells = parseTableCells(rowLine)
                    if (cells.isNotEmpty()) {
                        val normalizedRow = List(headers.size) { idx -> cells.getOrElse(idx) { "—" } }
                        rows.add(normalizedRow)
                    }
                    i++
                }
                if (headers.isNotEmpty() && rows.isNotEmpty()) {
                    blocks.add(AnswerBlock.Table(headers = headers, rows = rows))
                }
                continue
            }

            when {
                line.isEmpty() -> {
                    flushParagraph()
                }
                line.startsWith("#### ") -> {
                    flushParagraph()
                    blocks.add(AnswerBlock.Heading3(line.removePrefix("#### ").trim()))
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
            i++
        }
        flushParagraph()
        return blocks
    }
}

private val CITATION_NUM_REGEX = Regex("""\[(\d+)]""")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StructuredScholarlyAnswerBody(
    markdownText: String,
    modifier: Modifier = Modifier,
    claims: List<CitationClaim> = emptyList(),
    onCitationClick: ((Int) -> Unit)? = null,
    onOpenClaimInReader: ((LibraryPassage) -> Unit)? = null
) {
    val context = LocalContext.current
    val arabicFontSp = LocalArabicFontSizeSp.current
    val blocks = remember(markdownText) { StructuredAnswerFormatter.parseBlocks(markdownText) }
    val claimMap = remember(claims) { claims.associateBy { it.citationNumber } }
    val renderedInlineClaims = remember(markdownText, claims) { mutableSetOf<Int>() }
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val codeBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    val openUrl: (String) -> Unit = { url ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    fun inlineCitationsFor(text: String): List<CitationClaim> {
        if (claimMap.isEmpty()) return emptyList()
        return CITATION_NUM_REGEX.findAll(text)
            .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
            .distinct()
            .filter { it in claimMap && renderedInlineClaims.add(it) }
            .mapNotNull { claimMap[it] }
            .toList()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        blocks.forEachIndexed { idx, block ->
            when (block) {
                is AnswerBlock.Heading2 -> {
                    if (idx > 0) Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = formatInlineRichText(block.text, primaryColor, secondaryColor, codeBg, openUrl, onCitationClick),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = primaryColor,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                }

                is AnswerBlock.Heading3 -> {
                    if (idx > 0) Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatInlineRichText(block.text, primaryColor, secondaryColor, codeBg, openUrl, onCitationClick),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = primaryColor,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is AnswerBlock.Table -> {
                    ScholarlyComparisonTable(
                        headers = block.headers,
                        rows = block.rows,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        codeBg = codeBg,
                        onOpenUrl = openUrl,
                        onCitationClick = onCitationClick
                    )
                }

                is AnswerBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 2.dp),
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
                                    .padding(top = 10.dp, end = 10.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(primaryColor.copy(alpha = 0.85f))
                            )
                        }
                        Text(
                            text = formatInlineRichText(block.text, primaryColor, secondaryColor, codeBg, openUrl, onCitationClick),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                lineHeight = MaterialTheme.typography.bodyLarge.fontSize * 1.78f
                            ),
                            color = onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val inlineClaims = inlineCitationsFor(block.text)
                    if (inlineClaims.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(start = 14.dp, top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            inlineClaims.forEach { claim ->
                                InlineProseQuotation(
                                    claim = claim,
                                    arabicFontSp = arabicFontSp,
                                    onCitationClick = onCitationClick,
                                    onOpenInReader = onOpenClaimInReader,
                                    onOpenUrl = openUrl
                                )
                            }
                        }
                    }
                }

                is AnswerBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(GoldHighlight.copy(alpha = 0.8f))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = formatInlineRichText(block.text, primaryColor, secondaryColor, codeBg, openUrl, onCitationClick),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                lineHeight = MaterialTheme.typography.bodyLarge.fontSize * 1.78f
                            ),
                            color = onSurface.copy(alpha = 0.92f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val inlineClaims = inlineCitationsFor(block.text)
                    if (inlineClaims.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(start = 12.dp, top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            inlineClaims.forEach { claim ->
                                InlineProseQuotation(
                                    claim = claim,
                                    arabicFontSp = arabicFontSp,
                                    onCitationClick = onCitationClick,
                                    onOpenInReader = onOpenClaimInReader,
                                    onOpenUrl = openUrl
                                )
                            }
                        }
                    }
                }

                is AnswerBlock.Paragraph -> {
                    Text(
                        text = formatInlineRichText(block.text, primaryColor, secondaryColor, codeBg, openUrl, onCitationClick),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            lineHeight = MaterialTheme.typography.bodyLarge.fontSize * 1.8f
                        ),
                        color = onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val inlineClaims = inlineCitationsFor(block.text)
                    if (inlineClaims.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(start = 10.dp, top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            inlineClaims.forEach { claim ->
                                InlineProseQuotation(
                                    claim = claim,
                                    arabicFontSp = arabicFontSp,
                                    onCitationClick = onCitationClick,
                                    onOpenInReader = onOpenClaimInReader,
                                    onOpenUrl = openUrl
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quietly attach any remaining claims seamlessly inside the same prose column
        val unrenderedClaims = claims.sortedBy { it.citationNumber }
            .filter { it.citationNumber !in renderedInlineClaims }
        if (unrenderedClaims.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            unrenderedClaims.forEach { claim ->
                InlineProseQuotation(
                    claim = claim,
                    arabicFontSp = arabicFontSp,
                    onCitationClick = onCitationClick,
                    onOpenInReader = onOpenClaimInReader,
                    onOpenUrl = openUrl
                )
            }
        }
    }
}

/**
 * Seamless NotebookLM-style inline quotation nestled inside the unified essay prose.
 * Displays original Arabic text, concise Urdu translation, and a single clickable attribution line
 * with zero heavy card borders or button clutter breaking the reading flow.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineProseQuotation(
    claim: CitationClaim,
    arabicFontSp: Float,
    onCitationClick: ((Int) -> Unit)?,
    onOpenInReader: ((LibraryPassage) -> Unit)?,
    onOpenUrl: (String) -> Unit
) {
    val cleanPassage = remember(claim.passage) { ScholarlyTextSanitizer.sanitizePassage(claim.passage) }
    val (verifiedUrl, isExactPage) = remember(cleanPassage) {
        BookLinkSanitizer.resolveVerifiedBookOrPageUrl(
            source = cleanPassage.source,
            bookTitle = cleanPassage.bookTitle,
            fallbackUrl = cleanPassage.sourceUrl,
            volumeAndPage = cleanPassage.volumeAndPage
        )
    }
    val hasSpecificUrl = BookLinkSanitizer.hasSpecificBookOrArticlePath(verifiedUrl)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable { onCitationClick?.invoke(claim.citationNumber) }
            .padding(vertical = 4.dp)
            .testTag("inline_evidence_card_${claim.citationNumber}"),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .width(2.5.dp)
                .fillMaxHeight()
                .padding(vertical = 2.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(GoldHighlight.copy(alpha = 0.8f))
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (cleanPassage.arabicSnippet.isNotBlank()) {
                Text(
                    text = cleanPassage.arabicSnippet,
                    fontFamily = ArabicUthmanicFontFamily,
                    fontSize = (arabicFontSp + 0.5f).sp,
                    lineHeight = ((arabicFontSp + 0.5f) * 1.8f).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (cleanPassage.urduTranslation.isNotBlank()) {
                Text(
                    text = cleanPassage.urduTranslation,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = MaterialTheme.typography.bodyMedium.fontSize * 1.65f
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "[${claim.citationNumber}] ${cleanPassage.bookTitle} • ${cleanPassage.author} (${cleanPassage.volumeAndPage})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (onOpenInReader != null) {
                    Text(
                        text = "صفحہ کھولیں",
                        style = MaterialTheme.typography.labelMedium.copy(
                            textDecoration = TextDecoration.Underline,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.clickable { onOpenInReader(cleanPassage) }
                    )
                }
                if (hasSpecificUrl) {
                    Text(
                        text = if (isExactPage) "مطلوبہ لنک" else "کتاب کا لنک",
                        style = MaterialTheme.typography.labelMedium.copy(
                            textDecoration = TextDecoration.Underline
                        ),
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.clickable { onOpenUrl(verifiedUrl) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScholarlyComparisonTable(
    headers: List<String>,
    rows: List<List<String>>,
    primaryColor: androidx.compose.ui.graphics.Color,
    secondaryColor: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color,
    onOpenUrl: (String) -> Unit,
    onCitationClick: ((Int) -> Unit)? = null
) {
    val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val headerBg = MaterialTheme.colorScheme.primary
    val headerText = MaterialTheme.colorScheme.onPrimary
    val altRowBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    val evenRowBg = MaterialTheme.colorScheme.surface

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, outlineColor, RoundedCornerShape(14.dp))
            .horizontalScroll(rememberScrollState())
    ) {
        Column(modifier = Modifier.width(IntrinsicSize.Max)) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                headers.forEach { header ->
                    Text(
                        text = header.replace("**", ""),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = headerText,
                        modifier = Modifier
                            .widthIn(min = 116.dp, max = 210.dp)
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }

            // Data Rows
            rows.forEachIndexed { rIdx, rowCells ->
                val bg = if (rIdx % 2 == 0) evenRowBg else altRowBg
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    rowCells.forEach { cellText ->
                        Text(
                            text = formatInlineRichText(cellText, primaryColor, secondaryColor, codeBg, onOpenUrl, onCitationClick),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                lineHeight = MaterialTheme.typography.bodyMedium.fontSize * 1.55f
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .widthIn(min = 116.dp, max = 210.dp)
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        )
                    }
                }
                if (rIdx < rows.lastIndex) {
                    HorizontalDivider(color = outlineColor)
                }
            }
        }
    }
}

private val INLINE_TOKEN_REGEX = Regex(
    """(\*\*[^*]+\*\*|\*[^*\n]+\*|`[^`]+`|\[[^\]]+]\(https?://[^)]+\)|https?://\S+|\[\d+])"""
)

private fun formatInlineRichText(
    input: String,
    primaryColor: androidx.compose.ui.graphics.Color,
    secondaryColor: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color,
    onOpenUrl: (String) -> Unit,
    onCitationClick: ((Int) -> Unit)? = null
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
            token.startsWith("*") && token.endsWith("*") && token.length > 2 -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = secondaryColor))
                append(token.substring(1, token.length - 1))
                pop()
            }
            token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                pushStyle(
                    SpanStyle(
                        background = codeBg,
                        color = primaryColor,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                append(" ${token.substring(1, token.length - 1)} ")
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
                val citeNum = token.substring(1, token.length - 1).toIntOrNull()
                if (citeNum != null && onCitationClick != null) {
                    pushLink(
                        LinkAnnotation.Clickable(
                            tag = "citation_$citeNum",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = primaryColor,
                                    background = codeBg,
                                    fontWeight = FontWeight.Bold
                                )
                            ),
                            linkInteractionListener = { onCitationClick(citeNum) }
                        )
                    )
                    append(" $token ")
                    pop()
                } else {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primaryColor, background = codeBg))
                    append(" $token ")
                    pop()
                }
            }
            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < input.length) {
        append(input.substring(cursor))
    }
}
