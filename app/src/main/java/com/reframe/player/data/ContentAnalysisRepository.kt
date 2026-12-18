package com.reframe.player.data

import com.reframe.player.data.db.AnalysisDao
import com.reframe.player.data.db.AnalysisEntity
import com.reframe.player.data.model.FrameAnalysis
import com.reframe.player.data.model.VideoItem
import com.reframe.player.domain.ContentBounds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates frame analysis: persists results in Room, de-duplicates concurrent requests,
 * runs a cancellable background scan two videos at a time and exposes which keys are active.
 */
class ContentAnalysisRepository(
    private val dao: AnalysisDao,
    private val sampler: VideoFrameSampler,
    private val scope: CoroutineScope,
) {
    val analyses: StateFlow<Map<String, FrameAnalysis>> = dao.observeAll()
        .map { entities -> entities.associate { it.videoKey to it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Keys queued in the background scan or currently being analyzed (scan or on demand). */
    private val _activeKeys = MutableStateFlow<Set<String>>(emptySet())
    val activeKeys: StateFlow<Set<String>> = _activeKeys.asStateFlow()

    private val inFlight = ConcurrentHashMap<String, Deferred<FrameAnalysis?>>()
    private val scanQueueKeys = ConcurrentHashMap.newKeySet<String>()
    private var scanJob: Job? = null

    /**
     * Frame decoding is CPU heavy. All analysis runs on a dedicated, size-limited view of the
     * default pool so it can never occupy more than a couple of cores while the UI stays fluid.
     */
    private val analysisDispatcher = Dispatchers.Default.limitedParallelism(MAX_PARALLEL_ANALYSES)

    /** Analyzes one video (or returns the cached result). Safe to call concurrently. */
    suspend fun analyze(item: VideoItem, force: Boolean = false): FrameAnalysis? {
        if (!force) {
            analyses.value[item.key]?.let { return it }
            dao.find(item.key)?.let { return it.toModel() }
        }
        inFlight[item.key]?.let { return it.await() }

        val deferred = scope.async(analysisDispatcher) { runAnalysis(item) }
        val previous = inFlight.putIfAbsent(item.key, deferred)
        if (previous != null) {
            deferred.cancel()
            return previous.await()
        }
        publishActive()
        return try {
            deferred.await()
        } finally {
            inFlight.remove(item.key, deferred)
            publishActive()
        }
    }

    /** Re-samples the file, ignoring any cached result. */
    suspend fun reanalyze(item: VideoItem): FrameAnalysis? {
        dao.delete(item.key)
        return analyze(item, force = true)
    }

    /**
     * Starts a background scan over every item in [items] that has no cached result yet.
     * Any scan already in progress is cancelled first. Returns the keys that were queued.
     */
    fun startScan(items: List<VideoItem>): Set<String> {
        cancelScan()
        val known = analyses.value
        val pending = items.filter { it.key !in known }.distinctBy { it.key }
        if (pending.isEmpty()) return emptySet()
        pending.forEach { scanQueueKeys.add(it.key) }
        publishActive()
        scanJob = scope.launch {
            try {
                // Sequential on purpose: one video at a time with background thread priority keeps
                // the rest of the app responsive while a large library is being scanned.
                for (item in pending) {
                    ensureActive()
                    try {
                        analyze(item)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Keep going; a single bad file must not stop the scan.
                    } finally {
                        scanQueueKeys.remove(item.key)
                        publishActive()
                    }
                    // Give the main thread a breather between files.
                    delay(SCAN_GAP_MS)
                }
            } finally {
                scanQueueKeys.clear()
                publishActive()
            }
        }
        return pending.map { it.key }.toSet()
    }

    /** Stops the background scan. Videos already being analyzed finish and are cached. */
    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        scanQueueKeys.clear()
        publishActive()
    }

    /** Removes every cached analysis and stops any scan in progress. */
    suspend fun clearAll() {
        cancelScan()
        dao.clear()
    }

    private fun publishActive() {
        _activeKeys.update {
            (scanQueueKeys + inFlight.keys).toSet()
        }
    }

    private suspend fun runAnalysis(item: VideoItem): FrameAnalysis? {
        val output = try {
            sampler.analyze(item)
        } catch (e: CancellationException) {
            throw e
        }
        if (output == null) {
            // Nothing could be decoded: remember that so the video stops counting as "pending".
            // A cancelled scan must never be recorded as a failure.
            currentCoroutineContext().ensureActive()
            val failed = FrameAnalysis(
                bounds = ContentBounds.FULL,
                frameAspect = item.aspect,
                confidence = 0f,
                validFrames = 0,
                totalFrames = 0,
                updatedAtMs = System.currentTimeMillis(),
                failed = true,
            )
            dao.upsert(AnalysisEntity.from(item.key, failed))
            return failed
        }
        val result = FrameAnalysis(
            bounds = output.bounds,
            frameAspect = output.frameAspect,
            confidence = output.confidence,
            validFrames = output.validFrames,
            totalFrames = output.totalFrames,
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsert(AnalysisEntity.from(item.key, result))
        return result
    }

    private companion object {
        const val MAX_PARALLEL_ANALYSES = 2
        const val SCAN_GAP_MS = 24L
    }
}
