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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.reframe.player.BuildConfig
import com.reframe.player.data.ThumbnailLoader
import com.reframe.player.data.ThemeMode
import com.reframe.player.data.model.VideoItem
import com.reframe.player.domain.EnhanceLevel
import com.reframe.player.domain.LayoutMode
import com.reframe.player.ui.components.descriptionText
import com.reframe.player.ui.components.icon
import com.reframe.player.ui.components.shortTitle
import com.reframe.player.ui.i18n.AppLanguage
import com.reframe.player.ui.i18n.tr
import com.reframe.player.ui.library.AccessBanner
import com.reframe.player.ui.library.LibraryUiState
import com.reframe.player.ui.library.SectionHeader
import com.reframe.player.ui.library.UnsupportedVideosDialog
import com.reframe.player.ui.theme.ThemePresets
import com.reframe.player.util.MediaAccess

/*
 * Settings layout system (kept identical across every section):
 *   page title        displaySmall   (38sp, Bold)      "Settings"
 *   section header    titleLarge     (22sp, Bold)      Library access / Analysis / Playback / …
 *   card              RoundedCornerShape(28.dp), surfaceContainer, 20dp inner padding, full width
 *   card icon         44dp circle, secondaryContainer / onSecondaryContainer, 22dp glyph
 *   card title        titleMedium    (17sp, SemiBold)  every standalone card: Full access, Analysis,
 *                                                      Auto-scan, Enable video enhancement,
 *                                                      Quality enhancement, Person follow, About
 *   card supporting   bodyMedium     (14sp)            subtitle/description directly under a card title
 *   row title         titleSmall     (15sp, SemiBold)  rows nested inside a card (gesture switches)
 *   row supporting    bodySmall      (12sp)            subtitle of a nested row
 *   field label       labelLarge     (14sp, SemiBold)  captions above a control group
 *   footnote          bodySmall      (12sp)            disclaimers below cards
 *   status & chips    labelMedium    (12sp, SemiBold)
 *   switch rows       12dp gap between text and Switch, switch inset = card padding (20dp)
 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: LibraryUiState,
    loader: ThumbnailLoader,
    accessRequested: Boolean,
    onOpenVideo: (VideoItem) -> Unit,
    onAllowAccess: () -> Unit,
    onImport: () -> Unit,
    onAnalyzeAll: () -> Unit,
    onCancelScan: () -> Unit,
    onClearAnalyses: () -> Unit,
    onOpenHidden: () -> Unit,
    onAutoScanNewChange: (Boolean) -> Unit,
    onDefaultLayoutSelected: (LayoutMode) -> Unit,
    onShowWelcomeTip: () -> Unit,
    onThemeSelected: (String) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onDoubleTapChange: (Boolean) -> Unit,
    onSwipeChange: (Boolean) -> Unit,
    onLocalModelsEnabledChange: (Boolean) -> Unit,
    onEnhanceEnabledChange: (Boolean) -> Unit,
    onEnhanceLevelChange: (EnhanceLevel) -> Unit,
    onFollowEnabledChange: (Boolean) -> Unit,
    onScanEnhance: () -> Unit,
    onCancelEnhanceScan: () -> Unit,
    onScanTrack: () -> Unit,
    onCancelTrackScan: () -> Unit,
    onClearLocalModels: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var showUnsupported by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(top = 10.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "title") {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(text = tr("Settings", "设置"), style = MaterialTheme.typography.displaySmall)
            }
        }

        // ------------------------------------------------------------------ access
        item(key = "access") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = tr("Library access", "视频库访问"), subtitle = null, horizontalPadding = 0.dp)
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
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    tint = colors.onSecondaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr("Full access", "完整访问权限"), style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tr("${state.realVideoCount} videos · analyzed on-device", "${state.realVideoCount} 个视频 · 本机分析"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Surface(
                    onClick = onOpenHidden,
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
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = colors.onSecondaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Hidden folders & videos", "已隐藏的文件夹和视频"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = hiddenSummary(state),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                        )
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
                SectionHeader(title = tr("Analysis", "分析"), subtitle = null, horizontalPadding = 0.dp)
                AnalysisCard(
                    state = state,
                    onAnalyzeAll = onAnalyzeAll,
                    onCancelScan = onCancelScan,
                    onClearAnalyses = onClearAnalyses,
                    onShowUnsupported = { showUnsupported = true },
                )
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
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                tint = colors.onSecondaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("Auto-scan new videos", "自动扫描新视频"), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tr("Scan new videos in the background", "在后台扫描新添加的视频"),
                                style = MaterialTheme.typography.bodyMedium,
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
                SectionHeader(title = tr("Playback", "播放"), subtitle = null, horizontalPadding = 0.dp)
                FieldLabel(tr("Default layout", "默认布局"))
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
                    text = state.defaultLayoutMode.descriptionText(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        SettingSwitchRow(
                            icon = Icons.Rounded.TouchApp,
                            title = tr("Double-tap gestures", "双击手势"),
                            subtitle = tr("Sides seek · centre plays or pauses", "两侧快进快退 · 中间播放/暂停"),
                            checked = state.doubleTapGestures,
                            onCheckedChange = onDoubleTapChange,
                        )
                        SettingSwitchRow(
                            icon = Icons.Rounded.Swipe,
                            title = tr("Swipe gestures", "滑动手势"),
                            subtitle = tr("Brightness, volume and seeking", "亮度、音量与进度调节"),
                            checked = state.swipeGestures,
                            onCheckedChange = onSwipeChange,
                        )
                    }
                }
            }
        }

        // ------------------------------------------------------------------ video enhancement
        item(key = "video_enhancement") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = tr("Video enhancement", "视频增强"), subtitle = null, horizontalPadding = 0.dp)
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
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colors.onSecondaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("Enable video enhancement", "开启视频增强"), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tr(
                                    "On-device quality enhancement and person follow. Nothing leaves your phone.",
                                    "在本机运行的画质增强与人物跟随，所有处理都不离开手机。",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = state.localModelsEnabled,
                            onCheckedChange = onLocalModelsEnabledChange,
                        )
                    }
                }
                if (state.localModelsEnabled) {
                    LocalModelCard(
                        icon = Icons.Rounded.AutoAwesome,
                        title = tr("Quality enhancement", "画质增强"),
                        description = if (state.enhanceLevel == EnhanceLevel.GENERATIVE) {
                            tr(
                                "Level 2 · AI generative super-resolution: reconstructs edges and synthesises fine detail at display resolution (up to 4K), with edge-directed sharpening. Needs a powerful GPU.",
                                "二级 · AI 生成式超分：按屏幕分辨率重建边缘并生成细节（最高 4K），带方向性锐化，对 GPU 性能要求较高。",
                            )
                        } else {
                            tr(
                                "Level 1 · GPU reconstruction super-resolution: rebuilds every video at display resolution (up to 4K) and sharpens edges during playback.",
                                "一级 · GPU 重建超分：播放时按屏幕分辨率重建（最高 4K）并锐化边缘细节。",
                            )
                        },
                        enabled = state.enhanceEnabled,
                        onEnabledChange = onEnhanceEnabledChange,
                        scanning = state.enhanceScanning,
                        scanDone = state.enhanceScanDone,
                        scanTotal = state.enhanceScanTotal,
                        scannedCount = state.enhanceScannedCount,
                        libraryCount = state.realVideoCount,
                        onScan = onScanEnhance,
                        onCancelScan = onCancelEnhanceScan,
                        extraContent = {
                            EnhanceLevelSelector(
                                selected = state.enhanceLevel,
                                onSelected = onEnhanceLevelChange,
                            )
                        },
                    )
                    LocalModelCard(
                        icon = Icons.Rounded.CenterFocusStrong,
                        title = tr("Person follow", "人物跟随"),
                        description = tr(
                            "Tracks the main subject and keeps them centred with a smooth zoom, like a personal fan-cam.",
                            "自动识别画面主体并平滑缩放跟随，带来类似个人直拍的观感。",
                        ),
                        enabled = state.followEnabled,
                        onEnabledChange = onFollowEnabledChange,
                        scanning = state.trackScanning,
                        scanDone = state.trackScanDone,
                        scanTotal = state.trackScanTotal,
                        scannedCount = state.trackScannedCount,
                        libraryCount = state.realVideoCount,
                        onScan = onScanTrack,
                        onCancelScan = onCancelTrackScan,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tr("Enhancement data is stored only on this device.", "增强数据仅保存在本机。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onClearLocalModels,
                            enabled = state.enhanceScannedCount > 0 || state.trackScannedCount > 0 ||
                                state.enhanceScanning || state.trackScanning,
                        ) {
                            Text(tr("Clear data", "清除数据"))
                        }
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
                SectionHeader(title = tr("Appearance", "外观"), subtitle = null, horizontalPadding = 0.dp)
                FieldLabel(tr("Dark mode", "深色模式"))
                SegmentedChoice(
                    options = listOf(
                        ChoiceSpec(ThemeMode.SYSTEM, tr("System", "跟随系统"), icon = Icons.Rounded.BrightnessAuto),
                        ChoiceSpec(ThemeMode.LIGHT, tr("Light", "浅色"), icon = Icons.Rounded.LightMode),
                        ChoiceSpec(ThemeMode.DARK, tr("Dark", "深色"), icon = Icons.Rounded.DarkMode),
                    ),
                    selected = state.themeMode,
                    onSelected = onThemeModeSelected,
                )
                Spacer(Modifier.height(4.dp))
                FieldLabel(tr("Language", "语言"))
                SegmentedChoice(
                    options = listOf(
                        ChoiceSpec(AppLanguage.SYSTEM, tr("System", "跟随系统"), icon = Icons.Rounded.Language),
                        ChoiceSpec(AppLanguage.ENGLISH, "English", badge = "EN"),
                        ChoiceSpec(AppLanguage.CHINESE, "简体中文", badge = "中"),
                    ),
                    selected = state.language,
                    onSelected = onLanguageSelected,
                )
                Spacer(Modifier.height(4.dp))
                FieldLabel(tr("Theme colour", "主题色"))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            maxItemsInEachRow = 4,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                ThemeSwatch(
                                    id = ThemePresets.DYNAMIC_ID,
                                    label = tr("Wallpaper", "壁纸取色"),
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
                SectionHeader(title = tr("About", "关于"), subtitle = null, horizontalPadding = 0.dp)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Reframe", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tr("Version ${BuildConfig.VERSION_NAME}", "版本 ${BuildConfig.VERSION_NAME}"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = tr("Removes baked-in bars and refits videos to your screen, on-device.", "在本机去除视频内嵌黑边，并重新适配你的屏幕。"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = tr("Demo clips are generated samples · Manrope (OFL)", "演示片为生成的示例视频 · Manrope 字体 (OFL)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = onShowWelcomeTip,
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                        ) {
                            Text(tr("Show welcome tip again", "再次显示欢迎提示"))
                        }
                    }
                }
            }
        }
    }

    if (showUnsupported) {
        UnsupportedVideosDialog(
            videos = state.unsupportedVideos,
            loader = loader,
            onOpenVideo = { video ->
                showUnsupported = false
                onOpenVideo(video)
            },
            onDismiss = { showUnsupported = false },
        )
    }

}

@Composable
private fun hiddenSummary(state: LibraryUiState): String {
    val hiddenFolders = state.folders.count { it.excluded }
    val hiddenVideos = state.excludedVideos.size
    return if (hiddenFolders == 0 && hiddenVideos == 0) {
        tr("Nothing hidden · pick folders or single videos", "没有隐藏内容 · 可选择文件夹或单个视频")
    } else {
        tr(
            "$hiddenFolders folders · $hiddenVideos videos hidden",
            "已隐藏 $hiddenFolders 个文件夹 · $hiddenVideos 个视频",
        )
    }
}

/** Small caption above a group of controls, shared by every section so labels look identical. */
@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private data class ChoiceSpec<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val badge: String? = null,
)

