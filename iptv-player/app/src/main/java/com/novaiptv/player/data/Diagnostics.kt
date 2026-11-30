package com.novaiptv.player.data

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.novaiptv.player.playback.PlaybackManager
import com.novaiptv.player.ui.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local crash log: the last crash is written to the app's private storage (nothing is sent anywhere) and shown in
 * Settings → Diagnostics, where the user can share it if they want.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val file = File(context.filesDir, FILE)
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                file.writeText(
                    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()) + " (" + thread.name + ")\n" +
                        error.stackTraceToString().redactCredentials().take(20_000),
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun last(context: Context): String? = File(context.filesDir, FILE).takeIf { it.exists() }?.readText()

    fun clear(context: Context) { File(context.filesDir, FILE).delete() }
}

/** Readable diagnostic report: device, network, DNS, playlists (without logins), guide, last crash. */
object Diagnostics {
    suspend fun report(context: Context, playlists: List<Playlist>, library: Library, playback: PlaybackManager): String =
        withContext(Dispatchers.IO) {
            val app = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            val tv = (context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType ==
                Configuration.UI_MODE_TYPE_TELEVISION
            buildString {
                appendLine("IPTV Unlocked ${app?.versionName ?: "?"} (${context.packageName})")
                appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}" +
                    if (tv) " · TV" else "")
                appendLine("Network: ${network(context)} · DNS: ${Net.choice}")
                appendLine("Buffer: ${playback.bufferSeconds} s · Max quality: ${if (playback.maxQuality > 0) "${playback.maxQuality}p" else "auto"}")
                appendLine("Library: ${library.live.size} live, ${library.movies.size} movies, ${library.shows.size} shows, ${library.radio.size} radio")
                library.message?.let { appendLine("Last message: ${it.redactCredentials()}") }
                appendLine()
                playlists.forEach { p ->
                    val kind = when {
                        p.source.startsWith("stalker:") -> "Stalker portal"
                        p.source.contains("get.php") || p.source.contains("player_api.php") -> "Xtream"
                        p.source.startsWith("content:") -> "File"
                        else -> "M3U"
                    }
                    appendLine("• ${p.name} [$kind] ${p.channelCount} entries, updated ${date(p.lastUpdated)}")
                    host(p.source)?.let { h -> appendLine("  ${h.first}: ${ping(h.second)}") }
                    p.epgUrl?.let { e -> host(e)?.let { h -> appendLine("  Guide ${h.first}: ${ping(h.second)}") } }
                }
                appendLine()
                appendLine("Last crash: " + (CrashLog.last(context)?.lineSequence()?.take(12)?.joinToString("\n") ?: "none"))
            }
        }

    private fun date(ms: Long) = if (ms <= 0) "never" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))

    /** Host label shown in the report and the URL used for the test (the host's root, never the full link). */
    private fun host(url: String): Pair<String, String>? {
        val u = runCatching { java.net.URI(url.removePrefix("stalker:")) }.getOrNull() ?: return null
        if (u.scheme != "http" && u.scheme != "https") return null
        val port = if (u.port > 0) ":${u.port}" else ""
        return "${u.scheme}://${u.host}$port" to "${u.scheme}://${u.host}$port/"
    }

    /** Time to the provider's server, or the error (a 4xx from the root still means the server answers). */
    private fun ping(url: String): String = runCatching {
        val start = System.nanoTime()
        Net.client.newCall(Request.Builder().url(url).head().header("User-Agent", Http.PLAYER_USER_AGENT).build()).execute()
            .use { r -> "reachable in ${(System.nanoTime() - start) / 1_000_000} ms (HTTP ${r.code})" }
    }.getOrElse { "not reachable (${it.javaClass.simpleName}: ${it.message?.redactCredentials()})" }

    private fun network(context: Context): String {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return "?"
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "other"
        } + " · ${caps.linkDownstreamBandwidthKbps / 1000} Mb/s est."
    }
}
