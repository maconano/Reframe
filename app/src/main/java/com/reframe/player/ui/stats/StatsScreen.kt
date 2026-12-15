package com.reframe.player.ui.stats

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
import com.reframe.player.ui.components.ReframeMark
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ReframeMark(size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Reframe",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(text = "Stats", style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Your watching habits, measured on this device.",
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
                            text = "WATCH TIME",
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
                        label = "Videos watched",
                    )
                    StatTile(
                        modifier = Modifier.weight(1f),
                        value = state.sessionCount.toString(),
                        label = "Sessions",
                    )
                    StatTile(
                        modifier = Modifier.weight(1f),
                        value = formatWatchTime(state.averagePerDayMs),
                        label = "Avg per day",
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
                    text = "Highlights",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HighlightTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = if (state.streakDays == 1) "1 day" else "${state.streakDays} days",
                        label = "Current streak",
                    )
                    HighlightTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.AutoFixHigh,
                        value = "${(state.reframedShare * 100f).roundToInt()}%",
                        label = "Watch time on reframed videos",
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HighlightTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Tune,
                        value = state.layoutUsage.firstOrNull()?.mode?.title ?: "—",
                        label = "Most used layout",
                    )
                    HighlightTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.VideoLibrary,
                        value = "${state.libraryWatched} of ${state.libraryTotal}",
                        label = "Library videos watched",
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
                        Text("Clear watch history")
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "All-time: ${formatWatchTime(state.allTimeWatchedMs)} across ${state.allTimeSessions} sessions",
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
            title = { Text("Clear watch history?") },
            text = {
                Text("This removes all watch time, streaks and top videos. It can't be undone.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearHistory()
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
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
                Text(text = "Last 7 days", style = MaterialTheme.typography.titleMedium)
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
                    "Best day: ${dayShort(best.date)} · ${formatWatchTime(best.watchedMs)}"
                } else {
                    "Nothing watched in the last 7 days yet."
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
            Text(text = "Most watched", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = state.range.caption.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (top.isEmpty()) {
                Text(
                    text = "Nothing watched in this range yet.",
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
                                text = "${if (video.plays == 1) "1 play" else "${video.plays} plays"} · ${formatWatchTime(video.watchedMs)}",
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
            Text(text = "Layouts used", style = MaterialTheme.typography.titleMedium)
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
                        text = item.mode.title,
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
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(text = "Recent activity", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            state.recent.forEach { session ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.videoTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
            Text(text = "No watch time yet", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Play a video and your daily watch time, favourite clips, layouts and streaks will show up here.",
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
                Text("Play something")
            }
        }
    }
}
