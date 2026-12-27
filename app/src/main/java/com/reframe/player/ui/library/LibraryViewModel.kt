package com.reframe.player.ui.library

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.reframe.player.AppContainer
import com.reframe.player.data.ThemeMode
import com.reframe.player.data.model.FrameAnalysis
import com.reframe.player.data.model.LocalModelResult
import com.reframe.player.data.model.PlaybackProgress
import com.reframe.player.data.model.VideoItem
import com.reframe.player.domain.EnhanceLevel
import com.reframe.player.domain.FrameMetrics
import com.reframe.player.domain.LayoutMode
import com.reframe.player.ui.i18n.AppLanguage
import com.reframe.player.ui.i18n.trc
import com.reframe.player.util.MediaAccess
import com.reframe.player.util.MediaPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LibraryFilter(val label: String) {
    ALL("All"),
    FAVORITE("Favorites"),
    SMART("Reframed"),
    ENHANCE("Enhance"),
    FOLLOW("Follow"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
    DEMO("Demo clips"),
}

enum class LibrarySort(val label: String) {
    RECENT("Recently added"),
    NAME("Name"),
    FOLDER("By folder"),
    DURATION("Longest first"),
    SIZE("Largest first"),
}

/** How the video list is laid out: a multi-column grid or a single-column list. */
enum class LibraryViewMode(val id: String) {
    GRID("grid"),
    LIST("list");

    companion object {
        fun fromId(id: String?): LibraryViewMode = entries.firstOrNull { it.id == id } ?: GRID
    }
}

@Immutable
data class LibraryVideo(
    val item: VideoItem,
    val analysis: FrameAnalysis?,
    val progress: PlaybackProgress?,
    val isScanning: Boolean = false,
    /** Quality enhancement applies to every video (all clips are upscaled to 4K). */
    val enhanceEligible: Boolean = true,
    /** True when the person-follow model found a trackable subject in this video. */
    val followReady: Boolean = false,
    /** True when the user favourited ("collected") this video from the player. */
    val isFavorite: Boolean = false,
) {
    val metrics: FrameMetrics? get() = analysis?.metrics
    val isReframable: Boolean get() = analysis?.metrics?.isReframable == true
    val isAnalyzed: Boolean get() = analysis != null
    val badge: String? get() = analysis?.metrics?.takeIf { it.isReframable }?.badge
}

@Immutable
data class FolderCount(
    val name: String,
    val count: Int,
    /** True when the whole folder is hidden from the library and random play. */
    val excluded: Boolean = false,
)

/** A titled group of videos on the Videos page (month, letter, length or size bucket). */
@Immutable
data class VideoSection(val title: String, val videos: List<LibraryVideo>)

@Immutable
data class LibraryUiState(
    val isLoading: Boolean = true,
    val access: MediaAccess = MediaAccess.NONE,
    val videos: List<LibraryVideo> = emptyList(),
    val visibleVideos: List<LibraryVideo> = emptyList(),
    /** Videos individually hidden from the library, listed in Settings so they can be restored. */
    val excludedVideos: List<LibraryVideo> = emptyList(),
    val sections: List<VideoSection> = emptyList(),
    val continueWatching: List<LibraryVideo> = emptyList(),
    val folders: List<FolderCount> = emptyList(),
    val filter: LibraryFilter = LibraryFilter.ALL,
    val sort: LibrarySort = LibrarySort.RECENT,
    val folder: String? = null,
    val query: String = "",
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val excludedFolders: Set<String> = emptySet(),
    val excludedVideoKeys: Set<String> = emptySet(),
    val isImporting: Boolean = false,
    val message: String? = null,
    val scanTotal: Int = 0,
    val scanDone: Int = 0,
    val isScanning: Boolean = false,
    val autoScanNew: Boolean = true,
    val defaultLayoutMode: LayoutMode = LayoutMode.SMART_FIT,
    val welcomeTipVisible: Boolean = true,
    val themeId: String = "ember",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val doubleTapGestures: Boolean = true,
    val swipeGestures: Boolean = true,
    val localModelsEnabled: Boolean = false,
    val enhanceEnabled: Boolean = true,
    val enhanceLevel: EnhanceLevel = EnhanceLevel.STANDARD,
    val followEnabled: Boolean = true,
    val enhanceScanning: Boolean = false,
    val enhanceScanDone: Int = 0,
    val enhanceScanTotal: Int = 0,
    val enhanceScannedCount: Int = 0,
    val trackScanning: Boolean = false,
    val trackScanDone: Int = 0,
    val trackScanTotal: Int = 0,
    val trackScannedCount: Int = 0,
) {
    val realVideoCount: Int get() = videos.count { !it.item.isSample }
    val hasRealVideos: Boolean get() = realVideoCount > 0
    val sampleVideos: List<LibraryVideo> get() = videos.filter { it.item.isSample }
    val reframedVideos: List<LibraryVideo>
        get() = videos.filter { it.isReframable && !it.item.isSample }.take(12)
    val reframableCount: Int get() = videos.count { it.isReframable && !it.item.isSample }
    val analyzedCount: Int get() = videos.count { !it.item.isSample && it.isAnalyzed }
    val unscannedCount: Int get() = videos.count { !it.item.isSample && !it.isAnalyzed }
    val unsupportedCount: Int get() = videos.count { !it.item.isSample && it.analysis?.failed == true }
    val unsupportedVideos: List<LibraryVideo>
        get() = videos.filter { !it.item.isSample && it.analysis?.failed == true }

    /** Folders that are not hidden, used by the folder picker on the Videos page. */
    val activeFolders: List<FolderCount> get() = folders.filter { !it.excluded }
}

class LibraryViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var library: List<VideoItem> = emptyList()
    private var analyses: Map<String, FrameAnalysis> = emptyMap()
    private var progressMap: Map<String, PlaybackProgress> = emptyMap()
    private var localResults: Map<String, LocalModelResult> = emptyMap()
    private var favorites: Set<String> = emptySet()
    private var activeKeys: Set<String> = emptySet()

    /** Keys that make up the scan currently shown in the UI (auto pass or a manual full scan). */
    private var scanSessionKeys: Set<String> = emptySet()

    /** Newly discovered videos waiting for the current scan to finish before they are analyzed. */
    private var pendingAutoKeys: Set<String> = emptySet()

    private var lastRandomKey: String? = null
    private var refreshDebounceJob: Job? = null
    private var refreshInFlight = false


    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            scheduleRefresh()
        }
    }

    init {
        runCatching {
            getApplication<Application>().contentResolver.registerContentObserver(
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
                true,
                mediaObserver,
            )
        }
        viewModelScope.launch {
            container.analysisRepository.analyses.collect { map ->
                analyses = map
                scheduleRecompute()
            }
        }
        viewModelScope.launch {
            container.analysisRepository.activeKeys.collect { keys ->
                onActiveKeysChanged(keys)
            }
        }
        viewModelScope.launch {
            container.progressRepository.progress.collect { map ->
                progressMap = map
                scheduleRecompute()
            }
        }
        viewModelScope.launch {
            container.settingsRepository.autoScanNew.collect { enabled ->
                _uiState.update { it.copy(autoScanNew = enabled) }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.defaultLayoutMode.collect { mode ->
                _uiState.update { it.copy(defaultLayoutMode = mode) }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.welcomeTipVisible.collect { visible ->
                _uiState.update { it.copy(welcomeTipVisible = visible) }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.themeId.collect { id ->
                _uiState.update { it.copy(themeId = id) }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.doubleTapGestures.collect { enabled ->
                _uiState.update { it.copy(doubleTapGestures = enabled) }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.swipeGestures.collect { enabled ->
                _uiState.update { it.copy(swipeGestures = enabled) }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.themeMode.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.language.collect { language ->
                _uiState.update { it.copy(language = language) }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.localModelsEnabled.collect { enabled ->
                _uiState.update { it.copy(localModelsEnabled = enabled) }
                reconcileFilter()
            }
        }
        viewModelScope.launch {
            container.settingsRepository.localEnhanceEnabled.collect { enabled ->
                _uiState.update { it.copy(enhanceEnabled = enabled) }
                reconcileFilter()
            }
        }
        viewModelScope.launch {
            container.settingsRepository.localEnhanceLevel.collect { level ->
                _uiState.update { it.copy(enhanceLevel = level) }
            }
        }
        viewModelScope.launch {
            container.settingsRepository.localFollowEnabled.collect { enabled ->
                _uiState.update { it.copy(followEnabled = enabled) }
                reconcileFilter()
            }
        }
        viewModelScope.launch {
            container.localModelsRepository.enhanceScan.collect { scan ->
                _uiState.update {
                    it.copy(
                        enhanceScanning = scan.scanning,
                        enhanceScanDone = scan.done,
                        enhanceScanTotal = scan.total,
                    )
                }
            }
        }
        viewModelScope.launch {
            container.localModelsRepository.trackScan.collect { scan ->
                _uiState.update {
                    it.copy(
                        trackScanning = scan.scanning,
                        trackScanDone = scan.done,
                        trackScanTotal = scan.total,
                    )
                }
            }
        }
        viewModelScope.launch {
            container.localModelsRepository.results.collect { map ->
                localResults = map
                updateLocalModelCounts(map)
                scheduleRecompute()
            }
        }
        viewModelScope.launch {
            container.favoritesRepository.favorites.collect { keys ->
                favorites = keys
                scheduleRecompute()
            }
        }
        viewModelScope.launch {
            container.settingsRepository.excludedFolders.collect { folders ->
                _uiState.update { it.copy(excludedFolders = folders) }
                scheduleRecompute()
            }
        }
        viewModelScope.launch {
            container.settingsRepository.excludedVideoKeys.collect { keys ->
                _uiState.update { it.copy(excludedVideoKeys = keys) }
                scheduleRecompute()
            }
        }
        viewModelScope.launch {
            container.settingsRepository.libraryViewMode.collect { mode ->
                _uiState.update { it.copy(viewMode = mode) }
            }
        }
        // Show the last known library right away after a cold start (process was killed in the
        // background); refresh() then re-reads MediaStore / local files in the background and
        // updates the same list without ever dropping back to an empty loading screen.
        val cached = runCatching { container.libraryRepository.peekCachedLibrary() }.getOrDefault(emptyList())
        if (cached.isNotEmpty()) {
            library = cached
            recompute()
        }
        refresh()
    }

    override fun onCleared() {
        runCatching {
            getApplication<Application>().contentResolver.unregisterContentObserver(mediaObserver)
        }
        super.onCleared()
    }

    /** Re-checks MediaStore access and picks up videos added since the last load. */
    fun onResume() {
        refresh()
    }

    /** Reloads samples, imports and MediaStore videos, then runs the automatic scan policy. */
    fun refresh() {
        if (refreshInFlight) return
        refreshInFlight = true
        viewModelScope.launch {
            try {
                if (library.isEmpty()) _uiState.update { it.copy(isLoading = true) }
                val access = MediaPermissions.accessLevel(getApplication())
                val loaded = container.libraryRepository.loadLibrary(includeDeviceVideos = access != MediaAccess.NONE)
                val previousKeys = library.map { it.key }.toSet()
                val hadLibrary = library.isNotEmpty()
                library = loaded
                val newVideos = if (!hadLibrary) emptyList() else {
                    loaded.filter { !it.isSample && it.key !in previousKeys }
                }
                _uiState.update { it.copy(access = access) }
                updateLocalModelCounts(container.localModelsRepository.results.value)
                recompute()
                maybeAutoScan(loaded, newVideos, firstLoad = !hadLibrary)
            } finally {
                refreshInFlight = false
            }
        }
    }

    /** Library items that are not hidden by a folder or per-video exclusion. */
    private fun activeLibrary(): List<VideoItem> {
        val excludedFolders = container.settingsRepository.excludedFolders.value
        val excludedKeys = container.settingsRepository.excludedVideoKeys.value
        return library.filterNot { it.bucket in excludedFolders || it.key in excludedKeys }
    }

    private fun scheduleRefresh() {
        refreshDebounceJob?.cancel()
        refreshDebounceJob = viewModelScope.launch {
            delay(600)
            refresh()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Scanning
    // ---------------------------------------------------------------------------------------------

    /**
     * Automatic pass: bundled demos, the most recent [AUTO_ANALYZE_LIMIT] videos and — when the
     * "auto-scan new videos" setting is on — anything added since the previous load. The rest of
     * the library is analyzed on demand when opened or when the user taps "Analyze all".
     */
    private fun maybeAutoScan(loaded: List<VideoItem>, newVideos: List<VideoItem>, firstLoad: Boolean) {
        val known = analyses
        val autoScanNew = container.settingsRepository.autoScanNew.value
        val samples = loaded.filter { it.isSample }
        val recent = loaded.filterNot { it.isSample }
            .sortedByDescending { it.dateAddedMs }
            .take(AUTO_ANALYZE_LIMIT)
        val recentTargets = (samples + recent).filter { it.key !in known }
        val newTargets = if (firstLoad || !autoScanNew) emptyList() else newVideos.filter { it.key !in known }

        val scanRunning = activeKeys.any { it in scanSessionKeys }
        if (scanRunning) {
            if (newTargets.isNotEmpty()) pendingAutoKeys = pendingAutoKeys + newTargets.map { it.key }
            return
        }
        val targets = (newTargets + recentTargets).distinctBy { it.key }
        if (targets.isNotEmpty()) startScan(targets)
    }

    private fun startScan(targets: List<VideoItem>) {
        scanSessionKeys = targets.map { it.key }.toSet()
        container.analysisRepository.startScan(targets)
        activeKeys = container.analysisRepository.activeKeys.value
        recompute()
    }

    /** User-triggered scan of every video that has not been analyzed yet. */
    fun analyzeAll() {
        val targets = activeLibrary().filter { it.key !in analyses }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(message = trc("Every video has already been scanned", "所有视频都已扫描完成")) }
            return
        }
        pendingAutoKeys = emptySet()
        startScan(targets)
    }

    /** Stops the running scan; videos already being analyzed still finish in the background. */
    fun cancelScan() {
        container.analysisRepository.cancelScan()
        scanSessionKeys = emptySet()
        pendingAutoKeys = emptySet()
        activeKeys = container.analysisRepository.activeKeys.value
        recompute()
    }

    /** Deletes every cached analysis result so videos can be scanned again from scratch. */
    fun clearAnalyses() {
        container.analysisRepository.cancelScan()
        scanSessionKeys = emptySet()
        pendingAutoKeys = emptySet()
        viewModelScope.launch {
            container.analysisRepository.clearAll()
            _uiState.update { it.copy(message = trc("Analysis data cleared", "分析数据已清除")) }
            recompute()
        }
    }

    private fun onActiveKeysChanged(keys: Set<String>) {
        activeKeys = keys
        val sessionActive = keys.any { it in scanSessionKeys }
        if (!sessionActive && scanSessionKeys.isNotEmpty()) {
            scanSessionKeys = emptySet()
        }
        if (keys.isEmpty() && pendingAutoKeys.isNotEmpty()) {
            val pending = pendingAutoKeys
            pendingAutoKeys = emptySet()
            val targets = library.filter { it.key in pending && it.key !in analyses }
            if (targets.isNotEmpty()) {
                scanSessionKeys = targets.map { it.key }.toSet()
                container.analysisRepository.startScan(targets)
            }
        }
        scheduleRecompute()
    }

    // ---------------------------------------------------------------------------------------------
    // Library actions
    // ---------------------------------------------------------------------------------------------

    /** True when [filter] is currently offered in the filter row for the given switches. */
    private fun isFilterAvailable(filter: LibraryFilter, state: LibraryUiState): Boolean = when (filter) {
        LibraryFilter.ENHANCE -> false
        LibraryFilter.FOLLOW -> state.localModelsEnabled
        else -> true
    }

    /** Falls back to "All" when the active filter is hidden by a Settings switch being turned off. */
    private fun reconcileFilter() {
        val state = _uiState.value
        if (!isFilterAvailable(state.filter, state)) {
            _uiState.update { it.copy(filter = LibraryFilter.ALL) }
            recompute()
        }
    }

    fun setFilter(filter: LibraryFilter) {
        val state = _uiState.value
        if (!isFilterAvailable(filter, state)) return
        if (state.filter == filter) return
        _uiState.update { it.copy(filter = filter) }
        recompute()
    }

    fun setSort(sort: LibrarySort) {
        if (_uiState.value.sort == sort) return
        _uiState.update { it.copy(sort = sort) }
        recompute()
    }

    fun setFolder(folder: String?) {
        if (_uiState.value.folder == folder) return
        _uiState.update { it.copy(folder = folder) }
        recompute()
    }

    fun setViewMode(mode: LibraryViewMode) {
        container.settingsRepository.setLibraryViewMode(mode)
    }

    fun setFolderExcluded(folder: String, excluded: Boolean) {
        container.settingsRepository.setFolderExcluded(folder, excluded)
        // A folder that gets hidden must not stay selected as the active folder filter.
        if (excluded && _uiState.value.folder == folder) {
            _uiState.update { it.copy(folder = null) }
        }
    }

    fun setVideoExcluded(key: String, excluded: Boolean) {
        container.settingsRepository.setVideoExcluded(key, excluded)
    }

    fun setQuery(query: String) {
        if (_uiState.value.query == query) return
        _uiState.update { it.copy(query = query) }
        recompute()
    }

    fun resetFilters() {
        _uiState.update { it.copy(query = "", filter = LibraryFilter.ALL, folder = null) }
        recompute()
    }

    /** Picks a random video for the "I'm feeling lucky" button, avoiding an immediate repeat. */
    fun randomVideo(): VideoItem? {
        if (library.isEmpty()) return null
        val excludedFolders = container.settingsRepository.excludedFolders.value
        val excludedKeys = container.settingsRepository.excludedVideoKeys.value
        val allowed = library.filterNot { it.bucket in excludedFolders || it.key in excludedKeys }
        if (allowed.isEmpty()) return null
        val real = allowed.filterNot { it.isSample }
        val pool = if (real.isNotEmpty()) real else allowed
        if (pool.size == 1) return pool.first()
        val candidates = pool.filter { it.key != lastRandomKey }.ifEmpty { pool }
        return candidates.random().also { lastRandomKey = it.key }
    }

    fun importVideo(uri: Uri) {
        if (_uiState.value.isImporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            val imported = withContext(Dispatchers.IO) { container.libraryRepository.importVideo(uri) }
            _uiState.update {
                it.copy(
                    isImporting = false,
                    message = if (imported != null) {
                        trc("Added \"${imported.title}\" to your library", "已将“${imported.title}”添加到视频库")
                    } else {
                        trc("Couldn't import that file. Try another video.", "无法导入该文件，请换一个视频试试。")
                    },
                )
            }
            if (imported != null) refresh()
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun setAutoScanNew(enabled: Boolean) {
        container.settingsRepository.setAutoScanNew(enabled)
    }

    fun setDefaultLayoutMode(mode: LayoutMode) {
        container.settingsRepository.setDefaultLayoutMode(mode)
    }

    /** Hides the first-run welcome tip on Home; it stays hidden until re-enabled in Settings. */
    fun dismissWelcomeTip() {
        container.settingsRepository.dismissWelcomeTip()
    }

    /** Brings the first-run welcome tip back (Settings → About → Show welcome tip again). */
    fun resetWelcomeTip() {
        container.settingsRepository.showWelcomeTip()
    }

    fun setThemeId(id: String) {
        container.settingsRepository.setThemeId(id)
    }

    // ---------------------------------------------------------------------------------------------
    // Local models (quality enhancement + person follow)
    // ---------------------------------------------------------------------------------------------

    private fun updateLocalModelCounts(map: Map<String, LocalModelResult>) {
        val realKeys = library.filter { !it.isSample }.map { it.key }
        val enhanceCount = realKeys.count { map[it]?.enhancementScanned == true }
        val trackCount = realKeys.count { map[it]?.trackScanned == true }
        _uiState.update {
            it.copy(enhanceScannedCount = enhanceCount, trackScannedCount = trackCount)
        }
    }

    fun setLocalModelsEnabled(enabled: Boolean) {
        container.settingsRepository.setLocalModelsEnabled(enabled)
    }

    fun setEnhanceEnabled(enabled: Boolean) {
        container.settingsRepository.setLocalEnhanceEnabled(enabled)
    }

    fun setEnhanceLevel(level: EnhanceLevel) {
        container.settingsRepository.setLocalEnhanceLevel(level)
    }

    fun setFollowEnabled(enabled: Boolean) {
        container.settingsRepository.setLocalFollowEnabled(enabled)
    }

    /** Scans the whole library with the quality-enhancement model. */
    fun scanEnhanceAll() {
        val queued = container.localModelsRepository.startEnhancementScan(activeLibrary())
        if (queued == 0) {
            _uiState.update {
                it.copy(message = trc("Every video has been analyzed by the enhancement model", "所有视频都已完成画质增强分析"))
            }
        }
    }

    fun cancelEnhanceScan() {
        container.localModelsRepository.cancelEnhancementScan()
    }

    /** Scans the whole library with the person-follow model. */
    fun scanTrackAll() {
        val queued = container.localModelsRepository.startTrackScan(activeLibrary())
        if (queued == 0) {
            _uiState.update {
                it.copy(message = trc("Every video has been analyzed by the person follow model", "所有视频都已完成人物跟随分析"))
            }
        }
    }

    fun cancelTrackScan() {
        container.localModelsRepository.cancelTrackScan()
    }

    fun clearLocalModels() {
        viewModelScope.launch {
            container.localModelsRepository.clearAll()
            _uiState.update { it.copy(message = trc("Enhancement data cleared", "增强数据已清除")) }
        }
    }

    fun setDoubleTapGestures(enabled: Boolean) {
        container.settingsRepository.setDoubleTapGestures(enabled)
    }

    fun setSwipeGestures(enabled: Boolean) {
        container.settingsRepository.setSwipeGestures(enabled)
    }

    fun setThemeMode(mode: ThemeMode) {
        container.settingsRepository.setThemeMode(mode)
    }

    fun setLanguage(language: AppLanguage) {
        container.settingsRepository.setLanguage(language)
    }

    // ---------------------------------------------------------------------------------------------
    // State derivation
    // ---------------------------------------------------------------------------------------------

    private data class DerivedState(
        val all: List<LibraryVideo>,
        val visible: List<LibraryVideo>,
        val excludedVideos: List<LibraryVideo>,
        val sections: List<VideoSection>,
        val continueWatching: List<LibraryVideo>,
        val folders: List<FolderCount>,
        val scanTotal: Int,
        val scanDone: Int,
        val isScanning: Boolean,
    )

    private var recomputeJob: Job? = null
    private var recomputeScheduled = false

    /**
     * Coalesces bursts of database/scan updates into one recomputation. While a scan runs the
     * analysis table emits once per finished video; batching keeps the main thread free for input
     * and animations.
     */
    private fun scheduleRecompute() {
        if (recomputeScheduled) return
        recomputeScheduled = true
        viewModelScope.launch {
            delay(RECOMPUTE_COALESCE_MS)
            recomputeScheduled = false
            recompute()
        }
    }

    /**
     * Rebuilds every derived list off the main thread from a consistent snapshot, then publishes
     * the result in one state update. A newer request cancels an older one so stale results are
     * never applied.
     */
    private fun recompute() {
        recomputeJob?.cancel()
        val snapshot = _uiState.value
        val lib = library
        val analysisMap = analyses
        val progress = progressMap
        val active = activeKeys
        val sessionKeys = scanSessionKeys
        val models = localResults
        val favoritesSnapshot = favorites
        recomputeJob = viewModelScope.launch {
            val derived = withContext(Dispatchers.Default) {
                derive(snapshot, lib, analysisMap, progress, active, sessionKeys, models, favoritesSnapshot)
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    videos = derived.all,
                    visibleVideos = derived.visible,
                    excludedVideos = derived.excludedVideos,
                    sections = derived.sections,
                    continueWatching = derived.continueWatching,
                    folders = derived.folders,
                    scanTotal = derived.scanTotal,
                    scanDone = derived.scanDone,
                    isScanning = derived.isScanning,
                )
            }
        }
    }

    private fun derive(
        state: LibraryUiState,
        lib: List<VideoItem>,
        analysisMap: Map<String, FrameAnalysis>,
        progress: Map<String, PlaybackProgress>,
        active: Set<String>,
        sessionKeys: Set<String>,
        localResults: Map<String, LocalModelResult>,
        favorites: Set<String>,
    ): DerivedState {
        val excludedFolders = state.excludedFolders
        val excludedKeys = state.excludedVideoKeys
        val all = lib.map { item ->
            val model = localResults[item.key]
            LibraryVideo(
                item = item,
                analysis = analysisMap[item.key],
                progress = progress[item.key],
                isScanning = item.key in active,
                // Quality enhancement applies to every video: playback upscales all clips to 4K.
                enhanceEligible = true,
                followReady = model?.hasTrack == true,
                isFavorite = item.key in favorites,
            )
        }
        // Hidden folders and individually excluded videos disappear from the list, the Home
        // shelves and random play.
        val allowed = all.filterNot { video ->
            video.item.bucket in excludedFolders || video.item.key in excludedKeys
        }
        val query = state.query.trim()
        val filtered = allowed.asSequence()
            .filter { video -> state.folder == null || video.item.bucket == state.folder }
            .filter { video ->
                when (state.filter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.FAVORITE -> video.isFavorite
                    LibraryFilter.SMART -> video.isReframable
                    LibraryFilter.ENHANCE -> video.enhanceEligible
                    LibraryFilter.FOLLOW -> video.followReady
                    LibraryFilter.PORTRAIT -> video.item.isPortrait
                    LibraryFilter.LANDSCAPE -> !video.item.isPortrait
                    LibraryFilter.DEMO -> video.item.isSample
                }
            }
            .filter { video ->
                query.isEmpty() ||
                    video.item.title.contains(query, ignoreCase = true) ||
                    video.item.bucket.contains(query, ignoreCase = true)
            }
            .toList()

        val sorted = when (state.sort) {
            LibrarySort.RECENT -> filtered.sortedByDescending { it.item.dateAddedMs }
            LibrarySort.NAME -> filtered.sortedBy { it.item.title.lowercase() }
            LibrarySort.FOLDER -> filtered.sortedWith(
                compareBy<LibraryVideo> { it.item.bucket.lowercase() }
                    .thenByDescending { it.item.dateAddedMs },
            )
            LibrarySort.DURATION -> filtered.sortedByDescending { it.item.durationMs }
            LibrarySort.SIZE -> filtered.sortedByDescending { it.item.sizeBytes }
        }

        val continueWatching = allowed
            .filter { !it.item.isSample && it.progress?.isInProgress == true }
            .sortedByDescending { it.progress?.updatedAtMs ?: 0L }
            .take(6)

        // Settings lists every folder (including hidden ones) so they can be re-enabled.
        val folders = all
            .groupBy { it.item.bucket }
            .map { (name, list) ->
                FolderCount(
                    name = name,
                    count = list.count { it.item.key !in excludedKeys },
                    excluded = name in excludedFolders,
                )
            }
            .sortedWith(compareByDescending<FolderCount> { it.count }.thenBy { it.name.lowercase() })

        val excludedVideos = all
            .filter { it.item.key in excludedKeys }
            .sortedBy { it.item.title.lowercase() }

        val scanDone = sessionKeys.count { key -> analysisMap.containsKey(key) }

        return DerivedState(
            all = allowed,
            visible = sorted,
            excludedVideos = excludedVideos,
            sections = buildSections(sorted, state.sort),
            continueWatching = continueWatching,
            folders = folders,
            scanTotal = sessionKeys.size,
            scanDone = scanDone,
            isScanning = active.any { key -> key in sessionKeys },
        )
    }

    private fun buildSections(videos: List<LibraryVideo>, sort: LibrarySort): List<VideoSection> = when (sort) {
        LibrarySort.RECENT -> {
            val real = videos.filterNot { it.item.isSample }
            val demos = videos.filter { it.item.isSample }
            val months = real.groupBy { monthLabel(it.item.dateAddedMs) }
                .map { (title, list) -> VideoSection(title, list) }
            months + if (demos.isNotEmpty()) listOf(VideoSection(trc("Demo clips", "演示片"), demos)) else emptyList()
        }
        LibrarySort.NAME -> videos
            .groupBy { letterBucket(it.item.title) }
            .map { (title, list) -> VideoSection(title, list) }
        LibrarySort.FOLDER -> videos
            .groupBy { it.item.bucket }
            .map { (folder, list) -> VideoSection(folderTitle(folder), list) }
        LibrarySort.DURATION -> videos
            .groupBy { durationBucket(it.item.durationMs) }
            .map { (title, list) -> VideoSection(title, list) }
        LibrarySort.SIZE -> videos
            .groupBy { sizeBucket(it.item.sizeBytes) }
            .map { (title, list) -> VideoSection(title, list) }
    }

    private fun folderTitle(bucket: String): String = when (bucket) {
        "Demo clips" -> trc("Demo clips", "演示片")
        "Imported" -> trc("Imported", "已导入")
        else -> bucket
    }

    private fun letterBucket(title: String): String {
        val first = title.trim().firstOrNull()?.uppercaseChar() ?: '#'
        return if (first in 'A'..'Z') first.toString() else "#"
    }

    private fun monthLabel(timestampMs: Long): String {
        val pattern = if (com.reframe.player.ui.i18n.AppLocale.isChinese) "yyyy年M月" else "MMMM yyyy"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMs))
    }

    private fun durationBucket(durationMs: Long): String = when {
        durationMs <= 0L -> trc("Unknown length", "未知时长")
        durationMs < 60_000L -> trc("Under 1 min", "1 分钟以内")
        durationMs < 5 * 60_000L -> trc("1–5 min", "1–5 分钟")
        durationMs < 20 * 60_000L -> trc("5–20 min", "5–20 分钟")
        else -> trc("20 min and longer", "20 分钟以上")
    }

    private fun sizeBucket(sizeBytes: Long): String = when {
        sizeBytes <= 0L -> trc("Unknown size", "未知大小")
        sizeBytes < 50L * 1024 * 1024 -> trc("Under 50 MB", "50 MB 以内")
        sizeBytes < 200L * 1024 * 1024 -> trc("50–200 MB", "50–200 MB")
        sizeBytes < 1024L * 1024 * 1024 -> trc("200 MB–1 GB", "200 MB–1 GB")
        else -> trc("1 GB and up", "1 GB 以上")
    }

    companion object {
        /** How many of the most recent device videos are analyzed automatically on first load. */
        const val AUTO_ANALYZE_LIMIT = 48

        /** Window used to batch bursty analysis/progress updates into a single UI refresh. */
        private const val RECOMPUTE_COALESCE_MS = 90L
    }
}
