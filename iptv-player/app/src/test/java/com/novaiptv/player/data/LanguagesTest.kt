package com.novaiptv.player.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LanguagesTest {

    private fun lang(group: String, name: String = "Channel") = Languages.detect(group, name)

    @Test fun detectsProviderCategoryPrefixes() {
        assertEquals("FR", lang("FR| SPORTS"))
        assertEquals("FR", lang("|FR| CINEMA"))
        assertEquals("IT", lang("[IT] Rai"))
        assertEquals("ES", lang("ES ▎ DEPORTES"))
        assertEquals("EN", lang("UK: Entertainment"))
        assertEquals("EN", lang("USA - NEWS"))
        assertEquals("DE", lang("DE - Filme"))
        assertEquals("PT", lang("BR | Novelas"))
        assertEquals("FR", lang("FR SPORT"))
    }

    @Test fun detectsFullWordsAnywhere() {
        assertEquals("FR", lang("Films VOSTFR"))
        assertEquals("IT", lang("Canali ITALIA"))
        assertEquals("ES", lang("Cine LATINO"))
        assertEquals("FR", lang("Séries", "Chrono Fall (VF)"))
    }

    @Test fun usesNamePrefixWhenGroupHasNoLanguage() {
        assertEquals("FR", lang("Sports", "FR: Canal Sport HD"))
        assertEquals("EN", lang("News", "UK | BBC News"))
    }

    @Test fun avoidsFalsePositives() {
        assertEquals(Languages.OTHER, lang("Action", "IT Crowd"))      // no separator after IT in a title
        assertEquals(Languages.OTHER, lang("Documentaries", "Deep Sea"))
        assertEquals(Languages.OTHER, lang("Kids", "Toons"))
        assertEquals(Languages.OTHER, lang("TV Shows", "The Office"))
    }

    @Test fun ordersAvailableLanguages() {
        assertEquals(listOf("FR", "EN", "IT", Languages.OTHER), Languages.available(listOf("IT", Languages.OTHER, "EN", "FR", "FR")))
    }
}
