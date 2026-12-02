package com.meamank.pixelsms.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** App-wide appearance, separate from the finance-specific preferences. */
class AppearanceSettings internal constructor(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val themeFlow = MutableStateFlow(decodeTheme(preferences.getString(KEY_THEME, null)))
    val themeMode: StateFlow<ThemeMode> = themeFlow.asStateFlow()

    fun setThemeMode(value: ThemeMode) {
        preferences.edit().putString(KEY_THEME, value.name).apply()
        themeFlow.value = value
    }

    private fun decodeTheme(raw: String?): ThemeMode =
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM

    companion object {
        private const val PREFERENCES = "appearance-settings"
        private const val KEY_THEME = "theme_mode"

        @Volatile
        private var instance: AppearanceSettings? = null

        fun get(context: Context): AppearanceSettings =
            instance ?: synchronized(this) {
                instance ?: AppearanceSettings(context).also { instance = it }
            }
    }
}
