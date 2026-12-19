package com.example.studio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.ResearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class VideoAspectFormat(
    val labelUrdu: String,
    val subtitleUrdu: String,
    val width: Int,
    val height: Int
) {
    YOUTUBE_16_9("یوٹیوب ویڈیو (16:9)", "افقی لیکچر فارمیٹ", 1280, 720),
    SHORTS_9_16("شارٹس / ریلز (9:16)", "عمودی مختصر ویڈیو", 720, 1280)
}

data class VideoSlideScene(
    val index: Int,
    val headerTitle: String,
    val arabicText: String,
    val urduExplanation: String,
    val citationBadge: String,
    val subtitleText: String,
    val durationSeconds: Int = 4
)

class VideoLectureGenerator(private val context: Context) {

    fun buildScenes(result: ResearchResult): List<VideoSlideScene> {
        if (!result.isFound) return emptyList()
        if (result.claims.isNotEmpty()) {
            return result.claims.mapIndexed { idx, claim ->
                val p = claim.passage
                VideoSlideScene(
                    index = idx,
                    headerTitle = "${p.source.urduName} • ${p.category.urduName} • حوالہ ${claim.citationNumber}",
                    arabicText = p.arabicSnippet,
                    urduExplanation = p.urduTranslation,
                    citationBadge = "${p.bookTitle} — ${p.author} (${p.volumeAndPage})",
                    subtitleText = p.urduTranslation.take(140) + if (p.urduTranslation.length > 140) "…" else "",
                    durationSeconds = 4
                )
            }
        }

        val cleanLines = result.unifiedAnswerUrdu.orEmpty()
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("---") }
        if (cleanLines.isEmpty()) return emptyList()

        val sections = mutableListOf<Pair<String, String>>()
        var currentTitle = "علمی و تحقیقی تجزیہ"
        val bodyBuf = StringBuilder()
        for (line in cleanLines) {
            if (line.startsWith("## ") || line.startsWith("### ")) {
                if (bodyBuf.isNotBlank()) {
                    sections.add(currentTitle to bodyBuf.toString().trim())
                    bodyBuf.clear()
                }
                currentTitle = line.removePrefix("### ").removePrefix("## ").trim()
            } else {
                val cleaned = line.removePrefix("- ").removePrefix("* ").replace("**", "")
                if (bodyBuf.isNotEmpty()) bodyBuf.append(' ')
                bodyBuf.append(cleaned)
            }
        }
        if (bodyBuf.isNotBlank()) {
            sections.add(currentTitle to bodyBuf.toString().trim())
        }

