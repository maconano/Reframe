package com.reframe.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * In-app Reframe brand mark. It is a 1:1 port of the launcher adaptive icon
 * ([R.drawable.ic_launcher_bg] + [R.drawable.ic_launcher_foreground]) so the logo shown inside the
 * app always matches the icon on the home screen and in recents: a white tile with the fixed
 * palette gradient (Ember → Berry → Violet → Ocean → Lagoon) on the two stacked rounded frames —
 * a solid vertical frame crossed by a hollow horizontal one — laid out on the 108-unit icon canvas.
 */
@Composable
fun ReframeMark(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension
        val u = s / 72f
        val corner = CornerRadius(s * 0.30f, s * 0.30f)

        // Solid white background tile.
        drawRoundRect(
            color = Color.White,
            topLeft = Offset.Zero,
            size = Size(s, s),
            cornerRadius = corner,
        )

        val gradient = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFFD63A16),
                0.28f to Color(0xFFB23E6B),
                0.52f to Color(0xFF6C55C4),
                0.76f to Color(0xFF1B6FCB),
                1.0f to Color(0xFF00897B),
            ),
            start = Offset.Zero,
            end = Offset(s, s),
        )

        translate(left = -18f * u, top = -18f * u) {
            // Solid vertical frame (portrait): x 41..67, y 31..77, corner radius 8.
            drawRoundRect(
                brush = gradient,
                topLeft = Offset(41f * u, 31f * u),
                size = Size(26f * u, 46f * u),
                cornerRadius = CornerRadius(8f * u, 8f * u),
            )
            // Hollow horizontal frame (landscape): x 31..77, y 40..68, corner radius 8, 5-unit stroke.
            drawRoundRect(
                brush = gradient,
                topLeft = Offset(31f * u, 40f * u),
                size = Size(46f * u, 28f * u),
                cornerRadius = CornerRadius(8f * u, 8f * u),
                style = Stroke(width = 5f * u),
            )
        }
    }
}
