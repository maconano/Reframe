package com.reframe.player.domain

import com.reframe.player.ui.i18n.trc

/**
 * Normalised rectangle (0..1) of the real picture inside the decoded video frame.
 * All values are fractions of the display-oriented frame, measured from the top-left corner.
 */
data class ContentBounds(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val area: Float get() = width * height

    val isFullFrame: Boolean
        get() = left <= EDGE_EPS && top <= EDGE_EPS && right >= 1f - EDGE_EPS && bottom >= 1f - EDGE_EPS

    /** Clamps the rectangle to the frame and guarantees a minimum size so geometry never degenerates. */
    fun sanitized(): ContentBounds {
        val l = left.coerceIn(0f, 1f - MIN_SIZE)
        val t = top.coerceIn(0f, 1f - MIN_SIZE)
        val r = right.coerceIn(l + MIN_SIZE, 1f)
        val b = bottom.coerceIn(t + MIN_SIZE, 1f)
        return ContentBounds(l, t, r, b)
    }

    fun barFractions(): BarFractions = BarFractions(
        left = left,
        top = top,
        right = (1f - right).coerceAtLeast(0f),
        bottom = (1f - bottom).coerceAtLeast(0f),
    )

    companion object {
        const val EDGE_EPS = 0.012f
        const val MIN_SIZE = 0.05f
        val FULL = ContentBounds()
    }
}

data class BarFractions(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val horizontal: Float get() = left + right
    val vertical: Float get() = top + bottom
}

enum class BarKind { FULL_FRAME, LETTERBOXED, PILLARBOXED, WINDOWBOXED }

/**
 * Human-readable view of the geometry, used for badges, the player subtitle and the Smart layout sheet.
 */
data class FrameMetrics(
    val frameAspect: Float,
    val bounds: ContentBounds,
) {
    val bars: BarFractions get() = bounds.barFractions()
    val contentAspect: Float
        get() = (bounds.width * frameAspect / bounds.height.coerceAtLeast(0.0001f)).coerceAtLeast(0.01f)
    val frameLabel: String get() = AspectRatioLabel.label(frameAspect)
    val contentLabel: String get() = AspectRatioLabel.label(contentAspect)
    val frameWidthToHeight: String get() = AspectRatioLabel.label(frameAspect)

    val hasVerticalBars: Boolean get() = bars.vertical >= SIGNIFICANT_TOTAL
    val hasHorizontalBars: Boolean get() = bars.horizontal >= SIGNIFICANT_TOTAL
    val isReframable: Boolean get() = hasVerticalBars || hasHorizontalBars

    val barKind: BarKind
        get() = when {
            hasVerticalBars && hasHorizontalBars -> BarKind.WINDOWBOXED
            hasVerticalBars -> BarKind.LETTERBOXED
            hasHorizontalBars -> BarKind.PILLARBOXED
            else -> BarKind.FULL_FRAME
        }

    /** Short badge, e.g. "4:3 in 9:16". */
    val badge: String
        get() = if (isReframable) "$contentLabel in $frameLabel" else frameLabel

    /** Longer sentence, e.g. "4:3 picture letterboxed inside a 9:16 frame". */
    val description: String
        get() = when (barKind) {
            BarKind.FULL_FRAME -> trc("Full $frameLabel frame · no baked-in bars", "完整 $frameLabel 画面 · 无内嵌黑边")
            BarKind.LETTERBOXED -> trc("$contentLabel picture letterboxed inside a $frameLabel frame", "$contentLabel 画面上下加黑边，位于 $frameLabel 画框内")
            BarKind.PILLARBOXED -> trc("$contentLabel picture pillarboxed inside a $frameLabel frame", "$contentLabel 画面左右加黑边，位于 $frameLabel 画框内")
            BarKind.WINDOWBOXED -> trc("$contentLabel picture windowboxed inside a $frameLabel frame", "$contentLabel 画面四周加黑边，位于 $frameLabel 画框内")
        }

    companion object {
        const val SIGNIFICANT_TOTAL = 0.04f
    }
}

/** Maps an aspect ratio to the closest familiar ratio label (4:3, 16:9, 9:16, …). */
object AspectRatioLabel {
    private data class Named(val w: Int, val h: Int) {
        val value: Float get() = w.toFloat() / h.toFloat()
        val label: String get() = "$w:$h"
    }

    private val candidates: List<Named> = listOf(
        Named(1, 1),
        Named(5, 4),
        Named(4, 3),
        Named(3, 2),
        Named(16, 10),
        Named(5, 3),
        Named(16, 9),
        Named(2, 1),
        Named(21, 9),
        Named(64, 27),
        Named(4, 5),
        Named(3, 4),
        Named(2, 3),
        Named(3, 5),
        Named(9, 16),
        Named(9, 19),
        Named(9, 20),
        Named(10, 16),
    )

    fun label(aspect: Float): String {
        if (!aspect.isFinite() || aspect <= 0f) return "?"
        val best = candidates.minByOrNull { kotlin.math.abs(it.value - aspect) / aspect }
        if (best != null) {
            val error = kotlin.math.abs(best.value - aspect) / aspect
            if (error <= 0.028f) return best.label
        }
        return approximate(aspect)
    }

    private fun approximate(aspect: Float): String {
        val portrait = aspect < 1f
        val target = if (portrait) 1f / aspect else aspect
        var bestP = 1
        var bestQ = 1
        var bestError = Float.MAX_VALUE
        for (q in 1..40) {
            val p = kotlin.math.round(target * q).toInt().coerceAtLeast(1)
            val error = kotlin.math.abs(p.toFloat() / q - target) / target
            if (error < bestError) {
                bestError = error
                bestP = p
                bestQ = q
            }
            if (bestError < 0.004f) break
        }
        return if (portrait) "$bestQ:$bestP" else "$bestP:$bestQ"
    }
}
