package com.novaiptv.player.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderMergeTest {
    private fun live(name: String, url: String, id: String? = null) = Channel(name, url, null, "TV", id, ContentType.LIVE)

    @Test fun sameChannelFromTwoProvidersIsShownOnceWithABackup() {
        val a = listOf(live("FR| TF1 HD", "http://a/1"), live("FR| TF1 FHD", "http://a/2"), live("Arte", "http://a/3", "arte.fr"))
        val b = listOf(live("TF1", "http://b/1"), live("ARTE 4K", "http://b/3", "ARTE.fr"), live("Only B", "http://b/9"))
        val merged = ProviderMerge.merge(listOf(a, b))
        // Both qualities of provider A stay; provider B's TF1 and Arte become backups.
        assertEquals(listOf("FR| TF1 HD", "FR| TF1 FHD", "Arte", "Only B"), merged.map { it.name })
        assertEquals(listOf("http://b/1"), merged[0].alternatives.map { it.url })
        assertEquals(listOf("http://b/3"), merged[2].alternatives.map { it.url })
        assertEquals(ProviderMerge.identity(live("[FR] Tf1 HEVC", "x")), ProviderMerge.identity(live("TF1", "y")))
    }

    @Test fun onePlaylistIsLeftAsIs() {
        val a = listOf(live("TF1 HD", "http://a/1"), live("TF1 SD", "http://a/2"))
        assertEquals(a, ProviderMerge.merge(listOf(a)))
    }
}
