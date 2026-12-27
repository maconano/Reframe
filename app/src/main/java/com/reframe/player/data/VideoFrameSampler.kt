package com.reframe.player.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Process
import com.reframe.player.data.model.VideoItem
import com.reframe.player.domain.FrameAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.coroutines.coroutineContext

/**
 * Extracts a handful of small frames with [MediaMetadataRetriever] and feeds them to the pure
 * [FrameAnalyzer]. Runs on a background dispatcher with background thread priority and decodes
 * frames directly at the reduced analysis size, so scanning stays light on CPU and memory and
 * never competes with the UI thread.
 */
class VideoFrameSampler(private val context: Context) {

    data class Output(
        val bounds: com.reframe.player.domain.ContentBounds,
        val frameAspect: Float,
        val confidence: Float,
        val validFrames: Int,
        val totalFrames: Int,
    )

    data class LocalMetadata(val durationMs: Long, val width: Int, val height: Int)

    /** A decoded, upright and downscaled frame; the caller owns (and must recycle) [bitmap]. */
    class SampledFrame(val timeMs: Long, val bitmap: Bitmap)

    suspend fun analyze(item: VideoItem): Output? = withContext(Dispatchers.IO) {
        withBackgroundPriority { analyzeBlocking(item) }
    }

    /**
     * Decodes one upright, downscaled frame for every timestamp in [timesMs] (milliseconds).
     * Used by the on-device local models (subject tracking) so they share the same decoding path.
     */
    suspend fun sampleFrames(
        item: VideoItem,
        timesMs: List<Long>,
        maxSide: Int = 160,
    ): List<SampledFrame> = withContext(Dispatchers.IO) {
        withBackgroundPriority { sampleBlocking(item, timesMs, maxSide) }
    }

