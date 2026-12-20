package com.aether.player.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.aether.player.core.database.dao.AudioTrackDao
import com.aether.player.core.database.dao.LibraryMetaDao
import com.aether.player.core.database.dao.PlaylistDao
import com.aether.player.core.database.dao.VideoItemDao
import com.aether.player.core.database.entity.AudioTrackEntity
import com.aether.player.core.database.entity.EqPresetEntity
import com.aether.player.core.database.entity.MediaSourceEntity
import com.aether.player.core.database.entity.PlaybackHistoryEntity
import com.aether.player.core.database.entity.PlaylistEntity
import com.aether.player.core.database.entity.PlaylistTrackCrossRefEntity
import com.aether.player.core.database.entity.VideoItemEntity
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        AudioTrackEntity::class,
        VideoItemEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRefEntity::class,
        PlaybackHistoryEntity::class,
        EqPresetEntity::class,
        MediaSourceEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AetherDatabase : RoomDatabase() {
    abstract fun audioTrackDao(): AudioTrackDao
    abstract fun videoItemDao(): VideoItemDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun libraryMetaDao(): LibraryMetaDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAetherDatabase(
        @ApplicationContext context: Context,
    ): AetherDatabase = Room.databaseBuilder(
        context,
        AetherDatabase::class.java,
        "aether_player.db",
    ).build()

    @Provides
    fun provideAudioTrackDao(db: AetherDatabase): AudioTrackDao = db.audioTrackDao()

    @Provides
    fun provideVideoItemDao(db: AetherDatabase): VideoItemDao = db.videoItemDao()

    @Provides
    fun providePlaylistDao(db: AetherDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideLibraryMetaDao(db: AetherDatabase): LibraryMetaDao = db.libraryMetaDao()
}
