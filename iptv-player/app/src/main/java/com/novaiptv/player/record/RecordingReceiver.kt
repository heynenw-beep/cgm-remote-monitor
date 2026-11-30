package com.novaiptv.player.record

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.novaiptv.player.NovaApp

/** Starts scheduled recordings (alarm) and restores them after a reboot. */
class RecordingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = (context.applicationContext as NovaApp).recordings
        when (intent.action) {
            ACTION_ALARM -> intent.getStringExtra(RecordingService.EXTRA_ID)?.let(manager::startService)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> manager.restoreAfterBoot()
        }
    }

    companion object {
        const val ACTION_ALARM = "com.novaiptv.player.RECORD_ALARM"
    }
}
