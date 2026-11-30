package com.novaiptv.player.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.novaiptv.player.NovaApp
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.ContentType
import com.novaiptv.player.ui.screens.ChannelsScreen
import com.novaiptv.player.ui.screens.HomeScreen
import com.novaiptv.player.ui.screens.MoviesScreen
import com.novaiptv.player.ui.screens.SeriesScreen
import com.novaiptv.player.ui.screens.SettingsScreen
import com.novaiptv.player.ui.theme.NovaTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders every screen at 1920x1080 (960x540dp @2x, a 1080p TV) with sample data.
 * Images are written to app/build/outputs/roborazzi/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi", application = NovaApp::class)
class ScreenshotTest {

    @get:Rule val compose = createComposeRule()
    private lateinit var vm: AppViewModel

    @Before fun setUp() {
        val app = ApplicationProvider.getApplicationContext<NovaApp>()
        com.novaiptv.player.i18n.I18n.setChoice(app, "fr")   // screenshots in French
        vm = AppViewModel(app)
        vm.showLibraryForPreview(sampleLibrary(app.cacheDir))
    }

    private fun shoot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { NovaTheme { content() } }
        // Let Coil decode the artwork on its background threads before capturing.
        repeat(40) {
            Thread.sleep(120)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.mainClock.advanceTimeBy(100)
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun home() {
        // Some favorites and history so the rows look like real use.
        val app = ApplicationProvider.getApplicationContext<NovaApp>()
        val repo = com.novaiptv.player.data.PlaylistRepository(app)
        val lib = vm.library.value
        kotlinx.coroutines.runBlocking {
            repo.toggleFavorite(lib.live[0].key); repo.toggleFavorite(lib.live[5].key)
            lib.live.drop(1).take(3).forEachIndexed { i, c -> repo.addToHistory(com.novaiptv.player.data.HistoryEntry(c, time = i.toLong())) }
            lib.movies.take(2).forEachIndexed { i, c -> repo.addToHistory(com.novaiptv.player.data.HistoryEntry(c, time = 10L + i)) }
            repo.saveProgress(lib.movies[0].key, 3_000_000, 6_000_000)
        }
        repeat(60) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(20) }
        shoot("1_home") { HomeScreen(vm) }
    }
    @Test fun liveTv() = shoot("2_live_tv") { ChannelsScreen(vm, Route.Channels(Section.LIVE)) }
    @Test fun movies() = shoot("3_movies") { MoviesScreen(vm) }
    @Test fun series() = shoot("4_series") { SeriesScreen(vm) }
    @Test fun settings() = shoot("5_settings") { SettingsScreen(vm) }

