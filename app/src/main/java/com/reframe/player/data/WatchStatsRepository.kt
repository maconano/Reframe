package com.reframe.player.data

import com.reframe.player.data.db.WatchSessionDao
import com.reframe.player.data.db.WatchSessionEntity
import com.reframe.player.data.model.WatchSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Stores every stretch of playback so the Stats page can summarise watch time and habits. */
class WatchStatsRepository(
    private val dao: WatchSessionDao,
    private val scope: CoroutineScope,
) {
    val sessions: StateFlow<List<WatchSession>> = dao.observeAll()
        .map { entities -> entities.map { it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun saveAsync(session: WatchSession) {
        scope.launch { dao.upsert(WatchSessionEntity.from(session)) }
    }

    fun clearAsync() {
        scope.launch { dao.clear() }
    }
}
