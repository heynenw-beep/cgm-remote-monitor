package com.novaiptv.player.data

import com.novaiptv.player.i18n.tr

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Xtream Codes panel credentials, taken from a `…/get.php?username=…&password=…` link
 * (or a `player_api.php` link).
 */
data class XtreamLogin(val baseUrl: String, val username: String, val password: String) {

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun api(action: String? = null, extra: String = ""): String =
        "$baseUrl/player_api.php?username=${enc(username)}&password=${enc(password)}" +
            (action?.let { "&action=$it" } ?: "") + extra

    val xmltvUrl: String get() = "$baseUrl/xmltv.php?username=${enc(username)}&password=${enc(password)}"

    fun liveUrl(id: String) = "$baseUrl/live/$username/$password/$id.ts"
    fun movieUrl(id: String, ext: String) = "$baseUrl/movie/$username/$password/$id.${ext.ifBlank { "mp4" }}"
    fun episodeUrl(id: String, ext: String) = "$baseUrl/series/$username/$password/$id.${ext.ifBlank { "mp4" }}"

    companion object {
        private val STREAM = Regex("""^(https?://[^/]+(?:/.*?)?)/(movie|series|live)/([^/]+)/([^/]+)/([^/.?]+)""")

        /** Login + stream id from a stream URL such as http://host:8080/movie/user/pass/123.mkv. */
        fun fromStreamUrl(url: String): Pair<XtreamLogin, String>? {
            val m = STREAM.find(url) ?: return null
            val (base, _, user, pass, id) = m.destructured
            return XtreamLogin(base, user, pass) to id
        }

        fun fromUrl(url: String): XtreamLogin? {
            val uri = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return null
            if (uri.scheme?.startsWith("http") != true || uri.host.isNullOrBlank()) return null
            val user = uri.getQueryParameter("username") ?: return null
            val pass = uri.getQueryParameter("password") ?: return null
            val path = uri.path.orEmpty()
            val dir = path.substringBeforeLast('/', "")
            val base = "${uri.scheme}://${uri.encodedAuthority}$dir".trimEnd('/')
            return XtreamLogin(base, user, pass)
        }
    }
}

/**
 * Loads a whole Xtream library through `player_api.php` — the API used by most IPTV apps —
 * for providers that disable the get.php M3U export. Series episodes are loaded on demand.
 */
class XtreamClient(private val login: XtreamLogin) {

    private fun get(url: String): String {
        var last: Exception? = null
        for (ua in Http.PLAYLIST_USER_AGENTS) {
            try {
                val body = Http.readText(url, ua).trim()
                if (body.startsWith("{") || body.startsWith("[")) return body
                last = IllegalStateException(tr("Unexpected answer from the provider"))
            } catch (e: HttpStatusException) {
                last = e
            }
        }
        throw last ?: IllegalStateException(tr("No answer from the provider"))
    }

    private fun array(action: String): JSONArray {
        val body = get(login.api(action))
        return if (body.startsWith("[")) JSONArray(body) else JSONArray()
    }

    private fun categories(action: String): Map<String, String> {
        val arr = array(action)
        return (0 until arr.length()).associate {
            val o = arr.getJSONObject(it)
            o.optString("category_id") to o.optString("category_name").ifBlank { "Uncategorized" }
        }
    }

    /** Verifies the login; throws a readable error when the account is refused or expired. */
    fun checkAccount(): String? {
        val root = JSONObject(get(login.api()))
        val info = root.optJSONObject("user_info")
            ?: throw IllegalStateException(tr("This server does not look like an Xtream Codes panel"))
        if (info.optString("auth") == "0") throw IllegalStateException(tr("Login refused by the provider: check username and password"))
        val status = info.optString("status")
        if (status.isNotBlank() && !status.equals("Active", true)) throw IllegalStateException(tr("Provider account status: {0}", status))
        return root.optJSONObject("server_info")?.optString("timezone")?.takeIf { it.isNotBlank() }
    }