    @Test fun loadingGauges() = shoot("7_loading_gauges") {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
            HomeScreen(vm)
            com.novaiptv.player.ui.components.LoadingPanel(
                listOf(
                    LoadTask("p", "Playlist “My provider”", 0.62f, "Downloading 18.4 MB / 29.7 MB"),
                    LoadTask("epg", "TV guide", null, "Reading guide…"),
                    LoadTask("logos", "Caching channel logos", 0.35f, "1 050 / 3 000"),
                ),
                androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(24.dp),
            )
        }
    }

    @Test fun settingsChromecast() {
        compose.setContent { NovaTheme { SettingsScreen(vm) } }
        compose.waitForIdle()
        compose.onNodeWithText(com.novaiptv.player.i18n.tr("Cast live channels as HLS")).performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/8_settings_chromecast.png")
    }

    @Test fun settingsDns() {
        compose.setContent { NovaTheme { SettingsScreen(vm) } }
        compose.waitForIdle()
        compose.onNodeWithText(com.novaiptv.player.i18n.tr("Test DNS speed")).performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/9_settings_dns.png")
    }

    @Test fun settingsFeatures() {
        compose.setContent { NovaTheme { SettingsScreen(vm) } }
        compose.waitForIdle()
        compose.onNodeWithText(com.novaiptv.player.i18n.tr("Missing logos lookup")).performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/10_settings_features.png")
    }

    @Test fun settingsFeaturesOptional() {
        compose.setContent { NovaTheme { SettingsScreen(vm) } }
        compose.waitForIdle()
        compose.onNodeWithText(com.novaiptv.player.i18n.tr("External player")).performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/23_settings_features_optional.png")
    }

    @Test fun playerOptions() {
        val bonus = listOf(com.novaiptv.player.data.Feature.SPEED, com.novaiptv.player.data.Feature.SLEEP_TIMER,
            com.novaiptv.player.data.Feature.STREAM_INFO, com.novaiptv.player.data.Feature.EXTERNAL_PLAYER)
        val repo = ApplicationProvider.getApplicationContext<NovaApp>().repository
        kotlinx.coroutines.runBlocking { bonus.forEach { repo.setFeature(it, true) } }
        try {
            val movie = vm.library.value.movies.first()
            shoot("24_player_options") { com.novaiptv.player.ui.screens.PlayerOptionsDialog(vm, movie, null) { } }
        } finally {
            kotlinx.coroutines.runBlocking { repo.resetFeatures() }
        }
    }

    @Test fun settingsTools() {
        compose.setContent { NovaTheme { SettingsScreen(vm) } }
        compose.waitForIdle()
        compose.onNodeWithText(com.novaiptv.player.i18n.tr("Run diagnostics")).performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/26_settings_tools.png")
    }

    @Test fun multiview() {
        vm.setMultiviewTile(0, vm.library.value.live[0])
        shoot("27_multiview") { com.novaiptv.player.ui.screens.MultiviewScreen(vm) }
        vm.setMultiviewTile(0, null)
    }

    @Test fun programmeActions() {
        val ch = vm.library.value.live.first()
        val t = System.currentTimeMillis() + 3_600_000
        vm.askProgramme(ch, com.novaiptv.player.data.Programme(t, t + 3_000_000, "Champions Night",
            "Live football: the evening's big match with pre-game analysis."))
        shoot("25_programme_actions") { com.novaiptv.player.ui.screens.ProgrammeDialog(vm) }
        vm.askProgramme(null, null)
    }

    @Test fun recordings() {
        val app = ApplicationProvider.getApplicationContext<NovaApp>()
        val ch = vm.library.value.live.first()
        val t = System.currentTimeMillis() + 3_600_000
        app.recordings.schedule(ch, "Wild Africa", t, t + 3_000_000)
        app.recordings.schedule(vm.library.value.live[5], "Champions Night", t + 7_200_000, t + 13_000_000)
        shoot("11_recordings") { com.novaiptv.player.ui.screens.RecordingsScreen(vm) }
    }

    @Test fun replay() = shoot("12_replay") {
        com.novaiptv.player.ui.screens.ReplayScreen(vm, Route.Replay(vm.library.value.live.first().key))
    }

    private fun sampleProfiles() = kotlinx.coroutines.runBlocking {
        val app = ApplicationProvider.getApplicationContext<NovaApp>()
        val repo = com.novaiptv.player.data.PlaylistRepository(app)
        repo.saveProfiles(listOf(
            com.novaiptv.player.data.Profile.DEFAULTS[0],
            com.novaiptv.player.data.Profile.DEFAULTS[1],
            com.novaiptv.player.data.Profile.DEFAULTS[2].withPin("1234"),
            com.novaiptv.player.data.Profile.DEFAULTS[3],
        ))
        repeat(60) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(15) }
    }

    @Test fun profiles() {
        sampleProfiles()
        shoot("13_profiles") { com.novaiptv.player.ui.screens.ProfilesScreen(vm) }
    }

    @Test fun manageProfiles() {
        sampleProfiles()
        shoot("14_manage_profiles") { com.novaiptv.player.ui.screens.ManageProfilesScreen(vm) }
    }

    @Test fun profileMenu() {
        sampleProfiles()
        compose.setContent { NovaTheme { HomeScreen(vm) } }
        compose.waitForIdle()
        compose.onNodeWithText(com.novaiptv.player.i18n.tr("Alex")).performClick()
        repeat(20) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(30); compose.mainClock.advanceTimeBy(100) }
        compose.waitForIdle()
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/outputs/roborazzi/15_profile_menu.png")
    }

    @Test fun avatarPicker() = shoot("17_avatar_picker") {
        com.novaiptv.player.ui.screens.AvatarPicker("img:av2_4d", {}, {})
    }

    @Test fun designKit() = shoot("16_design_kit") { DesignKit() }

    @Test fun settingsBufferAndCache() {
        compose.setContent { NovaTheme { SettingsScreen(vm) } }
        compose.waitForIdle()
        compose.onNodeWithText(com.novaiptv.player.i18n.tr("Clear logo & poster cache")).performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/6_settings_buffer_cache.png")
    }

    // ---------- sample content (generated artwork, no real brands) ----------

    private fun art(dir: File, name: String, w: Int, h: Int, c1: Int, c2: Int, label: String): String {
        val file = File(dir, "$name.png")
        if (!file.exists()) {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), c1, c2, Shader.TileMode.CLAMP) })
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt(); textSize = h / 7f; isFakeBoldText = true; textAlign = Paint.Align.CENTER
            }
            canvas.drawText(label, w / 2f, h * 0.55f, text)
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return file.absolutePath
    }

    private fun sampleLibrary(dir: File): Library {
        val palette = listOf(
            0xFF0EA5E9 to 0xFF1E3A8A, 0xFFF59E0B to 0xFF7C2D12, 0xFF10B981 to 0xFF064E3B,
            0xFFEF4444 to 0xFF450A0A, 0xFF8B5CF6 to 0xFF2E1065, 0xFF64748B to 0xFF0F172A,
        ).map { it.first.toInt() to it.second.toInt() }
        val live = listOf(
            "Wild Planet HD" to "FR| Documentaires", "Kids Toon Channel" to "EN| Kids", "Family Cinema" to "IT| Cinema",
            "Discover World HD" to "FR| Documentaires", "History Now" to "EN| Documentary", "Sports Arena 4K" to "ES| Deportes",
            "World News 24" to "FR| Info", "Metro News" to "EN| News",
        ).mapIndexed { i, (n, g) ->
            val (a, b) = palette[i % palette.size]
            Channel(n, "http://example.com:8080/live/u/p/$i.ts", art(dir, "logo$i", 300, 200, a, b, n.split(' ').first().uppercase()),
                g, "ch$i.us", ContentType.LIVE, catchupDays = if (i < 3) 7 else 0, catchupType = if (i < 3) "xc" else null)
        }
        val movies = listOf("The Amateur (2025) 4K", "The Amateur (2025) FHD VOSTFR", "The Amateur (2025) MULTI 1080p x265", "Nobody 2 (2025)", "Gladiator II (2024)", "Back in Action (2025)",
            "Civil War (2024) 4K", "Havoc (2025)", "Elio (2025)").mapIndexed { i, n ->
            val (a, b) = palette[(i + 2) % palette.size]
            Channel(n, "http://example/movie/$i.mkv", art(dir, "poster$i", 400, 600, a, b, n.substringBefore(" (")),
                if (i % 2 == 0) "FR| Action" else "EN| Thriller", null, ContentType.MOVIE)
        }
        val series = (1..3).flatMap { s -> (1..6).map { e -> s to e } }.map { (s, e) ->
            Channel("Chrono Fall S0$s E0$e - Episode $e", "http://example/series/$s$e.mp4",
                art(dir, "chrono", 400, 600, 0xFF0F766E.toInt(), 0xFF111827.toInt(), "CHRONO FALL"),
                "FR| Sci-Fi / Drama", null, ContentType.SERIES)
        } + (1..4).map { e ->
            Channel("Harbor Lights S01 E0$e", "http://example/series/h$e.mp4",
                art(dir, "harbor", 400, 600, 0xFFB45309.toInt(), 0xFF1C1917.toInt(), "HARBOR"), "IT| Drama", null, ContentType.SERIES)
        }
        val radio = listOf("Jazz FM", "Rock Classics").mapIndexed { i, n ->
            Channel(n, "http://example/radio/$i.mp3", null, "Music", null, ContentType.RADIO)
        }
        return Library(live + movies + series + radio)
    }
}
