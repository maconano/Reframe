package com.reframe.player.ui.home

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
import com.reframe.player.ui.library.WelcomeTipCard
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
                        contentDescription = "Settings",
                        tint = colors.onSurface,
                    )
                }
            }
        }

        item(key = "hero") {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                when {
                    loading -> {
                        Text(text = "Home", style = MaterialTheme.typography.displaySmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Looking through your videos…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    !state.hasRealVideos -> {
                        Text(
                            text = "Your videos,\nperfectly framed.",
                            style = MaterialTheme.typography.displaySmall,
                            color = colors.onBackground,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Reframe finds the real picture inside every video, removes baked-in bars and rotates it to fit your screen.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    else -> {
                        Text(
                            text = "What are we\nwatching?",
                            style = MaterialTheme.typography.displaySmall,
                            color = colors.onBackground,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${state.realVideoCount} videos in your library · ${state.reframableCount} can be reframed automatically",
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

        if (!loading && state.welcomeTipVisible) {
            item(key = "welcome-tip") {
                WelcomeTipCard(
                    samples = state.sampleVideos,
                    loader = loader,
                    onOpenVideo = { video ->
                        onDismissTip()
                        onOpenVideo(video)
                    },
                    onDismiss = onDismissTip,
                    modifier = Modifier.padding(horizontal = 20.dp),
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
                        title = "Reframed for you",
                        subtitle = "${state.reframableCount} with bars removed",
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
                    text = "Your week in videos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (state.weekTotalMs > 0L) {
                        val activeDays = state.week.count { it.sessions > 0 }
                        "${formatWatchTime(state.weekTotalMs)} watched · $activeDays active ${if (activeDays == 1) "day" else "days"}"
                    } else {
                        "See your watch time, top videos and streaks"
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
                    text = "I'm feeling lucky",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (enabled) "Play a random video from your library" else "Add a video to get started",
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
