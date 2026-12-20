package com.aether.player.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.aether.player.MainActivity
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.playerapi.PlaybackController
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetPlaybackEntryPoint {
    fun playbackController(): PlaybackController
}

private val KEY_CMD = ActionParameters.Key<String>("cmd")

class WidgetPlaybackAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val controller = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetPlaybackEntryPoint::class.java,
        ).playbackController()

        when (parameters[KEY_CMD]) {
            "prev" -> controller.skipToPrevious()
            "toggle" -> controller.togglePlayPause()
            "next" -> controller.skipToNext()
        }
        AetherPlaybackWidget().updateAll(context)
    }
}

class AetherPlaybackWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val controller = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetPlaybackEntryPoint::class.java,
        ).playbackController()
        val state = controller.playbackState.value
        val activeMedia = state.currentMedia

        val title = activeMedia?.title ?: "AetherPlayer"
        val subtitle = when (activeMedia) {
            is PlayableMedia.Audio -> listOf(activeMedia.track.artist, activeMedia.track.qualityBadge)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { "无损音乐" }
            is PlayableMedia.Video -> activeMedia.item.resolutionBadge.ifBlank { "视频播放" }
            is PlayableMedia.External -> "外部媒体"
            null -> "点击打开无损播放器"
        }

        provideContent {
            GlanceTheme {
                WidgetContent(
                    title = title,
                    subtitle = subtitle,
                    isPlaying = state.isPlaying,
                )
            }
        }
    }

    @Composable
    private fun WidgetContent(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(GlanceTheme.colors.surface)
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = title,
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = subtitle,
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                    ),
                )
            }

            Spacer(modifier = GlanceModifier.width(8.dp))

            WidgetControlPill("⏮", "prev")
            Spacer(modifier = GlanceModifier.width(6.dp))
            WidgetControlPill(if (isPlaying) "⏸" else "▶", "toggle")
            Spacer(modifier = GlanceModifier.width(6.dp))
            WidgetControlPill("⏭", "next")
        }
    }

    @Composable
    private fun WidgetControlPill(label: String, cmd: String) {
        Text(
            text = label,
            style = TextStyle(
                color = GlanceTheme.colors.onPrimaryContainer,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
            modifier = GlanceModifier
                .cornerRadius(12.dp)
                .background(GlanceTheme.colors.primaryContainer)
                .clickable(actionRunCallback<WidgetPlaybackAction>(actionParametersOf(KEY_CMD to cmd)))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

class AetherPlaybackWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AetherPlaybackWidget()
}