        return sections.take(6).mapIndexed { idx, (title, body) ->
            VideoSlideScene(
                index = idx,
                headerTitle = "الجامع علمی تجزیہ • $title",
                arabicText = result.query,
                urduExplanation = body.take(280),
                citationBadge = result.groundingWebLinks.firstOrNull()?.title ?: "تحقیقی و استدلالی موقف",
                subtitleText = body.take(140) + if (body.length > 140) "…" else "",
                durationSeconds = 4
            )
        }
    }

    suspend fun exportMp4Video(
        scenes: List<VideoSlideScene>,
        format: VideoAspectFormat,
        onProgress: (Float) -> Unit
    ): Result<Uri> = withContext(Dispatchers.IO) {
        if (scenes.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("ویڈیو سلائیڈز دستیاب نہیں"))
        }

        val studioDir = File(context.filesDir, "studio").apply { mkdirs() }
        val fileName = "AlJami_Lecture_${if (format == VideoAspectFormat.YOUTUBE_16_9) "16x9" else "9x16"}_${System.currentTimeMillis()}.mp4"
        val outFile = File(studioDir, fileName)

        val amiriTypeface = ResourcesCompat.getFont(context, R.font.amiri) ?: Typeface.SERIF
        val urduTypeface = ResourcesCompat.getFont(context, R.font.noto_naskh_arabic) ?: Typeface.DEFAULT

        val fps = 10
        val secondsPerSlide = 3
        val framesPerSlide = fps * secondsPerSlide
        val totalFrames = scenes.size * framesPerSlide

        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null

        val encodeResult = runCatching {
            val mediaFormat = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                format.width,
                format.height
            ).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            inputSurface = codec!!.createInputSurface()
            codec!!.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    codec!!.signalEndOfInputStream()
                }
                while (true) {
                    val outputIndex = codec!!.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer!!.addTrack(codec!!.outputFormat)
                            muxer!!.start()
                            muxerStarted = true
                        }
                    } else if (outputIndex >= 0) {
                        val encodedData = codec!!.getOutputBuffer(outputIndex)
                        if (encodedData != null && bufferInfo.size > 0 && muxerStarted &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer!!.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        codec!!.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }

            var frameCounter = 0
            scenes.forEachIndexed { sIdx, scene ->
                repeat(framesPerSlide) { localFrame ->
                    val canvas = inputSurface!!.lockCanvas(null)
                    try {
                        drawSlideFrame(
                            canvas = canvas,
                            scene = scene,
                            totalScenes = scenes.size,
                            width = format.width,
                            height = format.height,
                            progressInSlide = localFrame.toFloat() / framesPerSlide.toFloat(),
                            amiriTypeface = amiriTypeface,
                            urduTypeface = urduTypeface
                        )
                    } finally {
                        inputSurface!!.unlockCanvasAndPost(canvas)
                    }
                    drainEncoder(false)
                    frameCounter++
                    onProgress(frameCounter.toFloat() / totalFrames.toFloat())
                }
            }
            drainEncoder(true)
        }

        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { inputSurface?.release() }
        runCatching { muxer?.stop() }
        runCatching { muxer?.release() }

        if (encodeResult.isFailure) {
            return@withContext Result.failure(
                encodeResult.exceptionOrNull() ?: IllegalStateException("ویڈیو انکوڈنگ ناکام ہو گئی")
            )
        }

        val savedUri = saveVideoToGallery(outFile, fileName)
            ?: FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)

        Result.success(savedUri)
    }

    private fun drawSlideFrame(
        canvas: Canvas,
        scene: VideoSlideScene,
        totalScenes: Int,
        width: Int,
        height: Int,
        progressInSlide: Float,
        amiriTypeface: Typeface,
        urduTypeface: Typeface
    ) {
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.parseColor("#092E23"), Color.parseColor("#0F4A39"), Color.parseColor("#072219")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.parseColor("#D4AF37")
        }
        val margin = width * 0.045f
        canvas.drawRoundRect(
            RectF(margin, margin, width - margin, height - margin),
            24f, 24f, borderPaint
        )

        val isVertical = height > width
        val contentWidth = (width - margin * 3.2f).toInt().coerceAtLeast(200)
        val startX = (width - contentWidth) / 2f

        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4D576")
            textSize = if (isVertical) 30f else 26f
            typeface = urduTypeface
        }
        drawRtlText(canvas, scene.headerTitle, headerPaint, startX, margin + 28f, contentWidth)

        val arabicCardTop = margin + 96f
        val arabicCardHeight = if (isVertical) height * 0.29f else height * 0.30f
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14FFFFFF")
        }
        canvas.drawRoundRect(
            RectF(startX - 16f, arabicCardTop, startX + contentWidth + 16f, arabicCardTop + arabicCardHeight),
            20f, 20f, cardPaint
        )

        val arabicPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFDF7")
            textSize = if (isVertical) 38f else 33f
            typeface = amiriTypeface
        }
        drawRtlText(
            canvas,
            scene.arabicText,
            arabicPaint,
            startX,
            arabicCardTop + 26f,
            contentWidth
        )

        val urduPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EAE6DA")
            textSize = if (isVertical) 32f else 27f
            typeface = urduTypeface
        }
        val urduTop = arabicCardTop + arabicCardHeight + 34f
        drawRtlText(canvas, scene.urduExplanation, urduPaint, startX, urduTop, contentWidth)

        val badgeBottom = height - margin - 120f
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D4AF37")
        }
        canvas.drawRoundRect(
            RectF(startX, badgeBottom - 56f, startX + contentWidth, badgeBottom),
            16f, 16f, badgePaint
        )
        val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B2E22")
            textSize = if (isVertical) 26f else 23f
            typeface = Typeface.create(urduTypeface, Typeface.BOLD)
        }
        drawRtlText(canvas, scene.citationBadge, badgeTextPaint, startX + 12f, badgeBottom - 44f, contentWidth - 24)

        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (isVertical) 24f else 21f
            typeface = urduTypeface
        }
        drawRtlText(canvas, scene.subtitleText, subPaint, startX, badgeBottom + 16f, contentWidth)

        val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D4AF37")
        }
        val overallProgress = (scene.index + progressInSlide) / totalScenes.coerceAtLeast(1)
        canvas.drawRect(
            margin,
            height - margin - 8f,
            margin + (width - margin * 2f) * overallProgress.coerceIn(0f, 1f),
            height - margin,
            progressPaint
        )
    }

    private fun drawRtlText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        maxWidth: Int
    ) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(6f, 1.15f)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun saveVideoToGallery(sourceFile: File, displayName: String): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/AlBaheth")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        }
        return null
    }

    fun buildShareIntent(uri: Uri): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
