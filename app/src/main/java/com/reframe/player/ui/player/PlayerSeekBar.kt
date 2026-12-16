package com.reframe.player.ui.player

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.reframe.player.data.SeekPreviewLoader
import com.reframe.player.data.model.VideoItem
import com.reframe.player.data.model.formatDuration
import com.reframe.player.domain.ContentBounds
import kotlin.math.abs
import kotlin.math.roundToInt

private val SEEK_INSET = 10.dp
private val TRACK_HEIGHT = 4.dp
private val THUMB_RADIUS = 7.dp
private val BUBBLE_WIDTH = 148.dp
private val BUBBLE_MAX_IMAGE_HEIGHT = 150.dp
private val BUBBLE_MIN_IMAGE_HEIGHT = 72.dp
private val BUBBLE_CHROME_HEIGHT = 34.dp
private val BUBBLE_RADIUS = 16.dp

/**
 * Slim custom seek bar for the player. While dragging it shows a floating preview frame of the
 * target position right above the thumb, decoded on demand by [previewLoader].
 */
@Composable
fun PlayerSeekBar(
    fraction: Float,
    scrubbing: Boolean,
    positionMs: Long,
    video: VideoItem?,
    bounds: ContentBounds?,
    previewLoader: SeekPreviewLoader,
    onScrub: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onScrubCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val insetPx = with(density) { SEEK_INSET.toPx() }

    var preview by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(video?.key) { preview = null }
    val bucket = positionMs / 250L
    val usableBounds = bounds?.takeIf { !it.isFullFrame }
    LaunchedEffect(video?.key, bucket, scrubbing, usableBounds) {
        if (!scrubbing) return@LaunchedEffect
        val item = video ?: return@LaunchedEffect
        previewLoader.peek(item, positionMs)?.let { preview = cropToBounds(it, usableBounds) }
        previewLoader.frame(item, positionMs)?.let { preview = cropToBounds(it, usableBounds) }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val travel = (widthPx - insetPx * 2f).coerceAtLeast(1f)
        val clampedFraction = fraction.coerceIn(0f, 1f)
        val thumbX = insetPx + clampedFraction * travel

        fun fractionAt(x: Float): Float = ((x - insetPx) / travel).coerceIn(0f, 1f)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(insetPx) {
                    // One gesture handler for both tap-to-seek and drag-to-scrub: tapping jumps to
                    // the position on release, dragging keeps updating the preview bubble.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        var lastX = startX
                        var dragging = false
                        onScrub(fractionAt(startX))
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                lastX = change.position.x
                                break
                            }
                            if (!dragging && abs(change.position.x - startX) > viewConfiguration.touchSlop) {
                                dragging = true
                            }
                            if (dragging) {
                                change.consume()
                                lastX = change.position.x
                                onScrub(fractionAt(lastX))
                            }
                        }
                        if (lastX != startX) onScrub(fractionAt(lastX))
                        onScrubEnd()
                    }
                },
        ) {
            val centerY = size.height / 2f
            val trackHeight = TRACK_HEIGHT.toPx()
            val trackRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            val trackLeft = insetPx
            val trackWidth = (size.width - insetPx * 2f).coerceAtLeast(1f)

            drawRoundRect(
                color = Color.White.copy(alpha = 0.26f),
                topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
                size = Size(trackWidth, trackHeight),
                cornerRadius = trackRadius,
            )
            val playedWidth = (thumbX - trackLeft).coerceAtLeast(0f)
            if (playedWidth > 0f) {
                drawRoundRect(
                    color = colors.primary,
                    topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
                    size = Size(playedWidth, trackHeight),
                    cornerRadius = trackRadius,
                )
            }
            val radius = THUMB_RADIUS.toPx() + if (scrubbing) 1.5.dp.toPx() else 0f
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = radius + 1.dp.toPx(),
                center = Offset(thumbX, centerY),
            )
            drawCircle(
                color = Color.White,
                radius = radius,
                center = Offset(thumbX, centerY),
            )
        }

        if (scrubbing) {
            val frameAspect = video?.aspect ?: (16f / 9f)
            val contentAspect = if (usableBounds != null) {
                usableBounds.width * frameAspect / usableBounds.height.coerceAtLeast(0.05f)
            } else {
                frameAspect
            }
            val videoAspect = contentAspect.coerceIn(0.4f, 2.4f)
            val imageHeight = (BUBBLE_WIDTH / videoAspect)
                .coerceIn(BUBBLE_MIN_IMAGE_HEIGHT, BUBBLE_MAX_IMAGE_HEIGHT)
            val bubbleHeight = imageHeight + BUBBLE_CHROME_HEIGHT
            val bubbleWidthPx = with(density) { BUBBLE_WIDTH.toPx() }
            val bubbleHeightPx = with(density) { bubbleHeight.toPx() }
            val gapPx = with(density) { 8.dp.toPx() }
            val rawX = thumbX - bubbleWidthPx / 2f
            val x = rawX.coerceIn(0f, (widthPx - bubbleWidthPx).coerceAtLeast(0f))
            val y = -(bubbleHeightPx + gapPx)
            Surface(
                shape = RoundedCornerShape(BUBBLE_RADIUS),
                color = Color.Black.copy(alpha = 0.86f),
                contentColor = Color.White,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .requiredWidth(BUBBLE_WIDTH)
                    .requiredHeight(bubbleHeight),
            ) {
                // The frame bleeds to the bubble's top corners so the inner and outer radii are
                // exactly the same curve; only the time strip below sits on the dark surface.
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(imageHeight)
                            .clip(RoundedCornerShape(topStart = BUBBLE_RADIUS, topEnd = BUBBLE_RADIUS))
                            .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val frame = preview
                        if (frame != null) {
                            Image(
                                bitmap = frame.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(BUBBLE_CHROME_HEIGHT),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = formatDuration(positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}


/** Crops a preview frame to the detected picture area so the bubble shows only the real picture. */
private fun cropToBounds(source: Bitmap, bounds: ContentBounds?): Bitmap {
    if (bounds == null) return source
    val left = (bounds.left * source.width).roundToInt().coerceIn(0, source.width - 1)
    val top = (bounds.top * source.height).roundToInt().coerceIn(0, source.height - 1)
    val right = (bounds.right * source.width).roundToInt().coerceIn(left + 1, source.width)
    val bottom = (bounds.bottom * source.height).roundToInt().coerceIn(top + 1, source.height)
    if (left == 0 && top == 0 && right == source.width && bottom == source.height) return source
    return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
}
