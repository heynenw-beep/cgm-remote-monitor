package com.novaiptv.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class CatchupTest {
    private fun live(url: String, type: String? = "xc", days: Int = 7, source: String? = null, tz: String? = "Europe/Paris") =
        Channel("Sport 1", url, null, "FR| Sport", "sport1.fr", ContentType.LIVE,
            catchupDays = days, catchupType = type, catchupSource = source, timezone = tz)

    // 2026-11-30 18:00:00 UTC
    private val start = 1_796_061_600_000L

    @Test fun xtreamTimeshiftUsesProviderTimeZone() {
        val url = Catchup.url(live("http://p.example:8080/live/alice/s3cret/101.ts"), start, 90)
        assertEquals("http://p.example:8080/timeshift/alice/s3cret/90/2026-11-30:19-00/101.ts", url)   // Paris = UTC+1
    }

    @Test fun m3uTemplatesAreFilled() {
        val fullUrl = live("http://cdn.example/ch/index.m3u8", "default", source = "http://cdn.example/ch/archive-{utc}-{duration}.m3u8?y={Y}{m}{d}")
        assertEquals("http://cdn.example/ch/archive-1796061600-3600.m3u8?y=20261130", Catchup.url(fullUrl, start, 60, nowMs = start + 7_200_000))
        val append = live("http://cdn.example/ch/index.m3u8", "append", source = "?utc=\${start}&lutc=\${now}")
        assertEquals("http://cdn.example/ch/index.m3u8?utc=1796061600&lutc=1796068800", Catchup.url(append, start, 60, nowMs = start + 7_200_000))
        val shift = live("http://cdn.example/ch/index.m3u8?token=x", "shift")
        assertEquals("http://cdn.example/ch/index.m3u8?token=x&utc=1796061600&lutc=1796068800", Catchup.url(shift, start, 60, nowMs = start + 7_200_000))
    }

    @Test fun noReplayWithoutCatchup() {
        assertNull(Catchup.url(live("http://p/live/u/p/1.ts", days = 0), start, 30))
        assertNull(Catchup.url(live("http://cdn.example/x.m3u8", type = "unknown-type"), start, 30))
    }

    @Test fun parsesCatchupAttributes() {
        val c = M3uParser.parse("""
            #EXTM3U
            #EXTINF:-1 tvg-id="a" catchup="default" catchup-days="5" catchup-source="http://x/{utc}.ts",A
            http://x/a.m3u8
            #EXTINF:-1 tvg-id="b" catchup="shift",B
            http://x/b.m3u8
            #EXTINF:-1 tvg-id="c",C
            http://x/c.m3u8
        """.trimIndent())
        assertEquals(listOf(5, 3, 0), c.map { it.catchupDays })
        assertEquals("http://x/{utc}.ts", c[0].catchupSource)
        assertTrue(c[0].hasReplay)
        assertEquals(false, c[2].hasReplay)
    }

    @Test fun replayItemIsMarked() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val item = Catchup.replayItem(live("http://p/live/u/p/1.ts", tz = null), start, start + 3_600_000, "Match")!!
        assertEquals("Match", item.replayOf)
        assertEquals(false, item.hasReplay)
        assertTrue(item.url.contains("/timeshift/u/p/60/2026-11-30:18-00/1.ts"))
    }
}
