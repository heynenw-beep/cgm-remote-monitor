package com.novaiptv.player.data

/**
 * Parser for extended M3U playlists (#EXTM3U / #EXTINF), the format used by IPTV providers.
 *
 * Supports tvg-* attributes, group-title, #EXTGRP, and the VLC options
 * http-user-agent / http-referrer that some providers require.
 */
object M3uParser {

    private val ATTR = Regex("""([A-Za-z0-9_-]+)\s*=\s*"([^"]*)"""")
    private val SERIES_GROUP = Regex("""(?i)(series|séries|serie|tv shows|shows|saison|season)""")
    private val MOVIE_GROUP = Regex("""(?i)(movie|film|vod|cinema|ciné|kino|pelicula|película)""")
    private val VIDEO_FILE = Regex("""(?i)\.(mp4|mkv|avi|mov|wmv|m4v|webm)$""")
    private val AUDIO_FILE = Regex("""(?i)\.(mp3|aac|ogg|opus|flac|m4a|wav)$""")

    fun parse(text: String): List<Channel> = parse(text.lineSequence())

    /** EPG URLs declared in the `#EXTM3U url-tvg="…"` header (comma separated lists are allowed). */
    fun headerEpgUrls(text: String): List<String> {
        val header = text.lineSequence().take(5).firstOrNull { it.trim().removePrefix("\uFEFF").startsWith("#EXTM3U", true) }
            ?: return emptyList()
        return ATTR.findAll(header)
            .filter { it.groupValues[1].lowercase() in setOf("url-tvg", "x-tvg-url", "tvg-url") }
            .flatMap { it.groupValues[2].split(',') }
            .map { it.trim() }.filter { it.startsWith("http") }.distinct().toList()
    }

    fun parse(lines: Sequence<String>): List<Channel> {
        val result = ArrayList<Channel>()
        var info: String? = null
        var extGroup: String? = null
        var userAgent: String? = null
        var referrer: String? = null

        for (raw in lines) {
            val line = raw.trim().removePrefix("﻿")
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    // #EXTGRP / #EXTVLCOPT may appear before or after #EXTINF: keep them until the URL line.
                    info = line
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) ->
                    extGroup = line.substringAfter(':').trim()
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(':')
                    val key = opt.substringBefore('=').trim().lowercase()
                    val value = opt.substringAfter('=', "").trim()
                    when (key) {
                        "http-user-agent" -> userAgent = value
                        "http-referrer", "http-referer" -> referrer = value
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    result += buildChannel(info, line, extGroup, userAgent, referrer)
                    info = null; extGroup = null; userAgent = null; referrer = null
                }
            }
        }
        return result
    }

    private fun buildChannel(
        info: String?,
        url: String,
        extGroup: String?,
        userAgent: String?,
        referrer: String?,
    ): Channel {
        val (attrPart, title) = splitInfo(info)
        val attrs = ATTR.findAll(attrPart).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
        val group = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: extGroup ?: "Uncategorized"
        val name = title.takeIf { it.isNotBlank() }
            ?: attrs["tvg-name"]?.takeIf { it.isNotBlank() }
            ?: url.substringAfterLast('/').substringBefore('?')
        return Channel(
            name = name,
            url = url,
            logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() },
            group = group,
            tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() },
            type = classify(group, url, attrs),
            userAgent = userAgent ?: attrs["user-agent"] ?: attrs["http-user-agent"],
            referrer = referrer ?: attrs["http-referrer"],
            catchupType = (attrs["catchup"] ?: attrs["catchup-type"])?.lowercase()?.ifBlank { null },
            catchupDays = (attrs["catchup-days"] ?: attrs["timeshift"] ?: attrs["tvg-rec"])?.trim()?.toIntOrNull()
                ?: if (!(attrs["catchup"] ?: attrs["catchup-type"]).isNullOrBlank()) 3 else 0,
            catchupSource = attrs["catchup-source"]?.ifBlank { null },
            timezone = attrs["catchup-tz"]?.ifBlank { null },
            rating = attrs["nova-rating"]?.toDoubleOrNull(),
            added = attrs["nova-added"]?.toLongOrNull(),
        )
    }

    /** Splits `#EXTINF:-1 key="v, w",Title` into the attribute part and the title, honouring quotes. */
    private fun splitInfo(info: String?): Pair<String, String> {
        if (info == null) return "" to ""
        val body = info.substringAfter(':', "")
        var inQuotes = false
        for (i in body.indices) {
            when (body[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return body.substring(0, i) to body.substring(i + 1).trim()
            }
        }
        return body to ""
    }

    internal fun classify(group: String, url: String, attrs: Map<String, String>): ContentType {
        val path = url.substringBefore('?').lowercase()
        // Written by M3uWriter for libraries loaded through the Xtream API.
        attrs["nova-type"]?.let { t -> ContentType.entries.firstOrNull { it.name.equals(t, true) } }?.let { return it }
        return when {
            attrs["radio"].equals("true", ignoreCase = true) -> ContentType.RADIO
            group.contains("radio", ignoreCase = true) -> ContentType.RADIO
            AUDIO_FILE.containsMatchIn(path) -> ContentType.RADIO
            path.contains("/series/") || SERIES_GROUP.containsMatchIn(group) -> ContentType.SERIES
            path.contains("/movie/") || MOVIE_GROUP.containsMatchIn(group) || VIDEO_FILE.containsMatchIn(path) -> ContentType.MOVIE
            else -> ContentType.LIVE
        }
    }
}
