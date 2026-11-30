package com.novaiptv.player.data

import java.util.concurrent.ConcurrentHashMap

/**
 * Detects the language of a channel / movie / series from its category and name, the way
 * IPTV providers label them: "FR| SPORTS", "|IT| RAI", "[ES] Cine", "UK: BBC", "VOSTFR", "ITALIA"...
 */
object Languages {

    /** Display order of the filter chips. */
    val ORDER = listOf("FR", "EN", "ES", "IT", "DE", "PT", "NL", "AR", "TR", "PL", "RU")
    const val OTHER = "OTHER"

    private val CODES: Map<String, String> = buildMap {
        fun add(lang: String, vararg keys: String) = keys.forEach { put(it, lang) }
        add("FR", "FR", "FRA", "FRANCE", "FRENCH", "FRANCAIS", "FRANÇAIS", "VF", "VFF", "VFQ", "VOSTFR", "VOST", "TRUEFRENCH", "QC", "QUEBEC", "BE", "BELGIQUE")
        add("EN", "EN", "ENG", "ENGLISH", "UK", "GB", "US", "USA", "AU", "NZ", "IE")
        add("ES", "ES", "ESP", "SPA", "SPAIN", "ESPANA", "ESPAÑA", "SPANISH", "LAT", "LATINO", "LATAM", "MX", "MEXICO", "CASTELLANO")
        add("IT", "IT", "ITA", "ITALY", "ITALIA", "ITALIAN", "ITALIANO")
        add("DE", "DE", "GER", "GERMANY", "DEUTSCH", "DEUTSCHLAND", "GERMAN", "AT")
        add("PT", "PT", "POR", "PORTUGAL", "PORTUGUESE", "BR", "BRA", "BRASIL", "BRAZIL")
        add("NL", "NL", "NED", "NETHERLANDS", "NEDERLAND", "DUTCH")
        add("AR", "AR", "ARA", "ARAB", "ARABIC", "MA", "DZ", "TN", "EG", "MAROC", "ALGERIE", "TUNISIE")
        add("TR", "TR", "TUR", "TURK", "TURKEY", "TURKIYE")
        add("PL", "PL", "POL", "POLSKA", "POLAND")
        add("RU", "RU", "RUS", "RUSSIA")
    }

    /** Words long/specific enough to be trusted anywhere in the text (not only as a prefix). */
    private val ANYWHERE = CODES.keys.filter { it.length >= 4 || it in setOf("VF", "VFF", "VFQ") }.toSet()

    private val PREFIX = Regex("""^[^\p{L}\p{N}]*(\p{L}{2,10})\s*[|:\]\)▎┃•\-–/]""")
    private val PREFIX_SPACE = Regex("""^[^\p{L}\p{N}]*(\p{L}{2,3})\s+""")
    private val TOKENS = Regex("""\p{L}+""")
    private val cache = ConcurrentHashMap<String, String>()

    fun of(channel: Channel): String = detect(channel.group, channel.name)
    fun of(show: Show): String = detect(show.group, show.name)

    /** Language code (FR, EN…) or [OTHER]. */
    fun detect(group: String, name: String): String =
        cache.getOrPut("$group\u0000$name") {
            fromText(group, allowSpacePrefix = true) ?: fromText(name, allowSpacePrefix = false) ?: OTHER
        }

    private fun fromText(text: String, allowSpacePrefix: Boolean): String? {
        val upper = text.uppercase()
        PREFIX.find(upper)?.let { m -> CODES[m.groupValues[1]]?.let { return it } }
        if (allowSpacePrefix) PREFIX_SPACE.find(upper)?.let { m -> CODES[m.groupValues[1]]?.let { return it } }
        return TOKENS.findAll(upper).map { it.value }.firstOrNull { it in ANYWHERE }?.let { CODES[it] }
    }

    /** True for a language / country word such as FR, VOSTFR, ITALIA. */
    fun isLanguageWord(word: String): Boolean = word.uppercase() in CODES

    fun label(code: String): String = if (code == OTHER) "Other" else code

    /** Languages present in [items], in display order (most common unknown codes last). */
    fun available(codes: List<String>): List<String> {
        val counts = codes.groupingBy { it }.eachCount()
        return (ORDER.filter { it in counts } + counts.keys.filter { it !in ORDER && it != OTHER } +
            listOfNotNull(OTHER.takeIf { it in counts }))
    }
}

/** A movie or episode the user started, kept so "recently watched" survives restarts and refreshes. */
data class HistoryEntry(
    val channel: Channel,
    /** Show name / Xtream info URL when this is an episode. */
    val showName: String? = null,
    val showInfoUrl: String? = null,
    val time: Long,
)
