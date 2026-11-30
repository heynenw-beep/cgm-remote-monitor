package com.novaiptv.player.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.novaiptv.player.NovaApp
import com.novaiptv.player.i18n.I18n
import com.novaiptv.player.ui.screens.HomeScreen
import com.novaiptv.player.ui.screens.ProfilesScreen
import com.novaiptv.player.ui.theme.NovaTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Checks non-Latin scripts and right-to-left layout render correctly. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi", application = NovaApp::class)
class LocalizedScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<NovaApp>()

    @After fun reset() = I18n.setChoice(app, I18n.AUTO)

    private fun shoot(lang: String, name: String, content: @androidx.compose.runtime.Composable (AppViewModel) -> Unit) {
        I18n.setChoice(app, lang)
        val vm = AppViewModel(app)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (I18n.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                NovaTheme { content(vm) }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun arabicHome() = shoot("ar", "20_home_ar") { HomeScreen(it) }
    @Test fun japaneseProfiles() = shoot("ja", "21_profiles_ja") { ProfilesScreen(it) }
    @Test fun spanishHome() = shoot("es", "22_home_es") { HomeScreen(it) }
}
