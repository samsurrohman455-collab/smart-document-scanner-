package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cs_scanner_prefs")

enum class ScanFilterPreset(val label: String) {
    ORIGINAL("Original"),
    COLOR_ENHANCE("Color Magic"),
    GRAYSCALE("Grayscale"),
    BLACK_AND_WHITE("B&W Document")
}

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.DARK_NAVY,
    val defaultFilter: ScanFilterPreset = ScanFilterPreset.COLOR_ENHANCE,
    val memorySaverMode: Boolean = true, // Optimized for 4GB RAM Android phones
    val defaultCompressionQuality: Int = 82
)

class SettingsPreferences(private val context: Context) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_FILTER = stringPreferencesKey("default_filter")
        val MEMORY_SAVER_MODE = booleanPreferencesKey("memory_saver_mode")
        val COMPRESSION_QUALITY = intPreferencesKey("compression_quality")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val theme = runCatching {
            AppThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: AppThemeMode.DARK_NAVY.name)
        }.getOrDefault(AppThemeMode.DARK_NAVY)

        val filter = runCatching {
            ScanFilterPreset.valueOf(prefs[Keys.DEFAULT_FILTER] ?: ScanFilterPreset.COLOR_ENHANCE.name)
        }.getOrDefault(ScanFilterPreset.COLOR_ENHANCE)

        UserSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = theme,
            defaultFilter = filter,
            memorySaverMode = prefs[Keys.MEMORY_SAVER_MODE] ?: true,
            defaultCompressionQuality = prefs[Keys.COMPRESSION_QUALITY] ?: 82
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultFilter(filter: ScanFilterPreset) {
        context.dataStore.edit { it[Keys.DEFAULT_FILTER] = filter.name }
    }

    suspend fun setMemorySaverMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MEMORY_SAVER_MODE] = enabled }
    }

    suspend fun setCompressionQuality(quality: Int) {
        context.dataStore.edit { it[Keys.COMPRESSION_QUALITY] = quality.coerceIn(30, 95) }
    }
}
