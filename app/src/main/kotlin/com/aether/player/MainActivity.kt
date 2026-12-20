package com.aether.player

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.aether.player.core.designsystem.theme.AetherTheme
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.ThemeMode
import com.aether.player.ui.AetherAppShell
import com.aether.player.widget.AetherPlaybackWidget
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()
    private val isInPipModeState = mutableStateOf(false)
    private val isVideoPlayerActiveFlow = MutableStateFlow(false)

    private data class PipParamsKey(
        val isVideoPlayerActive: Boolean,
        val isPlaying: Boolean,
        val backgroundAudioEnabled: Boolean,
        val videoWidth: Int,
        val videoHeight: Int,
    )

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Graceful fallback if declined */ }

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_PIP_CONTROL) return
            when (intent.getIntExtra(EXTRA_PIP_CMD, -1)) {
                CMD_REWIND -> mainViewModel.playbackController.seekBy(-10_000L)
                CMD_TOGGLE_PLAY -> mainViewModel.playbackController.togglePlayPause()
                CMD_FORWARD -> mainViewModel.playbackController.seekBy(10_000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        handleIncomingIntent(intent)

        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter(ACTION_PIP_CONTROL),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        lifecycleScope.launch {
            combine(
                isVideoPlayerActiveFlow,
                mainViewModel.playbackState,
            ) { videoActive, state ->
                val videoItem = (state.currentMedia as? PlayableMedia.Video)?.item
                PipParamsKey(
                    isVideoPlayerActive = videoActive,
                    isPlaying = state.isPlaying,
                    backgroundAudioEnabled = state.backgroundAudioEnabled,
                    videoWidth = videoItem?.width ?: 0,
                    videoHeight = videoItem?.height ?: 0,
                )
            }
                .distinctUntilChanged()
                .collect {
                    updatePipParamsIfSupported()
                }
        }

        lifecycleScope.launch {
            mainViewModel.playbackState
                .map { Triple(it.currentMedia?.id, it.isPlaying, it.currentMedia?.title) }
                .distinctUntilChanged()
                .collect {
                    withContext(Dispatchers.IO) {
                        runCatching { AetherPlaybackWidget().updateAll(applicationContext) }
                    }
                }
        }

        setContent {
            val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
            val playbackState by mainViewModel.playbackState.collectAsStateWithLifecycle()
            val isVideoPlayerActive by isVideoPlayerActiveFlow.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDark = when (preferences.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.AMOLED -> true
            }

            DisposableEffect(useDark, isVideoPlayerActive) {
                val useDarkSystemBars = useDark || isVideoPlayerActive
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkSystemBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                    navigationBarStyle = if (useDarkSystemBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                onDispose {}
            }

            AetherTheme(
                themeMode = preferences.themeMode,
                useDynamicColor = preferences.useDynamicColor,
                designStyle = preferences.uiDesignStyle,
            ) {
                AetherAppShell(
                    playbackState = playbackState,
                    playbackController = mainViewModel.playbackController,
                    externalOpenEvents = mainViewModel.externalOpenEvents,
                    isInPictureInPicture = isInPipModeState.value,
                    onRequestPip = { enterVideoPipMode() },
                    onVideoPlayerActiveChanged = { active ->
                        isVideoPlayerActiveFlow.value = active
                    },
                    onTogglePlayPause = mainViewModel::togglePlayPause,
                    onSkipNext = mainViewModel::skipToNext,
                )
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = mainViewModel.playbackState.value
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            isVideoPlayerActiveFlow.value &&
            state.isPlaying &&
            !state.backgroundAudioEnabled
        ) {
            enterVideoPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    private fun enterVideoPipMode() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            enterPictureInPictureMode(buildPipParams())
        }
    }

    private fun updatePipParamsIfSupported() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            setPictureInPictureParams(buildPipParams())
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val state = mainViewModel.playbackState.value
        val videoItem = (state.currentMedia as? PlayableMedia.Video)?.item
        val aspectRatio = if (videoItem != null && videoItem.width > 0 && videoItem.height > 0) {
            val ratio = videoItem.width.toFloat() / videoItem.height.toFloat()
            when {
                ratio < 0.45f -> Rational(9, 20)
                ratio > 2.35f -> Rational(21, 9)
                else -> Rational(videoItem.width, videoItem.height)
            }
        } else {
            Rational(16, 9)
        }

        val actions = listOf(
            createPipRemoteAction(
                cmd = CMD_REWIND,
                iconRes = android.R.drawable.ic_media_rew,
                title = "快退 10 秒",
            ),
            createPipRemoteAction(
                cmd = CMD_TOGGLE_PLAY,
                iconRes = if (state.isPlaying) {
                    android.R.drawable.ic_media_pause
                } else {
                    android.R.drawable.ic_media_play
                },
                title = if (state.isPlaying) "暂停" else "播放",
            ),
            createPipRemoteAction(
                cmd = CMD_FORWARD,
                iconRes = android.R.drawable.ic_media_ff,
                title = "快进 10 秒",
            ),
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspectRatio)
            .setActions(actions)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val autoEnter = isVideoPlayerActiveFlow.value && state.isPlaying && !state.backgroundAudioEnabled
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }

        return builder.build()
    }

    private fun createPipRemoteAction(
        cmd: Int,
        iconRes: Int,
        title: String,
    ): RemoteAction {
        val intent = Intent(ACTION_PIP_CONTROL)
            .setPackage(packageName)
            .putExtra(EXTRA_PIP_CMD, cmd)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            cmd,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return RemoteAction(
            Icon.createWithResource(this, iconRes),
            title,
            title,
            pendingIntent,
        )
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val dataUri = intent.data ?: return
        val displayName = resolveDisplayName(dataUri)
        mainViewModel.handleExternalMedia(
            uri = dataUri.toString(),
            mimeType = intent.type ?: contentResolver.getType(dataUri),
            displayName = displayName,
        )
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    companion object {
        private const val ACTION_PIP_CONTROL = "com.aether.player.ACTION_PIP_CONTROL"
        private const val EXTRA_PIP_CMD = "extra_pip_cmd"
        private const val CMD_REWIND = 101
        private const val CMD_TOGGLE_PLAY = 102
        private const val CMD_FORWARD = 103
    }
}
