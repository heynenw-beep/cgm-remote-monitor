package com.novaiptv.player.record

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.ContentType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NovaApp::class)
class RecordingTest {
    private val server = MockWebServer()
    private val app get() = ApplicationProvider.getApplicationContext<NovaApp>()
    private val tsPacket = ByteArray(188 * 100) { if (it % 188 == 0) 0x47 else 1 }

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.requestUrl!!.encodedPath) {
                // An endless-looking live TS stream, delivered slowly.
                "/live/u/p/1.ts" -> MockResponse().setBody(Buffer().write(ByteArray(188 * 2000) { if (it % 188 == 0) 0x47 else 2 }))
                    .throttleBody(64 * 1024, 200, TimeUnit.MILLISECONDS)
                "/hls/master.m3u8" -> MockResponse().setBody("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=800000\nlow.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=3000000\nhigh.m3u8\n")
                "/hls/high.m3u8" -> MockResponse().setBody("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXTINF:2,\nseg1.ts\n#EXTINF:2,\nseg2.ts\n#EXT-X-ENDLIST\n")
                "/hls/seg1.ts", "/hls/seg2.ts" -> MockResponse().setBody(Buffer().write(tsPacket))
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
    }

    @After fun stop() = server.shutdown()

    private fun channel(path: String) = Channel("Sport 1", server.url(path).toString(), null, "Sport", null, ContentType.LIVE)

    /** Runs the service for the recording the manager asked to start, and waits for it to finish. */
    private fun runService(id: String, timeoutMs: Long = 10_000): Recording {
        val intent = shadowOf(app).nextStartedService ?: Intent(app, RecordingService::class.java)
            .setAction(RecordingService.ACTION_START).putExtra(RecordingService.EXTRA_ID, id)
        Robolectric.buildService(RecordingService::class.java, intent).create().startCommand(0, 1)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val r = app.recordings.get(id)!!
            if (r.status == RecordingStatus.DONE || r.status == RecordingStatus.FAILED) return r
            Thread.sleep(100)
        }
        return app.recordings.get(id)!!
    }

    @Test fun recordsALiveTsStreamUntilTheEndTime() {
        val rec = app.recordings.recordNow(channel("/live/u/p/1.ts"), "Match", System.currentTimeMillis() + 1_500)
        val done = runService(rec.id)
        assertEquals(RecordingStatus.DONE, done.status)
        val file = done.file!!
        assertTrue(file.exists() && file.length() > 0)
        assertEquals(0x47, file.readBytes()[0].toInt())          // valid MPEG-TS sync byte
        assertNotNull(done.asChannel())
        app.recordings.delete(rec.id)
        assertFalse(file.exists())
    }

    @Test fun recordsHlsByFollowingTheBestVariant() {
        val rec = app.recordings.recordNow(channel("/hls/master.m3u8"), "Show", System.currentTimeMillis() + 5_000)
        val done = runService(rec.id)
        assertEquals(RecordingStatus.DONE, done.status)
        assertEquals((tsPacket.size * 2).toLong(), done.file!!.length())   // both segments, once each
        assertTrue(server.requestCount >= 4)
        app.recordings.delete(rec.id)
    }

    @Test fun schedulesWithAnAlarmAndCanBeCancelled() {
        val start = System.currentTimeMillis() + 3_600_000
        val rec = app.recordings.schedule(channel("/live/u/p/1.ts"), "Late show", start, start + 1_800_000)
        assertEquals(RecordingStatus.SCHEDULED, rec.status)
        assertEquals(start - RecordingManager.PRE_ROLL, rec.startMs)
        assertEquals(start + 1_800_000 + RecordingManager.POST_ROLL, rec.endMs)
        val alarms = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        assertNotNull(alarms.nextScheduledAlarm)
        app.recordings.stop(rec.id)
        assertEquals(RecordingStatus.CANCELLED, app.recordings.get(rec.id)!!.status)
        app.recordings.delete(rec.id)
    }

    @Test fun recordingsSurviveARestartOfTheManager() {
        val start = System.currentTimeMillis() + 3_600_000
        val rec = app.recordings.schedule(channel("/live/u/p/1.ts"), "Saved", start, start + 60_000)
        val reloaded = RecordingManager(app).get(rec.id)!!
        assertEquals("Saved", reloaded.title)
        assertEquals(RecordingStatus.SCHEDULED, reloaded.status)
        app.recordings.delete(rec.id)
    }
}
