package com.aether.player.core.playermpv

import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.playerapi.EnginePriority
import org.junit.Assert.assertEquals
import org.junit.Test

class MpvFormatPolicyTest {

    @Test
    fun `claims PREFERRED for long-tail DSD, APE, WavPack, and RMVB formats`() {
        val dsd = PlayableMedia.External("1", "file:///hi-fi/symphony.dsf", "symphony.dsf", MediaType.AUDIO)
        val ape = PlayableMedia.External("2", "file:///hi-fi/classic.ape", "classic.ape", MediaType.AUDIO)
        val wv = PlayableMedia.External("3", "file:///hi-fi/live.wv", "live.wv", MediaType.AUDIO)
        val rmvb = PlayableMedia.External("4", "file:///movies/old.rmvb", "old.rmvb", MediaType.VIDEO)

        assertEquals(EnginePriority.PREFERRED, MpvFormatPolicy.evaluatePriority(dsd))
        assertEquals(EnginePriority.PREFERRED, MpvFormatPolicy.evaluatePriority(ape))
        assertEquals(EnginePriority.PREFERRED, MpvFormatPolicy.evaluatePriority(wv))
        assertEquals(EnginePriority.PREFERRED, MpvFormatPolicy.evaluatePriority(rmvb))
    }

    @Test
    fun `yields FALLBACK for standard FLAC and MKV so Media3 stays default in AUTO mode`() {
        val flac = PlayableMedia.Audio(
            AudioTrack("a1", "content://1", "/music/song.flac", "/music", "Song"),
        )
        val mkv = PlayableMedia.External("v1", "file:///movies/4k.mkv", "4k.mkv", MediaType.VIDEO)

        assertEquals(EnginePriority.FALLBACK, MpvFormatPolicy.evaluatePriority(flac))
        assertEquals(EnginePriority.FALLBACK, MpvFormatPolicy.evaluatePriority(mkv))
    }
}
