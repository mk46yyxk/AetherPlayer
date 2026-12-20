package com.aether.player.di

import com.aether.player.core.playerapi.AudioDspEffect
import com.aether.player.core.playerapi.LyricsProvider
import com.aether.player.core.playerapi.MediaDataSourcePlugin
import com.aether.player.core.playerapi.MediaEngine
import com.aether.player.core.playerapi.SubtitleProvider
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

/**
 * Declares empty multibinding sets for all pluggable SPI registries so feature/engine
 * plugins added in Phase 1-4 can contribute via @Binds @IntoSet without modifying :app.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SpiMultibindingModule {

    @Multibinds
    abstract fun bindMediaEngines(): Set<MediaEngine>

    @Multibinds
    abstract fun bindDataSourcePlugins(): Set<MediaDataSourcePlugin>

    @Multibinds
    abstract fun bindAudioDspEffects(): Set<AudioDspEffect>

    @Multibinds
    abstract fun bindLyricsProviders(): Set<LyricsProvider>

    @Multibinds
    abstract fun bindSubtitleProviders(): Set<SubtitleProvider>
}
