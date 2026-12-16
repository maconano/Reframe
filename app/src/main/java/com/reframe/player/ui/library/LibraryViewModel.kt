package com.reframe.player.ui.library

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.reframe.player.AppContainer
import com.reframe.player.data.model.FrameAnalysis
import com.reframe.player.data.model.PlaybackProgress
import com.reframe.player.data.model.VideoItem
import com.reframe.player.domain.FrameMetrics
import com.reframe.player.domain.LayoutMode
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
    SMART("Reframed"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
    DEMO("Demo clips"),
}

enum class LibrarySort(val label: String) {
    RECENT("Recently added"),
    NAME("Name"),
    DURATION("Longest first"),
    SIZE("Largest first"),
}

data class LibraryVideo(
    val item: VideoItem,
    val analysis: FrameAnalysis?,
    val progress: PlaybackProgress?,
    val isScanning: Boolean = false,
) {
    val metrics: FrameMetrics? get() = analysis?.metrics
    val isReframable: Boolean get() = analysis?.metrics?.isReframable == true
    val isAnalyzed: Boolean get() = analysis != null
    val badge: String? get() = analysis?.metrics?.takeIf { it.isReframable }?.badge
}

data class FolderCount(val name: String, val count: Int)

/** A titled group of videos on the Videos page (month, letter, length or size bucket). */
data class VideoSection(val title: String, val videos: List<LibraryVideo>)

