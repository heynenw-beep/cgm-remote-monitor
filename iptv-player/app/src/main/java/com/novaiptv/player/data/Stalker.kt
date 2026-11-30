package com.novaiptv.player.data

import com.novaiptv.player.i18n.tr
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Stalker / Ministra portal ("MAC portal"): a portal URL + the MAC address the provider registered.
 *
 * Stored as a playlist source `stalker:<portal url>#<mac>`. Channels get the URL `stalker://<portal>#<mac>/<cmd>`:
 * the real stream link is asked to the portal (create_link) just before playing, because portal links expire.
 */
data class StalkerPortal(val portal: String, val mac: String) {
    /** Portal root ("http://host:port" or "http://host/stalker_portal"). */
    val base: String get() = portal.trimEnd('/').removeSuffix("/c").removeSuffix("/portal.php").removeSuffix("/server/load.php")

    /** API endpoints to try, the classic one first. */
    val apis: List<String>
        get() = if (base.endsWith("/stalker_portal")) listOf("$base/server/load.php", "$base/portal.php")
        else listOf("$base/portal.php", "$base/stalker_portal/server/load.php", "$base/server/load.php")

    val source: String get() = "stalker:$portal#$mac"

    fun channelUrl(cmd: String): String = "stalker://$portal#$mac/" + URLEncoder.encode(cmd, "UTF-8")

    companion object {
        val MAC = Regex("""^[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}$""")

        fun fromSource(source: String): StalkerPortal? {
            if (!source.startsWith("stalker:")) return null
            val rest = source.removePrefix("stalker:")
            val portal = rest.substringBeforeLast('#')
            val mac = rest.substringAfterLast('#', "")
            return if (portal.startsWith("http") && MAC.matches(mac)) StalkerPortal(portal, mac.uppercase()) else null
        }

        /** Portal and command of a `stalker://` channel URL. */
        fun parseChannelUrl(url: String): Pair<StalkerPortal, String>? {
            if (!url.startsWith("stalker://")) return null
            val rest = url.removePrefix("stalker://")
            val hash = rest.indexOf('#').takeIf { it > 0 } ?: return null
            val portal = rest.substring(0, hash)
            val mac = rest.substring(hash + 1, hash + 18)
            val cmd = URLDecoder.decode(rest.substring(hash + 19), "UTF-8")
            return StalkerPortal(portal, mac.uppercase()) to cmd
        }

        /** Real stream URL inside a portal "cmd" ("ffmpeg http://…"), or null when the portal must create the link. */
        fun directUrl(cmd: String): String? {
            val url = cmd.trim().substringAfter(' ', cmd.trim()).trim()
            if (!url.startsWith("http")) return null
            val host = url.toHttpUrlOrNull()?.host ?: return null
            return url.takeIf { host != "localhost" && host != "127.0.0.1" && !url.contains("stream=&") }
        }
    }
}

class StalkerClient(private val portal: StalkerPortal) {
    private var api: String = portal.apis.first()

    private fun request(params: String, token: String?): JSONObject {
        val url = "$api?$params&JsHttpRequest=1-xml"
        val b = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("X-User-Agent", "Model: MAG250; Link: WiFi")
            .header("Referer", "${portal.base}/c/")
            .header("Cookie", "mac=${URLEncoder.encode(portal.mac, "UTF-8")}; stb_lang=en; timezone=Europe%2FParis")
        token?.let { b.header("Authorization", "Bearer $it") }
        Net.client.newCall(b.build()).execute().use { r ->
            if (!r.isSuccessful) throw HttpStatusException(r.code)
            val body = r.body?.string().orEmpty()
            val json = runCatching { JSONObject(body) }.getOrElse { throw IllegalStateException(tr("The portal did not answer like a Stalker portal")) }
            return json
        }
    }

