package com.aether.player.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

@Serializable
data object MusicRoute

@Serializable
data object VideoRoute

@Serializable
data object BrowseRoute

@Serializable
data object SettingsRoute

@Serializable
data object MusicPlayerRoute

@Serializable
data object VideoPlayerRoute

@Serializable
data object DspRoute

enum class TopLevelDestination(
    val route: Any,
    val label: String,
    val icon: ImageVector,
) {
    MUSIC(MusicRoute, "音乐", Icons.Rounded.LibraryMusic),
    VIDEO(VideoRoute, "视频", Icons.Rounded.Movie),
    BROWSE(BrowseRoute, "浏览", Icons.Rounded.FolderOpen),
    SETTINGS(SettingsRoute, "设置", Icons.Rounded.Settings),
}
