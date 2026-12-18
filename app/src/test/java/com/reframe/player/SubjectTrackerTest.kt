package com.reframe.player

import com.reframe.player.domain.SubjectBox
import com.reframe.player.domain.SubjectTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubjectTrackerTest {

    private fun frame(width: Int, height: Int, fill: Int): IntArray =
        IntArray(width * height) { fill }

    private fun paintRect(pixels: IntArray, width: Int, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        for (y in y0 until y1) for (x in x0 until x1) pixels[y * width + x] = color
    }

    @Test
    fun prefersClusterNearPrior() {
        val w = 160
        val h = 90
        val pixels = frame(w, h, 0xFF202020.toInt())
        // Two skin-toned blobs; the left one is larger.
        paintRect(pixels, w, 24, 25, 52, 65, 0xFFD9A184.toInt())
        paintRect(pixels, w, 110, 28, 132, 62, 0xFFD9A184.toInt())

        val withoutPrior = SubjectTracker.detect(pixels, w, h)
        assertNotNull(withoutPrior)
        assertTrue("largest blob should win without prior", withoutPrior!!.cx < 0.5f)

        val rightPrior = SubjectBox(cx = 0.75f, cy = 0.5f, w = 0.2f, h = 0.3f)
        val withPrior = SubjectTracker.detect(pixels, w, h, rightPrior)
        assertNotNull(withPrior)
        assertEquals(0.75f, withPrior!!.cx, 0.12f)
        assertEquals(0.5f, withPrior.cy, 0.12f)
    }

    @Test
    fun fallsBackToSaliencyWithoutSkin() {
        val w = 160
        val h = 90
        val pixels = frame(w, h, 0xFF101010.toInt())
        // High-contrast checker block in the upper-left quadrant.
        for (y in 10 until 40) for (x in 20 until 60) {
            pixels[y * w + x] = if ((x / 4 + y / 4) % 2 == 0) 0xFFF0F0F0.toInt() else 0xFF000000.toInt()
        }
        val box = SubjectTracker.detect(pixels, w, h)
        assertNotNull(box)
        assertTrue(box!!.cx in 0.15f..0.45f)
        assertTrue(box.cy in 0.15f..0.55f)
    }
}
