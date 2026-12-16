package com.reframe.player.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CropOriginal
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.ui.graphics.vector.ImageVector
import com.reframe.player.domain.LayoutMode

/**
 * Single source of truth for how each layout mode is drawn. The player's pop-up row, the Smart
 * layout sheet and Settings all use these, so the same mode always shows the same glyph.
 */
fun LayoutMode.icon(): ImageVector = when (this) {
    LayoutMode.SMART_FIT -> Icons.Rounded.AutoFixHigh
    LayoutMode.SMART_FILL -> Icons.Rounded.FitScreen
    LayoutMode.ORIGINAL -> Icons.Rounded.CropOriginal
}

/** Compact label for small buttons (the long-form name lives in [LayoutMode.title]). */
fun LayoutMode.shortTitle(): String = when (this) {
    LayoutMode.SMART_FIT -> "Smart fit"
    LayoutMode.SMART_FILL -> "Fill"
    LayoutMode.ORIGINAL -> "Original"
}
