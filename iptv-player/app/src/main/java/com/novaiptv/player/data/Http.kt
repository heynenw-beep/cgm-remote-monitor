package com.novaiptv.player.data

import java.io.BufferedInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

object Http {
    const val USER_AGENT = "NovaIPTV/1.0 (Android)"

    /**
     * IPTV panels often return an empty page to unknown apps. These player user-agents are
     * tried in order when downloading playlists; the first one is also used for streams.
     */
    const val PLAYER_USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"
    val PLAYLIST_USER_AGENTS = listOf(
        PLAYER_USER_AGENT,
        "okhttp/4.12.0",
        "Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36",
        USER_AGENT,
    )

    /** Downloads a text resource (gzip handled). */
    fun readText(url: String, userAgent: String = USER_AGENT, progress: Progress? = null): String =
        maybeGunzip(open(url, userAgent, progress)).use { it.bufferedReader().readText() }

    /** GET with manual redirect handling (HttpURLConnection won't follow http <-> https). */
    /**
     * Opens a download. With [progress], reports bytes received (and a fraction when the server
     * sends Content-Length) so the UI can show a loading gauge.
     */
    fun open(url: String, userAgent: String = USER_AGENT, progress: Progress? = null): InputStream {
        var target = URL(url)
        repeat(6) {
            val c = target.openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", userAgent)
            c.setRequestProperty("Accept", "*/*")
            val code = c.responseCode
            if (code in 300..399) {
                val location = c.getHeaderField("Location") ?: error("Redirect without location")
                c.disconnect()
                target = URL(target, location)
                return@repeat
            }
            if (code !in 200..299) throw HttpStatusException(code)
            val length = c.contentLengthLong
            return if (progress == null) c.inputStream else CountingInputStream(c.inputStream, length, progress)
        }
        error("Too many redirects")
    }

    /** Transparently un-gzips streams that start with the gzip magic bytes (e.g. guide.xml.gz). */
    fun maybeGunzip(input: InputStream): InputStream {
        val b = BufferedInputStream(input, 64 * 1024)
        b.mark(2)
        val m1 = b.read(); val m2 = b.read()
        b.reset()
        return if (m1 == 0x1f && m2 == 0x8b) GZIPInputStream(b, 64 * 1024) else b
    }
}

class HttpStatusException(val code: Int) : java.io.IOException(
    when (code) {
        401, 403 -> "The server refused access (HTTP $code). Check your username / password or subscription."
        404 -> "Not found on the server (HTTP 404). Check the link."
        else -> "Server answered HTTP $code"
    },
)

/** Removes username / password from links before showing them in messages. */
fun String.redactCredentials(): String =
    replace(Regex("""(?i)(username|password|user|pass)=[^&\s]*"""), "$1=***")
        .replace(Regex("""/(live|movie|series)/[^/]+/[^/]+/"""), "/$1/***/***/")

/** Loading progress callback: fraction 0..1 when known (null = indeterminate) and a short detail text. */
typealias Progress = (fraction: Float?, detail: String) -> Unit

private class CountingInputStream(
    input: InputStream,
    private val total: Long,
    private val progress: Progress,
) : java.io.FilterInputStream(input) {
    private var count = 0L
    private var lastReport = 0L

    override fun read(): Int = super.read().also { if (it >= 0) advance(1) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) advance(it.toLong()) }

    private fun advance(n: Long) {
        count += n
        if (count - lastReport >= 128 * 1024 || count == total) {
            lastReport = count
            val mb = "%.1f MB".format(count / 1_048_576f)
            if (total > 0) progress(count.toFloat() / total, "$mb / ${"%.1f MB".format(total / 1_048_576f)}")
            else progress(null, mb)
        }
    }
}
