package com.novaiptv.player.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilyAndSortTest {
    private val day = 24 * 3600_000L

    @Test fun watchLogCountsPerDayAndKeeps30Days() {
        val now = 1_800_000_000_000L
        var log = WatchLog().add("Cartoons", 600, now - 40 * day).add("Cartoons", 1200, now).add("News", 300, now)
            .add("Cartoons", 60, now - day)
        assertEquals(1500, log.today(now))
        assertEquals(listOf("Cartoons" to 1260, "News" to 300), log.top(5, 7, now))
        log = WatchLog.fromJson(log.toJson())
        assertEquals(1500, log.today(now))
        assertEquals(0, log.lastDays(7, now).first().second)
        assertEquals(7, log.lastDays(7, now).size)
    }

    @Test fun newEpisodesOfFollowedShows() {
        val followed = mapOf("Show A" to 10, "Show B" to 5, "Show C" to -1)
        val now = mapOf("Show A" to 12, "Show B" to 5, "Show C" to 8)
        assertEquals(mapOf("Show A" to 2), FollowedShows.newEpisodes(followed, now))
        assertEquals(followed, FollowedShows.fromJson(FollowedShows.toJson(followed)))
    }

    @Test fun sortsTitles() {
        fun m(t: String, year: Int?, rating: Double?, added: Long?) =
            MovieTitle(t, t, year, listOf(Channel(t, "u/$t", null, "Films", null, ContentType.MOVIE, rating = rating, added = added)))
        val list = listOf(m("Zorro", 1998, 6.0, null), m("Avatar", 2009, 7.8, 200), m("Élan", null, null, 100))
        assertEquals(listOf("Avatar", "Élan", "Zorro"), Sorting.movies(list, SortOrder.NAME) { it.versions[0].rating }.map { it.title })
        assertEquals(listOf("Avatar", "Zorro", "Élan"), Sorting.movies(list, SortOrder.YEAR) { it.versions[0].rating }.map { it.title })
        assertEquals(listOf("Avatar", "Zorro", "Élan"), Sorting.movies(list, SortOrder.RATING) { it.versions[0].rating }.map { it.title })
        assertEquals(listOf("Avatar", "Élan", "Zorro"), Sorting.movies(list, SortOrder.ADDED) { null }.map { it.title })
        assertEquals(list, Sorting.movies(list, SortOrder.DEFAULT) { null })
    }
}
