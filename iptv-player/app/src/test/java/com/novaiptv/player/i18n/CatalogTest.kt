package com.novaiptv.player.i18n

import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NovaApp::class)
class CatalogTest {
    private val catalog = JSONObject(File("../i18n/catalog.json").readText())

    @Test fun everyTranslatedTextOfTheCodeIsInTheCatalog() {
        val used = File("src/main/java").walkTopDown().filter { it.extension == "kt" }
            .flatMap { f -> Regex("""\btr\("((?:[^"\\]|\\.)*)"[,)]""").findAll(f.readText()).map { it.groupValues[1].replace("\\\"", "\"") } }
            .toSet()
        val missing = used.filterNot { catalog.has(it) }
        assertTrue("Not in i18n/catalog.json: $missing", missing.isEmpty())
        assertTrue(used.size > 250)
    }

    @Test fun switchesLanguage() {
        val app = ApplicationProvider.getApplicationContext<NovaApp>()
        I18n.setChoice(app, "fr")
        assertEquals("Qui regarde ?", tr("Who's watching?"))
        assertEquals("Réglages", tr("Settings"))
        assertEquals("Qui regarde ?", tr("Qui regarde ?"))
        I18n.setChoice(app, "en")
        assertEquals("Who's watching?", tr("Qui regarde ?"))
        assertEquals("Settings", tr("Settings"))
        I18n.setChoice(app, I18n.AUTO)
    }
}
