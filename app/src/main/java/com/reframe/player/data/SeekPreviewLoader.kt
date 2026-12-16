package com.reframe.player.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.util.LruCache
import com.reframe.player.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Decodes small preview frames at a scrubbed position for the seek bar bubble. One retriever stays
 * open for the current video and frames are cached in an LRU keyed by 250 ms buckets, so dragging
 * back and forth is instant after the first pass.
 */
class SeekPreviewLoader(private val context: Context) {

    private val cache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val mutex = Mutex()
    private var retriever: MediaMetadataRetriever? = null
    private var openedKey: String? = null
    private var rotation = 0
    private var displayWidth = 0
    private var displayHeight = 0

    /** Cached frame for a position, if it has already been decoded. */
    fun peek(item: VideoItem, positionMs: Long): Bitmap? = cache.get(cacheKey(item, positionMs))

    suspend fun frame(item: VideoItem, positionMs: Long): Bitmap? {
        val key = cacheKey(item, positionMs)
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                cache.get(key)?.let { return@withLock it }
                val r = ensureRetriever(item) ?: return@withLock null
                val timeUs = (positionMs.coerceAtLeast(0L)) * 1000L
                val raw = try {
                    r.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } catch (_: Throwable) {
                    null
                } ?: try {
                    r.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                } catch (_: Throwable) {
                    null
                } ?: return@withLock null
                val oriented = orientFrame(raw, rotation, displayWidth, displayHeight)
                val scaled = scaleDown(oriented, MAX_SIDE)
                if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()
                if (raw !== scaled && raw !== oriented && !raw.isRecycled) raw.recycle()
                cache.put(key, scaled)
                scaled
            }
        }
    }

    fun release() {
        runCatching { retriever?.release() }
        retriever = null
        openedKey = null
    }

    private fun ensureRetriever(item: VideoItem): MediaMetadataRetriever? {
        if (openedKey == item.key && retriever != null) return retriever
        release()
        val attempts = ArrayList<() -> MediaMetadataRetriever>(3)
        item.path?.let { path ->
            attempts += { MediaMetadataRetriever().also { it.setDataSource(path) } }
        }
        attempts += { MediaMetadataRetriever().also { it.setDataSource(context, item.uri) } }
        if (item.path == null) {
            attempts += {
                MediaMetadataRetriever().also { r ->
                    val afd = context.contentResolver.openAssetFileDescriptor(item.uri, "r")
                        ?: error("No file descriptor for ${item.uri}")
                    afd.use { r.setDataSource(it.fileDescriptor) }
                }
            }
        }
        val opened = attempts.firstNotNullOfOrNull { attempt ->
            try {
                attempt()
            } catch (_: Throwable) {
                null
            }
        } ?: return null
        retriever = opened
        openedKey = item.key
        rotation = normaliseRotation(
            opened.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
        )
        val rawW = opened.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val rawH = opened.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val quarter = rotation == 90 || rotation == 270
        displayWidth = if (quarter) rawH else rawW
        displayHeight = if (quarter) rawW else rawH
        if (displayWidth <= 0 || displayHeight <= 0) {
            displayWidth = item.width
            displayHeight = item.height
        }
        return opened
    }

    private fun orientFrame(raw: Bitmap, rotation: Int, width: Int, height: Int): Bitmap {
        if (rotation == 0) return raw
        if (width <= 0 || height <= 0) {
            return if (rotation == 180) rotate(raw, 180f) else raw
        }
        if (rotation == 180) return rotate(raw, 180f)
        val bitmapAspect = raw.width.toFloat() / raw.height.coerceAtLeast(1)
        val displayAspect = width.toFloat() / height.coerceAtLeast(1)
        val encodedAspect = height.toFloat() / width.coerceAtLeast(1)
        val distanceToDisplay = abs(ln(bitmapAspect / displayAspect))
        val distanceToEncoded = abs(ln(bitmapAspect / encodedAspect))
        return if (distanceToEncoded <= distanceToDisplay) rotate(raw, rotation.toFloat()) else raw
    }

    private fun rotate(source: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun scaleDown(source: Bitmap, maxSide: Int): Bitmap {
        val side = max(source.width, source.height)
        if (side <= maxSide) return source
        val factor = maxSide.toFloat() / side
        return Bitmap.createScaledBitmap(
            source,
            (source.width * factor).roundToInt().coerceAtLeast(16),
            (source.height * factor).roundToInt().coerceAtLeast(16),
            true,
        )
    }

    private fun cacheKey(item: VideoItem, positionMs: Long): String {
        val bucket = (positionMs.coerceAtLeast(0L) / BUCKET_MS) * BUCKET_MS
        return "${item.key}:$bucket"
    }

    private fun normaliseRotation(value: Int): Int {
        val normalised = ((value % 360) + 360) % 360
        return when {
            normalised in 45..134 -> 90
            normalised in 135..224 -> 180
            normalised in 225..314 -> 270
            else -> 0
        }
    }

    companion object {
        private const val BUCKET_MS = 250L
        private const val MAX_SIDE = 360
        private const val CACHE_BYTES = 10 * 1024 * 1024
    }
}
