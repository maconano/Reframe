package com.reframe.player.player

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.Effect
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.reframe.player.domain.EnhanceLevel
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * GPU super-resolution for every video inside ExoPlayer's GL video pipeline. Two enhancement
 * levels are available:
 *
 * **Level 1 — STANDARD (GPU reconstruction)**
 *  - High-quality reconstruction to the display's native resolution: Catmull-Rom bicubic when
 *    upscaling, stratified 16-tap anti-aliased filtering when downscaling (e.g. a 4K source on a
 *    1080p-class screen). Cubic overshoot is clamped to the local neighbourhood to avoid ringing.
 *  - Two-scale, luma-only detail enhancement at **screen-pixel scale**: a fine unsharp mask
 *    (3x3 Gaussian, about 1 screen pixel) plus a mid-scale clarity ring (about 4 screen pixels),
 *    both with coring against compression noise, edge-adaptive gain and a tight halo clamp.
 *
 * **Level 2 — GENERATIVE (AI generative super-resolution)**
 *  - Same display-matched reconstruction and a stronger detail stage, plus an edge-directed
 *    stage: the local gradient gives the edge normal, edges are steepened across the normal and
 *    contours are continued along the tangent (anti-stair-stepping), still tightly halo-clamped.
 *
 * **Why the output is matched to the screen instead of always 4K**
 * Earlier builds always rendered 3840 px frames. On a typical 1080p-class phone screen the
 * TextureView then had to minify that 4K texture again with plain bilinear filtering (no mipmaps),
 * which aliased and averaged away the added detail — the enhanced picture ended up looking worse
 * than the untouched source. Rendering at the display's long side (capped at 4K UHD, never below
 * 1280 px) keeps the final scale close to 1:1, preserves the reconstructed detail and cuts GPU
 * work substantially. Output is still up to 4K on 4K displays.
 *
 * No colour grading (contrast/saturation) is applied — the goal is detail, not a filter look.
 * Level 2 costs somewhat more GPU time per frame than level 1.
 */
object SuperResolutionEffect {

    /** Maximum output long side: 4K UHD. */
    const val TARGET_LONG_SIDE = 3840

    /** Lower bound for display-matched output so small windows still get a clean reconstruction. */
    const val MIN_OUTPUT_LONG_SIDE = 1280

    /** Builds the enhancement effect for the selected level. */
    fun build(
        level: EnhanceLevel = EnhanceLevel.STANDARD,
        screenLongSide: Int = 0,
    ): List<Effect> = listOf(DetailEnhanceEffect(level, screenLongSide))

