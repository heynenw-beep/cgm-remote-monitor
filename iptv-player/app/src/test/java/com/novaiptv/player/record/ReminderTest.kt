package com.novaiptv.player.record

import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import com.novaiptv.player.remind.Reminder
import com.novaiptv.player.remind.Reminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NovaApp::class)
class ReminderTest {
    @Test fun toggleSchedulesAnAlarmAndFiringNotifies() {
        val app = ApplicationProvider.getApplicationContext<NovaApp>()
        val reminders = Reminders(app)
        val start = System.currentTimeMillis() + 3_600_000
        val r = Reminder("live|Sport 1", "Sport 1", "Champions Night", start)
        assertTrue(reminders.toggle(r))
        assertTrue(reminders.isSet(r.channelKey, start))
        val alarms = shadowOf(app.getSystemService(android.app.AlarmManager::class.java))
        assertEquals(start - Reminders.NOTICE_MS, alarms.nextScheduledAlarm!!.triggerAtTime)

        // Survives a restart of the app (stored on the device).
        assertTrue(Reminders(app).isSet(r.channelKey, start))

        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        reminders.fire(r.id)
        assertFalse(reminders.isSet(r.channelKey, start))
        val nm = shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        assertEquals("Champions Night", nm.allNotifications.last().extras.getString("android.title"))
    }

    @Test fun pastRemindersAreDroppedAfterReboot() {
        val app = ApplicationProvider.getApplicationContext<NovaApp>()
        val reminders = Reminders(app)
        val future = Reminder("a", "A", "Later", System.currentTimeMillis() + 600_000)
        reminders.add(future)
        assertFalse(reminders.toggle(future))   // second toggle removes it
        reminders.add(Reminder("b", "B", "Past", System.currentTimeMillis() - 60_000))   // ignored
        reminders.add(future)
        reminders.restore()
        assertEquals(listOf(future), reminders.items.value)
    }
}
