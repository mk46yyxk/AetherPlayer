package com.aether.player.core.domain.util

import com.aether.player.core.model.AppPreferences
import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.EqualizerPreset
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupPlaylistEntry(
    val name: String,
    val trackPaths: List<String>,
)

@Serializable
data class AetherBackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long = 0L,
    val preferences: AppPreferences = AppPreferences(),
    val dspConfig: AudioDspConfig = AudioDspConfig(),
    val customEqPresets: List<EqualizerPreset> = emptyList(),
    val playlists: List<BackupPlaylistEntry> = emptyList(),
)

data class BackupRestoreSummary(
    val restoredPreferences: Boolean,
    val restoredEqPresets: Int,
    val restoredPlaylists: Int,
)

object AetherBackupCodec {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(snapshot: AetherBackupSnapshot): String = json.encodeToString(snapshot)

    fun decode(rawJson: String): AetherBackupSnapshot = json.decodeFromString(rawJson)
}
