package com.novaiptv.player.playback

import com.novaiptv.player.i18n.tr

import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi

enum class HevcSupport { AUTO, YES, NO }

/** User settings for casting (Settings → Chromecast). */
data class CastSettings(
    /** Check the video format before sending it to the Chromecast. */
    val checkBeforeCast: Boolean = true,
    /** Whether the Chromecast decodes H.265/HEVC (and 4K). AUTO = guess from the model name. */
    val hevc: HevcSupport = HevcSupport.AUTO,
    /** Ask the provider for an HLS (.m3u8) version of movies / episodes (some panels transcode). */
    val vodAsHls: Boolean = false,
    /** Send live channels as HLS (.m3u8) instead of raw MPEG-TS, which Chromecast can't play. */
    val liveAsHls: Boolean = true,
)

/** What a media file contains, as far as casting is concerned. */
data class MediaTracks(
    val videoMime: String?,
    val videoProfile: Int? = null,
    val height: Int? = null,
    val tenBit: Boolean = false,
    val audioMimes: List<String> = emptyList(),
)

data class CastIssue(val message: String, val blocking: Boolean)

/**
 * Decides whether a video will really play on a Chromecast. The classic failure is a codec the
 * device can't decode: the receiver then plays the sound over a black picture.
 */
object CastCompat {

    /** Chromecast (3rd gen and older) decodes H.264 up to 1080p, VP8/VP9; Ultra / Google TV / TVs add HEVC and 4K. */
    fun deviceSupportsHevc(model: String?, settings: CastSettings): Boolean = when (settings.hevc) {
        HevcSupport.YES -> true
        HevcSupport.NO -> false
        HevcSupport.AUTO -> {
            val m = model.orEmpty().lowercase()
            !(m.startsWith("chromecast") && !m.contains("ultra") && !m.contains("google tv"))
        }
    }

    fun issues(tracks: MediaTracks?, model: String?, hasScreen: Boolean, settings: CastSettings): List<CastIssue> {
        val out = ArrayList<CastIssue>()
        if (!hasScreen) out += CastIssue("“${model ?: tr("This device")}” is an audio-only device: there is no picture.", true)
        if (tracks == null) return out
        val hevcOk = deviceSupportsHevc(model, settings)
        val v = tracks.videoMime?.lowercase()
        when {
            v == null -> Unit
            v == MimeTypes.VIDEO_H265 && !hevcOk -> out += CastIssue(
                tr("Video is H.265 / HEVC. This Chromecast can't decode it: you would get sound with a black screen. ") +
                    tr("(Chromecast Ultra / Google TV can: set “Chromecast supports HEVC” to Yes in Settings if yours does.)"), true)
            v == MimeTypes.VIDEO_H265 && tracks.tenBit -> out += CastIssue(
                tr("Video is HEVC 10-bit / HDR: it needs a 4K HDR Chromecast and TV."), false)
            v == MimeTypes.VIDEO_H264 && (tracks.tenBit || tracks.videoProfile == CodecProfileLevel.AVCProfileHigh10) -> out += CastIssue(
                tr("Video is H.264 10-bit (Hi10P). No Chromecast can decode it: sound only, black screen."), true)
            v == MimeTypes.VIDEO_H264 && (tracks.height ?: 0) > 1088 && !hevcOk -> out += CastIssue(
                tr("Video is 4K H.264. This Chromecast only plays up to 1080p."), true)
            v == MimeTypes.VIDEO_AV1 && !hevcOk -> out += CastIssue(tr("Video is AV1, which this Chromecast can't decode."), true)
            v in UNSUPPORTED_VIDEO -> out += CastIssue(
                tr("Video is {0}, which Chromecast can't decode: sound only, black screen.", UNSUPPORTED_VIDEO[v]), true)
        }
        tracks.audioMimes.map { it.lowercase() }.distinct().forEach { a ->
            when (a) {
                MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS, MimeTypes.AUDIO_TRUEHD ->
                    out += CastIssue(tr("Audio is DTS / TrueHD: Chromecast plays the picture without sound."), false)
                MimeTypes.AUDIO_AC3, MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC ->
                    out += CastIssue(tr("Audio is Dolby Digital: you get sound only if your TV or soundbar supports it."), false)
            }
        }
        return out
    }

