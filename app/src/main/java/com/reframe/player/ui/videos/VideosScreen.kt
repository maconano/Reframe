package com.reframe.player.ui.videos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.reframe.player.data.ThumbnailLoader
import com.reframe.player.data.model.VideoItem
import com.reframe.player.ui.i18n.tr
import com.reframe.player.ui.library.AccessBanner
import com.reframe.player.ui.library.DemoCard
import com.reframe.player.ui.library.EmptyFilterState
import com.reframe.player.ui.library.EmptyLibraryNote
import com.reframe.player.ui.library.FilterRow
import com.reframe.player.ui.library.FolderChip
import com.reframe.player.ui.library.FolderSheet
import com.reframe.player.ui.library.HowItWorksCard
import com.reframe.player.ui.library.LibraryFilter
import com.reframe.player.ui.library.LibrarySkeleton
import com.reframe.player.ui.library.LibrarySort
import com.reframe.player.ui.library.LibraryUiState
import com.reframe.player.ui.library.LibraryVideo
import com.reframe.player.ui.library.LibraryViewMode
import com.reframe.player.ui.library.SearchPill
import com.reframe.player.ui.library.SectionHeader
import com.reframe.player.ui.library.SortMenu
import com.reframe.player.ui.library.StatusPill
import com.reframe.player.ui.library.UnsupportedVideosDialog
import com.reframe.player.ui.library.VideoCard
import com.reframe.player.ui.library.VideoListRow
import com.reframe.player.ui.library.ViewModeButton
import com.reframe.player.util.MediaAccess
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun VideosScreen(
    state: LibraryUiState,
    loader: ThumbnailLoader,
    accessRequested: Boolean,
    onOpenVideo: (VideoItem) -> Unit,
    onPlayRandom: () -> Unit,
    onImport: () -> Unit,
    onAllowAccess: () -> Unit,
    onAnalyzeAll: () -> Unit,
    onCancelScan: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterSelected: (LibraryFilter) -> Unit,
    onSortSelected: (LibrarySort) -> Unit,
    onFolderSelected: (String?) -> Unit,
    onViewModeSelected: (LibraryViewMode) -> Unit,
    onResetFilters: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val toggleViewMode: () -> Unit = {
        onViewModeSelected(
            if (state.viewMode == LibraryViewMode.LIST) LibraryViewMode.GRID else LibraryViewMode.LIST,
        )
    }

    if (!state.hasRealVideos) {
        OnboardingLibrary(
            state = state,
            loader = loader,
            accessRequested = accessRequested,
            onOpenVideo = onOpenVideo,
            onImport = onImport,
            onAllowAccess = onAllowAccess,
        )
        return
    }

    var folderSheetOpen by rememberSaveable { mutableStateOf(false) }
    var unsupportedOpen by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        val spacing = 14.dp
        val columns = ((maxWidth - 44.dp + spacing) / (164.dp + spacing)).toInt().coerceAtLeast(2)

        if (state.visibleVideos.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize()) {
                VideosTopBar(
                    state = state,
                    showSearch = false,
                    onSearchClick = {},
                    onSortSelected = onSortSelected,
                    onViewModeToggle = toggleViewMode,
                )
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    VideosControls(
                        state = state,
                        onShowUnsupported = { unsupportedOpen = true },
                        onQueryChange = onQueryChange,
                        onFilterSelected = onFilterSelected,
                        onAnalyzeAll = onAnalyzeAll,
                        onCancelScan = onCancelScan,
                        onOpenFolders = { folderSheetOpen = true },
                    )
                }
                Box(modifier = Modifier.padding(20.dp)) {
                    EmptyFilterState(
                        query = state.query,
                        filter = state.filter,
                        onClear = onResetFilters,
                    )
                }
            }
        } else {
            val entries = remember(state.sections) { buildEntries(state.sections) }
            // Item 0 is the controls block, so the fast scroller's labels need a matching slot.
            val labels = remember(entries) { listOf("") + sectionLabels(entries) }
            val gridState = rememberLazyGridState()
            val scope = rememberCoroutineScope()

            // A new filter / search / sort starts from the top. On a plain return from the player
            // the saved key matches, so the restored scroll position is kept instead of jumping
            // back to the top.
            val filterKey = "${state.query}|${state.filter}|${state.sort}|${state.folder}"
            var lastFilterKey by rememberSaveable { mutableStateOf(filterKey) }
            LaunchedEffect(filterKey) {
                if (filterKey != lastFilterKey) {
                    lastFilterKey = filterKey
                    if (gridState.firstVisibleItemIndex != 0 || gridState.firstVisibleItemScrollOffset != 0) {
                        gridState.scrollToItem(0)
                    }
                }
            }

            // The title bar stays pinned; the search / filter block scrolls away naturally as the
            // first grid item, so dragging the list always moves content 1:1 with the finger.
            val controlsHidden by remember {
                derivedStateOf {
                    gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                VideosTopBar(
                    state = state,
                    showSearch = controlsHidden,
                    onSearchClick = {
                        scope.launch { gridState.animateScrollToItem(0) }
                    },
                    onSortSelected = onSortSelected,
                    onViewModeToggle = toggleViewMode,
                )

                val isList = state.viewMode == LibraryViewMode.LIST
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isList) 1 else columns),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 24.dp,
                            top = 0.dp,
                            bottom = 124.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalArrangement = Arrangement.spacedBy(if (isList) 10.dp else spacing),
                    ) {
                        item(key = "controls", span = { GridItemSpan(maxLineSpan) }) {
                            VideosControls(
                                state = state,
                                onShowUnsupported = { unsupportedOpen = true },
                                onQueryChange = onQueryChange,
                                onFilterSelected = onFilterSelected,
                                onAnalyzeAll = onAnalyzeAll,
                                onCancelScan = onCancelScan,
                                onOpenFolders = { folderSheetOpen = true },
                            )
                        }
                        itemsIndexed(
                            items = entries,
                            key = { _, entry -> entry.key },
                            span = { _, entry ->
                                if (entry is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                            },
                        ) { _, entry ->
                            when (entry) {
                                is GridEntry.Header -> SectionHeader(
                                    title = entry.title,
                                    subtitle = if (entry.count == 1) tr("1 video", "1 个视频") else tr("${entry.count} videos", "${entry.count} 个视频"),
                                    horizontalPadding = 0.dp,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                                is GridEntry.Cell -> if (isList) {
                                    VideoListRow(
                                        video = entry.video,
                                        loader = loader,
                                        onClick = { onOpenVideo(entry.video.item) },
                                        modifier = Modifier.animateItem(),
                                    )
                                } else {
                                    VideoCard(
                                        video = entry.video,
                                        loader = loader,
                                        onClick = { onOpenVideo(entry.video.item) },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                        }
                    }

                    if (entries.size > 24) {
                        FastScroller(
                            gridState = gridState,
                            labels = labels,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 1.dp, top = 10.dp, bottom = 10.dp)
                                .width(FAST_SCROLLER_CONTAINER_WIDTH)
                                .fillMaxHeight(),
                        )
                    }

                    if (state.hasRealVideos || state.access == MediaAccess.FULL) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExtendedFloatingActionButton(
                                onClick = onPlayRandom,
                                shape = RoundedCornerShape(22.dp),
                                containerColor = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer,
                                icon = { Icon(Icons.Rounded.Casino, contentDescription = null) },
                                text = { Text(tr("Random", "随机播放")) },
                            )
                            ExtendedFloatingActionButton(
                                onClick = onImport,
                                shape = RoundedCornerShape(22.dp),
                                containerColor = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer,
                                icon = {
                                    if (state.isImporting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = LocalContentColor.current,
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                    }
                                },
                                text = { Text(if (state.isImporting) tr("Importing…", "正在导入…") else tr("Import", "导入")) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (folderSheetOpen) {
        FolderSheet(
            folders = state.activeFolders,
            selected = state.folder,
            totalCount = state.videos.size,
            onSelect = { folder ->
                onFolderSelected(folder)
                folderSheetOpen = false
            },
            onDismiss = { folderSheetOpen = false },
        )
    }

    if (unsupportedOpen) {
        UnsupportedVideosDialog(
            videos = state.unsupportedVideos,
            loader = loader,
            onOpenVideo = { video ->
                unsupportedOpen = false
                onOpenVideo(video)
            },
            onDismiss = { unsupportedOpen = false },
        )
    }
}

@Composable
private fun VideosTopBar(
    state: LibraryUiState,
    showSearch: Boolean,
    onSearchClick: () -> Unit,
    onSortSelected: (LibrarySort) -> Unit,
    onViewModeToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.background,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = tr("Videos", "视频"), style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.weight(1f))
            if (state.isScanning) {
                StatusPill(
                    text = tr("Scanning ${state.scanDone}/${state.scanTotal.coerceAtLeast(1)}", "正在扫描 ${state.scanDone}/${state.scanTotal.coerceAtLeast(1)}"),
                    pulsing = true,
                )
            } else {
                val count = state.realVideoCount
                StatusPill(text = if (count == 1) tr("1 video", "1 个视频") else tr("$count videos", "$count 个视频"), pulsing = false)
            }
            if (showSearch) {
                IconButton(onClick = onSearchClick) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = tr("Search videos", "搜索视频"),
                        tint = colors.onSurface,
                    )
                }
            }
            ViewModeButton(current = state.viewMode, onToggle = onViewModeToggle)
            SortMenu(current = state.sort, onSelected = onSortSelected)
        }
    }
}

