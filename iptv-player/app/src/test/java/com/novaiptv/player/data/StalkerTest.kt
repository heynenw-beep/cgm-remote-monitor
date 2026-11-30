package com.novaiptv.player.data

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Fake Stalker portal: handshake, profile, genres, channels and create_link (Robolectric for org.json). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StalkerTest {
    private val server = MockWebServer()
    private val requests = ArrayList<RecordedRequest>()

    @Before fun setUp() {
        StalkerClient.resetSessions()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty()
                if (!path.startsWith("/portal.php")) return MockResponse().setResponseCode(404)
                val auth = request.getHeader("Authorization")
                val body = when {
                    "action=handshake" in path -> """{"js":{"token":"T1"}}"""
                    auth != "Bearer T1" -> """{"js":[]}"""
                    "action=get_profile" in path -> """{"js":{"id":"1","status":"0"}}"""
                    "action=get_genres" in path -> """{"js":[{"id":"10","title":"Sport"},{"id":"11","title":"News"}]}"""
                    "action=get_all_channels" in path -> """{"js":{"data":[
                        {"id":"1","name":"Sport 1","cmd":"ffmpeg http://localhost/ch/1_","tv_genre_id":"10","logo":"s1.png","xmltv_id":"sport1.fr"},
                        {"id":"2","name":"News 24","cmd":"ffmpeg http://cdn.example/live/news.m3u8","tv_genre_id":"11","logo":"http://img/n.png"}
                    ]}}"""
                    "action=create_link" in path -> """{"js":{"cmd":"ffmpeg http://cdn.example/live/1.ts?token=abc"}}"""
                    else -> """{"js":null}"""
                }
                return MockResponse().setBody(body)
            }
        }
        server.start()
    }

    @After fun tearDown() = server.shutdown()

    @Test fun loadsChannelsAndCreatesLinks() {
        val portal = StalkerPortal(server.url("/c/").toString(), "00:1A:79:AA:BB:CC")
        assertEquals(portal, StalkerPortal.fromSource(portal.source))
        val channels = StalkerClient(portal).loadLibrary()
        assertEquals(listOf("Sport 1", "News 24"), channels.map { it.name })
        assertEquals("Sport", channels[0].group)
        assertEquals("sport1.fr", channels[0].tvgId)
        assertTrue(channels[0].logo!!.endsWith("/misc/logos/320/s1.png"))
        // The MAC is sent as a cookie, with an STB user agent.
        val handshake = requests.first { "handshake" in it.path!! }
        assertTrue(handshake.getHeader("Cookie")!!.contains("mac=00%3A1A%3A79%3AAA%3ABB%3ACC"))
        assertTrue(handshake.getHeader("User-Agent")!!.contains("MAG200"))

        // A localhost command needs the portal; a real URL is played directly.
        assertEquals("http://cdn.example/live/1.ts?token=abc", StalkerClient.resolve(channels[0].url))
        assertEquals("http://cdn.example/live/news.m3u8", StalkerClient.resolve(channels[1].url))
        assertEquals("http://plain/stream.ts", StalkerClient.resolve("http://plain/stream.ts"))
        assertNull(StalkerPortal.fromSource("stalker:http://x/c/#not-a-mac"))
    }
}
