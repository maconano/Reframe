package com.reframe.player.data.model

import androidx.compose.runtime.Immutable

/** One tracked subject position at a point in time (normalised to the upright video frame). */
@Immutable
data class TrackPoint(
    val timeMs: Long,
    val cx: Float,
    val cy: Float,
    val w: Float,
    val h: Float,
)

/** Result of the on-device local models for one video: quality enhancement + person follow. */
@Immutable
data class LocalModelResult(
    val videoKey: String,
    val enhancementScanned: Boolean = false,
    val enhancementEligible: Boolean = false,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    /** Estimated detail/sharpness score of the source, 0..100. */
    val qualityScore: Float = 0f,
    val trackScanned: Boolean = false,
    val trackFound: Boolean = false,
    val trackPoints: List<TrackPoint> = emptyList(),
    val updatedAtMs: Long = 0L,
) {
    val hasTrack: Boolean get() = trackScanned && trackFound && trackPoints.isNotEmpty()

    companion object {
        /**
         * Quality enhancement applies to every video: all clips are upscaled to 4K output during
         * playback regardless of their source resolution.
         */
        fun isEnhanceEligible(width: Int, height: Int): Boolean = width > 0 && height > 0

        fun encodeTrack(points: List<TrackPoint>): String =
            points.joinToString(";") { "${it.timeMs},${it.cx},${it.cy},${it.w},${it.h}" }

        fun decodeTrack(raw: String): List<TrackPoint> {
            if (raw.isBlank()) return emptyList()
            return raw.split(';').mapNotNull { entry ->
                val parts = entry.split(',')
                if (parts.size != 5) return@mapNotNull null
                val t = parts[0].toLongOrNull() ?: return@mapNotNull null
                val cx = parts[1].toFloatOrNull() ?: return@mapNotNull null
                val cy = parts[2].toFloatOrNull() ?: return@mapNotNull null
                val w = parts[3].toFloatOrNull() ?: return@mapNotNull null
                val h = parts[4].toFloatOrNull() ?: return@mapNotNull null
                TrackPoint(t, cx, cy, w, h)
            }
        }

        /** Linearly interpolates the tracked subject centre at [positionMs]. */
        fun interpolate(points: List<TrackPoint>, positionMs: Long): TrackPoint? {
            if (points.isEmpty()) return null
            val first = points.first()
            if (positionMs <= first.timeMs) return first
            val last = points.last()
            if (positionMs >= last.timeMs) return last
            var lo = 0
            var hi = points.lastIndex
            while (lo + 1 < hi) {
                val mid = (lo + hi) / 2
                if (points[mid].timeMs <= positionMs) lo = mid else hi = mid
            }
            val a = points[lo]
            val b = points[hi]
            val span = (b.timeMs - a.timeMs).coerceAtLeast(1L)
            val f = ((positionMs - a.timeMs).toFloat() / span).coerceIn(0f, 1f)
            return TrackPoint(
                timeMs = positionMs,
                cx = a.cx + (b.cx - a.cx) * f,
                cy = a.cy + (b.cy - a.cy) * f,
                w = a.w + (b.w - a.w) * f,
                h = a.h + (b.h - a.h) * f,
            )
        }
    }
}
