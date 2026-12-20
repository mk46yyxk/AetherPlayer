package com.aether.player.core.playermedia3

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import com.aether.player.core.model.AudioOutputMode
import com.aether.player.core.playerapi.AudioOutputDeviceInfo
import com.aether.player.core.playerapi.AudioOutputRouter
import com.aether.player.core.playerapi.AudioOutputState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SPI #3 implementation: Observes active Android audio output devices and negotiates
 * Android 14+ (API 34) USB DAC BIT_PERFECT mixer attributes when Pure Direct is active.
 */
@Singleton
class AndroidAudioOutputRouter @Inject constructor(
    @ApplicationContext private val context: Context,
) : AudioOutputRouter {

    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _outputState = MutableStateFlow(AudioOutputState())
    override fun observeOutputState(): Flow<AudioOutputState> = _outputState.asStateFlow()

    private var lastNegotiatedUsbDevice: AudioDeviceInfo? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshConnectedDevice()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshConnectedDevice()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        refreshConnectedDevice()
    }

    override suspend fun negotiateOutput(
        sampleRateHz: Int,
        bitDepth: Int,
        channels: Int,
        pureDirect: Boolean,
        preferBitPerfectUsb: Boolean,
    ): AudioOutputState {
        val activeAndroidDevice = findPreferredOutputDevice()
        val deviceInfo = activeAndroidDevice?.toDeviceInfo()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            activeAndroidDevice != null &&
            isUsbAudioDevice(activeAndroidDevice) &&
            preferBitPerfectUsb &&
            pureDirect &&
            sampleRateHz > 0
        ) {
            val negotiated = tryApplyBitPerfectUsb(
                device = activeAndroidDevice,
                sampleRateHz = sampleRateHz,
                bitDepth = bitDepth,
                channels = channels,
            )
            if (negotiated != null) {
                lastNegotiatedUsbDevice = activeAndroidDevice
                val state = AudioOutputState(
                    activeDevice = deviceInfo,
                    activeMode = AudioOutputMode.BIT_PERFECT_USB,
                    negotiatedSampleRateHz = negotiated.format.sampleRate,
                    negotiatedBitDepth = bitDepth.takeIf { it > 0 } ?: 24,
                )
                _outputState.value = state
                return state
            }
        }

        clearPreferredOutput()
        val fallbackState = AudioOutputState(
            activeDevice = deviceInfo,
            activeMode = AudioOutputMode.FLOAT_PCM,
            negotiatedSampleRateHz = sampleRateHz,
            negotiatedBitDepth = bitDepth,
        )
        _outputState.value = fallbackState
        return fallbackState
    }

    override suspend fun clearPreferredOutput() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val device = lastNegotiatedUsbDevice ?: return
            runCatching {
                val mediaAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                audioManager.clearPreferredMixerAttributes(mediaAttrs, device)
            }
            lastNegotiatedUsbDevice = null
        }
    }

    private fun tryApplyBitPerfectUsb(
        device: AudioDeviceInfo,
        sampleRateHz: Int,
        bitDepth: Int,
        channels: Int,
    ): AudioMixerAttributes? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        return runCatching {
            val supported = audioManager.getSupportedMixerAttributes(device)
            val bitPerfectCandidates = supported.filter {
                it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
            }
            if (bitPerfectCandidates.isEmpty()) return null

            val desiredEncoding = when (bitDepth) {
                16 -> AudioFormat.ENCODING_PCM_16BIT
                24 -> AudioFormat.ENCODING_PCM_24BIT_PACKED
                32 -> AudioFormat.ENCODING_PCM_32BIT
                else -> AudioFormat.ENCODING_PCM_24BIT_PACKED
            }
            val desiredMask = if (channels <= 1) {
                AudioFormat.CHANNEL_OUT_MONO
            } else {
                AudioFormat.CHANNEL_OUT_STEREO
            }

            val best = bitPerfectCandidates.firstOrNull { attr ->
                attr.format.sampleRate == sampleRateHz &&
                    attr.format.encoding == desiredEncoding &&
                    attr.format.channelMask == desiredMask
            } ?: bitPerfectCandidates.firstOrNull { attr ->
                attr.format.sampleRate == sampleRateHz
            } ?: return null

            val mediaAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            if (audioManager.setPreferredMixerAttributes(mediaAttrs, device, best)) {
                best
            } else {
                null
            }
        }.getOrNull()
    }

    private fun refreshConnectedDevice() {
        val device = findPreferredOutputDevice()?.toDeviceInfo()
        _outputState.value = _outputState.value.copy(activeDevice = device)
    }

    private fun findPreferredOutputDevice(): AudioDeviceInfo? {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.firstOrNull { isUsbAudioDevice(it) }
            ?: outputs.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            }
            ?: outputs.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?: outputs.firstOrNull()
    }

    private fun isUsbAudioDevice(device: AudioDeviceInfo): Boolean =
        device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            device.type == AudioDeviceInfo.TYPE_USB_HEADSET

    private fun AudioDeviceInfo.toDeviceInfo(): AudioOutputDeviceInfo {
        val usb = isUsbAudioDevice(this)
        val supportsBp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && usb) {
            runCatching {
                audioManager.getSupportedMixerAttributes(this)
                    .any { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            }.getOrDefault(false)
        } else {
            false
        }
        val readableName = productName?.toString()?.takeIf { it.isNotBlank() }
            ?: when (type) {
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio DAC"
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headphones"
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Audio"
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Device Speaker"
                else -> "System Audio Output"
            }

        return AudioOutputDeviceInfo(
            id = id,
            name = readableName,
            isUsbDac = usb,
            supportsBitPerfect = supportsBp,
            supportedSampleRatesHz = sampleRates.toList(),
        )
    }
}
