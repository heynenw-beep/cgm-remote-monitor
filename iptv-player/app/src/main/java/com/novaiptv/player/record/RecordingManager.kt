package com.novaiptv.player.record

import com.novaiptv.player.i18n.tr

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.ContentType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class RecordingStatus { SCHEDULED, RECORDING, DONE, FAILED, CANCELLED }

data class Recording(
    val id: String,
    val title: String,
    val channelName: String,
    val channelLogo: String?,
    val streamUrl: String,
    val userAgent: String?,
    val referrer: String?,
    val startMs: Long,
    val endMs: Long,
    val status: RecordingStatus,
    val filePath: String? = null,
    val bytes: Long = 0,
    val error: String? = null,
) {
    val file: File? get() = filePath?.let(::File)

    /** Playable item for the player. */
    fun asChannel(): Channel? = file?.takeIf { it.exists() }?.let {
        Channel("$title · $channelName", it.toURI().toString(), channelLogo, channelName, null, ContentType.MOVIE)
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("channel", channelName)
        .put("logo", channelLogo ?: "").put("url", streamUrl).put("ua", userAgent ?: "").put("ref", referrer ?: "")
        .put("start", startMs).put("end", endMs).put("status", status.name).put("file", filePath ?: "")
        .put("bytes", bytes).put("error", error ?: "")

    companion object {
        fun fromJson(o: JSONObject) = Recording(
            o.getString("id"), o.optString("title"), o.optString("channel"), o.optString("logo").ifBlank { null },
            o.optString("url"), o.optString("ua").ifBlank { null }, o.optString("ref").ifBlank { null },
            o.optLong("start"), o.optLong("end"),
            runCatching { RecordingStatus.valueOf(o.optString("status")) }.getOrDefault(RecordingStatus.FAILED),
            o.optString("file").ifBlank { null }, o.optLong("bytes"), o.optString("error").ifBlank { null },
        )
    }
}

/**
 * Keeps the list of recordings (scheduled, in progress, done), schedules them with exact alarms and
 * starts [RecordingService], which downloads the stream to a file in the app's Movies folder.
 */
class RecordingManager(private val context: Context) {

    private val store = File(context.filesDir, "recordings.json")
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<Recording>> = _items.asStateFlow()

    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    val folder: File
        get() = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir, "recordings").apply { mkdirs() }

    fun get(id: String) = _items.value.firstOrNull { it.id == id }

    /** Starts recording now, until [endMs] (end of the programme) or for at most 6 hours. */
    fun recordNow(channel: Channel, title: String, endMs: Long?): Recording {
        val now = System.currentTimeMillis()
        val rec = newRecording(channel, title, now, endMs ?: (now + MAX_DURATION))
        add(rec)
        startService(rec.id)
        return rec
    }

    /** Schedules a programme: starts 1 min early and keeps 5 min after the planned end. */
    fun schedule(channel: Channel, title: String, startMs: Long, endMs: Long): Recording {
        val rec = newRecording(channel, title, startMs - PRE_ROLL, endMs + POST_ROLL)
        add(rec)
        if (rec.startMs <= System.currentTimeMillis()) startService(rec.id) else setAlarm(rec)
        return rec
    }

    /** Stops a running recording (keeps the file) or cancels a scheduled one. */
    fun stop(id: String) {
        val rec = get(id) ?: return
        when (rec.status) {
            RecordingStatus.RECORDING -> context.startService(Intent(context, RecordingService::class.java)
                .setAction(RecordingService.ACTION_STOP).putExtra(RecordingService.EXTRA_ID, id))
            RecordingStatus.SCHEDULED -> {
                cancelAlarm(rec)
                update(id) { it.copy(status = RecordingStatus.CANCELLED) }
            }
            else -> Unit
        }
    }

    fun delete(id: String) {
        val rec = get(id) ?: return
        if (rec.status == RecordingStatus.RECORDING || rec.status == RecordingStatus.SCHEDULED) stop(id)
        rec.file?.delete()
        _items.update { list -> list.filterNot { it.id == id } }
        save()
    }

    /** Exact alarms make scheduled recordings start on time (Android 12+ asks the user to allow them). */
    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    /** After a reboot: alarms are lost, re-create them; resume recordings that were running. */
    fun restoreAfterBoot() {
        val now = System.currentTimeMillis()
        _items.value.forEach { r ->
            when {
                r.status == RecordingStatus.SCHEDULED && r.endMs > now ->
                    if (r.startMs <= now) startService(r.id) else setAlarm(r)
                r.status == RecordingStatus.RECORDING && r.endMs > now -> startService(r.id)
                r.status == RecordingStatus.RECORDING || r.status == RecordingStatus.SCHEDULED ->
                    update(r.id) { it.copy(status = if (it.bytes > 0) RecordingStatus.DONE else RecordingStatus.FAILED,
                        error = it.error ?: tr("Interrupted (device restarted)")) }
            }
        }
    }

    fun totalBytes(): Long = _items.value.sumOf { r -> r.file?.takeIf { it.exists() }?.length() ?: 0L }

    internal fun update(id: String, change: (Recording) -> Recording) {
        _items.update { list -> list.map { if (it.id == id) change(it) else it } }
        save()
    }

    internal fun startService(id: String) {
        val intent = Intent(context, RecordingService::class.java)
            .setAction(RecordingService.ACTION_START).putExtra(RecordingService.EXTRA_ID, id)
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            // Android 12+ may refuse to start it from the background (e.g. an inexact alarm).
            update(id) { it.copy(status = RecordingStatus.FAILED,
                error = "Android blocked the recording from starting. Allow “Alarms & reminders” for this app.") }
        }
    }

    private fun newRecording(channel: Channel, title: String, start: Long, end: Long) = Recording(
        id = UUID.randomUUID().toString(), title = title, channelName = channel.name, channelLogo = channel.logo ?: channel.altLogo,
        streamUrl = channel.url, userAgent = channel.userAgent, referrer = channel.referrer,
        startMs = start, endMs = minOf(end, start + MAX_DURATION), status = RecordingStatus.SCHEDULED,
    )

    private fun add(rec: Recording) {
        _items.update { it + rec }
        save()
    }

    private fun pending(rec: Recording): PendingIntent = PendingIntent.getBroadcast(
        context, rec.id.hashCode(),
        Intent(context, RecordingReceiver::class.java).setAction(RecordingReceiver.ACTION_ALARM).putExtra(RecordingService.EXTRA_ID, rec.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun setAlarm(rec: Recording) {
        if (canScheduleExact()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, rec.startMs, pending(rec))
        else alarms.setWindow(AlarmManager.RTC_WAKEUP, rec.startMs, 60_000L, pending(rec))
    }

    private fun cancelAlarm(rec: Recording) = alarms.cancel(pending(rec))

    private fun load(): List<Recording> = runCatching {
        val arr = JSONArray(store.readText())
        (0 until arr.length()).map { Recording.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    @Synchronized private fun save() {
        runCatching { store.writeText(JSONArray().apply { _items.value.forEach { put(it.toJson()) } }.toString()) }
    }

    companion object {
        const val MAX_DURATION = 6 * 3600_000L
        const val PRE_ROLL = 60_000L
        const val POST_ROLL = 5 * 60_000L
    }
}
