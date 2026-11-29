package com.novaiptv.player.data

import android.content.Context
import android.util.JsonReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStreamReader
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Finds a logo for channels whose playlist has no (or a dead) tvg-logo, using the open
 * iptv-org channel database. A snapshot ships inside the APK (assets/logo_index.tsv.gz, built by
 * tools/build_logo_index.py) and is refreshed from the internet once a week.
 */
class LogoDirectory(private val context: Context) {

    private val file = File(context.filesDir, "logo_index.tsv.gz")
    @Volatile private var index: Map<String, String> = emptyMap()

    suspend fun load() = withContext(Dispatchers.IO) {
        if (index.isNotEmpty()) return@withContext
        index = runCatching { read(if (file.exists()) file.inputStream() else context.assets.open("logo_index.tsv.gz")) }
            .getOrElse { runCatching { read(context.assets.open("logo_index.tsv.gz")) }.getOrDefault(emptyMap()) }
    }

    /** Downloads the latest iptv-org data if the local copy is older than a week. */
    suspend fun refreshIfStale(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!force && file.exists() && System.currentTimeMillis() - file.lastModified() < WEEK) return@withContext
        runCatching {
            val best = HashMap<String, Pair<Int, String>>()
            Http.open("$API/logos.json").use { stream ->
                JsonReader(InputStreamReader(stream)).use { r ->
                    r.beginArray()
                    while (r.hasNext()) {
                        var channel: String? = null; var feed: String? = null; var url: String? = null
                        var format: String? = null; var width = 0; var inUse = true
                        r.beginObject()
                        while (r.hasNext()) when (r.nextName()) {
                            "channel" -> channel = r.stringOrNull()
                            "feed" -> feed = r.stringOrNull()
                            "url" -> url = r.stringOrNull()
                            "format" -> format = r.stringOrNull()
                            "width" -> width = r.stringOrNull()?.toIntOrNull() ?: 0
                            "in_use" -> inUse = r.nextBoolean()
                            else -> r.skipValue()
                        }
                        r.endObject()
                        if (channel == null || url == null) continue
                        // Lower is better: main feed, in use, raster format, wide image.
                        val rank = (if (feed != null) 100_000_000 else 0) + (if (inUse) 0 else 10_000_000) +
                            (FORMATS[format] ?: 5) * 1_000_000 + (999_999 - width.coerceAtMost(999_999))
                        val cur = best[channel]
                        if (cur == null || rank < cur.first) best[channel] = rank to url
                    }
                    r.endArray()
                }
            }
            val out = LinkedHashMap<String, String>()
            Http.open("$API/channels.json").use { stream ->
                JsonReader(InputStreamReader(stream)).use { r ->
                    r.beginArray()
                    while (r.hasNext()) {
                        var id: String? = null; var closed = false
                        val names = ArrayList<String>()
                        r.beginObject()
                        while (r.hasNext()) when (r.nextName()) {
                            "id" -> id = r.stringOrNull()
                            "name" -> r.stringOrNull()?.let(names::add)
                            "alt_names" -> { r.beginArray(); while (r.hasNext()) r.stringOrNull()?.let(names::add); r.endArray() }
                            "closed" -> closed = r.stringOrNull() != null
                            else -> r.skipValue()
                        }
                        r.endObject()
                        val url = id?.let { best[it]?.second } ?: continue
                        if (closed) continue
                        out.putIfAbsent(id.lowercase(), url)
                        names.map(::normalize).filter { it.isNotEmpty() }.forEach { out.putIfAbsent(it, url) }
                    }
                    r.endArray()
                }
            }
            if (out.size > 1000) {
                val tmp = File(file.path + ".tmp")
                GZIPOutputStream(tmp.outputStream()).bufferedWriter().use { w ->
                    out.forEach { (k, v) -> w.append(k).append('\t').append(v).append('\n') }
                }
                tmp.renameTo(file)
                index = out
            }
        }
    }

    fun find(channel: Channel): String? {
        val idx = index
        if (idx.isEmpty()) return null
        channel.tvgId?.lowercase()?.let { id ->
            idx[id]?.let { return it }
            idx[id.substringBefore('@')]?.let { return it }
        }
        val key = normalize(channel.name)
        if (key.isEmpty()) return null
        return idx[key] ?: channel.tvgId?.let { idx[normalize(it.substringBefore('.'))] }
    }

    private fun read(input: java.io.InputStream): Map<String, String> {
        val map = HashMap<String, String>(80_000)
        GZIPInputStream(input).bufferedReader().useLines { lines ->
            lines.forEach { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) map[line.substring(0, tab)] = line.substring(tab + 1)
            }
        }
        return map
    }

    private fun JsonReader.stringOrNull(): String? =
        if (peek() == android.util.JsonToken.NULL) { nextNull(); null } else nextString()

    companion object {
        private const val API = "https://iptv-org.github.io/api"
        private const val WEEK = 7L * 24 * 3600 * 1000
        private val FORMATS = mapOf("PNG" to 0, "JPEG" to 1, "WebP" to 2, "GIF" to 3, "SVG" to 4, "AVIF" to 9)

        private val STRIP = Regex("""\[.*?]|\(.*?\)|\b(hd|fhd|uhd|sd|4k|8k|hevc|h265|h264|1080p|1080i|720p|2160p|backup|alt)\b""")
        private val PREFIX = Regex("""^[a-z]{2,3}\s*[:|]\s*""")
        private val NON_ALNUM = Regex("[^a-z0-9]")
        private val MARKS = Regex("\\p{Mn}+")

        /** Must match normalize() in tools/build_logo_index.py. */
        fun normalize(name: String): String {
            val ascii = MARKS.replace(Normalizer.normalize(name, Normalizer.Form.NFKD), "")
                .filter { it.code < 128 }.lowercase()
            var s = PREFIX.replace(ascii.trim(), "")
            s = STRIP.replace(s, " ")
            return NON_ALNUM.replace(s, "")
        }
    }
}
