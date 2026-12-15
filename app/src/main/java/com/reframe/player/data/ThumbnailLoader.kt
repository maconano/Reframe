package com.reframe.player.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import android.util.Size
import com.reframe.player.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Small in-memory thumbnail cache. Uses MediaStore's native thumbnail API on Android 10+ for
 * device videos and MediaMetadataRetriever for app-private files / older releases.
 */
class ThumbnailLoader(private val context: Context) {
    private val cache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(defaultCacheSizeBytes()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val failed = HashSet<String>()

    fun peek(key: String): Bitmap? = cache.get(key)

    suspend fun load(item: VideoItem, maxSidePx: Int = 720): Bitmap? {
        cache.get(item.key)?.let { return it }
        if (item.key in failed) return null
        val bitmap = withContext(Dispatchers.IO) { decode(item, maxSidePx) }
        if (bitmap != null) {
            cache.put(item.key, bitmap)
        } else {
            synchronized(failed) { failed += item.key }
        }
        return bitmap
    }

    private fun decode(item: VideoItem, maxSidePx: Int): Bitmap? {
        if (item.path == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fromStore = runCatching {
                context.contentResolver.loadThumbnail(item.uri, Size(maxSidePx, maxSidePx), null)
            }.getOrNull()
            if (fromStore != null) return fromStore
        }
        val retriever = MediaMetadataRetriever()
        return try {
            if (item.path != null) {
                retriever.setDataSource(item.path)
            } else {
                retriever.setDataSource(context, item.uri)
            }
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: item.durationMs
            val timeUs = if (duration > 0L) (duration * 1000L * 0.12f).toLong() else 0L
            val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
            val side = max(frame.width, frame.height)
            if (side <= maxSidePx) {
                frame
            } else {
                val factor = maxSidePx.toFloat() / side
                val scaled = Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * factor).roundToInt().coerceAtLeast(16),
                    (frame.height * factor).roundToInt().coerceAtLeast(16),
                    true,
                )
                if (scaled !== frame) frame.recycle()
                scaled
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

}

private fun defaultCacheSizeBytes(): Int {
    val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 6L).toInt()
    return maxKb.coerceIn(8 * 1024, 48 * 1024) * 1024
}
