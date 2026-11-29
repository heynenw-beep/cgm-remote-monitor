package com.novaiptv.player.playback

import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import com.novaiptv.player.data.PlaylistRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NovaApp::class)
class BufferSettingTest {

    @Test fun changingBufferRebuildsThePlayerAndClamps() {
        val pm = PlaybackManager(ApplicationProvider.getApplicationContext())
        assertEquals(PlaybackManager.DEFAULT_BUFFER_SECONDS, pm.bufferSeconds)
        val before = pm.exoPlayer
        pm.setBufferSeconds(30)
        assertEquals(30, pm.bufferSeconds)
        assertEquals(30_000L, pm.bufferTargetMs)
        assertNotSame(before, pm.exoPlayer)
        assertSame(pm.exoPlayer, pm.player.value)   // the UI switches to the new player
        pm.setBufferSeconds(99)
        assertEquals(60, pm.bufferSeconds)
        pm.setBufferSeconds(0)
        assertEquals(0, pm.bufferSeconds)
        assertEquals(15_000L, pm.bufferTargetMs)     // still keeps 15 s ahead once playing
        val same = pm.exoPlayer
        pm.setBufferSeconds(0)
        assertSame(same, pm.exoPlayer)               // no rebuild when unchanged
        pm.release()
    }

    @Test fun bufferIsSaved() = runBlocking {
        val repo = PlaylistRepository(ApplicationProvider.getApplicationContext())
        repo.setBufferSeconds(45)
        assertEquals(45, repo.bufferSeconds.first())
        repo.setBufferSeconds(120)
        assertEquals(60, repo.bufferSeconds.first())
    }
}
