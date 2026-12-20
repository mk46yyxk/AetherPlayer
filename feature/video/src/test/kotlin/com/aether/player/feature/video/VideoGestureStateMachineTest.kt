package com.aether.player.feature.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoGestureStateMachineTest {

    @Test
    fun `left vertical drag adjusts brightness without interfering with volume or seek`() {
        val sm = VideoGestureStateMachine(initialBrightness = 0.5f, initialVolumePercent = 60)
        sm.onDragStart(startX = 100f, width = 1000f, currentPositionMs = 30_000L)

        // Small movement inside deadzone does not activate
        val stillNone = sm.onDragDelta(dx = 2f, dy = -5f, width = 1000f, height = 1000f, durationMs = 120_000L)
        assertEquals(ActiveVideoGesture.NONE, stillNone.activeGesture)

        // Vertical drag upward increases brightness
        val active = sm.onDragDelta(dx = 0f, dy = -130f, width = 1000f, height = 1000f, durationMs = 120_000L)
        assertEquals(ActiveVideoGesture.BRIGHTNESS, active.activeGesture)
        assertTrue(active.brightnessFraction > 0.65f)
        assertEquals(60, active.volumePercent)
        assertNull(sm.onDragEnd())
    }

    @Test
    fun `right vertical drag adjusts volume across 0 to 200 percent software boost`() {
        val sm = VideoGestureStateMachine(initialBrightness = 0.5f, initialVolumePercent = 90)
        sm.onDragStart(startX = 900f, width = 1000f, currentPositionMs = 10_000L)

        val boosted = sm.onDragDelta(dx = 0f, dy = -200f, width = 1000f, height = 1000f, durationMs = 120_000L)
        assertEquals(ActiveVideoGesture.VOLUME, boosted.activeGesture)
        assertTrue(boosted.volumePercent > 120)
        assertTrue(boosted.hudText.orEmpty().contains("软件增益"))

        // Clamp upper bound at 200%
        val maxBoost = sm.onDragDelta(dx = 0f, dy = -1000f, width = 1000f, height = 1000f, durationMs = 120_000L)
        assertEquals(200, maxBoost.volumePercent)
    }

    @Test
    fun `horizontal drag previews seek and commits target position on drag end`() {
        val sm = VideoGestureStateMachine()
        sm.onDragStart(startX = 500f, width = 1000f, currentPositionMs = 40_000L)

        val seeking = sm.onDragDelta(dx = 200f, dy = 5f, width = 1000f, height = 1000f, durationMs = 300_000L)
        assertEquals(ActiveVideoGesture.SEEK, seeking.activeGesture)
        assertNotNull(seeking.seekPreviewMs)
        assertTrue(seeking.seekPreviewMs!! > 40_000L)

        val committed = sm.onDragEnd()
        assertEquals(seeking.seekPreviewMs, committed)
        assertEquals(ActiveVideoGesture.NONE, sm.state.activeGesture)
    }

    @Test
    fun `double tap and long press speed behave accurately across screen zones`() {
        val sm = VideoGestureStateMachine()

        assertEquals(
            DoubleTapAction.SeekBy(-15_000L),
            sm.onDoubleTap(tapX = 100f, width = 1000f, doubleTapSeekSeconds = 15),
        )
        assertEquals(
            DoubleTapAction.TogglePlayPause,
            sm.onDoubleTap(tapX = 500f, width = 1000f, doubleTapSeekSeconds = 15),
        )
        assertEquals(
            DoubleTapAction.SeekBy(15_000L),
            sm.onDoubleTap(tapX = 900f, width = 1000f, doubleTapSeekSeconds = 15),
        )

        val boostedSpeed = sm.onLongPressStart(currentSpeed = 1.25f, boostSpeed = 2.0f)
        assertEquals(2.0f, boostedSpeed)
        assertTrue(sm.state.isLongPressSpeedActive)

        val restoredSpeed = sm.onLongPressEnd()
        assertEquals(1.25f, restoredSpeed)
        assertFalse(sm.state.isLongPressSpeedActive)
    }

    @Test
    fun `pinch zoom clamps scale and pan while child lock blocks all gestures`() {
        val sm = VideoGestureStateMachine()
        val zoomed = sm.onPinchTransform(2.0f, 50f, -30f, width = 1000f, height = 600f)
        assertEquals(2.0f, zoomed.zoomScale, 0.001f)
        assertEquals(50f, zoomed.panX, 0.001f)
        assertEquals(-30f, zoomed.panY, 0.001f)

        sm.resetZoom()
        assertEquals(1.0f, sm.state.zoomScale, 0.001f)
        assertEquals(0f, sm.state.panX, 0.001f)

        // Activate child lock
        sm.toggleLock()
        assertTrue(sm.state.isLocked)
        assertEquals(DoubleTapAction.Ignored, sm.onDoubleTap(100f, 1000f, 10))
        assertNull(sm.onLongPressStart(1.0f))
        sm.onDragStart(100f, 1000f, 5_000L)
        val lockedDrag = sm.onDragDelta(200f, 0f, 1000f, 1000f, 60_000L)
        assertEquals(ActiveVideoGesture.NONE, lockedDrag.activeGesture)
        assertEquals(1.0f, sm.onPinchTransform(2.5f, 10f, 10f, 1000f, 600f).zoomScale, 0.001f)
    }
}