    fun loadLibrary(progress: Progress? = null): List<Channel> {
        val steps = listOf(tr("Login"), tr("Live categories"), tr("Live channels"), tr("Movie categories"), tr("Movies"), tr("Series categories"), tr("Series"))
        var step = 0
        fun next() { progress?.invoke(step.toFloat() / steps.size, steps.getOrElse(step) { "" }); step++ }
        next()
        val timezone = checkAccount()
        val out = ArrayList<Channel>()

        val liveCats = run { next(); categories("get_live_categories") }
        run { next(); array("get_live_streams") }.forEachObject { o ->
            val id = o.optString("stream_id").ifBlank { return@forEachObject }
            val radio = o.optString("stream_type").contains("radio", true)
            out += Channel(
                name = o.optString("name").trim(),
                url = login.liveUrl(id),
                logo = o.optString("stream_icon").takeIf { it.startsWith("http") },
                group = liveCats[o.optString("category_id")] ?: "Uncategorized",
                tvgId = o.optString("epg_channel_id").takeIf { it.isNotBlank() && it != "null" },
                type = if (radio) ContentType.RADIO else ContentType.LIVE,
                // Replay (timeshift) offered by the provider for this channel.
                catchupDays = if (o.optString("tv_archive") == "1") o.optString("tv_archive_duration").toIntOrNull()?.coerceAtLeast(1) ?: 1 else 0,
                catchupType = if (o.optString("tv_archive") == "1") "xc" else null,
                timezone = timezone,
            )
        }

        val vodCats = run { next(); categories("get_vod_categories") }
        run { next(); array("get_vod_streams") }.forEachObject { o ->
            val id = o.optString("stream_id").ifBlank { return@forEachObject }
            out += Channel(
                name = o.optString("name").trim(),
                url = login.movieUrl(id, o.optString("container_extension")),
                logo = o.optString("stream_icon").takeIf { it.startsWith("http") },
                group = vodCats[o.optString("category_id")] ?: tr("Movies"),
                tvgId = null,
                type = ContentType.MOVIE,
                rating = o.optString("rating").replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 },
                added = o.optString("added").toLongOrNull()?.takeIf { it > 0 }?.times(1000),
            )
        }

