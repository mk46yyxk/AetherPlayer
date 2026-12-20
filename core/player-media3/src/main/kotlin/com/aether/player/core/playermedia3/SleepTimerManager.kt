package com.aether.player.core.playermedia3

import com.aether.player.core.model.SleepTimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Manages timed playback sleep timer with smooth 5-second volume fade-out
 * as well as "stop at end of current track" mode.
 */
class SleepTimerManager(
    private val scope: CoroutineScope,
    private val onSetVolume: (Float) -> Unit,
    private val onSleepTriggered: () -> Unit,
) {
    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    private var timerJob: Job? = null

    fun startCountdown(durationMs: Long) {
        if (durationMs <= 0L) {
            cancel()
            return
        }
        timerJob?.cancel()
        onSetVolume(1.0f)
        val endTimeMs = System.currentTimeMillis() + durationMs
        _state.value = SleepTimerState(
            isActive = true,
            remainingMs = durationMs,
            stopAtEndOfTrack = false,
        )

        timerJob = scope.launch {
            while (isActive) {
                val remaining = (endTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
                _state.value = SleepTimerState(
                    isActive = remaining > 0L,
                    remainingMs = remaining,
                    stopAtEndOfTrack = false,
                )

                if (remaining in 1L..FADE_OUT_WINDOW_MS) {
                    val volume = (remaining.toFloat() / FADE_OUT_WINDOW_MS.toFloat()).coerceIn(0.05f, 1f)
                    onSetVolume(volume)
                }

                if (remaining <= 0L) {
                    onSleepTriggered()
                    onSetVolume(1.0f)
                    _state.value = SleepTimerState()
                    break
                }
                delay(250L)
            }
        }
    }

    fun startEndOfTrack() {
        timerJob?.cancel()
        onSetVolume(1.0f)
        _state.value = SleepTimerState(
            isActive = true,
            remainingMs = 0L,
            stopAtEndOfTrack = true,
        )
    }

    fun onTrackBoundaryReached() {
        if (_state.value.isActive && _state.value.stopAtEndOfTrack) {
            _state.value = SleepTimerState()
            onSleepTriggered()
        }
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
        onSetVolume(1.0f)
        _state.value = SleepTimerState()
    }

    companion object {
        private const val FADE_OUT_WINDOW_MS = 5_000L
    }
}
