package com.example.studio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.model.StudioInfographicData
import com.example.data.model.StudioVisualTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a crisp high-resolution RTL Infographic PNG card honoring the selected StudioVisualTheme
 * and layout (comparison, flow, pillars, timeline), and shares it via FileProvider.
 */
class InfographicExporter(private val context: Context) {

    suspend fun exportInfographicPng(data: StudioInfographicData): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val theme = StudioVisualTheme.fromId(data.themeId)
            val width = 1080
            val height = 1350
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val bgPrimary = theme.bgStartArgb.toInt()
            val bgSecondary = theme.bgEndArgb.toInt()
            val accentColor = theme.accentArgb.toInt()
            val cardBg = theme.cardBgArgb.toInt()
            val onBg = theme.onBgArgb.toInt()
            val onCard = theme.onCardArgb.toInt()
            val onCardMuted = theme.onCardMutedArgb.toInt()
            val pillBg = theme.pillBgArgb.toInt()

            val canvasBg = if (theme.isDark) Color.parseColor("#FAF8F2") else Color.parseColor("#FFFFFF")
            canvas.drawColor(canvasBg)

            // Outer hairline accent frame
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = accentColor
                strokeWidth = 4f
            }
            canvas.drawRoundRect(RectF(28f, 28f, width - 28f, height - 28f), 28f, 28f, framePaint)

            // Header gradient banner
            val headerRect = RectF(44f, 44f, width - 44f, 260f)
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 44f, width.toFloat(), 260f,
                    bgPrimary,
                    bgSecondary,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(headerRect, 24f, 24f, headerPaint)

            val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                textSize = 26f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val layoutLabel = when (data.layoutType) {
                "flow" -> "تحقیقی فلو چارٹ • الجامع"
                "pillars" -> "کلیدی علمی ستون • الجامع"
                "timeline" -> "تاریخی و علمی ٹائم لائن • الجامع"
                else -> "تقابلی انفوگرافک • الجامع"
            }
            canvas.drawText(layoutLabel, width / 2f, 98f, badgePaint)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = onBg
                textSize = 46f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            drawRtlWrappedText(
                canvas = canvas,
                text = data.title.ifBlank { "تحقیقی انفوگرافک" },
                paint = titlePaint,
                left = 76f,
                top = 114f,
                maxWidth = width - 152,
                alignment = Layout.Alignment.ALIGN_CENTER,
                maxLines = 2
            )

            if (data.subtitle.isNotBlank()) {
                val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (theme.isDark) Color.parseColor("#E6EDE9") else onCardMuted
                    textSize = 26f
                }
                drawRtlWrappedText(
                    canvas = canvas,
                    text = data.subtitle,
                    paint = subPaint,
                    left = 76f,
                    top = 205f,
                    maxWidth = width - 152,
                    alignment = Layout.Alignment.ALIGN_CENTER,
                    maxLines = 1
                )
            }

            // Nodes area
            val nodes = data.nodes.take(6)
            val areaTop = 290f
            val areaBottom = 1140f
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cardBg
                style = Paint.Style.FILL
            }
            val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(95, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }
            val accentPill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pillBg
            }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
            }

            val isTwoColumn = data.layoutType == "comparison" && nodes.size >= 4
            val nodeCount = nodes.size.coerceAtLeast(1)

            when {
                isTwoColumn -> {
                    val cols = 2
                    val rows = (nodes.size + 1) / 2
                    val gapX = 24f
                    val gapY = 24f
                    val cardWidth = (width - 104f - gapX) / cols
                    val cardHeight = ((areaBottom - areaTop) - gapY * (rows - 1)) / rows
                    nodes.forEachIndexed { idx, node ->
                        val r = idx / 2
                        val c = if (idx % 2 == 0) 1 else 0 // RTL placement
                        val left = 52f + c * (cardWidth + gapX)
                        val top = areaTop + r * (cardHeight + gapY)
                        drawNodeCard(
                            canvas = canvas,
                            rect = RectF(left, top, left + cardWidth, top + cardHeight),
                            index = idx + 1,
                            title = node.title,
                            subtitle = node.subtitle,
                            badge = node.badge,
                            detail = node.detail,
                            cardPaint = cardPaint,
                            cardBorder = cardBorder,
                            accentPill = accentPill,
                            accentPaint = accentPaint,
                            headingColor = onCard,
                            bodyColor = onCardMuted
                        )
                    }
                }
                data.layoutType == "timeline" -> {
                    val railX = width - 92f
                    val gapY = 20f
                    val cardHeight = ((areaBottom - areaTop) - gapY * (nodeCount - 1)) / nodeCount
                    val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = accentColor
                        strokeWidth = 6f
                    }
                    canvas.drawLine(railX, areaTop + 34f, railX, areaBottom - 34f, railPaint)
                    nodes.forEachIndexed { idx, node ->
                        val top = areaTop + idx * (cardHeight + gapY)
                        val rect = RectF(52f, top, railX - 38f, top + cardHeight)
                        canvas.drawCircle(railX, top + cardHeight / 2f, 18f, accentPaint)
                        drawNodeCard(
                            canvas = canvas,
                            rect = rect,
                            index = idx + 1,
                            title = node.title,
                            subtitle = node.subtitle,
                            badge = node.badge,
                            detail = node.detail,
                            cardPaint = cardPaint,
                            cardBorder = cardBorder,
                            accentPill = accentPill,
                            accentPaint = accentPaint,
                            headingColor = onCard,
                            bodyColor = onCardMuted
                        )
                    }
                }
                else -> {
                    val gapY = 20f
                    val cardHeight = ((areaBottom - areaTop) - gapY * (nodeCount - 1)) / nodeCount
                    nodes.forEachIndexed { idx, node ->
                        val top = areaTop + idx * (cardHeight + gapY)
                        val rect = RectF(52f, top, width - 52f, top + cardHeight)
                        drawNodeCard(
                            canvas = canvas,
                            rect = rect,
                            index = idx + 1,
                            title = node.title,
                            subtitle = node.subtitle,
                            badge = node.badge,
                            detail = node.detail,
                            cardPaint = cardPaint,
                            cardBorder = cardBorder,
                            accentPill = accentPill,
                            accentPaint = accentPaint,
                            headingColor = onCard,
                            bodyColor = onCardMuted
                        )
                        if (data.layoutType == "flow" && idx < nodes.lastIndex) {
                            val cx = width / 2f
                            canvas.drawLine(cx, rect.bottom + 2f, cx, rect.bottom + gapY - 2f, accentPaint.apply {
                                strokeWidth = 4f
                            })
                        }
                    }
                }
            }

            // Key Takeaway footer box
            val footerRect = RectF(52f, 1168f, width - 52f, 1298f)
            val footerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (theme.isDark) Color.parseColor("#FFF8E1") else pillBg
            }
            canvas.drawRoundRect(footerRect, 20f, 20f, footerBg)
            canvas.drawRoundRect(footerRect, 20f, 20f, framePaint.apply { strokeWidth = 2.5f })

            val takeawayLabel = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = onCard
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            drawRtlWrappedText(
                canvas = canvas,
                text = "خلاصہ: ${data.keyTakeaway.ifBlank { "منتخب سورسز پر مبنی علمی و تحقیقی نقشہ" }}",
                paint = takeawayLabel,
                left = footerRect.left + 26f,
                top = footerRect.top + 26f,
                maxWidth = (footerRect.width() - 52f).toInt(),
                alignment = Layout.Alignment.ALIGN_OPPOSITE,
                maxLines = 3
            )

            val outDir = File(context.cacheDir, "media").apply { mkdirs() }
            val outFile = File(outDir, "al_jami_infographic_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            bitmap.recycle()

            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
        }
    }

    fun sharePngUri(uri: Uri, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "انفوگرافک شیئر کریں").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    fun sharePlainText(text: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    private fun drawNodeCard(
        canvas: Canvas,
        rect: RectF,
        index: Int,
        title: String,
        subtitle: String,
        badge: String,
        detail: String,
        cardPaint: Paint,
        cardBorder: Paint,
        accentPill: Paint,
        accentPaint: Paint,
        headingColor: Int,
        bodyColor: Int
    ) {
        canvas.drawRoundRect(rect, 20f, 20f, cardPaint)
        canvas.drawRoundRect(rect, 20f, 20f, cardBorder)
        val stripe = RectF(rect.right - 10f, rect.top + 16f, rect.right - 2f, rect.bottom - 16f)
        canvas.drawRoundRect(stripe, 4f, 4f, accentPaint)

        val cx = rect.right - 46f
        val cy = rect.top + 42f
        canvas.drawCircle(cx, cy, 22f, accentPill)
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = headingColor
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(index.toString(), cx, cy + 9f, numPaint)

        val textMaxWidth = (rect.width() - 106f).toInt().coerceAtLeast(100)
        val nodeTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = headingColor
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleText = if (badge.isNotBlank()) "$title — $badge" else title
        drawRtlWrappedText(
            canvas = canvas,
            text = titleText,
            paint = nodeTitlePaint,
            left = rect.left + 22f,
            top = rect.top + 22f,
            maxWidth = textMaxWidth,
            alignment = Layout.Alignment.ALIGN_OPPOSITE,
            maxLines = 2
        )

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bodyColor
            textSize = 23f
        }
        val combinedBody = listOf(subtitle, detail).filter { it.isNotBlank() }.joinToString(" • ")
        if (combinedBody.isNotBlank()) {
            drawRtlWrappedText(
                canvas = canvas,
                text = combinedBody,
                paint = bodyPaint,
                left = rect.left + 22f,
                top = rect.top + 74f,
                maxWidth = (rect.width() - 48f).toInt().coerceAtLeast(100),
                alignment = Layout.Alignment.ALIGN_OPPOSITE,
                maxLines = 4
            )
        }
    }

    private fun drawRtlWrappedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        left: Float,
        top: Float,
        maxWidth: Int,
        alignment: Layout.Alignment,
        maxLines: Int
    ) {
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(40))
            .setAlignment(alignment)
            .setMaxLines(maxLines)
            .setLineSpacing(6f, 1.1f)
            .build()
        canvas.save()
        canvas.translate(left, top)
        builder.draw(canvas)
        canvas.restore()
    }
}
