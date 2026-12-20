package com.aether.player.feature.video

import com.aether.player.core.common.format.MediaFormatters
import kotlin.math.abs

enum class GestureZone {
    LEFT,
    CENTER,
    RIGHT,
}

enum class ActiveVideoGesture {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
    LONG_PRESS_SPEED,
    PINCH_ZOOM,
}

sealed interface DoubleTapAction {
    data class SeekBy(val deltaMs: Long) : DoubleTapAction
    data object TogglePlayPause : DoubleTapAction
    data object Ignored : DoubleTapAction
}

data class VideoGestureState(
    val isLocked: Boolean = false,
    val activeGesture: ActiveVideoGesture = ActiveVideoGesture.NONE,
    val brightnessFraction: Float = 0.5f,
    val volumePercent: Int = 50,
    val seekPreviewMs: Long? = null,
    val seekDeltaMs: Long = 0L,
    val isLongPressSpeedActive: Boolean = false,
    val speedBeforeLongPress: Float = 1.0f,
    val longPressSpeed: Float = 2.0f,
    val zoomScale: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val hudText: String? = null,
)

/**
 * Pure-Kotlin, deterministic gesture state machine for the fullscreen video player.
 * Arbitrates brightness (left vertical), volume 0-200% (right vertical), horizontal seek,
 * double-tap seek/pause, long-press 2x speed, pinch-to-zoom/pan, and child screen lock
 * without gesture conflicts.
 */
