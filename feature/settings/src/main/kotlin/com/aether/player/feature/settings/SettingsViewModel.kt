package com.aether.player.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aether.player.core.datastore.UserPreferencesDataSource
import com.aether.player.core.domain.repository.BackupRepository
import com.aether.player.core.domain.repository.MusicLibraryRepository
import com.aether.player.core.model.AppPreferences
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.ThemeMode
import com.aether.player.core.model.UiDesignStyle
import com.aether.player.core.playerapi.AudioDspEffect
import com.aether.player.core.playerapi.LyricsProvider
import com.aether.player.core.playerapi.MediaDataSourcePlugin
import com.aether.player.core.playerapi.MediaEngine
import com.aether.player.core.playerapi.SubtitleProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RegisteredPluginsSnapshot(
    val engines: List<String>,
    val dataSources: List<String>,
    val dspEffects: List<String>,
    val lyricsProviders: List<String>,
    val subtitleProviders: List<String>,
)

data class SettingsUiState(
    val preferences: AppPreferences = AppPreferences(),
    val isScanning: Boolean = false,
    val statusMessage: String? = null,
    val plugins: RegisteredPluginsSnapshot = RegisteredPluginsSnapshot(
        emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
    ),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesDataSource: UserPreferencesDataSource,
    private val musicLibraryRepository: MusicLibraryRepository,
    private val backupRepository: BackupRepository,
    private val engines: Set<@JvmSuppressWildcards MediaEngine>,
    private val dataSources: Set<@JvmSuppressWildcards MediaDataSourcePlugin>,
    private val dspEffects: Set<@JvmSuppressWildcards AudioDspEffect>,
    private val lyricsProviders: Set<@JvmSuppressWildcards LyricsProvider>,
    private val subtitleProviders: Set<@JvmSuppressWildcards SubtitleProvider>,
) : ViewModel() {

    private val statusMessageFlow = MutableStateFlow<String?>(null)

    private val pluginsSnapshot = RegisteredPluginsSnapshot(
        engines = engines.map { it.displayName }.sorted(),
        dataSources = dataSources.map { it.displayName }.sorted(),
        dspEffects = dspEffects.map { it.displayName }.sorted(),
        lyricsProviders = lyricsProviders.sortedBy { it.priority }.map { it.providerId },
        subtitleProviders = subtitleProviders.sortedBy { it.priority }.map { it.providerId },
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesDataSource.preferences,
        musicLibraryRepository.isScanning,
        statusMessageFlow,
    ) { prefs, scanning, status ->
        SettingsUiState(
            preferences = prefs,
            isScanning = scanning,
            statusMessage = status,
            plugins = pluginsSnapshot,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(plugins = pluginsSnapshot),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesDataSource.setThemeMode(mode) }
    }

    fun setUiDesignStyle(style: UiDesignStyle) {
        viewModelScope.launch { preferencesDataSource.setUiDesignStyle(style) }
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

    fun setMinAudioDurationSec(seconds: Int) {
        viewModelScope.launch { preferencesDataSource.setMinAudioDurationSec(seconds) }
    }

    fun triggerFullRescan() {
        viewModelScope.launch {
            statusMessageFlow.value = "正在重新扫描本地音视频媒体库..."
            musicLibraryRepository.scanLibrary()
            statusMessageFlow.value = "媒体库扫描完成"
        }
    }

    suspend fun exportBackupJson(): String = backupRepository.exportBackupJson()

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                val summary = backupRepository.importBackupJson(rawJson)
                statusMessageFlow.value = "已恢复设置、${summary.restoredEqPresets} 个均衡器预设与 ${summary.restoredPlaylists} 个歌单"
            }.onFailure { err ->
                statusMessageFlow.value = "备份恢复失败：${err.localizedMessage ?: "JSON 格式无效"}"
            }
        }
    }

    fun notifyExportSuccess() {
        statusMessageFlow.value = "设置、自定义预设与歌单已成功导出为 JSON 备份"
    }
}
