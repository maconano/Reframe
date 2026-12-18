package com.reframe.player.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CropOriginal
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.reframe.player.domain.LayoutMode
import com.reframe.player.ui.i18n.tr

/**
 * Single source of truth for how each layout mode is drawn. The player's pop-up row, the Smart
 * layout sheet and Settings all use these, so the same mode always shows the same glyph.
 */
fun LayoutMode.icon(): ImageVector = when (this) {
    LayoutMode.SMART_FIT -> Icons.Rounded.AutoFixHigh
    LayoutMode.SMART_FILL -> Icons.Rounded.FitScreen
    LayoutMode.ORIGINAL -> Icons.Rounded.CropOriginal
}

/** Compact label for small buttons (the long-form name lives in [titleText]). */
@Composable
fun LayoutMode.shortTitle(): String = when (this) {
    LayoutMode.SMART_FIT -> "Smart fit"
    LayoutMode.SMART_FILL -> tr("Fill", "填充")
    LayoutMode.ORIGINAL -> tr("Original", "原始")
}

/** Full display name of the mode in the current UI language. */
@Composable
fun LayoutMode.titleText(): String = when (this) {
    LayoutMode.SMART_FIT -> "Smart fit"
    LayoutMode.SMART_FILL -> tr("Fill screen", "铺满屏幕")
    LayoutMode.ORIGINAL -> tr("Original", "原始画面")
}

/** One-line explanation of the mode in the current UI language. */
@Composable
fun LayoutMode.descriptionText(): String = when (this) {
    LayoutMode.SMART_FIT -> tr(
        "Crop bars, auto-rotate, show all of the picture",
        "裁掉黑边、自动旋转，保留全部画面",
    )
    LayoutMode.SMART_FILL -> tr(
        "Crop bars, auto-rotate, zoom to fill the screen",
        "裁掉黑边、自动旋转，放大铺满屏幕",
    )
    LayoutMode.ORIGINAL -> tr(
        "Leave the frame exactly as it was encoded",
        "保持视频编码时的原始画面",
    )
}
