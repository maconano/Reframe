package com.reframe.player.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import java.util.Locale

/** UI language preference: follow the system, or force English / Simplified Chinese. */
enum class AppLanguage(val id: String) {
    SYSTEM("system"),
    ENGLISH("en"),
    CHINESE("zh");

    companion object {
        fun fromId(id: String?): AppLanguage = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

/**
 * Resolved language state. [isChinese] is mirrored here so that plain (non-composable) formatting
 * helpers can pick the right wording; composables use [tr] and recompose through [LocalChinese].
 */
object AppLocale {
    @Volatile
    var isChinese: Boolean = false
        private set

    fun resolve(preference: AppLanguage): Boolean = when (preference) {
        AppLanguage.SYSTEM -> Locale.getDefault().language.equals("zh", ignoreCase = true)
        AppLanguage.ENGLISH -> false
        AppLanguage.CHINESE -> true
    }

    fun apply(preference: AppLanguage): Boolean {
        val chinese = resolve(preference)
        isChinese = chinese
        return chinese
    }
}

val LocalChinese = compositionLocalOf { false }

/** Returns the English or Simplified Chinese text for the current UI language. */
@Composable
fun tr(english: String, chinese: String): String = if (LocalChinese.current) chinese else english

/** Non-composable variant for helpers called outside composition. */
fun trc(english: String, chinese: String): String = if (AppLocale.isChinese) chinese else english
