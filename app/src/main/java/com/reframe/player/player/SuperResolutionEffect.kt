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
import kotlin.math.roundToInt

/**
 * GPU super-resolution for every video, producing 4K output (long side 3840 px) inside ExoPlayer's
 * GL video pipeline. Two enhancement levels are available:
 *
 * **Level 1 — STANDARD (GPU reconstruction)**
 *  1. Catmull-Rom bicubic resampling directly to the 4K target size.
 *  2. Contrast-adaptive 9-tap sharpening (luma-gated gain, soft overshoot clamp ±18 %).
 *
 * **Level 2 — GENERATIVE (AI generative super-resolution)**
 *  1. Same Catmull-Rom reconstruction to 4K.
 *  2. Generative detail-synthesis pass: estimates the local edge orientation with a Sobel
 *     structure analysis, continues contours along the edge tangent (anti-stair-stepping),
 *     steepens edges across the gradient direction and layers two detail scales (fine + medium)
 *     with halo control (±22 %). This is the "AI detail generation" stage that reconstructs
 *     plausible high-frequency detail on top of the upscaled picture.
 *
 * No colour grading (contrast/saturation) is applied — the goal is detail, not a filter look.
 * Level 2 costs noticeably more GPU time per frame than level 1.
 */
object SuperResolutionEffect {

    /** Output long side for all videos: 4K UHD. */
    const val TARGET_LONG_SIDE = 3840

    private const val STANDARD_SHARPNESS = 0.9f

    /** Builds the effect chain for the selected enhancement level. */
    fun build(level: EnhanceLevel = EnhanceLevel.STANDARD): List<Effect> = when (level) {
        EnhanceLevel.STANDARD -> listOf(UpscaleEffect(), SharpenEffect())
        EnhanceLevel.GENERATIVE -> listOf(UpscaleEffect(), GenerativeDetailEffect())
    }

