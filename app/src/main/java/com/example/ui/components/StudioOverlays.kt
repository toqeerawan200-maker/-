package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.studio.AudioNarrationManager
import com.example.studio.AudioStudioState
import com.example.studio.VideoAspectFormat
import com.example.studio.VideoLectureGenerator
import com.example.ui.VideoStudioState
import com.example.ui.theme.ArabicUthmanicFontFamily
import com.example.ui.theme.DeepStudioCanvas
import com.example.ui.theme.GoldHighlight
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioStudioSheet(
    state: AudioStudioState,
    audioManager: AudioNarrationManager,
    onExportAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "آڈیو اور پوڈکاسٹ اسٹوڈیو",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(imageVector = Icons.Filled.Close, contentDescription = "بند کریں")
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.isGeneratingAudio) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = state.statusNote,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }

            // Inline Audio Player Controls
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = DeepStudioCanvas)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { audioManager.togglePlayPause() },
                            enabled = !state.isGeneratingAudio,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(GoldHighlight)
                                .testTag("audio_play_pause_button")
                        ) {
                            if (state.isGeneratingAudio) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp,
                                    color = DeepStudioCanvas
                                )
                            } else {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (state.isPlaying) "روکیں" else "چلائیں",
                                    tint = DeepStudioCanvas,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            val currentSeg = state.segments.getOrNull(state.currentSegmentIndex)
                            Text(
                                text = currentSeg?.label ?: "تحقیقی بیان",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentSeg?.citationRef ?: "",
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldHighlight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { state.playbackProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = GoldHighlight,
                        trackColor = Color.White.copy(alpha = 0.2f)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "رفتار:",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        listOf(1.0f to "1x", 1.25f to "1.25x", 1.5f to "1.5x").forEach { (speed, label) ->
                            FilterChip(
                                selected = state.playbackSpeed == speed,
                                onClick = { audioManager.setPlaybackSpeed(speed) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // Segments Script List
            Text(
                text = "آڈیو اسکرپٹ اور حوالہ جات",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            state.segments.forEach { seg ->
                val isCurrent = seg.index == state.currentSegmentIndex && state.isPlaying
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { audioManager.playSegment(seg.index) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isCurrent) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                    ),
                    border = if (isCurrent) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = seg.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = seg.textToSpeak,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            // Export & Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExportAudio,
                    enabled = !state.isExporting && !state.isGeneratingAudio,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("audio_download_button")
                ) {
                    if (state.isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("آڈیو ڈاؤن لوڈ کریں")
                }

                if (state.exportedFileUri != null) {
                    OutlinedButton(
                        onClick = {
                            val intent = audioManager.buildShareIntent(state.exportedFileUri)
                            context.startActivity(Intent.createChooser(intent, "آڈیو شیئر کریں"))
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(imageVector = Icons.Filled.Share, contentDescription = "شیئر کریں")
                    }
                }
            }
        }
    }
}

@Composable
fun VideoStudioDialog(
    state: VideoStudioState,
    audioState: AudioStudioState,
    videoGenerator: VideoLectureGenerator,
    onSelectFormat: (VideoAspectFormat) -> Unit,
    onSelectScene: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onExportVideo: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var slideProgress by remember(state.currentSceneIndex, state.isPreviewPlaying) {
        mutableFloatStateOf(0f)
    }
    val animatedSlideProgress by animateFloatAsState(
        targetValue = slideProgress,
        animationSpec = tween(durationMillis = 150, easing = LinearEasing),
        label = "slide_progress"
    )

    LaunchedEffect(state.isPreviewPlaying, state.currentSceneIndex, state.scenes.size) {
        if (state.isPreviewPlaying && state.scenes.isNotEmpty()) {
            slideProgress = 0f
            val steps = 40
            val stepDelay = 100L
            for (s in 1..steps) {
                delay(stepDelay)
                slideProgress = s / steps.toFloat()
            }
            val nextIdx = (state.currentSceneIndex + 1) % state.scenes.size
            onSelectScene(nextIdx)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler { onDismiss() }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ویڈیو لیکچر و شارٹس اسٹوڈیو",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "بند کریں")
                    }
                }

                // Aspect Ratio Selector (16:9 YouTube vs 9:16 Shorts)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VideoAspectFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = state.format == fmt,
                            onClick = { onSelectFormat(fmt) },
                            label = { Text(fmt.labelUrdu) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("format_${fmt.name}")
                        )
                    }
                }

                // Synced Voiceover Status Pill
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (audioState.isGeneratingAudio) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = audioState.statusNote,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Live Animated Preview Frame
                val activeScene = state.scenes.getOrNull(state.currentSceneIndex)
                val aspectRatio = if (state.format == VideoAspectFormat.YOUTUBE_16_9) 16f / 9f else 9f / 14f

                if (activeScene != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth(if (state.format == VideoAspectFormat.YOUTUBE_16_9) 1f else 0.72f)
                                .aspectRatio(aspectRatio)
                                .clickable { onTogglePlay() },
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(2.dp, GoldHighlight)
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AnimatedContent(
                                    targetState = activeScene,
                                    label = "video_slide_transition"
                                ) { scene ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color(0xFF092E23),
                                                        Color(0xFF0F4A39),
                                                        Color(0xFF072219)
                                                    )
                                                )
                                            )
                                            .padding(14.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = scene.headerTitle,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = GoldHighlight,
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${scene.index + 1}/${state.scenes.size}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White.copy(alpha = 0.8f)
                                                )
                                            }

                                            Surface(
                                                color = Color(0x1CFFFFFF),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Text(
                                                    text = scene.arabicText,
                                                    fontFamily = ArabicUthmanicFontFamily,
                                                    fontSize = if (state.format == VideoAspectFormat.YOUTUBE_16_9) 15.sp else 17.sp,
                                                    lineHeight = 26.sp,
                                                    color = Color.White,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(10.dp)
                                                )
                                            }

                                            Text(
                                                text = scene.urduExplanation,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color(0xFFEBE7DC),
                                                maxLines = if (state.format == VideoAspectFormat.YOUTUBE_16_9) 2 else 4,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Surface(
                                                    color = GoldHighlight,
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(
                                                        text = scene.citationBadge,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF0B2E22),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                                Surface(
                                                    color = Color(0xAA000000),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = scene.subtitleText,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Bottom Slide Progress Bar inside the Video Canvas
                                LinearProgressIndicator(
                                    progress = { animatedSlideProgress },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(4.dp),
                                    color = GoldHighlight,
                                    trackColor = Color.White.copy(alpha = 0.25f)
                                )
                            }
                        }
                    }
                }

                // Playback & Scene Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            val prev = (state.currentSceneIndex - 1).coerceAtLeast(0)
                            onSelectScene(prev)
                        },
                        enabled = state.currentSceneIndex > 0,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "پچھلی سلائیڈ")
                    }

                    OutlinedButton(onClick = onTogglePlay) {
                        Icon(
                            imageVector = if (state.isPreviewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (state.isPreviewPlaying) "روکیں" else "چلائیں")
                    }

                    IconButton(
                        onClick = {
                            val next = (state.currentSceneIndex + 1).coerceAtMost((state.scenes.size - 1).coerceAtLeast(0))
                            onSelectScene(next)
                        },
                        enabled = state.currentSceneIndex < state.scenes.lastIndex,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "اگلی سلائیڈ")
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.scenes.forEach { scene ->
                            FilterChip(
                                selected = scene.index == state.currentSceneIndex,
                                onClick = { onSelectScene(scene.index) },
                                label = { Text("${scene.index + 1}") }
                            )
                        }
                    }
                }

                // Export Status & Progress
                if (state.isExporting) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { state.exportProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "MP4 ویڈیو رینڈر ہو رہی ہے… ${(state.exportProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else if (!state.exportMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = state.exportMessage,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }

                // Export, Open & Share Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExportVideo,
                        enabled = !state.isExporting && state.scenes.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("video_export_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("MP4 ویڈیو ڈاؤن لوڈ کریں")
                    }

                    if (state.exportedUri != null) {
                        OutlinedButton(
                            onClick = {
                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(state.exportedUri, "video/mp4")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(viewIntent) }
                            },
                            modifier = Modifier.height(50.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.PlayCircle, contentDescription = "MP4 چلائیں")
                        }

                        OutlinedButton(
                            onClick = {
                                val intent = videoGenerator.buildShareIntent(state.exportedUri)
                                context.startActivity(Intent.createChooser(intent, "ویڈیو شیئر کریں"))
                            },
                            modifier = Modifier.height(50.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.Share, contentDescription = "شیئر کریں")
                        }
                    }
                }
            }
        }
    }
}
