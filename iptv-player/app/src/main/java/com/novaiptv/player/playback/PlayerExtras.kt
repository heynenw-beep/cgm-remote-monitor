package com.novaiptv.player.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import com.novaiptv.player.i18n.tr
import java.util.Locale

/** Picture format of the player (Settings → Features → Picture format). */
enum class PictureFormat(val labelKey: String) {
    FIT("Fit"), FILL("Fill"), STRETCH("Stretch");

    val label: String get() = tr(labelKey)
}

/** An audio or subtitle track the user can choose in the player. */
data class TrackOption(val group: TrackGroup, val index: Int, val label: String, val selected: Boolean)

/** Audio / subtitle tracks, sleep timer, speed and stream info helpers (all platform-neutral rules). */
object PlayerExtras {
    val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    val SLEEP_MINUTES = listOf(15, 30, 60, 90)
    val SUBTITLE_SIZES = listOf(0.8f to "Small", 1f to "Medium", 1.3f to "Large")

    /** "Are you still watching?" is asked after this long without a key press. */
    const val STILL_WATCHING_MS = 3 * 60 * 60 * 1000L

    /** Seconds of countdown before the next episode starts. */
    const val NEXT_EPISODE_SECONDS = 10

    fun tracks(player: Player, type: Int): List<TrackOption> {
        var n = 0
        return player.currentTracks.groups.filter { it.type == type }.flatMap { g ->
            (0 until g.length).filter { g.isTrackSupported(it) }.map { i ->
                n++
                TrackOption(g.mediaTrackGroup, i, trackLabel(g.getTrackFormat(i), n), g.isTrackSelected(i))
            }
        }
    }

    fun select(player: Player, type: Int, option: TrackOption) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(option.group, option.index))
            .build()
    }

    fun subtitlesOff(player: Player) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    fun subtitlesAreOff(player: Player): Boolean =
        C.TRACK_TYPE_TEXT in player.trackSelectionParameters.disabledTrackTypes ||
            tracks(player, C.TRACK_TYPE_TEXT).none { it.selected }

    /** "Français · 5.1 · E-AC3", "English (SDH)", or "Track 2". */
    fun trackLabel(format: Format, number: Int): String {
        val parts = ArrayList<String>()
        languageName(format.language)?.let(parts::add)
        format.label?.takeIf { it.isNotBlank() && parts.none { p -> p.equals(it, true) } }?.let(parts::add)
        when (format.channelCount) {
            1 -> parts += "Mono"
            2 -> parts += tr("Stereo")
            6 -> parts += "5.1"
            8 -> parts += "7.1"
        }
        codecName(format.sampleMimeType ?: format.codecs)?.takeIf { format.channelCount != Format.NO_VALUE }?.let(parts::add)
        return parts.joinToString(" · ").ifEmpty { tr("Track {0}", number) }
    }

    fun languageName(code: String?): String? {
        if (code.isNullOrBlank() || code == "und" || code == C.LANGUAGE_UNDETERMINED) return null
        val name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault())
        return name.takeIf { it.isNotBlank() && it != code }?.replaceFirstChar { it.titlecase(Locale.getDefault()) } ?: code.uppercase()
    }

    fun codecName(mime: String?): String? = when {
        mime == null -> null
        mime.contains("avc") || mime.startsWith("avc1") -> "H.264"
        mime.contains("hevc") || mime.startsWith("hvc1") || mime.startsWith("hev1") -> "HEVC"
        mime.contains("av01") -> "AV1"
        mime.contains("vp9") -> "VP9"
        mime.contains("mpeg2") -> "MPEG-2"
        mime.contains("mp4v") -> "MPEG-4"
        mime.contains("eac3") -> "E-AC3"
        mime.contains("ac3") -> "AC3"
        mime.contains("mp4a") -> "AAC"
        mime.contains("dts") -> "DTS"
        mime.contains("opus") -> "Opus"
        mime == "audio/mpeg" -> "MP3"
        mime.startsWith("text/") || mime.startsWith("application/") -> null
        else -> mime.substringAfter('/').uppercase()
    }

    /** "1920×1080 · 25 fps · H.264 · 5.2 Mb/s — AAC · Stereo". */
    @OptIn(UnstableApi::class)
    fun streamInfo(video: Format?, audio: Format?): String {
        val v = ArrayList<String>()
        if (video != null) {
            if (video.width > 0) v += "${video.width}×${video.height}"
            if (video.frameRate > 0) v += "${Math.round(video.frameRate)} fps"
            codecName(video.sampleMimeType ?: video.codecs)?.let(v::add)
            val rate = video.bitrate.takeIf { it > 0 } ?: video.peakBitrate.takeIf { it > 0 } ?: video.averageBitrate
            if (rate > 0) v += String.format(Locale.US, "%.1f Mb/s", rate / 1_000_000.0)
        }
        val a = ArrayList<String>()
        if (audio != null) {
            codecName(audio.sampleMimeType ?: audio.codecs)?.let(a::add)
            when (audio.channelCount) { 1 -> a += "Mono"; 2 -> a += tr("Stereo"); 6 -> a += "5.1"; 8 -> a += "7.1" }
        }
        return listOf(v.joinToString(" · "), a.joinToString(" · ")).filter { it.isNotEmpty() }.joinToString(" — ")
    }
}
