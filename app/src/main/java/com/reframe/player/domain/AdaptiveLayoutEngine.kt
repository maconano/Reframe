package com.reframe.player.domain

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class LayoutMode(val title: String, val description: String) {
    /** Removes baked-in bars, picks the best rotation and shows 100 % of the real picture. */
    SMART_FIT("Smart fit", "Crop bars, auto-rotate, show all of the picture"),

    /** Same auto-rotation and bar removal, then zooms until the screen is completely covered. */
    SMART_FILL("Fill screen", "Crop bars, auto-rotate, zoom to fill the screen"),

    /** Plays the file untouched: no bar removal, no rotation, no zoom. */
    ORIGINAL("Original", "Leave the frame exactly as it was encoded"),
}

/**
 * Result of the layout solver. All pixel values are in the coordinate space of the viewport-sized
 * player view; [scale], [rotationDegrees], [translationX] and [translationY] can be applied directly
 * to that view (pivot = its centre).
 */
data class LayoutPlan(
    val viewportWidth: Float,
    val viewportHeight: Float,
    val videoAspect: Float,
    val bounds: ContentBounds,
    val mode: LayoutMode,
    val rotationDegrees: Int,
    val scale: Float,
    val translationX: Float,
    val translationY: Float,
    /** Width of the visible picture after cropping, rotation and scaling. */
    val contentWidthPx: Float,
    /** Height of the visible picture after cropping, rotation and scaling. */
    val contentHeightPx: Float,
    /** Fraction of the viewport that is covered by picture (0..1). */
    val coverage: Float,
    /** Fraction of the real picture that remains visible (0..1). */
    val visibleContentFraction: Float,
    /** Aspect ratio of the cropped picture before rotation (width / height). */
    val contentAspect: Float,
    /** Aspect ratio of the cropped picture after rotation (width / height). */
    val rotatedContentAspect: Float,
    /** Aspect ratio of the viewport (width / height). */
    val screenAspect: Float,
) {
    val unusedScreenFraction: Float get() = (1f - coverage).coerceIn(0f, 1f)
    val croppedContentFraction: Float get() = (1f - visibleContentFraction).coerceIn(0f, 1f)
    val isRotated: Boolean get() = rotationDegrees == 90 || rotationDegrees == 270
    val isIdentity: Boolean
        get() = rotationDegrees == 0 && kotlin.math.abs(scale - 1f) < 1e-3f &&
            kotlin.math.abs(translationX) < 0.5f && kotlin.math.abs(translationY) < 0.5f
}

/**
 * Pure geometry solver for the adaptive reframing feature.
 *
 * Given a viewport, the display aspect ratio of the video file and the detected picture rectangle,
 * it evaluates the candidate rotations (0°, 90°, 270° — 180° is available manually) and returns the
 * transform that makes the real picture as large as possible.
 *
 * SMART_FIT  → contain the cropped picture, maximise its on-screen area (maximise scale factor).
 * SMART_FILL → cover the viewport, minimise the amount of picture that has to be cropped.
 * ORIGINAL   → contain the untouched frame, rotation only when explicitly requested.
 */
object AdaptiveLayoutEngine {

    private val AUTO_ROTATIONS = intArrayOf(0, 90, 270)

