package com.novaiptv.player.data

import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the playlist loader against a fake IPTV panel on localhost. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NovaApp::class)
class ProviderCompatibilityTest {

    private val server = MockWebServer()
    private lateinit var base: String
    private var m3uExportEnabled = true
    private var providerHasInfo = true
    private val repo get() = PlaylistRepository(ApplicationProvider.getApplicationContext())

    private val m3u = """
        #EXTM3U
        #EXTINF:-1 tvg-id="news.us" group-title="News",World News
        http://stream.example/live/u/p/1.ts
    """.trimIndent()

    @Before fun start() {
        server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest): MockResponse {
            val q = request.requestUrl!!.encodedQuery.orEmpty()
            val ua = request.getHeader("User-Agent").orEmpty()
            val goodLogin = q.contains("username=alice") && q.contains("password=s3cret")
            val path = request.requestUrl!!.encodedPath
            val body = when {
                // Like many panels: unknown apps get an empty 200 response.
                !ua.contains("VLC") -> ""
                path.endsWith("/get.php") -> if (m3uExportEnabled && goodLogin) m3u else ""
                path.endsWith("/player_api.php") && !goodLogin -> """{"user_info":{"auth":0}}"""
                path.endsWith("/player_api.php") -> when (Regex("action=([a-z_]+)").find(q)?.groupValues?.get(1)) {
                    null -> """{"user_info":{"auth":1,"status":"Active"},"server_info":{}}"""
                    "get_live_categories" -> """[{"category_id":"7","category_name":"Sports"}]"""
                    "get_live_streams" -> """[{"name":"Sport 1 HD","stream_id":101,"stream_icon":"http://img/s1.png","epg_channel_id":"sport1.fr","category_id":"7","stream_type":"live","tv_archive":1,"tv_archive_duration":"5"},
                        {"name":"Jazz Radio","stream_id":102,"stream_icon":"","epg_channel_id":null,"category_id":"7","stream_type":"radio_streams"}]"""
                    "get_vod_categories" -> """[{"category_id":"3","category_name":"Action"}]"""
                    "get_vod_streams" -> """[{"name":"Havoc (2025)","stream_id":201,"stream_icon":"http://img/havoc.jpg","category_id":"3","container_extension":"mkv"}]"""
                    "get_series_categories" -> """[{"category_id":"9","category_name":"Sci-Fi"}]"""
                    "get_series" -> """[{"name":"Chrono Fall","series_id":301,"cover":"http://img/cf.jpg","category_id":"9"}]"""
                    "get_vod_info" -> if (providerHasInfo) """{"info":{"plot":"A cryptographer takes matters into his own hands.","genre":"Action, Thriller",
                        "cast":"Actor One, Actor Two","director":"Some Director","rating":"7.2","duration_secs":"6720",
                        "backdrop_path":["http://img/backdrop.jpg"],"tmdb_id":"1234","releasedate":"2025-04-09"},"movie_data":{}}"""
                        else """{"info":[],"movie_data":{"stream_id":201}}"""
                    "get_series_info" -> """{"info":{"cover":"http://img/cf.jpg"},"episodes":{"1":[
                        {"id":"4001","episode_num":1,"title":"Chrono Fall - Pilot","season":1,"container_extension":"mp4","info":{}},
                        {"id":"4002","episode_num":2,"title":"Paradox","season":1,"container_extension":"mp4","info":{"movie_image":"http://img/e2.jpg"}}]}}"""
                    else -> "[]"
                }
                else -> ""
            }
            return MockResponse().setBody(body)
        } }
        server.start()
        base = server.url("/").toString().trimEnd('/')
    }

    @After fun stop() = server.shutdown()

    private fun load(url: String): List<Channel> = runBlocking {
        val r = repo
        val p = r.addPlaylist("test", url)
        r.refresh(p)
    }

    @Test fun retriesWithPlayerUserAgentWhenServerBlocksUnknownApps() {
        val channels = load("$base/get.php?username=alice&password=s3cret&type=m3u_plus&output=ts")
        assertEquals(listOf("World News"), channels.map { it.name })
    }

    /** Regression: with the app in French, an "Active" account was refused (the word was translated). */
    @Test fun activeAccountWorksInEveryAppLanguage() = runBlocking {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        m3uExportEnabled = false
        for (lang in listOf("fr", "de", "ja", "ar")) {
            com.novaiptv.player.i18n.I18n.setChoice(app, lang)
            val channels = load("$base/get.php?username=alice&password=s3cret&type=m3u_plus&output=ts")
            assertTrue("$lang: ${channels.size}", channels.any { it.name == "Sport 1 HD" })
        }
        com.novaiptv.player.i18n.I18n.setChoice(app, com.novaiptv.player.i18n.I18n.AUTO)
    }

    @Test fun fallsBackToXtreamApiWhenM3uExportIsDisabled() = runBlocking {
        m3uExportEnabled = false
        val channels = load("$base/get.php?username=alice&password=s3cret&type=m3u_plus&output=ts")
        val byName = channels.associateBy { it.name }
        assertEquals(ContentType.LIVE, byName["Sport 1 HD"]!!.type)
        assertEquals("$base/live/alice/s3cret/101.ts", byName["Sport 1 HD"]!!.url)
        assertEquals("Sports", byName["Sport 1 HD"]!!.group)
        assertEquals("sport1.fr", byName["Sport 1 HD"]!!.tvgId)
        assertEquals("http://img/s1.png", byName["Sport 1 HD"]!!.logo)
        assertEquals(5, byName["Sport 1 HD"]!!.catchupDays)          // replay offered (tv_archive)
        assertEquals("xc", byName["Sport 1 HD"]!!.catchupType)
        assertEquals(0, byName["Jazz Radio"]!!.catchupDays)
        assertEquals(ContentType.RADIO, byName["Jazz Radio"]!!.type)
        assertEquals(ContentType.MOVIE, byName["Havoc (2025)"]!!.type)
        assertEquals("$base/movie/alice/s3cret/201.mkv", byName["Havoc (2025)"]!!.url)

        // Series are loaded on demand.
        val show = SeriesGrouper.group(channels.filter { it.type == ContentType.SERIES }).single()
        assertEquals("Chrono Fall", show.name)
        val episodes = XtreamClient.loadEpisodes(show.infoUrl!!, show.name, show.group)
        assertEquals(listOf(1, 2), episodes.map { it.number })
        assertEquals("Pilot", episodes[0].title)
        assertEquals("$base/series/alice/s3cret/4002.mp4", episodes[1].channel.url)
        assertEquals("http://img/e2.jpg", episodes[1].channel.logo)

        // The library is cached (as M3U) and the guide URL comes from the panel.
        val saved = repo.playlists.first().last { it.channelCount > 0 }
        assertTrue(saved.epgUrl!!.contains("/xmltv.php?"))
        assertEquals(channels.map { it.name to it.type }, repo.cached(saved)!!.map { it.name to it.type })
    }

    @Test fun historyIsKeptNewestFirstWithoutDuplicates() = runBlocking {
        val r = repo
        fun movie(n: String) = Channel(n, "http://x/$n.mp4", null, "FR| Action", null, ContentType.MOVIE)
        r.addToHistory(HistoryEntry(movie("a"), time = 1))
        r.addToHistory(HistoryEntry(movie("b"), time = 2))
        r.addToHistory(HistoryEntry(Channel("Show S01 E02", "http://x/e2.mp4", null, "FR| Series", null, ContentType.SERIES),
            showName = "Show", showInfoUrl = "http://p/player_api.php?action=get_series_info&series_id=1", time = 3))
        r.addToHistory(HistoryEntry(movie("a"), time = 4))
        val h = r.history.first()
        assertEquals(listOf("a", "Show S01 E02", "b"), h.take(3).map { it.channel.name })
        assertEquals(1, h.count { it.channel.name == "a" })
        assertEquals("Show", h[1].showName)
        assertEquals(ContentType.SERIES, h[1].channel.type)
    }

    @Test fun detectsWhetherProviderOffersMovieInfo() = runBlocking {
        m3uExportEnabled = false
        providerHasInfo = true
        load("$base/get.php?username=alice&password=s3cret&type=m3u_plus")
        assertEquals(true, repo.playlists.first().last { it.channelCount > 0 }.hasInfo)
        val info = XtreamClient.movieInfo("$base/movie/alice/s3cret/201.mkv")!!
        assertEquals("Action, Thriller", info.genre)
        assertEquals(112, info.durationMinutes)
        assertEquals(7.2, info.rating!!, 0.01)
        assertEquals("http://img/backdrop.jpg", info.backdrop)

        providerHasInfo = false
        load("$base/get.php?username=alice&password=s3cret&type=m3u_plus")
        assertEquals(false, repo.playlists.first().last { it.channelCount > 0 }.hasInfo)
        assertEquals(null, XtreamClient.movieInfo("$base/movie/alice/s3cret/201.mkv"))
    }

    @Test fun parsesInfoFieldVariants() {
        val i = MediaInfo.fromXtream(org.json.JSONObject("""{"description":"Plot","rating_5based":3.5,"duration":"01:52:00","backdrop_path":"http://img/b.jpg"}"""))!!
        assertEquals("Plot", i.plot)
        assertEquals(7.0, i.rating!!, 0.01)
        assertEquals(112, i.durationMinutes)
        assertEquals(null, MediaInfo.fromXtream(org.json.JSONObject("""{"plot":"","cast":null,"rating":"0","cover":"http://img/c.jpg"}""")))
    }

    @Test fun wrongPasswordGivesReadableErrorWithoutCredentials() {
        m3uExportEnabled = false
        try {
            load("$base/get.php?username=alice&password=wrong&type=m3u_plus")
            fail("expected an error")
        } catch (e: IllegalStateException) {
            val msg = e.message!!
            assertTrue(msg, msg.contains("check username and password"))
            assertFalse(msg, msg.contains("wrong"))
        }
    }
}
