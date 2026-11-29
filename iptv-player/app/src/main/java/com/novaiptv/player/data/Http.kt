package com.novaiptv.player.data

import java.io.BufferedInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

object Http {
    const val USER_AGENT = "NovaIPTV/1.0 (Android)"

    /** GET with manual redirect handling (HttpURLConnection won't follow http <-> https). */
    fun open(url: String): InputStream {
        var target = URL(url)
        repeat(6) {
            val c = target.openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Accept-Encoding", "gzip")
            val code = c.responseCode
            if (code in 300..399) {
                val location = c.getHeaderField("Location") ?: error("Redirect without location")
                c.disconnect()
                target = URL(target, location)
                return@repeat
            }
            if (code !in 200..299) error("Server answered HTTP $code")
            val body = c.inputStream
            return if (c.contentEncoding.equals("gzip", true)) GZIPInputStream(body) else body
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
