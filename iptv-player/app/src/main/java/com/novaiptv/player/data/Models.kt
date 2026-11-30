package com.novaiptv.player.data

enum class ContentType { LIVE, MOVIE, SERIES, RADIO }

/** A single entry of an M3U playlist. */
data class Channel(
    val name: String,
    val url: String,
    val logo: String?,
    val group: String,
    val tvgId: String?,
    val type: ContentType,
    val userAgent: String? = null,
    val referrer: String? = null,
    /** Logo found in the iptv-org directory, used when tvg-logo is missing or broken. */
    val altLogo: String? = null,
    /** Replay / catch-up: days available (0 = none), type ("xc", "default", "append", "shift"…), URL template. */
    val catchupDays: Int = 0,
    val catchupType: String? = null,
    val catchupSource: String? = null,
    /** Provider time zone for Xtream timeshift URLs. */
    val timezone: String? = null,
    /** Set on a replay item: title of the programme being replayed. */
    val replayOf: String? = null,
    /** Provider rating out of 10 and date added (ms), when the provider gives them (Xtream API). */
    val rating: Double? = null,
    val added: Long? = null,
    /** Same channel from other providers (merged list), tried in order when this stream fails. */
    val alternatives: List<Channel> = emptyList(),
) {
    val hasReplay: Boolean get() = catchupDays > 0 && type == ContentType.LIVE && replayOf == null

    val logos: List<String> get() = listOfNotNull(logo, altLogo).distinct()

    /** Stable key used for favorites and history. */
    val key: String get() = url

    val quality: String?
        get() = when {
            QUALITY_4K.containsMatchIn(name) -> "4K"
            QUALITY_HD.containsMatchIn(name) -> "HD"
            QUALITY_SD.containsMatchIn(name) -> "SD"
            else -> null
        }

    val hasEpg: Boolean get() = !tvgId.isNullOrBlank()

    val isVod: Boolean get() = type == ContentType.MOVIE || type == ContentType.SERIES

    private companion object {
        val QUALITY_4K = Regex("""(?i)(\b4k\b|\buhd\b|2160p?)""")
        val QUALITY_HD = Regex("""(?i)(\bfhd\b|\bhd\b|1080[pi]?|720p)""")
        val QUALITY_SD = Regex("""(?i)\bsd\b""")
    }
}

data class Playlist(
    val id: String,
    val name: String,
    /** http(s) URL or a content:// URI picked with the system file picker. */
    val source: String,
    val lastUpdated: Long,
    val channelCount: Int = 0,
    /** XMLTV guide URL (from the playlist header url-tvg / x-tvg-url, or typed by the user). */
    val epgUrl: String? = null,
    /** Whether the provider offers movie / series details (null = not checked yet). */
    val hasInfo: Boolean? = null,
    /** Provider lock: SHA-256 of the code; a locked provider's channels are hidden until unlocked. */
    val lockHash: String? = null,
) {
    val locked: Boolean get() = lockHash != null
    fun checkCode(code: String) = lockHash == lockHashOf(id, code)

    companion object {
        fun lockHashOf(id: String, code: String): String =
            java.security.MessageDigest.getInstance("SHA-256").digest("lock:$id:$code".toByteArray())
                .joinToString("") { "%02x".format(it) }
    }
}

data class ChannelGroup(val name: String, val count: Int)

data class WatchProgress(val position: Long, val duration: Long, val updated: Long) {
    val fraction: Float get() = (position.toFloat() / duration.coerceAtLeast(1)).coerceIn(0f, 1f)
    val remaining: Long get() = (duration - position).coerceAtLeast(0)
    /** Started but not finished. */
    val inProgress: Boolean get() = position > 60_000 && fraction < 0.95f
}
