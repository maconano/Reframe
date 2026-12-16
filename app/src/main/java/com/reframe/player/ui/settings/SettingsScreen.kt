package com.reframe.player.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reframe.player.domain.LayoutMode
import com.reframe.player.ui.components.ReframeMark
import com.reframe.player.ui.components.icon
import com.reframe.player.ui.components.shortTitle
import com.reframe.player.ui.library.AccessBanner
import com.reframe.player.ui.library.LibraryUiState
import com.reframe.player.ui.library.SectionHeader
import com.reframe.player.ui.theme.ThemePresets
import com.reframe.player.util.MediaAccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: LibraryUiState,
    accessRequested: Boolean,
    onAllowAccess: () -> Unit,
    onImport: () -> Unit,
    onAnalyzeAll: () -> Unit,
    onCancelScan: () -> Unit,
    onClearAnalyses: () -> Unit,
    onAutoScanNewChange: (Boolean) -> Unit,
    onDefaultLayoutSelected: (LayoutMode) -> Unit,
    onShowWelcomeTip: () -> Unit,
    onThemeSelected: (String) -> Unit,
    onDoubleTapChange: (Boolean) -> Unit,
    onSwipeChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme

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
                Text(text = "Settings", style = MaterialTheme.typography.displaySmall)
            }
        }

        // ------------------------------------------------------------------ access
        item(key = "access") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = "Library access", subtitle = null, horizontalPadding = 0.dp)
                if (state.access != MediaAccess.FULL) {
                    AccessBanner(
                        access = state.access,
                        accessRequested = accessRequested,
                        onAllowAccess = onAllowAccess,
                        onImport = onImport,
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = colors.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    tint = colors.onSecondaryContainer,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Full access", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${state.realVideoCount} videos · analyzed on-device",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------------------ analysis
        item(key = "analysis") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = "Analysis", subtitle = null, horizontalPadding = 0.dp)
                AnalysisCard(
                    state = state,
                    onAnalyzeAll = onAnalyzeAll,
                    onCancelScan = onCancelScan,
                    onClearAnalyses = onClearAnalyses,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-scan new videos", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Scan new videos in the background",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = state.autoScanNew,
                            onCheckedChange = onAutoScanNewChange,
                        )
                    }
                }
            }
        }

        // ------------------------------------------------------------------ playback
        item(key = "playback") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = "Playback", subtitle = null, horizontalPadding = 0.dp)
                Text(
                    text = "Default layout",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LayoutMode.entries.forEach { mode ->
                        val selected = mode == state.defaultLayoutMode
                        Surface(
                            onClick = { onDefaultLayoutSelected(mode) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(22.dp),
                            color = if (selected) colors.primary else colors.surfaceContainerHigh,
                            contentColor = if (selected) colors.onPrimary else colors.onSurface,
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = mode.icon(),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = mode.shortTitle(),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Text(
                    text = state.defaultLayoutMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SettingSwitchRow(
                            title = "Double-tap gestures",
                            subtitle = "Sides seek · centre plays or pauses",
                            checked = state.doubleTapGestures,
                            onCheckedChange = onDoubleTapChange,
                        )
                        SettingSwitchRow(
                            title = "Swipe gestures",
                            subtitle = "Brightness, volume and seeking",
                            checked = state.swipeGestures,
                            onCheckedChange = onSwipeChange,
                        )
                    }
                }
            }
        }

        // ------------------------------------------------------------------ appearance
        item(key = "appearance") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = "Theme colour", subtitle = null, horizontalPadding = 0.dp)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            maxItemsInEachRow = 4,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                ThemeSwatch(
                                    id = ThemePresets.DYNAMIC_ID,
                                    label = "Wallpaper",
                                    selected = state.themeId == ThemePresets.DYNAMIC_ID,
                                    onClick = { onThemeSelected(ThemePresets.DYNAMIC_ID) },
                                )
                            }
                            ThemePresets.presets.forEach { preset ->
                                ThemeSwatch(
                                    id = preset.id,
                                    label = preset.label,
                                    selected = state.themeId == preset.id,
                                    onClick = { onThemeSelected(preset.id) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------------------ about
        item(key = "about") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = "About", subtitle = null, horizontalPadding = 0.dp)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ReframeMark(size = 42.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Reframe", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Version 1.2.0",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Removes baked-in bars and refits videos to your screen, on-device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Demo clips are generated samples · Manrope (OFL)",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = onShowWelcomeTip,
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                        ) {
                            Text("Show welcome tip again")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ThemeSwatch(
    id: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(66.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .border(
                    width = 2.dp,
                    color = if (selected) colors.onSurface else Color.Transparent,
                    shape = CircleShape,
                )
                .padding(4.dp)
                .clip(CircleShape)
                .then(
                    if (id == ThemePresets.DYNAMIC_ID) {
                        Modifier.background(
                            Brush.sweepGradient(
                                listOf(
                                    Color(0xFFD63A16),
                                    Color(0xFF1B6FCB),
                                    Color(0xFF00897B),
                                    Color(0xFF6C55C4),
                                    Color(0xFFB23E6B),
                                    Color(0xFFD63A16),
                                ),
                            ),
                        )
                    } else {
                        Modifier.background(ThemePresets.swatch(id))
                    },
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun AnalysisCard(
    state: LibraryUiState,
    onAnalyzeAll: () -> Unit,
    onCancelScan: () -> Unit,
    onClearAnalyses: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scanning = state.isScanning
    val total = state.realVideoCount.coerceAtLeast(1)
    val scannedFraction = (state.analyzedCount.toFloat() / total).coerceIn(0f, 1f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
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
                        text = if (scanning) {
                            "Scanning your library"
                        } else {
                            "${state.analyzedCount} of ${state.realVideoCount} scanned"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (scanning) {
                            "Checking ${state.scanDone} of ${state.scanTotal.coerceAtLeast(1)}"
                        } else {
                            buildString {
                                append("${state.reframableCount} reframable")
                                when {
                                    state.unscannedCount > 0 -> append(" · ${state.unscannedCount} not scanned")
                                    state.unsupportedCount > 0 -> append(" · ${state.unsupportedCount} unsupported")
                                }
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            val progress = if (scanning) {
                (state.scanDone.toFloat() / state.scanTotal.coerceAtLeast(1)).coerceIn(0f, 1f)
            } else {
                scannedFraction
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = colors.primary,
                trackColor = colors.surfaceContainerHighest,
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (scanning) {
                    OutlinedButton(
                        onClick = onCancelScan,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text("Stop scanning", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Button(
                        onClick = onAnalyzeAll,
                        enabled = state.unscannedCount > 0,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = if (state.unscannedCount > 0) "Analyze all ${state.unscannedCount}" else "All caught up",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onClearAnalyses,
                    enabled = state.analyzedCount > 0 || scanning,
                ) {
                    Text("Clear data")
                }
            }
        }
    }
}
