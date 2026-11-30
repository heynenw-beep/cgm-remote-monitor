package com.novaiptv.player.data

import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NovaApp::class)
class ProfilesTest {
    private val repo get() = PlaylistRepository(ApplicationProvider.getApplicationContext())
    private fun movie(n: String) = Channel(n, "http://p/movie/u/p/$n.mp4", null, "Films", null, ContentType.MOVIE)

    @Test fun eachProfileHasItsOwnFavoritesHistoryProgressAndHomeSwitch() = runBlocking {
        val r = repo
        // Data saved before profiles existed belongs to the default profile.
        r.toggleFavorite("tf1"); r.addToHistory(HistoryEntry(movie("pa"), time = 1)); r.saveProgress("pa", 120_000, 600_000)
        r.setHomeRecentFirst(true)

        val lea = Profile.new("Léa", 1, null, kids = false)
        r.saveProfiles(r.profiles.first() + lea)
        r.setActiveProfile(lea.id)
        assertEquals(emptySet<String>(), r.favorites.first())
        assertTrue(r.history.first().isEmpty())
        assertEquals(emptyMap<String, WatchProgress>(), r.progress.first())
        assertEquals(false, r.homeRecentFirst.first())
        r.toggleFavorite("m6"); r.saveProgress("pa", 300_000, 600_000)

        r.setActiveProfile(Profile.DEFAULT_ID)
        assertTrue("tf1" in r.favorites.first() && "m6" !in r.favorites.first())
        assertEquals(120_000L, r.progress.first()["pa"]!!.position)      // not overwritten by Léa
        assertEquals(true, r.homeRecentFirst.first())

        r.deleteProfile(lea.id)
        r.saveProfiles(r.profiles.first() + lea)
        r.setActiveProfile(lea.id)
        assertEquals(emptySet<String>(), r.favorites.first())          // deleted with the profile
        r.setActiveProfile(Profile.DEFAULT_ID)
    }

    @Test fun guestStartsEmptyEachTime() = runBlocking {
        val r = repo
        r.setActiveProfile(Profile.GUEST_ID)
        r.toggleFavorite("x")
        assertEquals(setOf("x"), r.favorites.first())
        r.setActiveProfile(Profile.GUEST_ID)
        assertEquals(emptySet<String>(), r.favorites.first())
        r.setActiveProfile(Profile.DEFAULT_ID)
    }

    @Test fun pinIsHashedAndChecked() {
        val p = Profile.new("Alex", 0, null, false).withPin("1234")
        assertTrue(p.hasPin)
        assertFalse(p.pinHash!!.contains("1234"))
        assertTrue(p.checkPin("1234"))
        assertFalse(p.checkPin("0000"))
        assertFalse(p.withPin(null).hasPin)
        assertEquals(p, Profile.fromJson(p.toJson()))
    }

    @Test fun kidsProfilesHideAdultContent() {
        val adult = Profile.new("Alex", 0, null, kids = false)
        val kid = Profile.new("Emma", 3, null, kids = true)
        val kidOnly = kid.copy(kidsOnly = true)
        assertTrue(ContentFilter.allowed(adult, "Hot Night", "XXX Adult"))
        assertFalse(ContentFilter.allowed(kid, "Hot Night", "XXX Adult"))
        assertFalse(ContentFilter.allowed(kid, "Some film +18", "Films"))
        assertTrue(ContentFilter.allowed(kid, "TF1", "FR| Généralistes"))
        assertFalse(ContentFilter.allowed(kidOnly, "TF1", "FR| Généralistes"))
        assertTrue(ContentFilter.allowed(kidOnly, "Gulli", "FR| Jeunesse"))
        assertTrue(ContentFilter.allowed(kidOnly, "Toy Story", "Disney / Pixar"))
    }
}
