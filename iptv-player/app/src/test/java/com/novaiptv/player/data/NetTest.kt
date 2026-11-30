package com.novaiptv.player.data

import okhttp3.Dns
import org.junit.After
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NetTest {
    @After fun reset() = Net.configure(DnsChoice.SYSTEM)

    @Test fun systemChoiceUsesTheNetworkDns() {
        assertSame(Dns.SYSTEM, Net.dnsFor(DnsChoice.SYSTEM))
        assertSame(Dns.SYSTEM, Net.dnsFor(DnsChoice.CUSTOM, "not a url"))
    }

    @Test fun changingDnsSwapsTheSharedClient() {
        val before = Net.client
        Net.configure(DnsChoice.CLOUDFLARE)
        assertNotSame(before, Net.client)
        val after = Net.client
        Net.configure(DnsChoice.CLOUDFLARE)
        assertSame(after, Net.client)      // unchanged choice: no rebuild
    }

    @Test fun unreachableDnsFallsBackToNetworkDns() {
        // A DNS-over-HTTPS server that doesn't exist: lookups must still work through the system DNS.
        val dns = Net.dnsFor(DnsChoice.CUSTOM, "http://127.0.0.1:9/dns-query")
        assertTrue(dns.lookup("localhost").isNotEmpty())
    }
}
