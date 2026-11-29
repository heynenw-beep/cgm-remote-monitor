package com.novaiptv.player.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SeriesAndTitlesTest {

    private fun ep(name: String) = Channel(name, "http://x/${name.hashCode()}.mp4", null, "Series", null, ContentType.SERIES)

    @Test fun groupsEpisodesIntoShowsAndSeasons() {
        val shows = SeriesGrouper.group(
            listOf(
                ep("Chrono Fall S02 E05 Paradox"), ep("Chrono Fall S01E01 - Pilot"),
                ep("Chrono Fall S02 E04 - The Fracture"), ep("Other Show 1x03"), ep("A Documentary"),
            ),
        )
        assertEquals(listOf("Chrono Fall", "Other Show", "A Documentary"), shows.map { it.name })
        val chrono = shows[0]
        assertEquals(listOf(1, 2), chrono.seasons)
        assertEquals(listOf(1, 4, 5), chrono.episodes.map { it.number })
        assertEquals("The Fracture", chrono.episodesOf(2).first().title)
        assertEquals(3, shows[1].episodes.single().number)
    }

    @Test fun cleansMovieTitles() {
        assertEquals("The Amateur", Titles.clean("The Amateur (2025) 4K"))
        assertEquals(2025, Titles.year("The Amateur (2025) 4K"))
        assertEquals("Gladiator II", Titles.clean("EN: Gladiator II [2024] FHD"))
        assertEquals(null, Titles.year("Blade Runner"))
    }

    @Test fun normalizesNamesLikeTheIndexBuilder() {
        // Expected values produced by tools/build_logo_index.py normalize().
        val cases = mapOf(
            "NAT GEO WILD HD" to "natgeowild",
            "US: CNN (720p)" to "cnn",
            "FR | TF1 FHD" to "tf1",
            "Télé-Québec" to "telequebec",
            "BBC One [Backup]" to "bbcone",
            "ESPN 4K" to "espn",
            "Canal+ Sport" to "canalsport",
        )
        cases.forEach { (input, expected) -> assertEquals(input, expected, LogoDirectory.normalize(input)) }
    }
}