data class LibraryUiState(
    val isLoading: Boolean = true,
    val access: MediaAccess = MediaAccess.NONE,
    val videos: List<LibraryVideo> = emptyList(),
    val visibleVideos: List<LibraryVideo> = emptyList(),
    val sections: List<VideoSection> = emptyList(),
    val continueWatching: List<LibraryVideo> = emptyList(),
    val folders: List<FolderCount> = emptyList(),
    val filter: LibraryFilter = LibraryFilter.ALL,
    val sort: LibrarySort = LibrarySort.RECENT,
    val folder: String? = null,
    val query: String = "",
    val isImporting: Boolean = false,
    val message: String? = null,
    val scanTotal: Int = 0,
    val scanDone: Int = 0,
    val isScanning: Boolean = false,
    val autoScanNew: Boolean = true,
    val defaultLayoutMode: LayoutMode = LayoutMode.SMART_FIT,
    val welcomeTipVisible: Boolean = true,
    val themeId: String = "ember",
    val doubleTapGestures: Boolean = true,
    val swipeGestures: Boolean = true,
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
    private var activeKeys: Set<String> = emptySet()

    /** Keys that make up the scan currently shown in the UI (auto pass or a manual full scan). */
    private var scanSessionKeys: Set<String> = emptySet()

    /** Newly discovered videos waiting for the current scan to finish before they are analyzed. */
    private var pendingAutoKeys: Set<String> = emptySet()

    private var lastRandomKey: String? = null
    private var refreshDebounceJob: Job? = null
    private var refreshInFlight = false

    private val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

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
                recompute()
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
                recompute()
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
                _uiState.update { it.copy(isLoading = library.isEmpty()) }
                val access = MediaPermissions.accessLevel(getApplication())
                val loaded = container.libraryRepository.loadLibrary(includeDeviceVideos = access != MediaAccess.NONE)
                val previousKeys = library.map { it.key }.toSet()
                val firstLoad = library.isEmpty()
                library = loaded
                val newVideos = if (firstLoad) emptyList() else {
                    loaded.filter { !it.isSample && it.key !in previousKeys }
                }
                _uiState.update { it.copy(isLoading = false, access = access) }
                recompute()
                maybeAutoScan(loaded, newVideos, firstLoad)
            } finally {
                refreshInFlight = false
            }
        }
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
        val targets = library.filter { it.key !in analyses }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(message = "Every video has already been scanned") }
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
            _uiState.update { it.copy(message = "Analysis data cleared") }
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
        recompute()
    }

    // ---------------------------------------------------------------------------------------------
    // Library actions
    // ---------------------------------------------------------------------------------------------

    fun setFilter(filter: LibraryFilter) {
        if (_uiState.value.filter == filter) return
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
        val real = library.filterNot { it.isSample }
        val pool = if (real.isNotEmpty()) real else library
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
                        "Added \"${imported.title}\" to your library"
                    } else {
                        "Couldn't import that file. Try another video."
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

    fun setDoubleTapGestures(enabled: Boolean) {
        container.settingsRepository.setDoubleTapGestures(enabled)
    }

    fun setSwipeGestures(enabled: Boolean) {
        container.settingsRepository.setSwipeGestures(enabled)
    }

    // ---------------------------------------------------------------------------------------------
    // State derivation
    // ---------------------------------------------------------------------------------------------

    private fun recompute() {
        val state = _uiState.value
        val all = library.map { item ->
            LibraryVideo(
                item = item,
                analysis = analyses[item.key],
                progress = progressMap[item.key],
                isScanning = item.key in activeKeys,
            )
        }
        val query = state.query.trim()
        val filtered = all.asSequence()
            .filter { video -> state.folder == null || video.item.bucket == state.folder }
            .filter { video ->
                when (state.filter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.SMART -> video.isReframable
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
            LibrarySort.DURATION -> filtered.sortedByDescending { it.item.durationMs }
            LibrarySort.SIZE -> filtered.sortedByDescending { it.item.sizeBytes }
        }

        val continueWatching = all
            .filter { !it.item.isSample && it.progress?.isInProgress == true }
            .sortedByDescending { it.progress?.updatedAtMs ?: 0L }
            .take(6)

        val folders = all
            .groupBy { it.item.bucket }
            .map { (name, list) -> FolderCount(name, list.size) }
            .sortedWith(compareByDescending<FolderCount> { it.count }.thenBy { it.name.lowercase() })

        val scanDone = scanSessionKeys.count { key -> analyses.containsKey(key) }

        _uiState.update {
            it.copy(
                videos = all,
                visibleVideos = sorted,
                sections = buildSections(sorted, state.sort),
                continueWatching = continueWatching,
                folders = folders,
                scanTotal = scanSessionKeys.size,
                scanDone = scanDone,
                isScanning = activeKeys.any { key -> key in scanSessionKeys },
            )
        }
    }

    private fun buildSections(videos: List<LibraryVideo>, sort: LibrarySort): List<VideoSection> = when (sort) {
        LibrarySort.RECENT -> {
            val real = videos.filterNot { it.item.isSample }
            val demos = videos.filter { it.item.isSample }
            val months = real.groupBy { monthFormat.format(Date(it.item.dateAddedMs)) }
                .map { (title, list) -> VideoSection(title, list) }
            months + if (demos.isNotEmpty()) listOf(VideoSection("Demo clips", demos)) else emptyList()
        }
        LibrarySort.NAME -> videos
            .groupBy { letterBucket(it.item.title) }
            .map { (title, list) -> VideoSection(title, list) }
        LibrarySort.DURATION -> videos
            .groupBy { durationBucket(it.item.durationMs) }
            .map { (title, list) -> VideoSection(title, list) }
        LibrarySort.SIZE -> videos
            .groupBy { sizeBucket(it.item.sizeBytes) }
            .map { (title, list) -> VideoSection(title, list) }
    }

    private fun letterBucket(title: String): String {
        val first = title.trim().firstOrNull()?.uppercaseChar() ?: '#'
        return if (first in 'A'..'Z') first.toString() else "#"
    }

    private fun durationBucket(durationMs: Long): String = when {
        durationMs <= 0L -> "Unknown length"
        durationMs < 60_000L -> "Under 1 min"
        durationMs < 5 * 60_000L -> "1–5 min"
        durationMs < 20 * 60_000L -> "5–20 min"
        else -> "20 min and longer"
    }

    private fun sizeBucket(sizeBytes: Long): String = when {
        sizeBytes <= 0L -> "Unknown size"
        sizeBytes < 50L * 1024 * 1024 -> "Under 50 MB"
        sizeBytes < 200L * 1024 * 1024 -> "50–200 MB"
        sizeBytes < 1024L * 1024 * 1024 -> "200 MB–1 GB"
        else -> "1 GB and up"
    }

    companion object {
        /** How many of the most recent device videos are analyzed automatically on first load. */
        const val AUTO_ANALYZE_LIMIT = 48
    }
}
