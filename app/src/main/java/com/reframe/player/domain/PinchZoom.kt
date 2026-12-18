package com.reframe.player.domain

/**
 * User pinch-to-zoom state for the player viewport. Applied on top of the layout plan (and the
 * follow-cam transform): final scale = baseScale * zoom, final translation = baseTranslation *
 * zoom + offset. Offsets are in viewport pixels relative to the centred base transform.
 */
data class PinchZoomState(
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
)

object PinchZoom {
    /** Maximum magnification reachable by pinching (relative to the fitted picture). */
    const val MAX_ZOOM = 3f

    /** Below this the picture snaps back to the fitted (1x) state. */
    private const val SNAP_TO_FIT = 1.001f

    /**
     * Applies one pinch/pan step.
     *
     * @param factor ratio between the new and previous two-finger span.
     * @param panX horizontal movement of the two-finger centroid since the last step (viewport px).
     * @param panY vertical movement of the two-finger centroid since the last step (viewport px).
     * @param focalX x of the pinch focal point (centroid) in viewport pixels.
     * @param focalY y of the pinch focal point (centroid) in viewport pixels.
     */
    fun apply(
        current: PinchZoomState,
        factor: Float,
        panX: Float,
        panY: Float,
        focalX: Float,
        focalY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
    ): PinchZoomState {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return current
        val baseZoom = current.zoom.coerceIn(1f, MAX_ZOOM)
        val zoom = if (factor.isFinite() && factor > 0f) {
            (baseZoom * factor).coerceIn(1f, MAX_ZOOM)
        } else {
            baseZoom
        }
        if (zoom <= SNAP_TO_FIT) return PinchZoomState()
        val applied = zoom / baseZoom
        val cx = viewportWidth / 2f
        val cy = viewportHeight / 2f
        // Keep the picture point under the focal point fixed while scaling around it.
        var ox = current.offsetX * applied + (1f - applied) * (focalX - cx) + panX
        var oy = current.offsetY * applied + (1f - applied) * (focalY - cy) + panY
        // Do not let the magnified picture be dragged past its own edges.
        val maxX = viewportWidth * (zoom - 1f) / 2f
        val maxY = viewportHeight * (zoom - 1f) / 2f
        ox = ox.coerceIn(-maxX, maxX)
        oy = oy.coerceIn(-maxY, maxY)
        return PinchZoomState(zoom = zoom, offsetX = ox, offsetY = oy)
    }
}
