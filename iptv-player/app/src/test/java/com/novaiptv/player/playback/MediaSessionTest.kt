package com.novaiptv.player.playback

import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.ContentType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NovaApp::class)
class MediaSessionTest {
    private val radio = Channel("Jazz FM", "http://127.0.0.1:9/jazz.mp3", null, "Radio", null, ContentType.RADIO)
    private val tv = Channel("News", "http://127.0.0.1:9/live/u/p/1.ts", null, "News", null, ContentType.LIVE)

    @Test fun sessionFollowsThePlayerAndRadioKeepsPlayingInBackground() {
        val pm = PlaybackManager(ApplicationProvider.getApplicationContext())
        pm.play(radio)
        assertSame(pm.exoPlayer, pm.session.player)
        pm.setBufferSeconds(20)                       // player rebuilt
        assertSame(pm.exoPlayer, pm.session.player)
        pm.onBackground()
        assertTrue("radio keeps playing", pm.exoPlayer.playWhenReady)
        pm.play(tv)
        pm.onBackground()
        assertFalse("video pauses", pm.exoPlayer.playWhenReady)
        pm.release()
    }
}
