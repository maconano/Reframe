package com.reframe.player.player

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.reframe.player.AppContainer
import com.reframe.player.data.model.FrameAnalysis
import com.reframe.player.data.model.LocalModelResult
import com.reframe.player.data.model.VideoItem
import com.reframe.player.data.model.WatchSession
import com.reframe.player.domain.EnhanceLevel
import com.reframe.player.domain.LayoutMode
import com.reframe.player.util.MediaAccess
import com.reframe.player.util.MediaPermissions
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class PlayerUiState(
    val video: VideoItem? = null,
    val queue: List<VideoItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val isEnded: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val speed: Float = 1f,
    val errorMessage: String? = null,
    val videoAspect: Float? = null,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

class PlayerViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
    private val application: Application,
) : ViewModel() {

    private var player: ExoPlayer = buildPlayer()

    private fun buildPlayer(): ExoPlayer = ExoPlayer.Builder(application).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true,
        )
        setHandleAudioBecomingNoisy(true)
        repeatMode = Player.REPEAT_MODE_OFF
    }

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /** Exposes the ExoPlayer instance to [AdaptivePlayerView]; the ViewModel keeps ownership. */
    fun playerForView(): Player = player

    private val _layoutMode = MutableStateFlow(container.settingsRepository.defaultLayoutMode.value)
    val layoutMode: StateFlow<LayoutMode> = _layoutMode.asStateFlow()

    /** Keys of all favourited ("collected") videos, shared with the library screen. */
    val favorites: StateFlow<Set<String>> = container.favoritesRepository.favorites

    /** Keys of videos hidden from the library and random play. */
    val excludedVideoKeys: StateFlow<Set<String>> = container.settingsRepository.excludedVideoKeys

    fun setVideoExcluded(key: String, excluded: Boolean) {
        container.settingsRepository.setVideoExcluded(key, excluded)
    }

    /** Flips the favourite state of the currently playing video and returns the new state. */
    fun toggleFavorite(): Boolean {
        val key = _uiState.value.video?.key ?: return false
        return container.favoritesRepository.toggle(key)
    }

    private val _rotationOverride = MutableStateFlow<Int?>(null)
    val rotationOverride: StateFlow<Int?> = _rotationOverride.asStateFlow()

    private val _analysis = MutableStateFlow<FrameAnalysis?>(null)
    val analysis: StateFlow<FrameAnalysis?> = _analysis.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(true)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _isReanalyzing = MutableStateFlow(false)
    val isReanalyzing: StateFlow<Boolean> = _isReanalyzing.asStateFlow()

    private val _doubleTapEnabled = MutableStateFlow(container.settingsRepository.doubleTapGestures.value)
    val doubleTapEnabled: StateFlow<Boolean> = _doubleTapEnabled.asStateFlow()

    private val _swipeEnabled = MutableStateFlow(container.settingsRepository.swipeGestures.value)
    val swipeEnabled: StateFlow<Boolean> = _swipeEnabled.asStateFlow()

    // ---------------------------------------------------------------------------------------------
    // On-device local models (quality enhancement + person follow)
    // ---------------------------------------------------------------------------------------------

    private val _localModelsEnabled = MutableStateFlow(container.settingsRepository.localModelsEnabled.value)
    val localModelsEnabled: StateFlow<Boolean> = _localModelsEnabled.asStateFlow()

    private val _enhanceEnabled = MutableStateFlow(container.settingsRepository.localEnhanceEnabled.value)
    val enhanceEnabled: StateFlow<Boolean> = _enhanceEnabled.asStateFlow()

    private val _enhanceLevel = MutableStateFlow(container.settingsRepository.localEnhanceLevel.value)
    val enhanceLevel: StateFlow<EnhanceLevel> = _enhanceLevel.asStateFlow()

    private val _followEnabled = MutableStateFlow(container.settingsRepository.localFollowEnabled.value)
    val followEnabled: StateFlow<Boolean> = _followEnabled.asStateFlow()

    private val _localResult = MutableStateFlow<LocalModelResult?>(null)
    val localResult: StateFlow<LocalModelResult?> = _localResult.asStateFlow()

    private val _localAnalyzing = MutableStateFlow(false)
    val localAnalyzing: StateFlow<Boolean> = _localAnalyzing.asStateFlow()

    /**
     * Incremented whenever the underlying ExoPlayer instance is replaced (see
     * [setSuperResolution]) so the player view can re-bind to the new instance.
     */
    private val _playerGeneration = MutableStateFlow(0)
    val playerGeneration: StateFlow<Int> = _playerGeneration.asStateFlow()

    private var superResolutionActive = false
    private var superResolutionLevel = EnhanceLevel.STANDARD

    /** True once the current player has started a stream (renderer enabled, video sink alive). */
    private var playerPrepared = false

    private var tickerJob: Job? = null
    private var analysisJob: Job? = null
    private var localAnalysisJob: Job? = null
    private var tickCount = 0
    private var released = false
    private var switchingItem = false
    private var lastRandomKey: String? = null

    // Watch-session tracking (persisted to the stats table while a video plays).
    private var sessionId: String? = null
    private var sessionVideo: VideoItem? = null
    private var sessionStartedAtMs = 0L
    private var sessionWatchedMs = 0L
    private var sessionLastTickAt = 0L
    private var sessionWasReframed = false
    private var sessionLayoutMode: LayoutMode = LayoutMode.SMART_FIT

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startTicker()
            } else {
                stopTicker()
                persistProgress()
                persistSession()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
                Player.STATE_READY -> {
                    val duration = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isEnded = false,
                            errorMessage = null,
                            durationMs = duration ?: it.durationMs,
                        )
                    }
                }
                Player.STATE_ENDED -> {
                    val duration = _uiState.value.durationMs
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            isEnded = true,
                            isPlaying = false,
                            positionMs = duration,
                        )
                    }
                    stopTicker()
                    persistSession()
                    _uiState.value.video?.let { video ->
                        container.progressRepository.saveAsync(video.key, duration, duration)
                    }
                }
                Player.STATE_IDLE -> _uiState.update { it.copy(isBuffering = false) }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                val aspect = videoSize.width * ratio / videoSize.height
                if (aspect.isFinite() && aspect > 0f) {
                    _uiState.update {
                        it.copy(
                            videoAspect = aspect,
                            sourceWidth = videoSize.width,
                            sourceHeight = videoSize.height,
                        )
                    }
                }
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _uiState.update { it.copy(speed = playbackParameters.speed) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = friendlyError(error),
                )
            }
        }
    }

    init {
        player.addListener(playerListener)
        viewModelScope.launch {
            // Keep the analysis in sync with Room (background analysis may finish after opening).
            container.analysisRepository.analyses.collect { map ->
                val key = _uiState.value.video?.key ?: return@collect
                map[key]?.let { _analysis.value = it }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.doubleTapGestures.collect { _doubleTapEnabled.value = it }
        }
        viewModelScope.launch {
            container.settingsRepository.swipeGestures.collect { _swipeEnabled.value = it }
        }
        viewModelScope.launch {
            container.settingsRepository.localModelsEnabled.collect { _localModelsEnabled.value = it }
        }
        viewModelScope.launch {
            container.settingsRepository.localEnhanceEnabled.collect { _enhanceEnabled.value = it }
        }
        viewModelScope.launch {
            container.settingsRepository.localEnhanceLevel.collect { _enhanceLevel.value = it }
        }
        viewModelScope.launch {
            container.settingsRepository.localFollowEnabled.collect { _followEnabled.value = it }
        }
        viewModelScope.launch {
            // Local-model results are written asynchronously by the repository; keep in sync.
            container.localModelsRepository.results.collect { map ->
                val key = _uiState.value.video?.key ?: return@collect
                _localResult.value = map[key]
            }
        }
        viewModelScope.launch {
            val key = savedStateHandle.get<String>(ARG_VIDEO_KEY).orEmpty()
            val includeDevice = MediaPermissions.accessLevel(application) != MediaAccess.NONE
            val library = container.libraryRepository.loadLibrary(includeDeviceVideos = includeDevice)
            val candidates = listOf(key, Uri.decode(key)).distinct()
            val excludedFolders = container.settingsRepository.excludedFolders.value
            val excludedKeys = container.settingsRepository.excludedVideoKeys.value
            val targetKey = candidates.firstOrNull { candidate -> library.any { it.key == candidate } }
            // The active player queue hides excluded folders / videos; a video that was opened
            // before being excluded stays playable so it is not kicked out mid-watch.
            val visibleLibrary = library.filter { item ->
                item.key == targetKey || (item.bucket !in excludedFolders && item.key !in excludedKeys)
            }
            val index = if (targetKey != null) visibleLibrary.indexOfFirst { it.key == targetKey } else -1
            if (index < 0) {
                _isAnalyzing.value = false
                _uiState.update {
                    it.copy(
                        queue = visibleLibrary,
                        isBuffering = false,
                        errorMessage = "This video is no longer available.",
                    )
                }
                return@launch
            }
            openItem(visibleLibrary, index)
        }
    }

    private suspend fun openItem(library: List<VideoItem>, index: Int) {
        persistProgress()
        endSession()
        val item = library[index]
        tickCount = 0
        _rotationOverride.value = null
        _analysis.value = container.analysisRepository.analyses.value[item.key]
        _isAnalyzing.value = _analysis.value == null
        localAnalysisJob?.cancel()
        _localAnalyzing.value = false
        val cachedLocal = container.localModelsRepository.results.value[item.key]
        _localResult.value = cachedLocal
        _uiState.update {
            it.copy(
                video = item,
                queue = library,
                currentIndex = index,
                isBuffering = true,
                isEnded = false,
                errorMessage = null,
                positionMs = 0L,
                durationMs = item.durationMs,
                videoAspect = null,
                sourceWidth = 0,
                sourceHeight = 0,
                hasNext = index < library.lastIndex,
                hasPrevious = index > 0,
            )
        }

        val saved = container.progressRepository.get(item.key)?.takeIf { it.isInProgress }?.positionMs ?: 0L
        if (saved > 0L) _uiState.update { it.copy(positionMs = saved) }

        // Quality enhancement is attached to a fresh player before prepare(). Media3's in-playback
        // effect reconfiguration can stall the GL pipeline (freezing the app), so whenever the
        // desired effect configuration differs from the previous video, the player is recreated.
        // Every video is enhanced to 4K output; only the master/enhance switches gate it.
        val wantEnhance = _localModelsEnabled.value && _enhanceEnabled.value
        val level = _enhanceLevel.value
        if (playerPrepared && (wantEnhance || superResolutionActive)) {
            replacePlayer()
        }
        superResolutionActive = wantEnhance
        superResolutionLevel = level
        if (wantEnhance && !playerPrepared) {
            applyEnhanceEffects(level)
        }

        switchingItem = true
        try {
            player.setMediaItem(MediaItem.fromUri(item.uri), saved)
            player.setPlaybackSpeed(_uiState.value.speed)
            player.prepare()
            player.playWhenReady = true
        } finally {
            switchingItem = false
        }
        playerPrepared = true

        // Person follow needs a tracked subject; when the feature is enabled and this video has
        // no usable track yet (never scanned, or a previous scan found nothing), analyze it in the
        // background so follow starts without extra taps.
        if (_localModelsEnabled.value && _followEnabled.value && cachedLocal?.hasTrack != true) {
            analyzeLocalModels()
        }

        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            val result = container.analysisRepository.analyze(item)
            if (_uiState.value.video?.key == item.key) {
                if (result != null) _analysis.value = result
                _isAnalyzing.value = false
            }
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        if (state.errorMessage != null) {
            retry()
            return
        }
        if (state.isEnded) {
            player.seekTo(0L)
            player.play()
            return
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun replay() {
        player.seekTo(0L)
        player.play()
    }

    fun retry() {
        val state = _uiState.value
        val video = state.video ?: return
        val resumeAt = state.positionMs.coerceAtLeast(0L)
        _uiState.update { it.copy(errorMessage = null, isBuffering = true) }
        player.setMediaItem(MediaItem.fromUri(video.uri), resumeAt)
        player.prepare()
        player.playWhenReady = true
    }

    fun seekTo(positionMs: Long) {
        val duration = _uiState.value.durationMs.takeIf { it > 0L } ?: player.duration
        val clamped = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        if (_uiState.value.isEnded && clamped < (_uiState.value.durationMs - 250L).coerceAtLeast(0L)) {
            _uiState.update { it.copy(isEnded = false) }
        }
        player.seekTo(clamped)
        _uiState.update { it.copy(positionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        val base = if (_uiState.value.isEnded) _uiState.value.durationMs else player.currentPosition.coerceAtLeast(0L)
        seekTo(base + deltaMs)
    }

    fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        _uiState.update { it.copy(speed = speed) }
    }

    /**
     * Fine-grained volume: multiplies the system media stream level by [volume] so the in-player
     * volume slider can move in 1 % steps even when the device only has ~15 stream steps.
     */
    fun setPlaybackVolume(volume: Float) {
        runCatching { player.volume = volume.coerceIn(0f, 1f) }
    }

    fun currentPlaybackVolume(): Float = runCatching { player.volume }.getOrDefault(1f)

    fun next() {
        val state = _uiState.value
        if (state.currentIndex < state.queue.lastIndex) {
            viewModelScope.launch { openItem(state.queue, state.currentIndex + 1) }
        }
    }

    fun previous() {
        val state = _uiState.value
        if (state.currentIndex > 0) {
            viewModelScope.launch { openItem(state.queue, state.currentIndex - 1) }
        }
    }

    /** Jumps to a random other video in the library, preferring real videos over demo clips. */
    fun playRandom() {
        val state = _uiState.value
        val queue = state.queue
        if (queue.isEmpty()) return
        val currentKey = state.video?.key
        val real = queue.filterNot { it.isSample }
        val base = if (real.size > 1) real else queue
        val others = base.filter { it.key != currentKey }.ifEmpty { base }
        val fresh = others.filter { it.key != lastRandomKey }.ifEmpty { others }
        val pick = fresh.random()
        lastRandomKey = pick.key
        val index = queue.indexOfFirst { it.key == pick.key }
        if (index >= 0 && index != state.currentIndex) {
            viewModelScope.launch { openItem(queue, index) }
        }
    }

    fun setLayoutMode(mode: LayoutMode) {
        _layoutMode.value = mode
    }

    fun setRotationOverride(degrees: Int?) {
        _rotationOverride.value = degrees
    }

    fun reanalyze() {
        val video = _uiState.value.video ?: return
        if (_isReanalyzing.value) return
        _isReanalyzing.value = true
        viewModelScope.launch {
            val result = container.analysisRepository.reanalyze(video)
            if (_uiState.value.video?.key == video.key) {
                if (result != null) _analysis.value = result
                _isAnalyzing.value = false
            }
            _isReanalyzing.value = false
        }
    }

    // ---------------------------------------------------------------------------------------------
    // On-device local models
    // ---------------------------------------------------------------------------------------------

    fun setLocalModelsEnabled(enabled: Boolean) {
        container.settingsRepository.setLocalModelsEnabled(enabled)
    }

    fun setEnhanceEnabled(enabled: Boolean) {
        container.settingsRepository.setLocalEnhanceEnabled(enabled)
    }

    fun setFollowEnabled(enabled: Boolean) {
        container.settingsRepository.setLocalFollowEnabled(enabled)
    }

    fun setEnhanceLevel(level: EnhanceLevel) {
        container.settingsRepository.setLocalEnhanceLevel(level)
    }

    /**
     * Enables/disables the GPU super-resolution effect (at [level]) for the current video.
     * Must be called on the main thread (ExoPlayer applies video effects on its application
     * thread).
     */
    fun setSuperResolution(enabled: Boolean, level: EnhanceLevel = _enhanceLevel.value) {
        if (enabled == superResolutionActive && (!enabled || level == superResolutionLevel)) return
        superResolutionActive = enabled
        superResolutionLevel = level
        val state = _uiState.value
        val video = state.video ?: return
        if (!playerPrepared) {
            // The player has not started rendering yet: attaching effects before prepare() is safe.
            if (enabled) applyEnhanceEffects(level)
            return
        }
        // Never swap effects on a live video sink: Media3 reconfigures the GL pipeline in place,
        // which can stall the renderer and freeze the whole app. Rebuild the player with the new
        // effect list instead and resume from the same position.
        val position = runCatching { player.currentPosition }.getOrDefault(state.positionMs).coerceAtLeast(0L)
        val playWhenReady = runCatching { player.playWhenReady }.getOrDefault(state.isPlaying)
        val speed = state.speed
        replacePlayer()
        if (enabled) applyEnhanceEffects(level)
        switchingItem = true
        try {
            player.setMediaItem(MediaItem.fromUri(video.uri), position)
            player.setPlaybackSpeed(speed)
            player.prepare()
            player.playWhenReady = playWhenReady
        } finally {
            switchingItem = false
        }
        playerPrepared = true
        _uiState.update { it.copy(isBuffering = true, isEnded = false, errorMessage = null) }
    }

    /** Attaches the enhancement effects to the current player. Only safe before prepare(). */
    private fun applyEnhanceEffects(level: EnhanceLevel) {
        // The detail radii are calibrated against the physical screen so the enhancement is
        // visible after the 4K pipeline frame is scaled down to the display.
        val metrics = application.resources.displayMetrics
        val config = application.resources.configuration
        val screenLong = maxOf(
            maxOf(metrics.widthPixels, metrics.heightPixels),
            maxOf(
                (config.screenWidthDp * metrics.density).toInt(),
                (config.screenHeightDp * metrics.density).toInt(),
            ),
        )
        runCatching { player.setVideoEffects(SuperResolutionEffect.build(level, screenLong)) }
            .onFailure { Log.w("PlayerViewModel", "Failed to attach enhancement effects", it) }
    }

    /** Swaps in a brand-new ExoPlayer (effects must be attached before the next prepare()). */
    private fun replacePlayer() {
        val old = player
        old.removeListener(playerListener)
        val next = buildPlayer()
        next.addListener(playerListener)
        player = next
        playerPrepared = false
        _playerGeneration.value += 1
        runCatching { old.release() }
    }

    /**
     * Runs both local models (quality-enhancement check + person-follow tracking) for the current
     * video on demand. Results land in Room and flow back through [localResult].
     */
    fun analyzeLocalModels() {
        val video = _uiState.value.video ?: return
        if (_localAnalyzing.value) return
        _localAnalyzing.value = true
        localAnalysisJob?.cancel()
        localAnalysisJob = viewModelScope.launch {
            try {
                container.localModelsRepository.analyzeEnhancement(video)?.let { result ->
                    if (_uiState.value.video?.key == video.key) _localResult.value = result
                }
                container.localModelsRepository.analyzeTrack(video)?.let { result ->
                    if (_uiState.value.video?.key == video.key) _localResult.value = result
                }
            } finally {
                if (_uiState.value.video?.key == video.key) _localAnalyzing.value = false
            }
        }
    }

    /** Called when the player screen is disposed, so the resume position is never lost. */
    fun onLeaving() {
        persistProgress()
        persistSession()
    }

    // ---------------------------------------------------------------------------------------------
    // Watch-session tracking
    // ---------------------------------------------------------------------------------------------

    /**
     * Adds the time elapsed since the previous ticker tick to the current session. Called from the
     * 250 ms ticker, which only runs while the player is actually playing.
     */
    private fun accumulateWatchTime() {
        val video = _uiState.value.video ?: return
        val now = SystemClock.elapsedRealtime()
        if (sessionId == null) {
            sessionId = UUID.randomUUID().toString()
            sessionVideo = video
            sessionStartedAtMs = System.currentTimeMillis()
            sessionWatchedMs = 0L
            sessionWasReframed = _analysis.value?.metrics?.isReframable == true
            sessionLayoutMode = _layoutMode.value
            sessionLastTickAt = now
            return
        }
        val last = sessionLastTickAt
        sessionLastTickAt = now
        if (last > 0L) {
            // Clamp the delta so a paused or stalled ticker never books a long gap as watch time.
            sessionWatchedMs += (now - last).coerceIn(0L, MAX_TICK_DELTA_MS)
        }
    }

    /** Upserts the running session once it has been watched long enough to count. */
    private fun persistSession() {
        val id = sessionId ?: return
        val video = sessionVideo ?: return
        if (sessionWatchedMs < MIN_SESSION_WATCH_MS) return
        if (_uiState.value.video?.key == video.key) {
            // Analysis may finish after playback started; refresh the reframed flag and layout.
            if (_analysis.value?.metrics?.isReframable == true) sessionWasReframed = true
            sessionLayoutMode = _layoutMode.value
        }
        container.watchStatsRepository.saveAsync(
            WatchSession(
                id = id,
                videoKey = video.key,
                videoTitle = video.title,
                startedAtMs = sessionStartedAtMs,
                endedAtMs = System.currentTimeMillis(),
                watchedMs = sessionWatchedMs,
                videoDurationMs = _uiState.value.durationMs.takeIf { it > 0L } ?: video.durationMs,
                wasReframed = sessionWasReframed,
                layoutMode = sessionLayoutMode.name,
            ),
        )
    }

    /** Persists the current session (if it qualifies) and starts a clean slate for the next video. */
    private fun endSession() {
        persistSession()
        sessionId = null
        sessionVideo = null
        sessionStartedAtMs = 0L
        sessionWatchedMs = 0L
        sessionLastTickAt = 0L
        sessionWasReframed = false
    }

    private fun persistProgress() {
        if (switchingItem) return
        val state = _uiState.value
        val video = state.video ?: return
        val position = if (released) state.positionMs else runCatching { player.currentPosition }.getOrDefault(state.positionMs)
        val duration = state.durationMs.takeIf { it > 0L } ?: state.video.durationMs
        if (duration > 0L) {
            container.progressRepository.saveAsync(video.key, position, duration)
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        sessionLastTickAt = SystemClock.elapsedRealtime()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val position = runCatching { player.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
                val playerDuration = runCatching { player.duration }.getOrDefault(C.TIME_UNSET)
                val duration = _uiState.value.durationMs.takeIf { it > 0L }
                    ?: playerDuration.takeIf { it > 0L && it != C.TIME_UNSET }
                    ?: 0L
                _uiState.update { it.copy(positionMs = position, durationMs = duration) }
                accumulateWatchTime()
                tickCount++
                if (tickCount % 20 == 0) {
                    persistProgress()
                    persistSession()
                }
                delay(250L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun friendlyError(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        -> "This video can't be opened. It may have been moved or deleted."
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        -> "This video format isn't supported on this device."
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "The video source is unavailable."
        else -> "Couldn't play this video. Tap to try again."
    }

    override fun onCleared() {
        persistProgress()
        persistSession()
        released = true
        stopTicker()
        player.removeListener(playerListener)
        player.release()
        super.onCleared()
    }

    companion object {
        const val ARG_VIDEO_KEY = "videoKey"

        /** Playback shorter than this is treated as a peek and not recorded in the stats. */
        private const val MIN_SESSION_WATCH_MS = 2_000L
        private const val MAX_TICK_DELTA_MS = 1_500L
    }
}
