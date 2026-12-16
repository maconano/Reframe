package com.reframe.player.data

import android.content.Context
import android.content.SharedPreferences
import com.reframe.player.domain.LayoutMode
import com.reframe.player.ui.theme.ThemePresets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Small persisted preferences: auto-scan of newly added videos, the default player layout, the
 * theme colour, player gestures and whether the first-run welcome tip on Home has been dismissed.
 */
class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _autoScanNew = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SCAN_NEW, true))
    val autoScanNew: StateFlow<Boolean> = _autoScanNew.asStateFlow()

    private val _defaultLayoutMode = MutableStateFlow(
        runCatching {
            LayoutMode.valueOf(prefs.getString(KEY_DEFAULT_LAYOUT, LayoutMode.SMART_FIT.name).orEmpty())
        }.getOrDefault(LayoutMode.SMART_FIT),
    )
    val defaultLayoutMode: StateFlow<LayoutMode> = _defaultLayoutMode.asStateFlow()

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

    fun setAutoScanNew(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SCAN_NEW, enabled).apply()
        _autoScanNew.value = enabled
    }

    fun setDefaultLayoutMode(mode: LayoutMode) {
        prefs.edit().putString(KEY_DEFAULT_LAYOUT, mode.name).apply()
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

    private companion object {
        const val PREFS_NAME = "reframe_settings"
        const val KEY_AUTO_SCAN_NEW = "auto_scan_new"
        const val KEY_DEFAULT_LAYOUT = "default_layout_mode"
        const val KEY_WELCOME_TIP_DISMISSED = "welcome_tip_dismissed"
        const val KEY_THEME = "theme_id"
        const val KEY_DOUBLE_TAP = "gesture_double_tap"
        const val KEY_SWIPE = "gesture_swipe"
    }
}
