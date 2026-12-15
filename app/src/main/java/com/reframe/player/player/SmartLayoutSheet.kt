package com.reframe.player.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.reframe.player.data.model.FrameAnalysis
import com.reframe.player.data.model.VideoItem
import com.reframe.player.domain.ContentBounds
import com.reframe.player.domain.LayoutMode
import com.reframe.player.domain.LayoutPlan
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Bottom sheet that makes the "magic" transparent: it shows the original frame with its detected
 * picture area, what that becomes on the current screen, and lets the user switch layout modes or
 * override the automatic rotation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartLayoutSheet(
    video: VideoItem,
    analysis: FrameAnalysis?,
    isAnalyzing: Boolean,
    isReanalyzing: Boolean,
    layoutMode: LayoutMode,
    rotationOverride: Int?,
    plan: LayoutPlan?,
    onModeSelected: (LayoutMode) -> Unit,
    onRotationSelected: (Int?) -> Unit,
    onReanalyze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        SmartLayoutSheetContent(
            video = video,
            analysis = analysis,
            isAnalyzing = isAnalyzing,
            isReanalyzing = isReanalyzing,
            layoutMode = layoutMode,
            rotationOverride = rotationOverride,
            plan = plan,
            onModeSelected = onModeSelected,
            onRotationSelected = onRotationSelected,
            onReanalyze = onReanalyze,
            onDismiss = onDismiss,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartLayoutSheetContent(
    video: VideoItem,
    analysis: FrameAnalysis?,
    isAnalyzing: Boolean,
    isReanalyzing: Boolean,
    layoutMode: LayoutMode,
    rotationOverride: Int?,
    plan: LayoutPlan?,
    onModeSelected: (LayoutMode) -> Unit,
    onRotationSelected: (Int?) -> Unit,
    onReanalyze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val metrics = analysis?.metrics
    val bounds = analysis?.bounds ?: ContentBounds.FULL
    val frameAspect = plan?.videoAspect ?: analysis?.frameAspect ?: video.aspect

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(text = "Smart layout", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(2.dp))
        Text(
            text = "See what Reframe found, and how it is fitting it to this screen.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FramePreviewCard(
                modifier = Modifier.weight(1f),
                title = "Original frame",
                subtitle = when {
                    metrics != null -> metrics.badge
                    isAnalyzing -> "Sampling frames…"
                    else -> "Full frame"
                },
                isScreenPreview = false,
                frameAspect = frameAspect,
                bounds = bounds,
                plan = null,
            )
            Icon(
                imageVector = Icons.Rounded.ArrowForward,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            FramePreviewCard(
                modifier = Modifier.weight(1f),
                title = "On your screen",
                subtitle = screenPreviewSubtitle(plan, layoutMode),
                isScreenPreview = true,
                frameAspect = frameAspect,
                bounds = bounds,
                plan = plan,
            )
        }

        Spacer(Modifier.height(22.dp))
        Text(text = "Layout", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LayoutMode.entries.forEach { mode ->
                ModePill(
                    modifier = Modifier.weight(1f),
                    mode = mode,
                    selected = mode == layoutMode,
                    onClick = { onModeSelected(mode) },
                )
            }
        }
            Spacer(Modifier.height(8.dp))
            Text(
                text = layoutMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )

            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "Rotation", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (rotationOverride == null) "Automatic" else "Manual · ${rotationOverride}°",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (rotationOverride == null) colors.secondary else colors.primary,
                )
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RotationPill(label = "Auto", selected = rotationOverride == null, onClick = { onRotationSelected(null) })
                listOf(0, 90, 180, 270).forEach { degrees ->
                    RotationPill(
                        label = "$degrees°",
                        selected = rotationOverride == degrees,
                        onClick = { onRotationSelected(degrees) },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = colors.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    StatRow(
                        label = "Detected",
                        value = if (metrics != null) {
                            if (metrics.isReframable) {
                                "${metrics.contentLabel} picture · ${(bounds.area * 100f).roundToInt()}% of the frame"
                            } else {
                                "Full ${metrics.frameLabel} frame · no bars"
                            }
                        } else {
                            "—"
                        },
                    )
                    StatDivider()
                    StatRow(
                        label = "Frame",
                        value = if (metrics != null && video.width > 0) {
                            "${metrics.frameLabel} · ${video.width}×${video.height}"
                        } else {
                            "—"
                        },
                    )
                    StatDivider()
                    StatRow(
                        label = "Applied",
                        value = plan?.let {
                            buildString {
                                if (it.isRotated) append("Rotated ${it.rotationDegrees}°") else append("No rotation")
                                append(" · ")
                                append(String.format(Locale.US, "%.2f×", it.scale))
                                append(" zoom")
                            }
                        } ?: "—",
                    )
                    StatDivider()
                    StatRow(
                        label = "Screen use",
                        value = plan?.let {
                            if (layoutMode == LayoutMode.SMART_FILL) {
                                "Fills the screen · ${(it.visibleContentFraction * 100f).roundToInt()}% of picture kept"
                            } else {
                                "${(it.coverage * 100f).roundToInt()}% covered · all picture visible"
                            }
                        } ?: "—",
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isAnalyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Sampling frames to find the real picture…",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else if (analysis != null) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = colors.secondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Detected from ${analysis.validFrames} of ${analysis.totalFrames} frames · confidence ${(analysis.confidence * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Couldn't find bars reliably, so the full frame is used.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onReanalyze,
                enabled = !isReanalyzing && !isAnalyzing,
                shape = CircleShape,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            ) {
                if (isReanalyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (isReanalyzing) "Analyzing…" else "Re-analyze", maxLines = 1)
            }
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Done", maxLines = 1)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun screenPreviewSubtitle(plan: LayoutPlan?, layoutMode: LayoutMode): String {
    if (plan == null) return "Measuring this screen…"
    val coverage = (plan.coverage * 100f).roundToInt()
    return when {
        layoutMode == LayoutMode.SMART_FILL ->
            if (plan.isRotated) "Turned ${plan.rotationDegrees}° · fills all" else "Fills the screen"
        plan.isRotated -> "Turned ${plan.rotationDegrees}° · $coverage% screen"
        else -> "Upright · $coverage% screen"
    }
}

@Composable
private fun FramePreviewCard(
    modifier: Modifier,
    title: String,
    subtitle: String,
    isScreenPreview: Boolean,
    frameAspect: Float,
    bounds: ContentBounds,
    plan: LayoutPlan?,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val padding = 4.dp.toPx()
                    val frameColor = Color(0xFF14110F)
                    val pictureColor = colors.primary
                    if (!isScreenPreview) {
                        val outer = fitRect(size.width, size.height, frameAspect, padding)
                        val outerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        drawRoundRect(color = frameColor, topLeft = outer.topLeft, size = outer.size, cornerRadius = outerRadius)
                        val content = Rect(
                            left = outer.left + bounds.left * outer.width,
                            top = outer.top + bounds.top * outer.height,
                            right = outer.left + bounds.right * outer.width,
                            bottom = outer.top + bounds.bottom * outer.height,
                        )
                        val contentRadius = CornerRadius(min(4.dp.toPx(), content.width / 4f), min(4.dp.toPx(), content.height / 4f))
                        drawRoundRect(
                            color = pictureColor,
                            topLeft = content.topLeft,
                            size = content.size,
                            cornerRadius = contentRadius,
                        )
                    } else {
                        val screenAspect = plan?.screenAspect ?: (9f / 16f)
                        val viewport = fitRect(size.width, size.height, screenAspect, padding)
                        val radius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        drawRoundRect(color = frameColor, topLeft = viewport.topLeft, size = viewport.size, cornerRadius = radius)
                        val clip = Path().apply {
                            addRoundRect(RoundRect(viewport.left, viewport.top, viewport.right, viewport.bottom, radius))
                        }
                        clipPath(clip) {
                            if (plan != null && plan.viewportWidth > 0f && plan.viewportHeight > 0f) {
                                val scaleX = viewport.width / plan.viewportWidth
                                val scaleY = viewport.height / plan.viewportHeight
                                val contentWidth = plan.contentWidthPx * scaleX
                                val contentHeight = plan.contentHeightPx * scaleY
                                val left = viewport.left + (viewport.width - contentWidth) / 2f
                                val top = viewport.top + (viewport.height - contentHeight) / 2f
                                drawRoundRect(
                                    color = pictureColor,
                                    topLeft = Offset(left, top),
                                    size = Size(contentWidth, contentHeight),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(text = title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Fits a rectangle of [aspect] (width / height) inside the canvas, preserving aspect ratio. */
private fun fitRect(canvasWidth: Float, canvasHeight: Float, aspect: Float, padding: Float): Rect {
    val availableWidth = (canvasWidth - padding * 2f).coerceAtLeast(1f)
    val availableHeight = (canvasHeight - padding * 2f).coerceAtLeast(1f)
    val safeAspect = if (aspect.isFinite() && aspect > 0f) aspect else 1f
    val width: Float
    val height: Float
    if (safeAspect >= availableWidth / availableHeight) {
        width = availableWidth
        height = availableWidth / safeAspect
    } else {
        height = availableHeight
        width = availableHeight * safeAspect
    }
    val left = (canvasWidth - width) / 2f
    val top = (canvasHeight - height) / 2f
    return Rect(left, top, left + width, top + height)
}

@Composable
private fun RowScope.ModePill(
    modifier: Modifier,
    mode: LayoutMode,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val icon: ImageVector = when (mode) {
        LayoutMode.SMART_FIT -> Icons.Rounded.AutoFixHigh
        LayoutMode.SMART_FILL -> Icons.Rounded.OpenInFull
        LayoutMode.ORIGINAL -> Icons.Rounded.AspectRatio
    }
    val label = when (mode) {
        LayoutMode.SMART_FIT -> "Smart fit"
        LayoutMode.SMART_FILL -> "Fill"
        LayoutMode.ORIGINAL -> "Original"
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RotationPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colors.secondary else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onSecondary else colors.onSurface,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(84.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
}
