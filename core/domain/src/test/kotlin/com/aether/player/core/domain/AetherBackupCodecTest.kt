package com.aether.player.core.domain

import com.aether.player.core.domain.util.AetherBackupCodec
import com.aether.player.core.domain.util.AetherBackupSnapshot
import com.aether.player.core.domain.util.BackupPlaylistEntry
import com.aether.player.core.model.AppPreferences
import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.EqualizerPreset
import com.aether.player.core.model.ReplayGainMode
import com.aether.player.core.model.ThemeMode
import com.aether.player.core.model.UiDesignStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AetherBackupCodecTest {

    @Test
    fun `round-trips complete settings, DSP presets, and playlists as JSON`() {
        val original = AetherBackupSnapshot(
            schemaVersion = 1,
            exportedAtMs = 1_764_500_000_000L,
            preferences = AppPreferences(
                themeMode = ThemeMode.AMOLED,
                uiDesignStyle = UiDesignStyle.LIQUID_GLASS,
                pureDirectAudio = true,
                decoderMode = DecoderMode.MPV,
                doubleTapSeekSeconds = 15,
            ),
            dspConfig = AudioDspConfig(
                pureDirectEnabled = false,
                eqEnabled = true,
                replayGainMode = ReplayGainMode.ALBUM,
                crossfadeMs = 4000,
            ),
            customEqPresets = listOf(
                EqualizerPreset(
                    name = "HD800S Warm",
                    bandGainsDb = listOf(2f, 1.5f, 0.5f, 0f, 0f, -1f, -2f, 0f, 1f, 0.5f),
                    preampDb = -1.5f,
                ),
            ),
            playlists = listOf(
                BackupPlaylistEntry(
                    name = "深夜爵士无损",
                    trackPaths = listOf("/music/jazz01.flac", "/music/jazz02.dsf"),
                ),
            ),
        )

        val encoded = AetherBackupCodec.encode(original)
        assertTrue(encoded.contains("HD800S Warm"))
        assertTrue(encoded.contains("深夜爵士无损"))

        val decoded = AetherBackupCodec.decode(encoded)
        assertEquals(ThemeMode.AMOLED, decoded.preferences.themeMode)
        assertEquals(UiDesignStyle.LIQUID_GLASS, decoded.preferences.uiDesignStyle)
        assertEquals(DecoderMode.MPV, decoded.preferences.decoderMode)
        assertEquals(ReplayGainMode.ALBUM, decoded.dspConfig.replayGainMode)
        assertEquals(1, decoded.customEqPresets.size)
        assertEquals("HD800S Warm", decoded.customEqPresets[0].name)
        assertEquals(2, decoded.playlists[0].trackPaths.size)
        for (style in UiDesignStyle.entries) {
            val snapshot = original.copy(preferences = original.preferences.copy(uiDesignStyle = style))
            val restored = AetherBackupCodec.decode(AetherBackupCodec.encode(snapshot))
            assertEquals(style, restored.preferences.uiDesignStyle)
        }
    }
}
