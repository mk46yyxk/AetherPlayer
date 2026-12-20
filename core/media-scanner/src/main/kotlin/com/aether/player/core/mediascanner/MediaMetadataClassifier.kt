package com.aether.player.core.mediascanner

import com.aether.player.core.model.HdrType

object MediaMetadataClassifier {

    private val losslessCodecs = setOf(
        "flac", "alac", "wav", "pcm", "aiff", "aif", "ape", "wv", "wavpack", "dsd", "dsf", "dff", "tak", "mlp", "truehd",
    )

    fun normalizeAudioCodec(
        probedCodec: String?,
        mimeType: String?,
        filePath: String?,
    ): String {
        val ext = filePath.orEmpty().substringAfterLast('.', "").lowercase()
        val mimeSub = mimeType.orEmpty().substringAfter('/').lowercase()
        val raw = probedCodec.orEmpty().lowercase()

        return when {
            raw.contains("flac") || mimeSub.contains("flac") || ext == "flac" -> "FLAC"
            raw.contains("alac") || mimeSub.contains("alac") -> "ALAC"
            raw.contains("pcm") || mimeSub.contains("wav") || ext == "wav" -> "WAV"
            ext == "aiff" || ext == "aif" -> "AIFF"
            ext == "dsf" || ext == "dff" -> "DSD"
            ext == "ape" -> "APE"
            ext == "wv" -> "WV"
            raw.contains("opus") || mimeSub.contains("opus") || ext == "opus" -> "OPUS"
            raw.contains("vorbis") || ext == "ogg" -> "OGG"
            raw.contains("mp4a") || mimeSub.contains("mp4") || ext == "m4a" || ext == "aac" -> "AAC"
            raw.contains("mpeg") || ext == "mp3" -> "MP3"
            raw.contains("ac-3") || raw.contains("ac3") -> "AC3"
            raw.contains("eac3") || raw.contains("ec-3") -> "EAC3"
            raw.contains("dts") || raw.contains("dca") -> "DTS"
            raw.contains("truehd") -> "TRUEHD"
            ext.isNotBlank() -> ext.uppercase()
            mimeSub.isNotBlank() -> mimeSub.uppercase()
            else -> "AUDIO"
        }
    }

    fun isLosslessAudio(codec: String, filePath: String? = null): Boolean {
        val normalized = codec.lowercase()
        val ext = filePath.orEmpty().substringAfterLast('.', "").lowercase()
        return normalized in losslessCodecs || ext in losslessCodecs
    }

    fun isHiResAudio(
        isLossless: Boolean,
        sampleRateHz: Int,
        bitDepth: Int,
    ): Boolean = isLossless && (sampleRateHz > 48_000 || bitDepth > 16)

    fun parseReplayGainDb(rawValue: String?): Float? {
        if (rawValue.isNullOrBlank()) return null
        val cleaned = rawValue
            .trim()
            .replace("db", "", ignoreCase = true)
            .trim()
        return cleaned.toFloatOrNull()
    }

    fun detectHdrType(
        mimeType: String?,
        colorTransfer: Int?,
    ): HdrType {
        if (mimeType?.contains("dolby-vision", ignoreCase = true) == true) {
            return HdrType.DOLBY_VISION
        }
        // MediaFormat.COLOR_TRANSFER_ST2084 == 6, COLOR_TRANSFER_HLG == 7
        return when (colorTransfer) {
            6 -> HdrType.HDR10
            7 -> HdrType.HLG
            else -> HdrType.SDR
        }
    }

    fun normalizeVideoCodec(mimeType: String?): String {
        val raw = mimeType.orEmpty().lowercase()
        return when {
            raw.contains("hevc") || raw.contains("h265") -> "HEVC"
            raw.contains("avc") || raw.contains("h264") -> "H.264"
            raw.contains("av01") || raw.contains("av1") -> "AV1"
            raw.contains("vp9") -> "VP9"
            raw.contains("vp8") -> "VP8"
            raw.contains("dolby-vision") -> "Dolby Vision"
            raw.contains("mpeg2") -> "MPEG-2"
            raw.contains("mp4v") -> "MPEG-4"
            raw.isNotBlank() -> raw.substringAfter('/').uppercase()
            else -> ""
        }
    }
}
