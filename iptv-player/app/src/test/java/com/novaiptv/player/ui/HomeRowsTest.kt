package com.novaiptv.player.ui

import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.ContentType
import com.novaiptv.player.data.HistoryEntry
import com.novaiptv.player.data.PlaylistRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NovaApp::class)
class HomeRowsTest {

    private fun live(n: Int) = Channel("Ch $n", "http://p/live/u/p/$n.ts", null, "TV", null, ContentType.LIVE)
    private fun movie(n: String) = Channel(n, "http://p/movie/u/p/${n.hashCode()}.mp4", null, "Films", null, ContentType.MOVIE)

    private fun waitFor(condition: () -> Boolean) {
        repeat(100) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(30)
        }
    }

    @Test fun favoritesFirstThenRecentsOrTheReverseWithoutDuplicates() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<NovaApp>()
        val repo = PlaylistRepository(app)
        val channels = (1..9).map(::live)
        val vm = AppViewModel(app)
        vm.showLibraryForPreview(Library(channels + listOf(movie("Havoc (2025) FR"), movie("Havoc (2025) EN"), movie("Dune (2021)"))))

        // Favorites: 2 and 7. Watched (newest first): 5, 7, 3.
        repo.toggleFavorite(channels[1].key); repo.toggleFavorite(channels[6].key)
        listOf(3, 7, 5).forEachIndexed { i, n -> repo.addToHistory(HistoryEntry(live(n), time = i.toLong())) }
        repo.addToHistory(HistoryEntry(movie("Dune (2021)"), time = 10))
        waitFor { vm.favorites.value.size == 2 && vm.history.value.size == 4 }

        val favFirst = vm.homeTv(recentFirst = false)
        assertEquals(listOf("Ch 2", "Ch 7", "Ch 5", "Ch 3", "Ch 1"), favFirst.items.map { it.name })   // + 1 suggestion
        assertEquals(2, favFirst.favorites)
        val recentFirst = vm.homeTv(recentFirst = true)
        assertEquals(listOf("Ch 5", "Ch 7", "Ch 3", "Ch 2", "Ch 1"), recentFirst.items.map { it.name })

        // Movies: duplicates merged, the watched film comes first.
        val films = vm.homeMovies(recentFirst = true)
        assertEquals(listOf("Dune", "Havoc"), films.items.map { it.title })
    }
}
