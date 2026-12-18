package com.reframe.player

import android.app.Application
import android.content.Context
import com.reframe.player.data.ContentAnalysisRepository
import com.reframe.player.data.FavoritesRepository
import com.reframe.player.data.LocalModelsRepository
import com.reframe.player.data.ProgressRepository
import com.reframe.player.data.SettingsRepository
import com.reframe.player.data.ThumbnailLoader
import com.reframe.player.data.VideoFrameSampler
import com.reframe.player.data.VideoLibraryRepository
import com.reframe.player.data.WatchStatsRepository
import com.reframe.player.data.db.ReframeDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReframeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Manual dependency container — small enough that a DI framework would only add build overhead. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: ReframeDatabase = ReframeDatabase.build(appContext)
    val frameSampler: VideoFrameSampler = VideoFrameSampler(appContext)
    val libraryRepository: VideoLibraryRepository = VideoLibraryRepository(appContext, frameSampler)
    val analysisRepository: ContentAnalysisRepository = ContentAnalysisRepository(
        dao = database.analysisDao(),
        sampler = frameSampler,
        scope = appScope,
    )
    val localModelsRepository: LocalModelsRepository = LocalModelsRepository(
        dao = database.localModelDao(),
        sampler = frameSampler,
        scope = appScope,
    )
    val progressRepository: ProgressRepository = ProgressRepository(database.progressDao(), appScope)
    val watchStatsRepository: WatchStatsRepository = WatchStatsRepository(database.watchSessionDao(), appScope)
    val thumbnailLoader: ThumbnailLoader = ThumbnailLoader(appContext)
    val settingsRepository: SettingsRepository = SettingsRepository(appContext)
    val favoritesRepository: FavoritesRepository = FavoritesRepository(appContext)

    init {
        // The person-follow tracker was reworked (version 4: My FanCam-style viewport-filling
        // follow camera with cover zoom, stronger subject framing and denser keyframes). Old
        // cached tracks are invalidated once so the next open re-analyzes.
        appScope.launch {
            val prefs = appContext.getSharedPreferences("reframe_settings", Context.MODE_PRIVATE)
            if (prefs.getInt(KEY_TRACK_MODEL_VERSION, 1) < TRACK_MODEL_VERSION) {
                runCatching { database.localModelDao().resetTrack() }
                prefs.edit().putInt(KEY_TRACK_MODEL_VERSION, TRACK_MODEL_VERSION).apply()
            }
        }
    }

    private companion object {
        const val KEY_TRACK_MODEL_VERSION = "track_model_version"
        const val TRACK_MODEL_VERSION = 4
    }
}