class VideoGestureStateMachine(
    initialBrightness: Float = 0.5f,
    initialVolumePercent: Int = 50,
    private val dragDeadzonePx: Float = 18f,
) {
    var state: VideoGestureState = VideoGestureState(
        brightnessFraction = initialBrightness.coerceIn(0.01f, 1.0f),
        volumePercent = initialVolumePercent.coerceIn(0, 200),
    )
        private set

    private var dragZone: GestureZone = GestureZone.CENTER
    private var accumulatedDx: Float = 0f
    private var accumulatedDy: Float = 0f
    private var seekAnchorPositionMs: Long = 0L
    private var brightnessAnchor: Float = state.brightnessFraction
    private var volumeAnchor: Float = state.volumePercent.toFloat()

    fun syncHardwareState(brightnessFraction: Float, volumePercent: Int) {
        if (state.activeGesture == ActiveVideoGesture.NONE) {
            state = state.copy(
                brightnessFraction = brightnessFraction.coerceIn(0.01f, 1.0f),
                volumePercent = volumePercent.coerceIn(0, 200),
            )
        }
    }

    fun toggleLock(): VideoGestureState {
        val nextLocked = !state.isLocked
        state = state.copy(
            isLocked = nextLocked,
            activeGesture = ActiveVideoGesture.NONE,
            seekPreviewMs = null,
            seekDeltaMs = 0L,
            isLongPressSpeedActive = false,
            hudText = if (nextLocked) "屏幕已锁定" else "屏幕已解锁",
        )
        return state
    }

    fun clearHud(): VideoGestureState {
        if (state.activeGesture == ActiveVideoGesture.NONE) {
            state = state.copy(hudText = null)
        }
        return state
    }

    fun classifyZone(x: Float, width: Float): GestureZone {
        if (width <= 0f) return GestureZone.CENTER
        val ratio = x / width
        return when {
            ratio < 0.35f -> GestureZone.LEFT
            ratio > 0.65f -> GestureZone.RIGHT
            else -> GestureZone.CENTER
        }
    }

    fun onDoubleTap(
        tapX: Float,
        width: Float,
        doubleTapSeekSeconds: Int,
    ): DoubleTapAction {
        if (state.isLocked) return DoubleTapAction.Ignored
        val seekMs = doubleTapSeekSeconds.coerceIn(5, 60) * 1000L
        return when (classifyZone(tapX, width)) {
            GestureZone.LEFT -> {
                state = state.copy(hudText = "快退 ${doubleTapSeekSeconds}s")
                DoubleTapAction.SeekBy(-seekMs)
            }
            GestureZone.RIGHT -> {
                state = state.copy(hudText = "快进 ${doubleTapSeekSeconds}s")
                DoubleTapAction.SeekBy(seekMs)
            }
            GestureZone.CENTER -> {
                DoubleTapAction.TogglePlayPause
            }
        }
    }

    fun onLongPressStart(currentSpeed: Float, boostSpeed: Float = 2.0f): Float? {
        if (state.isLocked) return null
        val target = boostSpeed.coerceIn(1.5f, 3.0f)
        state = state.copy(
            activeGesture = ActiveVideoGesture.LONG_PRESS_SPEED,
            isLongPressSpeedActive = true,
            speedBeforeLongPress = currentSpeed,
            longPressSpeed = target,
            hudText = "${target}x 倍速播放中",
        )
        return target
    }

    fun onLongPressEnd(): Float? {
        if (!state.isLongPressSpeedActive) return null
        val restore = state.speedBeforeLongPress
        state = state.copy(
            activeGesture = ActiveVideoGesture.NONE,
            isLongPressSpeedActive = false,
            hudText = null,
        )
        return restore
    }

    fun onDragStart(
        startX: Float,
        width: Float,
        currentPositionMs: Long,
    ) {
        if (state.isLocked) return
        dragZone = classifyZone(startX, width)
        accumulatedDx = 0f
        accumulatedDy = 0f
        seekAnchorPositionMs = currentPositionMs.coerceAtLeast(0L)
        brightnessAnchor = state.brightnessFraction
        volumeAnchor = state.volumePercent.toFloat()
    }

    fun onDragDelta(
        dx: Float,
        dy: Float,
        width: Float,
        height: Float,
        durationMs: Long,
    ): VideoGestureState {
        if (state.isLocked || width <= 0f || height <= 0f) return state
        accumulatedDx += dx
        accumulatedDy += dy

        if (state.activeGesture == ActiveVideoGesture.NONE) {
            val absX = abs(accumulatedDx)
            val absY = abs(accumulatedDy)
            if (absX < dragDeadzonePx && absY < dragDeadzonePx) return state

            val chosen = if (absX > absY * 1.15f) {
                ActiveVideoGesture.SEEK
            } else {
                when (dragZone) {
                    GestureZone.LEFT -> ActiveVideoGesture.BRIGHTNESS
                    GestureZone.RIGHT -> ActiveVideoGesture.VOLUME
                    GestureZone.CENTER -> ActiveVideoGesture.NONE
                }
            }
            state = state.copy(activeGesture = chosen)
        }

        when (state.activeGesture) {
            ActiveVideoGesture.BRIGHTNESS -> {
                val delta = -accumulatedDy / (height * 0.65f)
                val next = (brightnessAnchor + delta).coerceIn(0.01f, 1.0f)
                state = state.copy(
                    brightnessFraction = next,
                    hudText = "亮度 ${(next * 100).toInt()}%",
                )
            }

            ActiveVideoGesture.VOLUME -> {
                val deltaPct = (-accumulatedDy / (height * 0.65f)) * 200f
                val nextPct = (volumeAnchor + deltaPct).toInt().coerceIn(0, 200)
                val suffix = if (nextPct > 100) " (软件增益)" else ""
                state = state.copy(
                    volumePercent = nextPct,
                    hudText = "音量 $nextPct%$suffix",
                )
            }

            ActiveVideoGesture.SEEK -> {
                val effectiveDuration = durationMs.coerceAtLeast(1_000L)
                // Full width swipe covers min(90s, duration) for smooth precision seeking
                val seekSpanMs = effectiveDuration.coerceAtMost(90_000L).coerceAtLeast(15_000L)
                val deltaMs = ((accumulatedDx / width) * seekSpanMs).toLong()
                val targetMs = (seekAnchorPositionMs + deltaMs).coerceIn(0L, effectiveDuration)
                val actualDelta = targetMs - seekAnchorPositionMs
                val sign = if (actualDelta >= 0L) "+" else "-"
                state = state.copy(
                    seekPreviewMs = targetMs,
                    seekDeltaMs = actualDelta,
                    hudText = "${MediaFormatters.formatDuration(targetMs)} ($sign${MediaFormatters.formatDuration(abs(actualDelta))})",
                )
            }

            else -> Unit
        }
        return state
    }

    /**
     * Finalizes the active drag gesture and returns the committed seek position if this was a SEEK drag.
     */
    fun onDragEnd(): Long? {
        val committedSeek = if (state.activeGesture == ActiveVideoGesture.SEEK) {
            state.seekPreviewMs
        } else {
            null
        }
        state = state.copy(
            activeGesture = ActiveVideoGesture.NONE,
            seekPreviewMs = null,
            seekDeltaMs = 0L,
            hudText = null,
        )
        return committedSeek
    }

    fun onPinchTransform(
        zoomFactor: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        width: Float,
        height: Float,
    ): VideoGestureState {
        if (state.isLocked) return state
        val nextScale = (state.zoomScale * zoomFactor).coerceIn(1.0f, 3.0f)
        val maxPanX = ((nextScale - 1f) * width * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((nextScale - 1f) * height * 0.5f).coerceAtLeast(0f)
        val nextPanX = if (nextScale <= 1.01f) 0f else (state.panX + panDeltaX).coerceIn(-maxPanX, maxPanX)
        val nextPanY = if (nextScale <= 1.01f) 0f else (state.panY + panDeltaY).coerceIn(-maxPanY, maxPanY)
        state = state.copy(
            activeGesture = ActiveVideoGesture.PINCH_ZOOM,
            zoomScale = nextScale,
            panX = nextPanX,
            panY = nextPanY,
            hudText = "画面缩放 ${(nextScale * 100).toInt()}%",
        )
        return state
    }

    fun onPinchEnd(): VideoGestureState {
        if (state.activeGesture == ActiveVideoGesture.PINCH_ZOOM) {
            state = state.copy(activeGesture = ActiveVideoGesture.NONE, hudText = null)
        }
        return state
    }

    fun resetZoom(): VideoGestureState {
        state = state.copy(
            zoomScale = 1.0f,
            panX = 0f,
            panY = 0f,
            hudText = "缩放已重置 100%",
        )
        return state
    }
}
