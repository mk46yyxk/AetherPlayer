package com.aether.player.core.designsystem.component

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowFrameTest {
    private val screen = Size(1080f, 2400f)
    private val button = WindowLaunchBounds(908f, 2120f, 92f, 92f)

    @Test
    fun `opens from the actual small control and settles edge to edge`() {
        assertEquals(Rect(908f, 2120f, 1000f, 2212f), button.frameAt(screen, 0f))
        assertEquals(Rect(0f, 0f, 1080f, 2400f), button.frameAt(screen, 1.02f))
        var previous = button.frameAt(screen, 0f)
        for (step in 1..100) {
            val frame = button.frameAt(screen, step / 100f)
            assertTrue(frame.left <= previous.left && frame.top <= previous.top)
            assertTrue(frame.right >= previous.right && frame.bottom >= previous.bottom)
            previous = frame
        }
    }

    @Test
    fun `clipped row and rotated screen have valid frames`() {
        val row = WindowLaunchBounds(0f, 2370f, 1080f, 120f)
        assertEquals(30f, row.frameAt(screen, 0f).height, 0.001f)
        val rotated = row.frameAt(Size(2400f, 1080f), 0f)
        assertTrue(rotated.top >= 0f && rotated.bottom <= 1080f && rotated.height > 0f)
    }
}