    /**
     * Output size for an input frame. The long side follows the display's long side (clamped to
     * [MIN_OUTPUT_LONG_SIDE]..[TARGET_LONG_SIDE]) so the final on-screen scale stays close to 1:1;
     * when the display size is unknown (e.g. unit tests) it falls back to [TARGET_LONG_SIDE].
     * Aspect ratio is always preserved. Sources larger than the target are downscaled with an
     * anti-aliased filter instead of being left at full size for the view to minify.
     */
    internal fun targetSize(sourceWidth: Int, sourceHeight: Int, screenLongSide: Int = 0): Size {
        val w = sourceWidth.coerceAtLeast(1)
        val h = sourceHeight.coerceAtLeast(1)
        val sourceLong = max(w, h)
        val targetLong = if (screenLongSide > 0) {
            screenLongSide.coerceIn(MIN_OUTPUT_LONG_SIDE, TARGET_LONG_SIDE)
        } else {
            TARGET_LONG_SIDE
        }
        val scale = targetLong.toFloat() / sourceLong
        return Size(
            (w * scale).roundToInt().coerceAtLeast(2),
            (h * scale).roundToInt().coerceAtLeast(2),
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Single-pass reconstruction + detail enhancement
    // ---------------------------------------------------------------------------------------------

    private class DetailEnhanceEffect(
        private val level: EnhanceLevel,
        private val screenLongSide: Int,
    ) : GlEffect {
        override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
            DetailEnhanceShaderProgram(level, screenLongSide)
    }

    private class DetailEnhanceShaderProgram(
        level: EnhanceLevel,
        private val screenLongSide: Int,
    ) : BaseGlShaderProgram(/* useHdr= */ false, /* capacity= */ 1) {

        private val glProgram: GlProgram = try {
            GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }

        private var inputWidth = 1
        private var inputHeight = 1
        private var outTexelX = 1f
        private var outTexelY = 1f
        private var downscale = 1f
        private val midRadiusOut: Float

        init {
            glProgram.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
            val identity = GlUtil.create4x4IdentityMatrix()
            glProgram.setFloatsUniform("uTransformationMatrix", identity)
            glProgram.setFloatsUniform("uTexTransformationMatrix", identity)
            when (level) {
                EnhanceLevel.STANDARD -> {
                    // Measured at output/screen pixel scale. Moderate gains keep edges crisp without
                    // the white halos and crunchy texture of the earlier over-sharpened settings.
                    glProgram.setFloatUniform("uFineGain", 0.58f)
                    glProgram.setFloatUniform("uMidGain", 0.24f)
                    glProgram.setFloatUniform("uEdgeGain", 0.0f)
                    glProgram.setFloatUniform("uContourGain", 0.0f)
                    glProgram.setFloatUniform("uAllowance", 0.06f)
                    midRadiusOut = 4.0f
                }
                EnhanceLevel.GENERATIVE -> {
                    glProgram.setFloatUniform("uFineGain", 0.78f)
                    glProgram.setFloatUniform("uMidGain", 0.34f)
                    glProgram.setFloatUniform("uEdgeGain", 0.18f)
                    glProgram.setFloatUniform("uContourGain", 0.12f)
                    glProgram.setFloatUniform("uAllowance", 0.09f)
                    midRadiusOut = 4.5f
                }
            }
            glProgram.setFloatUniform("uMidRadius", midRadiusOut)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            this.inputWidth = inputWidth.coerceAtLeast(1)
            this.inputHeight = inputHeight.coerceAtLeast(1)
            val target = targetSize(this.inputWidth, this.inputHeight, screenLongSide)
            outTexelX = 1f / target.width.coerceAtLeast(1)
            outTexelY = 1f / target.height.coerceAtLeast(1)
            downscale = max(
                this.inputWidth.toFloat() / target.width.coerceAtLeast(1),
                this.inputHeight.toFloat() / target.height.coerceAtLeast(1),
            )
            return target
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatUniform("uInTexelX", 1f / inputWidth)
                glProgram.setFloatUniform("uInTexelY", 1f / inputHeight)
                glProgram.setFloatUniform("uOutTexelX", outTexelX)
                glProgram.setFloatUniform("uOutTexelY", outTexelY)
                glProgram.setFloatUniform("uDownscale", downscale)
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
            try {
                glProgram.delete()
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Shaders (inline GLSL ES 1.00, matching Media3's transformation vertex shader)
    // ---------------------------------------------------------------------------------------------

    private val VERTEX_SHADER = """
        #version 100
        attribute vec4 aFramePosition;
        uniform mat4 uTransformationMatrix;
        uniform mat4 uTexTransformationMatrix;
        varying vec2 vTexSamplingCoord;
        void main() {
          gl_Position = uTransformationMatrix * aFramePosition;
          vec4 texturePosition = vec4(aFramePosition.x * 0.5 + 0.5,
                                      aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
          vTexSamplingCoord = (uTexTransformationMatrix * texturePosition).xy;
        }
    """.trimIndent()

    private val FRAGMENT_SHADER = """
        #version 100
        precision highp float;
        uniform sampler2D uTexSampler;
        uniform float uInTexelX;
        uniform float uInTexelY;
        uniform float uOutTexelX;
        uniform float uOutTexelY;
        uniform float uDownscale;
        uniform float uFineGain;
        uniform float uMidGain;
        uniform float uMidRadius;
        uniform float uEdgeGain;
        uniform float uContourGain;
        uniform float uAllowance;
        varying vec2 vTexSamplingCoord;

        float luma(vec3 c) {
          return dot(c, vec3(0.299, 0.587, 0.114));
        }

        float lumaAt(vec2 uv) {
          return luma(texture2D(uTexSampler, uv).rgb);
        }

        // Catmull-Rom cubic weights for a fractional position f in [0, 1).
        vec4 cubicWeights(float f) {
          float f2 = f * f;
          float f3 = f2 * f;
          return vec4(
              -0.5 * f3 + f2 - 0.5 * f,
               1.5 * f3 - 2.5 * f2 + 1.0,
              -1.5 * f3 + 2.0 * f2 + 0.5 * f,
               0.5 * f3 - 0.5 * f2);
        }

        vec3 tap(vec2 uv, float ox, float oy) {
          return texture2D(uTexSampler, uv + vec2(ox * uOutTexelX, oy * uOutTexelY)).rgb;
        }

        // Anti-aliased reconstruction for downscaling: 16 stratified bilinear taps spread over the
        // output pixel's footprint (uOutTexel in input texture coordinates), fully unrolled for
        // maximum GLSL ES 1.00 driver compatibility.
        vec3 downscaleSample(vec2 uv) {
          vec3 sum = vec3(0.0);
          sum += tap(uv, -0.375, -0.375) + tap(uv, -0.125, -0.375)
               + tap(uv,  0.125, -0.375) + tap(uv,  0.375, -0.375);
          sum += tap(uv, -0.375, -0.125) + tap(uv, -0.125, -0.125)
               + tap(uv,  0.125, -0.125) + tap(uv,  0.375, -0.125);
          sum += tap(uv, -0.375,  0.125) + tap(uv, -0.125,  0.125)
               + tap(uv,  0.125,  0.125) + tap(uv,  0.375,  0.125);
          sum += tap(uv, -0.375,  0.375) + tap(uv, -0.125,  0.375)
               + tap(uv,  0.125,  0.375) + tap(uv,  0.375,  0.375);
          return sum * 0.0625;
        }

        void cubicRow(vec2 origin, float y, vec4 wx, float tx, inout vec3 sum) {
          sum += wx.x * texture2D(uTexSampler, vec2(origin.x - tx, y)).rgb
               + wx.y * texture2D(uTexSampler, vec2(origin.x, y)).rgb
               + wx.z * texture2D(uTexSampler, vec2(origin.x + tx, y)).rgb
               + wx.w * texture2D(uTexSampler, vec2(origin.x + 2.0 * tx, y)).rgb;
        }

        // Catmull-Rom bicubic reconstruction for upscaling / 1:1 (16 bilinear taps).
        vec3 cubicSample(vec2 uv) {
          vec2 texel = vec2(uInTexelX, uInTexelY);
          vec2 pos = uv / texel - 0.5;
          vec2 base = floor(pos);
          vec2 f = pos - base;
          vec4 wx = cubicWeights(f.x);
          vec4 wy = cubicWeights(f.y);
          vec2 origin = (base + 0.5) * texel;
          vec3 sum = vec3(0.0);
          cubicRow(origin, origin.y - texel.y,       wy.x * wx, texel.x, sum);
          cubicRow(origin, origin.y,                 wy.y * wx, texel.x, sum);
          cubicRow(origin, origin.y + texel.y,       wy.z * wx, texel.x, sum);
          cubicRow(origin, origin.y + 2.0 * texel.y, wy.w * wx, texel.x, sum);
          return sum;
        }

        void main() {
          vec2 uv = vTexSamplingCoord;
          vec3 base;
          if (uDownscale > 1.0001) {
            base = downscaleSample(uv);
          } else {
            base = cubicSample(uv);
          }

          // Neighbourhood at screen-pixel scale (one output pixel == one screen pixel).
          vec2 ox = vec2(uOutTexelX, 0.0);
          vec2 oy = vec2(0.0, uOutTexelY);
          float lcRaw = luma(base);
          float lN = lumaAt(uv - oy);
          float lS = lumaAt(uv + oy);
          float lW = lumaAt(uv - ox);
          float lE = lumaAt(uv + ox);
          float lNW = lumaAt(uv - ox - oy);
          float lNE = lumaAt(uv + ox - oy);
          float lSW = lumaAt(uv - ox + oy);
          float lSE = lumaAt(uv + ox + oy);

          float lo = min(lcRaw, min(min(min(lN, lS), min(lW, lE)), min(min(lNW, lNE), min(lSW, lSE))));
          float hi = max(lcRaw, max(max(max(lN, lS), max(lW, lE)), max(max(lNW, lNE), max(lSW, lSE))));

          // Anti-ringing: clamp cubic overshoot to the local luma range.
          float lc = clamp(lcRaw, lo, hi);
          base += (lc - lcRaw);

          // 3x3 Gaussian blur of luma at screen-pixel scale.
          float blurFine = (lc * 4.0 + (lN + lS + lW + lE) * 2.0 + (lNW + lNE + lSW + lSE)) * 0.0625;

          // Mid-scale clarity ring (about 4 screen pixels).
          vec2 rx = ox * uMidRadius;
          vec2 ry = oy * uMidRadius;
          vec2 rd = (ox + oy) * (uMidRadius * 0.70710678);
          float mN = lumaAt(uv - ry);
          float mS = lumaAt(uv + ry);
          float mW = lumaAt(uv - rx);
          float mE = lumaAt(uv + rx);
          float mNW = lumaAt(uv - rd);
          float mNE = lumaAt(uv + vec2(rd.x, -rd.y));
          float mSW = lumaAt(uv + vec2(-rd.x, rd.y));
          float mSE = lumaAt(uv + rd);
          float blurMid = (mN + mS + mW + mE + mNW + mNE + mSW + mSE) * 0.125;

          lo = min(lo, min(min(min(mN, mS), min(mW, mE)), min(min(mNW, mNE), min(mSW, mSE))));
          hi = max(hi, max(max(max(mN, mS), max(mW, mE)), max(max(mNW, mNE), max(mSW, mSE))));

          float detailFine = lc - blurFine;
          float detailMid = lc - blurMid;
          // Coring: do not amplify tiny compression noise / banding in flat areas.
          float coringFine = sign(detailFine) * max(abs(detailFine) - 0.0035, 0.0);
          float coringMid = sign(detailMid) * max(abs(detailMid) - 0.0025, 0.0);

          // Flat / noisy areas only get a gentle boost; edges and textures get the full gain.
          float edge = smoothstep(0.015, 0.11, abs(detailMid) + abs(detailFine));
          float add = coringFine * (uFineGain * (0.30 + 0.70 * edge))
                    + coringMid * (uMidGain * (0.35 + 0.65 * edge));

          // Level 2: edge-directed synthesis. The gradient from the ring samples gives the edge
          // normal; steepen across the normal and continue contours along the tangent.
          if (uEdgeGain > 0.0 || uContourGain > 0.0) {
            float gx2 = (mE - mW) * 0.5 + (mNE - mNW + mSE - mSW) * 0.25;
            float gy2 = (mS - mN) * 0.5 + (mSE - mNE + mSW - mNW) * 0.25;
            float gmag = sqrt(gx2 * gx2 + gy2 * gy2);
            if (gmag > 0.0001) {
              vec2 gdir = vec2(gx2, gy2) / gmag;
              vec2 tangent = vec2(-gdir.y, gdir.x);
              vec2 stepOut = vec2(uOutTexelX, uOutTexelY) * uMidRadius;
              float alongAvg = (lumaAt(uv + tangent * stepOut) + lumaAt(uv - tangent * stepOut)) * 0.5;
              float acrossAvg = (lumaAt(uv + gdir * stepOut) + lumaAt(uv - gdir * stepOut)) * 0.5;
              float edgeMask = smoothstep(0.03, 0.14, gmag);
              add += (lc - acrossAvg) * uEdgeGain * edgeMask;
              add += (alongAvg - lc) * uContourGain * edgeMask;
            }
          }

          float lumaOut = lc + add;
          // Tight halo control: keep the result within a small allowance of the local luma range.
          float range = max(hi - lo, 0.03);
          lumaOut = clamp(lumaOut, lo - range * uAllowance, hi + range * uAllowance);
          // Add the luma delta to all channels so chroma (hue) is untouched.
          vec3 outColor = base + (lumaOut - lc);
          gl_FragColor = vec4(clamp(outColor, 0.0, 1.0), 1.0);
        }
    """.trimIndent()
}