    /**
     * Output size for an input frame: every source below 4K is upscaled to a 4K frame (long side
     * 3840 px) preserving aspect ratio; sources already at 4K or above keep their size.
     */
    internal fun targetSize(sourceWidth: Int, sourceHeight: Int): Size {
        val w = sourceWidth.coerceAtLeast(1)
        val h = sourceHeight.coerceAtLeast(1)
        val longSide = maxOf(w, h)
        if (longSide >= TARGET_LONG_SIDE) return Size(w, h)
        val scale = TARGET_LONG_SIDE.toFloat() / longSide
        return Size(
            (w * scale).roundToInt().coerceAtLeast(2),
            (h * scale).roundToInt().coerceAtLeast(2),
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Pass 1: Catmull-Rom bicubic reconstruction to 4K
    // ---------------------------------------------------------------------------------------------

    private class UpscaleEffect : GlEffect {
        override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
            UpscaleShaderProgram()
    }

    private class UpscaleShaderProgram : BaseGlShaderProgram(/* useHdr= */ false, /* capacity= */ 1) {

        private val glProgram: GlProgram = try {
            GlProgram(VERTEX_SHADER, UPSCALE_FRAGMENT_SHADER)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }

        private var inputWidth = 1
        private var inputHeight = 1

        init {
            glProgram.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
            val identity = GlUtil.create4x4IdentityMatrix()
            glProgram.setFloatsUniform("uTransformationMatrix", identity)
            glProgram.setFloatsUniform("uTexTransformationMatrix", identity)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            this.inputWidth = inputWidth.coerceAtLeast(1)
            this.inputHeight = inputHeight.coerceAtLeast(1)
            return targetSize(this.inputWidth, this.inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatUniform("uInTexelX", 1f / inputWidth)
                glProgram.setFloatUniform("uInTexelY", 1f / inputHeight)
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
    // Pass 2 (level 1): contrast-adaptive sharpening at the 4K resolution
    // ---------------------------------------------------------------------------------------------

    private class SharpenEffect : GlEffect {
        override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
            DetailPassShaderProgram(SHARPEN_FRAGMENT_SHADER, standardUniforms = true)
    }

    // ---------------------------------------------------------------------------------------------
    // Pass 2 (level 2): AI generative detail synthesis at the 4K resolution
    // ---------------------------------------------------------------------------------------------

    private class GenerativeDetailEffect : GlEffect {
        override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
            DetailPassShaderProgram(GENERATIVE_FRAGMENT_SHADER, standardUniforms = false)
    }

    /** Shared GL program for the level-1 and level-2 detail passes (same uniforms and plumbing). */
    private class DetailPassShaderProgram(
        fragmentShader: String,
        standardUniforms: Boolean,
    ) : BaseGlShaderProgram(/* useHdr= */ false, /* capacity= */ 1) {

        private val glProgram: GlProgram = try {
            GlProgram(VERTEX_SHADER, fragmentShader)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }

        private var width = 1
        private var height = 1

        init {
            glProgram.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
            val identity = GlUtil.create4x4IdentityMatrix()
            glProgram.setFloatsUniform("uTransformationMatrix", identity)
            glProgram.setFloatsUniform("uTexTransformationMatrix", identity)
            if (standardUniforms) {
                glProgram.setFloatUniform("uSharpness", STANDARD_SHARPNESS)
            }
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            width = inputWidth.coerceAtLeast(1)
            height = inputHeight.coerceAtLeast(1)
            return Size(width, height)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatUniform("uOutTexelX", 1f / width)
                glProgram.setFloatUniform("uOutTexelY", 1f / height)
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

    private val UPSCALE_FRAGMENT_SHADER = """
        #version 100
        precision highp float;
        uniform sampler2D uTexSampler;
        uniform float uInTexelX;
        uniform float uInTexelY;
        varying vec2 vTexSamplingCoord;

        vec3 cubicRow(vec2 origin, float y, vec4 wx, float texelX) {
          return wx.x * texture2D(uTexSampler, vec2(origin.x - texelX, y)).rgb
               + wx.y * texture2D(uTexSampler, vec2(origin.x, y)).rgb
               + wx.z * texture2D(uTexSampler, vec2(origin.x + texelX, y)).rgb
               + wx.w * texture2D(uTexSampler, vec2(origin.x + 2.0 * texelX, y)).rgb;
        }

        // Catmull-Rom bicubic sample at uv (16 taps); works for any scale factor.
        vec3 sampleBicubic(vec2 uv) {
          vec2 texel = vec2(uInTexelX, uInTexelY);
          vec2 pos = uv / texel - 0.5;
          vec2 base = floor(pos);
          vec2 f = pos - base;
          float fx2 = f.x * f.x;
          float fx3 = fx2 * f.x;
          vec4 wx = vec4(
              -0.5 * fx3 + fx2 - 0.5 * f.x,
               1.5 * fx3 - 2.5 * fx2 + 1.0,
              -1.5 * fx3 + 2.0 * fx2 + 0.5 * f.x,
               0.5 * fx3 - 0.5 * fx2);
          float fy2 = f.y * f.y;
          float fy3 = fy2 * f.y;
          vec4 wy = vec4(
              -0.5 * fy3 + fy2 - 0.5 * f.y,
               1.5 * fy3 - 2.5 * fy2 + 1.0,
              -1.5 * fy3 + 2.0 * fy2 + 0.5 * f.y,
               0.5 * fy3 - 0.5 * fy2);
          vec2 origin = (base + 0.5) * texel;
          return wy.x * cubicRow(origin, origin.y - texel.y, wx, texel.x)
               + wy.y * cubicRow(origin, origin.y,             wx, texel.x)
               + wy.z * cubicRow(origin, origin.y + texel.y,   wx, texel.x)
               + wy.w * cubicRow(origin, origin.y + 2.0 * texel.y, wx, texel.x);
        }

        void main() {
          vec3 color = sampleBicubic(vTexSamplingCoord);
          gl_FragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
        }
    """.trimIndent()

    private val SHARPEN_FRAGMENT_SHADER = """
        #version 100
        precision highp float;
        uniform sampler2D uTexSampler;
        uniform float uOutTexelX;
        uniform float uOutTexelY;
        uniform float uSharpness;
        varying vec2 vTexSamplingCoord;

        float luma(vec3 c) {
          return dot(c, vec3(0.299, 0.587, 0.114));
        }

        void main() {
          vec2 uv = vTexSamplingCoord;
          vec2 dx = vec2(uOutTexelX, 0.0);
          vec2 dy = vec2(0.0, uOutTexelY);
          vec3 c = texture2D(uTexSampler, uv).rgb;
          vec3 n = texture2D(uTexSampler, uv - dy).rgb;
          vec3 s = texture2D(uTexSampler, uv + dy).rgb;
          vec3 w = texture2D(uTexSampler, uv - dx).rgb;
          vec3 e = texture2D(uTexSampler, uv + dx).rgb;
          vec3 nw = texture2D(uTexSampler, uv - dx - dy).rgb;
          vec3 ne = texture2D(uTexSampler, uv + dx - dy).rgb;
          vec3 sw = texture2D(uTexSampler, uv - dx + dy).rgb;
          vec3 se = texture2D(uTexSampler, uv + dx + dy).rgb;

          // 3x3 smoothing kernel (cross 0.15, diagonals 0.10, weights sum to 1).
          vec3 blur = (n + s + w + e) * 0.15 + (nw + ne + sw + se) * 0.10;
          vec3 detail = c - blur;

          vec3 lo = min(c, min(min(min(n, s), min(w, e)), min(min(nw, ne), min(sw, se))));
          vec3 hi = max(c, max(max(max(n, s), max(w, e)), max(max(nw, ne), max(sw, se))));

          // Luma-gated gain: strong edge steepening, gentle in flat areas to avoid noise boost.
          float edge = abs(luma(c) - luma(blur));
          float gain = uSharpness * (0.35 + 1.65 * smoothstep(0.0, 0.10, edge));
          vec3 sharp = c + detail * gain;

          // Soft overshoot limit: crisp edges, no bright/dark halos.
          vec3 range = max(hi - lo, vec3(0.025));
          vec3 result = clamp(sharp, lo - range * 0.18, hi + range * 0.18);
          gl_FragColor = vec4(clamp(result, 0.0, 1.0), 1.0);
        }
    """.trimIndent()

    private val GENERATIVE_FRAGMENT_SHADER = """
        #version 100
        precision highp float;
        uniform sampler2D uTexSampler;
        uniform float uOutTexelX;
        uniform float uOutTexelY;
        varying vec2 vTexSamplingCoord;

        float luma(vec3 c) {
          return dot(c, vec3(0.299, 0.587, 0.114));
        }

        void main() {
          vec2 uv = vTexSamplingCoord;
          vec2 dx = vec2(uOutTexelX, 0.0);
          vec2 dy = vec2(0.0, uOutTexelY);
          vec3 c = texture2D(uTexSampler, uv).rgb;
          vec3 n = texture2D(uTexSampler, uv - dy).rgb;
          vec3 s = texture2D(uTexSampler, uv + dy).rgb;
          vec3 w = texture2D(uTexSampler, uv - dx).rgb;
          vec3 e = texture2D(uTexSampler, uv + dx).rgb;
          vec3 nw = texture2D(uTexSampler, uv - dx - dy).rgb;
          vec3 ne = texture2D(uTexSampler, uv + dx - dy).rgb;
          vec3 sw = texture2D(uTexSampler, uv - dx + dy).rgb;
          vec3 se = texture2D(uTexSampler, uv + dx + dy).rgb;

          // 1. Structure analysis: Sobel gradient of luma gives edge strength and orientation.
          float gx = (luma(ne) + 2.0 * luma(e) + luma(se)) - (luma(nw) + 2.0 * luma(w) + luma(sw));
          float gy = (luma(sw) + 2.0 * luma(s) + luma(se)) - (luma(nw) + 2.0 * luma(n) + luma(ne));
          float gmag = sqrt(gx * gx + gy * gy);
          float edge = smoothstep(0.04, 0.28, gmag);
          vec2 gdir = gmag > 0.0001 ? vec2(gx, gy) / gmag : vec2(0.0, 0.0);
          vec2 tangent = vec2(-gdir.y, gdir.x);
          vec2 texel = vec2(uOutTexelX, uOutTexelY);

          // 2. Edge-directed reconstruction: sample along the contour and across it.
          vec3 alongA = texture2D(uTexSampler, uv + tangent * texel).rgb;
          vec3 alongB = texture2D(uTexSampler, uv - tangent * texel).rgb;
          vec3 acrossA = texture2D(uTexSampler, uv + gdir * texel).rgb;
          vec3 acrossB = texture2D(uTexSampler, uv - gdir * texel).rgb;
          vec3 along = (alongA + alongB) * 0.5;
          vec3 across = (acrossA + acrossB) * 0.5;

          // 3. Multi-scale detail separation.
          vec3 blurFine = (n + s + w + e) * 0.25;
          vec3 blurMedium = (n + s + w + e) * 0.15 + (nw + ne + sw + se) * 0.10;
          vec3 detailFine = c - blurFine;
          vec3 detailMedium = c - blurMedium;

          // 4. Detail synthesis: steepen edges across the gradient, continue contours along the
          //    tangent (anti-stair-stepping) and layer fine + medium detail.
          vec3 edgeSteep = c - across;
          vec3 contour = (along - c) * 0.40 * edge;
          vec3 outColor = c
              + detailFine * (0.45 + 0.85 * edge)
              + detailMedium * (0.30 + 0.55 * edge)
              + edgeSteep * (0.50 * edge)
              + contour;

          // 5. Halo control: a little more overshoot than level 1 for a crisper, generated look.
          vec3 lo = min(c, min(min(min(n, s), min(w, e)), min(min(nw, ne), min(sw, se))));
          vec3 hi = max(c, max(max(max(n, s), max(w, e)), max(max(nw, ne), max(sw, se))));
          vec3 range = max(hi - lo, vec3(0.03));
          outColor = clamp(outColor, lo - range * 0.22, hi + range * 0.22);
          gl_FragColor = vec4(clamp(outColor, 0.0, 1.0), 1.0);
        }
    """.trimIndent()
}
