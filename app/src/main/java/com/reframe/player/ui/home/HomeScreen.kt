package com.reframe.player.ui.home

import com.reframe.player.ui.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reframe.player.data.ThumbnailLoader
import com.reframe.player.data.model.VideoItem
import com.reframe.player.ui.components.ReframeMark
import com.reframe.player.ui.library.AccessBanner
import com.reframe.player.ui.library.ContinueWatchingSection
import com.reframe.player.ui.library.LibrarySkeleton
import com.reframe.player.ui.library.LibraryUiState
import com.reframe.player.ui.library.ReframedCard
import com.reframe.player.ui.library.ScanStatusCard
import com.reframe.player.ui.library.SectionHeader
import com.reframe.player.ui.library.WelcomeTipDialog
import com.reframe.player.ui.stats.StatsUiState
import com.reframe.player.ui.stats.formatWatchTime
import com.reframe.player.util.MediaAccess

@Composable
fun HomeScreen(
    state: LibraryUiState,
    stats: StatsUiState,
    loader: ThumbnailLoader,
    accessRequested: Boolean,
    onOpenVideo: (VideoItem) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit,
    onLucky: () -> Unit,
    onAllowAccess: () -> Unit,
    onImport: () -> Unit,
    onAnalyzeAll: () -> Unit,
    onCancelScan: () -> Unit,
    onDismissTip: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val loading = state.isLoading && state.videos.isEmpty()

    if (!loading && state.welcomeTipVisible) {
        WelcomeTipDialog(
            samples = state.sampleVideos,
            loader = loader,
            onOpenVideo = { video ->
                onDismissTip()
                onOpenVideo(video)
            },
            onDismiss = onDismissTip,
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(top = 10.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item(key = "top-bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReframeMark(size = 38.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Reframe",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = tr("Settings", "设置"),
                        tint = colors.onSurface,
                    )
                }
            }
        }

        item(key = "hero") {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                when {
                    loading -> {
                        Text(text = tr("Home", "首页"), style = MaterialTheme.typography.displaySmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = tr("Looking through your videos…", "正在查找你的视频…"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    !state.hasRealVideos -> {
                        Text(
                            text = tr("Your videos,\nperfectly framed.", "你的视频，完美呈现。"),
                            style = MaterialTheme.typography.displaySmall,
                            color = colors.onBackground,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = tr("Removes baked-in bars and rotates videos to fit your screen.", "去除内嵌黑边并旋转视频以适配屏幕。"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    else -> {
                        Text(
                            text = tr("What are we\nwatching?", "今天看点什么？"),
                            style = MaterialTheme.typography.displaySmall,
                            color = colors.onBackground,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = tr("${state.realVideoCount} videos · ${state.reframableCount} reframable", "${state.realVideoCount} 个视频 · ${state.reframableCount} 个可优化"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (!loading) {
            item(key = "lucky") {
                LuckyCard(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    enabled = state.videos.isNotEmpty(),
                    onClick = onLucky,
                )
            }
        }

        if (!loading && state.access != MediaAccess.FULL) {
            item(key = "access-banner") {
                AccessBanner(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    access = state.access,
                    accessRequested = accessRequested,
                    onAllowAccess = onAllowAccess,
                    onImport = onImport,
                )
            }
        }

        if (loading) {
            item(key = "skeleton") {
                LibrarySkeleton(columns = 2)
            }
        }

        if (!loading && state.hasRealVideos && (state.isScanning || state.unscannedCount > 0)) {
            item(key = "scan-card") {
                ScanStatusCard(
                    state = state,
                    onAnalyzeAll = onAnalyzeAll,
                    onCancelScan = onCancelScan,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        if (!loading && state.continueWatching.isNotEmpty()) {
            item(key = "continue") {
                ContinueWatchingSection(
                    videos = state.continueWatching,
                    loader = loader,
                    onOpenVideo = onOpenVideo,
                )
            }
        }

        if (!loading && stats.allTimeSessions > 0) {
            item(key = "stats-teaser") {
                StatsTeaserCard(
                    state = stats,
                    onClick = onOpenStats,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        if (!loading && state.reframedVideos.isNotEmpty()) {
            item(key = "reframed") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = tr("Reframed for you", "为你优化"),
                        subtitle = tr("${state.reframableCount} with bars removed", "${state.reframableCount} 个已去除黑边"),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(state.reframedVideos, key = { it.item.key }) { video ->
                            ReframedCard(
                                video = video,
                                loader = loader,
                                onClick = { onOpenVideo(video.item) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Compact "this week" summary that opens the full Stats page. */
@Composable
private fun StatsTeaserCard(
    state: StatsUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(colors.onSecondaryContainer.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Insights,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("Your week in videos", "本周观看"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (state.weekTotalMs > 0L) {
                        val activeDays = state.week.count { it.sessions > 0 }
                        tr("${formatWatchTime(state.weekTotalMs)} watched · $activeDays active ${if (activeDays == 1) "day" else "days"}", "已观看 ${formatWatchTime(state.weekTotalMs)} · $activeDays 天有观看")
                    } else {
                        tr("Watch time, top videos, streaks", "观看时长、常看视频、连续观看")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSecondaryContainer.copy(alpha = 0.8f),
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** Google-style "I'm feeling lucky" button: a single prominent tap plays a random library video. */
@Composable
private fun LuckyCard(
    modifier: Modifier = Modifier,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = if (enabled) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (enabled) colors.onPrimary else colors.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Casino,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("I'm feeling lucky", "手气不错"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (enabled) tr("Play a random video", "随机播放一个视频") else tr("Add a video to get started", "添加视频后即可开始"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (enabled) colors.onPrimary.copy(alpha = 0.85f) else colors.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}