    private suspend fun analyzeBlocking(item: VideoItem): Output? {
        val retriever = openRetriever(item) ?: return null
        try {
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it > 0L } ?: item.durationMs
            val rotation = normaliseRotation(
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
            )
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val display = displayDimensions(rotation, rawWidth, rawHeight, item.width, item.height)
            var displayWidth = display.first
            var displayHeight = display.second

            val timesUs = sampleTimesUs(durationMs)
            val results = ArrayList<FrameAnalyzer.FrameResult>(timesUs.size)
            val decodedAspects = ArrayList<Float>(timesUs.size)

            for (timeUs in timesUs) {
                coroutineContext.ensureActive()
                val frame = decodeOrientedScaled(
                    retriever = retriever,
                    timeUs = timeUs,
                    rotation = rotation,
                    displayWidth = displayWidth,
                    displayHeight = displayHeight,
                    encodedWidth = rawWidth,
                    encodedHeight = rawHeight,
                    maxSide = MAX_SAMPLE_SIDE,
                ) ?: continue
                try {
                    if (displayWidth <= 0 || displayHeight <= 0) {
                        val rotated = rotation == 90 || rotation == 270
                        displayWidth = if (rotated) frame.height else frame.width
                        displayHeight = if (rotated) frame.width else frame.height
                    }
                    decodedAspects += frame.width.toFloat() / frame.height.coerceAtLeast(1)
                    val w = frame.width
                    val h = frame.height
                    val pixels = IntArray(w * h)
                    frame.getPixels(pixels, 0, w, 0, 0, w, h)
                    results += FrameAnalyzer.detect(pixels, w, h)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Skip this frame; other samples may still succeed.
                } finally {
                    if (!frame.isRecycled) frame.recycle()
                }
            }

            if (results.isEmpty()) return null
            // Trust the frames that were actually decoded and analysed: metadata dimensions can be
            // missing or stale on some devices, and a frame aspect that disagrees with the decoded
            // frames makes the solver misinterpret the normalised picture bounds.
            val frameAspect = if (decodedAspects.isNotEmpty()) {
                median(decodedAspects)
            } else {
                if (displayWidth <= 0 || displayHeight <= 0) return null
                displayWidth.toFloat() / displayHeight.toFloat()
            }
            val summary = FrameAnalyzer.aggregate(results)
            return Output(
                bounds = summary.bounds,
                frameAspect = frameAspect,
                confidence = summary.confidence,
                validFrames = summary.validFrames,
                totalFrames = summary.totalFrames,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun sampleBlocking(item: VideoItem, timesMs: List<Long>, maxSide: Int): List<SampledFrame> {
        val retriever = openRetriever(item) ?: return emptyList()
        val frames = ArrayList<SampledFrame>(timesMs.size)
        try {
            val rotation = normaliseRotation(
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
            )
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val display = displayDimensions(rotation, rawWidth, rawHeight, item.width, item.height)
            for (timeMs in timesMs) {
                coroutineContext.ensureActive()
                val bitmap = decodeOrientedScaled(
                    retriever = retriever,
                    timeUs = (timeMs * 1000L).coerceAtLeast(0L),
                    rotation = rotation,
                    displayWidth = display.first,
                    displayHeight = display.second,
                    encodedWidth = rawWidth,
                    encodedHeight = rawHeight,
                    maxSide = maxSide,
                ) ?: continue
                frames += SampledFrame(timeMs, bitmap)
            }
            return frames
        } catch (e: CancellationException) {
            frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            throw e
        } catch (_: Throwable) {
            frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            return emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Reads display dimensions and duration of a local file, applying rotation metadata. */
    fun readLocalMetadata(path: String): LocalMetadata? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rotation = normaliseRotation(
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
            )
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val display = displayDimensions(rotation, rawW, rawH, 0, 0)
            LocalMetadata(duration.coerceAtLeast(0L), display.first, display.second)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Opens a retriever for a library item. Different containers/codecs need different data source
     * flavours, so a failure on one path falls back to the next before giving up.
     */
    private fun openRetriever(item: VideoItem): MediaMetadataRetriever? {
        val attempts = ArrayList<() -> MediaMetadataRetriever>(3)
        item.path?.let { path ->
            attempts += { MediaMetadataRetriever().also { it.setDataSource(path) } }
        }
        attempts += { MediaMetadataRetriever().also { it.setDataSource(context, item.uri) } }
        if (item.path == null) {
            attempts += {
                MediaMetadataRetriever().also { retriever ->
                    val afd = context.contentResolver.openAssetFileDescriptor(item.uri, "r")
                        ?: error("No file descriptor for ${item.uri}")
                    afd.use { retriever.setDataSource(it.fileDescriptor) }
                }
            }
        }
        for (attempt in attempts) {
            val retriever = try {
                attempt()
            } catch (_: Throwable) {
                null
            }
            if (retriever != null) return retriever
        }
        return null
    }

    /**
     * Decodes one frame, orients it upright and scales it so its longer side is at most [maxSide].
     * The returned bitmap is owned by the caller.
     */
    private fun decodeOrientedScaled(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        rotation: Int,
        displayWidth: Int,
        displayHeight: Int,
        encodedWidth: Int,
        encodedHeight: Int,
        maxSide: Int,
    ): Bitmap? {
        val raw = frameAt(
            retriever = retriever,
            timeUs = timeUs,
            maxSide = maxSide,
            rotation = rotation,
            encodedWidth = encodedWidth,
            encodedHeight = encodedHeight,
        ) ?: return null
        val oriented = try {
            if (rotation == 0) raw else orientFrame(raw, rotation, displayWidth, displayHeight)
        } catch (_: Throwable) {
            raw
        }
        if (oriented !== raw && !raw.isRecycled) raw.recycle()
        val side = max(oriented.width, oriented.height)
        if (side <= maxSide) return oriented
        return try {
            val factor = maxSide.toFloat() / side
            val scaled = Bitmap.createScaledBitmap(
                oriented,
                (oriented.width * factor).roundToInt().coerceAtLeast(8),
                (oriented.height * factor).roundToInt().coerceAtLeast(8),
                true,
            )
            if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()
            scaled
        } catch (_: Throwable) {
            oriented
        }
    }

    /**
     * Decodes one frame. On Android 8.1+ the frame is decoded straight to a small bitmap with
     * [MediaMetadataRetriever.getScaledFrameAtTime], avoiding a full-resolution allocation and
     * the expensive downscale that follows. Falls back to the regular path when needed.
     */
    private fun frameAt(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        maxSide: Int,
        rotation: Int,
        encodedWidth: Int,
        encodedHeight: Int,
    ): Bitmap? {
        val options = intArrayOf(
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            MediaMetadataRetriever.OPTION_CLOSEST,
            MediaMetadataRetriever.OPTION_PREVIOUS_SYNC,
        )
        val quarterTurn = rotation == 90 || rotation == 270
        // Only let the retriever downscale frames that are not rotated. For a rotated video the
        // requested size follows the encoded orientation while the decoded frame is upright; some
        // devices fill the requested size by cropping the frame, which silently removes baked-in
        // bars before FrameAnalyzer can see them. Unrotated frames keep the fast scaled path.
        if (!quarterTurn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && encodedWidth > 0 && encodedHeight > 0) {
            val side = max(encodedWidth, encodedHeight)
            val factor = if (side > maxSide) maxSide.toFloat() / side else 1f
            val dstWidth = (encodedWidth * factor).roundToInt().coerceAtLeast(16)
            val dstHeight = (encodedHeight * factor).roundToInt().coerceAtLeast(16)
            for (option in options) {
                val frame = try {
                    retriever.getScaledFrameAtTime(timeUs, option, dstWidth, dstHeight)
                } catch (_: Throwable) {
                    null
                }
                if (frame != null) return frame
            }
        }
        for (option in options) {
            val frame = try {
                retriever.getFrameAtTime(timeUs, option)
            } catch (_: Throwable) {
                null
            }
            if (frame != null) return frame
        }
        // Last resort: ask for any representative frame (often the first keyframe).
        return try {
            retriever.frameAtTime
        } catch (_: Throwable) {
            null
        }
    }

    private fun sampleTimesUs(durationMs: Long): List<Long> {
        if (durationMs <= 0L) {
            // Unknown or very short clip: sample the opening seconds, including frame zero.
            return listOf(0L, 250_000L, 500_000L, 1_000_000L, 2_000_000L)
        }
        val times = LinkedHashSet<Long>()
        times += 0L
        for (fraction in SAMPLE_FRACTIONS) {
            val us = (durationMs * fraction * 1_000L).toLong()
            if (us < durationMs * 1_000L) times += us.coerceAtLeast(0L)
        }
        return times.toList()
    }

    private fun normaliseRotation(rotation: Int): Int {
        val normalised = ((rotation % 360) + 360) % 360
        return when {
            normalised in 45..134 -> 90
            normalised in 135..224 -> 180
            normalised in 225..314 -> 270
            else -> 0
        }
    }

    /**
     * MediaMetadataRetriever usually returns frames in their encoded orientation. We detect whether
     * the bitmap already matches the display aspect and rotate it by the metadata rotation if not.
     */
    private fun orientFrame(raw: Bitmap, rotation: Int, displayWidth: Int, displayHeight: Int): Bitmap {
        if (rotation == 0) return raw
        if (rotation == 180) return rotateBitmap(raw, 180f)

        val bitmapAspect = raw.width.toFloat() / raw.height.coerceAtLeast(1)
        val displayAspect = displayWidth.toFloat() / displayHeight.coerceAtLeast(1)
        val encodedAspect = displayHeight.toFloat() / displayWidth.coerceAtLeast(1)
        val distanceToDisplay = abs(ln(bitmapAspect / displayAspect))
        val distanceToEncoded = abs(ln(bitmapAspect / encodedAspect))
        return if (distanceToEncoded <= distanceToDisplay) rotateBitmap(raw, rotation.toFloat()) else raw
    }

    private fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        val matrix = android.graphics.Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun displayDimensions(
        rotation: Int,
        rawWidth: Int,
        rawHeight: Int,
        fallbackWidth: Int,
        fallbackHeight: Int,
    ): Pair<Int, Int> {
        val quarterTurn = rotation == 90 || rotation == 270
        val metadataWidth = if (quarterTurn) rawHeight else rawWidth
        val metadataHeight = if (quarterTurn) rawWidth else rawHeight
        return if (metadataWidth > 0 && metadataHeight > 0) {
            metadataWidth to metadataHeight
        } else {
            fallbackWidth to fallbackHeight
        }
    }

    private fun median(values: List<Float>): Float {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2f
    }

    /** Runs [block] on the current thread with background priority so decoding never starves the UI. */
    private inline fun <T> withBackgroundPriority(block: () -> T): T {
        val tid = Process.myTid()
        val previous = runCatching { Process.getThreadPriority(tid) }.getOrDefault(Process.THREAD_PRIORITY_DEFAULT)
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
        return try {
            block()
        } finally {
            runCatching { Process.setThreadPriority(previous) }
        }
    }

    companion object {
        const val MAX_SAMPLE_SIDE = 192
        private val SAMPLE_FRACTIONS = floatArrayOf(0.06f, 0.20f, 0.34f, 0.48f, 0.62f, 0.76f, 0.90f)
    }
}
