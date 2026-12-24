package com.aether.player.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED,
}

@Serializable
enum class UiDesignStyle {
    SOLID,
    LIQUID_GLASS,
    ACRYLIC,
}

@Serializable
data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val uiDesignStyle: UiDesignStyle = UiDesignStyle.SOLID,
    val useDynamicColor: Boolean = true,
    val pureDirectAudio: Boolean = false,
    val preferBitPerfectUsb: Boolean = true,
    val enableFloatAudioOutput: Boolean = true,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val defaultVideoAspectRatio: VideoAspectRatio = VideoAspectRatio.FIT,
    val doubleTapSeekSeconds: Int = 10,
    val rememberVideoPosition: Boolean = true,
    val minAudioDurationSec: Int = 15,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
)

@Serializable
enum class MediaSourceType {
    LOCAL_STORAGE,
    SAF_TREE,
    SMB,
    WEBDAV,
    HTTP_STREAM,
}

@Serializable
data class MediaSourceConfig(
    val id: Long = 0L,
    val name: String,
    val type: MediaSourceType,
    val rootUri: String,
    val isEnabled: Boolean = true,
    val isExcluded: Boolean = false,
)

@Serializable
data class BrowseEntry(
    val uri: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val lastModifiedMs: Long = 0L,
    val mediaType: MediaType? = null,
    val mimeType: String? = null,
)
