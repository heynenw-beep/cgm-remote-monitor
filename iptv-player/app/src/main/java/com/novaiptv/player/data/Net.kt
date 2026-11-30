package com.novaiptv.player.data

import okhttp3.Call
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * DNS used by the app. Encrypted DNS-over-HTTPS so the operator's DNS can't slow down, intercept or
 * mis-resolve the provider's address. Only this app is affected (no VPN); a Chromecast keeps its own DNS.
 */
enum class DnsChoice(val label: String, val dohUrl: String?, val bootstrap: List<String>) {
    SYSTEM("Automatic (network / ISP)", null, emptyList()),
    CLOUDFLARE("Cloudflare 1.1.1.1", "https://cloudflare-dns.com/dns-query", listOf("1.1.1.1", "1.0.0.1")),
    GOOGLE("Google 8.8.8.8", "https://dns.google/dns-query", listOf("8.8.8.8", "8.8.4.4")),
    QUAD9("Quad9 9.9.9.9", "https://dns.quad9.net/dns-query", listOf("9.9.9.9", "149.112.112.112")),
    OPENDNS("OpenDNS", "https://doh.opendns.com/dns-query", emptyList()),
    CUSTOM("Custom (DNS-over-HTTPS URL)", null, emptyList()),
}

object Net {
    @Volatile var choice: DnsChoice = DnsChoice.SYSTEM
        private set
    @Volatile var customUrl: String = ""
        private set

    private val base: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)   // providers often redirect http <-> https
        .retryOnConnectionFailure(true)
        .build()

    @Volatile var client: OkHttpClient = base
        private set

    /** Call.Factory that always uses the current client (for Coil and ExoPlayer, created once). */
    val callFactory: Call.Factory = Call.Factory { request -> client.newCall(request) }

    fun configure(choice: DnsChoice, customUrl: String = "") {
        if (choice == this.choice && customUrl == this.customUrl) return
        this.choice = choice
        this.customUrl = customUrl
        client = clientFor(choice, customUrl)
    }

    fun clientFor(choice: DnsChoice, customUrl: String = ""): OkHttpClient =
        base.newBuilder().dns(dnsFor(choice, customUrl)).build()

    fun dnsFor(choice: DnsChoice, customUrl: String = ""): Dns {
        val url = (if (choice == DnsChoice.CUSTOM) customUrl.trim() else choice.dohUrl)?.toHttpUrlOrNull() ?: return Dns.SYSTEM
        val doh = DnsOverHttps.Builder()
            .client(base)
            .url(url)
            .includeIPv6(false)
            .apply {
                // Bootstrap IPs: the DNS server itself is reached without asking the operator's DNS.
                val ips = choice.bootstrap.map { InetAddress.getByName(it) }   // IP literals: no lookup
                if (ips.isNotEmpty()) bootstrapDnsHosts(ips)
            }
            .build()
        // If the chosen DNS can't be reached at all, fall back to the network's DNS instead of breaking playback.
        return object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = try {
                doh.lookup(hostname)
            } catch (e: UnknownHostException) {
                Dns.SYSTEM.lookup(hostname)
            }
        }
    }
}