@Composable
private fun <T> SegmentedChoice(
    options: List<ChoiceSpec<T>>,
    selected: T,
    onSelected: (T) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val isSelected = option.value == selected
            Surface(
                onClick = { onSelected(option.value) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(22.dp),
                color = if (isSelected) colors.primary else colors.surfaceContainerHigh,
                contentColor = if (isSelected) colors.onPrimary else colors.onSurface,
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        option.icon != null -> Icon(
                            imageVector = option.icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        option.badge != null -> Box(
                            modifier = Modifier.height(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.badge,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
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
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(colors.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.onSecondaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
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
                                    Color(0xFFB23E6B),
                                    Color(0xFF6C55C4),
                                    Color(0xFF1B6FCB),
                                    Color(0xFF00897B),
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
                        contentDescription = tr("Selected", "已选择"),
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
    onShowUnsupported: () -> Unit,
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
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = colors.onSecondaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (scanning) {
                            tr("Scanning your library", "正在扫描视频库")
                        } else {
                            tr("${state.analyzedCount} of ${state.realVideoCount} scanned", "已扫描 ${state.analyzedCount}/${state.realVideoCount}")
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (scanning) {
                            tr("Checking ${state.scanDone} of ${state.scanTotal.coerceAtLeast(1)}", "正在检查 ${state.scanDone}/${state.scanTotal.coerceAtLeast(1)}")
                        } else {
                            buildString {
                                append(tr("${state.reframableCount} reframable", "${state.reframableCount} 个可优化"))
                                when {
                                    state.unscannedCount > 0 -> append(tr(" · ${state.unscannedCount} not scanned", " · ${state.unscannedCount} 个未扫描"))
                                    state.unsupportedCount > 0 -> append(tr(" · ${state.unsupportedCount} unsupported", " · ${state.unsupportedCount} 个不支持"))
                                }
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    if (!scanning && state.unsupportedCount > 0) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            onClick = onShowUnsupported,
                            shape = CircleShape,
                            color = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = tr(
                                        "View ${state.unsupportedCount} unsupported",
                                        "查看 ${state.unsupportedCount} 个不支持的视频",
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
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
                        Text(tr("Stop scanning", "停止扫描"), style = MaterialTheme.typography.labelLarge)
                    }
                } else {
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
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onClearAnalyses,
                    enabled = state.analyzedCount > 0 || scanning,
                ) {
                    Text(tr("Clear data", "清除数据"))
                }
            }
        }
    }
}

/** Two-level enhancement selector: level 1 GPU reconstruction vs level 2 AI generative SR. */
@Composable
private fun EnhanceLevelSelector(
    selected: EnhanceLevel,
    onSelected: (EnhanceLevel) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = tr("Enhancement level", "增强级别"),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EnhanceLevelOption(
            selected = selected == EnhanceLevel.STANDARD,
            onClick = { onSelected(EnhanceLevel.STANDARD) },
            icon = Icons.Rounded.AutoAwesome,
            title = tr("Level 1 · Standard enhancement", "一级 · 标准增强"),
            subtitle = tr("GPU reconstruction · up to 4K", "GPU 重建超分 · 最高 4K"),
        )
        EnhanceLevelOption(
            selected = selected == EnhanceLevel.GENERATIVE,
            onClick = { onSelected(EnhanceLevel.GENERATIVE) },
            icon = Icons.Rounded.AutoFixHigh,
            title = tr("Level 2 · AI generative SR", "二级 · AI 生成式超分"),
            subtitle = tr("AI detail synthesis · up to 4K", "AI 细节生成 · 最高 4K"),
        )
    }
}

@Composable
private fun EnhanceLevelOption(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        colors.onSecondaryContainer.copy(alpha = 0.8f)
                    } else {
                        colors.onSurfaceVariant
                    },
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** Card for one on-device local model: switch, description and its own analysis scan controls. */
@Composable
private fun LocalModelCard(
    icon: ImageVector,
    title: String,
    description: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    scanning: Boolean,
    scanDone: Int,
    scanTotal: Int,
    scannedCount: Int,
    libraryCount: Int,
    onScan: () -> Unit,
    onCancelScan: () -> Unit,
    extraContent: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val total = scanTotal.coerceAtLeast(1)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.onSecondaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = enabled, onCheckedChange = onEnabledChange)
            }
            if (extraContent != null) {
                Spacer(Modifier.height(14.dp))
                extraContent()
            }
            Spacer(Modifier.height(14.dp))
            if (scanning) {
                LinearProgressIndicator(
                    progress = { (scanDone.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = colors.primary,
                    trackColor = colors.surfaceContainerHighest,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("Analyzing $scanDone of $scanTotal", "正在分析 $scanDone/$scanTotal"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onCancelScan) {
                        Text(tr("Stop", "停止"))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("Analyzed $scannedCount of $libraryCount", "已分析 $scannedCount/$libraryCount"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = onScan,
                        enabled = libraryCount > 0 && scannedCount < libraryCount,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (scannedCount >= libraryCount && libraryCount > 0) {
                                tr("All analyzed", "已全部分析")
                            } else {
                                tr("Scan all", "扫描全部")
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
