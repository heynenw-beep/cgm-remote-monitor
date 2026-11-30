package com.novaiptv.player.data

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Builds replay (catch-up / timeshift) URLs:
 * - Xtream Codes: http://host/timeshift/user/pass/{minutes}/{yyyy-MM-dd:HH-mm}/{stream_id}.ts (provider time zone)
 * - M3U `catchup-source` templates ({utc}, {lutc}, {duration}, {Y}{m}{d}{H}{M}{S}, ${start}, ${end}…),
 *   used as a full URL ("default") or appended to the channel URL ("append")
 * - "shift": channel URL + ?utc=…&lutc=…
 */
object Catchup {

    fun url(channel: Channel, startMs: Long, durationMinutes: Int, nowMs: Long = System.currentTimeMillis()): String? {
        if (channel.catchupDays <= 0) return null
        val type = channel.catchupType?.lowercase()
        val xc = XtreamLogin.fromStreamUrl(channel.url)
        val source = channel.catchupSource
        return when {
            (type == "xc" || type == null && source == null) && xc != null -> {
                val (login, id) = xc
                val f = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply {
                    timeZone = channel.timezone?.let { TimeZone.getTimeZone(it) } ?: TimeZone.getDefault()
                }
                "${login.baseUrl}/timeshift/${login.username}/${login.password}/$durationMinutes/${f.format(startMs)}/$id.ts"
            }
            source != null -> {
                val filled = fill(source, startMs, durationMinutes, nowMs)
                if (type == "append" || !filled.startsWith("http")) channel.url + filled else filled
            }
            type == "shift" || type == "timeshift" -> {
                val sep = if ('?' in channel.url) "&" else "?"
                "${channel.url}${sep}utc=${startMs / 1000}&lutc=${nowMs / 1000}"
            }
            type == "flussonic" || type == "fs" -> {
                val start = startMs / 1000
                val dur = durationMinutes * 60
                when {
                    channel.url.contains("/index.m3u8") -> channel.url.replace("/index.m3u8", "/index-$start-$dur.m3u8")
                    channel.url.contains("/mpegts") -> channel.url.replace("/mpegts", "/timeshift_abs-$start.ts")
                    else -> null
                }
            }
            else -> null
        }
    }

    /** Replaces the usual catch-up placeholders in a URL template. */
    fun fill(template: String, startMs: Long, durationMinutes: Int, nowMs: Long): String {
        val start = startMs / 1000
        val end = start + durationMinutes * 60L
        val now = nowMs / 1000
        val utc = TimeZone.getTimeZone("UTC")
        fun f(pattern: String) = SimpleDateFormat(pattern, Locale.US).apply { timeZone = utc }.format(startMs)
        var s = template
        val vars = mapOf(
            "utc" to "$start", "start" to "$start", "timestamp" to "$start", "lutc" to "$now", "now" to "$now",
            "utcend" to "$end", "end" to "$end", "duration" to "${durationMinutes * 60}", "offset" to "${now - start}",
            "Y" to f("yyyy"), "m" to f("MM"), "d" to f("dd"), "H" to f("HH"), "M" to f("mm"), "S" to f("ss"),
        )
        vars.forEach { (k, v) -> s = s.replace("\${$k}", v).replace("{$k}", v) }
        // {utc:YmdHMS} / {start:Y-m-d} style formats.
        s = Regex("""\{(?:utc|start):([^}]+)}""").replace(s) { m ->
            m.groupValues[1].map { ch ->
                when (ch) { 'Y' -> f("yyyy"); 'm' -> f("MM"); 'd' -> f("dd"); 'H' -> f("HH"); 'M' -> f("mm"); 'S' -> f("ss"); else -> ch.toString() }
            }.joinToString("")
        }
        return s
    }

    /** A playable replay item for a programme (or a span of time) of [channel]. */
    fun replayItem(channel: Channel, startMs: Long, endMs: Long, title: String): Channel? {
        val minutes = ((endMs - startMs) / 60_000L).toInt().coerceAtLeast(1)
        val url = url(channel, startMs, minutes) ?: return null
        return channel.copy(url = url, replayOf = title, catchupDays = 0)
    }
}
