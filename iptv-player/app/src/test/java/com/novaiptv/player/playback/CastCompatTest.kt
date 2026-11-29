package com.novaiptv.player.playback

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CastCompatTest {
    private val auto = CastSettings()

    private fun blocking(t: MediaTracks?, model: String = "Chromecast", s: CastSettings = auto) =
        CastCompat.issues(t, model, true, s).any { it.blocking }

    @Test fun hevcBlocksOnBasicChromecastOnly() {
        val hevc = MediaTracks(MimeTypes.VIDEO_H265)
        assertTrue(blocking(hevc, "Chromecast"))
        assertFalse(blocking(hevc, "Chromecast Ultra"))
        assertFalse(blocking(hevc, "BRAVIA 4K"))                       // TV with Chromecast built in
        assertFalse(blocking(hevc, "Chromecast", auto.copy(hevc = HevcSupport.YES)))
        assertTrue(blocking(hevc, "Chromecast Ultra", auto.copy(hevc = HevcSupport.NO)))
    }

    @Test fun h264IsFineButTenBitAndOldCodecsAreNot() {
        assertFalse(blocking(MediaTracks(MimeTypes.VIDEO_H264, height = 1080)))
        assertTrue(blocking(MediaTracks(MimeTypes.VIDEO_H264, tenBit = true)))
        assertTrue(blocking(MediaTracks(MimeTypes.VIDEO_H264, height = 2160)))
        assertTrue(blocking(MediaTracks(MimeTypes.VIDEO_MP4V)))
        assertTrue(blocking(MediaTracks(MimeTypes.VIDEO_MPEG2)))
        assertFalse(blocking(MediaTracks(MimeTypes.VIDEO_VP9)))
        assertFalse(blocking(null))                                     // unknown format: don't block
    }

    @Test fun audioCodecsWarnWithoutBlocking() {
        val issues = CastCompat.issues(MediaTracks(MimeTypes.VIDEO_H264, audioMimes = listOf(MimeTypes.AUDIO_DTS)), "Chromecast", true, auto)
        assertEquals(1, issues.size)
        assertFalse(issues[0].blocking)
    }

    @Test fun audioOnlyDeviceIsReported() {
        assertTrue(CastCompat.issues(null, "Google Nest Mini", false, auto).any { it.blocking })
    }

    @Test fun detectsCodecFromReleaseName() {
        assertEquals(MimeTypes.VIDEO_H265, CastCompat.fromName("Havoc 2025 1080p WEB x265 10bit")?.videoMime)
        assertTrue(CastCompat.fromName("Havoc 2025 1080p WEB x265 10bit")!!.tenBit)
        assertEquals(MimeTypes.VIDEO_MP4V, CastCompat.fromName("Old Movie DVDRip XviD")?.videoMime)
        assertEquals(null, CastCompat.fromName("The Amateur (2025) 4K"))
    }

    @Test fun castUrlRewritesToHlsWhenAsked() {
        val live = "http://p:8080/live/u/p/101.ts"
        assertEquals("http://p:8080/live/u/p/101.m3u8" to MimeTypes.APPLICATION_M3U8, PlaybackManager.castUrl(live, auto))
        assertEquals(live to MimeTypes.VIDEO_MP2T, PlaybackManager.castUrl(live, auto.copy(liveAsHls = false)))
        val movie = "http://p:8080/movie/u/p/201.mkv"
        assertEquals(movie to MimeTypes.VIDEO_MATROSKA, PlaybackManager.castUrl(movie, auto))
        assertEquals("http://p:8080/movie/u/p/201.m3u8", PlaybackManager.castUrl(movie, auto, forceHls = true).first)
        assertEquals("http://p:8080/movie/u/p/201.m3u8", PlaybackManager.castUrl(movie, auto.copy(vodAsHls = true)).first)
    }
}
