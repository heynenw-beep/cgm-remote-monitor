package com.novaiptv.player.data

data class Episode(val channel: Channel, val season: Int, val number: Int, val title: String)

data class Show(
    val name: String,
    val group: String,
    val poster: String?,
    val episodes: List<Episode>,
    /** Xtream get_series_info URL when episodes are loaded on demand. */
    val infoUrl: String? = null,
) {
    val seasons: List<Int> get() = episodes.map { it.season }.distinct().sorted()
    fun episodesOf(season: Int) = episodes.filter { it.season == season }
}

/** Groups series entries ("Show Name S02 E04 - Title") into shows, seasons and episodes. */
object SeriesGrouper {
    private val PATTERN = Regex(
        """^(.*?)[\s._\-|:]*\b(?:[Ss](\d{1,3})\s*[._\-]?\s*[Ee](\d{1,4})|(\d{1,2})[xX](\d{1,3}))\b[\s._\-:|]*(.*)$""",
    )

    fun group(entries: List<Channel>): List<Show> {
        val byShow = LinkedHashMap<String, MutableList<Episode>>()
        val remote = ArrayList<Show>()
        for (c in entries) {
            if (XtreamClient.isSeriesInfoUrl(c.url)) {
                remote += Show(c.name, c.group, c.logo, emptyList(), c.url)
                continue
            }
            val m = PATTERN.find(c.name)
            val ep = if (m != null) {
                val show = m.groupValues[1].trim().ifEmpty { c.group }
                val g = m.groupValues
                val season = (g[2].ifEmpty { g[4] }).toInt()
                val number = (g[3].ifEmpty { g[5] }).toInt()
                Episode(c, season, number, g[6].trim()) to show
            } else Episode(c, 1, 1, c.name) to c.name
            byShow.getOrPut(ep.second) { ArrayList() } += ep.first
        }
        return byShow.map { (name, eps) ->
            val sorted = eps.sortedWith(compareBy({ it.season }, { it.number }))
            Show(name, sorted.first().channel.group, sorted.firstNotNullOfOrNull { it.channel.logo }, sorted)
        } + remote
    }
}

/** Movie title helpers: "The Amateur (2025) 4K" -> title "The Amateur", year 2025. */
object Titles {
    private val YEAR = Regex("""[(\[\s\-]((19|20)\d{2})[)\]]?(?=\s|$|[^0-9])""")
    private val NOISE = Regex("""(?i)[\[(]?\b(4k|uhd|fhd|hd|sd|1080p|720p|2160p|hevc|x265|multi|vostfr|vf|vo)\b[)\]]?""")
    private val PREFIX = Regex("""^[A-Z]{2,3}\s*[:|\-]\s+""")

    fun year(name: String): Int? = YEAR.findAll(name).lastOrNull()?.groupValues?.get(1)?.toInt()

    fun clean(name: String): String =
        PREFIX.replace(name, "").let { YEAR.replace(it, " ") }.let { NOISE.replace(it, " ") }
            .replace(Regex("""[\s\-|]+$"""), "").replace(Regex("""\s{2,}"""), " ").trim().ifEmpty { name }
}
