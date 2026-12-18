package com.reframe.player.data

import android.graphics.Bitmap
import com.reframe.player.data.db.LocalModelDao
import com.reframe.player.data.db.LocalModelEntity
import com.reframe.player.data.model.LocalModelResult
import com.reframe.player.data.model.TrackPoint
import com.reframe.player.data.model.VideoItem
import com.reframe.player.domain.SubjectBox
import com.reframe.player.domain.SubjectTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** Progress of one local-model library scan. */
data class LocalScanState(
    val scanning: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val activeKeys: Set<String> = emptySet(),
)

/**
 * On-device local models that run entirely on the phone:
 *  - **Quality enhancement**: measures the source's detail score; every video is eligible because
 *    playback upscales all clips to 4K (level 1 GPU reconstruction / level 2 AI generative SR).
 *  - **Person follow**: samples frames and tracks the main subject into keyframes; playback
 *    interpolates them for a smooth fan-cam style zoom.
 *
 * Each model has its own independent scan job, progress state and cancel control, and all heavy
 * work runs sequentially on a dedicated background dispatcher.
 */
class LocalModelsRepository(
    private val dao: LocalModelDao,
    private val sampler: VideoFrameSampler,
    private val scope: CoroutineScope,
) {
    val results: StateFlow<Map<String, LocalModelResult>> = dao.observeAll()
        .map { entities -> entities.associate { it.videoKey to it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    private val _enhanceScan = MutableStateFlow(LocalScanState())
    val enhanceScan: StateFlow<LocalScanState> = _enhanceScan.asStateFlow()

    private val _trackScan = MutableStateFlow(LocalScanState())
    val trackScan: StateFlow<LocalScanState> = _trackScan.asStateFlow()

    private val modelDispatcher = Dispatchers.Default.limitedParallelism(1)
    private var enhanceJob: Job? = null
    private var trackJob: Job? = null
    private var enhanceGeneration = 0
    private var trackGeneration = 0
    private val activeEnhanceKeys = ConcurrentHashMap.newKeySet<String>()
    private val activeTrackKeys = ConcurrentHashMap.newKeySet<String>()

    // ---------------------------------------------------------------------------------------------
    // Quality enhancement model
    // ---------------------------------------------------------------------------------------------

    /** Scans every video in [items] that has not been analyzed by the enhancement model yet. */
    fun startEnhancementScan(items: List<VideoItem>): Int {
        val pending = items.distinctBy { it.key }.filter { item ->
            results.value[item.key]?.enhancementScanned != true
        }
        enhanceJob?.cancel()
        val generation = ++enhanceGeneration
        activeEnhanceKeys.clear()
        if (pending.isEmpty()) {
            publishEnhance(generation, LocalScanState())
            return 0
        }
        pending.forEach { activeEnhanceKeys.add(it.key) }
        publishEnhance(
            generation,
            LocalScanState(scanning = true, done = 0, total = pending.size, activeKeys = activeEnhanceKeys.toSet()),
        )
        enhanceJob = scope.launch {
            var done = 0
            try {
                for (item in pending) {
                    ensureActive()
                    val result = runCatching { scanEnhancement(item) }.getOrNull()
                    if (result != null) {
                        runCatching { dao.upsert(LocalModelEntity.from(result)) }
                    }
                    activeEnhanceKeys.remove(item.key)
                    done++
                    publishEnhance(
                        generation,
                        LocalScanState(
                            scanning = true,
                            done = done,
                            total = pending.size,
                            activeKeys = activeEnhanceKeys.toSet(),
                        ),
                    )
                    delay(SCAN_GAP_MS)
                }
            } finally {
                activeEnhanceKeys.clear()
                publishEnhance(generation, LocalScanState(scanning = false, done = done, total = pending.size))
            }
        }
        return pending.size
    }

    fun cancelEnhancementScan() {
        enhanceGeneration++
        enhanceJob?.cancel()
        enhanceJob = null
        activeEnhanceKeys.clear()
        _enhanceScan.value = LocalScanState()
    }

    /** Analyzes one video with the enhancement model right now (used by the player sheet). */
    suspend fun analyzeEnhancement(item: VideoItem): LocalModelResult? = withContext(modelDispatcher) {
        val result = runCatching { scanEnhancement(item) }.getOrNull() ?: return@withContext null
        runCatching { dao.upsert(LocalModelEntity.from(result)) }
        result
    }

    // ---------------------------------------------------------------------------------------------
    // Person-follow model
    // ---------------------------------------------------------------------------------------------

    /** Scans every video in [items] that has not been analyzed by the person-follow model yet. */
    fun startTrackScan(items: List<VideoItem>): Int {
        val pending = items.distinctBy { it.key }.filter { item ->
            results.value[item.key]?.trackScanned != true
        }
        trackJob?.cancel()
        val generation = ++trackGeneration
        activeTrackKeys.clear()
        if (pending.isEmpty()) {
            publishTrack(generation, LocalScanState())
            return 0
        }
        pending.forEach { activeTrackKeys.add(it.key) }
        publishTrack(
            generation,
            LocalScanState(scanning = true, done = 0, total = pending.size, activeKeys = activeTrackKeys.toSet()),
        )
        trackJob = scope.launch {
            var done = 0
            try {
                for (item in pending) {
                    ensureActive()
                    val result = runCatching { scanTrack(item) }.getOrNull()
                    if (result != null) {
                        runCatching { dao.upsert(LocalModelEntity.from(result)) }
                    }
                    activeTrackKeys.remove(item.key)
                    done++
                    publishTrack(
                        generation,
                        LocalScanState(
                            scanning = true,
                            done = done,
                            total = pending.size,
                            activeKeys = activeTrackKeys.toSet(),
                        ),
                    )
                    delay(SCAN_GAP_MS)
                }
            } finally {
                activeTrackKeys.clear()
                publishTrack(generation, LocalScanState(scanning = false, done = done, total = pending.size))
            }
        }
        return pending.size
    }

    fun cancelTrackScan() {
        trackGeneration++
        trackJob?.cancel()
        trackJob = null
        activeTrackKeys.clear()
        _trackScan.value = LocalScanState()
    }

    /** Tracks the subject in one video right now (used by the player's follow button / sheet). */
    suspend fun analyzeTrack(item: VideoItem): LocalModelResult? = withContext(modelDispatcher) {
        val result = runCatching { scanTrack(item) }.getOrNull() ?: return@withContext null
        runCatching { dao.upsert(LocalModelEntity.from(result)) }
        result
    }

    /** Deletes every cached local-model result and stops running scans. */
    suspend fun clearAll() {
        cancelEnhancementScan()
        cancelTrackScan()
        dao.clear()
    }

    // ---------------------------------------------------------------------------------------------
    // Model implementations
    // ---------------------------------------------------------------------------------------------

    private suspend fun scanEnhancement(item: VideoItem): LocalModelResult {
        val existing = dao.find(item.key)?.toModel()
        val duration = item.durationMs.takeIf { it > 0L } ?: 1_000L
        val frames = sampler.sampleFrames(
            item = item,
            timesMs = listOf((duration * 0.35f).toLong(), (duration * 0.65f).toLong()),
            maxSide = 256,
        )
        var width = item.width
        var height = item.height
        var score = 0f
        if (frames.isNotEmpty()) {
            val scores = ArrayList<Float>(frames.size)
            frames.forEach { frame ->
                val bitmap = frame.bitmap
                try {
                    if (width <= 0 || height <= 0) {
                        width = bitmap.width
                        height = bitmap.height
                    }
                    scores += detailScore(bitmap)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            score = scores.average().toFloat().coerceIn(0f, 100f)
        }
        return (existing ?: LocalModelResult(videoKey = item.key)).copy(
            enhancementScanned = true,
            enhancementEligible = LocalModelResult.isEnhanceEligible(width, height),
            sourceWidth = width,
            sourceHeight = height,
            qualityScore = score,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private suspend fun scanTrack(item: VideoItem): LocalModelResult {
        val existing = dao.find(item.key)?.toModel()
        val duration = item.durationMs.takeIf { it > 0L } ?: 10_000L
        // Dense enough (~0.6 s) that the follow-cam pans smoothly instead of stepping between
        // far-apart keyframes.
        val sampleCount = ((duration / 600L).toInt()).coerceIn(6, 48)
        val times = (0 until sampleCount).map { i ->
            (((i + 0.5f) / sampleCount) * duration).toLong()
        }
        val frames = sampler.sampleFrames(item, times, maxSide = 160)
        val points = ArrayList<TrackPoint>(frames.size)
        var last: TrackPoint? = null
        var pending: SubjectBox? = null
        var missingRun = 0
        var rejectRun = 0
        for (frame in frames) {
            val bitmap = frame.bitmap
            val box = try {
                val w = bitmap.width
                val h = bitmap.height
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                val prior = last?.let { SubjectBox(it.cx, it.cy, it.w, it.h) }
                SubjectTracker.detect(pixels, w, h, prior)
            } catch (_: Throwable) {
                null
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            var accepted = box
            var snap = false
            if (box != null) {
                val previous = last
                if (previous != null) {
                    val jump = hypot((box.cx - previous.cx).toDouble(), (box.cy - previous.cy).toDouble())
                    if (jump > TRACK_JUMP_LIMIT) {
                        val candidate = pending
                        val confirms = candidate != null &&
                            hypot((box.cx - candidate.cx).toDouble(), (box.cy - candidate.cy).toDouble()) < TRACK_CONFIRM_DISTANCE
                        if (confirms) {
                            // Two consecutive frames agree on the new location: accept the jump.
                            pending = null
                            accepted = box
                            snap = true
                            rejectRun = 0
                        } else {
                            pending = box
                            rejectRun++
                            if (rejectRun >= TRACK_REACQUIRE_FRAMES) {
                                // The subject genuinely moved / was re-acquired elsewhere: stop
                                // rejecting and snap to the new position so the track never dies.
                                pending = null
                                accepted = box
                                snap = true
                                rejectRun = 0
                            } else {
                                accepted = null
                            }
                        }
                    } else {
                        pending = null
                        rejectRun = 0
                    }
                }
            }
            if (accepted != null) {
                rejectRun = 0
                val previous = last
                val point = if (previous != null && !snap) {
                    TrackPoint(
                        timeMs = frame.timeMs,
                        cx = previous.cx + (accepted.cx - previous.cx) * SMOOTHING,
                        cy = previous.cy + (accepted.cy - previous.cy) * SMOOTHING,
                        w = previous.w + (accepted.w - previous.w) * SMOOTHING,
                        h = previous.h + (accepted.h - previous.h) * SMOOTHING,
                    )
                } else {
                    TrackPoint(frame.timeMs, accepted.cx, accepted.cy, accepted.w, accepted.h)
                }
                points += point
                last = point
                missingRun = 0
            } else {
                missingRun++
                val previous = last
                if (previous != null && missingRun <= 2) {
                    // Short detection gap: hold the previous position so the follow motion stays smooth.
                    points += previous.copy(timeMs = frame.timeMs)
                }
            }
        }
        val found = points.size >= max(2, sampleCount / 4)
        return (existing ?: LocalModelResult(videoKey = item.key)).copy(
            trackScanned = true,
            trackFound = found,
            trackPoints = if (found) points else emptyList(),
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    /** Mean absolute Laplacian on a small grayscale copy mapped to a 0..100 detail score. */
    private fun detailScore(bitmap: Bitmap): Float {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return 0f
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = FloatArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            luma[i] = 0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)
        }
        var sum = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val lap = 4f * luma[i] - luma[i - 1] - luma[i + 1] - luma[i - w] - luma[i + w]
                sum += abs(lap)
                count++
            }
        }
        if (count == 0) return 0f
        val meanAbsLap = sum / count
        return (meanAbsLap.toFloat() / 16f * 100f).coerceIn(0f, 100f)
    }

    private fun publishEnhance(generation: Int, state: LocalScanState) {
        if (generation == enhanceGeneration) _enhanceScan.value = state
    }

    private fun publishTrack(generation: Int, state: LocalScanState) {
        if (generation == trackGeneration) _trackScan.value = state
    }

    private companion object {
        const val SCAN_GAP_MS = 20L
        const val SMOOTHING = 0.5f
        const val TRACK_JUMP_LIMIT = 0.28f
        const val TRACK_CONFIRM_DISTANCE = 0.10f
        const val TRACK_REACQUIRE_FRAMES = 3
    }
}
