package com.reframe.player.domain

import com.reframe.player.data.model.TrackPoint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/** A follow-cam transform applied on top of the base layout plan (pivot = viewport centre). */
data class FollowTransform(
    val scale: Float,
    val tx: Float,
    val ty: Float,
)

/**
 * Pure geometry for the person-follow "fan-cam" (inspired by Samsung Galaxy AI's *My FanCam*,
 * which reframes a finished video around a tracked person, keeping them centred like a dedicated
 * camera operator).
 *
 * The virtual camera always works on a viewport-filling crop of the picture:
 *  - **Pan**: the frame is translated so the tracked subject lands on the viewport centre, clamped
 *    only so the crop never leaves the video frame.
 *  - **Zoom**: the crop tightens until the subject fills a comfortable share of the screen, and
 *    zooms in further when the subject is far from the centre (a crop window that stays inside
 *    the frame cannot pan past the edge, so it zooms instead — exactly like a real operator).
 *
 * Kept free of Android dependencies so the framing math can be unit-tested.
 */
object FollowCam {

    /** Share of the viewport height the subject box should occupy after zooming. */
    const val TARGET_FRACTION = 0.55f

    /** Upper bound of the virtual camera zoom relative to the fitted picture. */
    const val MAX_ZOOM = 2.0f

    /** Time constant of the camera easing (larger = lazier, more cinematic motion). */
    const val SMOOTHING_MS = 240f

    /**
     * Computes the target transform for [point] (normalised to the upright video frame) on top of
     * the base plan ([planScale], [planRotationDegrees], [baseTx], [baseTy]). Returns the base
     * transform unchanged when there is no tracked point.
     */
    fun target(
        viewportWidth: Float,
        viewportHeight: Float,
        videoAspect: Float,
        planScale: Float,
        planRotationDegrees: Int,
        point: TrackPoint?,
        baseTx: Float,
        baseTy: Float,
    ): FollowTransform {
        if (point == null || viewportWidth <= 0f || viewportHeight <= 0f) {
            return FollowTransform(planScale, baseTx, baseTy)
        }
        val w = viewportWidth
        val h = viewportHeight
        val aspect = if (videoAspect.isFinite() && videoAspect > 0f) videoAspect else 16f / 9f
        val videoWidth: Float
        val videoHeight: Float
        if (aspect >= w / h) {
            videoWidth = w
            videoHeight = w / aspect
        } else {
            videoHeight = h
            videoWidth = h * aspect
        }
        val quarterTurn = planRotationDegrees == 90 || planRotationDegrees == 270
        val radians = Math.toRadians(planRotationDegrees.toDouble())
        val cos = cos(radians).toFloat()
        val sin = sin(radians).toFloat()

        // Subject offset from the viewport centre in the fitted (pre-plan) frame.
        val vx = (point.cx - 0.5f) * videoWidth
        val vy = (point.cy - 0.5f) * videoHeight
        val rx = vx * cos - vy * sin
        val ry = vx * sin + vy * cos
        // Where the base plan already places the subject, relative to the viewport centre.
        val subjectX = planScale * rx + baseTx
        val subjectY = planScale * ry + baseTy

        // On-screen frame size after the base plan (rotation swaps the fitted dimensions).
        val frameW = (if (quarterTurn) videoHeight else videoWidth) * planScale
        val frameH = (if (quarterTurn) videoWidth else videoHeight) * planScale

        // Zoom needed so the frame covers the viewport (no black bars in follow mode).
        val coverZoom = max(w / frameW, h / frameH).coerceAtLeast(1f)

        // On-screen height of the subject box after the base plan.
        val extent = ((if (quarterTurn) point.w * videoWidth else point.h * videoHeight) * planScale)
            .coerceAtLeast(1f)
        val framingZoom = (TARGET_FRACTION * h / extent).coerceAtMost(MAX_ZOOM)

        // A crop window that stays inside the frame can pan at most to the frame edge. If the
        // subject is further out than that, zoom in just enough to bring it back to the centre.
        val centerZoomX = if (frameW > 2f * abs(subjectX)) {
            (w / (frameW - 2f * abs(subjectX))).coerceAtMost(MAX_ZOOM)
        } else {
            MAX_ZOOM
        }
        val centerZoomY = if (frameH > 2f * abs(subjectY)) {
            (h / (frameH - 2f * abs(subjectY))).coerceAtMost(MAX_ZOOM)
        } else {
            MAX_ZOOM
        }
        val zoom = maxOf(coverZoom, framingZoom, centerZoomX, centerZoomY)
        val scale = planScale * zoom

        // Translate so the subject lands on the viewport centre.
        var tx = -zoom * subjectX
        var ty = -zoom * subjectY

        // Keep the viewport covered by the (always covering) frame.
        val halfFrameW = frameW * zoom / 2f
        val halfFrameH = frameH * zoom / 2f
        val maxTx = (halfFrameW - w / 2f).coerceAtLeast(0f)
        val maxTy = (halfFrameH - h / 2f).coerceAtLeast(0f)
        tx = tx.coerceIn(-maxTx, maxTx)
        ty = ty.coerceIn(-maxTy, maxTy)
        return FollowTransform(scale, tx, ty)
    }

    /** Frame-rate independent exponential smoothing towards [target]. */
    fun smooth(current: FollowTransform, target: FollowTransform, dtMs: Float): FollowTransform {
        val alpha = 1f - exp(-dtMs.coerceIn(1f, 64f) / SMOOTHING_MS)
        return FollowTransform(
            scale = current.scale + (target.scale - current.scale) * alpha,
            tx = current.tx + (target.tx - current.tx) * alpha,
            ty = current.ty + (target.ty - current.ty) * alpha,
        )
    }
}
