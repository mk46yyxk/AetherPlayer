package com.aether.player.core.mediascanner

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.aether.player.core.model.HdrType
import com.kyant.taglib.TagLib
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class ProbedAudioMetadata(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val trackNumber: Int? = null,
    val year: Int? = null,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val bitrateKbps: Int = 0,
    val channels: Int = 2,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val codec: String? = null,
)

data class ProbedVideoMetadata(
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val videoCodec: String = "",
    val audioCodec: String = "",
    val hdrType: HdrType = HdrType.SDR,
)

@Singleton
class NativeMediaProber @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun probeAudio(uri: Uri): ProbedAudioMetadata {
        var sampleRate = 0
        var bitDepth = 0
        var bitrateKbps = 0
        var channels = 2
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var genre: String? = null
        var trackNumber: Int? = null
        var year: Int? = null
        var rgTrack: Float? = null
        var rgAlbum: Float? = null
        var codec: String? = null

        // 1. Primary audio tag & property extraction via TagLib JNI
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val dupFd1 = pfd.dup()
                dupFd1.use { fd1 ->
                    TagLib.getAudioProperties(fd1.detachFd())?.let { props ->
                        sampleRate = props.sampleRate
                        bitrateKbps = props.bitrate
                        channels = props.channels.coerceAtLeast(1)
                    }
                }
                val dupFd2 = pfd.dup()
                dupFd2.use { fd2 ->
                    TagLib.getMetadata(fd2.detachFd(), readPictures = false)?.let { meta ->
                        val map = meta.propertyMap
                        title = map["TITLE"]?.firstOrNull()
                        artist = map["ARTIST"]?.firstOrNull()
                        album = map["ALBUM"]?.firstOrNull()
                        genre = map["GENRE"]?.firstOrNull()
                        trackNumber = map["TRACKNUMBER"]?.firstOrNull()
                            ?.substringBefore('/')?.toIntOrNull()
                        year = map["DATE"]?.firstOrNull()?.take(4)?.toIntOrNull()
                        rgTrack = MediaMetadataClassifier.parseReplayGainDb(
                            map["REPLAYGAIN_TRACK_GAIN"]?.firstOrNull(),
                        )
                        rgAlbum = MediaMetadataClassifier.parseReplayGainDb(
                            map["REPLAYGAIN_ALBUM_GAIN"]?.firstOrNull(),
                        )
                        bitDepth = map["BITS_PER_SAMPLE"]?.firstOrNull()?.toIntOrNull() ?: 0
                    }
                }
            }
        }

        // 2. Direct FLAC STREAMINFO header read before MediaExtractor (which often defaults FLAC to 16-bit PCM)
        if (bitDepth == 0) {
            bitDepth = probeFlacStreamInfoBitDepth(uri)
        }

        // 3. Supplement bit depth / codec / sample rate via Android MediaExtractor when missing
        if (bitDepth == 0 || sampleRate == 0 || codec == null) {
            val extractor = MediaExtractor()
            runCatching {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        codec = mime
                        if (sampleRate == 0 && format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (channels <= 0 && format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (bitDepth == 0 && format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            bitDepth = pcmEncodingToBits(format.getInteger(MediaFormat.KEY_PCM_ENCODING))
                        }
                        break
                    }
                }
            }.also {
                runCatching { extractor.release() }
            }
        }

        return ProbedAudioMetadata(
            title = title,
            artist = artist,
            album = album,
            genre = genre,
            trackNumber = trackNumber,
            year = year,
            sampleRateHz = sampleRate,
            bitDepth = bitDepth,
            bitrateKbps = bitrateKbps,
            channels = channels,
            replayGainTrackDb = rgTrack,
            replayGainAlbumDb = rgAlbum,
            codec = codec,
        )
    }

    fun probeVideo(uri: Uri): ProbedVideoMetadata {
        var width = 0
        var height = 0
        var frameRate = 0f
        var videoCodec = ""
        var audioCodec = ""
        var hdrType = HdrType.SDR

        val extractor = MediaExtractor()
        runCatching {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoCodec.isEmpty()) {
                    videoCodec = MediaMetadataClassifier.normalizeVideoCodec(mime)
                    if (format.containsKey(MediaFormat.KEY_WIDTH)) {
                        width = format.getInteger(MediaFormat.KEY_WIDTH)
                    }
                    if (format.containsKey(MediaFormat.KEY_HEIGHT)) {
                        height = format.getInteger(MediaFormat.KEY_HEIGHT)
                    }
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        frameRate = runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }
                            .getOrElse {
                                runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                                    .getOrDefault(0f)
                            }
                    }
                    val colorTransfer = if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                        format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                    } else {
                        null
                    }
                    hdrType = MediaMetadataClassifier.detectHdrType(mime, colorTransfer)
                } else if (mime.startsWith("audio/") && audioCodec.isEmpty()) {
                    audioCodec = MediaMetadataClassifier.normalizeAudioCodec(mime, mime, null)
                }
            }
        }.also {
            runCatching { extractor.release() }
        }

        if (width == 0 || height == 0) {
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(context, uri)
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: width
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: height
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hdrType == HdrType.SDR) {
                    val transfer = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)
                        ?.toIntOrNull()
                    hdrType = MediaMetadataClassifier.detectHdrType(null, transfer)
                }
            }.also {
                runCatching { retriever.release() }
            }
        }

        return ProbedVideoMetadata(
            width = width,
            height = height,
            frameRate = frameRate,
            videoCodec = videoCodec,
            audioCodec = audioCodec,
            hdrType = hdrType,
        )
    }

    private fun probeFlacStreamInfoBitDepth(uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val header = ByteArray(26)
            var totalRead = 0
            while (totalRead < header.size) {
                val n = stream.read(header, totalRead, header.size - totalRead)
                if (n <= 0) break
                totalRead += n
            }
            if (totalRead < 22) return@use 0
            // Magic "fLaC" + metadata block type 0 (STREAMINFO)
            val isFlac = header[0] == 'f'.code.toByte() &&
                header[1] == 'L'.code.toByte() &&
                header[2] == 'a'.code.toByte() &&
                header[3] == 'C'.code.toByte() &&
                (header[4].toInt() and 0x7F) == 0
            if (!isFlac) return@use 0
            // In STREAMINFO payload (offset 8): bytes 18..20 hold 20-bit sampleRate + 3-bit channels + 1 bit of bps;
            // byte 21 high nibble holds the lower 4 bits of (bitsPerSample - 1).
            val bpsMinus1 = ((header[20].toInt() and 0x01) shl 4) or ((header[21].toInt() ushr 4) and 0x0F)
            val bps = bpsMinus1 + 1
            if (bps in 8..32) bps else 0
        } ?: 0
    }.getOrDefault(0)

    private fun pcmEncodingToBits(encoding: Int): Int = when (encoding) {
        android.media.AudioFormat.ENCODING_PCM_8BIT -> 8
        android.media.AudioFormat.ENCODING_PCM_16BIT -> 16
        android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
        android.media.AudioFormat.ENCODING_PCM_32BIT,
        android.media.AudioFormat.ENCODING_PCM_FLOAT,
        -> 32
        else -> 0
    }
}
