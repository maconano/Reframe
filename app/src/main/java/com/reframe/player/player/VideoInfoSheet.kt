package com.reframe.player.player

import com.reframe.player.ui.i18n.tr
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.reframe.player.ui.components.ReframeSheet
import com.reframe.player.ui.components.titleText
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
    ReframeSheet(onDismissRequest = onDismiss) {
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
            Text(text = tr("Video details", "视频详情"), style = MaterialTheme.typography.headlineSmall)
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
            InfoCard(title = tr("File", "文件")) {
                InfoRow(tr("Duration", "时长"), formatDuration(effectiveDuration))
                InfoDivider()
                InfoRow(
                    label = tr("Resolution", "分辨率"),
                    value = if (video.width > 0 && video.height > 0) {
                        "${video.width} × ${video.height} · ${AspectRatioLabel.label(aspect)}"
                    } else {
                        tr("Unknown", "未知")
                    },
                )
                InfoDivider()
                InfoRow(tr("Size", "大小"), formatBytes(video.sizeBytes))
                InfoDivider()
                InfoRow(tr("Folder", "文件夹"), video.bucket.ifBlank { "—" })
                InfoDivider()
                InfoRow(tr("Added", "添加时间"), formatTimestamp(video.dateAddedMs))
            }

            Spacer(Modifier.height(12.dp))
            InfoCard(title = tr("Playback", "播放")) {
                InfoRow(
                    label = tr("Position", "播放位置"),
                    value = tr("${formatDuration(positionMs)} of ${formatDuration(effectiveDuration)}", "${formatDuration(positionMs)} / ${formatDuration(effectiveDuration)}") +
                        if (effectiveDuration > 0L) {
                            " · ${(positionMs.toFloat() / effectiveDuration * 100f).roundToInt().coerceIn(0, 100)}%"
                        } else {
                            ""
                        },
                )
                InfoDivider()
                InfoRow(tr("Layout", "布局"), layoutMode.titleText())
                InfoDivider()
                InfoRow(
                    label = tr("Rotation", "旋转"),
                    value = when {
                        rotationOverride != null -> tr("Manual · ${rotationOverride}°", "手动 · ${rotationOverride}°")
                        plan == null -> tr("Automatic", "自动")
                        plan.isRotated -> tr("Automatic · turned ${plan.rotationDegrees}°", "自动 · 旋转 ${plan.rotationDegrees}°")
                        else -> tr("Automatic · upright", "自动 · 保持正向")
                    },
                )
            }

            Spacer(Modifier.height(12.dp))
            InfoCard(title = tr("Smart fit analysis", "Smart fit 分析")) {
                when {
                    metrics != null -> {
                        InfoRow(tr("Detected", "检测结果"), metrics.description)
                        InfoDivider()
                        InfoRow(
                            label = tr("Content bounds", "内容边界"),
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
                            label = tr("Confidence", "置信度"),
                            value = tr("${(analysis.confidence * 100f).roundToInt()}% · ${analysis.validFrames} of ${analysis.totalFrames} frames", "${(analysis.confidence * 100f).roundToInt()}% · ${analysis.validFrames}/${analysis.totalFrames} 帧"),
                        )
                        InfoDivider()
                        InfoRow(tr("Analyzed", "分析时间"), formatRelativeTime(analysis.updatedAtMs))
                    }
                    isAnalyzing -> InfoRow(tr("Detected", "检测结果"), tr("Sampling frames…", "正在采样帧…"))
                    analysis?.failed == true -> InfoRow(tr("Detected", "检测结果"), tr("Not supported on this device", "此设备不支持"))
                    else -> InfoRow(tr("Detected", "检测结果"), tr("Not analyzed yet", "尚未分析"))
                }
                if (plan != null) {
                    InfoDivider()
                    InfoRow(
                        label = tr("Applied", "实际应用"),
                        value = buildString {
                            if (plan.isRotated) append(tr("Rotated ${plan.rotationDegrees}°", "旋转 ${plan.rotationDegrees}°")) else append(tr("Upright", "保持正向"))
                            append(" · ")
                            append(String.format(Locale.US, "%.2f×", plan.scale))
                            append(tr(" zoom", " 倍"))
                        },
                    )
                    InfoDivider()
                    InfoRow(
                        label = tr("Screen use", "屏幕利用率"),
                        value = if (layoutMode == LayoutMode.SMART_FILL) {
                            tr("Fills · ${(plan.visibleContentFraction * 100f).roundToInt()}% kept", "铺满 · 保留 ${(plan.visibleContentFraction * 100f).roundToInt()}%")
                        } else {
                            tr("${(plan.coverage * 100f).roundToInt()}% covered", "覆盖 ${(plan.coverage * 100f).roundToInt()}%")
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
            Text(tr("Done", "完成"))
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SourcePill(source: VideoSource) {
    val colors = MaterialTheme.colorScheme
    val label = when (source) {
        VideoSource.DEVICE -> tr("On device", "本机")
        VideoSource.IMPORTED -> tr("Imported", "已导入")
        VideoSource.SAMPLE -> tr("Demo clip", "演示片")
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

private fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return "—"
    return runCatching {
        val pattern = if (com.reframe.player.ui.i18n.AppLocale.isChinese) "yyyy年M月d日 · HH:mm" else "MMM d, yyyy · h:mm a"
        val format = DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(format)
    }.getOrDefault("—")
}
