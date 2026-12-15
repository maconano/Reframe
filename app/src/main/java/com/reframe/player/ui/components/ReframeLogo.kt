package com.reframe.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Reframe brand mark: a rounded tile with viewfinder corners (the reframing idea) and a play
 * triangle. Drawn in Compose so it scales crisply everywhere.
 */
@Composable
fun ReframeMark(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            color = containerColor,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(w * 0.30f, h * 0.30f),
        )

        // Viewfinder corner brackets, top-left and bottom-right.
        val stroke = w * 0.085f
        val inset = w * 0.22f
        val arm = w * 0.16f
        val bracket = Stroke(width = stroke, cap = StrokeCap.Round)
        drawLine(
            color = contentColor,
            start = Offset(inset, inset + arm),
            end = Offset(inset, inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = contentColor,
            start = Offset(inset, inset),
            end = Offset(inset + arm, inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = contentColor,
            start = Offset(w - inset, h - inset - arm),
            end = Offset(w - inset, h - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = contentColor,
            start = Offset(w - inset, h - inset),
            end = Offset(w - inset - arm, h - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )

        // Play triangle in the centre.
        val path = Path().apply {
            moveTo(w * 0.42f, h * 0.37f)
            lineTo(w * 0.65f, h * 0.50f)
            lineTo(w * 0.42f, h * 0.63f)
            close()
        }
        drawPath(path = path, color = contentColor)
    }
}