@Composable
private fun VideosControls(
    state: LibraryUiState,
    onShowUnsupported: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterSelected: (LibraryFilter) -> Unit,
    onAnalyzeAll: () -> Unit,
    onCancelScan: () -> Unit,
    onOpenFolders: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    state.isScanning -> if (state.realVideoCount > state.scanTotal) {
                        tr("Scanning your latest videos…", "正在扫描最新视频…")
                    } else {
                        tr("Scanning your videos…", "正在扫描你的视频…")
                    }
                    state.unscannedCount > 0 ->
                        tr("${state.reframableCount} of ${state.analyzedCount} can be reframed", "已扫描的 ${state.analyzedCount} 个中有 ${state.reframableCount} 个可优化")
                    else ->
                        tr("${state.reframableCount} of ${state.realVideoCount} can be reframed", "${state.realVideoCount} 个中有 ${state.reframableCount} 个可优化")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (!state.isScanning && state.unsupportedCount > 0) {
                TextButton(onClick = onShowUnsupported) {
                    Text(tr("View unsupported", "查看不支持"))
                }
            }
            when {
                state.isScanning -> TextButton(onClick = onCancelScan) { Text(tr("Stop", "停止")) }
                state.unscannedCount > 0 -> TextButton(onClick = onAnalyzeAll) { Text(tr("Analyze all", "全部扫描")) }
            }
        }
        Spacer(Modifier.height(8.dp))
        SearchPill(query = state.query, onQueryChange = onQueryChange)
        Spacer(Modifier.height(12.dp))
        FilterRow(
            selected = state.filter,
            onSelected = onFilterSelected,
            contentPadding = PaddingValues(horizontal = 0.dp),
            showEnhance = state.localModelsEnabled,
            showFollow = state.localModelsEnabled,
        )
        if (state.activeFolders.size > 1 || state.folder != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolderChip(
                    folder = state.folder,
                    folderCount = state.visibleVideos.size,
                    onClick = onOpenFolders,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = tr("${state.visibleVideos.size} shown", "显示 ${state.visibleVideos.size} 个"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OnboardingLibrary(
    state: LibraryUiState,
    loader: ThumbnailLoader,
    accessRequested: Boolean,
    onOpenVideo: (VideoItem) -> Unit,
    onImport: () -> Unit,
    onAllowAccess: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(top = 10.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "title") {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(text = tr("Videos", "视频"), style = MaterialTheme.typography.displaySmall)
            }
        }
        item(key = "access") {
            AccessBanner(
                modifier = Modifier.padding(horizontal = 20.dp),
                access = state.access,
                accessRequested = accessRequested,
                onAllowAccess = onAllowAccess,
                onImport = onImport,
            )
        }
        if (state.isLoading) {
            item(key = "skeleton") { LibrarySkeleton(columns = 2) }
        } else {
            item(key = "demo-header") {
                SectionHeader(
                    title = tr("Try a demo clip", "试试演示片"),
                    subtitle = if (state.sampleVideos.isEmpty()) null else tr("${state.sampleVideos.size} bundled", "内置 ${state.sampleVideos.size} 个"),
                )
            }
            item(key = "demo-row") {
                if (state.sampleVideos.isEmpty()) {
                    EmptyLibraryNote(modifier = Modifier.padding(horizontal = 20.dp))
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(state.sampleVideos, key = { it.item.key }) { video ->
                            DemoCard(video = video, loader = loader, onClick = { onOpenVideo(video.item) })
                        }
                    }
                }
            }
            item(key = "how-it-works") {
                HowItWorksCard(modifier = Modifier.padding(horizontal = 20.dp))
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Grouped grid model
// ------------------------------------------------------------------------------------------------

private sealed interface GridEntry {
    val key: String

    data class Header(val title: String, val count: Int, override val key: String) : GridEntry
    data class Cell(val video: LibraryVideo, override val key: String) : GridEntry
}

private fun buildEntries(sections: List<com.reframe.player.ui.library.VideoSection>): List<GridEntry> = buildList {
    sections.forEachIndexed { sectionIndex, section ->
        add(GridEntry.Header(section.title, section.videos.size, "h:$sectionIndex:${section.title}"))
        section.videos.forEach { video ->
            add(GridEntry.Cell(video, "v:${video.item.key}"))
        }
    }
}

/** For every grid item, the title of the section it belongs to (used by the fast scroller bubble). */
private fun sectionLabels(entries: List<GridEntry>): List<String> {
    var current = ""
    return entries.map { entry ->
        if (entry is GridEntry.Header && entry.title.isNotBlank()) current = entry.title
        current
    }
}

// ------------------------------------------------------------------------------------------------
// Fast scroller
// ------------------------------------------------------------------------------------------------

@Composable
private fun FastScroller(
    gridState: LazyGridState,
    labels: List<String>,
    modifier: Modifier = Modifier,
) {
    val total = gridState.layoutInfo.totalItemsCount
    if (total <= 1 || labels.isEmpty()) return
    FastScrollerContent(gridState = gridState, labels = labels, modifier = modifier)
}

@Composable
private fun FastScrollerContent(
    gridState: LazyGridState,
    labels: List<String>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragLabel by remember { mutableStateOf<String?>(null) }

    val derivedFraction by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val count = info.totalItemsCount
            if (count <= 1) {
                0f
            } else {
                val first = info.visibleItemsInfo.firstOrNull()
                val itemHeight = (first?.size?.height ?: 1).coerceAtLeast(1)
                val offsetY = (first?.offset?.y ?: 0).toFloat()
                val offsetFraction = (offsetY / itemHeight).coerceIn(0f, 1f)
                ((gridState.firstVisibleItemIndex + offsetFraction) / (count - 1)).coerceIn(0f, 1f)
            }
        }
    }
    val fraction = if (dragging) dragFraction else derivedFraction
    val lastIndex = labels.lastIndex
    val currentIndex = (fraction * lastIndex).roundToInt().coerceIn(0, lastIndex)
    // While dragging always show the section that the thumb points at; otherwise the top section.
    val bubbleLabel = (if (dragging) dragLabel else labels.getOrNull(currentIndex))
        ?.takeIf { it.isNotBlank() }
        ?: labels.getOrNull(currentIndex).orEmpty()

    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val trackHeightPx = with(density) { maxHeight.toPx() }
        val trackWidthPx = with(density) { 4.dp.toPx() }
        val thumbWidthPx = with(density) { 7.dp.toPx() }
        val thumbHeightPx = with(density) { 56.dp.toPx() }.coerceAtMost(trackHeightPx * 0.35f)
        val travel = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val thumbTop = fraction * travel
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val labelWidthPx = with(density) { FAST_SCROLLER_BUBBLE_WIDTH.toPx() }
        val bubbleGapPx = with(density) { 12.dp.toPx() }
        // The bubble lives inside the wide container (left of the touch strip), so its width is
        // never coerced by the narrow strip. `width(160.dp)` inside a 26dp parent would be
        // squeezed to 26dp and clip the label down to nothing / a single dot.
        val bubbleX = (containerWidthPx - labelWidthPx - bubbleGapPx).coerceAtLeast(0f).toInt()
        val bubbleHeightPx = with(density) { 40.dp.toPx() }
        val bubbleY = (thumbTop + thumbHeightPx / 2f - bubbleHeightPx / 2f)
            .coerceIn(0f, (trackHeightPx - bubbleHeightPx).coerceAtLeast(0f))
            .toInt()

        val trackColor = colors.onSurface.copy(alpha = 0.10f)
        val thumbColor = if (dragging) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.55f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width - trackWidthPx / 2f
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(cx - trackWidthPx / 2f, 0f),
                size = Size(trackWidthPx, size.height),
                cornerRadius = CornerRadius(trackWidthPx / 2f, trackWidthPx / 2f),
            )
            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(cx - thumbWidthPx / 2f, thumbTop),
                size = Size(thumbWidthPx, thumbHeightPx),
                cornerRadius = CornerRadius(thumbWidthPx / 2f, thumbWidthPx / 2f),
            )
        }

        // Only the narrow strip on the trailing edge handles drags; the rest of the wide container
        // is transparent to touches so the grid underneath still scrolls normally.
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(FAST_SCROLLER_STRIP_WIDTH)
                .fillMaxHeight()
                .pointerInput(labels) {
                    fun jumpTo(y: Float) {
                        val f = ((y - thumbHeightPx / 2f) / travel).coerceIn(0f, 1f)
                        val index = (f * lastIndex).roundToInt().coerceIn(0, lastIndex)
                        dragFraction = f
                        dragLabel = labels.getOrNull(index)
                        scope.launch { gridState.scrollToItem(index) }
                    }
                    detectVerticalDragGestures(
                        onDragStart = { position ->
                            dragging = true
                            jumpTo(position.y)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            jumpTo(change.position.y)
                        },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    )
                }
                .pointerInput(labels) {
                    detectTapGestures { position ->
                        val f = ((position.y - thumbHeightPx / 2f) / travel).coerceIn(0f, 1f)
                        val index = (f * lastIndex).roundToInt().coerceIn(0, lastIndex)
                        scope.launch { gridState.scrollToItem(index) }
                    }
                },
        )

        if (dragging && bubbleLabel.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(bubbleX, bubbleY) }
                    .width(FAST_SCROLLER_BUBBLE_WIDTH),
                shape = CircleShape,
                color = colors.inverseSurface,
                contentColor = colors.inverseOnSurface,
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = bubbleLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 132.dp),
                    )
                }
            }
        }
    }
}

/** Touch strip on the trailing edge that drives the fast scroller. */
private val FAST_SCROLLER_STRIP_WIDTH = 26.dp
private val FAST_SCROLLER_BUBBLE_WIDTH = 160.dp

/** Strip + gap + bubble: wide enough that the bubble is never width-coerced by the strip. */
private val FAST_SCROLLER_CONTAINER_WIDTH = FAST_SCROLLER_STRIP_WIDTH + 12.dp + FAST_SCROLLER_BUBBLE_WIDTH
