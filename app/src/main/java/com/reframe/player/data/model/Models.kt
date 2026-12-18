package com.reframe.player.data.model

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.reframe.player.domain.ContentBounds
import com.reframe.player.domain.FrameMetrics
import com.reframe.player.ui.i18n.trc
import java.util.Locale

enum class VideoSource { DEVICE, IMPORTED, SAMPLE }

@Immutable
data class VideoItem(
    val key: String,
    val uri: Uri,
    val path: String?,
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val dateAddedMs: Long,
    val bucket: String,
    val source: VideoSource,
    /** Optional short blurb, used for bundled demo clips. */
    val note: String? = null,
) {
    val isSample: Boolean get() = source == VideoSource.SAMPLE
    val isDevice: Boolean get() = source == VideoSource.DEVICE

    /** Display aspect ratio (width / height) after rotation metadata is applied. */
    val aspect: Float
        get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 16f / 9f

    val isPortrait: Boolean get() = height > width
    val resolutionLabel: String get() = if (width > 0 && height > 0) "${minOf(width, height)}p" else "Video"
    val durationLabel: String get() = formatDuration(durationMs)
    val sizeLabel: String get() = formatBytes(sizeBytes)
}

@Immutable
data class FrameAnalysis(
    val bounds: ContentBounds,
    val frameAspect: Float,
    val confidence: Float,
    val validFrames: Int,
    val totalFrames: Int,
    val updatedAtMs: Long,
    /**
     * True when no frame could be decoded on this device (unsupported codec, damaged file, …).
     * A failed result is still cached so the video is not counted as "waiting to be scanned"
     * forever; the player simply keeps the untouched frame.
     */
    val failed: Boolean = false,
) {
    val metrics: FrameMetrics get() = FrameMetrics(frameAspect, bounds)
    val isUsable: Boolean get() = !failed
}

@Immutable
data class PlaybackProgress(
    val videoKey: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long,
) {
    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val remainingMs: Long get() = (durationMs - positionMs).coerceAtLeast(0L)
    val isInProgress: Boolean
        get() = positionMs >= MIN_PROGRESS_MS && durationMs > 0 && fraction < 0.95f

    companion object {
        const val MIN_PROGRESS_MS = 3_000L
    }
}

/** One continuous stretch of playback: started when a video begins, extended while it plays. */
@Immutable
data class WatchSession(
    val id: String,
    val videoKey: String,
    val videoTitle: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val watchedMs: Long,
    val videoDurationMs: Long,
    val wasReframed: Boolean,
    val layoutMode: String,
) {
    val isSample: Boolean get() = videoKey.startsWith("sample:")
}

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = 1024.0
    val mb = kb * 1024
    val gb = mb * 1024
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

/** Formats a short "time ago" label for continue-watching cards. */
fun formatRelativeTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val diff = (nowMs - timestampMs).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1 -> trc("Just now", "刚刚")
        minutes < 60 -> trc("${minutes}m ago", "${minutes} 分钟前")
        hours < 24 -> trc("${hours}h ago", "${hours} 小时前")
        days < 7 -> trc("${days}d ago", "${days} 天前")
        else -> trc("${days / 7}w ago", "${days / 7} 周前")
    }
}
