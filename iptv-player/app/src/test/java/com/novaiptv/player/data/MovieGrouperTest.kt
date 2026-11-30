package com.novaiptv.player.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MovieGrouperTest {
    private fun m(name: String, group: String = "Movies") =
        Channel(name, "http://p/movie/u/p/${name.hashCode()}.mkv", null, group, null, ContentType.MOVIE)

    @Test fun groupsDuplicatesWithDifferentLanguageAndQuality() {
        val titles = MovieGrouper.group(listOf(
            m("FR - Havoc (2025) 4K"), m("EN| Havoc 2025 FHD"), m("Havoc (2025) MULTI x265"),
            m("[VOSTFR] Havoc (2025)"), m("Nobody 2 (2025)"),
        ))
        assertEquals(listOf("Havoc", "Nobody 2"), titles.map { it.title })
        assertEquals(4, titles[0].versions.size)
        assertEquals(2025, titles[0].year)
    }

    @Test fun keepsRemakesApartByYear() {
        val titles = MovieGrouper.group(listOf(m("Dune (1984)"), m("Dune (2021) 4K HEVC"), m("FR: Dune (2021) VF"), m("Dune")))
        assertEquals(3, titles.size)
        assertEquals(listOf(1984, 2021, null), titles.map { it.year })
        assertEquals(2, titles[1].versions.size)
    }

    @Test fun shortTitlesSurviveTagStripping() {
        assertEquals("It", MovieGrouper.parse("FR - It (2017)").title)
        assertEquals("It", MovieGrouper.parse("It 2017 4K").title)
        assertEquals("Les Misérables", MovieGrouper.parse("Les Misérables (2019) FHD").title)
    }

    @Test fun labelsVersions() {
        assertEquals("FR · 4K", Versions.label(m("FR - Havoc (2025) 4K")))
        assertEquals("MULTI · HEVC", Versions.label(m("Havoc (2025) MULTI x265")))
        assertEquals("VOSTFR · FHD · HDR", Versions.label(m("[VOSTFR] Havoc 1080p HDR")))
        assertEquals("EN · HD", Versions.label(m("Havoc HD", "EN| Action")))
    }

    @Test fun picksPreferredLanguageThenBestQualityThenNonHevc() {
        val t = MovieGrouper.group(listOf(
            m("EN - Havoc (2025) 4K"), m("FR - Havoc (2025) HD"), m("FR - Havoc (2025) FHD x265"), m("FR - Havoc (2025) FHD"),
        )).single()
        assertEquals("FR - Havoc (2025) FHD", t.best(listOf("FR")).name)
        assertEquals("EN - Havoc (2025) 4K", t.best(listOf("EN", "FR")).name)
        assertEquals("EN - Havoc (2025) 4K", t.best(emptyList()).name)
    }
}
