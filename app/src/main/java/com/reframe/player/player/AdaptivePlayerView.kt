package com.reframe.player.player

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.SystemClock
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.reframe.player.R
import com.reframe.player.data.model.LocalModelResult
import com.reframe.player.data.model.TrackPoint
import com.reframe.player.domain.AdaptiveLayoutEngine
import com.reframe.player.domain.ContentBounds
import com.reframe.player.domain.FollowCam
import com.reframe.player.domain.FollowTransform
import com.reframe.player.domain.LayoutMode
import com.reframe.player.domain.LayoutPlan

/**
 * Hosts a TextureView-backed [PlayerView] and applies the transform produced by
 * [AdaptiveLayoutEngine]: rotation, uniform scale and translation around the viewport centre.
 *
 * PlayerView first fits the untouched video inside this view (RESIZE_MODE_FIT). The solver then
 * tells us how to rotate/scale/translate that whole surface so that the detected picture rectangle
 * lands centred and as large as possible. TextureView is used instead of SurfaceView because it
 * supports arbitrary transforms and clipping reliably. The parent clips the scaled child to the
 * viewport, which removes both baked-in bars and any fill-mode overflow.
 *
 * On top of the layout plan, the on-device **person follow** feature ([setFollow]) applies a
 * per-frame follow-cam transform (Samsung *My FanCam*-style reframing: the virtual camera keeps the
 * tracked subject centred, zooms in so the subject fills a comfortable part of the screen and pans
 * smoothly with the subject), interpolated from the model's keyframes at the live playback
 * position. Quality enhancement / super-resolution is applied earlier in ExoPlayer's GL pipeline
 * (see [SuperResolutionEffect]).
 */
class AdaptivePlayerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private data class LayoutInputs(
        val videoAspect: Float,
        val bounds: ContentBounds,
        val mode: LayoutMode,
        val rotationOverride: Int?,
    )

    private val playerView: PlayerView
    private val transformInterpolator = PathInterpolator(0.2f, 0.0f, 0.0f, 1.0f)

    /** Notified whenever a new plan has been applied (used to drive the Smart layout sheet). */
    var onPlanChanged: ((LayoutPlan) -> Unit)? = null

    private var inputs: LayoutInputs? = null
    private var hasAppliedPlan = false
    private var currentPlan: LayoutPlan? = null
    private var playerRef: Player? = null

    // Person-follow state
    private var followActive = false
    private var followPoints: List<TrackPoint> = emptyList()
    private var followLoopRunning = false
    private var followScale = 1f
    private var followTx = 0f
    private var followTy = 0f
    private var followLastFrameMs = 0L

    // User pinch-to-zoom, layered on top of the layout plan / follow-cam transform.
    private var userZoom = 1f
    private var userOffsetX = 0f
    private var userOffsetY = 0f

    private val followFrame = object : Runnable {
        override fun run() {
            if (!followLoopRunning) return
            stepFollow()
            if (followLoopRunning) postOnAnimation(this)
        }
    }

    init {
        clipChildren = true
        setBackgroundColor(Color.BLACK)
        // PlayerView's surface type is configured through XML (texture_view) so the video surface
        // can be freely rotated, scaled and clipped by the adaptive transform.
        LayoutInflater.from(context).inflate(R.layout.view_adaptive_player, this, true)
        playerView = findViewById(R.id.player_view)
        playerView.keepScreenOn = true
    }

    fun setPlayer(player: Player?) {
        playerRef = player
        if (playerView.player === player) return
        playerView.player = player
    }

    fun setLayout(
        videoAspect: Float,
        bounds: ContentBounds,
        mode: LayoutMode,
        rotationOverride: Int?,
    ) {
        val newInputs = LayoutInputs(videoAspect, bounds, mode, rotationOverride)
        if (newInputs == inputs) {
            // The Compose side resets its plan on video switches; re-emit the live plan when the
            // geometry is unchanged so the sheet/subtitle never stays on "Measuring this screen".
            currentPlan?.takeIf { hasAppliedPlan }?.let { plan ->
                post { onPlanChanged?.invoke(plan) }
            }
            return
        }
        inputs = newInputs
        recomputeAndApply(animate = hasAppliedPlan)
    }

    /**
     * Sets the user's pinch-to-zoom transform (see [com.reframe.player.domain.PinchZoom]). It is
     * composed on top of the layout plan and the follow-cam transform and persists across
     * recompositions until reset to `zoom = 1f`.
     */
    fun setUserZoom(zoom: Float, offsetX: Float, offsetY: Float) {
        val z = zoom.coerceAtLeast(1f)
        if (z == userZoom && offsetX == userOffsetX && offsetY == userOffsetY) return
        userZoom = z
        userOffsetX = offsetX
        userOffsetY = offsetY
        // While follow-cam is running its animation loop applies the new zoom on the next frame.
        if (followActive) return
        currentPlan?.let { applyTransform(it, animate = false) }
    }

    // ---------------------------------------------------------------------------------------------
    // Person follow (fan-cam)
    // ---------------------------------------------------------------------------------------------

    /**
     * Enables/disables the follow-cam for the current video using the tracked keyframes in
     * [points]. Safe to call on every recomposition.
     */
    fun setFollow(active: Boolean, points: List<TrackPoint>) {
        val usable = active && points.isNotEmpty()
        followPoints = points
        if (usable == followActive) {
            // Keep the loop alive if it was stopped while follow is still supposed to be active.
            if (usable && !followLoopRunning) startFollowLoop()
            return
        }
        followActive = usable
        if (usable) {
            startFollowLoop()
        } else {
            stopFollowLoop()
            currentPlan?.let { applyTransform(it, animate = true) }
        }
    }

    private fun startFollowLoop() {
        if (followLoopRunning) return
        val plan = currentPlan
        if (plan != null && width > 0 && height > 0) {
            followScale = plan.scale
            followTx = plan.translationX
            followTy = plan.translationY
        }
        followLastFrameMs = 0L
        followLoopRunning = true
        removeCallbacks(followFrame)
        postOnAnimation(followFrame)
    }

    private fun stopFollowLoop() {
        followLoopRunning = false
        removeCallbacks(followFrame)
    }

    private fun stepFollow() {
        val plan = currentPlan ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val position = runCatching { playerRef?.currentPosition }.getOrNull()?.takeIf { it >= 0L } ?: 0L
        val point = if (followActive) LocalModelResult.interpolate(followPoints, position) else null
        val target = FollowCam.target(
            viewportWidth = w,
            viewportHeight = h,
            videoAspect = plan.videoAspect,
            planScale = plan.scale,
            planRotationDegrees = plan.rotationDegrees,
            point = point,
            baseTx = plan.translationX,
            baseTy = plan.translationY,
        )

        val now = SystemClock.elapsedRealtime()
        val dt = if (followLastFrameMs == 0L) 16f else (now - followLastFrameMs).toFloat()
        followLastFrameMs = now
        val smoothed = FollowCam.smooth(
            FollowTransform(followScale, followTx, followTy),
            target,
            dt,
        )
        followScale = smoothed.scale
        followTx = smoothed.tx
        followTy = smoothed.ty

        playerView.animate().cancel()
        playerView.pivotX = w / 2f
        playerView.pivotY = h / 2f
        playerView.rotation = plan.rotationDegrees.toFloat()
        playerView.scaleX = followScale * userZoom
        playerView.scaleY = followScale * userZoom
        playerView.translationX = followTx * userZoom + userOffsetX
        playerView.translationY = followTy * userZoom + userOffsetY
    }

    // ---------------------------------------------------------------------------------------------
    // Layout plan
    // ---------------------------------------------------------------------------------------------

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            // Viewport changes (foldable inner/outer screen switch, rotation, multi-window resize)
            // need a fresh plan for the new dimensions. Snap straight to it instead of animating
            // from the old viewport's transform, which would leave the video at the wrong size
            // and position for the whole animation.
            recomputeAndApply(animate = false)
        }
    }

    /**
     * Re-applies the layout for the current viewport. Called when the display configuration changes
     * (e.g. a foldable unfolding) even if the pixel size happens to stay the same.
     */
    fun refreshViewport() {
        if (width <= 0 || height <= 0) return
        recomputeAndApply(animate = false)
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        // The new size may not be laid out yet; recompute again after the layout pass.
        post { if (width > 0 && height > 0) recomputeAndApply(animate = false) }
    }

    private fun recomputeAndApply(animate: Boolean) {
        val input = inputs ?: return
        if (width <= 0 || height <= 0) return
        val plan = AdaptiveLayoutEngine.plan(
            viewportWidth = width.toFloat(),
            viewportHeight = height.toFloat(),
            videoAspect = input.videoAspect,
            bounds = input.bounds,
            mode = input.mode,
            rotationOverride = input.rotationOverride,
        )
        currentPlan = plan
        if (followActive) {
            // Snap the follow-cam to the new base plan (a viewport change must not keep offsets
            // computed for the old screen) and let the loop ease from there.
            followScale = plan.scale
            followTx = plan.translationX
            followTy = plan.translationY
            hasAppliedPlan = true
            post { onPlanChanged?.invoke(plan) }
            return
        }
        applyTransform(plan, animate && hasAppliedPlan)
        hasAppliedPlan = true
        // Post so Compose state is never written from inside a layout pass.
        post { onPlanChanged?.invoke(plan) }
    }

    private fun applyTransform(plan: LayoutPlan, animate: Boolean) {
        val pivotX = width / 2f
        val pivotY = height / 2f
        playerView.pivotX = pivotX
        playerView.pivotY = pivotY
        val scale = plan.scale * userZoom
        val tx = plan.translationX * userZoom + userOffsetX
        val ty = plan.translationY * userZoom + userOffsetY

        if (animate) {
            playerView.animate()
                .rotation(plan.rotationDegrees.toFloat())
                .scaleX(scale)
                .scaleY(scale)
                .translationX(tx)
                .translationY(ty)
                .setDuration(TRANSFORM_DURATION_MS)
                .setInterpolator(transformInterpolator)
                .start()
        } else {
            playerView.animate().cancel()
            playerView.rotation = plan.rotationDegrees.toFloat()
            playerView.scaleX = scale
            playerView.scaleY = scale
            playerView.translationX = tx
            playerView.translationY = ty
        }
    }

    fun release() {
        stopFollowLoop()
        playerView.animate().cancel()
        playerView.player = null
        playerRef = null
    }

    companion object {
        private const val TRANSFORM_DURATION_MS = 420L
    }
}