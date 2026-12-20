package com.aether.player.core.playermedia3.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aether.player.core.playermedia3.Media3PlayerHolder
import com.aether.player.core.playermedia3.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Foreground MediaSessionService exposing AetherPlayer to lockscreen, notification shade,
 * Bluetooth AVRCP headsets, and Android system Output Switcher.
 */
@AndroidEntryPoint
@OptIn(UnstableApi::class)
class AetherMediaSessionService : MediaSessionService() {

    @Inject
    lateinit var playerHolder: Media3PlayerHolder

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setNotificationId(NOTIFICATION_ID)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.aether_playback_notification_channel)
            .build()
        setMediaNotificationProvider(notificationProvider)
        setShowNotificationForIdlePlayer(SHOW_NOTIFICATION_FOR_IDLE_PLAYER_NEVER)

        val sessionBuilder = MediaSession.Builder(this, playerHolder.player)
        buildSessionActivityPendingIntent()?.let { sessionBuilder.setSessionActivity(it) }

        val session = sessionBuilder.build()
        mediaSession = session
        // Explicitly register session so Media3 MediaNotificationManager monitors playback
        // and manages foreground promotion even without an external MediaController binding.
        addSession(session)

        playerHolder.onPlayerReplaced = { updatedPlayer ->
            mediaSession?.player = updatedPlayer
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val startedAsForeground = intent?.getBooleanExtra(EXTRA_STARTED_AS_FOREGROUND, false) == true
        if (startedAsForeground) {
            // Immediately satisfy Android's startForegroundService() contract using the same
            // channel & notification ID so Media3's MediaStyle notification seamlessly replaces it.
            runCatching {
                ensureNotificationChannel()
                val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                }
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    buildBootstrapNotification(),
                    fgType,
                )
            }
        }

        val result = super.onStartCommand(intent, flags, startId)
        mediaSession?.let { session ->
            runCatching {
                onUpdateNotification(session, /* startInForegroundRequired = */ startedAsForeground)
            }
        }
        return result
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        playerHolder.onPlayerReplaced = null
        mediaSession?.let { session ->
            runCatching { removeSession(session) }
            session.release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.aether_playback_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildBootstrapNotification(): Notification {
        val title = mediaSession?.player?.mediaMetadata?.title?.takeIf { it.isNotBlank() }
            ?: "AetherPlayer"
        val artist = mediaSession?.player?.mediaMetadata?.artist?.takeIf { it.isNotBlank() }
            ?: "正在播放媒体"
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(androidx.media3.session.R.drawable.media3_notification_small_icon)
            .setContentTitle(title)
            .setContentText(artist)
            .setOngoing(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        buildSessionActivityPendingIntent()?.let { builder.setContentIntent(it) }
        return builder.build()
    }

    private fun buildSessionActivityPendingIntent(): PendingIntent? {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        } ?: return null
        return PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "aether_media_playback_channel"
        const val NOTIFICATION_ID = DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID
        const val EXTRA_STARTED_AS_FOREGROUND = "com.aether.player.EXTRA_STARTED_AS_FOREGROUND"
    }
}
