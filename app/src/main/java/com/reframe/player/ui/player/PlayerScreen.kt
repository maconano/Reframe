package com.reframe.player.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CropOriginal
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FitScreen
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reframe.player.data.model.formatDuration
import com.reframe.player.domain.ContentBounds
import com.reframe.player.domain.LayoutMode
import com.reframe.player.domain.LayoutPlan
import com.reframe.player.player.AdaptivePlayerView
import com.reframe.player.player.PlayerViewModel
import com.reframe.player.player.SmartLayoutSheet
import com.reframe.player.player.VideoInfoSheet
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class HudKind { SEEK, SEEK_PREVIEW, BRIGHTNESS, VOLUME }

private data class PlayerHud(
    val kind: HudKind,
    val label: String,
    val progress: Float? = null,
    val icon: ImageVector? = null,
    val secondary: String? = null,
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

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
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
    var plan by remember { mutableStateOf<LayoutPlan?>(null) }
    var hud by remember { mutableStateOf<PlayerHud?>(null) }
    var hudToken by remember { mutableIntStateOf(0) }

    // Latest state for long-lived gesture coroutines (they must never read stale positions).
    val latestUi by rememberUpdatedState(ui)

    fun showHud(next: PlayerHud) {
        hud = next
        hudToken++
    }

    LaunchedEffect(video?.key) {
        plan = null
        controlsVisible = true
        speedMenuOpen = false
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

    LaunchedEffect(ui.isPlaying, controlsVisible, sheetOpen, infoOpen, speedMenuOpen, ui.isEnded, ui.errorMessage) {
        if (ui.isPlaying && controlsVisible && !sheetOpen && !infoOpen && !speedMenuOpen && !ui.isEnded && ui.errorMessage == null) {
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
                .pointerInput(video?.key) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            val current = latestUi
                            val step = if (current.durationMs in 1L..20_000L) 5_000L else 10_000L
                            val forward = offset.x >= size.width / 2f
                            viewModel.seekBy(if (forward) step else -step)
                            controlsVisible = true
                            showHud(
                                PlayerHud(
                                    kind = HudKind.SEEK,
                                    label = if (forward) "+${step / 1000}s" else "−${step / 1000}s",
                                    icon = when {
                                        forward && step == 5_000L -> Icons.Rounded.Forward5
                                        forward -> Icons.Rounded.Forward10
                                        step == 5_000L -> Icons.Rounded.Replay5
                                        else -> Icons.Rounded.Replay10
                                    },
                                ),
                            )
                        },
                    )
                }
                .pointerInput(video?.key) {
                    var mode: DragMode? = null
                    var startX = 0f
                    var startPosition = 0L
                    var startVolume = 0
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
                            startVolume = runCatching {
                                audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            }.getOrDefault(0)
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
                                            secondary = "Release to jump",
                                        ),
                                    )
                                }
                                DragMode.BRIGHTNESS -> {
                                    accumulatedY += dragAmount.y
                                    val delta = -accumulatedY / (size.height.coerceAtLeast(1) * 0.6f)
                                    val value = (startBrightness + delta).coerceIn(0.01f, 1f)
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
                                    val delta = -accumulatedY / (size.height.coerceAtLeast(1) * 0.6f) * maxVolume
                                    val value = (startVolume + delta).roundToInt().coerceIn(0, maxVolume)
                                    runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0) }
                                    showHud(
                                        PlayerHud(
                                            kind = HudKind.VOLUME,
                                            label = "${(value * 100f / maxVolume).roundToInt()}%",
                                            progress = value.toFloat() / maxVolume,
                                            icon = if (value == 0) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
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

        // ------------------------------------------------------------------ HUD
        PlayerHudOverlay(
            hud = hud,
            modifier = Modifier.align(Alignment.Center),
        )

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

                // Top bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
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
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    PlayerCircleButton(
                        icon = Icons.Rounded.ScreenRotation,
                        contentDescription = "Rotate screen",
                        onClick = { toggleScreenOrientation(activity) },
                    )
                }

                // Centre play / replay button when paused or ended.
                if (!ui.isPlaying && !ui.isBuffering && !ui.isEnded) {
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
                } else if (ui.isEnded) {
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
                    speedMenuOpen = speedMenuOpen,
                    onSpeedMenuChange = { speedMenuOpen = it },
                    onSpeedSelected = { speed ->
                        viewModel.setSpeed(speed)
                        speedMenuOpen = false
                        controlsVisible = true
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
                    onOpenLayout = {
                        sheetOpen = true
                        infoOpen = false
                        speedMenuOpen = false
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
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
    ui: com.reframe.player.player.PlayerUiState,
    layoutMode: LayoutMode,
    speedMenuOpen: Boolean,
    onSpeedMenuChange: (Boolean) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRandom: () -> Unit,
    onSeek: (Float) -> Unit,
    onOpenLayout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var sliderValue by remember(ui.video?.key) { mutableStateOf<Float?>(null) }
    val fraction = (sliderValue ?: ui.progressFraction).coerceIn(0f, 1f)
    val duration = ui.durationMs.coerceAtLeast(0L)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
    ) {
        Slider(
            value = fraction,
            onValueChange = { sliderValue = it },
            onValueChangeFinished = {
                sliderValue?.let(onSeek)
                sliderValue = null
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = colors.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val shownPosition = if (sliderValue != null && duration > 0L) {
                (sliderValue!! * duration).toLong()
            } else {
                ui.positionMs
            }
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
        Spacer(Modifier.height(8.dp))
        // One consistent control row: every button is a 48dp circle and every gap inside a
        // cluster is 8dp. Transport sits on the left, secondary controls on the right.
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
                LayoutIconButton(mode = layoutMode, onClick = onOpenLayout)
            }
        }
    }
}

/** Shared size and gap for every button in the player's bottom control row. */
private val PLAYER_CONTROL_SIZE = 48.dp
private val PLAYER_CONTROL_GAP = 8.dp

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

/** Playback-speed button: a 48dp circle showing the current speed (e.g. "1×", "1.5×"). */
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
                    style = MaterialTheme.typography.labelMedium,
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

/** Icon-only layout button: opens the Smart layout sheet; the icon shows the active mode. */
@Composable
private fun LayoutIconButton(mode: LayoutMode, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val active = mode != LayoutMode.ORIGINAL
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) colors.primaryContainer else Color.Black.copy(alpha = 0.34f),
        contentColor = if (active) colors.onPrimaryContainer else Color.White,
        modifier = Modifier.size(PLAYER_CONTROL_SIZE),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = when (mode) {
                    LayoutMode.SMART_FIT -> Icons.Rounded.AutoFixHigh
                    LayoutMode.SMART_FILL -> Icons.Rounded.FitScreen
                    LayoutMode.ORIGINAL -> Icons.Rounded.CropOriginal
                },
                contentDescription = "Layout: ${mode.shortLabel()}",
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun PlayerHudOverlay(hud: PlayerHud?, modifier: Modifier = Modifier) {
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

private fun formatSpeed(speed: Float): String =
    if (abs(speed - speed.roundToInt()) < 0.001f) "${speed.roundToInt()}×" else "$speed×"

private fun LayoutMode.shortLabel(): String = when (this) {
    LayoutMode.SMART_FIT -> "Smart fit"
    LayoutMode.SMART_FILL -> "Fill"
    LayoutMode.ORIGINAL -> "Original"
}

private fun playerSubtitle(
    layoutMode: LayoutMode,
    analysis: com.reframe.player.data.model.FrameAnalysis?,
    isAnalyzing: Boolean,
    plan: LayoutPlan?,
): String {
    if (layoutMode == LayoutMode.ORIGINAL) return "Original frame · bars untouched"
    if (analysis == null) return if (isAnalyzing) "Finding the real picture…" else "Full frame"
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
