package com.reframe.player

import android.app.Application
import android.content.Context
import com.reframe.player.data.ContentAnalysisRepository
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
    val progressRepository: ProgressRepository = ProgressRepository(database.progressDao(), appScope)
    val watchStatsRepository: WatchStatsRepository = WatchStatsRepository(database.watchSessionDao(), appScope)
    val thumbnailLoader: ThumbnailLoader = ThumbnailLoader(appContext)
    val settingsRepository: SettingsRepository = SettingsRepository(appContext)
}
