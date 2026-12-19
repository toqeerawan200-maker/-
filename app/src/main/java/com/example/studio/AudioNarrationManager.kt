package com.example.studio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.ai.AiRepository
import com.example.data.model.ResearchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.coroutines.resume

data class NarrationSegment(
    val index: Int,
    val label: String,
    val textToSpeak: String,
    val citationRef: String
)

data class AudioStudioState(
    val isGeneratingAudio: Boolean = false,
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isExporting: Boolean = false,
    val usingGeminiTts: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val currentSegmentIndex: Int = 0,
    val playbackProgress: Float = 0f,
    val durationMs: Int = 0,
    val positionMs: Int = 0,
    val segments: List<NarrationSegment> = emptyList(),
    val statusNote: String = "آڈیو اسٹوڈیو تیار ہو رہا ہے…",
    val errorMessage: String? = null,
    val exportedFileUri: Uri? = null,
    val exportedFileName: String? = null
)

class AudioNarrationManager(
    private val context: Context,
    private val aiRepository: AiRepository,
    private val scope: CoroutineScope
) {
    companion object {
        private const val TAG = "AudioNarrationManager"
    }

    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var generatedWavFile: File? = null
    private var progressJob: Job? = null
    private var generationJob: Job? = null

    private val _state = MutableStateFlow(AudioStudioState())
    val state: StateFlow<AudioStudioState> = _state.asStateFlow()

    fun buildSegments(result: ResearchResult): List<NarrationSegment> {
        if (!result.isFound) return emptyList()
        val list = mutableListOf<NarrationSegment>()
        list.add(
            NarrationSegment(
                index = 0,
                label = "تحقیقی تعارف",
                textToSpeak = "تحقیقی سوال: ${result.query}۔",
                citationRef = "الجامع علمی خلاصہ"
            )
        )
        if (result.claims.isNotEmpty()) {
            result.claims.forEachIndexed { idx, claim ->
                val p = claim.passage
                val speech = "حوالہ نمبر ${claim.citationNumber}۔ کتاب: ${p.bookTitle}، مصنف: ${p.author}، ${p.volumeAndPage}۔ ${p.urduTranslation}"
                list.add(
                    NarrationSegment(
                        index = idx + 1,
                        label = "${p.bookTitle} (${p.volumeAndPage})",
                        textToSpeak = speech,
                        citationRef = "${p.bookTitle} • ${p.author} • ${p.volumeAndPage}"
                    )
                )
            }
        } else {
            val cleanEssay = result.unifiedAnswerUrdu.orEmpty()
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("[#*>`]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleanEssay.isNotBlank()) {
                val chunks = cleanEssay.chunked(380)
                chunks.forEachIndexed { idx, chunk ->
                    list.add(
                        NarrationSegment(
                            index = idx + 1,
                            label = "علمی تجزیہ (${idx + 1})",
                            textToSpeak = chunk,
                            citationRef = "علمی و تحقیقی تجزیہ"
                        )
                    )
                }
            }
        }
        return list
    }

    fun prepareAndStart(result: ResearchResult, autoPlay: Boolean = true) {
        stop()
        generationJob?.cancel()
        generatedWavFile = null

        val segments = buildSegments(result)
        if (segments.isEmpty()) return

        _state.value = AudioStudioState(
            isGeneratingAudio = true,
            segments = segments,
            statusNote = "Gemini TTS کے ذریعے قدرتی اردو و عربی آڈیو تیار کی جا رہی ہے…"
        )

        generationJob = scope.launch {
            val combinedScript = segments.joinToString(separator = " ۔ ") { it.textToSpeak }
            val pcmResult = aiRepository.synthesizeTtsPcm(combinedScript)
            pcmResult.fold(
                onSuccess = { pcmBytes ->
                    val studioDir = File(context.filesDir, "studio").apply { mkdirs() }
                    val wavFile = File(studioDir, "gemini_narration_${System.currentTimeMillis()}.wav")
                    withContext(Dispatchers.IO) {
                        writePcmAsWav(pcmBytes, wavFile, sampleRate = 24000)
                    }
                    generatedWavFile = wavFile
                    _state.value = _state.value.copy(
                        isGeneratingAudio = false,
                        isReady = true,
                        usingGeminiTts = true,
                        errorMessage = null,
                        statusNote = "لائیو Firebase AI Gemini TTS اردو آواز تیار ہے"
                    )
                    if (autoPlay) {
                        playWavFile(wavFile)
                    }
                    return@launch
                },
                onFailure = { err ->
                    Log.w(TAG, "Gemini TTS failed, falling back to Android TextToSpeech", err)
                    _state.value = _state.value.copy(
                        statusNote = "ڈیوائس TTS پر منتقل کیا جا رہا ہے (${err.localizedMessage ?: "نیٹ ورک"})…"
                    )
                }
            )

            // Fallback to native Android TextToSpeech engine
            ensureDeviceTtsInitialized { success ->
                _state.value = _state.value.copy(
                    isGeneratingAudio = false,
                    isReady = success,
                    usingGeminiTts = false,
                    errorMessage = if (!success) "اس ڈیوائس پر TTS آواز دستیاب نہیں ہے۔" else null
                )
                if (success && autoPlay) {
                    speakSegmentOnDeviceTts(0)
                }
            }
        }
    }

    private fun playWavFile(file: File, seekToMs: Int = 0) {
        releaseMediaPlayer()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    playbackParams = PlaybackParams().setSpeed(_state.value.playbackSpeed)
                }
                if (seekToMs > 0 && seekToMs < duration) {
                    seekTo(seekToMs)
                }
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        playbackProgress = 1f,
                        positionMs = duration,
                        currentSegmentIndex = (_state.value.segments.lastIndex).coerceAtLeast(0),
                        statusNote = "مکمل آڈیو بیان سنایا جا چکا ہے"
                    )
                }
                start()
            }
            mediaPlayer = mp
            _state.value = _state.value.copy(
                isPlaying = true,
                durationMs = mp.duration.coerceAtLeast(1),
                statusNote = "لائیو Gemini TTS آڈیو بیان جاری ہے…"
            )
            startMediaProgressTicker()
        } catch (e: Exception) {
            Log.e(TAG, "MediaPlayer failed", e)
            _state.value = _state.value.copy(
                isPlaying = false,
                errorMessage = "آڈیو چلانے میں خرابی: ${e.localizedMessage}"
            )
        }
    }

    private fun startMediaProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && _state.value.isPlaying) {
                    val dur = mp.duration.coerceAtLeast(1)
                    val pos = mp.currentPosition.coerceIn(0, dur)
                    val progress = pos.toFloat() / dur.toFloat()
                    val segCount = _state.value.segments.size.coerceAtLeast(1)
                    val estimatedSeg = (progress * segCount).toInt().coerceIn(0, segCount - 1)
                    _state.value = _state.value.copy(
                        playbackProgress = progress,
                        durationMs = dur,
                        positionMs = pos,
                        currentSegmentIndex = estimatedSeg
                    )
                }
                delay(200L)
            }
        }
    }

    private fun ensureDeviceTtsInitialized(onReady: (Boolean) -> Unit) {
        if (tts != null && _state.value.isReady) {
            onReady(true)
            return
        }
        tts?.shutdown()
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                val chosenLocale = selectBestLocale(engine)
                val note = when (chosenLocale.language) {
                    "ur" -> "ڈیوائس اردو آواز فعال ہے"
                    "ar" -> "ڈیوائس عربی معاون آواز فعال ہے"
                    else -> "سسٹم TTS آواز فعال ہے"
                }
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val idx = utteranceId?.removePrefix("seg_")?.toIntOrNull() ?: return
                        val total = _state.value.segments.size.coerceAtLeast(1)
                        _state.value = _state.value.copy(
                            isPlaying = true,
                            currentSegmentIndex = idx,
                            playbackProgress = (idx + 1).toFloat() / total.toFloat()
                        )
                    }

                    override fun onDone(utteranceId: String?) {
                        val idx = utteranceId?.removePrefix("seg_")?.toIntOrNull() ?: return
                        val total = _state.value.segments.size
                        if (idx + 1 >= total) {
                            _state.value = _state.value.copy(
                                isPlaying = false,
                                playbackProgress = 1f,
                                statusNote = "مکمل آڈیو بیان سنایا جا چکا ہے"
                            )
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            statusNote = "آڈیو چلانے میں دشواری پیش آئی"
                        )
                    }
                })
                _state.value = _state.value.copy(isReady = true, statusNote = note)
                onReady(true)
            } else {
                onReady(false)
            }
        }
    }

    private fun selectBestLocale(engine: TextToSpeech?): Locale {
        if (engine == null) return Locale.getDefault()
        val candidates = listOf(
            Locale("ur", "PK"),
            Locale("ur"),
            Locale("ar", "SA"),
            Locale("ar"),
            Locale.getDefault()
        )
        for (locale in candidates) {
            val res = engine.setLanguage(locale)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                return locale
            }
        }
        return Locale.getDefault()
    }

    fun togglePlayPause() {
        val current = _state.value
        if (current.isGeneratingAudio || current.segments.isEmpty()) return

        val wav = generatedWavFile
        if (current.usingGeminiTts && wav != null && wav.exists()) {
            val mp = mediaPlayer
            if (mp != null) {
                if (mp.isPlaying) {
                    mp.pause()
                    _state.value = current.copy(isPlaying = false, statusNote = "آڈیو روک دیا گیا")
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        mp.playbackParams = PlaybackParams().setSpeed(current.playbackSpeed)
                    }
                    mp.start()
                    _state.value = current.copy(isPlaying = true, statusNote = "لائیو Gemini TTS آڈیو بیان جاری ہے…")
                    startMediaProgressTicker()
                }
            } else {
                playWavFile(wav)
            }
            return
        }

        if (current.isPlaying) {
            tts?.stop()
            _state.value = current.copy(isPlaying = false, statusNote = "آڈیو روک دیا گیا")
        } else {
            ensureDeviceTtsInitialized { ready ->
                if (ready) speakSegmentOnDeviceTts(current.currentSegmentIndex)
            }
        }
    }

    fun playSegment(index: Int) {
        val current = _state.value
        if (index !in current.segments.indices) return

        val wav = generatedWavFile
        if (current.usingGeminiTts && wav != null && wav.exists()) {
            val ratio = index.toFloat() / current.segments.size.coerceAtLeast(1).toFloat()
            val targetMs = (current.durationMs * ratio).toInt()
            val mp = mediaPlayer
            if (mp != null) {
                mp.seekTo(targetMs)
                if (!mp.isPlaying) mp.start()
                _state.value = current.copy(isPlaying = true, currentSegmentIndex = index)
                startMediaProgressTicker()
            } else {
                playWavFile(wav, seekToMs = targetMs)
            }
            return
        }

        ensureDeviceTtsInitialized { ready ->
            if (ready) speakSegmentOnDeviceTts(index)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val current = _state.value
        _state.value = current.copy(playbackSpeed = speed)
        val mp = mediaPlayer
        if (current.usingGeminiTts && mp != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val wasPlaying = mp.isPlaying
                mp.playbackParams = PlaybackParams().setSpeed(speed)
                if (!wasPlaying) mp.pause()
            }
            return
        }
        tts?.setSpeechRate(speed)
        if (current.isPlaying) {
            speakSegmentOnDeviceTts(current.currentSegmentIndex)
        }
    }

    private fun speakSegmentOnDeviceTts(startIndex: Int) {
        val engine = tts ?: return
        val segments = _state.value.segments
        if (startIndex !in segments.indices) return

        engine.setSpeechRate(_state.value.playbackSpeed)
        engine.stop()
        _state.value = _state.value.copy(
            isPlaying = true,
            currentSegmentIndex = startIndex,
            statusNote = "حوالہ جات کے ساتھ آڈیو بیان جاری ہے…"
        )
        for (i in startIndex until segments.size) {
            val queueMode = if (i == startIndex) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(segments[i].textToSpeak, queueMode, Bundle(), "seg_$i")
        }
    }

    suspend fun exportAudioFile(): Result<Uri> = withContext(Dispatchers.IO) {
        val segments = _state.value.segments
        if (segments.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("کوئی آڈیو مواد موجود نہیں"))
        }
        _state.value = _state.value.copy(
            isExporting = true,
            statusNote = "آڈیو فائل محفوظ کی جا رہی ہے…"
        )

        val studioDir = File(context.filesDir, "studio").apply { mkdirs() }
        val fileName = "AlBaheth_Audio_${System.currentTimeMillis()}.wav"
        val outFile = File(studioDir, fileName)

        val existingGeminiWav = generatedWavFile
        if (existingGeminiWav != null && existingGeminiWav.exists() && existingGeminiWav.length() > 128L) {
            existingGeminiWav.copyTo(outFile, overwrite = true)
        } else {
            val combinedScript = segments.joinToString(separator = " ۔ ") { it.textToSpeak }
            val synthesizedViaTts = synthesizeViaDeviceTts(combinedScript, outFile)
            if (!synthesizedViaTts || !outFile.exists() || outFile.length() < 128L) {
                _state.value = _state.value.copy(
                    isExporting = false,
                    statusNote = "آڈیو فائل محفوظ کرنے کے لیے Firebase AI یا ڈیوائس TTS وائس درکار ہے۔"
                )
                return@withContext Result.failure(IllegalStateException("کوئی آڈیو انجن دستیاب نہیں"))
            }
        }

        val savedUri = saveFileToDownloads(outFile, fileName, "audio/wav")
            ?: FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)

        _state.value = _state.value.copy(
            isExporting = false,
            exportedFileUri = savedUri,
            exportedFileName = fileName,
            statusNote = "آڈیو فائل محفوظ ہو گئی: $fileName"
        )
        Result.success(savedUri)
    }

    private suspend fun synthesizeViaDeviceTts(text: String, outFile: File): Boolean {
        val engine = tts ?: return false
        if (!_state.value.isReady) return false

        return suspendCancellableCoroutine { cont ->
            val utteranceId = "export_${System.currentTimeMillis()}"
            engine.setSpeechRate(_state.value.playbackSpeed)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(true)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(false)
                }
            })
            val result = engine.synthesizeToFile(text.take(3500), Bundle(), outFile, utteranceId)
            if (result != TextToSpeech.SUCCESS && cont.isActive) {
                cont.resume(false)
            }
        }
    }

    private fun writePcmAsWav(pcmData: ByteArray, outFile: File, sampleRate: Int) {
        val dataSize = pcmData.size
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(1) // Mono
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray())
        header.putInt(dataSize)

        FileOutputStream(outFile).use { fos ->
            fos.write(header.array())
            fos.write(pcmData)
        }
    }

    private fun saveFileToDownloads(sourceFile: File, displayName: String, mimeType: String): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AlBaheth")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        }
        return null
    }

    fun buildShareIntent(uri: Uri): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "audio/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun releaseMediaPlayer() {
        progressJob?.cancel()
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }

    fun stop() {
        generationJob?.cancel()
        releaseMediaPlayer()
        tts?.stop()
        _state.value = _state.value.copy(isPlaying = false, isGeneratingAudio = false)
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
    }
}
