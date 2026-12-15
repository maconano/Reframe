package com.reframe.player.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Finds the real picture inside a decoded video frame by stripping uniform border bands
 * (letterbox, pillarbox and windowbox bars — black, white or any solid colour).
 *
 * The detector is deliberately dependency-free so it can be unit-tested on synthetic pixel buffers.
 * It is run on several sampled frames and the per-side results are combined with a median, which
 * makes it resilient to fades, dark scenes and single-frame outliers.
 */
object FrameAnalyzer {

    data class Config(
        /** Mean absolute colour difference between neighbouring pixels below which a line is "flat". */
        val edgeThreshold: Float = 7.0f,
        /** Maximum per-channel distance from the border reference colour. */
        val colorTolerance: Float = 28.0f,
        /** Maximum luma standard deviation for a flat bar line. */
        val lumaStdThreshold: Float = 9.0f,
        /** A bar may never eat more than this fraction of one side. */
        val maxBarFractionPerSide: Float = 0.46f,
        /** The remaining picture must be at least this large in both dimensions. */
        val minContentFraction: Float = 0.20f,
        /** Detected bars thinner than this are treated as compression noise and ignored. */
        val minBarFraction: Float = 0.012f,
    )

    data class FrameResult(
        val bounds: ContentBounds,
        val valid: Boolean,
    )

    data class Summary(
        val bounds: ContentBounds,
        val validFrames: Int,
        val totalFrames: Int,
        /** 0..1 — how consistent the detections were across frames. */
        val confidence: Float,
    ) {
        val hasReliableDetection: Boolean get() = validFrames > 0 && confidence >= 0.25f
    }

    fun detect(
        pixels: IntArray,
        width: Int,
        height: Int,
        config: Config = Config(),
    ): FrameResult {
        if (width < 8 || height < 8 || pixels.size < width * height) {
            return FrameResult(ContentBounds.FULL, valid = false)
        }

        val maxColBar = (width * config.maxBarFractionPerSide).toInt().coerceAtLeast(1)
        val maxRowBar = (height * config.maxBarFractionPerSide).toInt().coerceAtLeast(1)

        // ---- Pass 1: vertical borders (pillarbox). Columns span the full frame height, so
        // pillarbox bars are flat even when the picture itself is letterboxed as well.
        val colStats = lineStats(pixels, width, height, columns = true)
        val leftBar = scanBar(colStats, width, fromStart = true, maxBar = maxColBar, config)
        val rightBar = scanBar(colStats, width, fromStart = false, maxBar = maxColBar, config)

        val contentLeft = leftBar
        val contentRight = width - rightBar
        if (contentRight - contentLeft < width * config.minContentFraction) {
            return FrameResult(ContentBounds.FULL, valid = false)
        }

        // ---- Pass 2: horizontal borders (letterbox) inside the remaining columns.
        val rowStats = lineStats(
            pixels = pixels,
            width = width,
            height = height,
            columns = false,
            from = contentLeft,
            until = contentRight,
        )
        val topBar = scanBar(rowStats, height, fromStart = true, maxBar = maxRowBar, config)
        val bottomBar = scanBar(rowStats, height, fromStart = false, maxBar = maxRowBar, config)

        val contentTop = topBar
        val contentBottom = height - bottomBar
        if (contentBottom - contentTop < height * config.minContentFraction) {
            return FrameResult(ContentBounds.FULL, valid = false)
        }

        var l = leftBar.toFloat() / width
        var r = rightBar.toFloat() / width
        var t = topBar.toFloat() / height
        var b = bottomBar.toFloat() / height

        // Snap noise-level bars to zero, then re-check the minimum picture size.
        if (l < config.minBarFraction) l = 0f
        if (r < config.minBarFraction) r = 0f
        if (t < config.minBarFraction) t = 0f
        if (b < config.minBarFraction) b = 0f

        val bounds = ContentBounds(l, t, 1f - r, 1f - b).sanitized()
        val valid = bounds.width >= config.minContentFraction && bounds.height >= config.minContentFraction
        return FrameResult(if (valid) bounds else ContentBounds.FULL, valid)
    }

    fun aggregate(
        results: List<FrameResult>,
        config: Config = Config(),
    ): Summary {
        val valid = results.filter { it.valid }
        if (valid.isEmpty()) {
            return Summary(ContentBounds.FULL, validFrames = 0, totalFrames = results.size, confidence = 0f)
        }

        fun side(selector: (BarFractions) -> Float): Float = median(valid.map { selector(it.bounds.barFractions()) })

        var l = side { it.left }
        var r = side { it.right }
        var t = side { it.top }
        var b = side { it.bottom }
        if (l < config.minBarFraction) l = 0f
        if (r < config.minBarFraction) r = 0f
        if (t < config.minBarFraction) t = 0f
        if (b < config.minBarFraction) b = 0f

        val bounds = ContentBounds(l, t, 1f - r, 1f - b).sanitized()

        val deviation = valid.map { frame ->
            val bars = frame.bounds.barFractions()
            (abs(bars.left - l) + abs(bars.right - r) + abs(bars.top - t) + abs(bars.bottom - b)) / 4f
        }.average().toFloat()
        val consistency = (1f - deviation * 12f).coerceIn(0f, 1f)
        val coverage = valid.size.toFloat() / results.size.coerceAtLeast(1)
        val confidence = (coverage * (0.65f + 0.35f * consistency)).coerceIn(0f, 1f)

        return Summary(bounds, valid.size, results.size, confidence)
    }

