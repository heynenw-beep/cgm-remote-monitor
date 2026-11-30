package com.novaiptv.player.data

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

data class Programme(val start: Long, val stop: Long, val title: String, val description: String?) {
    fun progress(now: Long): Float = ((now - start).toFloat() / (stop - start).coerceAtLeast(1)).coerceIn(0f, 1f)
}

/**
 * XMLTV electronic program guide. Guides are cached on disk for 12 h and only the
 * programmes of channels present in the playlists, from 2 h ago to 24 h ahead, are kept in memory.
 */
class EpgRepository(context: Context) {

    private val dir = File(context.filesDir, "epg").apply { mkdirs() }
    @Volatile var guide: Map<String, List<Programme>> = emptyMap()
        private set

    /** Every channel of the guide files: id (lower case) → display name, for manual matching. */
    @Volatile var channelNames: Map<String, String> = emptyMap()
        private set

    /** Channels without tvg-id matched by name: normalised name → guide id. */
    @Volatile var nameMatches: Map<String, String> = emptyMap()
        private set

    suspend fun load(
        urls: List<String>,
        channelIds: Set<String>,
        force: Boolean,
        progress: Progress? = null,
        /** Channels with replay: their past programmes are kept for 7 days. */
        replayIds: Set<String> = emptySet(),
        /** Normalised names of channels without tvg-id, matched with the guide's display names. */
        wantedNames: Set<String> = emptySet(),
    ) = withContext(Dispatchers.IO) {
        val past = replayIds.mapTo(HashSet()) { it.lowercase() }
        if (urls.isEmpty() || (channelIds.isEmpty() && wantedNames.isEmpty())) return@withContext
        val wanted = channelIds.mapTo(HashSet()) { it.lowercase() }
        val merged = HashMap<String, MutableList<Programme>>()
        val names = HashMap<String, String>()
        val matches = HashMap<String, String>()
        for (url in urls.distinct()) {
            val file = File(dir, "guide_${url.hashCode().toUInt()}.xml")
            runCatching {
                if (force || !file.exists() || System.currentTimeMillis() - file.lastModified() > 12 * 3600_000L) {
                    val tmp = File(file.path + ".tmp")
                    Http.open(url, progress = progress?.let { p -> { f: Float?, d: String -> p(f?.times(0.8f), "Downloading $d") } }).use { input -> tmp.outputStream().use { input.copyTo(it, 64 * 1024) } }
                    tmp.renameTo(file)
                }
                progress?.invoke(0.85f, "Reading guide…")
                Http.maybeGunzip(file.inputStream()).use { parse(it, wanted, past, merged, names, wantedNames, matches) }
            }
        }
        merged.values.forEach { list -> list.sortBy { it.start } }
        if (merged.isNotEmpty()) guide = merged
        if (names.isNotEmpty()) channelNames = names
        nameMatches = matches
    }

    fun now(tvgId: String?, at: Long = System.currentTimeMillis()): Programme? =
        tvgId?.let { guide[it.lowercase()] }?.firstOrNull { at in it.start until it.stop }

    fun upcoming(tvgId: String?, count: Int, at: Long = System.currentTimeMillis()): List<Programme> =
        tvgId?.let { guide[it.lowercase()] }?.filter { it.start >= at }?.take(count) ?: emptyList()

    /** Programmes of a channel that overlap [from, to) (for the replay screen). */
    fun between(tvgId: String?, from: Long, to: Long): List<Programme> =
        tvgId?.let { guide[it.lowercase()] }?.filter { it.stop > from && it.start < to } ?: emptyList()

    private fun parse(
        input: java.io.InputStream,
        wanted: MutableSet<String>,
        past: Set<String>,
        out: HashMap<String, MutableList<Programme>>,
        names: HashMap<String, String>,
        wantedNames: Set<String>,
        matches: HashMap<String, String>,
    ) {
        var channelId: String? = null
        val now = System.currentTimeMillis()
        val from = now - 2 * 3600_000L
        val replayFrom = now - 7 * 24 * 3600_000L
        val to = now + 24 * 3600_000L
        val format = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val parser = Xml.newPullParser()
        parser.setInput(input, null)
        var channel: String? = null; var start = 0L; var stop = 0L
        var title: String? = null; var desc: String? = null; var keep = false
        while (true) {
            when (parser.next()) {
                XmlPullParser.END_DOCUMENT -> return
                XmlPullParser.START_TAG -> when (parser.name) {
                    "channel" -> channelId = parser.getAttributeValue(null, "id")?.lowercase()
                    "display-name" -> channelId?.let { id ->
                        val name = parser.nextText().trim()
                        if (id !in names) names[id] = name
                        val norm = ProviderMerge.normName(name)
                        if (norm.isNotEmpty() && norm in wantedNames && norm !in matches) { matches[norm] = id; wanted += id }
                    }
                    "programme" -> {
                        channelId = null
                        channel = parser.getAttributeValue(null, "channel")?.lowercase()
                        start = parseTime(format, parser.getAttributeValue(null, "start"))
                        stop = parseTime(format, parser.getAttributeValue(null, "stop"))
                        keep = channel != null && channel in wanted && start < to &&
                            stop > (if (channel in past) replayFrom else from)
                        title = null; desc = null
                    }
                    "title" -> if (keep && title == null) title = parser.nextText()
                    "desc" -> if (keep && desc == null) desc = parser.nextText()
                }
                XmlPullParser.END_TAG -> if (parser.name == "programme" && keep && title != null) {
                    out.getOrPut(channel!!) { ArrayList() } += Programme(start, stop, title!!.trim(), desc?.trim())
                }
            }
        }
    }

    private fun parseTime(format: SimpleDateFormat, value: String?): Long {
        if (value.isNullOrBlank()) return 0
        val v = value.trim()
        return runCatching { format.parse(if (v.length == 14) "$v +0000" else v)!!.time }.getOrDefault(0)
    }
}
