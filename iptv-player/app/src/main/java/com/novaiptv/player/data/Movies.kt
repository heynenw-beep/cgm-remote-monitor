package com.novaiptv.player.data

import java.text.Normalizer
import java.util.Locale

/**
 * One film, gathering all the entries a provider lists for it ("FR| Havoc (2025) 4K",
 * "EN - Havoc 2025 FHD", "Havoc (2025) MULTI x265"...): same title + same year.
 */
data class MovieTitle(val key: String, val title: String, val year: Int?, val versions: List<Channel>) {
    val poster: String? get() = versions.firstNotNullOfOrNull { it.logo }
    val languages: List<String> get() = versions.map { Versions.language(it) }.filter { it.isNotBlank() }.distinct()

    /** Default version: preferred languages first (in order), then best quality, then non-HEVC. */
    fun best(preferred: List<String>): Channel = versions.minWith(
        compareBy<Channel>(
            { c -> preferred.indexOf(Languages.of(c)).let { if (it < 0) Int.MAX_VALUE else it } },
            { c -> -Versions.qualityRank(c) },
            { c -> if (Versions.codec(c) == "HEVC") 1 else 0 },
        ),
    )
}

/** Describes what differs between versions of the same film. */
object Versions {
    private val Q4K = Regex("""(?i)(\b4k\b|\buhd\b|2160p?)""")
    private val QFHD = Regex("""(?i)(\bfhd\b|1080[pi]?|\bfull ?hd\b)""")
    private val QHD = Regex("""(?i)(\bhd\b|720p)""")
    private val QSD = Regex("""(?i)(\bsd\b|480p|576p)""")
    private val HEVC = Regex("""(?i)\b(x265|h\.?265|hevc)\b""")
    private val H264 = Regex("""(?i)\b(x264|h\.?264|avc)\b""")
    private val VOST = Regex("""(?i)\b(vostfr|vost|subfrench|vosta)\b""")
    private val MULTI = Regex("""(?i)\b(multi|dual)\b""")
    private val HDR = Regex("""(?i)\b(hdr10\+?|hdr|dolby ?vision|dv)\b""")
    private val THREE_D = Regex("""(?i)\b3d\b""")

    fun quality(c: Channel): String? {
        val t = c.name + " " + c.group
        return when {
            Q4K.containsMatchIn(t) -> "4K"
            QFHD.containsMatchIn(t) -> "FHD"
            QHD.containsMatchIn(t) -> "HD"
            QSD.containsMatchIn(t) -> "SD"
            else -> null
        }
    }

    fun qualityRank(c: Channel) = when (quality(c)) { "4K" -> 4; "FHD" -> 3; "HD" -> 2; "SD" -> 1; else -> 0 }

    fun codec(c: Channel): String? = when {
        HEVC.containsMatchIn(c.name) -> "HEVC"
        H264.containsMatchIn(c.name) -> "H.264"
        else -> null
    }

    /** "VOSTFR", "MULTI" or the detected language (FR, EN…); blank when unknown. */
    fun language(c: Channel): String {
        val t = c.name + " " + c.group
        return when {
            VOST.containsMatchIn(t) -> "VOSTFR"
            MULTI.containsMatchIn(t) -> "MULTI"
            else -> Languages.of(c).takeIf { it != Languages.OTHER } ?: ""
        }
    }

    /** e.g. "FR · 4K · HEVC", "EN · FHD", "VOSTFR · HD · HDR". */
    fun label(c: Channel): String {
        val parts = listOfNotNull(
            language(c).ifBlank { null }, quality(c), codec(c),
            "HDR".takeIf { HDR.containsMatchIn(c.name) }, "3D".takeIf { THREE_D.containsMatchIn(c.name) },
        )
        return parts.joinToString(" · ").ifBlank { c.group.ifBlank { "Version" } }
    }
}

/** Groups duplicate movie entries into [MovieTitle]s. */
object MovieGrouper {

    private val BRACKETS = Regex("""[\[({][^\])}]*[\])}]""")
    private val YEAR = Regex("""\b(19[2-9]\d|20[0-4]\d)\b""")
    private val TAGS = setOf(
        "4K", "UHD", "FHD", "HD", "SD", "1080P", "1080I", "720P", "2160P", "480P", "HDR", "HDR10", "DV", "3D",
        "HEVC", "X265", "H265", "X264", "H264", "AVC", "10BIT", "VOD", "MULTI", "DUAL", "VO", "VOSTFR", "VOST",
        "SUBFRENCH", "TRUEFRENCH", "VFF", "VFQ", "VF", "BLURAY", "WEBRIP", "WEB", "DL", "HDRIP", "DVDRIP", "REMUX",
    )

    fun group(movies: List<Channel>): List<MovieTitle> {
        val byKey = LinkedHashMap<String, MutableList<Pair<Channel, Parsed>>>()
        movies.forEach { c ->
            val p = parse(c.name)
            byKey.getOrPut(p.key) { ArrayList() } += c to p
        }
        return byKey.flatMap { (key, entries) ->
            val years = entries.mapNotNull { it.second.year }.distinct()
            if (years.size <= 1) {
                listOf(title(key, entries, years.firstOrNull()))
            } else {
                // Same name, different years = different films (remakes).
                years.map { y -> title("$key|$y", entries.filter { it.second.year == y }, y) } +
                    listOfNotNull(entries.filter { it.second.year == null }.takeIf { it.isNotEmpty() }?.let { title(key, it, null) })
            }
        }
    }

    private fun title(key: String, entries: List<Pair<Channel, Parsed>>, year: Int?) =
        MovieTitle(key, entries.first().second.title, year, entries.map { it.first })

    data class Parsed(val key: String, val title: String, val year: Int?)

    fun parse(name: String): Parsed {
        val year = YEAR.findAll(name).lastOrNull()?.value?.toInt()
        var text = BRACKETS.replace(name, " ")
        if (year != null) text = text.replace(year.toString(), " ")
        val words = text.split(Regex("""[\s|:\-–_./,]+""")).filter { it.isNotBlank() }.toMutableList()
        // Strip quality / codec / release words, and language codes written in capitals ("FR", not the title "It"),
        // at both ends: "FR - Havoc 4K MULTI" -> "Havoc".
        fun isTag(w: String) = w.uppercase() in TAGS || (w == w.uppercase() && Languages.isLanguageWord(w))
        var changed = true
        while (changed && words.size > 1) {
            changed = false
            if (isTag(words.last())) { words.removeAt(words.lastIndex); changed = true }
            if (words.size > 1 && isTag(words.first())) { words.removeAt(0); changed = true }
        }
        val title = words.joinToString(" ").ifBlank { name.trim() }
        val key = normalize(title).ifBlank { normalize(name) }
        return Parsed(key, title, year)
    }

    private fun normalize(s: String) =
        Normalizer.normalize(s, Normalizer.Form.NFKD).replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
}
