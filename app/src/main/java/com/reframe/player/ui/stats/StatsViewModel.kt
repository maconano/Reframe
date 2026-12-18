package com.reframe.player.ui.stats

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.reframe.player.AppContainer
import com.reframe.player.data.model.VideoItem
import com.reframe.player.data.model.WatchSession
import com.reframe.player.domain.LayoutMode
import com.reframe.player.util.MediaAccess
import com.reframe.player.util.MediaPermissions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class StatsRange(val label: String, val caption: String) {
    TODAY("Today", "today"),
    WEEK("7 days", "in the last 7 days"),
    ALL("All time", "all time"),
}

data class DayBucket(
    val date: LocalDate,
    val watchedMs: Long,
    val sessions: Int,
    val isToday: Boolean,
)

data class TopVideo(
    val videoKey: String,
    val title: String,
    val watchedMs: Long,
    val plays: Int,
    val lastWatchedAtMs: Long,
    val item: VideoItem?,
)

/** One entry of the "Recent activity" list: the watch session plus its library video (if still present). */
data class RecentWatch(
    val session: WatchSession,
    val item: VideoItem?,
)

data class LayoutUsage(
    val mode: LayoutMode,
    val watchedMs: Long,
    val share: Float,
)

data class StatsUiState(
    val isLoading: Boolean = true,
    val range: StatsRange = StatsRange.WEEK,
    // Scoped to the selected range
    val totalWatchedMs: Long = 0L,
    val videosWatched: Int = 0,
    val sessionCount: Int = 0,
    val averageSessionMs: Long = 0L,
    val averagePerDayMs: Long = 0L,
    val activeDays: Int = 0,
    val topVideos: List<TopVideo> = emptyList(),
    val reframedMs: Long = 0L,
    val reframedShare: Float = 0f,
    val layoutUsage: List<LayoutUsage> = emptyList(),
    // Always-on context
    val week: List<DayBucket> = emptyList(),
    val weekTotalMs: Long = 0L,
    val bestDay: DayBucket? = null,
    val streakDays: Int = 0,
    val libraryWatched: Int = 0,
    val libraryTotal: Int = 0,
    val recent: List<RecentWatch> = emptyList(),
    val allTimeSessions: Int = 0,
    val allTimeWatchedMs: Long = 0L,
    val firstWatchAtMs: Long? = null,
)

class StatsViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(StatsUiState())
    val uiState: StateFlow<StatsUiState> = _uiState.asStateFlow()

    private var sessions: List<WatchSession> = emptyList()
    private var library: List<VideoItem> = emptyList()
    private var range: StatsRange = StatsRange.WEEK

    init {
        viewModelScope.launch {
            container.watchStatsRepository.sessions.collect { list ->
                sessions = list
                recompute()
            }
        }
        refresh()
    }

    /** Re-reads the library so titles and thumbnails of top videos stay current. */
    fun refresh() {
        viewModelScope.launch {
            val access = MediaPermissions.accessLevel(getApplication())
            library = container.libraryRepository.loadLibrary(includeDeviceVideos = access != MediaAccess.NONE)
            recompute()
        }
    }

    fun onResume() {
        refresh()
    }

    fun setRange(newRange: StatsRange) {
        if (range == newRange) return
        range = newRange
        recompute()
    }

    fun clearHistory() {
        container.watchStatsRepository.clearAsync()
    }

    private fun recompute() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val nowMs = System.currentTimeMillis()
        val libraryByKey = library.associateBy { it.key }

        fun dayStart(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()
        fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

        // Last 7 days, oldest first, today last.
        val weekDates = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val week = weekDates.map { date ->
            val start = dayStart(date)
            val end = dayStart(date.plusDays(1))
            val inDay = sessions.filter { it.startedAtMs >= start && it.startedAtMs < end }
            DayBucket(
                date = date,
                watchedMs = inDay.sumOf { it.watchedMs },
                sessions = inDay.size,
                isToday = date == today,
            )
        }
        val weekTotal = week.sumOf { it.watchedMs }

        val startMs = when (range) {
            StatsRange.TODAY -> dayStart(today)
            StatsRange.WEEK -> dayStart(today.minusDays(6))
            StatsRange.ALL -> Long.MIN_VALUE
        }
        val scoped = sessions.filter { it.startedAtMs >= startMs && it.startedAtMs <= nowMs + 60_000L }

        val totalWatched = scoped.sumOf { it.watchedMs }
        val sessionCount = scoped.size
        val videosWatched = scoped.map { it.videoKey }.distinct().size
        val averageSession = if (sessionCount > 0) totalWatched / sessionCount else 0L
        val activeDates = scoped.map { dateOf(it.startedAtMs) }.distinct()
        val daysInScope = when (range) {
            StatsRange.TODAY -> 1
            StatsRange.WEEK -> 7
            StatsRange.ALL -> {
                val earliest = activeDates.minOrNull()
                if (earliest == null) 1 else (ChronoUnit.DAYS.between(earliest, today) + 1L).toInt().coerceAtLeast(1)
            }
        }
        val averagePerDay = totalWatched / daysInScope

        val topVideos = scoped.groupBy { it.videoKey }
            .map { (key, list) ->
                val latest = list.maxByOrNull { it.startedAtMs }
                TopVideo(
                    videoKey = key,
                    title = latest?.videoTitle ?: key,
                    watchedMs = list.sumOf { it.watchedMs },
                    plays = list.size,
                    lastWatchedAtMs = list.maxOf { it.startedAtMs },
                    item = libraryByKey[key],
                )
            }
            .sortedByDescending { it.watchedMs }
            .take(5)

        val reframedMs = scoped.filter { it.wasReframed }.sumOf { it.watchedMs }
        val reframedShare = if (totalWatched > 0L) reframedMs.toFloat() / totalWatched else 0f

        val layoutUsage = scoped.groupBy { it.layoutMode }
            .map { (mode, list) ->
                LayoutUsage(
                    mode = runCatching { LayoutMode.valueOf(mode) }.getOrDefault(LayoutMode.SMART_FIT),
                    watchedMs = list.sumOf { it.watchedMs },
                    share = if (totalWatched > 0L) list.sumOf { it.watchedMs }.toFloat() / totalWatched else 0f,
                )
            }
            .sortedByDescending { it.watchedMs }

        // Streak of consecutive days (ending today, or yesterday if nothing yet today) with watch time.
        val watchedByDate = sessions.groupBy { dateOf(it.startedAtMs) }
            .mapValues { (_, list) -> list.sumOf { it.watchedMs } }
        var streak = 0
        var cursor = if ((watchedByDate[today] ?: 0L) > 0L) today else today.minusDays(1)
        while ((watchedByDate[cursor] ?: 0L) > 0L) {
            streak++
            cursor = cursor.minusDays(1)
        }

        val libraryReal = library.filterNot { it.isSample }
        val libraryKeys = libraryReal.map { it.key }.toSet()
        val libraryWatched = sessions.map { it.videoKey }.filter { it in libraryKeys }.distinct().size

        val bestDay = week.maxByOrNull { it.watchedMs }?.takeIf { it.watchedMs > 0L }

        _uiState.value = StatsUiState(
            isLoading = false,
            range = range,
            totalWatchedMs = totalWatched,
            videosWatched = videosWatched,
            sessionCount = sessionCount,
            averageSessionMs = averageSession,
            averagePerDayMs = averagePerDay,
            activeDays = activeDates.size,
            topVideos = topVideos,
            reframedMs = reframedMs,
            reframedShare = reframedShare,
            layoutUsage = layoutUsage,
            week = week,
            weekTotalMs = weekTotal,
            bestDay = bestDay,
            streakDays = streak,
            libraryWatched = libraryWatched,
            libraryTotal = libraryReal.size,
            recent = sessions.sortedByDescending { it.startedAtMs }.take(8)
                .map { RecentWatch(session = it, item = libraryByKey[it.videoKey]) },
            allTimeSessions = sessions.size,
            allTimeWatchedMs = sessions.sumOf { it.watchedMs },
            firstWatchAtMs = sessions.minOfOrNull { it.startedAtMs },
        )
    }
}

/** Compact watch-time label: "45s", "12m", "1h 42m", "2h". */
fun formatWatchTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    if (totalSeconds < 60L) return "${totalSeconds}s"
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours <= 0L -> "${totalMinutes}m"
        minutes == 0L -> "${hours}h"
        else -> "${hours}h ${minutes}m"
    }
}

/** Day-of-week initial for chart labels, e.g. "M" for Monday (locale-aware). */
fun dayInitial(date: LocalDate): String =
    date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault())

fun dayShort(date: LocalDate): String =
    date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())

/** "12m 30s" style label for individual session rows. */
fun formatSessionLength(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        minutes > 0L -> "${minutes}m ${seconds}s"
        else -> "${seconds}s"
    }
}
