package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.domain.model.EditDocument
import com.example.domain.model.ImageOutputFormat
import com.example.engine.ImageIoEngine
import com.example.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ActiveExportSession @Inject constructor() {
    var sourceUri: Uri? = null
    var projectId: Long? = null
    var projectTitle: String = "IMG_Edit"
    var originalBitmap: Bitmap? = null
    var renderedBitmap: Bitmap? = null
    var editDocument: EditDocument = EditDocument()
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val prefsRepo: UserPreferencesRepository,
    private val imageIoEngine: ImageIoEngine
) : ViewModel() {

    private val _isSettingsLoaded = MutableStateFlow(false)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()

    val userSettings: StateFlow<UserSettings> = prefsRepo.settingsFlow
        .onEach { _isSettingsLoaded.value = true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UserSettings()
        )

    private val _pendingSharedUris = MutableStateFlow<List<Uri>>(emptyList())
    val pendingSharedUris: StateFlow<List<Uri>> = _pendingSharedUris.asStateFlow()

    private val _cacheCleanedMessage = MutableStateFlow<String?>(null)
    val cacheCleanedMessage: StateFlow<String?> = _cacheCleanedMessage.asStateFlow()

    fun onSharedUrisReceived(uris: List<Uri>) {
        if (uris.isNotEmpty()) {
            _pendingSharedUris.value = uris
        }
    }

    fun consumeSharedUris() {
        _pendingSharedUris.value = emptyList()
    }

    fun completeOnboarding() {
        viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDynamicColor(enabled) }
    }

    fun setLanguage(tag: String) {
        viewModelScope.launch {
            prefsRepo.setLanguageTag(tag)
            val locales = if (tag == "system") {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(tag)
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun setDefaultFormat(format: ImageOutputFormat) {
        viewModelScope.launch { prefsRepo.setDefaultFormat(format) }
    }

    fun setDefaultQuality(quality: Int) {
        viewModelScope.launch { prefsRepo.setDefaultQuality(quality) }
    }

    fun setOutputFolder(folder: String) {
        viewModelScope.launch { prefsRepo.setOutputFolder(folder) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticsEnabled(enabled) }
    }

    fun clearCache() {
        viewModelScope.launch {
            val bytes = imageIoEngine.clearWorkingCache()
            val kb = bytes / 1024L
            _cacheCleanedMessage.value = "Freed ${kb} KB of temporary studio cache."
        }
    }

    fun dismissCacheMessage() {
        _cacheCleanedMessage.value = null
    }
}
