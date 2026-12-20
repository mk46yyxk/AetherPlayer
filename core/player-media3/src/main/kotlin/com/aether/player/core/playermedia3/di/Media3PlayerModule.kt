package com.aether.player.core.playermedia3.di

import com.aether.player.core.playerapi.AudioDspEffect
import com.aether.player.core.playerapi.AudioOutputRouter
import com.aether.player.core.playerapi.MediaEngine
import com.aether.player.core.playerapi.PlaybackController
import com.aether.player.core.playermedia3.AndroidAudioOutputRouter
import com.aether.player.core.playermedia3.DefaultPlaybackController
import com.aether.player.core.playermedia3.Media3PlaybackEngine
import com.aether.player.core.playermedia3.dsp.DynamicsProcessingEqEffect
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class Media3PlayerModule {

    @Binds
    @IntoSet
    abstract fun bindMedia3Engine(engine: Media3PlaybackEngine): MediaEngine

    @Binds
    @IntoSet
    abstract fun bindDynamicsProcessingEq(effect: DynamicsProcessingEqEffect): AudioDspEffect

    @Binds
    @Singleton
    abstract fun bindPlaybackController(controller: DefaultPlaybackController): PlaybackController

    @Binds
    @Singleton
    abstract fun bindAudioOutputRouter(router: AndroidAudioOutputRouter): AudioOutputRouter
}
