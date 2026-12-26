package com.aether.player.feature.music

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsColorTest {
    @Test
    fun scrimProtectsTheOppositeExtremeInEachTheme() {
        assertTrue(lyricScrimAlpha(Color.White, true) > lyricScrimAlpha(Color.Black, true))
        assertTrue(lyricScrimAlpha(Color.Black, false) > lyricScrimAlpha(Color.White, false))
    }

    @Test
    fun activeLineRemainsReadableOnFlatAlbumColors() {
        val samples = listOf(Color.White, Color.Black, Color.Yellow, Color.Cyan, Color.Blue, Color.Red, Color.Gray)
        for (dark in listOf(false, true)) {
            val surface = if (dark) Color(0xFF111318) else Color(0xFFF9F9FF)
            for (album in samples) {
                val background = surface.copy(alpha = lyricScrimAlpha(album, dark)).compositeOver(album)
                val fg = lyricHighlight(album, dark).luminance()
                val bg = background.luminance()
                val ratio = (maxOf(fg, bg) + 0.05f) / (minOf(fg, bg) + 0.05f)
                assertTrue("dark=$dark, cover=$album, contrast=$ratio", ratio >= 4.5f)
            }
        }
    }
}
