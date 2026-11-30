package com.novaiptv.player.remind

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.novaiptv.player.MainActivity
import com.novaiptv.player.R
import com.novaiptv.player.i18n.tr

/** "New episode" notification of a followed series; tapping it opens the series. */
object SeriesAlerts {
    const val CHANNEL = "series"
    const val ACTION_OPEN = "com.novaiptv.player.OPEN_SERIES"
    const val EXTRA_SHOW = "show"

    fun notify(context: Context, show: String, count: Int) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Follow series"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context, show.hashCode(),
            Intent(context, MainActivity::class.java).setAction(ACTION_OPEN).putExtra(EXTRA_SHOW, show)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            ("series:$show").hashCode(),
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_logo)
                .setContentTitle(show)
                .setContentText(if (count == 1) tr("A new episode is available") else tr("{0} new episodes are available", count))
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}
