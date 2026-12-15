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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.reframe.player.data.ThumbnailLoader
import com.reframe.player.data.model.VideoItem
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
import com.reframe.player.ui.library.SearchPill
import com.reframe.player.ui.library.SectionHeader
import com.reframe.player.ui.library.SortMenu
import com.reframe.player.ui.library.StatusPill
import com.reframe.player.ui.library.VideoCard
import com.reframe.player.util.MediaAccess
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun VideosScreen(
    state: LibraryUiState,
    loader: ThumbnailLoader,
    accessRequested: Boolean,
    onOpenVideo: (VideoItem) -> Unit,
    onImport: () -> Unit,
    onAllowAccess: () -> Unit,
    onAnalyzeAll: () -> Unit,
    onCancelScan: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterSelected: (LibraryFilter) -> Unit,
    onSortSelected: (LibrarySort) -> Unit,
    onFolderSelected: (String?) -> Unit,
    onResetFilters: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        val spacing = 14.dp
        val columns = ((maxWidth - 44.dp + spacing) / (164.dp + spacing)).toInt().coerceAtLeast(2)

        Column(modifier = Modifier.fillMaxSize()) {
            VideosHeader(
                state = state,
                onQueryChange = onQueryChange,
                onFilterSelected = onFilterSelected,
                onSortSelected = onSortSelected,
                onAnalyzeAll = onAnalyzeAll,
                onCancelScan = onCancelScan,
                onOpenFolders = { folderSheetOpen = true },
            )

            if (state.visibleVideos.isEmpty()) {
                Box(modifier = Modifier.padding(20.dp)) {
                    EmptyFilterState(
                        query = state.query,
                        onClear = onResetFilters,
                    )
                }
            } else {
                val entries = remember(state.sections) { buildEntries(state.sections) }
                val labels = remember(entries) { sectionLabels(entries) }
                val gridState = rememberLazyGridState()

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 24.dp, top = 2.dp, bottom = 124.dp),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalArrangement = Arrangement.spacedBy(spacing),
                    ) {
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
                                    subtitle = if (entry.count == 1) "1 video" else "${entry.count} videos",
                                    horizontalPadding = 0.dp,
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                                is GridEntry.Cell -> VideoCard(
                                    video = entry.video,
                                    loader = loader,
                                    onClick = { onOpenVideo(entry.video.item) },
                                    modifier = Modifier.animateItem(),
                                )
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
                                .width(26.dp)
                                .fillMaxHeight(),
                        )
                    }

                    if (state.hasRealVideos || state.access == MediaAccess.FULL) {
                        ExtendedFloatingActionButton(
                            onClick = onImport,
                            shape = RoundedCornerShape(22.dp),
                            containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp),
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
                            text = { Text(if (state.isImporting) "Importing…" else "Import") },
                        )
                    }
                }
            }
        }
    }

    if (folderSheetOpen) {
        FolderSheet(
            folders = state.folders,
            selected = state.folder,
            totalCount = state.videos.size,
            onSelect = { folder ->
                onFolderSelected(folder)
                folderSheetOpen = false
            },
            onDismiss = { folderSheetOpen = false },
        )
    }
}

@Composable
private fun VideosHeader(
    state: LibraryUiState,
    onQueryChange: (String) -> Unit,
    onFilterSelected: (LibraryFilter) -> Unit,
    onSortSelected: (LibrarySort) -> Unit,
    onAnalyzeAll: () -> Unit,
    onCancelScan: () -> Unit,
    onOpenFolders: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "Videos", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.weight(1f))
            if (state.isScanning) {
                StatusPill(
                    text = "Scanning ${state.scanDone}/${state.scanTotal.coerceAtLeast(1)}",
                    pulsing = true,
                )
            } else {
                val count = state.realVideoCount
                StatusPill(text = if (count == 1) "1 video" else "$count videos", pulsing = false)
            }
            SortMenu(current = state.sort, onSelected = onSortSelected)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    state.isScanning -> if (state.realVideoCount > state.scanTotal) {
                        "Checking your latest videos for baked-in bars…"
                    } else {
                        "Checking each video for baked-in bars…"
                    }
                    state.unscannedCount > 0 ->
                        "${state.reframableCount} of ${state.analyzedCount} scanned videos can be reframed automatically"
                    else ->
                        "${state.reframableCount} of ${state.realVideoCount} videos can be reframed automatically"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            when {
                state.isScanning -> TextButton(onClick = onCancelScan) { Text("Stop") }
                state.unscannedCount > 0 -> TextButton(onClick = onAnalyzeAll) { Text("Analyze all") }
            }
        }

        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SearchPill(query = state.query, onQueryChange = onQueryChange)
            Spacer(Modifier.height(12.dp))
            FilterRow(selected = state.filter, onSelected = onFilterSelected)
            if (state.folders.size > 1 || state.folder != null) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FolderChip(
                        folder = state.folder,
                        folderCount = state.visibleVideos.size,
                        onClick = onOpenFolders,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${state.visibleVideos.size} shown",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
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
                Text(text = "Videos", style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Your videos, perfectly framed.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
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
                    title = "Try a demo clip",
                    subtitle = if (state.sampleVideos.isEmpty()) null else "${state.sampleVideos.size} bundled",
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
        if (entry is GridEntry.Header) current = entry.title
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

    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val trackHeightPx = with(density) { maxHeight.toPx() }
        val trackWidthPx = with(density) { 4.dp.toPx() }
        val thumbWidthPx = with(density) { 7.dp.toPx() }
        val thumbHeightPx = with(density) { 56.dp.toPx() }.coerceAtMost(trackHeightPx * 0.35f)
        val travel = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val thumbTop = fraction * travel
        val labelWidth = with(density) { 140.dp.toPx() }
        val bubbleGapPx = with(density) { 8.dp.toPx() }
        val bubbleX = -(labelWidth + bubbleGapPx).toInt()
        val bubbleHeightPx = with(density) { 36.dp.toPx() }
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(labels) {
                    fun jumpTo(y: Float) {
                        val f = ((y - thumbHeightPx / 2f) / travel).coerceIn(0f, 1f)
                        dragFraction = f
                        val index = (f * lastIndex).roundToInt().coerceIn(0, lastIndex)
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

        if (dragging) {
            Surface(
                modifier = Modifier
                    .offset { IntOffset(bubbleX, bubbleY) }
                    .width(140.dp),
                shape = CircleShape,
                color = colors.inverseSurface,
                contentColor = colors.inverseOnSurface,
                shadowElevation = 6.dp,
            ) {
                Text(
                    text = labels[currentIndex],
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}
