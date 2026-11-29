package com.novaiptv.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class M3uParserTest {

    private val sample = """
        #EXTM3U url-tvg="http://guide.example/epg.xml.gz,http://guide2.example/e.xml"
        #EXTINF:-1 tvg-id="NatGeoWild.us" tvg-name="Nat Geo Wild HD" tvg-logo="http://logo/ngw.png" group-title="United States",Nat Geo Wild HD
        http://provider.example/live/user/pass/1001.ts
        #EXTINF:-1 tvg-logo="" group-title="Movies | Action, Thriller",The Amateur (2025) 4K
        http://provider.example/movie/user/pass/55.mkv
        #EXTINF:-1 group-title="Series FR",Chrono Fall S02 E04 - The Fracture
        http://provider.example/series/user/pass/77.mp4
        #EXTINF:-1 tvg-name="Radio, Jazz",Jazz FM
        #EXTVLCOPT:http-user-agent=MyBox/1.0
        #EXTVLCOPT:http-referrer=http://ref.example/
        http://radio.example/stream.mp3
        #EXTGRP:News
        #EXTINF:-1,BBC One
        https://cdn.example/bbc/index.m3u8
        http://bare.example/no-info.m3u8
    """.trimIndent()

    @Test fun parsesEntriesAndAttributes() {
        val list = M3uParser.parse(sample)
        assertEquals(6, list.size)
        val ngw = list[0]
        assertEquals("Nat Geo Wild HD", ngw.name)
        assertEquals("NatGeoWild.us", ngw.tvgId)
        assertEquals("http://logo/ngw.png", ngw.logo)
        assertEquals("United States", ngw.group)
        assertEquals(ContentType.LIVE, ngw.type)
        assertEquals("HD", ngw.quality)
    }

    @Test fun classifiesContent() {
        val types = M3uParser.parse(sample).map { it.type }
        assertEquals(
            listOf(ContentType.LIVE, ContentType.MOVIE, ContentType.SERIES, ContentType.RADIO, ContentType.LIVE, ContentType.LIVE),
            types,
        )
    }

    @Test fun keepsCommasInsideQuotedAttributes() {
        val movie = M3uParser.parse(sample)[1]
        assertEquals("The Amateur (2025) 4K", movie.name)
        assertEquals("Movies | Action, Thriller", movie.group)
        assertNull(movie.logo)
        assertEquals("4K", movie.quality)
    }

    @Test fun readsVlcOptionsAndExtGrp() {
        val list = M3uParser.parse(sample)
        assertEquals("MyBox/1.0", list[3].userAgent)
        assertEquals("http://ref.example/", list[3].referrer)
        assertEquals("News", list[4].group)
        assertEquals("no-info.m3u8", list[5].name)
    }

    @Test fun readsHeaderEpgUrls() {
        assertEquals(
            listOf("http://guide.example/epg.xml.gz", "http://guide2.example/e.xml"),
            M3uParser.headerEpgUrls(sample),
        )
    }

    @Test fun handlesBomAndWindowsLineEndings() {
        val list = M3uParser.parse("﻿#EXTM3U\r\n#EXTINF:-1 group-title=\"A\",One\r\nhttp://x/1.ts\r\n")
        assertEquals(1, list.size)
        assertEquals("One", list[0].name)
    }
}
