package com.novaiptv.player.data

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = NovaApp::class)
class AvatarLibraryTest {
    @Test fun every93AvatarsLoadAsTransparentCircles() {
        val res = ApplicationProvider.getApplicationContext<NovaApp>().resources
        val ids = AvatarLibrary.categories.flatMap { it.ids }
        assertEquals(93, ids.size)
        assertEquals(11, AvatarLibrary.categories.size)
        ids.forEach { id ->
            val drawable = AvatarLibrary.drawable(AvatarLibrary.icon(id))
            assertNotNull(id, drawable)
            val bmp = BitmapFactory.decodeResource(res, drawable!!)
            assertEquals(id, 256, bmp.width)
            assertEquals(0, android.graphics.Color.alpha(bmp.getPixel(2, 2)))            // transparent corner
            assertTrue(id, android.graphics.Color.alpha(bmp.getPixel(128, 128)) > 250)    // opaque centre
        }
        // Default profiles use library avatars.
        (Profile.DEFAULTS + Profile.GUEST).forEach { assertNotNull(it.name, AvatarLibrary.drawable(it.icon)) }
    }
}

class AvatarRandomTest {
    @org.junit.Test fun randomNeverRepeatsTheCurrentAvatarAndCoversTheLibrary() {
        val rnd = kotlin.random.Random(42)
        var current: String? = "img:av1_1a"
        val seen = HashSet<String>()
        repeat(2000) {
            val next = AvatarLibrary.random(current, rnd)
            org.junit.Assert.assertNotEquals(current, next)
            org.junit.Assert.assertTrue(AvatarLibrary.categoryOf(next) >= 0)
            seen += next; current = next
        }
        org.junit.Assert.assertEquals(93, seen.size)   // every avatar can come up
    }
}
