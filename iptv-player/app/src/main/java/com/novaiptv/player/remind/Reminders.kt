package com.novaiptv.player.remind

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.novaiptv.player.MainActivity
import com.novaiptv.player.R
import com.novaiptv.player.i18n.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A programme the user wants to be told about when it starts. */
data class Reminder(val channelKey: String, val channelName: String, val title: String, val start: Long) {
    val id: String get() = "$channelKey|$start"

    fun toJson(): JSONObject = JSONObject().put("channelKey", channelKey).put("channelName", channelName)
        .put("title", title).put("start", start)

    companion object {
        fun fromJson(o: JSONObject) = Reminder(o.getString("channelKey"), o.optString("channelName"), o.optString("title"), o.getLong("start"))
    }
}

/**
 * Programme reminders: stored on the device, one alarm per reminder (inexact, no special permission),
 * notification [NOTICE_MS] before the start; tapping it opens the channel. Restored after a reboot.
 */
class Reminders(private val context: Context) {
    private val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<Reminder>> = _items.asStateFlow()

    fun isSet(channelKey: String, start: Long) = _items.value.any { it.channelKey == channelKey && it.start == start }

    fun toggle(reminder: Reminder): Boolean {
        val exists = isSet(reminder.channelKey, reminder.start)
        if (exists) remove(reminder.id) else add(reminder)
        return !exists
    }

    fun add(reminder: Reminder) {
        if (reminder.start <= System.currentTimeMillis()) return
        save(_items.value.filterNot { it.id == reminder.id } + reminder)
        schedule(reminder)
    }

    fun remove(id: String) {
        _items.value.firstOrNull { it.id == id }?.let { cancel(it) }
        save(_items.value.filterNot { it.id == id })
    }

    /** After a reboot alarms are gone: schedule the future ones again and forget the past ones. */
    fun restore() {
        _items.value = load()
        val now = System.currentTimeMillis()
        val future = _items.value.filter { it.start > now }
        save(future)
        future.forEach(::schedule)
    }

    private fun load(): List<Reminder> = runCatching {
        val a = JSONArray(prefs.getString("items", "[]"))
        (0 until a.length()).map { Reminder.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun save(list: List<Reminder>) {
        val sorted = list.sortedBy { it.start }
        prefs.edit().putString("items", JSONArray().apply { sorted.forEach { put(it.toJson()) } }.toString()).apply()
        _items.value = sorted
    }

    private fun pending(reminder: Reminder): PendingIntent = PendingIntent.getBroadcast(
        context, reminder.id.hashCode(),
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND).putExtra(EXTRA_ID, reminder.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun schedule(reminder: Reminder) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val at = (reminder.start - NOTICE_MS).coerceAtLeast(System.currentTimeMillis() + 1_000)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(reminder))
    }

    private fun cancel(reminder: Reminder) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(reminder))
    }

    /** Shows the notification of [id] and forgets the reminder. */
    fun fire(id: String) {
        val reminder = _items.value.firstOrNull { it.id == id } ?: return
        save(_items.value.filterNot { it.id == id })
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Programme reminders"), NotificationManager.IMPORTANCE_HIGH))
        }
        val open = PendingIntent.getActivity(
            context, id.hashCode(),
            Intent(context, MainActivity::class.java).setAction(ACTION_OPEN).putExtra(EXTRA_CHANNEL, reminder.channelKey)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_logo)
            .setContentTitle(reminder.title)
            .setContentText(tr("Starts soon on {0}", reminder.channelName))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(id.hashCode(), notification)
    }

    companion object {
        const val NOTICE_MS = 60_000L
        const val CHANNEL = "reminders"
        const val ACTION_REMIND = "com.novaiptv.player.REMIND"
        const val ACTION_OPEN = "com.novaiptv.player.OPEN_CHANNEL"
        const val EXTRA_ID = "reminder_id"
        const val EXTRA_CHANNEL = "channel_key"
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminders = (context.applicationContext as com.novaiptv.player.NovaApp).reminders
        when (intent.action) {
            Reminders.ACTION_REMIND -> intent.getStringExtra(Reminders.EXTRA_ID)?.let(reminders::fire)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> reminders.restore()
        }
    }
}
