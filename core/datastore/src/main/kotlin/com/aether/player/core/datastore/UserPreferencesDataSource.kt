package com.aether.player.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aether.player.core.model.AppPreferences
import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.ReplayGainMode
import com.aether.player.core.model.SubtitleStyle
import com.aether.player.core.model.ThemeMode
import com.aether.player.core.model.UiDesignStyle
import com.aether.player.core.model.VideoAspectRatio
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.aetherPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aether_user_preferences",
)

@Singleton
class UserPreferencesDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val UI_DESIGN_STYLE = stringPreferencesKey("ui_design_style")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val PURE_DIRECT_AUDIO = booleanPreferencesKey("pure_direct_audio")
        val PREFER_BIT_PERFECT_USB = booleanPreferencesKey("prefer_bit_perfect_usb")
        val ENABLE_FLOAT_AUDIO = booleanPreferencesKey("enable_float_audio")
        val DECODER_MODE = stringPreferencesKey("decoder_mode")
        val VIDEO_ASPECT_RATIO = stringPreferencesKey("video_aspect_ratio")
        val DOUBLE_TAP_SEEK_SECONDS = intPreferencesKey("double_tap_seek_seconds")
        val REMEMBER_VIDEO_POSITION = booleanPreferencesKey("remember_video_position")
        val MIN_AUDIO_DURATION_SEC = intPreferencesKey("min_audio_duration_sec")

        val SUB_FONT_SIZE_SP = floatPreferencesKey("sub_font_size_sp")
        val SUB_TEXT_COLOR_ARGB = longPreferencesKey("sub_text_color_argb")
        val SUB_STROKE_COLOR_ARGB = longPreferencesKey("sub_stroke_color_argb")
        val SUB_BG_COLOR_ARGB = longPreferencesKey("sub_bg_color_argb")
        val SUB_BOTTOM_PADDING = floatPreferencesKey("sub_bottom_padding")
        val SUB_BOLD = booleanPreferencesKey("sub_bold")

        // DSP configuration keys
        val DSP_EQ_ENABLED = booleanPreferencesKey("dsp_eq_enabled")
        val DSP_ACTIVE_PRESET_ID = longPreferencesKey("dsp_active_preset_id")
        val DSP_REPLAY_GAIN_MODE = stringPreferencesKey("dsp_replay_gain_mode")
        val DSP_BASS_BOOST = floatPreferencesKey("dsp_bass_boost")
        val DSP_CHANNEL_BALANCE = floatPreferencesKey("dsp_channel_balance")
        val DSP_MONO_DOWNMIX = booleanPreferencesKey("dsp_mono_downmix")
        val DSP_SKIP_SILENCE = booleanPreferencesKey("dsp_skip_silence")
        val DSP_CROSSFADE_MS = intPreferencesKey("dsp_crossfade_ms")
    }

    val dspConfig: Flow<AudioDspConfig> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            AudioDspConfig(
                pureDirectEnabled = prefs[Keys.PURE_DIRECT_AUDIO] ?: false,
                eqEnabled = prefs[Keys.DSP_EQ_ENABLED] ?: false,
                activePresetId = prefs[Keys.DSP_ACTIVE_PRESET_ID],
                replayGainMode = prefs[Keys.DSP_REPLAY_GAIN_MODE]
                    ?.let { runCatching { ReplayGainMode.valueOf(it) }.getOrNull() }
                    ?: ReplayGainMode.OFF,
                bassBoostStrength = (prefs[Keys.DSP_BASS_BOOST] ?: 0f).coerceIn(0f, 1f),
                channelBalance = (prefs[Keys.DSP_CHANNEL_BALANCE] ?: 0f).coerceIn(-1f, 1f),
                monoDownmix = prefs[Keys.DSP_MONO_DOWNMIX] ?: false,
                skipSilence = prefs[Keys.DSP_SKIP_SILENCE] ?: false,
                crossfadeMs = (prefs[Keys.DSP_CROSSFADE_MS] ?: 0).coerceIn(0, 12_000),
            )
        }

    val preferences: Flow<AppPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            AppPreferences(
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                uiDesignStyle = prefs[Keys.UI_DESIGN_STYLE]
                    ?.let { runCatching { UiDesignStyle.valueOf(it) }.getOrNull() }
                    ?: UiDesignStyle.SOLID,
                useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: true,
                pureDirectAudio = prefs[Keys.PURE_DIRECT_AUDIO] ?: false,
                preferBitPerfectUsb = prefs[Keys.PREFER_BIT_PERFECT_USB] ?: true,
                enableFloatAudioOutput = prefs[Keys.ENABLE_FLOAT_AUDIO] ?: true,
                decoderMode = prefs[Keys.DECODER_MODE]
                    ?.let { runCatching { DecoderMode.valueOf(it) }.getOrNull() }
                    ?: DecoderMode.AUTO,
                defaultVideoAspectRatio = prefs[Keys.VIDEO_ASPECT_RATIO]
                    ?.let { runCatching { VideoAspectRatio.valueOf(it) }.getOrNull() }
                    ?: VideoAspectRatio.FIT,
                doubleTapSeekSeconds = prefs[Keys.DOUBLE_TAP_SEEK_SECONDS] ?: 10,
                rememberVideoPosition = prefs[Keys.REMEMBER_VIDEO_POSITION] ?: true,
                minAudioDurationSec = prefs[Keys.MIN_AUDIO_DURATION_SEC] ?: 15,
                subtitleStyle = SubtitleStyle(
                    fontSizeSp = prefs[Keys.SUB_FONT_SIZE_SP] ?: 18f,
                    textColorArgb = prefs[Keys.SUB_TEXT_COLOR_ARGB] ?: 0xFFFFFFFF,
                    strokeColorArgb = prefs[Keys.SUB_STROKE_COLOR_ARGB] ?: 0xCC000000,
                    backgroundColorArgb = prefs[Keys.SUB_BG_COLOR_ARGB] ?: 0x44000000,
                    bottomPaddingFraction = prefs[Keys.SUB_BOTTOM_PADDING] ?: 0.08f,
                    bold = prefs[Keys.SUB_BOLD] ?: false,
                ),
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUiDesignStyle(style: UiDesignStyle) {
        dataStore.edit { it[Keys.UI_DESIGN_STYLE] = style.name }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setPureDirectAudio(enabled: Boolean) {
        dataStore.edit { it[Keys.PURE_DIRECT_AUDIO] = enabled }
    }

    suspend fun setPreferBitPerfectUsb(enabled: Boolean) {
        dataStore.edit { it[Keys.PREFER_BIT_PERFECT_USB] = enabled }
    }

    suspend fun setEnableFloatAudioOutput(enabled: Boolean) {
        dataStore.edit { it[Keys.ENABLE_FLOAT_AUDIO] = enabled }
    }

    suspend fun setDecoderMode(mode: DecoderMode) {
        dataStore.edit { it[Keys.DECODER_MODE] = mode.name }
    }

    suspend fun setDefaultVideoAspectRatio(ratio: VideoAspectRatio) {
        dataStore.edit { it[Keys.VIDEO_ASPECT_RATIO] = ratio.name }
    }

    suspend fun setDoubleTapSeekSeconds(seconds: Int) {
        dataStore.edit { it[Keys.DOUBLE_TAP_SEEK_SECONDS] = seconds.coerceIn(5, 60) }
    }

    suspend fun setRememberVideoPosition(enabled: Boolean) {
        dataStore.edit { it[Keys.REMEMBER_VIDEO_POSITION] = enabled }
    }

    suspend fun setMinAudioDurationSec(seconds: Int) {
        dataStore.edit { it[Keys.MIN_AUDIO_DURATION_SEC] = seconds.coerceAtLeast(0) }
    }

    suspend fun updateSubtitleStyle(style: SubtitleStyle) {
        dataStore.edit {
            it[Keys.SUB_FONT_SIZE_SP] = style.fontSizeSp
            it[Keys.SUB_TEXT_COLOR_ARGB] = style.textColorArgb
            it[Keys.SUB_STROKE_COLOR_ARGB] = style.strokeColorArgb
            it[Keys.SUB_BG_COLOR_ARGB] = style.backgroundColorArgb
            it[Keys.SUB_BOTTOM_PADDING] = style.bottomPaddingFraction
            it[Keys.SUB_BOLD] = style.bold
        }
    }

    suspend fun updateDspConfig(config: AudioDspConfig) {
        dataStore.edit {
            it[Keys.PURE_DIRECT_AUDIO] = config.pureDirectEnabled
            it[Keys.DSP_EQ_ENABLED] = config.eqEnabled
            val presetId = config.activePresetId
            if (presetId != null) {
                it[Keys.DSP_ACTIVE_PRESET_ID] = presetId
            } else {
                it.remove(Keys.DSP_ACTIVE_PRESET_ID)
            }
            it[Keys.DSP_REPLAY_GAIN_MODE] = config.replayGainMode.name
            it[Keys.DSP_BASS_BOOST] = config.bassBoostStrength.coerceIn(0f, 1f)
            it[Keys.DSP_CHANNEL_BALANCE] = config.channelBalance.coerceIn(-1f, 1f)
            it[Keys.DSP_MONO_DOWNMIX] = config.monoDownmix
            it[Keys.DSP_SKIP_SILENCE] = config.skipSilence
            it[Keys.DSP_CROSSFADE_MS] = config.crossfadeMs.coerceIn(0, 12_000)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.aetherPreferencesDataStore
}
