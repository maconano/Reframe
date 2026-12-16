package com.reframe.player.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.reframe.player.data.model.FrameAnalysis
import com.reframe.player.data.model.VideoItem
import com.reframe.player.data.model.VideoSource
import com.reframe.player.data.model.formatBytes
import com.reframe.player.data.model.formatDuration
import com.reframe.player.data.model.formatRelativeTime
import com.reframe.player.domain.AspectRatioLabel
import com.reframe.player.domain.LayoutMode
import com.reframe.player.domain.LayoutPlan
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Bottom sheet with everything Reframe knows about the current video: file facts, playback
 * position, what the analyzer found and which transform is currently applied.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoInfoSheet(
    video: VideoItem,
    analysis: FrameAnalysis?,
    isAnalyzing: Boolean,
    layoutMode: LayoutMode,
    rotationOverride: Int?,
    plan: LayoutPlan?,
    videoAspect: Float?,
    positionMs: Long,
    durationMs: Long,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        VideoInfoContent(
            video = video,
            analysis = analysis,
            isAnalyzing = isAnalyzing,
            layoutMode = layoutMode,
            rotationOverride = rotationOverride,
            plan = plan,
            videoAspect = videoAspect,
            positionMs = positionMs,
            durationMs = durationMs,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun VideoInfoContent(
    video: VideoItem,
    analysis: FrameAnalysis?,
    isAnalyzing: Boolean,
    layoutMode: LayoutMode,
    rotationOverride: Int?,
    plan: LayoutPlan?,
    videoAspect: Float?,
    positionMs: Long,
    durationMs: Long,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val metrics = analysis?.takeIf { !it.failed }?.metrics
    val effectiveDuration = durationMs.takeIf { it > 0L } ?: video.durationMs
    val aspect = videoAspect ?: video.aspect

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(text = "Video details", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                SourcePill(source = video.source)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = video.path ?: video.uri.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(16.dp))
            InfoCard(title = "File") {
                InfoRow("Duration", formatDuration(effectiveDuration))
                InfoDivider()
                InfoRow(
                    label = "Resolution",
                    value = if (video.width > 0 && video.height > 0) {
                        "${video.width} × ${video.height} · ${AspectRatioLabel.label(aspect)}"
                    } else {
                        "Unknown"
                    },
                )
                InfoDivider()
                InfoRow("Size", formatBytes(video.sizeBytes))
                InfoDivider()
                InfoRow("Folder", video.bucket.ifBlank { "—" })
                InfoDivider()
                InfoRow("Added", formatTimestamp(video.dateAddedMs))
            }

            Spacer(Modifier.height(12.dp))
            InfoCard(title = "Playback") {
                InfoRow(
                    label = "Position",
                    value = "${formatDuration(positionMs)} of ${formatDuration(effectiveDuration)}" +
                        if (effectiveDuration > 0L) {
                            " · ${(positionMs.toFloat() / effectiveDuration * 100f).roundToInt().coerceIn(0, 100)}%"
                        } else {
                            ""
                        },
                )
                InfoDivider()
                InfoRow("Layout", layoutMode.title)
                InfoDivider()
                InfoRow(
                    label = "Rotation",
                    value = when {
                        rotationOverride != null -> "Manual · ${rotationOverride}°"
                        plan == null -> "Automatic"
                        plan.isRotated -> "Automatic · turned ${plan.rotationDegrees}°"
                        else -> "Automatic · upright"
                    },
                )
            }

            Spacer(Modifier.height(12.dp))
            InfoCard(title = "Smart fit analysis") {
                when {
                    metrics != null -> {
                        InfoRow("Detected", metrics.description)
                        InfoDivider()
                        InfoRow(
                            label = "Content bounds",
                            value = String.format(
                                Locale.US,
                                "L %d%% · T %d%% · R %d%% · B %d%%",
                                (analysis.bounds.left * 100f).roundToInt(),
                                (analysis.bounds.top * 100f).roundToInt(),
                                (analysis.bounds.right * 100f).roundToInt(),
                                (analysis.bounds.bottom * 100f).roundToInt(),
                            ),
                        )
                        InfoDivider()
                        InfoRow(
                            label = "Confidence",
                            value = "${(analysis.confidence * 100f).roundToInt()}% · ${analysis.validFrames} of ${analysis.totalFrames} frames",
                        )
                        InfoDivider()
                        InfoRow("Analyzed", formatRelativeTime(analysis.updatedAtMs))
                    }
                    isAnalyzing -> InfoRow("Detected", "Sampling frames…")
                    analysis?.failed == true -> InfoRow("Detected", "Not supported on this device")
                    else -> InfoRow("Detected", "Not analyzed yet")
                }
                if (plan != null) {
                    InfoDivider()
                    InfoRow(
                        label = "Applied",
                        value = buildString {
                            if (plan.isRotated) append("Rotated ${plan.rotationDegrees}°") else append("Upright")
                            append(" · ")
                            append(String.format(Locale.US, "%.2f×", plan.scale))
                            append(" zoom")
                        },
                    )
                    InfoDivider()
                    InfoRow(
                        label = "Screen use",
                        value = if (layoutMode == LayoutMode.SMART_FILL) {
                            "Fills · ${(plan.visibleContentFraction * 100f).roundToInt()}% kept"
                        } else {
                            "${(plan.coverage * 100f).roundToInt()}% covered"
                        },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onDismiss,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Done")
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SourcePill(source: VideoSource) {
    val colors = MaterialTheme.colorScheme
    val label = when (source) {
        VideoSource.DEVICE -> "On device"
        VideoSource.IMPORTED -> "Imported"
        VideoSource.SAMPLE -> "Demo clip"
    }
    Surface(
        shape = CircleShape,
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun InfoCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title.uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(112.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun InfoDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

private val TIMESTAMP_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", Locale.getDefault())

private fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return "—"
    return runCatching {
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(TIMESTAMP_FORMAT)
    }.getOrDefault("—")
}
