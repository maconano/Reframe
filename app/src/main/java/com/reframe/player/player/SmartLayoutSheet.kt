package com.reframe.player.player

import com.reframe.player.ui.i18n.trc
import com.reframe.player.ui.i18n.tr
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.reframe.player.data.model.LocalModelResult
import com.reframe.player.domain.EnhanceLevel
import com.reframe.player.data.model.VideoItem
import com.reframe.player.domain.ContentBounds
import com.reframe.player.domain.LayoutMode
import com.reframe.player.domain.LayoutPlan
import com.reframe.player.ui.components.ReframeSheet
import com.reframe.player.ui.components.descriptionText
import com.reframe.player.ui.components.icon
import com.reframe.player.ui.components.shortTitle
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
    localModelsEnabled: Boolean = false,
    enhanceEnabled: Boolean = true,
    enhanceLevel: EnhanceLevel = EnhanceLevel.STANDARD,
    followEnabled: Boolean = true,
    enhanceEligible: Boolean = true,
    followAvailable: Boolean = false,
    localResult: LocalModelResult? = null,
    localAnalyzing: Boolean = false,
    onLocalModelsEnabledChange: (Boolean) -> Unit = {},
    onEnhanceEnabledChange: (Boolean) -> Unit = {},
    onFollowEnabledChange: (Boolean) -> Unit = {},
    onAnalyzeLocal: () -> Unit = {},
    excluded: Boolean = false,
    onExcludedChange: (Boolean) -> Unit = {},
) {
    ReframeSheet(onDismissRequest = onDismiss) {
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
            localModelsEnabled = localModelsEnabled,
            enhanceEnabled = enhanceEnabled,
            enhanceLevel = enhanceLevel,
            followEnabled = followEnabled,
            enhanceEligible = enhanceEligible,
            followAvailable = followAvailable,
            localResult = localResult,
            localAnalyzing = localAnalyzing,
            onLocalModelsEnabledChange = onLocalModelsEnabledChange,
            onEnhanceEnabledChange = onEnhanceEnabledChange,
            onFollowEnabledChange = onFollowEnabledChange,
            onAnalyzeLocal = onAnalyzeLocal,
            excluded = excluded,
            onExcludedChange = onExcludedChange,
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
    localModelsEnabled: Boolean,
    enhanceEnabled: Boolean,
    enhanceLevel: EnhanceLevel,
    followEnabled: Boolean,
    enhanceEligible: Boolean,
    followAvailable: Boolean,
    localResult: LocalModelResult?,
    localAnalyzing: Boolean,
    onLocalModelsEnabledChange: (Boolean) -> Unit,
    onEnhanceEnabledChange: (Boolean) -> Unit,
    onFollowEnabledChange: (Boolean) -> Unit,
    onAnalyzeLocal: () -> Unit,
    excluded: Boolean,
    onExcludedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val metrics = analysis?.takeIf { !it.failed }?.metrics
    val bounds = analysis?.takeIf { !it.failed }?.bounds ?: ContentBounds.FULL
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
            Text(text = tr("Smart layout", "智能布局"), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(2.dp))
        Text(
            text = tr("How this video fits your screen.", "此视频如何适配你的屏幕。"),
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
                title = tr("Original frame", "原始画面"),
                subtitle = when {
                    metrics != null -> metrics.badge
                    isAnalyzing -> tr("Sampling frames…", "正在采样帧…")
                    else -> tr("Full frame", "完整画面")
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
                title = tr("On your screen", "在你的屏幕上"),
                subtitle = screenPreviewSubtitle(plan, layoutMode),
                isScreenPreview = true,
                frameAspect = frameAspect,
                bounds = bounds,
                plan = plan,
            )
        }

        Spacer(Modifier.height(22.dp))
        Text(text = tr("Layout", "布局"), style = MaterialTheme.typography.labelLarge)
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
                text = layoutMode.descriptionText(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )

            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = tr("Rotation", "旋转"), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (rotationOverride == null) tr("Automatic", "自动") else tr("Manual · ${rotationOverride}°", "手动 · ${rotationOverride}°"),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (rotationOverride == null) colors.secondary else colors.primary,
                )
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RotationPill(label = tr("Auto", "自动"), selected = rotationOverride == null, onClick = { onRotationSelected(null) })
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
                        label = tr("Detected", "检测结果"),
                        value = if (metrics != null) {
                            if (metrics.isReframable) {
                                tr("${metrics.contentLabel} picture · ${(bounds.area * 100f).roundToInt()}% of the frame", "${metrics.contentLabel} 画面 · 占画框 ${(bounds.area * 100f).roundToInt()}%")
                            } else {
                                tr("Full ${metrics.frameLabel} frame · no bars", "完整 ${metrics.frameLabel} 画面 · 无黑边")
                            }
                        } else {
                            "—"
                        },
                    )
                    StatDivider()
                    StatRow(
                        label = tr("Frame", "画面"),
                        value = if (metrics != null && video.width > 0) {
                            "${metrics.frameLabel} · ${video.width}×${video.height}"
                        } else {
                            "—"
                        },
                    )
                    StatDivider()
                    StatRow(
                        label = tr("Applied", "实际应用"),
                        value = plan?.let {
                            buildString {
                                if (it.isRotated) append(tr("Rotated ${it.rotationDegrees}°", "旋转 ${it.rotationDegrees}°")) else append(tr("No rotation", "不旋转"))
                                append(" · ")
                                append(String.format(Locale.US, "%.2f×", it.scale))
                                append(tr(" zoom", " 倍"))
                            }
                        } ?: "—",
                    )
                    StatDivider()
                    StatRow(
                        label = tr("Screen use", "屏幕利用率"),
                        value = plan?.let {
                            if (layoutMode == LayoutMode.SMART_FILL) {
                                tr("Fills · ${(it.visibleContentFraction * 100f).roundToInt()}% kept", "铺满 · 保留 ${(it.visibleContentFraction * 100f).roundToInt()}%")
                            } else {
                                tr("${(it.coverage * 100f).roundToInt()}% covered", "覆盖 ${(it.coverage * 100f).roundToInt()}%")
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
                        text = tr("Sampling frames…", "正在采样帧…"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else if (analysis != null && analysis.failed) {
                    Text(
                        text = tr("Couldn't analyze this video · full frame used", "无法分析此视频 · 已使用完整画面"),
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
                        text = tr("${analysis.validFrames}/${analysis.totalFrames} frames · ${(analysis.confidence * 100f).roundToInt()}% confidence", "${analysis.validFrames}/${analysis.totalFrames} 帧 · 置信度 ${(analysis.confidence * 100f).roundToInt()}%"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = tr("No clear bars found · full frame used", "未发现明显黑边 · 已使用完整画面"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            // ---------------------------------------------------------------- local models
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = tr("Video enhancement", "视频增强"), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = tr("On-device AI · nothing leaves your phone", "端侧 AI · 所有处理都在本机完成"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = localModelsEnabled,
                    onCheckedChange = onLocalModelsEnabledChange,
                )
            }
            if (localModelsEnabled) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = colors.surfaceContainerHigh,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        LocalModelRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = tr("Quality enhancement", "画质增强"),
                            subtitle = if (enhanceLevel == EnhanceLevel.GENERATIVE) {
                                tr("AI generative SR · up to 4K", "AI 生成式超分 · 最高 4K")
                            } else {
                                tr("GPU reconstruction · up to 4K", "GPU 重建超分 · 最高 4K")
                            },
                            checked = enhanceEnabled && enhanceEligible,
                            enabled = enhanceEligible,
                            onCheckedChange = onEnhanceEnabledChange,
                        )
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f))
                        LocalModelRow(
                            icon = Icons.Rounded.CenterFocusStrong,
                            title = tr("Person follow", "人物跟随"),
                            subtitle = when {
                                followAvailable ->
                                    tr("Subject found · ${localResult?.trackPoints?.size ?: 0} keyframes · fan-cam framing", "已找到人物 · ${localResult?.trackPoints?.size ?: 0} 个关键帧 · 自动跟拍")
                                localResult?.trackScanned == true -> tr("No clear subject found", "未检测到清晰的人物主体")
                                else -> tr("Not analyzed yet", "尚未分析")
                            },
                            checked = followEnabled && followAvailable,
                            enabled = followAvailable,
                            onCheckedChange = onFollowEnabledChange,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                val scanned = localResult?.trackScanned == true || localResult?.enhancementScanned == true
                OutlinedButton(
                    onClick = onAnalyzeLocal,
                    enabled = !localAnalyzing,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (localAnalyzing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            localAnalyzing -> tr("Analyzing on-device…", "正在本地分析…")
                            scanned -> tr("Re-analyze this video", "重新分析此视频")
                            else -> tr("Analyze this video", "分析此视频")
                        },
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = colors.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    LocalModelRow(
                        icon = Icons.Rounded.VisibilityOff,
                        title = tr("Exclude from library", "从视频库排除"),
                        subtitle = tr("Hide from the list and random play", "不在列表中显示，也不会被随机播放"),
                        checked = excluded,
                        enabled = true,
                        onCheckedChange = onExcludedChange,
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
                Text(if (isReanalyzing) tr("Analyzing…", "分析中…") else tr("Re-analyze", "重新分析"), maxLines = 1)
            }
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Done", "完成"), maxLines = 1)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun screenPreviewSubtitle(plan: LayoutPlan?, layoutMode: LayoutMode): String {
    if (plan == null) return trc("Measuring this screen…", "正在测量屏幕…")
    val coverage = (plan.coverage * 100f).roundToInt()
    return when {
        layoutMode == LayoutMode.SMART_FILL ->
            if (plan.isRotated) trc("Turned ${plan.rotationDegrees}° · fills all", "旋转 ${plan.rotationDegrees}° · 完全铺满") else trc("Fills the screen", "铺满屏幕")
        plan.isRotated -> trc("Turned ${plan.rotationDegrees}° · $coverage% screen", "旋转 ${plan.rotationDegrees}° · 占屏幕 $coverage%")
        else -> trc("Upright · $coverage% screen", "正向 · 占屏幕 $coverage%")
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
    val icon: ImageVector = mode.icon()
    val label = mode.shortTitle()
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
private fun LocalModelRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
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
