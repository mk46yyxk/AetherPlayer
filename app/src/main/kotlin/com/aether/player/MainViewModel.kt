package com.aether.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aether.player.core.datastore.UserPreferencesDataSource
import com.aether.player.core.domain.util.ExternalMediaParser
import com.aether.player.core.model.AppPreferences
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.ThemeMode
import com.aether.player.core.model.UiDesignStyle
import com.aether.player.core.playerapi.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val preferencesDataSource: UserPreferencesDataSource,
    val playbackController: PlaybackController,
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = preferencesDataSource.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppPreferences(),
        )

    val playbackState: StateFlow<PlaybackState> = playbackController.playbackState

    private val _externalOpenEvents = MutableSharedFlow<MediaType>(extraBufferCapacity = 4)
    val externalOpenEvents: SharedFlow<MediaType> = _externalOpenEvents.asSharedFlow()

    fun handleExternalMedia(
        uri: String,
        mimeType: String?,
        displayName: String?,
    ) {
        val media = ExternalMediaParser.parse(
            uri = uri,
            mimeType = mimeType,
            displayName = displayName,
        )
        viewModelScope.launch {
            val prefs = preferencesDataSource.preferences.first()
            playbackController.playMedia(
                media = media,
                startPositionMs = 0L,
                preferredDecoder = prefs.decoderMode,
            )
            _externalOpenEvents.tryEmit(media.mediaType)
        }
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipToNext() = playbackController.skipToNext()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesDataSource.setThemeMode(mode) }
    }

    fun setUiDesignStyle(style: UiDesignStyle) {
        viewModelScope.launch { preferencesDataSource.setUiDesignStyle(style) }
    }

    fun toggleUiDesignStyle() {
        val next = if (preferences.value.uiDesignStyle == UiDesignStyle.LIQUID_GLASS) {
            UiDesignStyle.SOLID
        } else {
            UiDesignStyle.LIQUID_GLASS
        }
        setUiDesignStyle(next)
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setUseDynamicColor(enabled) }
    }

    fun setPureDirectAudio(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setPureDirectAudio(enabled) }
    }

    fun setPreferBitPerfectUsb(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setPreferBitPerfectUsb(enabled) }
    }

    fun setEnableFloatAudioOutput(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setEnableFloatAudioOutput(enabled) }
    }

    fun setDecoderMode(mode: DecoderMode) {
        viewModelScope.launch { preferencesDataSource.setDecoderMode(mode) }
    }

    fun setDoubleTapSeekSeconds(seconds: Int) {
        viewModelScope.launch { preferencesDataSource.setDoubleTapSeekSeconds(seconds) }
    }

    fun setRememberVideoPosition(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setRememberVideoPosition(enabled) }
    }
}
