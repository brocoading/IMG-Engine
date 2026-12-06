package com.example.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.domain.model.ImageOutputFormat
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val languageTag: String = "system", // system, en, bn, hi
    val defaultFormat: ImageOutputFormat = ImageOutputFormat.JPG,
    val defaultQuality: Int = 92,
    val outputFolder: String = "IMGEngine",
    val hapticsEnabled: Boolean = true
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val DEFAULT_FORMAT = stringPreferencesKey("default_format")
        val DEFAULT_QUALITY = intPreferencesKey("default_quality")
        val OUTPUT_FOLDER = stringPreferencesKey("output_folder")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    }

    val settingsFlow: Flow<UserSettings> = dataStore.data.map { prefs ->
        UserSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            languageTag = prefs[Keys.LANGUAGE_TAG] ?: "system",
            defaultFormat = runCatching {
                ImageOutputFormat.valueOf(prefs[Keys.DEFAULT_FORMAT] ?: ImageOutputFormat.JPG.name)
            }.getOrDefault(ImageOutputFormat.JPG),
            defaultQuality = prefs[Keys.DEFAULT_QUALITY] ?: 92,
            outputFolder = prefs[Keys.OUTPUT_FOLDER] ?: "IMGEngine",
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = done }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setLanguageTag(tag: String) {
        dataStore.edit { it[Keys.LANGUAGE_TAG] = tag }
    }

    suspend fun setDefaultFormat(format: ImageOutputFormat) {
        dataStore.edit { it[Keys.DEFAULT_FORMAT] = format.name }
    }

    suspend fun setDefaultQuality(quality: Int) {
        dataStore.edit { it[Keys.DEFAULT_QUALITY] = quality.coerceIn(10, 100) }
    }

    suspend fun setOutputFolder(folder: String) {
        val clean = folder.trim().ifBlank { "IMGEngine" }
        dataStore.edit { it[Keys.OUTPUT_FOLDER] = clean }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }
}
