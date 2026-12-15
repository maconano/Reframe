package com.reframe.player.ui.settings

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.CropOriginal
import androidx.compose.material.icons.rounded.FitScreen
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reframe.player.domain.LayoutMode
import com.reframe.player.ui.components.ReframeMark
import com.reframe.player.ui.library.AccessBanner
import com.reframe.player.ui.library.LibraryUiState
import com.reframe.player.ui.library.SectionHeader
import com.reframe.player.util.MediaAccess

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
                                    text = "Reframe can see ${state.realVideoCount} videos on this device. Everything is analyzed on your phone and never uploaded.",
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
                Text(
                    text = "On first launch Reframe scans your ${com.reframe.player.ui.library.LibraryViewModel.AUTO_ANALYZE_LIMIT} most recent videos automatically. Older ones are analyzed when you open them, or right away with Analyze all.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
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
                                text = "Analyze videos added to this device while Reframe is in the background.",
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
                    text = "Default layout when a video opens",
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
                                    imageVector = modeIcon(mode),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = modeTitle(mode),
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
                                    text = "Version 1.1.0",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Reframe finds the real picture inside every video, removes baked-in bars and rotates it to fit your screen. All analysis happens on-device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Bundled demo clips are generated samples. Manrope font is used under the SIL Open Font License.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = onShowWelcomeTip,
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                        ) {
                            Text("Show welcome tip on Home again")
                        }
                    }
                }
            }
        }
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
                            "${state.analyzedCount} of ${state.realVideoCount} videos scanned"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (scanning) {
                            "Checked ${state.scanDone} of ${state.scanTotal.coerceAtLeast(1)} queued videos"
                        } else {
                            "${state.reframableCount} can be reframed automatically · ${state.unscannedCount} not scanned yet"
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

private fun modeTitle(mode: LayoutMode): String = when (mode) {
    LayoutMode.SMART_FIT -> "Smart fit"
    LayoutMode.SMART_FILL -> "Fill"
    LayoutMode.ORIGINAL -> "Original"
}

private fun modeIcon(mode: LayoutMode): ImageVector = when (mode) {
    LayoutMode.SMART_FIT -> Icons.Rounded.AutoFixHigh
    LayoutMode.SMART_FILL -> Icons.Rounded.FitScreen
    LayoutMode.ORIGINAL -> Icons.Rounded.CropOriginal
}
