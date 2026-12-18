package com.reframe.player.ui.stats

import com.reframe.player.ui.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reframe.player.data.ThumbnailLoader
import com.reframe.player.data.model.VideoItem
import com.reframe.player.data.model.formatRelativeTime
import com.reframe.player.ui.components.VideoThumbnail
import kotlin.math.roundToInt

@Composable
fun StatsScreen(
    state: StatsUiState,
    loader: ThumbnailLoader,
    onRangeSelected: (StatsRange) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onPlayRandom: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var confirmClear by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(top = 10.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "title") {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(text = tr("Stats", "统计"), style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tr("Measured on this device.", "仅在本机统计。"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        if (!state.isLoading && state.allTimeSessions == 0) {
            item(key = "empty") {
                StatsEmptyCard(
                    onPlayRandom = onPlayRandom,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            return@LazyColumn
        }

        item(key = "range") {
            RangePills(
                selected = state.range,
                onSelected = onRangeSelected,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        item(key = "hero") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(32.dp),
                    color = colors.primary,
                    contentColor = colors.onPrimary,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                        Text(
                            text = tr("WATCH TIME", "观看时长"),
                            style = MaterialTheme.typography.labelMedium,
                            letterSpacing = 1.2.sp,
                            color = colors.onPrimary.copy(alpha = 0.82f),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = formatWatchTime(state.totalWatchedMs),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = state.range.caption.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onPrimary.copy(alpha = 0.86f),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        modifier = Modifier.weight(1f),
                        value = state.videosWatched.toString(),
                        label = tr("Videos watched", "观看视频数"),
                    )
                    StatTile(
                        modifier = Modifier.weight(1f),
                        value = state.sessionCount.toString(),
                        label = tr("Sessions", "观看次数"),
                    )
                    StatTile(
                        modifier = Modifier.weight(1f),
                        value = formatWatchTime(state.averagePerDayMs),
                        label = tr("Avg per day", "日均"),
                    )
                }
            }
        }

        item(key = "week-chart") {
            WeekChartCard(state = state, modifier = Modifier.padding(horizontal = 20.dp))
        }

        item(key = "top") {
            MostWatchedCard(
                state = state,
                loader = loader,
                onOpenVideo = onOpenVideo,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        item(key = "highlights") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = tr("Highlights", "亮点"),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HighlightTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = if (state.streakDays == 1) tr("1 day", "1 天") else tr("${state.streakDays} days", "${state.streakDays} 天"),
                        label = tr("Current streak", "当前连续观看"),
                    )
                    HighlightTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.AutoFixHigh,
                        value = "${(state.reframedShare * 100f).roundToInt()}%",
                        label = tr("Reframed watch time", "优化后观看时长"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HighlightTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Tune,
                        value = state.layoutUsage.firstOrNull()?.mode?.let { modeTitle(it) } ?: "—",
                        label = tr("Most used layout", "最常用布局"),
                    )
                    HighlightTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.VideoLibrary,
                        value = tr("${state.libraryWatched} of ${state.libraryTotal}", "${state.libraryWatched}/${state.libraryTotal}"),
                        label = tr("Library watched", "已观看视频库"),
                    )
                }
            }
        }

        if (state.layoutUsage.isNotEmpty()) {
            item(key = "layout-usage") {
                LayoutUsageCard(
                    usage = state.layoutUsage,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        if (state.recent.isNotEmpty()) {
            item(key = "recent") {
                RecentActivityCard(
                    state = state,
                    loader = loader,
                    onOpenVideo = onOpenVideo,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        if (state.allTimeSessions > 0) {
            item(key = "clear") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    OutlinedButton(
                        onClick = { confirmClear = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Clear watch history", "清空观看记录"))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = tr("All-time: ${formatWatchTime(state.allTimeWatchedMs)} across ${state.allTimeSessions} sessions", "累计：${formatWatchTime(state.allTimeWatchedMs)}，共 ${state.allTimeSessions} 次观看"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tr("Clear watch history?", "清空观看记录？")) },
            text = {
                Text(tr("This removes all watch time, streaks and top videos.", "这将清除所有观看时长、连续观看和常看视频数据。"))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearHistory()
                }) { Text(tr("Clear", "清空")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(tr("Cancel", "取消")) }
            },
        )
    }
}

@Composable
private fun RangePills(
    selected: StatsRange,
    onSelected: (StatsRange) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatsRange.entries.forEach { range ->
            val isSelected = range == selected
            Surface(
                onClick = { onSelected(range) },
                modifier = Modifier.weight(1f),
                shape = CircleShape,
                color = if (isSelected) colors.primary else colors.surfaceContainerHigh,
                contentColor = if (isSelected) colors.onPrimary else colors.onSurface,
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = range.label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WeekChartCard(
    state: StatsUiState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = tr("Last 7 days", "最近 7 天"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatWatchTime(state.weekTotalMs),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
            }
            Spacer(Modifier.height(14.dp))
            WeekBarChart(week = state.week)
            Spacer(Modifier.height(10.dp))
            val best = state.bestDay
            Text(
                text = if (best != null) {
                    tr("Best day: ${dayShort(best.date)} · ${formatWatchTime(best.watchedMs)}", "最佳一天：${dayShort(best.date)} · ${formatWatchTime(best.watchedMs)}")
                } else {
                    tr("Nothing watched in the last 7 days yet.", "最近 7 天还没有观看记录。")
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WeekBarChart(
    week: List<DayBucket>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val maxMs = week.maxOfOrNull { it.watchedMs }?.coerceAtLeast(1L) ?: 1L
    val barArea = 128.dp
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        week.forEach { bucket ->
            val fraction = (bucket.watchedMs.toFloat() / maxMs).coerceIn(0f, 1f)
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barArea),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    // Subtle full-height track.
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(11.dp))
                            .background(colors.surfaceContainerHigh),
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        if (bucket.watchedMs > 0L) {
                            Text(
                                text = formatBarValue(bucket.watchedMs),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (bucket.isToday) colors.primary else colors.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .height(((barArea - 22.dp) * fraction).coerceAtLeast(6.dp))
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        if (bucket.isToday) colors.primary else colors.secondary.copy(alpha = 0.72f),
                                    ),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = dayInitial(bucket.date),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (bucket.isToday) FontWeight.ExtraBold else FontWeight.Normal,
                    color = if (bucket.isToday) colors.primary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatBarValue(ms: Long): String {
    val totalMinutes = ms / 60_000L
    return when {
        totalMinutes < 1L -> "<1m"
        totalMinutes < 60L -> "${totalMinutes}m"
        else -> {
            val hours = totalMinutes / 60f
            if (hours >= 10f) "${hours.roundToInt()}h"
            else String.format(java.util.Locale.US, "%.1fh", hours)
        }
    }
}

@Composable
private fun MostWatchedCard(
    state: StatsUiState,
    loader: ThumbnailLoader,
    onOpenVideo: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val top = state.topVideos
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(text = tr("Most watched", "观看最多"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = state.range.caption.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (top.isEmpty()) {
                Text(
                    text = tr("Nothing watched in this range yet.", "该时间范围内还没有观看记录。"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            } else {
                val maxMs = top.first().watchedMs.coerceAtLeast(1L)
                top.forEachIndexed { index, video ->
                    val item = video.item
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = item != null) { item?.let(onOpenVideo) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(76.dp)
                                .aspectRatio(16f / 10f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (item != null) {
                                VideoThumbnail(
                                    item = item,
                                    loader = loader,
                                    modifier = Modifier.fillMaxSize(),
                                    contentDescription = null,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = video.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tr("${if (video.plays == 1) "1 play" else "${video.plays} plays"} · ${formatWatchTime(video.watchedMs)}", "${video.plays} 次 · ${formatWatchTime(video.watchedMs)}"),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(7.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainerHighest),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((video.watchedMs.toFloat() / maxMs).coerceIn(0.04f, 1f))
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(if (index == 0) colors.primary else colors.primary.copy(alpha = 0.55f)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightTile(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                minLines = 2,
            )
        }
    }
}

@Composable
private fun LayoutUsageCard(
    usage: List<LayoutUsage>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val barColors = listOf(colors.primary, colors.secondary, colors.tertiary)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(text = tr("Layouts used", "布局使用"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                usage.forEachIndexed { index, item ->
                    Box(
                        modifier = Modifier
                            .weight(item.share.coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(barColors[index % barColors.size]),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            usage.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(barColors[index % barColors.size]),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = modeTitle(item.mode),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(item.share * 100f).roundToInt()}% · ${formatWatchTime(item.watchedMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentActivityCard(
    state: StatsUiState,
    loader: ThumbnailLoader,
    onOpenVideo: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(text = tr("Recent activity", "最近记录"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            state.recent.forEach { entry ->
                val session = entry.session
                val item = entry.item
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = item != null) { item?.let(onOpenVideo) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(76.dp)
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item != null) {
                            VideoThumbnail(
                                item = item,
                                loader = loader,
                                modifier = Modifier.fillMaxSize(),
                                contentDescription = null,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.videoTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${formatSessionLength(session.watchedMs)} · ${formatRelativeTime(session.startedAtMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsEmptyCard(
    onPlayRandom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = colors.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Insights,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(text = tr("No watch time yet", "暂无观看记录"), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr("Watch a video to start tracking your stats.", "观看视频后即可开始统计。"),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onPlayRandom,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Play something", "随便看点什么"))
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun modeTitle(mode: com.reframe.player.domain.LayoutMode): String = when (mode) {
    com.reframe.player.domain.LayoutMode.SMART_FIT -> "Smart fit"
    com.reframe.player.domain.LayoutMode.SMART_FILL -> tr("Fill screen", "铺满屏幕")
    com.reframe.player.domain.LayoutMode.ORIGINAL -> tr("Original", "原始画面")
}
