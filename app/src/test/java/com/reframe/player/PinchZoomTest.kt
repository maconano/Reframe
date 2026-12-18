package com.reframe.player

import com.reframe.player.domain.PinchZoom
import com.reframe.player.domain.PinchZoomState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinchZoomTest {

    @Test
    fun pinchOutIncreasesZoomAroundCenter() {
        val next = PinchZoom.apply(
            current = PinchZoomState(),
            factor = 1.5f,
            panX = 0f,
            panY = 0f,
            focalX = 500f,
            focalY = 1000f,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
        )
        assertEquals(1.5f, next.zoom, 0.0001f)
        // Focal point is the viewport centre, so no pan offset is introduced.
        assertEquals(0f, next.offsetX, 0.0001f)
        assertEquals(0f, next.offsetY, 0.0001f)
    }

    @Test
    fun pinchAroundOffCentreFocusKeepsFocalPointFixed() {
        // Zooming 2x around (750, 1000) in a 1000x2000 viewport shifts the image left by 250px.
        val next = PinchZoom.apply(
            current = PinchZoomState(),
            factor = 2f,
            panX = 0f,
            panY = 0f,
            focalX = 750f,
            focalY = 1000f,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
        )
        assertEquals(2f, next.zoom, 0.0001f)
        assertEquals(-250f, next.offsetX, 0.0001f)
        assertEquals(0f, next.offsetY, 0.0001f)
    }

    @Test
    fun zoomIsClampedAndSnapsBackToFit() {
        val max = PinchZoom.apply(
            current = PinchZoomState(zoom = 2f),
            factor = 10f,
            panX = 0f,
            panY = 0f,
            focalX = 500f,
            focalY = 1000f,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
        )
        assertEquals(PinchZoom.MAX_ZOOM, max.zoom, 0.0001f)

        val fitted = PinchZoom.apply(
            current = PinchZoomState(zoom = 1.2f, offsetX = 40f, offsetY = -30f),
            factor = 0.5f,
            panX = 0f,
            panY = 0f,
            focalX = 500f,
            focalY = 1000f,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
        )
        assertEquals(PinchZoomState(), fitted)
    }

    @Test
    fun panIsClampedSoThePictureAlwaysCoversTheViewport() {
        val next = PinchZoom.apply(
            current = PinchZoomState(zoom = 2f),
            factor = 1f,
            panX = 5000f,
            panY = -5000f,
            focalX = 500f,
            focalY = 1000f,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
        )
        assertEquals(2f, next.zoom, 0.0001f)
        assertEquals(500f, next.offsetX, 0.0001f)
        assertEquals(-1000f, next.offsetY, 0.0001f)
    }

    @Test
    fun incrementalPinchMatchesSingleStep() {
        var state = PinchZoomState()
        val focalX = 400f
        val focalY = 700f
        val w = 1000f
        val h = 2000f
        repeat(4) {
            state = PinchZoom.apply(state, 1.2f, 0f, 0f, focalX, focalY, w, h)
        }
        val single = PinchZoom.apply(PinchZoomState(), 1.2f * 1.2f * 1.2f * 1.2f, 0f, 0f, focalX, focalY, w, h)
        assertEquals(single.zoom, state.zoom, 0.0001f)
        assertEquals(single.offsetX, state.offsetX, 0.01f)
        assertEquals(single.offsetY, state.offsetY, 0.01f)
        assertTrue(state.zoom > 2f)
    }
}
