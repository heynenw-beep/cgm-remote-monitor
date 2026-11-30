package com.novaiptv.player.data

import java.text.Normalizer

/**
 * One channel list for all providers: the same live channel offered by several playlists is shown once; the
 * other providers' streams are kept as [Channel.alternatives] and used automatically when the first one fails.
 * Channels are matched by guide id (tvg-id), otherwise by a normalised name (no country prefix, quality or symbols).
 * Duplicates inside one playlist (HD / FHD…) are left alone: they are different qualities, not backups.
 */
object ProviderMerge {
    private val PREFIX = Regex("""^\s*(\[[^]]{1,12}]|\([^)]{1,12}\)|[A-Za-z]{2,4}\s*[|:\-])\s*""")
    private val QUALITY = Regex("""(?i)\b(4k|uhd|fhd|hd|sd|hevc|h\.?265|1080p?|720p?|2160p?|50fps|backup|raw)\b""")

    fun identity(c: Channel): String {
        c.tvgId?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { return "id:$it" }
        return "n:" + normName(c.name)
    }

    /** Channel name without country prefix, quality, accents or symbols ("FR| TF1 HD" → "tf1"). */
    fun normName(name: String): String {
        var n = name
        repeat(2) { n = n.replace(PREFIX, "") }
        n = Normalizer.normalize(n.replace(QUALITY, " "), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return n.lowercase().replace(Regex("[^a-z0-9+]+"), "")
    }

    /** [perPlaylist]: channels of each playlist, in the user's order. */
    fun merge(perPlaylist: List<List<Channel>>): List<Channel> {
        if (perPlaylist.size < 2) return perPlaylist.flatten()
        val firstByIdentity = HashMap<String, Int>()      // identity -> index in out
        val originOf = HashMap<String, Int>()             // identity -> playlist that showed it first
        val out = ArrayList<Channel>()
        val extras = HashMap<Int, MutableList<Channel>>()
        perPlaylist.forEachIndexed { p, channels ->
            channels.forEach { c ->
                if (c.type != ContentType.LIVE && c.type != ContentType.RADIO) { out += c; return@forEach }
                val id = identity(c)
                val existing = firstByIdentity[id]
                if (existing != null && originOf[id] != p) {
                    // Same channel from another provider: kept as a backup stream.
                    val list = extras.getOrPut(existing) { ArrayList() }
                    if (list.none { it.url == c.url }) list += c
                } else {
                    if (existing == null) { firstByIdentity[id] = out.size; originOf[id] = p }
                    out += c
                }
            }
        }
        return out.mapIndexed { i, c -> extras[i]?.let { c.copy(alternatives = it) } ?: c }
    }
}
