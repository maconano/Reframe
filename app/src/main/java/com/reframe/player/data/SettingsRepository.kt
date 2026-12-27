package com.reframe.player.data

import android.content.Context
import android.content.SharedPreferences
import com.reframe.player.domain.EnhanceLevel
import com.reframe.player.domain.LayoutMode
import com.reframe.player.ui.i18n.AppLanguage
import com.reframe.player.ui.library.LibraryViewMode
import com.reframe.player.ui.theme.ThemePresets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Light / dark appearance preference. */
enum class ThemeMode(val id: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

/**
 * Small persisted preferences: auto-scan of newly added videos, the default player layout, the
 * theme colour, player gestures and whether the first-run welcome tip on Home has been dismissed.
 */
class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _autoScanNew = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SCAN_NEW, true))
    val autoScanNew: StateFlow<Boolean> = _autoScanNew.asStateFlow()

    private val _defaultLayoutMode = MutableStateFlow(loadDefaultLayoutMode())
    val defaultLayoutMode: StateFlow<LayoutMode> = _defaultLayoutMode.asStateFlow()

    /**
     * Existing installs may have "Original" persisted as the default layout, which leaves
     * 16:9 videos letterboxed in portrait. Reset that legacy value once on upgrade; a later
     * explicit choice of Original is kept because [setDefaultLayoutMode] marks the migration done.
     */
    private fun loadDefaultLayoutMode(): LayoutMode {
        val stored = runCatching {
            LayoutMode.valueOf(prefs.getString(KEY_DEFAULT_LAYOUT, LayoutMode.SMART_FIT.name).orEmpty())
        }.getOrDefault(LayoutMode.SMART_FIT)
        val migrated = prefs.getBoolean(KEY_LAYOUT_DEFAULT_MIGRATED, false)
        if (stored == LayoutMode.ORIGINAL && !migrated) {
            prefs.edit()
                .putString(KEY_DEFAULT_LAYOUT, LayoutMode.SMART_FIT.name)
                .putBoolean(KEY_LAYOUT_DEFAULT_MIGRATED, true)
                .apply()
            return LayoutMode.SMART_FIT
        }
        return stored
    }

    private val _welcomeTipVisible = MutableStateFlow(!prefs.getBoolean(KEY_WELCOME_TIP_DISMISSED, false))
    val welcomeTipVisible: StateFlow<Boolean> = _welcomeTipVisible.asStateFlow()

    private val _themeId = MutableStateFlow(
        prefs.getString(KEY_THEME, ThemePresets.DEFAULT_ID)
            ?.takeIf { ThemePresets.isKnown(it) }
            ?: ThemePresets.DEFAULT_ID,
    )
    val themeId: StateFlow<String> = _themeId.asStateFlow()

    private val _doubleTapGestures = MutableStateFlow(prefs.getBoolean(KEY_DOUBLE_TAP, true))
    val doubleTapGestures: StateFlow<Boolean> = _doubleTapGestures.asStateFlow()

    private val _swipeGestures = MutableStateFlow(prefs.getBoolean(KEY_SWIPE, true))
    val swipeGestures: StateFlow<Boolean> = _swipeGestures.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.fromId(prefs.getString(KEY_THEME_MODE, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _language = MutableStateFlow(AppLanguage.fromId(prefs.getString(KEY_LANGUAGE, null)))
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    // On-device local models: one master switch plus one switch per model.
    private val _localModelsEnabled = MutableStateFlow(prefs.getBoolean(KEY_LOCAL_MODELS, false))
    val localModelsEnabled: StateFlow<Boolean> = _localModelsEnabled.asStateFlow()

    private val _localEnhanceEnabled = MutableStateFlow(prefs.getBoolean(KEY_LOCAL_ENHANCE, true))
    val localEnhanceEnabled: StateFlow<Boolean> = _localEnhanceEnabled.asStateFlow()

    private val _localEnhanceLevel = MutableStateFlow(
        EnhanceLevel.fromId(prefs.getString(KEY_LOCAL_ENHANCE_LEVEL, null)),
    )
    val localEnhanceLevel: StateFlow<EnhanceLevel> = _localEnhanceLevel.asStateFlow()

    private val _localFollowEnabled = MutableStateFlow(prefs.getBoolean(KEY_LOCAL_FOLLOW, true))
    val localFollowEnabled: StateFlow<Boolean> = _localFollowEnabled.asStateFlow()

    // Library visibility: excluded folders / individual videos are hidden from the list and from
    // random play, and the chosen list layout (grid or single-column list) is remembered.
    private val _excludedFolders = MutableStateFlow(prefs.getStringSet(KEY_EXCLUDED_FOLDERS, emptySet()).orEmpty().toSet())
    val excludedFolders: StateFlow<Set<String>> = _excludedFolders.asStateFlow()

    private val _excludedVideoKeys = MutableStateFlow(prefs.getStringSet(KEY_EXCLUDED_VIDEOS, emptySet()).orEmpty().toSet())
    val excludedVideoKeys: StateFlow<Set<String>> = _excludedVideoKeys.asStateFlow()

    private val _libraryViewMode = MutableStateFlow(
        LibraryViewMode.fromId(prefs.getString(KEY_LIBRARY_VIEW_MODE, null)),
    )
    val libraryViewMode: StateFlow<LibraryViewMode> = _libraryViewMode.asStateFlow()

    fun setAutoScanNew(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SCAN_NEW, enabled).apply()
        _autoScanNew.value = enabled
    }

    fun setDefaultLayoutMode(mode: LayoutMode) {
        prefs.edit()
            .putString(KEY_DEFAULT_LAYOUT, mode.name)
            .putBoolean(KEY_LAYOUT_DEFAULT_MIGRATED, true)
            .apply()
        _defaultLayoutMode.value = mode
    }

    fun dismissWelcomeTip() {
        prefs.edit().putBoolean(KEY_WELCOME_TIP_DISMISSED, true).apply()
        _welcomeTipVisible.value = false
    }

    fun showWelcomeTip() {
        prefs.edit().putBoolean(KEY_WELCOME_TIP_DISMISSED, false).apply()
        _welcomeTipVisible.value = true
    }

    fun setThemeId(id: String) {
        val safe = if (ThemePresets.isKnown(id)) id else ThemePresets.DEFAULT_ID
        prefs.edit().putString(KEY_THEME, safe).apply()
        _themeId.value = safe
    }

    fun setDoubleTapGestures(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DOUBLE_TAP, enabled).apply()
        _doubleTapGestures.value = enabled
    }

    fun setSwipeGestures(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SWIPE, enabled).apply()
        _swipeGestures.value = enabled
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.id).apply()
        _themeMode.value = mode
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.id).apply()
        _language.value = language
    }

    fun setLocalModelsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_MODELS, enabled).apply()
        _localModelsEnabled.value = enabled
    }

    fun setLocalEnhanceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_ENHANCE, enabled).apply()
        _localEnhanceEnabled.value = enabled
    }

    fun setLocalEnhanceLevel(level: EnhanceLevel) {
        prefs.edit().putString(KEY_LOCAL_ENHANCE_LEVEL, level.id).apply()
        _localEnhanceLevel.value = level
    }

    fun setLocalFollowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_FOLLOW, enabled).apply()
        _localFollowEnabled.value = enabled
    }

    fun setFolderExcluded(folder: String, excluded: Boolean) {
        val next = _excludedFolders.value.toMutableSet()
        if (excluded) next += folder else next -= folder
        prefs.edit().putStringSet(KEY_EXCLUDED_FOLDERS, next).apply()
        _excludedFolders.value = next.toSet()
    }

    fun setVideoExcluded(key: String, excluded: Boolean) {
        val next = _excludedVideoKeys.value.toMutableSet()
        if (excluded) next += key else next -= key
        prefs.edit().putStringSet(KEY_EXCLUDED_VIDEOS, next).apply()
        _excludedVideoKeys.value = next.toSet()
    }

    fun setLibraryViewMode(mode: LibraryViewMode) {
        prefs.edit().putString(KEY_LIBRARY_VIEW_MODE, mode.id).apply()
        _libraryViewMode.value = mode
    }

    private companion object {
        const val PREFS_NAME = "reframe_settings"
        const val KEY_AUTO_SCAN_NEW = "auto_scan_new"
        const val KEY_DEFAULT_LAYOUT = "default_layout_mode"
        const val KEY_LAYOUT_DEFAULT_MIGRATED = "layout_default_migrated_v1"
        const val KEY_WELCOME_TIP_DISMISSED = "welcome_tip_dismissed"
        const val KEY_THEME = "theme_id"
        const val KEY_DOUBLE_TAP = "gesture_double_tap"
        const val KEY_SWIPE = "gesture_swipe"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_LANGUAGE = "language"
        const val KEY_LOCAL_MODELS = "local_models_enabled"
        const val KEY_LOCAL_ENHANCE = "local_enhance_enabled"
        const val KEY_LOCAL_ENHANCE_LEVEL = "local_enhance_level"
        const val KEY_LOCAL_FOLLOW = "local_follow_enabled"
        const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
        const val KEY_EXCLUDED_VIDEOS = "excluded_videos"
        const val KEY_LIBRARY_VIEW_MODE = "library_view_mode"
    }
}
