package com.novaiptv.player.data

import com.novaiptv.player.playback.PlayerExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureTiersTest {
    @Test fun defaultsAreRecommendedOnAndOptionalOff() {
        val off = Feature.disabled(emptySet(), emptySet())
        assertEquals(Feature.OPTIONAL.toSet(), off)
        assertTrue(Feature.RECOMMENDED.none { it in off })
        assertTrue(Feature.TRACKS.onByDefault && Feature.REMINDERS.onByDefault && Feature.AUTO_NEXT.onByDefault)
        assertFalse(Feature.RECORDINGS.onByDefault || Feature.SLEEP_TIMER.onByDefault || Feature.PIP.onByDefault)
    }

    @Test fun userChoicesOverrideTheDefaults() {
        val off = Feature.disabled(setOf("EPG", "SLEEP_TIMER"), setOf("RECORDINGS", "UNKNOWN"))
        assertTrue(Feature.EPG in off)
        assertFalse(Feature.RECORDINGS in off)
        // An optional feature is only on when it is in the switched-on set, whatever the other set says.
        assertTrue(Feature.SLEEP_TIMER in off)
    }

    @Test fun codecNamesAndStreamInfo() {
        assertEquals("H.264", PlayerExtras.codecName("video/avc"))
        assertEquals("HEVC", PlayerExtras.codecName("video/hevc"))
        assertEquals("E-AC3", PlayerExtras.codecName("audio/eac3"))
        assertEquals("AC3", PlayerExtras.codecName("audio/ac3"))
        assertEquals("AAC", PlayerExtras.codecName("audio/mp4a-latm"))
        val video = androidx.media3.common.Format.Builder().setSampleMimeType("video/avc").setWidth(1920).setHeight(1080)
            .setFrameRate(25f).setAverageBitrate(5_200_000).build()
        val audio = androidx.media3.common.Format.Builder().setSampleMimeType("audio/ac3").setChannelCount(6).build()
        assertEquals("1920×1080 · 25 fps · H.264 · 5.2 Mb/s — AC3 · 5.1", PlayerExtras.streamInfo(video, audio))
    }
}
