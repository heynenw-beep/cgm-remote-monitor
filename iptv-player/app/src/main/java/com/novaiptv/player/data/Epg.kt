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

    suspend fun load(urls: List<String>, channelIds: Set<String>, force: Boolean, progress: Progress? = null) = withContext(Dispatchers.IO) {
        if (urls.isEmpty() || channelIds.isEmpty()) return@withContext
        val wanted = channelIds.mapTo(HashSet()) { it.lowercase() }
        val merged = HashMap<String, MutableList<Programme>>()
        for (url in urls.distinct()) {
            val file = File(dir, "guide_${url.hashCode().toUInt()}.xml")
            runCatching {
                if (force || !file.exists() || System.currentTimeMillis() - file.lastModified() > 12 * 3600_000L) {
                    val tmp = File(file.path + ".tmp")
                    Http.open(url, progress = progress?.let { p -> { f: Float?, d: String -> p(f?.times(0.8f), "Downloading $d") } }).use { input -> tmp.outputStream().use { input.copyTo(it, 64 * 1024) } }
                    tmp.renameTo(file)
                }
                progress?.invoke(0.85f, "Reading guide…")
                Http.maybeGunzip(file.inputStream()).use { parse(it, wanted, merged) }
            }
        }
        merged.values.forEach { list -> list.sortBy { it.start } }
        if (merged.isNotEmpty()) guide = merged
    }

    fun now(tvgId: String?, at: Long = System.currentTimeMillis()): Programme? =
        tvgId?.let { guide[it.lowercase()] }?.firstOrNull { at in it.start until it.stop }

    fun upcoming(tvgId: String?, count: Int, at: Long = System.currentTimeMillis()): List<Programme> =
        tvgId?.let { guide[it.lowercase()] }?.filter { it.start >= at }?.take(count) ?: emptyList()

    private fun parse(input: java.io.InputStream, wanted: Set<String>, out: HashMap<String, MutableList<Programme>>) {
        val now = System.currentTimeMillis()
        val from = now - 2 * 3600_000L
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
                    "programme" -> {
                        channel = parser.getAttributeValue(null, "channel")?.lowercase()
                        start = parseTime(format, parser.getAttributeValue(null, "start"))
                        stop = parseTime(format, parser.getAttributeValue(null, "stop"))
                        keep = channel != null && channel in wanted && stop > from && start < to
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
