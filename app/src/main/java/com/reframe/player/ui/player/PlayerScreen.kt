@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.reframe.player.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioManager
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reframe.player.data.SeekPreviewLoader
import com.reframe.player.data.model.VideoItem
import com.reframe.player.data.model.formatDuration
import com.reframe.player.domain.ContentBounds
import com.reframe.player.domain.LayoutMode
import com.reframe.player.domain.LayoutPlan
import com.reframe.player.player.AdaptivePlayerView
import com.reframe.player.player.PlayerUiState
import com.reframe.player.player.PlayerViewModel
import com.reframe.player.player.SmartLayoutSheet
import com.reframe.player.player.VideoInfoSheet
import com.reframe.player.ui.components.icon
import com.reframe.player.ui.components.shortTitle
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

private enum class HudKind { SEEK, SEEK_PREVIEW, BRIGHTNESS, VOLUME, PLAY_STATE }

private data class PlayerHud(
    val kind: HudKind,
    val label: String,
    val progress: Float? = null,
    val icon: ImageVector? = null,
    val secondary: String? = null,
    /** When set, the HUD also shows a preview frame at this position. */
    val previewMs: Long? = null,
)

private enum class DragMode { SEEK, BRIGHTNESS, VOLUME }

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val layoutMode by viewModel.layoutMode.collectAsStateWithLifecycle()
    val rotationOverride by viewModel.rotationOverride.collectAsStateWithLifecycle()
    val analysis by viewModel.analysis.collectAsStateWithLifecycle()
    val isAnalyzing by viewModel.isAnalyzing.collectAsStateWithLifecycle()
    val isReanalyzing by viewModel.isReanalyzing.collectAsStateWithLifecycle()
    val doubleTapEnabled by viewModel.doubleTapEnabled.collectAsStateWithLifecycle()
    val swipeEnabled by viewModel.swipeEnabled.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
    val previewLoader = remember(context) { SeekPreviewLoader(context) }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    val video = ui.video
    val bounds = analysis?.bounds ?: ContentBounds.FULL
    val videoAspect = ui.videoAspect ?: video?.aspect ?: (16f / 9f)

    var controlsVisible by remember { mutableStateOf(true) }
    var sheetOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var layoutMenuOpen by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf<LayoutPlan?>(null) }
    var hud by remember { mutableStateOf<PlayerHud?>(null) }
    var hudToken by remember { mutableIntStateOf(0) }
    var hudPreview by remember { mutableStateOf<Bitmap?>(null) }

    // Latest state for long-lived gesture coroutines (they must never read stale positions).
    val latestUi by rememberUpdatedState(ui)

    fun showHud(next: PlayerHud) {
        hud = next
        hudToken++
    }

    /** Applies a 0..1 volume fraction in 1 % steps, using ExoPlayer's gain for in-between levels. */
    fun applyVolume(fraction: Float) {
        val f = fraction.coerceIn(0f, 1f)
        if (f < 0.005f) {
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
            viewModel.setPlaybackVolume(1f)
            return
        }
        val scaled = f * maxVolume
        val level = ceil(scaled).toInt().coerceIn(1, maxVolume)
        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0) }
        viewModel.setPlaybackVolume((scaled / level).coerceIn(0f, 1f))
    }

    LaunchedEffect(video?.key) {
        plan = null
        controlsVisible = true
        speedMenuOpen = false
        layoutMenuOpen = false
        sheetOpen = false
        infoOpen = false
    }

    // Immersive playback, screen-on flag, orientation reset and progress save on leave.
    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        val initialBrightness = window?.attributes?.screenBrightness ?: -1f
        val initialOrientation = activity?.requestedOrientation
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
            viewModel.setPlaybackVolume(1f)
            previewLoader.release()
            window?.let { w ->
                val attrs = w.attributes
                attrs.screenBrightness = initialBrightness
                w.attributes = attrs
            }
            if (activity != null && initialOrientation != null) {
                activity.requestedOrientation = initialOrientation
            }
            viewModel.onLeaving()
        }
    }

    LaunchedEffect(
        ui.isPlaying,
        controlsVisible,
        sheetOpen,
        infoOpen,
        speedMenuOpen,
        layoutMenuOpen,
        ui.isEnded,
        ui.errorMessage,
    ) {
        if (ui.isPlaying && controlsVisible && !sheetOpen && !infoOpen && !speedMenuOpen && !layoutMenuOpen &&
            !ui.isEnded && ui.errorMessage == null
        ) {
            delay(3800L)
            controlsVisible = false
        }
    }
    LaunchedEffect(ui.isEnded) {
        if (ui.isEnded) controlsVisible = true
    }
    LaunchedEffect(ui.errorMessage) {
        if (ui.errorMessage != null) controlsVisible = true
    }
    LaunchedEffect(hudToken) {
        if (hud != null) {
            delay(950L)
            hud = null
        }
    }
    // Loads the preview frame shown inside the seek HUD while scrubbing across the picture.
    val hudPreviewBucket = hud?.previewMs?.let { it / 250L }
    LaunchedEffect(hudPreviewBucket, video?.key, analysis?.bounds, analysis?.failed) {
        val ms = hud?.previewMs ?: return@LaunchedEffect
        val item = video ?: return@LaunchedEffect
        val usableBounds = analysis?.takeIf { !it.failed }?.bounds?.takeIf { b -> !b.isFullFrame }
        previewLoader.peek(item, ms)?.let { hudPreview = cropFrameToBounds(it, usableBounds) }
        previewLoader.frame(item, ms)?.let { hudPreview = cropFrameToBounds(it, usableBounds) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // ------------------------------------------------------------------ video surface
        AndroidView(
            factory = { ctx -> AdaptivePlayerView(ctx) },
            update = { playerView ->
                playerView.onPlanChanged = { newPlan -> plan = newPlan }
                playerView.setPlayer(viewModel.playerForView())
                playerView.setLayout(
                    videoAspect = videoAspect,
                    bounds = bounds,
                    mode = layoutMode,
                    rotationOverride = rotationOverride,
                )
            },
            onRelease = { it.release() },
            modifier = Modifier.fillMaxSize(),
        )

        // ------------------------------------------------------------------ gestures
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(video?.key, doubleTapEnabled) {
                    val toggleControls: (androidx.compose.ui.geometry.Offset) -> Unit = { controlsVisible = !controlsVisible }
                    if (!doubleTapEnabled) {
                        detectTapGestures(onTap = toggleControls)
                    } else {
                        detectTapGestures(
                            onTap = toggleControls,
                            onDoubleTap = { offset ->
                                val current = latestUi
                                val width = size.width.toFloat()
                                val third = width / 3f
                                controlsVisible = true
                                when {
                                    offset.x < third -> {
                                        val step = seekStep(current)
                                        viewModel.seekBy(-step)
                                        showHud(
                                            PlayerHud(
                                                kind = HudKind.SEEK,
                                                label = "−${step / 1000}s",
                                                icon = if (step == 5_000L) Icons.Rounded.Replay5 else Icons.Rounded.Replay10,
                                            ),
                                        )
                                    }
                                    offset.x > width - third -> {
                                        val step = seekStep(current)
                                        viewModel.seekBy(step)
                                        showHud(
                                            PlayerHud(
                                                kind = HudKind.SEEK,
                                                label = "+${step / 1000}s",
                                                icon = if (step == 5_000L) Icons.Rounded.Forward5 else Icons.Rounded.Forward10,
                                            ),
                                        )
                                    }
                                    else -> {
                                        val wasPlaying = current.isPlaying
                                        viewModel.togglePlayPause()
                                        showHud(
                                            PlayerHud(
                                                kind = HudKind.PLAY_STATE,
                                                label = if (wasPlaying) "Paused" else "Playing",
                                                icon = if (wasPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            ),
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
                .pointerInput(video?.key, swipeEnabled) {
                    if (!swipeEnabled) return@pointerInput
                    var mode: DragMode? = null
                    var startX = 0f
                    var startPosition = 0L
                    var startVolumeFraction = 0f
                    var startBrightness = 0.5f
                    var previewPosition = 0L
                    var accumulatedX = 0f
                    var accumulatedY = 0f

                    detectDragGestures(
                        onDragStart = { offset ->
                            mode = null
                            startX = offset.x
                            startPosition = latestUi.positionMs
                            previewPosition = latestUi.positionMs
                            accumulatedX = 0f
                            accumulatedY = 0f
                            val streamVolume = runCatching {
                                audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            }.getOrDefault(0)
                            startVolumeFraction = (streamVolume.toFloat() / maxVolume) *
                                viewModel.currentPlaybackVolume()
                            val window = activity?.window
                            startBrightness = window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (mode == null) {
                                mode = when {
                                    abs(dragAmount.x) >= abs(dragAmount.y) -> DragMode.SEEK
                                    startX < size.width / 2f -> DragMode.BRIGHTNESS
                                    else -> DragMode.VOLUME
                                }
                            }
                            when (mode) {
                                DragMode.SEEK -> {
                                    accumulatedX += dragAmount.x
                                    val duration = latestUi.durationMs.coerceAtLeast(1L)
                                    val range = minOf(maxOf(duration, 10_000L), 120_000L)
                                    val delta = (accumulatedX / size.width.coerceAtLeast(1) * range).toLong()
                                    previewPosition = (startPosition + delta).coerceIn(0L, duration)
                                    showHud(
                                        PlayerHud(
                                            kind = HudKind.SEEK_PREVIEW,
                                            label = formatDuration(previewPosition),
                                            progress = previewPosition.toFloat() / duration,
                                            icon = Icons.Rounded.FastForward,
                                            secondary = "Release to seek",
                                            previewMs = previewPosition,
                                        ),
                                    )
                                }
                                DragMode.BRIGHTNESS -> {
                                    accumulatedY += dragAmount.y
                                    val delta = -accumulatedY / (size.height.coerceAtLeast(1) * SWIPE_RANGE)
                                    val value = quantizePercent(startBrightness + delta).coerceIn(0.01f, 1f)
                                    activity?.window?.let { w ->
                                        val attrs = w.attributes
                                        attrs.screenBrightness = value
                                        w.attributes = attrs
                                    }
                                    showHud(
                                        PlayerHud(
                                            kind = HudKind.BRIGHTNESS,
                                            label = "${(value * 100f).roundToInt()}%",
                                            progress = value,
                                            icon = Icons.Rounded.Brightness6,
                                            secondary = "Brightness",
                                        ),
                                    )
                                }
                                DragMode.VOLUME -> {
                                    accumulatedY += dragAmount.y
                                    val delta = -accumulatedY / (size.height.coerceAtLeast(1) * SWIPE_RANGE)
                                    val value = quantizePercent(startVolumeFraction + delta)
                                    applyVolume(value)
                                    showHud(
                                        PlayerHud(
                                            kind = HudKind.VOLUME,
                                            label = "${(value * 100f).roundToInt()}%",
                                            progress = value,
                                            icon = if (value <= 0.001f) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                            secondary = "Volume",
                                        ),
                                    )
                                }
                                null -> Unit
                            }
                        },
                        onDragEnd = {
                            if (mode == DragMode.SEEK) {
                                viewModel.seekTo(previewPosition)
                                showHud(
                                    PlayerHud(
                                        kind = HudKind.SEEK,
                                        label = formatDuration(previewPosition),
                                        icon = Icons.Rounded.FastForward,
                                    ),
                                )
                            }
                            mode = null
                        },
                        onDragCancel = {
                            mode = null
                            hud = null
                        },
                    )
                },
        )

        // ------------------------------------------------------------------ buffering
        if (ui.isBuffering && ui.errorMessage == null && video != null) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(52.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.22f),
                strokeWidth = 4.dp,
            )
        }

        // ------------------------------------------------------------------ error state
        val errorMessage = ui.errorMessage
        if (errorMessage != null) {
            PlaybackErrorCard(
                message = errorMessage,
                onRetry = viewModel::retry,
                onBack = onBack,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(28.dp),
            )
        }

        // ------------------------------------------------------------------ controls overlay
        AnimatedVisibility(
            visible = controlsVisible && errorMessage == null && video != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Scrims
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f)),
                            ),
                        ),
                )

                // Top bar. Uses the ignoring-visibility insets so hiding the system bars never
                // shifts the controls (and the list screen behind stays perfectly still).
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                        .displayCutoutPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerCircleButton(
                        icon = Icons.Rounded.ArrowBack,
                        contentDescription = "Back to library",
                        onClick = onBack,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video?.title ?: "Now playing",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = playerSubtitle(layoutMode, analysis, isAnalyzing, plan),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    PlayerCircleButton(
                        icon = Icons.Rounded.Info,
                        contentDescription = "Video details",
                        onClick = {
                            infoOpen = true
                            sheetOpen = false
                            speedMenuOpen = false
                            layoutMenuOpen = false
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    PlayerCircleButton(
                        icon = Icons.Rounded.ScreenRotation,
                        contentDescription = "Rotate screen",
                        onClick = { toggleScreenOrientation(activity) },
                    )
                }

                // Centre play / replay button when paused or ended (hidden while a HUD is showing).
                if (hud == null && !ui.isPlaying && !ui.isBuffering && !ui.isEnded) {
                    Surface(
                        onClick = {
                            viewModel.togglePlayPause()
                            controlsVisible = true
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.5f),
                        contentColor = Color.White,
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Box(modifier = Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                modifier = Modifier.size(42.dp),
                            )
                        }
                    }
                } else if (hud == null && ui.isEnded) {
                    Surface(
                        onClick = {
                            viewModel.replay()
                            controlsVisible = true
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White,
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Box(modifier = Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = "Replay",
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                }

                // Bottom controls
                PlayerBottomBar(
                    ui = ui,
                    layoutMode = layoutMode,
                    bounds = analysis?.takeIf { !it.failed }?.bounds,
                    speedMenuOpen = speedMenuOpen,
                    onSpeedMenuChange = { speedMenuOpen = it },
                    onSpeedSelected = { speed ->
                        viewModel.setSpeed(speed)
                        speedMenuOpen = false
                        controlsVisible = true
                    },
                    layoutMenuOpen = layoutMenuOpen,
                    onLayoutMenuChange = { layoutMenuOpen = it },
                    onLayoutSelected = { mode ->
                        viewModel.setLayoutMode(mode)
                        layoutMenuOpen = false
                        controlsVisible = true
                    },
                    onOpenOptions = {
                        layoutMenuOpen = false
                        sheetOpen = true
                        infoOpen = false
                        speedMenuOpen = false
                    },
                    onTogglePlay = {
                        viewModel.togglePlayPause()
                        controlsVisible = true
                    },
                    onPrevious = {
                        viewModel.previous()
                        controlsVisible = true
                    },
                    onNext = {
                        viewModel.next()
                        controlsVisible = true
                    },
                    onRandom = {
                        viewModel.playRandom()
                        controlsVisible = true
                    },
                    onSeek = { fraction ->
                        val duration = latestUi.durationMs
                        if (duration > 0L) viewModel.seekTo((fraction * duration).toLong())
                    },
                    previewLoader = previewLoader,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        // ------------------------------------------------------------------ HUD (topmost)
        PlayerHudOverlay(
            hud = hud,
            preview = hudPreview,
            modifier = Modifier.align(Alignment.Center),
        )
    }

    // ---------------------------------------------------------------------- Video details sheet
    if (infoOpen && video != null) {
        VideoInfoSheet(
            video = video,
            analysis = analysis,
            isAnalyzing = isAnalyzing,
            layoutMode = layoutMode,
            rotationOverride = rotationOverride,
            plan = plan,
            videoAspect = ui.videoAspect,
            positionMs = ui.positionMs,
            durationMs = ui.durationMs,
            onDismiss = { infoOpen = false },
        )
    }

    // ---------------------------------------------------------------------- Smart layout sheet
    if (sheetOpen && video != null) {
        SmartLayoutSheet(
            video = video,
            analysis = analysis,
            isAnalyzing = isAnalyzing,
            isReanalyzing = isReanalyzing,
            layoutMode = layoutMode,
            rotationOverride = rotationOverride,
            plan = plan,
            onModeSelected = viewModel::setLayoutMode,
            onRotationSelected = viewModel::setRotationOverride,
            onReanalyze = viewModel::reanalyze,
            onDismiss = { sheetOpen = false },
        )
    }
}

// ------------------------------------------------------------------------------------------------
// Controls
// ------------------------------------------------------------------------------------------------

@Composable
private fun PlayerBottomBar(
    ui: PlayerUiState,
    layoutMode: LayoutMode,
    bounds: ContentBounds?,
    speedMenuOpen: Boolean,
    onSpeedMenuChange: (Boolean) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    layoutMenuOpen: Boolean,
    onLayoutMenuChange: (Boolean) -> Unit,
    onLayoutSelected: (LayoutMode) -> Unit,
    onOpenOptions: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRandom: () -> Unit,
    onSeek: (Float) -> Unit,
    previewLoader: SeekPreviewLoader,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var scrubFraction by remember(ui.video?.key) { mutableStateOf<Float?>(null) }
    val fraction = (scrubFraction ?: ui.progressFraction).coerceIn(0f, 1f)
    val duration = ui.durationMs.coerceAtLeast(0L)
    val shownPosition = if (scrubFraction != null && duration > 0L) {
        (scrubFraction!! * duration).toLong()
    } else {
        ui.positionMs
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .displayCutoutPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
    ) {
        PlayerSeekBar(
            fraction = fraction,
            scrubbing = scrubFraction != null,
            positionMs = shownPosition,
            video = ui.video,
            bounds = bounds,
            previewLoader = previewLoader,
            onScrub = { scrubFraction = it },
            onScrubEnd = {
                scrubFraction?.let(onSeek)
                scrubFraction = null
            },
            onScrubCancel = { scrubFraction = null },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDuration(shownPosition),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
            )
            Text(
                text = formatDuration(duration),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.72f),
            )
        }

        // Layout quick menu: three modes + the options sheet, popping up right above the row.
        AnimatedVisibility(
            visible = layoutMenuOpen,
            enter = fadeIn(tween(140)) + slideInVertically(tween(180)) { it / 3 },
            exit = fadeOut(tween(120)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(PLAYER_CONTROL_GAP),
            ) {
                LayoutMode.entries.forEach { mode ->
                    LayoutMenuButton(
                        icon = mode.icon(),
                        label = mode.shortTitle(),
                        selected = mode == layoutMode,
                        onClick = { onLayoutSelected(mode) },
                        modifier = Modifier.weight(1f),
                    )
                }
                LayoutMenuButton(
                    icon = Icons.Rounded.Tune,
                    label = "Options",
                    selected = false,
                    onClick = onOpenOptions,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        // One consistent control row: every button is a 48dp circle with the same neutral fill and
        // every gap inside a cluster is 8dp. Transport sits on the left, secondary controls right.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(PLAYER_CONTROL_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerCircleButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous video",
                    enabled = ui.hasPrevious,
                    onClick = onPrevious,
                )
                Surface(
                    onClick = onTogglePlay,
                    shape = CircleShape,
                    color = colors.primary,
                    contentColor = colors.onPrimary,
                    modifier = Modifier.size(PLAYER_CONTROL_SIZE),
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                ui.isEnded -> Icons.Rounded.Replay
                                ui.isPlaying -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            },
                            contentDescription = when {
                                ui.isEnded -> "Replay"
                                ui.isPlaying -> "Pause"
                                else -> "Play"
                            },
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                PlayerCircleButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next video",
                    enabled = ui.hasNext,
                    onClick = onNext,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(PLAYER_CONTROL_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerCircleButton(
                    icon = Icons.Rounded.Casino,
                    contentDescription = "Play a random video",
                    enabled = ui.queue.size > 1,
                    onClick = onRandom,
                )
                SpeedButton(
                    speed = ui.speed,
                    expanded = speedMenuOpen,
                    onExpandedChange = onSpeedMenuChange,
                    onSelected = onSpeedSelected,
                )
                LayoutIconButton(
                    mode = layoutMode,
                    expanded = layoutMenuOpen,
                    onClick = { onLayoutMenuChange(!layoutMenuOpen) },
                )
            }
        }
    }
}

/** Shared size and gap for every button in the player's bottom control row. */
private val PLAYER_CONTROL_SIZE = 48.dp
private val PLAYER_CONTROL_GAP = 8.dp

/** Fraction of the screen height a full-range swipe covers; larger = finer control. */
private const val SWIPE_RANGE = 0.85f

@Composable
private fun PlayerCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.34f),
        contentColor = Color.White.copy(alpha = if (enabled) 1f else 0.32f),
        modifier = Modifier.size(PLAYER_CONTROL_SIZE),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** Playback-speed button: a 48dp circle with a speed glyph and the current value (e.g. "1×"). */
@Composable
private fun SpeedButton(
    speed: Float,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelected: (Float) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box {
        Surface(
            onClick = { onExpandedChange(!expanded) },
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.34f),
            contentColor = Color.White,
            modifier = Modifier.size(PLAYER_CONTROL_SIZE),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = formatSpeed(speed),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            shape = RoundedCornerShape(20.dp),
            containerColor = colors.surfaceContainerHigh,
        ) {
            SPEED_OPTIONS.forEach { option ->
                DropdownMenuItem(
                    text = { Text(formatSpeed(option), style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = {
                        if (abs(option - speed) < 0.01f) {
                            Icon(Icons.Rounded.Check, contentDescription = "Current speed", tint = colors.primary)
                        }
                    },
                    onClick = { onSelected(option) },
                )
            }
        }
    }
}

/** Icon-only layout button: opens the quick layout row above the controls. */
@Composable
private fun LayoutIconButton(mode: LayoutMode, expanded: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (expanded) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.34f),
        contentColor = Color.White,
        modifier = Modifier.size(PLAYER_CONTROL_SIZE),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = mode.icon(),
                contentDescription = "Layout: ${mode.shortTitle()}",
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun LayoutMenuButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.primary else Color.Black.copy(alpha = 0.56f),
        contentColor = if (selected) colors.onPrimary else Color.White,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlayerHudOverlay(hud: PlayerHud?, preview: Bitmap?, modifier: Modifier = Modifier) {
    var lastHud by remember { mutableStateOf<PlayerHud?>(null) }
    if (hud != null) lastHud = hud
    val shown = hud ?: lastHud
    AnimatedVisibility(
        visible = hud != null,
        enter = fadeIn(tween(110)) + scaleIn(tween(140), initialScale = 0.92f),
        exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f),
        modifier = modifier,
    ) {
        if (shown != null) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.76f),
                contentColor = Color.White,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 116.dp)
                        .padding(horizontal = 22.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (shown.previewMs != null) {
                        Box(
                            modifier = Modifier
                                .width(156.dp)
                                .height(88.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (preview != null) {
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        shown.icon?.let { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = shown.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                    }
                    val progress = shown.progress
                    if (progress != null) {
                        Spacer(Modifier.height(9.dp))
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .width(124.dp)
                                .height(4.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.24f),
                        )
                    }
                    shown.secondary?.let { secondary ->
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = secondary,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackErrorCard(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(38.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(text = "Can't play this video", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onBack, shape = CircleShape) { Text("Go back") }
                Button(onClick = onRetry, shape = CircleShape) { Text("Try again") }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Helpers
// ------------------------------------------------------------------------------------------------

private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun cropFrameToBounds(source: Bitmap, bounds: ContentBounds?): Bitmap {
    if (bounds == null) return source
    val left = (bounds.left * source.width).roundToInt().coerceIn(0, source.width - 1)
    val top = (bounds.top * source.height).roundToInt().coerceIn(0, source.height - 1)
    val right = (bounds.right * source.width).roundToInt().coerceIn(left + 1, source.width)
    val bottom = (bounds.bottom * source.height).roundToInt().coerceIn(top + 1, source.height)
    if (left == 0 && top == 0 && right == source.width && bottom == source.height) return source
    return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
}

private fun seekStep(ui: PlayerUiState): Long = if (ui.durationMs in 1L..20_000L) 5_000L else 10_000L

private fun quantizePercent(value: Float): Float =
    (value.coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100) / 100f

private fun formatSpeed(speed: Float): String =
    if (abs(speed - speed.roundToInt()) < 0.001f) "${speed.roundToInt()}×" else "$speed×"

private fun playerSubtitle(
    layoutMode: LayoutMode,
    analysis: com.reframe.player.data.model.FrameAnalysis?,
    isAnalyzing: Boolean,
    plan: LayoutPlan?,
): String {
    if (layoutMode == LayoutMode.ORIGINAL) return "Original frame"
    if (analysis == null) return if (isAnalyzing) "Analyzing…" else "Full frame"
    if (analysis.failed) return "Full frame"
    val metrics = analysis.metrics
    return buildString {
        append(metrics.badge)
        if (plan != null && plan.isRotated) {
            append(" · Rotated ")
            append(plan.rotationDegrees)
            append("°")
        }
        if (layoutMode == LayoutMode.SMART_FILL) {
            append(" · Filled")
        }
    }
}

private fun toggleScreenOrientation(activity: Activity?) {
    activity ?: return
    val landscape = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    activity.requestedOrientation = if (landscape) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    } else {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
