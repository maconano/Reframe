package com.reframe.player.ui.library

import com.reframe.player.ui.i18n.trc
import com.reframe.player.ui.i18n.tr
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.reframe.player.data.ThumbnailLoader
import com.reframe.player.data.model.VideoItem
import com.reframe.player.data.model.formatDuration
import com.reframe.player.data.model.formatRelativeTime
import com.reframe.player.ui.components.ReframeSheet
import com.reframe.player.ui.components.VideoThumbnail
import com.reframe.player.util.MediaAccess

@Composable
fun StatusPill(text: String, pulsing: Boolean) {
    val transition = rememberInfiniteTransition(label = "status-pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "status-alpha",
    )
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pulsing) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = alpha)),
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(text = text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun SortMenu(current: LibrarySort, onSelected: (LibrarySort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Rounded.Sort,
                contentDescription = tr("Sort videos", "排序"),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            LibrarySort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(sortLabel(option), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = {
                        if (option == current) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        } else {
                            Spacer(Modifier.size(24.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    },
                )
            }
        }
    }
}

/** Toggles the video list between the multi-column grid and the single-column list. */
@Composable
fun ViewModeButton(current: LibraryViewMode, onToggle: () -> Unit) {
    val list = current == LibraryViewMode.LIST
    IconButton(onClick = onToggle) {
        Icon(
            imageVector = if (list) Icons.Rounded.GridView else Icons.Rounded.ViewList,
            contentDescription = if (list) {
                tr("Switch to grid view", "切换到网格视图")
            } else {
                tr("Switch to list view", "切换到列表视图")
            },
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun SearchPill(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = tr("Search videos", "搜索视频"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    innerTextField()
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("Clear search", "清除搜索"),
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        },
    )
}

private fun filterIcon(filter: LibraryFilter): ImageVector = when (filter) {
    LibraryFilter.ALL -> Icons.Rounded.VideoLibrary
    LibraryFilter.FAVORITE -> Icons.Rounded.Favorite
    LibraryFilter.SMART -> Icons.Rounded.AutoFixHigh
    LibraryFilter.ENHANCE -> Icons.Rounded.AutoAwesome
    LibraryFilter.FOLLOW -> Icons.Rounded.CenterFocusStrong
    LibraryFilter.PORTRAIT -> Icons.Rounded.StayCurrentPortrait
    LibraryFilter.LANDSCAPE -> Icons.Rounded.CropLandscape
    LibraryFilter.DEMO -> Icons.Rounded.PlayCircle
}

/**
 * Single-row, horizontally scrollable filter chips. Keeping the chips on one line leaves more of
 * the screen for the video grid; the active chip is scrolled into view whenever the selection
 * changes from elsewhere (reset, header expanding again after a collapse, …).
 */
@Composable
fun FilterRow(
    selected: LibraryFilter,
    onSelected: (LibraryFilter) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
    showEnhance: Boolean = true,
    showFollow: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    // Feature filters are hidden while the matching switch is off in Settings. The enhancement
    // filter is gone entirely: every video is upscaled to 4K now, so it would match everything.
    val filters = remember(showFollow) {
        LibraryFilter.entries.filter { filter ->
            when (filter) {
                LibraryFilter.ENHANCE -> false
                LibraryFilter.FOLLOW -> showFollow
                else -> true
            }
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(selected) {
        val index = filters.indexOf(selected)
        if (index < 0) return@LaunchedEffect
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index }
        val fullyVisible = item != null && item.offset >= 0 && item.offset + item.size <= info.viewportEndOffset
        if (!fullyVisible) {
            val target = if (index == 0) 0 else (index - 1).coerceAtMost(filters.lastIndex)
            listState.animateScrollToItem(target)
        }
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(filters, key = { it.name }) { filter ->
            val isSelected = filter == selected
            Surface(
                onClick = { onSelected(filter) },
                shape = CircleShape,
                color = if (isSelected) colors.primary else colors.surfaceContainerHigh,
                contentColor = if (isSelected) colors.onPrimary else colors.onSurface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = filterIcon(filter),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = filterLabel(filter),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Access banner
// ------------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccessBanner(
    modifier: Modifier = Modifier,
    access: MediaAccess,
    accessRequested: Boolean,
    onAllowAccess: () -> Unit,
    onImport: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val denied = access == MediaAccess.NONE && accessRequested
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(colors.secondary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (access == MediaAccess.NONE) Icons.Rounded.PhotoLibrary else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = colors.secondary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            access == MediaAccess.PARTIAL -> tr("Only selected videos are visible", "仅显示部分视频")
                            denied -> tr("Access is turned off", "访问权限已关闭")
                            else -> tr("See the videos on this device", "查看本机视频")
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            access == MediaAccess.PARTIAL ->
                                tr("Only some videos are shared.", "仅共享了部分视频。")
                            denied ->
                                tr("Import files, or enable access in Settings.", "导入文件，或在设置中开启访问权限。")
                            else ->
                                tr("Browse your gallery or import a file. Nothing leaves your phone.", "浏览图库或导入文件，所有处理都在本机完成。")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSecondaryContainer.copy(alpha = 0.82f),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onAllowAccess,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.secondary,
                        contentColor = colors.onSecondary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = when {
                            access == MediaAccess.PARTIAL -> tr("Allow all videos", "允许访问全部视频")
                            denied -> tr("Open settings", "打开设置")
                            else -> tr("Allow access", "允许访问")
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (!denied) {
                    OutlinedButton(
                        onClick = onImport,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.secondary.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSecondaryContainer),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Import file", "导入文件"), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Sections
// ------------------------------------------------------------------------------------------------

@Composable
fun SectionHeader(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    horizontalPadding: androidx.compose.ui.unit.Dp = 20.dp,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun filterLabel(filter: LibraryFilter): String = when (filter) {
    LibraryFilter.ALL -> tr("All", "全部")
    LibraryFilter.FAVORITE -> tr("Favorites", "收藏")
    LibraryFilter.SMART -> tr("Reframed", "已优化")
    LibraryFilter.ENHANCE -> tr("Enhance", "画质增强")
    LibraryFilter.FOLLOW -> tr("Follow", "人物跟随")
    LibraryFilter.PORTRAIT -> tr("Portrait", "竖屏")
    LibraryFilter.LANDSCAPE -> tr("Landscape", "横屏")
    LibraryFilter.DEMO -> tr("Demo clips", "演示片")
}

@Composable
fun sortLabel(sort: LibrarySort): String = when (sort) {
    LibrarySort.RECENT -> tr("Recently added", "最近添加")
    LibrarySort.NAME -> tr("Name", "名称")
    LibrarySort.FOLDER -> tr("By folder", "按文件夹")
    LibrarySort.DURATION -> tr("Longest first", "时长最长")
    LibrarySort.SIZE -> tr("Largest first", "文件最大")
}

fun sectionTitle(filter: LibraryFilter): String = when (filter) {
    LibraryFilter.ALL -> trc("All videos", "全部视频")
    LibraryFilter.FAVORITE -> trc("Favorite videos", "收藏的视频")
    LibraryFilter.SMART -> trc("Reframed videos", "已优化视频")
    LibraryFilter.ENHANCE -> trc("4K-enhanced videos", "4K 画质增强视频")
    LibraryFilter.FOLLOW -> trc("Follow-ready videos", "可人物跟随的视频")
    LibraryFilter.PORTRAIT -> trc("Portrait videos", "竖屏视频")
    LibraryFilter.LANDSCAPE -> trc("Landscape videos", "横屏视频")
    LibraryFilter.DEMO -> trc("Demo clips", "演示片")
}

@Composable
fun ContinueWatchingSection(
    videos: List<LibraryVideo>,
    loader: ThumbnailLoader,
    onOpenVideo: (VideoItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = tr("Continue watching", "继续观看"), subtitle = null)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(videos, key = { it.item.key }) { video ->
                ContinueWatchingCard(video = video, loader = loader, onClick = { onOpenVideo(video.item) })
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    video: LibraryVideo,
    loader: ThumbnailLoader,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = Modifier
            .width(286.dp)
            .height(178.dp)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        VideoThumbnail(
            item = video.item,
            loader = loader,
            modifier = Modifier.fillMaxSize(),
            contentDescription = null,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.35f to Color.Black.copy(alpha = 0.08f),
                        1f to Color.Black.copy(alpha = 0.86f),
                    ),
                ),
        )
        video.badge?.let { badge ->
            OverlayBadge(
                text = badge,
                icon = Icons.Rounded.CropFree,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Text(
                text = video.item.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val progress = video.progress
            Text(
                text = if (progress != null) {
                    tr("${formatDuration(progress.remainingMs)} left · ${formatRelativeTime(progress.updatedAtMs)}", "剩余 ${formatDuration(progress.remainingMs)} · ${formatRelativeTime(progress.updatedAtMs)}")
                } else {
                    video.item.durationLabel
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
            )
            Spacer(Modifier.height(10.dp))
            val fraction = progress?.fraction ?: 0f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

@Composable
fun DemoCard(
    video: LibraryVideo,
    loader: ThumbnailLoader,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerLow,
        modifier = Modifier.width(288.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            ) {
                VideoThumbnail(
                    item = video.item,
                    loader = loader,
                    modifier = Modifier.fillMaxSize(),
                    contentDescription = null,
                )
                val badge = video.badge
                if (badge != null) {
                    OverlayBadge(
                        text = badge,
                        icon = Icons.Rounded.CropFree,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                    )
                } else if (!video.isAnalyzed && video.isScanning) {
                    OverlayBadge(
                        text = tr("Scanning…", "扫描中…"),
                        icon = Icons.Rounded.AutoFixHigh,
                        containerColor = Color.Black.copy(alpha = 0.62f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = video.item.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = video.item.note ?: tr("Bundled demo clip", "内置演示片"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = tr("Watch with Smart fit", "用 Smart fit 观看"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun HowItWorksCard(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(text = tr("How Smart fit works", "Smart fit 如何工作"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = tr("Videos are analyzed once, then reframed live.", "视频只分析一次，之后实时适配。"),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            HowItWorksSteps()
        }
    }
}

@Composable
private fun HowItWorksSteps() {
    HowItWorksStep(
        number = "1",
        icon = Icons.Rounded.Search,
        title = tr("Find the real picture", "找到真实画面"),
        body = tr("Finds solid bars in sampled frames.", "在采样帧中识别纯色黑边。"),
    )
    Spacer(Modifier.height(14.dp))
    HowItWorksStep(
        number = "2",
        icon = Icons.Rounded.Rotate90DegreesCw,
        title = tr("Pick the best rotation", "选择最佳旋转角度"),
        body = tr("Picks the rotation with the largest picture.", "自动选择画面最大的旋转角度。"),
    )
    Spacer(Modifier.height(14.dp))
    HowItWorksStep(
        number = "3",
        icon = Icons.Rounded.CropFree,
        title = tr("Fit or fill", "适应或填充"),
        body = tr("Smart fit keeps every pixel. Fill zooms to cover the screen.", "Smart fit 保留每个像素，填充模式放大铺满屏幕。"),
    )
}

/**
 * First-run tip shown once as a popup over Home: a short explanation of Smart fit plus the bundled
 * demo clips to try. Dismissing it hides the popup for good (it can be re-enabled in Settings).
 */
@Composable
fun WelcomeTipDialog(
    samples: List<LibraryVideo>,
    loader: ThumbnailLoader,
    onOpenVideo: (VideoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    WelcomeTipContent(
                        samples = samples,
                        loader = loader,
                        onOpenVideo = onOpenVideo,
                        onDismiss = onDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeTipContent(
    samples: List<LibraryVideo>,
    loader: ThumbnailLoader,
    onOpenVideo: (VideoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column {
        Column(modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Welcome to Reframe", "欢迎使用 Reframe"),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tr("How Smart fit works", "Smart fit 如何工作"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("Dismiss welcome tip", "关闭欢迎提示"),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                HowItWorksSteps()
                Spacer(Modifier.height(20.dp))
            }

            if (samples.isNotEmpty()) {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(text = tr("Try a demo clip", "试试演示片"), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tr("${samples.size} bundled clips", "内置 ${samples.size} 个片段"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(samples, key = { it.item.key }) { video ->
                        DemoCard(video = video, loader = loader, onClick = { onOpenVideo(video.item) })
                    }
                }
            }

            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp)) {
                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Got it", "知道了"))
                }
            }
    }
}

@Composable
private fun HowItWorksStep(
    number: String,
    icon: ImageVector,
    title: String,
    body: String,
) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "$number · $title", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Video cards
// ------------------------------------------------------------------------------------------------

@Composable
fun VideoCard(
    video: LibraryVideo,
    loader: ThumbnailLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f),
            ) {
                VideoThumbnail(
                    item = video.item,
                    loader = loader,
                    modifier = Modifier.fillMaxSize(),
                    contentDescription = null,
                )

                val badge = video.badge
                when {
                    badge != null -> OverlayBadge(
                        text = badge,
                        icon = Icons.Rounded.CropFree,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(9.dp),
                    )
                    !video.isAnalyzed && video.isScanning -> OverlayBadge(
                        text = tr("Scanning…", "扫描中…"),
                        icon = Icons.Rounded.AutoFixHigh,
                        containerColor = Color.Black.copy(alpha = 0.62f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(9.dp),
                    )
                    video.item.isSample -> OverlayBadge(
                        text = tr("Demo", "演示"),
                        icon = null,
                        containerColor = colors.tertiaryContainer,
                        contentColor = colors.onTertiaryContainer,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(9.dp),
                    )
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(9.dp),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                ) {
                    Text(
                        text = video.item.durationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                val fraction = video.progress?.fraction
                if (fraction != null && video.progress.isInProgress) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                                .height(4.dp)
                                .background(colors.primary),
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 13.dp)) {
                Text(
                    text = video.item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val aspectLabel = video.metrics?.contentLabel ?: video.item.resolutionLabel
                Text(
                    text = buildString {
                        append(aspectLabel)
                        if (video.item.durationMs > 0L) {
                            append(" · ")
                            append(video.item.durationLabel)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Single-column list row: thumbnail on the left, title and metadata on the right. */
@Composable
fun VideoListRow(
    video: LibraryVideo,
    loader: ThumbnailLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(132.dp)
                    .height(82.dp)
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                VideoThumbnail(
                    item = video.item,
                    loader = loader,
                    modifier = Modifier.fillMaxSize(),
                    contentDescription = null,
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                ) {
                    Text(
                        text = video.item.durationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
                val fraction = video.progress?.fraction
                if (fraction != null && video.progress.isInProgress) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                                .height(3.dp)
                                .background(colors.primary),
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = video.item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (video.isFavorite) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                val aspectLabel = video.metrics?.contentLabel ?: video.item.resolutionLabel
                Text(
                    text = buildString {
                        append(aspectLabel)
                        if (video.item.durationMs > 0L) {
                            append(" · ")
                            append(video.item.durationLabel)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = video.item.bucket,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (video.badge != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = video.badge.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OverlayBadge(
    text: String,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Empty & loading states
// ------------------------------------------------------------------------------------------------

@Composable
fun EmptyLibraryNote(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Text(tr("No demo clips found", "未找到演示片"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                tr("Import a video from your device to start using Smart fit.", "从设备导入视频即可开始使用 Smart fit。"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun EmptyFilterState(
    modifier: Modifier = Modifier,
    query: String,
    filter: LibraryFilter = LibraryFilter.ALL,
    onClear: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val title = when {
        query.isNotBlank() -> tr("No matches for “$query”", "没有找到“$query”")
        filter == LibraryFilter.FAVORITE -> tr("No favorites yet", "还没有收藏的视频")
        filter == LibraryFilter.ENHANCE -> tr("No videos to enhance yet", "还没有可增强的视频")
        filter == LibraryFilter.FOLLOW -> tr("No followed subjects yet", "还没有可人物跟随的视频")
        else -> tr("Nothing here yet", "这里还没有内容")
    }
    val body = when {
        query.isNotBlank() -> tr("Try another search.", "换个关键词试试。")
        filter == LibraryFilter.FAVORITE -> tr("Tap the heart in the player to save videos here.", "在播放页点击右上角的爱心即可收藏视频。")
        filter == LibraryFilter.ENHANCE -> tr("Every video is upscaled to 4K during playback.", "播放时所有视频都会增强至 4K 画质。")
        filter == LibraryFilter.FOLLOW -> tr("Run the scan in Settings.", "可在设置中运行扫描。")
        else -> tr("Try another search.", "换个关键词试试。")
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onClear, shape = CircleShape) {
                Text(tr("Show all videos", "显示全部视频"))
            }
        }
    }
}

@Composable
fun LibrarySkeleton(columns: Int) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeleton-alpha",
    )
    Column(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(columns) {
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)),
                        )
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(14.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)),
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(11.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha * 0.8f)),
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Home / Videos / Settings building blocks
// ------------------------------------------------------------------------------------------------

/** Compact horizontal card for the "Reframed for you" shelf on the Home page. */
@Composable
fun ReframedCard(
    video: LibraryVideo,
    loader: ThumbnailLoader,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = colors.surfaceContainerLow,
        modifier = Modifier.width(224.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f),
            ) {
                VideoThumbnail(
                    item = video.item,
                    loader = loader,
                    modifier = Modifier.fillMaxSize(),
                    contentDescription = null,
                )
                video.badge?.let { badge ->
                    OverlayBadge(
                        text = badge,
                        icon = Icons.Rounded.CropFree,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                ) {
                    Text(
                        text = video.item.durationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)) {
                Text(
                    text = video.item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = buildString {
                        video.metrics?.contentLabel?.let { append(it) }
                        if (video.item.isSample) {
                            if (isNotEmpty()) append(" · ")
                            append(tr("Demo clip", "演示片"))
                        } else if (video.item.bucket.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(video.item.bucket)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Pill that opens the folder picker; shows the active folder or "All folders". */
@Composable
fun FolderChip(
    folder: String?,
    folderCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = if (folder != null) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (folder != null) colors.onSecondaryContainer else colors.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = folder ?: tr("All folders", "全部文件夹"),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
            if (folder != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$folderCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSecondaryContainer.copy(alpha = 0.75f),
                )
            }
            Spacer(Modifier.width(2.dp))
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSheet(
    folders: List<FolderCount>,
    selected: String?,
    totalCount: Int,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ReframeSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(text = tr("Folders", "文件夹"), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "__all__") {
                    FolderRow(
                        name = tr("All folders", "全部文件夹"),
                        count = totalCount,
                        selected = selected == null,
                        onClick = { onSelect(null) },
                    )
                }
                items(folders, key = { it.name }) { folder ->
                    FolderRow(
                        name = folder.name,
                        count = folder.count,
                        selected = selected == folder.name,
                        onClick = { onSelect(folder.name) },
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FolderRow(
    name: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.onPrimaryContainer.copy(alpha = 0.75f) else colors.onSurfaceVariant,
            )
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Explains the scan state and gives the user explicit control: analyze every remaining video or
 * stop a running scan. Used on Home and Settings.
 */
@Composable
fun ScanStatusCard(
    state: LibraryUiState,
    onAnalyzeAll: () -> Unit,
    onCancelScan: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val scanning = state.isScanning
    val total = state.scanTotal.coerceAtLeast(1)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = colors.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (scanning) tr("Scanning your library", "正在扫描视频库") else tr("${state.unscannedCount} videos not scanned yet", "还有 ${state.unscannedCount} 个视频未扫描"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (scanning) {
                            tr("Checked ${state.scanDone} of ${state.scanTotal} videos", "已检查 ${state.scanDone}/${state.scanTotal} 个视频")
                        } else {
                            tr("Newest ${minOf(LibraryViewModel.AUTO_ANALYZE_LIMIT, state.realVideoCount)} scanned automatically.", "已自动扫描最新的 ${minOf(LibraryViewModel.AUTO_ANALYZE_LIMIT, state.realVideoCount)} 个视频。")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            if (scanning) {
                LinearProgressIndicator(
                    progress = { (state.scanDone.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = colors.primary,
                    trackColor = colors.surfaceContainerHighest,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${((state.scanDone.toFloat() / total) * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onCancelScan) {
                        Text(tr("Stop scanning", "停止扫描"))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onAnalyzeAll,
                        enabled = state.unscannedCount > 0,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = if (state.unscannedCount > 0) tr("Analyze all ${state.unscannedCount}", "全部扫描 ${state.unscannedCount} 个") else tr("All caught up", "已全部扫描"),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    if (onOpenSettings != null) {
                        TextButton(onClick = onOpenSettings) {
                            Text(tr("Settings", "设置"))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Popup listing every video whose format could not be decoded on this device, with previews so
 * they can still be recognised and opened.
 */
@Composable
fun UnsupportedVideosDialog(
    videos: List<LibraryVideo>,
    loader: ThumbnailLoader,
    onOpenVideo: (VideoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(32.dp),
                color = colors.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(top = 18.dp)) {
                    Row(
                        modifier = Modifier.padding(start = 20.dp, end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = colors.onSecondaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Unsupported videos", "不支持的视频"),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tr(
                                    "${videos.size} can't be decoded on this device",
                                    "有 ${videos.size} 个视频无法在本机解码",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = tr("Close", "关闭"),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (videos.isEmpty()) {
                        Text(
                            text = tr("No unsupported videos", "没有不支持的视频"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .heightIn(max = 430.dp)
                                .padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(videos, key = { it.item.key }) { video ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onOpenVideo(video.item) }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(76.dp)
                                            .aspectRatio(16f / 10f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(colors.surfaceContainerHighest),
                                    ) {
                                        VideoThumbnail(
                                            item = video.item,
                                            loader = loader,
                                            modifier = Modifier.fillMaxSize(),
                                            contentDescription = null,
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = video.item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = buildString {
                                                append(video.item.resolutionLabel)
                                                if (video.item.durationMs > 0L) {
                                                    append(" · ")
                                                    append(video.item.durationLabel)
                                                }
                                                append(" · ")
                                                append(tr("Format not supported", "格式不支持"))
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = tr("Play", "播放"),
                                        tint = colors.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                        Button(
                            onClick = onDismiss,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 12.dp),
                        ) {
                            Text(tr("Done", "完成"))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
