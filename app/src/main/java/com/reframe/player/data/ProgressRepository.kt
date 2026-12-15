package com.reframe.player.data

import com.reframe.player.data.db.ProgressDao
import com.reframe.player.data.db.ProgressEntity
import com.reframe.player.data.model.PlaybackProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Persists resume positions so the library can offer a "Continue watching" shelf. */
class ProgressRepository(
    private val dao: ProgressDao,
    private val scope: CoroutineScope,
) {
    val progress: StateFlow<Map<String, PlaybackProgress>> = dao.observeAll()
        .map { entities -> entities.associate { it.videoKey to it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    suspend fun get(videoKey: String): PlaybackProgress? = dao.find(videoKey)?.toModel()

    suspend fun save(videoKey: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val fraction = positionMs.toFloat() / durationMs
        if (positionMs < MIN_SAVE_MS || fraction >= 0.96f) {
            dao.delete(videoKey)
        } else {
            dao.upsert(
                ProgressEntity(
                    videoKey = videoKey,
                    positionMs = positionMs.coerceAtLeast(0L),
                    durationMs = durationMs,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun saveAsync(videoKey: String, positionMs: Long, durationMs: Long) {
        scope.launch { save(videoKey, positionMs, durationMs) }
    }

    suspend fun clear(videoKey: String) {
        dao.delete(videoKey)
    }

    companion object {
        private const val MIN_SAVE_MS = 3_000L
    }
}
