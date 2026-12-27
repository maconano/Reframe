package com.reframe.player.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutEngineTest {

    private val portraitViewport = 1080f to 2400f
    private val landscapeViewport = 2400f to 1080f

    /** 4:3 picture letterboxed inside a 9:16 frame: 1080x810 centred in 1080x1920. */
    private val fourThreeInNineSixteen = ContentBounds(
        left = 0f,
        top = 555f / 1920f,
        right = 1f,
        bottom = 1365f / 1920f,
    )

    @Test
    fun portraitViewport_rotatesFourThreeInNineSixteenBy90_andUsesSixtyPercentOfScreen() {
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = portraitViewport.first,
            viewportHeight = portraitViewport.second,
            videoAspect = 9f / 16f,
            bounds = fourThreeInNineSixteen,
            mode = LayoutMode.SMART_FIT,
        )

        assertEquals(90, plan.rotationDegrees)
        // 1080x810 picture rotated to 810x1080, scaled by 1080/810 = 1.3333.
        assertEquals(1080f, plan.contentWidthPx, 0.5f)
        assertEquals(1440f, plan.contentHeightPx, 0.5f)
        // 1080x1440 out of a 1080x2400 viewport (unrotated would only use 33.75 %).
        assertEquals(0.6f, plan.coverage, 0.001f)
        assertEquals(1f, plan.visibleContentFraction, 0.0001f)
        assertEquals(0.75f, plan.rotatedContentAspect, 0.001f)
        assertTrue(plan.contentHeightPx <= portraitViewport.second + 0.5f)
    }

    @Test
    fun landscapeViewport_keepsFourThreeInNineSixteenUnrotated_andUsesSameArea() {
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = landscapeViewport.first,
            viewportHeight = landscapeViewport.second,
            videoAspect = 9f / 16f,
            bounds = fourThreeInNineSixteen,
            mode = LayoutMode.SMART_FIT,
        )

        assertEquals(0, plan.rotationDegrees)
        assertEquals(1440f, plan.contentWidthPx, 0.5f)
        assertEquals(1080f, plan.contentHeightPx, 0.5f)
        // 1440x1080 out of a 2400x1080 viewport.
        assertEquals(0.6f, plan.coverage, 0.001f)
    }

    @Test
    fun portraitViewport_fillMode_rotatesAndCoversWholeScreenWithMinimalCrop() {
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = portraitViewport.first,
            viewportHeight = portraitViewport.second,
            videoAspect = 9f / 16f,
            bounds = fourThreeInNineSixteen,
            mode = LayoutMode.SMART_FILL,
        )

        assertEquals(90, plan.rotationDegrees)
        assertEquals(1f, plan.coverage, 0.0001f)
        assertTrue(plan.contentWidthPx >= portraitViewport.first - 0.5f)
        assertTrue(plan.contentHeightPx >= portraitViewport.second - 0.5f)
        // Cover scale = 2400/1080 = 2.2222 → 1800x2400 picture, so 1080/1800 = 60 % stays visible.
        // (Leaving it unrotated would only keep ~33.75 % of the picture.)
        assertEquals(1800f, plan.contentWidthPx, 0.5f)
        assertEquals(2400f, plan.contentHeightPx, 0.5f)
        assertEquals(0.6f, plan.visibleContentFraction, 0.002f)
    }

    @Test
    fun landscapeViewport_fillMode_keepsUnrotated_andCropsLess() {
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = landscapeViewport.first,
            viewportHeight = landscapeViewport.second,
            videoAspect = 9f / 16f,
            bounds = fourThreeInNineSixteen,
            mode = LayoutMode.SMART_FILL,
        )

        assertEquals(0, plan.rotationDegrees)
        assertEquals(1f, plan.coverage, 0.0001f)
        // Cover scale = 2400/1080 = 2.2222 → 2400x1800 picture, so 1080/1800 = 60 % stays visible.
        assertEquals(0.6f, plan.visibleContentFraction, 0.002f)
    }

    @Test
    fun originalMode_ignoresBarsAndRotationUnlessRequested() {
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = portraitViewport.first,
            viewportHeight = portraitViewport.second,
            videoAspect = 9f / 16f,
            bounds = fourThreeInNineSixteen,
            mode = LayoutMode.ORIGINAL,
        )

        assertEquals(0, plan.rotationDegrees)
        assertEquals(ContentBounds.FULL, plan.bounds)
        // Untouched 9:16 video inside a 20:9 viewport: 1080x1920 out of 1080x2400.
        assertEquals(0.8f, plan.coverage, 0.002f)

        val rotated = AdaptiveLayoutEngine.plan(
            viewportWidth = portraitViewport.first,
            viewportHeight = portraitViewport.second,
            videoAspect = 9f / 16f,
            bounds = fourThreeInNineSixteen,
            mode = LayoutMode.ORIGINAL,
            rotationOverride = 90,
        )
        assertEquals(90, rotated.rotationDegrees)
        // Rotated untouched frame becomes 1920x1080, scaled to 1080x607.5 in the portrait viewport.
        assertEquals(607.5f / 2400f, rotated.coverage, 0.002f)
        assertFalse(rotated.isIdentity)
    }

    @Test
    fun portraitViewport_rotatesFullFrame16By9VideoBy90() {
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            videoAspect = 16f / 9f,
            bounds = ContentBounds.FULL,
            mode = LayoutMode.SMART_FIT,
        )
        assertEquals(90, plan.rotationDegrees)
        assertEquals(1080f, plan.contentWidthPx, 0.5f)
        assertEquals(1920f, plan.contentHeightPx, 0.5f)
        assertEquals(0f, plan.translationX, 0.01f)
        assertEquals(0f, plan.translationY, 0.01f)
    }

    @Test
    fun fullFrameVideoMatchingViewport_needsNoTransform() {
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = 1080f,
            viewportHeight = 1920f,
            videoAspect = 9f / 16f,
            bounds = ContentBounds.FULL,
            mode = LayoutMode.SMART_FIT,
        )

        assertEquals(0, plan.rotationDegrees)
        assertEquals(1f, plan.scale, 0.0001f)
        assertEquals(1f, plan.coverage, 0.0001f)
        assertTrue(plan.isIdentity)
        assertEquals(0f, plan.translationX, 0.01f)
        assertEquals(0f, plan.translationY, 0.01f)
    }

    @Test
    fun squareViewport_withSixteenNineContentInSquareFrame_isFullyCoveredWithoutRotation() {
        // A 1:1 frame containing a 16:9 picture (1080x607.5) with top/bottom bars.
        val letterboxed = ContentBounds(
            0f,
            (1080f - 607.5f) / 2f / 1080f,
            1f,
            1f - (1080f - 607.5f) / 2f / 1080f,
        )
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = 1920f,
            viewportHeight = 1080f,
            videoAspect = 1f,
            bounds = letterboxed,
            mode = LayoutMode.SMART_FIT,
        )
        assertEquals(0, plan.rotationDegrees)
        assertEquals(1f, plan.coverage, 0.002f)
        assertEquals(16f / 9f, plan.contentAspect, 0.01f)
    }

    @Test
    fun offCentrePicture_isTranslatedBackToTheViewportCentre() {
        // Square video in a square viewport; the real picture sits in the top-left quadrant.
        val bounds = ContentBounds(left = 0f, top = 0f, right = 0.5f, bottom = 0.5f)
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = 1000f,
            viewportHeight = 1000f,
            videoAspect = 1f,
            bounds = bounds,
            mode = LayoutMode.SMART_FIT,
        )
        assertEquals(0, plan.rotationDegrees)
        assertEquals(2f, plan.scale, 0.0001f)
        assertEquals(1f, plan.coverage, 0.001f)
        // Content centre in player-view space is (250, 250), delta = (-250, -250).
        // Translation must be -scale * delta = (+500, +500).
        assertEquals(500f, plan.translationX, 0.01f)
        assertEquals(500f, plan.translationY, 0.01f)
    }

    @Test
    fun offCentrePicture_rotated90_stillLandsInTheViewportCentre() {
        val viewportW = 1080f
        val viewportH = 1920f
        val bounds = ContentBounds(left = 0f, top = 0f, right = 1f, bottom = 0.5f)
        val videoAspect = 9f / 16f
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = viewportW,
            viewportHeight = viewportH,
            videoAspect = videoAspect,
            bounds = bounds,
            mode = LayoutMode.SMART_FIT,
        )
        assertEquals(90, plan.rotationDegrees)

        // Reconstruct where the content centre ends up after applying the plan.
        val videoW = viewportW
        val videoH = viewportW / videoAspect
        val videoLeft = 0f
        val videoTop = (viewportH - videoH) / 2f
        val cx = videoLeft + bounds.centerX * videoW
        val cy = videoTop + bounds.centerY * videoH
        val dx = cx - viewportW / 2f
        val dy = cy - viewportH / 2f
        val rad = Math.toRadians(plan.rotationDegrees.toDouble())
        val finalX = viewportW / 2f + plan.scale * (dx * Math.cos(rad) - dy * Math.sin(rad)) + plan.translationX
        val finalY = viewportH / 2f + plan.scale * (dx * Math.sin(rad) + dy * Math.cos(rad)) + plan.translationY
        assertEquals(viewportW / 2f, finalX.toFloat(), 0.5f)
        assertEquals(viewportH / 2f, finalY.toFloat(), 0.5f)
    }

    @Test
    fun rotationOverride_forcesRequestedOrientation() {
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            videoAspect = 9f / 16f,
            bounds = fourThreeInNineSixteen,
            mode = LayoutMode.SMART_FIT,
            rotationOverride = 0,
        )
        assertEquals(0, plan.rotationDegrees)
        assertEquals(0.3375f, plan.coverage, 0.001f)

        assertEquals(180, AdaptiveLayoutEngine.normaliseRotation(-180))
        assertEquals(270, AdaptiveLayoutEngine.normaliseRotation(300))
        assertEquals(0, AdaptiveLayoutEngine.normaliseRotation(359))
    }

    @Test
    fun fitPlan_neverExceedsViewport_whileFillPlan_alwaysCoversIt() {
        val viewports = listOf(1080f to 2400f, 2400f to 1080f, 800f to 1280f, 1280f to 800f, 1000f to 1000f)
        val aspects = listOf(9f / 16f, 16f / 9f, 4f / 3f, 3f / 4f, 1f, 21f / 9f)
        val boundsList = listOf(
            ContentBounds.FULL,
            fourThreeInNineSixteen,
            ContentBounds(0.125f, 0f, 0.875f, 1f),
            ContentBounds(0.1f, 0.2f, 0.9f, 0.8f),
        )
        for ((w, h) in viewports) {
            for (aspect in aspects) {
                for (bounds in boundsList) {
                    val fit = AdaptiveLayoutEngine.plan(w, h, aspect, bounds, LayoutMode.SMART_FIT)
                    assertTrue("fit width overflow", fit.contentWidthPx <= w + 0.5f)
                    assertTrue("fit height overflow", fit.contentHeightPx <= h + 0.5f)
                    assertTrue("coverage out of range", fit.coverage in 0f..1.0001f)
                    assertEquals(1f, fit.visibleContentFraction, 0.0001f)
                    assertEquals(
                        fit.contentWidthPx * fit.contentHeightPx / (w * h),
                        fit.coverage,
                        0.002f,
                    )

                    val fill = AdaptiveLayoutEngine.plan(w, h, aspect, bounds, LayoutMode.SMART_FILL)
                    assertTrue("fill width underflow", fill.contentWidthPx >= w - 0.5f)
                    assertTrue("fill height underflow", fill.contentHeightPx >= h - 0.5f)
                    assertEquals(1f, fill.coverage, 0.0001f)
                    assertTrue(fill.visibleContentFraction in 0.01f..1.0001f)
                }
            }
        }
    }

    @Test
    fun staleNarrowAnalysisFrame_mappedIntoWideRenderedFrame_restoresPortraitPicture() {
        // Regression: a cached analysis said "9:16, full frame" while the player rendered a 16:9
        // frame with the 9:16 picture pillarboxed inside it. The solver saw a portrait full frame
        // and applied an identity plan, leaving the picture tiny in a 16:9 box.
        val mapped = AdaptiveLayoutEngine.mapBoundsToRenderedFrame(
            bounds = ContentBounds.FULL,
            analysisAspect = 9f / 16f,
            renderedAspect = 16f / 9f,
        )
        assertEquals(0.3418f, mapped.left, 0.002f)
        assertEquals(0.6582f, mapped.right, 0.002f)
        assertEquals(0f, mapped.top, 0.0001f)
        assertEquals(1f, mapped.bottom, 0.0001f)

        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = 1080f,
            viewportHeight = 2340f,
            videoAspect = 16f / 9f,
            bounds = mapped,
            mode = LayoutMode.SMART_FIT,
        )
        // Picture stays upright and is scaled up to fill the 9:16 portrait screen.
        assertEquals(0, plan.rotationDegrees)
        assertEquals(1080f, plan.contentWidthPx, 1f)
        assertEquals(1920f, plan.contentHeightPx, 1f)
        assertEquals(0.5625f, plan.contentAspect, 0.002f)
        assertEquals(0f, plan.translationX, 0.5f)
        assertEquals(0f, plan.translationY, 0.5f)
    }

    @Test
    fun matchingFrameAspects_leaveBoundsUntouched() {
        val bounds = ContentBounds(0.12f, 0.05f, 0.88f, 0.95f)
        assertEquals(bounds, AdaptiveLayoutEngine.mapBoundsToRenderedFrame(bounds, 16f / 9f, 16f / 9f))
        // Within the 2 % tolerance the bounds are not shifted.
        assertEquals(bounds, AdaptiveLayoutEngine.mapBoundsToRenderedFrame(bounds, 1.78f, 16f / 9f))
    }

    @Test
    fun wideAnalysisFrameInNarrowRenderedFrame_isLetterboxedInside() {
        val mapped = AdaptiveLayoutEngine.mapBoundsToRenderedFrame(
            bounds = ContentBounds.FULL,
            analysisAspect = 16f / 9f,
            renderedAspect = 9f / 16f,
        )
        assertEquals(0f, mapped.left, 0.0001f)
        assertEquals(1f, mapped.right, 0.0001f)
        assertEquals(0.3418f, mapped.top, 0.002f)
        assertEquals(0.6582f, mapped.bottom, 0.002f)
    }

    @Test
    fun mappedBounds_keepDetectedPictureInsideFittedFrame() {
        // Analysis of a 16:9 frame that holds a 4:3 picture: bounds are relative to the analysed
        // frame, so they must be placed inside the fitted rectangle of the rendered frame.
        val mapped = AdaptiveLayoutEngine.mapBoundsToRenderedFrame(
            bounds = ContentBounds(0.1f, 0f, 0.9f, 1f),
            analysisAspect = 9f / 16f,
            renderedAspect = 16f / 9f,
        )
        val rectLeft = 0.3418f
        val rectWidth = 9f / 16f / (16f / 9f)
        assertEquals(rectLeft + 0.1f * rectWidth, mapped.left, 0.002f)
        assertEquals(rectLeft + 0.9f * rectWidth, mapped.right, 0.002f)
        assertEquals(0f, mapped.top, 0.0001f)
        assertEquals(1f, mapped.bottom, 0.0001f)
    }
}
