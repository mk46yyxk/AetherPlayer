package com.aether.player.core.playerapi

import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.ExternalSubtitleAttachment
import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.model.LyricsLine
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.RepeatMode
import com.aether.player.core.model.SubtitleStyle
import com.aether.player.core.model.VideoAspectRatio
import com.aether.player.core.model.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SpiContractsTest {

    private class FakeEngine(
        override val engineId: EngineId,
        private val priorityForMedia: (PlayableMedia) -> EnginePriority,
    ) : MediaEngine {
        override val displayName: String = engineId.name
        override val playbackState: StateFlow<PlaybackState> = MutableStateFlow(PlaybackState())
        override fun supports(media: PlayableMedia): EnginePriority = priorityForMedia(media)
        override suspend fun loadQueue(items: List<PlayableMedia>, startIndex: Int, startPositionMs: Long, autoPlay: Boolean) = Unit
        override fun play() = Unit
        override fun pause() = Unit
        override fun togglePlayPause() = Unit
        override fun stop() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun seekBy(deltaMs: Long) = Unit
        override fun skipToNext() = Unit
        override fun skipToPrevious() = Unit
        override fun skipToQueueIndex(index: Int) = Unit
        override fun playNext(media: PlayableMedia) = Unit
        override fun addToQueue(media: PlayableMedia) = Unit
        override fun removeFromQueue(index: Int) = Unit
        override fun moveQueueItem(fromIndex: Int, toIndex: Int) = Unit
        override fun clearQueue() = Unit
        override fun setPlaybackSpeed(speed: Float) = Unit
        override fun setRepeatMode(mode: RepeatMode) = Unit
        override fun setShuffleEnabled(enabled: Boolean) = Unit
        override fun applyDspConfig(config: AudioDspConfig) = Unit
        override fun setVolume(volume: Float) = Unit
        override fun selectTrack(trackId: String) = Unit
        override fun disableSubtitleTrack() = Unit
        override fun attachExternalSubtitle(subtitle: ExternalSubtitleAttachment) = Unit
        override fun setSubtitleStyle(style: SubtitleStyle) = Unit
        override fun setDecoderMode(mode: DecoderMode) = Unit
        override fun setAspectRatio(ratio: VideoAspectRatio) = Unit
        override fun setVolumeBoostPercent(percent: Int) = Unit
        override fun setBackgroundAudioEnabled(enabled: Boolean) = Unit
        override fun setAbLoopPointA(positionMs: Long?) = Unit
        override fun setAbLoopPointB(positionMs: Long?) = Unit
        override fun clearAbLoop() = Unit
        override fun setAudioDelayMs(delayMs: Long) = Unit
        override fun setSubtitleDelayMs(delayMs: Long) = Unit
        override fun attachVideoSurface(handle: VideoSurfaceHandle) = Unit
        override fun detachVideoSurface() = Unit
        override fun release() = Unit
    }

    @Test
    fun `MediaEngineRouter chooses highest priority engine and respects MPV preference`() {
        val media3 = FakeEngine(EngineId.MEDIA3) { media ->
            if (media.uri.endsWith(".dsf")) EnginePriority.UNSUPPORTED else EnginePriority.PREFERRED
        }
        val mpv = FakeEngine(EngineId.MPV) { media ->
            if (media.uri.endsWith(".dsf")) EnginePriority.PREFERRED else EnginePriority.FALLBACK
        }
        val router = MediaEngineRouter(setOf(media3, mpv))

        val flac = PlayableMedia.External("1", "file:///song.flac", "song.flac", MediaType.AUDIO)
        val dsd = PlayableMedia.External("2", "file:///track.dsf", "track.dsf", MediaType.AUDIO)

        assertEquals(EngineId.MEDIA3, router.selectEngine(flac, DecoderMode.AUTO)?.engineId)
        assertEquals(EngineId.MPV, router.selectEngine(dsd, DecoderMode.AUTO)?.engineId)
        assertEquals(EngineId.MPV, router.selectEngine(flac, DecoderMode.MPV)?.engineId)
    }

    @Test
    fun `LyricsResolver queries providers in ascending priority order`() = runTest {
        val track = AudioTrack(
            id = "t1",
            uri = "file:///a.flac",
            filePath = "/a.flac",
            folderPath = "/",
            title = "Test",
        )
        val lowPriority = object : LyricsProvider {
            override val providerId: String = "embedded"
            override val priority: Int = 20
            override suspend fun loadLyrics(track: AudioTrack): LyricsDocument =
                LyricsDocument(listOf(LyricsLine(0, text = "Embedded")), source = "embedded")
        }
        val highPriority = object : LyricsProvider {
            override val providerId: String = "local-lrc"
            override val priority: Int = 10
            override suspend fun loadLyrics(track: AudioTrack): LyricsDocument =
                LyricsDocument(listOf(LyricsLine(0, text = "Local LRC")), source = "local-lrc")
        }

        val resolved = LyricsResolver(setOf(lowPriority, highPriority)).resolve(track)
        assertNotNull(resolved)
        assertEquals("local-lrc", resolved?.source)
    }

    @Test
    fun `SubtitleAggregator orders by provider priority and deduplicates URIs`() = runTest {
        val video = VideoItem("v1", "file:///m.mkv", "/m.mkv", "/", "Movie")
        val p1 = object : SubtitleProvider {
            override val providerId: String = "embedded"
            override val priority: Int = 10
            override suspend fun findSubtitles(video: VideoItem) = listOf(
                SubtitleCandidate("sub://1", "CHS", "zh", "text/x-ssa", "embedded", true),
            )
        }
        val p2 = object : SubtitleProvider {
            override val providerId: String = "local"
            override val priority: Int = 20
            override suspend fun findSubtitles(video: VideoItem) = listOf(
                SubtitleCandidate("sub://1", "Duplicate", "zh", "text/x-ssa", "local", false),
                SubtitleCandidate("file:///m.srt", "External SRT", "zh", "application/x-subrip", "local", false),
            )
        }

        val results = SubtitleAggregator(setOf(p2, p1)).discoverAll(video)
        assertEquals(2, results.size)
        assertEquals("embedded", results[0].sourceProviderId)
        assertEquals("file:///m.srt", results[1].uri)
    }
}
