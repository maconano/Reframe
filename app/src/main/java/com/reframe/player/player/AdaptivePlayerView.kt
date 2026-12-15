package com.reframe.player.player

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.reframe.player.R
import com.reframe.player.domain.AdaptiveLayoutEngine
import com.reframe.player.domain.ContentBounds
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
        if (newInputs == inputs) return
        inputs = newInputs
        recomputeAndApply(animate = hasAppliedPlan)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            recomputeAndApply(animate = hasAppliedPlan && oldw > 0 && oldh > 0)
        }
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

        if (animate) {
            playerView.animate()
                .rotation(plan.rotationDegrees.toFloat())
                .scaleX(plan.scale)
                .scaleY(plan.scale)
                .translationX(plan.translationX)
                .translationY(plan.translationY)
                .setDuration(TRANSFORM_DURATION_MS)
                .setInterpolator(transformInterpolator)
                .start()
        } else {
            playerView.animate().cancel()
            playerView.rotation = plan.rotationDegrees.toFloat()
            playerView.scaleX = plan.scale
            playerView.scaleY = plan.scale
            playerView.translationX = plan.translationX
            playerView.translationY = plan.translationY
        }
    }

    fun release() {
        playerView.animate().cancel()
        playerView.player = null
    }

    companion object {
        private const val TRANSFORM_DURATION_MS = 420L
    }
}
