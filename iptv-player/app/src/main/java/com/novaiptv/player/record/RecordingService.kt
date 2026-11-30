package com.novaiptv.player.record

import com.novaiptv.player.i18n.tr

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.novaiptv.player.MainActivity
import com.novaiptv.player.NovaApp
import com.novaiptv.player.R
import com.novaiptv.player.data.Http
import com.novaiptv.player.data.Net
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/**
 * Foreground service that records streams to files. MPEG-TS streams are copied as they arrive;
 * HLS streams are recorded segment by segment. Network drops are retried until the end time.
 */
class RecordingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val manager get() = (application as NovaApp).recordings

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground(notification(tr("Preparing recording…"), null))
        val id = intent?.getStringExtra(EXTRA_ID)
        when (intent?.action) {
            ACTION_START -> id?.let(::start)
            ACTION_STOP -> id?.let { jobs[it]?.cancel() }
        }
        if (jobs.isEmpty()) stopIfIdle()
        return START_NOT_STICKY
    }

    private fun start(id: String) {
        if (jobs.containsKey(id)) return
        val rec = manager.get(id) ?: return
        if (rec.status != RecordingStatus.SCHEDULED && rec.status != RecordingStatus.RECORDING) return
        jobs[id] = scope.launch {
            val file = rec.file ?: newFile(rec)
            manager.update(id) { it.copy(status = RecordingStatus.RECORDING, filePath = file.path, error = null) }
            var error: String? = null
            try {
                // Portal (Stalker) channels: ask the portal for the real link first.
                val link = com.novaiptv.player.data.StalkerClient.resolve(rec.streamUrl)
                FileOutputStream(file, true).use { out ->
                    val r = rec.copy(streamUrl = link)
                    if (link.substringBefore('?').endsWith(".m3u8", true)) recordHls(r, out, file)
                    else recordStream(r, out, file)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Stopped by the user.
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                val size = file.length()
                manager.update(id) {
                    it.copy(
                        status = if (size > 0) RecordingStatus.DONE else RecordingStatus.FAILED,
                        bytes = size, endMs = minOf(it.endMs, System.currentTimeMillis()),
                        error = if (size > 0) null else (error ?: tr("Nothing was received from the provider")),
                    )
                }
                jobs.remove(id)
                stopIfIdle()
            }
        }
    }

    /** Copies a continuous stream (MPEG-TS) until the end time, reconnecting after network drops. */
    private suspend fun recordStream(rec: Recording, out: OutputStream, file: File) {
        val buffer = ByteArray(64 * 1024)
        var failures = 0
        while (coroutineContext.isActive && System.currentTimeMillis() < rec.endMs) {
            try {
                Net.client.newCall(request(rec, rec.streamUrl)).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Provider answered HTTP ${response.code}")
                    val input = response.body!!.byteStream()
                    var lastReport = 0L
                    while (coroutineContext.isActive && System.currentTimeMillis() < rec.endMs) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        failures = 0
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 2_000) { lastReport = now; progress(rec, file) }
                    }
                }
            } catch (e: IOException) {
                if (++failures > 30) throw e
                delay(2_000)   // reconnect
            }
        }
    }

    /** Records an HLS stream: follows the playlist and appends each new segment. */
    private suspend fun recordHls(rec: Recording, out: OutputStream, file: File) {
        var mediaUrl = rec.streamUrl
        val seen = LinkedHashSet<String>()
        var initWritten = false
        var failures = 0
        while (coroutineContext.isActive && System.currentTimeMillis() < rec.endMs) {
            try {
                var text = fetchText(rec, mediaUrl)
                if (text.contains("#EXT-X-STREAM-INF")) {
                    // Master playlist: take the best quality variant.
                    mediaUrl = bestVariant(mediaUrl, text)
                    text = fetchText(rec, mediaUrl)
                }
                val target = Regex("#EXT-X-TARGETDURATION:(\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 6
                if (!initWritten) {
                    Regex("#EXT-X-MAP:URI=\"([^\"]+)\"").find(text)?.groupValues?.get(1)?.let { out.write(fetchBytes(rec, resolve(mediaUrl, it))) }
                    initWritten = true
                }
                text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { seg ->
                    val url = resolve(mediaUrl, seg)
                    if (seen.add(url) && System.currentTimeMillis() < rec.endMs) out.write(fetchBytes(rec, url))
                }
                while (seen.size > 500) seen.remove(seen.first())
                progress(rec, file)
                failures = 0
                if (text.contains("#EXT-X-ENDLIST")) break
                delay(target * 500)
            } catch (e: IOException) {
                if (++failures > 30) throw e
                delay(2_000)
            }
        }
    }

    private fun request(rec: Recording, url: String) = Request.Builder().url(url)
        .header("User-Agent", rec.userAgent ?: Http.PLAYER_USER_AGENT)
        .apply { rec.referrer?.let { header("Referer", it) } }
        .build()

    private fun fetchText(rec: Recording, url: String) = Net.client.newCall(request(rec, url)).execute().use {
        if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
        it.body!!.string()
    }

    private fun fetchBytes(rec: Recording, url: String) = Net.client.newCall(request(rec, url)).execute().use {
        if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
        it.body!!.bytes()
    }

    private fun bestVariant(base: String, master: String): String {
        val lines = master.lines()
        var best: String? = null
        var bestBw = -1L
        lines.forEachIndexed { i, l ->
            if (l.startsWith("#EXT-X-STREAM-INF")) {
                val bw = Regex("BANDWIDTH=(\\d+)").find(l)?.groupValues?.get(1)?.toLongOrNull() ?: 0
                val uri = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim()
                if (uri != null && bw > bestBw) { bestBw = bw; best = uri }
            }
        }
        return best?.let { resolve(base, it) } ?: base
    }

    private fun resolve(base: String, ref: String) = java.net.URI(base).resolve(ref.trim()).toString()

    private fun newFile(rec: Recording): File {
        val safe = (rec.channelName + " " + rec.title).replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(60).ifBlank { "recording" }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date(rec.startMs))
        val ext = "ts"
        return File(manager.folder, "${stamp}_$safe.$ext")
    }

    private fun progress(rec: Recording, file: File) {
        val size = file.length()
        manager.update(rec.id) { it.copy(bytes = size) }
        val left = ((rec.endMs - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
        val text = "%s · %.0f MB · %d min left".format(rec.channelName, size / 1_048_576f, left)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(tr("Recording: {0}", rec.title), text, rec.id))
    }

    private fun stopIfIdle() {
        if (jobs.isNotEmpty()) return
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startInForeground(n: Notification) {
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
    }

    private fun notification(title: String, text: String?, stopId: String? = null): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Recordings"), NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_logo)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .apply {
                if (stopId != null) addAction(0, "Stop", PendingIntent.getService(
                    this@RecordingService, stopId.hashCode(),
                    Intent(this@RecordingService, RecordingService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_ID, stopId),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ))
            }
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.novaiptv.player.RECORD_START"
        const val ACTION_STOP = "com.novaiptv.player.RECORD_STOP"
        const val EXTRA_ID = "id"
        private const val CHANNEL = "recordings"
        private const val NOTIFICATION_ID = 42
    }
}
