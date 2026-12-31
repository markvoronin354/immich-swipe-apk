package com.markvoronin.immichswipe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.data.repository.BackgroundPhotoRepository
import com.markvoronin.immichswipe.data.repository.ServerVersionGate
import com.markvoronin.immichswipe.data.repository.SessionRepository
import com.markvoronin.immichswipe.ui.theme.toGlassPhoto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject


@HiltViewModel
class AppViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val sessionManager: SessionManager,
    private val backgroundPhotoRepository: BackgroundPhotoRepository,
    private val serverVersionGate: ServerVersionGate
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        migrateLegacySecrets()
        initializeTutorialState()
        observeSession()
        observeServerVersion()
        observeTheme()
        observePalette()
        observeBackgroundPhoto()
    }

    private fun migrateLegacySecrets() {
        viewModelScope.launch { sessionRepository.migrateLegacySecrets() }
    }

    private fun initializeTutorialState() {
        viewModelScope.launch {
            sessionRepository.initializeTutorialState()
        }
    }

    private fun observeSession() {
        viewModelScope.launch {
            sessionRepository.sessionConfig.collect { config ->
                if (config != null) {
                    sessionManager.initialize(config)

                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isLoggedIn = true,
                        activeUserId = config.userId
                    )
                } else {
                    sessionManager.clear()



                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isLoggedIn = false,
                        activeUserId = null
                    )
                }
            }
        }
    }

    private fun observeServerVersion() {
        viewModelScope.launch {
            serverVersionGate.unsupportedServer.collect { version ->
                _uiState.value = _uiState.value.copy(unsupportedServer = version)
            }
        }
    }

    /** Keeps checking the server's version while the app is on screen. Runs until cancelled. */
    suspend fun watchServerVersion() = serverVersionGate.watch()

    private fun observeTheme() {
        viewModelScope.launch {
            sessionRepository.themeMode.collect { mode ->
                _uiState.value = _uiState.value.copy(themeMode = mode)
            }
        }
    }

    private fun observeBackgroundPhoto() {
        viewModelScope.launch { backgroundPhotoRepository.load() }
        viewModelScope.launch {
            backgroundPhotoRepository.photo.map { it?.toGlassPhoto() }.flowOn(Dispatchers.Default).collect { photo ->
                _uiState.value = _uiState.value.copy(glassPhoto = photo)
            }
        }
    }

    private fun observePalette() {
        viewModelScope.launch {
            sessionRepository.appPalette.collect { palette ->
                _uiState.value = _uiState.value.copy(palette = palette)
            }
        }
        viewModelScope.launch {
            sessionRepository.customPaletteSeed.collect { seed ->
                _uiState.value = _uiState.value.copy(customPaletteSeed = seed)
            }
        }
        viewModelScope.launch {
            sessionRepository.customPaletteStyle.collect { style ->
                _uiState.value = _uiState.value.copy(customPaletteStyle = style)
            }
        }
        viewModelScope.launch {
            sessionRepository.appStyle.collect { style ->
                _uiState.value = _uiState.value.copy(appStyle = style)
            }
        }
        viewModelScope.launch {
            sessionRepository.glassBackground.collect { background ->
                _uiState.value = _uiState.value.copy(glassBackground = background)
            }
        }
    }
}