    // ---------------------------------------------------------------------------------------------

    private class LineStats(
        val energy: FloatArray,
        val meanR: FloatArray,
        val meanG: FloatArray,
        val meanB: FloatArray,
        val stdLuma: FloatArray,
    )

    /**
     * Computes per-column (columns = true) or per-row statistics. For rows, only pixels in
     * [from, until) are considered, which excludes already-detected pillarbox columns.
     */
    private fun lineStats(
        pixels: IntArray,
        width: Int,
        height: Int,
        columns: Boolean,
        from: Int = 0,
        until: Int = if (columns) width else height,
    ): LineStats {
        val count = if (columns) width else height
        val energy = FloatArray(count)
        val meanR = FloatArray(count)
        val meanG = FloatArray(count)
        val meanB = FloatArray(count)
        val stdLuma = FloatArray(count)

        if (columns) {
            val yStart = 0
            val yEnd = height
            for (x in 0 until width) {
                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                var sumL = 0f
                var sumL2 = 0f
                var diffSum = 0f
                var n = 0
                for (y in yStart until yEnd) {
                    val p = pixels[y * width + x]
                    val r = (p ushr 16) and 0xFF
                    val g = (p ushr 8) and 0xFF
                    val b = p and 0xFF
                    val l = 0.299f * r + 0.587f * g + 0.114f * b
                    sumR += r
                    sumG += g
                    sumB += b
                    sumL += l
                    sumL2 += l * l
                    n++
                    if (y + 1 < yEnd) {
                        val q = pixels[(y + 1) * width + x]
                        diffSum += channelDistance(p, q)
                    }
                }
                meanR[x] = sumR / n
                meanG[x] = sumG / n
                meanB[x] = sumB / n
                energy[x] = if (n > 1) diffSum / (n - 1) else 0f
                val meanL = sumL / n
                stdLuma[x] = sqrt(max(0f, sumL2 / n - meanL * meanL))
            }
        } else {
            for (y in 0 until height) {
                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                var sumL = 0f
                var sumL2 = 0f
                var diffSum = 0f
                var n = 0
                var previous = 0
                for (x in from until until) {
                    val p = pixels[y * width + x]
                    val r = (p ushr 16) and 0xFF
                    val g = (p ushr 8) and 0xFF
                    val b = p and 0xFF
                    val l = 0.299f * r + 0.587f * g + 0.114f * b
                    sumR += r
                    sumG += g
                    sumB += b
                    sumL += l
                    sumL2 += l * l
                    if (n > 0) diffSum += channelDistance(previous, p)
                    previous = p
                    n++
                }
                meanR[y] = sumR / n
                meanG[y] = sumG / n
                meanB[y] = sumB / n
                energy[y] = if (n > 1) diffSum / (n - 1) else 0f
                val meanL = sumL / n
                stdLuma[y] = sqrt(max(0f, sumL2 / n - meanL * meanL))
            }
        }
        return LineStats(energy, meanR, meanG, meanB, stdLuma)
    }

    /** Counts consecutive flat, reference-coloured lines from one edge, up to [maxBar]. */
    private fun scanBar(
        stats: LineStats,
        size: Int,
        fromStart: Boolean,
        maxBar: Int,
        config: Config,
    ): Int {
        val step = if (fromStart) 1 else -1
        val edgeA = if (fromStart) 0 else size - 1
        val edgeB = (edgeA + step).coerceIn(0, size - 1)
        val refR = (stats.meanR[edgeA] + stats.meanR[edgeB]) / 2f
        val refG = (stats.meanG[edgeA] + stats.meanG[edgeB]) / 2f
        val refB = (stats.meanB[edgeA] + stats.meanB[edgeB]) / 2f

        var bar = 0
        while (bar < maxBar) {
            val index = if (fromStart) bar else size - 1 - bar
            if (!isBarLine(stats, index, refR, refG, refB, config)) break
            bar++
        }
        return bar
    }

    private fun isBarLine(
        stats: LineStats,
        index: Int,
        refR: Float,
        refG: Float,
        refB: Float,
        config: Config,
    ): Boolean {
        if (stats.energy[index] > config.edgeThreshold) return false
        if (stats.stdLuma[index] > config.lumaStdThreshold) return false
        val dr = abs(stats.meanR[index] - refR)
        val dg = abs(stats.meanG[index] - refG)
        val db = abs(stats.meanB[index] - refB)
        return (dr + dg + db) / 3f <= config.colorTolerance
    }

    private fun channelDistance(a: Int, b: Int): Float {
        val dr = abs(((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF))
        val dg = abs(((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF))
        val db = abs((a and 0xFF) - (b and 0xFF))
        return (dr + dg + db) / 3f
    }

    private fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2f
    }
}
