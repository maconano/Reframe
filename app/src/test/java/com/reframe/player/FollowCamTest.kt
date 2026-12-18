package com.reframe.player

import com.reframe.player.data.model.TrackPoint
import com.reframe.player.domain.FollowCam
import com.reframe.player.domain.FollowTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowCamTest {

    private fun point(cx: Float, cy: Float, w: Float, h: Float) = TrackPoint(0L, cx, cy, w, h)

    @Test
    fun fillsViewportAndZoomsForCentredSubject() {
        // Portrait 9:16 video fitted in a 1080x2400 viewport leaves 240px of bars; follow mode
        // must at least cover the viewport (zoom 1.25) so the framing visibly tightens.
        val target = FollowCam.target(
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            videoAspect = 9f / 16f,
            planScale = 1f,
            planRotationDegrees = 0,
            point = point(0.5f, 0.5f, 0.95f, 0.98f),
            baseTx = 0f,
            baseTy = 0f,
        )
        assertTrue("follow must cover the viewport, scale was ${target.scale}", target.scale >= 1.25f - 1e-3f)
    }

    @Test
    fun pansToCentreAnOffCentreSubject() {
        // SMART_FILL base plan (scale 1.25) already covers 1080x2400 with a 9:16 video.
        // Subject at x=0.35 (162px left of centre at base scale) -> camera zooms to 1.143x and
        // shifts the frame right so the subject sits exactly on the viewport centre.
        val planScale = 1.25f
        val target = FollowCam.target(
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            videoAspect = 9f / 16f,
            planScale = planScale,
            planRotationDegrees = 0,
            point = point(cx = 0.35f, cy = 0.5f, w = 0.3f, h = 0.6f),
            baseTx = 0f,
            baseTy = 0f,
        )
        val zoom = 1080f / (1350f - 2f * 202.5f) // 1.142857
        val expectedScale = planScale * zoom
        assertEquals(expectedScale, target.scale, 1e-3f)
        assertTrue("frame must shift right (positive tx), was ${target.tx}", target.tx > 200f)
        // Subject screen offset from the viewport centre: zoom * subjectOffset + tx == 0.
        val subjectOffsetAtBase = -202.5f
        assertEquals(0f, zoom * subjectOffsetAtBase + target.tx, 0.5f)
        assertEquals(0f, target.ty, 0.5f)
    }

    @Test
    fun rotatedLandscapeVideoGetsRealFollowCameraMotion() {
        // 16:9 landscape video auto-rotated 90° to fill a portrait screen (planScale 1.778).
        val planScale = 1080f / 607.5f
        val centred = FollowCam.target(
            1080f, 2400f, 16f / 9f, planScale, 90,
            point(0.5f, 0.5f, 0.25f, 0.5f), 0f, 0f,
        )
        val shifted = FollowCam.target(
            1080f, 2400f, 16f / 9f, planScale, 90,
            point(0.5f, 0.25f, 0.25f, 0.5f), 0f, 0f,
        )
        // Relative zoom on top of the layout plan is strong enough to look like a fan-cam.
        val relativeZoom = centred.scale / planScale
        assertTrue("relative follow zoom was $relativeZoom", relativeZoom >= 1.5f)
        // Subject near the top of the landscape frame ends up on the right after the 90° turn;
        // the frame must pan left to bring it back to the centre.
        assertTrue("must pan horizontally, was ${shifted.tx}", shifted.tx < -100f)
        val subjectOffsetAfterRotation = planScale * 151.875f // 270 px right of centre
        val shiftedZoom = shifted.scale / planScale
        assertEquals(0f, shiftedZoom * subjectOffsetAfterRotation + shifted.tx, 0.5f)
        assertEquals(0f, centred.tx, 0.5f)
    }

    @Test
    fun smallerSubjectGetsStrongerZoom() {
        val small = FollowCam.target(1080f, 2400f, 9f / 16f, 1f, 0, point(0.5f, 0.5f, 0.2f, 0.2f), 0f, 0f)
        val medium = FollowCam.target(1080f, 2400f, 9f / 16f, 1f, 0, point(0.5f, 0.5f, 0.2f, 0.4f), 0f, 0f)
        assertTrue("small subject should zoom more", small.scale > medium.scale)
        assertEquals(FollowCam.MAX_ZOOM, small.scale, 1e-3f)
        assertEquals(1.71875f, medium.scale, 1e-3f)
    }

    @Test
    fun followFrameAlwaysCoversViewport() {
        val cases = listOf(
            Triple(point(0.05f, 0.05f, 0.2f, 0.3f), 0, 9f / 16f),
            Triple(point(0.95f, 0.9f, 0.4f, 0.6f), 90, 16f / 9f),
            Triple(point(0.5f, 0.3f, 0.7f, 0.8f), 0, 3f / 4f),
        )
        for ((pt, rotation, aspect) in cases) {
            val planScale = 1f
            val target = FollowCam.target(1080f, 2400f, aspect, planScale, rotation, pt, 0f, 0f)
            val quarterTurn = rotation == 90 || rotation == 270
            val videoWidth = if (aspect >= 1080f / 2400f) 1080f else 2400f * aspect
            val videoHeight = if (aspect >= 1080f / 2400f) 1080f / aspect else 2400f
            val frameW = (if (quarterTurn) videoHeight else videoWidth) * planScale
            val frameH = (if (quarterTurn) videoWidth else videoHeight) * planScale
            val zoom = target.scale / planScale
            assertTrue("frame width must cover viewport", frameW * zoom >= 1080f - 0.5f)
            assertTrue("frame height must cover viewport", frameH * zoom >= 2400f - 0.5f)
            val maxTx = (frameW * zoom - 1080f) / 2f
            val maxTy = (frameH * zoom - 2400f) / 2f
            assertTrue("tx within cover bounds", kotlin.math.abs(target.tx) <= maxTx + 0.5f)
            assertTrue("ty within cover bounds", kotlin.math.abs(target.ty) <= maxTy + 0.5f)
        }
    }

    @Test
    fun withoutTrackedPointReturnsBasePlan() {
        val target = FollowCam.target(1080f, 2400f, 16f / 9f, 1.5f, 90, null, 12f, -8f)
        assertEquals(FollowTransform(1.5f, 12f, -8f), target)
    }

    @Test
    fun smoothingApproachesTargetAndSettles() {
        val target = FollowTransform(1.5f, 200f, -100f)
        var current = FollowTransform(1f, 0f, 0f)
        repeat(120) { current = FollowCam.smooth(current, target, 16f) }
        assertEquals(target.scale, current.scale, 0.01f)
        assertEquals(target.tx, current.tx, 0.5f)
        assertEquals(target.ty, current.ty, 0.5f)

        // First step should move a fraction of the way, never jump straight to the target.
        val first = FollowCam.smooth(FollowTransform(1f, 0f, 0f), target, 16f)
        assertTrue(first.scale > 1f && first.scale < target.scale)
    }
}
