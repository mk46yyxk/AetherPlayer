package com.aether.player.feature.dsp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aether.player.core.domain.repository.DspRepository
import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.AudioSignalPath
import com.aether.player.core.model.EqualizerPreset
import com.aether.player.core.model.ReplayGainMode
import com.aether.player.core.playerapi.AudioOutputRouter
import com.aether.player.core.playerapi.AudioOutputState
import com.aether.player.core.playerapi.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DspUiState(
    val config: AudioDspConfig = AudioDspConfig(),
    val presets: List<EqualizerPreset> = emptyList(),
    val activePreset: EqualizerPreset? = null,
    val workingBandGainsDb: List<Float> = List(10) { 0f },
    val workingPreampDb: Float = 0f,
    val signalPath: AudioSignalPath? = null,
    val outputState: AudioOutputState = AudioOutputState(),
)

@HiltViewModel
class DspViewModel @Inject constructor(
    private val dspRepository: DspRepository,
    private val playbackController: PlaybackController,
    private val audioOutputRouter: AudioOutputRouter,
) : ViewModel() {

    private val workingBands = MutableStateFlow<List<Float>?>(null)
    private val workingPreamp = MutableStateFlow<Float?>(null)

    init {
        viewModelScope.launch {
            dspRepository.ensureBuiltInPresets()
        }
    }

    private val signalPathFlow = playbackController.playbackState
        .map { it.signalPath }
        .distinctUntilChanged()

    val uiState: StateFlow<DspUiState> = combine(
        dspRepository.observeDspConfig(),
        dspRepository.observeEqPresets(),
        signalPathFlow,
        audioOutputRouter.observeOutputState(),
        combine(workingBands, workingPreamp) { b, p -> b to p },
    ) { config, presets, signalPath, output, (draftBands, draftPreamp) ->
        val selectedPreset = presets.firstOrNull { it.id == config.activePresetId }
            ?: presets.firstOrNull()
        val bands = draftBands
            ?: selectedPreset?.bandGainsDb?.takeIf { it.size == 10 }
            ?: List(10) { 0f }
        val preamp = draftPreamp ?: selectedPreset?.preampDb ?: 0f

        DspUiState(
            config = config,
            presets = presets,
            activePreset = selectedPreset,
            workingBandGainsDb = bands,
            workingPreampDb = preamp,
            signalPath = signalPath,
            outputState = output,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DspUiState(),
    )

    fun setPureDirect(enabled: Boolean) {
        updateConfig { it.copy(pureDirectEnabled = enabled) }
    }

    fun setEqEnabled(enabled: Boolean) {
        updateConfig { it.copy(eqEnabled = enabled, pureDirectEnabled = if (enabled) false else it.pureDirectEnabled) }
    }

    fun selectPreset(preset: EqualizerPreset) {
        workingBands.value = null
        workingPreamp.value = null
        updateConfig {
            it.copy(
                activePresetId = preset.id,
                eqEnabled = true,
                pureDirectEnabled = false,
            )
        }
    }

    fun updateBandGain(bandIndex: Int, gainDb: Float) {
        val current = uiState.value.workingBandGainsDb.toMutableList()
        if (bandIndex !in current.indices) return
        current[bandIndex] = gainDb.coerceIn(-12f, 12f)
        workingBands.value = current
        playbackController.applyDspConfig(
            uiState.value.config.copy(
                eqEnabled = true,
                pureDirectEnabled = false,
                customBandGainsDb = current,
                customPreampDb = uiState.value.workingPreampDb,
            ),
        )
    }

    fun updatePreamp(preampDb: Float) {
        val clamped = preampDb.coerceIn(-12f, 12f)
        workingPreamp.value = clamped
        playbackController.applyDspConfig(
            uiState.value.config.copy(
                eqEnabled = true,
                pureDirectEnabled = false,
                customBandGainsDb = uiState.value.workingBandGainsDb,
                customPreampDb = clamped,
            ),
        )
    }

    fun resetFlatBands() {
        val flat = List(10) { 0f }
        workingBands.value = flat
        workingPreamp.value = 0f
        playbackController.applyDspConfig(
            uiState.value.config.copy(
                customBandGainsDb = flat,
                customPreampDb = 0f,
            ),
        )
    }

    fun saveCurrentAsCustomPreset(name: String) {
        val bands = uiState.value.workingBandGainsDb
        val preamp = uiState.value.workingPreampDb
        viewModelScope.launch {
            val id = dspRepository.saveCustomPreset(name, bands, preamp)
            workingBands.value = null
            workingPreamp.value = null
            dspRepository.updateDspConfig(
                uiState.value.config.copy(
                    activePresetId = id,
                    eqEnabled = true,
                    pureDirectEnabled = false,
                ),
            )
        }
    }

    fun deleteCustomPreset(presetId: Long) {
        viewModelScope.launch {
            dspRepository.deleteCustomPreset(presetId)
            if (uiState.value.config.activePresetId == presetId) {
                val fallbackId = uiState.value.presets.firstOrNull { it.id != presetId }?.id
                dspRepository.updateDspConfig(uiState.value.config.copy(activePresetId = fallbackId))
            }
        }
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        updateConfig { it.copy(replayGainMode = mode) }
    }

    fun setBassBoost(strength: Float) {
        updateConfig { it.copy(bassBoostStrength = strength.coerceIn(0f, 1f)) }
    }

    fun setChannelBalance(balance: Float) {
        updateConfig { it.copy(channelBalance = balance.coerceIn(-1f, 1f)) }
    }

    fun setMonoDownmix(enabled: Boolean) {
        updateConfig { it.copy(monoDownmix = enabled) }
    }

    fun setSkipSilence(enabled: Boolean) {
        updateConfig { it.copy(skipSilence = enabled) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        updateConfig { it.copy(crossfadeMs = (seconds.coerceIn(0, 12)) * 1000) }
    }

    private fun updateConfig(transform: (AudioDspConfig) -> AudioDspConfig) {
        viewModelScope.launch {
            val next = transform(uiState.value.config)
            dspRepository.updateDspConfig(next)
            playbackController.applyDspConfig(next)
        }
    }
}
