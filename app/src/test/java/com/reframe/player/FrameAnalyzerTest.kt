package com.reframe.player

import com.reframe.player.domain.ContentBounds
import com.reframe.player.domain.FrameAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameAnalyzerTest {

    private fun syntheticFrame(
        width: Int,
        height: Int,
        contentLeft: Int,
        contentTop: Int,
        contentRight: Int,
        contentBottom: Int,
        barColor: Int = 0xFF000000.toInt(),
        seed: Int = 0,
    ): IntArray {
        val pixels = IntArray(width * height) { barColor }
        for (y in contentTop until contentBottom) {
            for (x in contentLeft until contentRight) {
                val r = (x * 7 + y * 3 + seed * 31 + 40) and 0xFF
                val g = (x * 5 + y * 11 + seed * 17 + 90) and 0xFF
                val b = ((x xor y) * 3 + seed * 13 + 150) and 0xFF
                pixels[y * width + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return pixels
    }

    private fun addNoise(pixels: IntArray, amplitude: Int, seed: Int = 1): IntArray {
        var state = seed * 747796405 + 2891336453L.toInt()
        return IntArray(pixels.size) { i ->
            state = state * 1664525 + 1013904223
            val n = ((state ushr 24) and 0xFF) % (2 * amplitude + 1) - amplitude
            val p = pixels[i]
            val r = (((p ushr 16) and 0xFF) + n).coerceIn(0, 255)
            val g = (((p ushr 8) and 0xFF) + n).coerceIn(0, 255)
            val b = ((p and 0xFF) + n).coerceIn(0, 255)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    @Test
    fun detectsFourThreePictureLetterboxedInsideNineSixteenFrame() {
        // 180x320 frame, 4:3 picture = 180x135, centred → top/bottom bars of 92.5 px.
        val w = 180
        val h = 320
        val pixels = syntheticFrame(w, h, contentLeft = 0, contentTop = 92, contentRight = 180, contentBottom = 227)
        val result = FrameAnalyzer.detect(pixels, w, h)

        assertTrue(result.valid)
        assertEquals(0f, result.bounds.left, 0.002f)
        assertEquals(1f, result.bounds.right, 0.002f)
        assertEquals(92f / 320f, result.bounds.top, 0.008f)
        assertEquals(1f - 93f / 320f, result.bounds.bottom, 0.008f)
        // Real picture is 4:3 after accounting for the 9:16 frame.
        val metrics = com.reframe.player.domain.FrameMetrics(9f / 16f, result.bounds)
        assertEquals("4:3", metrics.contentLabel)
        assertEquals("9:16", metrics.frameLabel)
        assertTrue(metrics.isReframable)
    }

    @Test
    fun detectsSixteenNinePicturePillarboxedInsideFourThreeFrame() {
        // 240x180 (4:3) frame, 16:9 picture = 240x135 → not pillarboxed; use 320x240 frame, picture 320x180.
        // For a true pillarbox: 4:3 frame 240x180 containing 4:3? Use 1:1 frame 180x180 with 16:9 picture 180x101.
        // Pillarbox case: 4:3 frame (240x180) with a 4:3 picture scaled to height → full width, so instead
        // place a 1:1 picture (180x180) centred inside 240x180: left/right bars of 30 px.
        val w = 240
        val h = 180
        val pixels = syntheticFrame(w, h, contentLeft = 30, contentTop = 0, contentRight = 210, contentBottom = 180)
        val result = FrameAnalyzer.detect(pixels, w, h)

        assertTrue(result.valid)
        assertEquals(30f / 240f, result.bounds.left, 0.01f)
        assertEquals(1f - 30f / 240f, result.bounds.right, 0.01f)
        assertEquals(0f, result.bounds.top, 0.002f)
        assertEquals(1f, result.bounds.bottom, 0.002f)
    }

    @Test
    fun detectsWindowboxedPicture() {
        val w = 320
        val h = 180
        // 4:3 picture 160x120 centred in 16:9 frame → 80 px side bars, 30 px top/bottom bars.
        val pixels = syntheticFrame(w, h, contentLeft = 80, contentTop = 30, contentRight = 240, contentBottom = 150)
        val result = FrameAnalyzer.detect(pixels, w, h)

        assertTrue(result.valid)
        assertEquals(0.25f, result.bounds.left, 0.01f)
        assertEquals(0.75f, result.bounds.right, 0.01f)
        assertEquals(30f / 180f, result.bounds.top, 0.012f)
        assertEquals(150f / 180f, result.bounds.bottom, 0.012f)
    }

    @Test
    fun detectsColouredAndNoisyBars() {
        val w = 180
        val h = 320
        val coloredBars = syntheticFrame(w, h, 0, 92, 180, 227, barColor = 0xFFF2F2F2.toInt())
        val noisy = addNoise(coloredBars, amplitude = 2)
        val result = FrameAnalyzer.detect(noisy, w, h)
        assertTrue(result.valid)
        assertEquals(92f / 320f, result.bounds.top, 0.01f)
        assertEquals(1f - 93f / 320f, result.bounds.bottom, 0.01f)

        val darkGrey = syntheticFrame(w, h, 0, 92, 180, 227, barColor = 0xFF141414.toInt())
        val greyResult = FrameAnalyzer.detect(addNoise(darkGrey, amplitude = 1, seed = 7), w, h)
        assertTrue(greyResult.valid)
        assertEquals(92f / 320f, greyResult.bounds.top, 0.01f)
    }

    @Test
    fun fullFrameVideo_isNotCropped() {
        val w = 320
        val h = 180
        val pixels = syntheticFrame(w, h, 0, 0, w, h)
        val result = FrameAnalyzer.detect(pixels, w, h)
        assertTrue(result.valid)
        assertTrue("Full frame should be detected as-is, got ${result.bounds}", result.bounds.isFullFrame)
    }

    @Test
    fun tinyFlatEdgesBelowNoiseThreshold_areIgnored() {
        val w = 200
        val h = 100
        // 1 px flat edge on each side (0.5–1 %) should snap to zero.
        val pixels = syntheticFrame(w, h, 1, 1, 199, 99)
        val result = FrameAnalyzer.detect(pixels, w, h)
        assertTrue(result.valid)
        assertTrue(result.bounds.isFullFrame)
    }

    @Test
    fun blackFrame_isRejectedAsInvalid() {
        val pixels = IntArray(180 * 320) { 0xFF000000.toInt() }
        val result = FrameAnalyzer.detect(pixels, 180, 320)
        assertFalse(result.valid)
        assertEquals(ContentBounds.FULL, result.bounds)
    }

    @Test
    fun aggregate_usesMedianAndIgnoresFadeFrame() {
        val w = 180
        val h = 320
        val good = FrameAnalyzer.detect(syntheticFrame(w, h, 0, 92, 180, 227), w, h)
        val goodShifted = FrameAnalyzer.detect(syntheticFrame(w, h, 0, 93, 180, 226, seed = 2), w, h)
        val goodNoisy = FrameAnalyzer.detect(addNoise(syntheticFrame(w, h, 0, 92, 180, 227, seed = 3), 2), w, h)
        val black = FrameAnalyzer.detect(IntArray(w * h) { 0xFF000000.toInt() }, w, h)
        val fullFrameOutlier = FrameAnalyzer.FrameResult(ContentBounds.FULL, valid = true)

        val summary = FrameAnalyzer.aggregate(listOf(good, black, goodShifted, fullFrameOutlier, goodNoisy))
        assertEquals(4, summary.validFrames)
        assertEquals(5, summary.totalFrames)
        assertEquals(92f / 320f, summary.bounds.top, 0.008f)
        assertEquals(1f - 93f / 320f, summary.bounds.bottom, 0.008f)
        assertEquals(0f, summary.bounds.left, 0.001f)
        assertEquals(1f, summary.bounds.right, 0.001f)
        assertTrue(summary.confidence > 0.5f)
    }

    @Test
    fun aggregate_withOnlyInvalidFrames_returnsFullFrameWithZeroConfidence() {
        val invalid = FrameAnalyzer.FrameResult(ContentBounds.FULL, valid = false)
        val summary = FrameAnalyzer.aggregate(listOf(invalid, invalid))
        assertEquals(ContentBounds.FULL, summary.bounds)
        assertEquals(0, summary.validFrames)
        assertEquals(0f, summary.confidence, 0.0001f)
        assertFalse(summary.hasReliableDetection)
    }
}
