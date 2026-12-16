package com.reframe.player.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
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
 * [FrameAnalyzer]. Runs on a background dispatcher and never throws (cancellation aside): a failed
 * analysis simply returns null and the repository records it as unsupported.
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

    suspend fun analyze(item: VideoItem): Output? = withContext(Dispatchers.IO) {
        val retriever = openRetriever(item) ?: return@withContext null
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

            for (timeUs in timesUs) {
                coroutineContext.ensureActive()
                val raw = frameAt(retriever, timeUs) ?: continue

                var oriented: Bitmap? = null
                var scaled: Bitmap? = null
                try {
                    // Some containers do not report dimensions in metadata; take them from the frame.
                    if (displayWidth <= 0 || displayHeight <= 0) {
                        val rotated = rotation == 90 || rotation == 270
                        displayWidth = if (rotated) raw.height else raw.width
                        displayHeight = if (rotated) raw.width else raw.height
                    }
                    oriented = orientFrame(raw, rotation, displayWidth, displayHeight)
                    val maxSide = max(oriented.width, oriented.height)
                    scaled = if (maxSide > MAX_SAMPLE_SIDE) {
                        val factor = MAX_SAMPLE_SIDE.toFloat() / maxSide
                        Bitmap.createScaledBitmap(
                            oriented,
                            (oriented.width * factor).roundToInt().coerceAtLeast(8),
                            (oriented.height * factor).roundToInt().coerceAtLeast(8),
                            true,
                        )
                    } else {
                        oriented
                    }
                    val w = scaled.width
                    val h = scaled.height
                    val pixels = IntArray(w * h)
                    scaled.getPixels(pixels, 0, w, 0, 0, w, h)
                    results += FrameAnalyzer.detect(pixels, w, h)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Skip this frame; other samples may still succeed.
                } finally {
                    if (scaled != null && scaled !== oriented && !scaled.isRecycled) scaled.recycle()
                    if (oriented != null && oriented !== raw && !oriented.isRecycled) oriented.recycle()
                    if (!raw.isRecycled) raw.recycle()
                }
            }

            if (results.isEmpty()) return@withContext null
            if (displayWidth <= 0 || displayHeight <= 0) return@withContext null
            val summary = FrameAnalyzer.aggregate(results)
            Output(
                bounds = summary.bounds,
                frameAspect = displayWidth.toFloat() / displayHeight.toFloat(),
                confidence = summary.confidence,
                validFrames = summary.validFrames,
                totalFrames = summary.totalFrames,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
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

    /** Decodes one frame, retrying with progressively more forgiving options. */
    private fun frameAt(retriever: MediaMetadataRetriever, timeUs: Long): Bitmap? {
        val options = intArrayOf(
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            MediaMetadataRetriever.OPTION_CLOSEST,
            MediaMetadataRetriever.OPTION_PREVIOUS_SYNC,
        )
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

    companion object {
        const val MAX_SAMPLE_SIDE = 192
        private val SAMPLE_FRACTIONS = floatArrayOf(0.06f, 0.20f, 0.34f, 0.48f, 0.62f, 0.76f, 0.90f)
    }
}