    private val UNSUPPORTED_VIDEO = mapOf(
        MimeTypes.VIDEO_MP4V to "MPEG-4 Part 2 (DivX / Xvid)",
        MimeTypes.VIDEO_MPEG2 to "MPEG-2",
        MimeTypes.VIDEO_DIVX to "DivX",
        MimeTypes.VIDEO_VC1 to "VC-1 / WMV",
        "video/x-ms-wmv" to "WMV",
        MimeTypes.VIDEO_H263 to "H.263",
        "video/x-vnd.on2.vp6" to "VP6",
    )

    /** From the local player, when the video was already playing on this device. */
    @OptIn(UnstableApi::class)
    fun fromFormats(video: Format?, audio: Format?): MediaTracks? {
        if (video == null && audio == null) return null
        val codecs = video?.codecs.orEmpty().lowercase()
        val tenBit = video?.colorInfo?.let { it.colorTransfer == C.COLOR_TRANSFER_ST2084 || it.colorTransfer == C.COLOR_TRANSFER_HLG } == true ||
            codecs.startsWith("hvc1.2") || codecs.startsWith("hev1.2") || codecs.startsWith("avc1.6e")
        return MediaTracks(video?.sampleMimeType, null, video?.height?.takeIf { it > 0 }, tenBit,
            listOfNotNull(audio?.sampleMimeType))
    }

    /** Reads the container header over HTTP (fast: only the first part of the file is fetched). */
    fun probe(url: String, headers: Map<String, String>): MediaTracks? {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(url, headers)
            var video: MediaFormat? = null
            val audio = ArrayList<String>()
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && video == null) video = f
                if (mime.startsWith("audio/")) audio += mime
            }
            val profile = video?.takeIf { it.containsKey(MediaFormat.KEY_PROFILE) }?.getInteger(MediaFormat.KEY_PROFILE)
            val tenBit = profile == CodecProfileLevel.AVCProfileHigh10 ||
                (video?.getString(MediaFormat.KEY_MIME) == MimeTypes.VIDEO_H265 &&
                    profile != null && profile != CodecProfileLevel.HEVCProfileMain)
            MediaTracks(
                video?.getString(MediaFormat.KEY_MIME), profile,
                video?.takeIf { it.containsKey(MediaFormat.KEY_HEIGHT) }?.getInteger(MediaFormat.KEY_HEIGHT),
                tenBit, audio,
            )
        } catch (e: Exception) {
            null
        } finally {
            ex.release()
        }
    }

    /** Last resort: release names such as "x265", "HEVC", "10bit", "DivX". */
    fun fromName(name: String): MediaTracks? {
        val n = name.lowercase()
        val video = when {
            Regex("""\b(x265|h\.?265|hevc)\b""").containsMatchIn(n) -> MimeTypes.VIDEO_H265
            Regex("""\b(xvid|divx)\b""").containsMatchIn(n) -> MimeTypes.VIDEO_MP4V
            Regex("""\b(x264|h\.?264|avc)\b""").containsMatchIn(n) -> MimeTypes.VIDEO_H264
            else -> return null
        }
        val audio = when {
            Regex("""\b(dts|truehd)\b""").containsMatchIn(n) -> listOf(MimeTypes.AUDIO_DTS)
            Regex("""\b(ac3|eac3|dd\+?5\.1)\b""").containsMatchIn(n) -> listOf(MimeTypes.AUDIO_AC3)
            else -> emptyList()
        }
        return MediaTracks(video, null, null, Regex("""\b10.?bit\b""").containsMatchIn(n), audio)
    }
}