    /** Handshake + profile; finds the right API path. Returns the session token. */
    fun login(): String {
        tokens[portal.source]?.let { return it }
        var last: Exception? = null
        for (candidate in portal.apis) {
            api = candidate
            try {
                val token = request("type=stb&action=handshake&token=", null).optJSONObject("js")?.optString("token")
                    ?.takeIf { it.isNotBlank() } ?: throw IllegalStateException(tr("The portal refused this MAC address"))
                val profile = request("type=stb&action=get_profile&hd=1&stb_type=MAG250&num_banks=2&ver=", token).optJSONObject("js")
                if (profile != null && profile.optString("status") == "1" && profile.optString("blocked") == "1") {
                    throw IllegalStateException(tr("This MAC address is blocked by the portal"))
                }
                apis[portal.source] = candidate
                tokens[portal.source] = token
                return token
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IllegalStateException(tr("Cannot reach the portal"))
    }

    private fun <T> session(block: (String) -> T): T {
        apis[portal.source]?.let { api = it }
        return try {
            block(login())
        } catch (e: Exception) {
            tokens.remove(portal.source)     // token expired: log in again once
            block(login())
        }
    }

    /** Live channels (with their genres as groups). */
    fun loadLibrary(progress: Progress? = null): List<Channel> = session { token ->
        progress?.invoke(0.1f, tr("Portal: categories"))
        val genres = HashMap<String, String>()
        request("type=itv&action=get_genres", token).optJSONArray("js")?.forEachObj { g ->
            genres[g.optString("id")] = g.optString("title")
        }
        progress?.invoke(0.3f, tr("Portal: channels"))
        val data: JSONArray = request("type=itv&action=get_all_channels", token).optJSONObject("js")?.optJSONArray("data")
            ?: JSONArray()
        val out = ArrayList<Channel>()
        data.forEachObj { c ->
            val cmd = c.optString("cmd").ifBlank { return@forEachObj }
            out += Channel(
                name = c.optString("name").trim(),
                url = portal.channelUrl(cmd),
                logo = c.optString("logo").takeIf { it.startsWith("http") }
                    ?: c.optString("logo").takeIf { it.isNotBlank() }?.let { "${portal.base}/misc/logos/320/$it" },
                group = genres[c.optString("tv_genre_id")] ?: tr("Live TV"),
                tvgId = c.optString("xmltv_id").ifBlank { null },
                type = if (c.optInt("radio") == 1) ContentType.RADIO else ContentType.LIVE,
            )
        }
        progress?.invoke(0.9f, tr("{0} channels", out.size))
        out
    }

    /** Asks the portal for the real, temporary stream link of [cmd]. */
    fun createLink(cmd: String): String {
        StalkerPortal.directUrl(cmd)?.let { return it }
        return session { token ->
            val js = request("type=itv&action=create_link&cmd=${URLEncoder.encode(cmd, "UTF-8")}&series=&forced_storage=undefined&disable_ad=0&download=0", token)
                .optJSONObject("js")
            val link = js?.optString("cmd").orEmpty().trim().substringAfter(' ', js?.optString("cmd").orEmpty().trim()).trim()
            link.takeIf { it.startsWith("http") } ?: throw IllegalStateException(tr("The portal did not give a stream link"))
        }
    }

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3"
        private val tokens = ConcurrentHashMap<String, String>()
        private val apis = ConcurrentHashMap<String, String>()

        /** Real URL for any channel URL: portal links are created on demand, other URLs are returned as is. */
        fun resolve(url: String): String {
            val (portal, cmd) = StalkerPortal.parseChannelUrl(url) ?: return url
            return StalkerClient(portal).createLink(cmd)
        }

        fun needsResolve(url: String) = url.startsWith("stalker://")

        internal fun resetSessions() { tokens.clear(); apis.clear() }
    }
}

private inline fun JSONArray.forEachObj(block: (JSONObject) -> Unit) {
    for (i in 0 until length()) optJSONObject(i)?.let(block)
}
