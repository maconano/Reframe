package com.reframe.player.domain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Normalised subject box (0..1) inside the upright video frame. */
data class SubjectBox(
    val cx: Float,
    val cy: Float,
    val w: Float,
    val h: Float,
)

/**
 * Lightweight on-device person/subject detector used by the "person follow" local model.
 *
 * It is a compact classical-vision model that runs on tiny (≈160 px) frames in a few milliseconds:
 *  1. A YCbCr skin-tone mask finds person-like regions, grouped into connected clusters. When a
 *     previous subject box is supplied ([prior]) the cluster closest to it wins, which keeps the
 *     tracker locked on the same person instead of jumping between people or skin-coloured props.
 *  2. When no person-like region is present, a centre- and prior-weighted edge-energy saliency map
 *     picks the most visually prominent object instead.
 *
 * Everything runs locally on the CPU — no network, no external model files.
 */
object SubjectTracker {

    private const val COLS = 24
    private const val ROWS = 14

    fun detect(
        pixels: IntArray,
        width: Int,
        height: Int,
        prior: SubjectBox? = null,
    ): SubjectBox? {
        if (width < 8 || height < 8 || pixels.size < width * height) return null
        val cellW = width.toFloat() / COLS
        val cellH = height.toFloat() / ROWS
        val cellCount = IntArray(COLS * ROWS)
        val skinCells = IntArray(COLS * ROWS)
        val skinSumX = DoubleArray(COLS * ROWS)
        val skinSumY = DoubleArray(COLS * ROWS)
        val skinSumX2 = DoubleArray(COLS * ROWS)
        val skinSumY2 = DoubleArray(COLS * ROWS)
        val energyCells = FloatArray(COLS * ROWS)
        var skinTotal = 0

        for (y in 0 until height) {
            val row = y * width
            val gy = (y / cellH).toInt().coerceIn(0, ROWS - 1)
            for (x in 0 until width) {
                val p = pixels[row + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val gx = (x / cellW).toInt().coerceIn(0, COLS - 1)
                val idx = gy * COLS + gx
                cellCount[idx]++
                if (isSkin(r, g, b)) {
                    skinCells[idx]++
                    skinSumX[idx] += x
                    skinSumY[idx] += y
                    skinSumX2[idx] += x.toDouble() * x
                    skinSumY2[idx] += y.toDouble() * y
                    skinTotal++
                }
                if (x + 1 < width && y + 1 < height) {
                    val l = luma(r, g, b)
                    val right = pixels[row + x + 1]
                    val down = pixels[row + width + x]
                    val dx = abs(l - luma((right shr 16) and 0xFF, (right shr 8) and 0xFF, right and 0xFF))
                    val dy = abs(l - luma((down shr 16) and 0xFF, (down shr 8) and 0xFF, down and 0xFF))
                    energyCells[idx] += dx + dy
                }
            }
        }

        val minSkin = max(12, (width * height * 0.005f).toInt())
        if (skinTotal >= minSkin) {
            skinClusterBox(
                cellCount, skinCells, skinSumX, skinSumY, skinSumX2, skinSumY2,
                width, height, prior,
            )?.let { return it }
        }
        return saliencyBox(energyCells, width, height, cellW, cellH, prior)
    }

    /** YCbCr skin-tone test, tolerant across skin tones and lighting. */
    private fun isSkin(r: Int, g: Int, b: Int): Boolean {
        val mx = max(r, max(g, b))
        val mn = minOf(r, minOf(g, b))
        if (r < 45 || mx - mn < 10) return false
        val cb = 128.0 - 0.168736 * r - 0.331264 * g + 0.5 * b
        val cr = 128.0 + 0.5 * r - 0.418688 * g - 0.081312 * b
        return cr in 131.0..181.0 && cb in 74.0..133.0 && r >= g && r >= b
    }

    private fun luma(r: Int, g: Int, b: Int): Float = 0.299f * r + 0.587f * g + 0.114f * b

    private fun skinClusterBox(
        cellCount: IntArray,
        skinCells: IntArray,
        skinSumX: DoubleArray,
        skinSumY: DoubleArray,
        skinSumX2: DoubleArray,
        skinSumY2: DoubleArray,
        width: Int,
        height: Int,
        prior: SubjectBox?,
    ): SubjectBox? {
        val visited = BooleanArray(COLS * ROWS)
        var bestScore = -1f
        var bestBox: SubjectBox? = null
        val queue = IntArray(COLS * ROWS)

        for (start in 0 until COLS * ROWS) {
            if (visited[start]) continue
            val threshold = max(2, cellCount[start] / 18)
            if (skinCells[start] < threshold) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true
            var totalSkin = 0
            var sx = 0.0
            var sy = 0.0
            var sxx = 0.0
            var syy = 0.0
            while (head < tail) {
                val cell = queue[head++]
                val n = skinCells[cell]
                totalSkin += n
                sx += skinSumX[cell]
                sy += skinSumY[cell]
                sxx += skinSumX2[cell]
                syy += skinSumY2[cell]
                val c = cell % COLS
                val r = cell / COLS
                for (dr in -1..1) {
                    val nr = r + dr
                    if (nr !in 0 until ROWS) continue
                    for (dc in -1..1) {
                        if (dr == 0 && dc == 0) continue
                        val nc = c + dc
                        if (nc !in 0 until COLS) continue
                        val ni = nr * COLS + nc
                        if (visited[ni]) continue
                        val cellThreshold = max(2, cellCount[ni] / 18)
                        if (skinCells[ni] < cellThreshold) continue
                        visited[ni] = true
                        queue[tail++] = ni
                    }
                }
            }
            if (totalSkin < 10) continue
            val meanX = sx / totalSkin
            val meanY = sy / totalSkin
            val nx = (meanX / width).toFloat()
            val ny = (meanY / height).toFloat()
            val priorWeight = if (prior != null) {
                val dx = nx - prior.cx
                val dy = ny - prior.cy
                exp(-((dx * dx + dy * dy) / (2f * 0.30f * 0.30f)))
            } else {
                val dx = nx - 0.5f
                val dy = ny - 0.5f
                1f - 0.45f * min(1f, hypot(dx, dy) / 0.707f)
            }
            val score = totalSkin * (0.15f + priorWeight)
            if (score <= bestScore) continue
            bestScore = score
            val varX = (sxx / totalSkin - meanX * meanX).coerceAtLeast(0.0)
            val varY = (syy / totalSkin - meanY * meanY).coerceAtLeast(0.0)
            val halfW = max(2.0 * sqrt(varX), width * 0.095)
            val halfH = max(2.0 * sqrt(varY), height * 0.135)
            bestBox = boxFromPixels(meanX, meanY, halfW, halfH, width, height)
        }
        return bestBox
    }

    private fun saliencyBox(
        energyCells: FloatArray,
        width: Int,
        height: Int,
        cellW: Float,
        cellH: Float,
        prior: SubjectBox?,
    ): SubjectBox? {
        val weights = FloatArray(COLS * ROWS)
        var maxWeight = 0f
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                val nx = (c + 0.5f) / COLS - 0.5f
                val ny = (r + 0.5f) / ROWS - 0.5f
                val priorWeight = if (prior != null) {
                    val dx = (c + 0.5f) / COLS - prior.cx
                    val dy = (r + 0.5f) / ROWS - prior.cy
                    0.15f + exp(-((dx * dx + dy * dy) / (2f * 0.30f * 0.30f)))
                } else {
                    (1f - 0.9f * sqrt(nx * nx + ny * ny) / 0.707f).coerceAtLeast(0.08f)
                }
                val w = energyCells[r * COLS + c] * priorWeight
                weights[r * COLS + c] = w
                if (w > maxWeight) maxWeight = w
            }
        }
        if (maxWeight <= 0.5f) return null
        val threshold = maxWeight * 0.45f
        var sum = 0f
        var sx = 0f
        var sy = 0f
        var sxx = 0f
        var syy = 0f
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                val w = weights[r * COLS + c]
                if (w < threshold) continue
                val x = (c + 0.5f) * cellW
                val y = (r + 0.5f) * cellH
                sum += w
                sx += w * x
                sy += w * y
                sxx += w * x * x
                syy += w * y * y
            }
        }
        if (sum <= 0f) return null
        val meanX = sx / sum
        val meanY = sy / sum
        val varX = (sxx / sum - meanX * meanX).coerceAtLeast(0f)
        val varY = (syy / sum - meanY * meanY).coerceAtLeast(0f)
        val halfW = max(2.0 * sqrt(varX.toDouble()), width * 0.12)
        val halfH = max(2.0 * sqrt(varY.toDouble()), height * 0.14)
        return boxFromPixels(meanX.toDouble(), meanY.toDouble(), halfW, halfH, width, height)
    }

    private fun boxFromPixels(
        meanX: Double,
        meanY: Double,
        halfW: Double,
        halfH: Double,
        width: Int,
        height: Int,
    ): SubjectBox {
        val left = (meanX - halfW).coerceIn(0.0, (width - 1).toDouble())
        val right = (meanX + halfW).coerceIn(left + 1.0, width.toDouble())
        val top = (meanY - halfH).coerceIn(0.0, (height - 1).toDouble())
        val bottom = (meanY + halfH).coerceIn(top + 1.0, height.toDouble())
        return SubjectBox(
            cx = (((left + right) / 2.0) / width).toFloat().coerceIn(0f, 1f),
            cy = (((top + bottom) / 2.0) / height).toFloat().coerceIn(0f, 1f),
            w = ((right - left) / width).toFloat().coerceIn(0f, 1f),
            h = ((bottom - top) / height).toFloat().coerceIn(0f, 1f),
        )
    }
}