        // Each series becomes one entry pointing at its get_series_info call; episodes load when opened.
        val seriesCats = run { next(); categories("get_series_categories") }
        run { next(); array("get_series") }.forEachObject { o ->
            val id = o.optString("series_id").ifBlank { return@forEachObject }
            out += Channel(
                name = o.optString("name").trim(),
                url = login.api("get_series_info", "&series_id=$id"),
                logo = o.optString("cover").takeIf { it.startsWith("http") },
                group = seriesCats[o.optString("category_id")] ?: tr("Series"),
                tvgId = null,
                type = ContentType.SERIES,
                rating = o.optString("rating").replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 },
                added = o.optString("last_modified").toLongOrNull()?.takeIf { it > 0 }?.times(1000),
            )
        }
        progress?.invoke(1f, "${out.size} entries")
        return out
    }

    companion object {
        fun isSeriesInfoUrl(url: String) = url.contains("action=get_series_info")

        /** Details of one movie (get_vod_info), or null when the panel has none. */
        fun movieInfo(movieUrl: String): MediaInfo? {
            val (login, id) = XtreamLogin.fromStreamUrl(movieUrl) ?: return null
            val body = XtreamClient(login).get(login.api("get_vod_info", "&vod_id=$id"))
            if (!body.startsWith("{")) return null
            return MediaInfo.fromXtream(JSONObject(body).optJSONObject("info"))
        }

        /** Details of a series from its get_series_info URL. */
        fun seriesInfo(infoUrl: String): MediaInfo? {
            val login = XtreamLogin.fromUrl(infoUrl) ?: return null
            val body = XtreamClient(login).get(infoUrl)
            if (!body.startsWith("{")) return null
            return MediaInfo.fromXtream(JSONObject(body).optJSONObject("info"))
        }

        /**
         * Does this provider offer movie / series details? Asks for the details of a few movies
         * (or series) and checks that at least one comes back with real content.
         */
        fun providerHasInfo(channels: List<Channel>): Boolean {
            val movies = channels.filter { it.type == ContentType.MOVIE && XtreamLogin.fromStreamUrl(it.url) != null }
            val series = channels.filter { isSeriesInfoUrl(it.url) }
            val samples = movies.shuffled().take(3).map { { movieInfo(it.url) } } + series.shuffled().take(2).map { { seriesInfo(it.url) } }
            return samples.any { probe -> runCatching { probe() }.getOrNull() != null }
        }

        /** Fetches the episodes of one series from its get_series_info URL. */
        fun loadEpisodes(infoUrl: String, showName: String, group: String): List<Episode> {
            val login = XtreamLogin.fromUrl(infoUrl) ?: return emptyList()
            val json = JSONObject(XtreamClient(login).get(infoUrl))
            val cover = json.optJSONObject("info")?.optString("cover")?.takeIf { it.startsWith("http") }
            val seasons = json.optJSONObject("episodes") ?: return emptyList()
            val out = ArrayList<Episode>()
            seasons.keys().forEach { key ->
                seasons.optJSONArray(key)?.forEachObject { e ->
                    val season = e.optString("season").toIntOrNull() ?: key.toIntOrNull() ?: 1
                    val number = e.optString("episode_num").toIntOrNull() ?: (out.size + 1)
                    val title = e.optString("title").trim()
                    val image = e.optJSONObject("info")?.optString("movie_image")?.takeIf { it.startsWith("http") }
                    val channel = Channel(
                        name = "$showName S%02d E%02d".format(season, number),
                        url = login.episodeUrl(e.optString("id"), e.optString("container_extension")),
                        logo = image ?: cover,
                        group = group,
                        tvgId = null,
                        type = ContentType.SERIES,
                    )
                    out += Episode(channel, season, number, title.removePrefix(showName).trim(' ', '-', '|', ':').ifBlank { "Episode $number" })
                }
            }
            return out.sortedWith(compareBy({ it.season }, { it.number }))
        }
    }
}

private inline fun JSONArray.forEachObject(block: (JSONObject) -> Unit) {
    for (i in 0 until length()) optJSONObject(i)?.let(block)
}

/** Writes channels as an extended M3U, so Xtream libraries share the M3U cache format. */
object M3uWriter {
    fun write(channels: List<Channel>, epgUrl: String?): String = buildString {
        append("#EXTM3U")
        epgUrl?.let { append(" url-tvg=\"").append(it.q()).append('"') }
        append('\n')
        channels.forEach { c ->
            append("#EXTINF:-1")
            c.tvgId?.let { append(" tvg-id=\"").append(it.q()).append('"') }
            c.logo?.let { append(" tvg-logo=\"").append(it.q()).append('"') }
            append(" group-title=\"").append(c.group.q()).append('"')
            append(" nova-type=\"").append(c.type.name.lowercase()).append('"')
            c.rating?.let { append(" nova-rating=\"").append(it).append('"') }
            c.added?.let { append(" nova-added=\"").append(it).append('"') }
            if (c.catchupDays > 0) {
                append(" catchup=\"").append(c.catchupType ?: "default").append("\" catchup-days=\"").append(c.catchupDays).append('"')
                c.catchupSource?.let { append(" catchup-source=\"").append(it.q()).append('"') }
                c.timezone?.let { append(" catchup-tz=\"").append(it).append('"') }
            }
            append(',').append(c.name.replace('\n', ' ')).append('\n')
            append(c.url).append('\n')
        }
    }

    private fun String.q() = replace('"', '\'')
}
