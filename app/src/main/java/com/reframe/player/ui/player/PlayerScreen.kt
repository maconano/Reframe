@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.reframe.player.ui.player

import com.reframe.player.ui.i18n.trc
import com.reframe.player.ui.i18n.tr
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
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
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.reframe.player.data.model.LocalModelResult
import com.reframe.player.data.model.VideoItem
import com.reframe.player.data.model.formatDuration
import com.reframe.player.domain.AdaptiveLayoutEngine
import com.reframe.player.domain.ContentBounds
import com.reframe.player.domain.EnhanceLevel
import com.reframe.player.domain.LayoutMode
import com.reframe.player.domain.LayoutPlan
import com.reframe.player.domain.PinchZoom
import com.reframe.player.domain.PinchZoomState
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
    val localModelsEnabled by viewModel.localModelsEnabled.collectAsStateWithLifecycle()
    val enhanceEnabled by viewModel.enhanceEnabled.collectAsStateWithLifecycle()
    val enhanceLevel by viewModel.enhanceLevel.collectAsStateWithLifecycle()
    val followEnabled by viewModel.followEnabled.collectAsStateWithLifecycle()
    val localResult by viewModel.localResult.collectAsStateWithLifecycle()
    val localAnalyzing by viewModel.localAnalyzing.collectAsStateWithLifecycle()
    val playerGeneration by viewModel.playerGeneration.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val excludedVideoKeys by viewModel.excludedVideoKeys.collectAsStateWithLifecycle()
    // Re-resolve the player whenever the ViewModel swaps in a new ExoPlayer instance.
    val activePlayer = remember(playerGeneration) { viewModel.playerForView() }

    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current.density
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
    // In split-screen / freeform windows the system bars cannot (and should not) be hidden; the
    // player controls already pad themselves with ignoring-visibility insets.
    val inMultiWindow = remember(configuration) { activity?.isInMultiWindowMode == true }
    val previewLoader = remember(context) { SeekPreviewLoader(context) }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    val video = ui.video
    val isFavorite = video != null && video.key in favorites
    // Aspect of the frame the player surface actually renders. Analysis bounds are measured in the
    // decoded frame, which can disagree with it (stale cache, rotation metadata parsed differently
    // by MediaMetadataRetriever and Media3, effects output). Map the bounds into the rendered frame
    // so the solver never zooms/rotates the wrong box.
    val videoAspect = ui.videoAspect ?: video?.aspect ?: (16f / 9f)
    val bounds = analysis?.takeIf { !it.failed }?.let { result ->
        AdaptiveLayoutEngine.mapBoundsToRenderedFrame(result.bounds, result.frameAspect, videoAspect)
    } ?: ContentBounds.FULL

    // Local-model state for the current video. Quality enhancement now applies to every video
    // (all clips are rebuilt at display resolution, up to 4K, during playback), so it is only gated by the switches.
    val enhanceEligible = video != null
    val enhanceActive = localModelsEnabled && enhanceEnabled && enhanceEligible
    val followAvailable = localResult?.hasTrack == true
    val followActive = localModelsEnabled && followEnabled && followAvailable
    val followPoints = localResult?.trackPoints.orEmpty()

    // The super-resolution effect runs inside ExoPlayer's GL pipeline, so it is toggled on the
    // player rather than on the view. Switching level also rebuilds the player with the new chain.
    LaunchedEffect(enhanceActive, enhanceLevel) {
        viewModel.setSuperResolution(enhanceActive, enhanceLevel)
    }

    // If person follow is switched on while a video is already playing (from the player or from
    // Settings) and the video has no tracked subject yet, kick off the on-device analysis once so
    // follow actually engages without waiting for a reopen. Attempted at most once per video to
    // avoid retry loops when a clip has no trackable subject.
    var followAutoAnalyzeKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(localModelsEnabled, followEnabled, video?.key, localResult?.trackScanned, localResult?.hasTrack, localAnalyzing) {
        val key = video?.key ?: return@LaunchedEffect
        if (localModelsEnabled && followEnabled && !localAnalyzing &&
            localResult?.hasTrack != true && localResult?.trackScanned != true &&
            followAutoAnalyzeKey != key
        ) {
            followAutoAnalyzeKey = key
            viewModel.analyzeLocalModels()
        }
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var sheetOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var layoutMenuOpen by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf<LayoutPlan?>(null) }
    var hud by remember { mutableStateOf<PlayerHud?>(null) }
    var hudToken by remember { mutableIntStateOf(0) }
    var hudPreview by remember { mutableStateOf<Bitmap?>(null) }
    // Pinch-to-zoom transform; reset whenever a different video is opened.
    var pinchZoom by remember(video?.key) { mutableStateOf(PinchZoomState()) }
    var playerViewRef by remember { mutableStateOf<AdaptivePlayerView?>(null) }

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

    // Immersive system bars in full-screen playback. Skipped in split-screen / freeform windows
    // (and the bars are restored when the player moves into or out of multi-window mode).
    DisposableEffect(inMultiWindow) {
        val window = activity?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (inMultiWindow) {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (!inMultiWindow) controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Screen-on flag, brightness / orientation reset and progress save on leave.
    DisposableEffect(Unit) {
        val window = activity?.window
        val initialBrightness = window?.attributes?.screenBrightness ?: -1f
        val initialOrientation = activity?.requestedOrientation
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // ------------------------------------------------------------------ video surface
        AndroidView(
            factory = { ctx -> AdaptivePlayerView(ctx).also { playerViewRef = it } },
            update = { playerView ->
                playerView.onPlanChanged = { newPlan -> plan = newPlan }
                playerView.setPlayer(activePlayer)
                playerView.setLayout(
                    videoAspect = videoAspect,
                    bounds = bounds,
                    mode = layoutMode,
                    rotationOverride = rotationOverride,
                )
                playerView.setFollow(followActive, followPoints)
                playerView.setUserZoom(pinchZoom.zoom, pinchZoom.offsetX, pinchZoom.offsetY)
            },
            onRelease = {
                if (playerViewRef === it) playerViewRef = null
                it.release()
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Foldable inner/outer screen switches, rotation, split-screen drags and freeform window
        // resizes all change the actual player viewport without recreating the screen: drop any
        // pinch transform that was relative to the old size and ask the player view to re-solve
        // the layout for the new viewport. maxWidth/maxHeight track the real layout size, which
        // is more reliable than configuration alone for small windows.
        LaunchedEffect(maxWidth, maxHeight, density) {
            pinchZoom = PinchZoomState()
            playerViewRef?.refreshViewport()
        }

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
                                                label = if (wasPlaying) trc("Paused", "已暂停") else trc("Playing", "播放中"),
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
                                            secondary = trc("Release to seek", "松手跳转"),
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
                                            secondary = trc("Brightness", "亮度"),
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
                                            secondary = trc("Volume", "音量"),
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
                }
                // Two-finger pinch to zoom (and two-finger drag to pan while zoomed). Only
                // multi-touch events are consumed, so single-finger taps and swipes keep working.
                .pointerInput(video?.key) {
                    awaitEachGesture {
                        var pinching = false
                        var lastSpan = 0f
                        var lastCentroid = Offset.Zero
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                val span = pinchSpan(pressed)
                                val centroid = pinchCentroid(pressed)
                                if (pinching && lastSpan > 0f && span > 0f) {
                                    val next = PinchZoom.apply(
                                        current = pinchZoom,
                                        factor = span / lastSpan,
                                        panX = centroid.x - lastCentroid.x,
                                        panY = centroid.y - lastCentroid.y,
                                        focalX = centroid.x,
                                        focalY = centroid.y,
                                        viewportWidth = size.width.toFloat(),
                                        viewportHeight = size.height.toFloat(),
                                    )
                                    pinchZoom = next
                                    controlsVisible = true
                                    showHud(
                                        PlayerHud(
                                            kind = HudKind.PLAY_STATE,
                                            label = "${(next.zoom * 100f).roundToInt()}%",
                                            progress = (next.zoom - 1f) / (PinchZoom.MAX_ZOOM - 1f),
                                            icon = if (next.zoom > 1f) Icons.Rounded.ZoomIn else Icons.Rounded.ZoomOut,
                                            secondary = trc("Zoom", "缩放"),
                                        ),
                                    )
                                }
                                lastSpan = span
                                lastCentroid = centroid
                                pinching = true
                                pressed.forEach { it.consume() }
                            } else {
                                // Swallow leftover movement of a finger lifting out of a pinch so
                                // it cannot start a seek / brightness / volume swipe. Before any
                                // pinch happened, single-finger events stay untouched.
                                if (pinching) {
                                    event.changes.forEach {
                                        if (it.position != it.previousPosition) it.consume()
                                    }
                                }
                                if (pressed.isEmpty()) break
                            }
                        }
                    }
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
                        contentDescription = tr("Back to library", "返回视频库"),
                        onClick = onBack,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video?.title ?: tr("Now playing", "正在播放"),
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
                        icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavorite) {
                            tr("Remove from favorites", "取消收藏")
                        } else {
                            tr("Add to favorites", "收藏")
                        },
                        onClick = {
                            val nowFavorite = viewModel.toggleFavorite()
                            showHud(
                                PlayerHud(
                                    kind = HudKind.PLAY_STATE,
                                    label = if (nowFavorite) trc("Added to favorites", "已收藏") else trc("Removed from favorites", "已取消收藏"),
                                    icon = if (nowFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                ),
                            )
                        },
                        enabled = video != null,
                        active = isFavorite,
                    )
                    Spacer(Modifier.width(8.dp))
                    PlayerCircleButton(
                        icon = Icons.Rounded.Info,
                        contentDescription = tr("Video details", "视频详情"),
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
                        contentDescription = tr("Rotate screen", "旋转屏幕"),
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
                                contentDescription = tr("Play", "播放"),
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
                                contentDescription = tr("Replay", "重播"),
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
                    localModelsEnabled = localModelsEnabled,
                    enhanceEnabled = enhanceEnabled,
                    followEnabled = followEnabled,
                    enhanceEligible = enhanceEligible,
                    followAvailable = followAvailable,
                    localScanned = localResult?.trackScanned == true || localResult?.enhancementScanned == true,
                    localAnalyzing = localAnalyzing,
                    onToggleEnhance = {
                        controlsVisible = true
                        val next = !enhanceEnabled
                        viewModel.setEnhanceEnabled(next)
                        val generative = enhanceLevel == EnhanceLevel.GENERATIVE
                        showHud(
                            PlayerHud(
                                kind = HudKind.PLAY_STATE,
                                label = when {
                                    next && generative -> trc("AI SR on · up to 4K", "AI 超分已开启 · 最高 4K")
                                    next -> trc("Enhancement on · up to 4K", "画质增强已开启 · 最高 4K")
                                    else -> trc("Enhancement off", "画质增强已关闭")
                                },
                                icon = Icons.Rounded.AutoAwesome,
                            ),
                        )
                    },
                    onToggleFollow = {
                        controlsVisible = true
                        if (!followAvailable) {
                            viewModel.setFollowEnabled(true)
                            viewModel.analyzeLocalModels()
                            showHud(
                                PlayerHud(
                                    kind = HudKind.PLAY_STATE,
                                    label = trc("Tracking subject…", "正在跟踪人物…"),
                                    icon = Icons.Rounded.CenterFocusStrong,
                                ),
                            )
                        } else {
                            val next = !followEnabled
                            viewModel.setFollowEnabled(next)
                            showHud(
                                PlayerHud(
                                    kind = HudKind.PLAY_STATE,
                                    label = if (next) trc("Follow cam on", "人物跟随已开启") else trc("Follow cam off", "人物跟随已关闭"),
                                    icon = Icons.Rounded.CenterFocusStrong,
                                ),
                            )
                        }
                    },
                    onAnalyzeLocal = {
                        controlsVisible = true
                        viewModel.analyzeLocalModels()
                        showHud(
                            PlayerHud(
                                kind = HudKind.PLAY_STATE,
                                label = trc("Analyzing on-device…", "正在本地分析…"),
                                icon = Icons.Rounded.AutoFixHigh,
                            ),
                        )
                    },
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
            localModelsEnabled = localModelsEnabled,
            enhanceEnabled = enhanceEnabled,
            enhanceLevel = enhanceLevel,
            followEnabled = followEnabled,
            enhanceEligible = enhanceEligible,
            followAvailable = followAvailable,
            localResult = localResult,
            localAnalyzing = localAnalyzing,
            onLocalModelsEnabledChange = viewModel::setLocalModelsEnabled,
            onEnhanceEnabledChange = viewModel::setEnhanceEnabled,
            onFollowEnabledChange = viewModel::setFollowEnabled,
            onAnalyzeLocal = viewModel::analyzeLocalModels,
            excluded = video.key in excludedVideoKeys,
            onExcludedChange = { viewModel.setVideoExcluded(video.key, it) },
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
    localModelsEnabled: Boolean,
    enhanceEnabled: Boolean,
    followEnabled: Boolean,
    enhanceEligible: Boolean,
    followAvailable: Boolean,
    localScanned: Boolean,
    localAnalyzing: Boolean,
    onToggleEnhance: () -> Unit,
    onToggleFollow: () -> Unit,
    onAnalyzeLocal: () -> Unit,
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

        // Floating quick menu above the bottom-right button: layout modes + options on the first
        // row, on-device local-model controls on the second row.
        AnimatedVisibility(
            visible = layoutMenuOpen,
            enter = fadeIn(tween(140)) + slideInVertically(tween(180)) { it / 3 },
            exit = fadeOut(tween(120)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                        label = tr("Options", "选项"),
                        selected = false,
                        onClick = onOpenOptions,
                        modifier = Modifier.weight(1f),
                    )
                }
                // The local-model shortcuts follow the master switch in Settings: they stay
                // available whenever it is on, so a feature turned off for this video (or in
                // Settings) can be switched back on right from the player.
                if (localModelsEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PLAYER_CONTROL_GAP),
                    ) {
                        LayoutMenuButton(
                            icon = Icons.Rounded.AutoAwesome,
                            label = tr("Enhance", "画质增强"),
                            selected = enhanceEnabled && enhanceEligible,
                            muted = !enhanceEligible,
                            onClick = onToggleEnhance,
                            modifier = Modifier.weight(1f),
                        )
                        LayoutMenuButton(
                            icon = Icons.Rounded.CenterFocusStrong,
                            label = if (localAnalyzing && !followAvailable) tr("Tracking…", "跟踪中…") else tr("Follow", "人物跟随"),
                            selected = followEnabled && followAvailable,
                            muted = !followAvailable,
                            enabled = followAvailable || !localAnalyzing,
                            onClick = onToggleFollow,
                            modifier = Modifier.weight(1f),
                        )
                        LayoutMenuButton(
                            icon = Icons.Rounded.AutoFixHigh,
                            label = when {
                                localAnalyzing -> tr("Analyzing…", "分析中…")
                                localScanned -> tr("Re-analyze", "重新分析")
                                else -> tr("Analyze", "本地分析")
                            },
                            selected = localAnalyzing,
                            enabled = !localAnalyzing,
                            busy = localAnalyzing,
                            onClick = onAnalyzeLocal,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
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
                    contentDescription = tr("Previous video", "上一个视频"),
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
                                ui.isEnded -> tr("Replay", "重播")
                                ui.isPlaying -> tr("Pause", "暂停")
                                else -> tr("Play", "播放")
                            },
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                PlayerCircleButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = tr("Next video", "下一个视频"),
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
                    contentDescription = tr("Play a random video", "随机播放一个视频"),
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

/** Distance between the first two pressed pointers. */
private fun pinchSpan(changes: List<PointerInputChange>): Float =
    (changes[0].position - changes[1].position).getDistance()

/** Midpoint between the first two pressed pointers. */
private fun pinchCentroid(changes: List<PointerInputChange>): Offset {
    val a = changes[0].position
    val b = changes[1].position
    return Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
}

/** Fraction of the screen height a full-range swipe covers; larger = finer control. */
private const val SWIPE_RANGE = 0.85f

@Composable
private fun PlayerCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
) {
    val contentColor = when {
        !enabled -> Color.White.copy(alpha = 0.32f)
        active -> MaterialTheme.colorScheme.primary
        else -> Color.White
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.34f),
        contentColor = contentColor,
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
                            Icon(Icons.Rounded.Check, contentDescription = tr("Current speed", "当前倍速"), tint = colors.primary)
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
                contentDescription = trc("Layout: ", "布局：") + mode.shortTitle(),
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
    enabled: Boolean = true,
    muted: Boolean = false,
    busy: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val contentAlpha = when {
        !enabled -> 0.38f
        muted -> 0.55f
        else -> 1f
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.primary else Color.Black.copy(alpha = 0.56f),
        contentColor = if (selected) colors.onPrimary else Color.White.copy(alpha = contentAlpha),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            } else {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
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
            Text(text = tr("Can't play this video", "无法播放此视频"), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onBack, shape = CircleShape) { Text(tr("Go back", "返回")) }
                Button(onClick = onRetry, shape = CircleShape) { Text(tr("Try again", "重试")) }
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
    if (layoutMode == LayoutMode.ORIGINAL) return trc("Original frame", "原始画面")
    if (analysis == null) return if (isAnalyzing) trc("Analyzing…", "分析中…") else trc("Full frame", "完整画面")
    if (analysis.failed) return trc("Full frame", "完整画面")
    val metrics = analysis.metrics
    return buildString {
        append(metrics.badge)
        if (plan != null && plan.isRotated) {
            append(trc(" · Rotated ", " · 旋转 "))
            append(plan.rotationDegrees)
            append("°")
        }
        if (layoutMode == LayoutMode.SMART_FILL) {
            append(trc(" · Filled", " · 已填充"))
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