    fun plan(
        viewportWidth: Float,
        viewportHeight: Float,
        videoAspect: Float,
        bounds: ContentBounds = ContentBounds.FULL,
        mode: LayoutMode = LayoutMode.SMART_FIT,
        rotationOverride: Int? = null,
    ): LayoutPlan {
        require(viewportWidth > 0f && viewportHeight > 0f) { "Viewport must be non-empty" }
        val safeAspect = if (videoAspect.isFinite() && videoAspect > 0f) videoAspect else 16f / 9f
        val safeBounds = if (mode == LayoutMode.ORIGINAL) ContentBounds.FULL else bounds.sanitized()

        // PlayerView (RESIZE_MODE_FIT) letterboxes the untouched video inside the viewport.
        val viewportAspect = viewportWidth / viewportHeight
        val videoWidth: Float
        val videoHeight: Float
        if (safeAspect >= viewportAspect) {
            videoWidth = viewportWidth
            videoHeight = viewportWidth / safeAspect
        } else {
            videoHeight = viewportHeight
            videoWidth = viewportHeight * safeAspect
        }
        val videoLeft = (viewportWidth - videoWidth) / 2f
        val videoTop = (viewportHeight - videoHeight) / 2f

        // Real picture inside the player view before any transform.
        val contentWidth = safeBounds.width * videoWidth
        val contentHeight = safeBounds.height * videoHeight
        val contentCenterX = videoLeft + safeBounds.centerX * videoWidth
        val contentCenterY = videoTop + safeBounds.centerY * videoHeight
        val deltaX = contentCenterX - viewportWidth / 2f
        val deltaY = contentCenterY - viewportHeight / 2f

        val override = rotationOverride?.let(::normaliseRotation)
        val candidates = if (mode == LayoutMode.ORIGINAL) {
            intArrayOf(override ?: 0)
        } else if (override != null) {
            intArrayOf(override)
        } else {
            AUTO_ROTATIONS
        }

        var bestRotation = candidates.first()
        var bestScale = Float.NaN
        var bestScore = if (mode == LayoutMode.SMART_FILL) Float.MAX_VALUE else -1f

        for (rotation in candidates) {
            val quarterTurn = rotation == 90 || rotation == 270
            val rotatedWidth = if (quarterTurn) contentHeight else contentWidth
            val rotatedHeight = if (quarterTurn) contentWidth else contentHeight
            val containScale = min(viewportWidth / rotatedWidth, viewportHeight / rotatedHeight)
            val coverScale = max(viewportWidth / rotatedWidth, viewportHeight / rotatedHeight)

            when (mode) {
                LayoutMode.SMART_FIT, LayoutMode.ORIGINAL -> {
                    // Larger scale = larger visible picture. Ties keep the earlier candidate,
                    // which prefers 0° over 90° / 270°.
                    if (containScale > bestScore + 1e-4f) {
                        bestScore = containScale
                        bestRotation = rotation
                        bestScale = containScale
                    }
                }
                LayoutMode.SMART_FILL -> {
                    // Cover always fills the viewport; the smallest cover factor crops the least.
                    if (coverScale < bestScore - 1e-4f) {
                        bestScore = coverScale
                        bestRotation = rotation
                        bestScale = coverScale
                    }
                }
            }
        }

        val quarterTurn = bestRotation == 90 || bestRotation == 270
        val rotatedContentWidth = (if (quarterTurn) contentHeight else contentWidth) * bestScale
        val rotatedContentHeight = (if (quarterTurn) contentWidth else contentHeight) * bestScale
        val contentAreaPx = contentWidth * contentHeight
        val viewportAreaPx = viewportWidth * viewportHeight
        val scaledAreaPx = contentAreaPx * bestScale * bestScale

        val coverage = if (mode == LayoutMode.SMART_FILL) 1f else min(1f, scaledAreaPx / viewportAreaPx)
        val visibleContent = if (mode == LayoutMode.SMART_FILL) min(1f, viewportAreaPx / scaledAreaPx) else 1f

        // Rotate the content-centre offset, scale it, then translate it back onto the viewport centre.
        val radians = Math.toRadians(bestRotation.toDouble())
        val c = cos(radians).toFloat()
        val s = sin(radians).toFloat()
        val rotatedDeltaX = deltaX * c - deltaY * s
        val rotatedDeltaY = deltaX * s + deltaY * c
        val translationX = -bestScale * rotatedDeltaX
        val translationY = -bestScale * rotatedDeltaY

        val contentAspect = (contentWidth / contentHeight).coerceAtLeast(0.0001f)

        return LayoutPlan(
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            videoAspect = safeAspect,
            bounds = safeBounds,
            mode = mode,
            rotationDegrees = bestRotation,
            scale = bestScale,
            translationX = translationX,
            translationY = translationY,
            contentWidthPx = rotatedContentWidth,
            contentHeightPx = rotatedContentHeight,
            coverage = coverage,
            visibleContentFraction = visibleContent,
            contentAspect = contentAspect,
            rotatedContentAspect = if (quarterTurn) 1f / contentAspect else contentAspect,
            screenAspect = viewportAspect,
        )
    }

    fun normaliseRotation(degrees: Int): Int {
        val snapped = (((degrees % 360) + 360) % 360 + 45) / 90 * 90
        return snapped % 360
    }

    /** Relative aspect difference below which two frames are considered the same shape. */
    private const val ASPECT_MATCH_TOLERANCE = 0.02f

    /**
     * Maps picture [bounds] measured inside an analysed frame (aspect [analysisAspect]) into the
     * coordinate space of the frame the player actually renders (aspect [renderedAspect]).
     *
     * The two aspects normally match and the bounds are returned unchanged. When they don't — a
     * cached analysis from an older pipeline, a container whose rotation metadata is reported
     * differently by MediaMetadataRetriever and Media3, or an effects/letterboxed output — the
     * analysed frame is assumed to be shown fitted inside the rendered frame (pillarboxed when it
     * is narrower, letterboxed when it is wider). Placing the bounds inside that fitted rectangle
     * keeps the solver consistent with what is really on screen instead of zooming the wrong box.
     */
    fun mapBoundsToRenderedFrame(
        bounds: ContentBounds,
        analysisAspect: Float,
        renderedAspect: Float,
    ): ContentBounds {
        val analysed = if (analysisAspect.isFinite() && analysisAspect > 0f) analysisAspect else renderedAspect
        val rendered = if (renderedAspect.isFinite() && renderedAspect > 0f) renderedAspect else analysed
        if (!analysed.isFinite() || !rendered.isFinite() || analysed <= 0f || rendered <= 0f) return bounds
        val larger = max(analysed, rendered)
        if (abs(analysed - rendered) / larger <= ASPECT_MATCH_TOLERANCE) return bounds

        val b = bounds.sanitized()
        val rectLeft: Float
        val rectTop: Float
        val rectWidth: Float
        val rectHeight: Float
        if (analysed < rendered) {
            // Analysed frame is narrower than the rendered frame: pillarboxed inside it.
            rectWidth = analysed / rendered
            rectHeight = 1f
            rectLeft = (1f - rectWidth) / 2f
            rectTop = 0f
        } else {
            // Analysed frame is wider than the rendered frame: letterboxed inside it.
            rectWidth = 1f
            rectHeight = rendered / analysed
            rectLeft = 0f
            rectTop = (1f - rectHeight) / 2f
        }
        return ContentBounds(
            left = rectLeft + b.left * rectWidth,
            top = rectTop + b.top * rectHeight,
            right = rectLeft + b.right * rectWidth,
            bottom = rectTop + b.bottom * rectHeight,
        ).sanitized()
    }
}
