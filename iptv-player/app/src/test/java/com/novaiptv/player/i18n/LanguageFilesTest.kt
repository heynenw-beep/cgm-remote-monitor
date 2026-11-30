package com.novaiptv.player.i18n

import androidx.test.core.app.ApplicationProvider
import com.novaiptv.player.NovaApp
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NovaApp::class)
class LanguageFilesTest {
    private val source = JSONObject(File("../i18n/source_en.json").readText())
    private val placeholder = Regex("""\{\d}""")

    @Test fun everyLanguageHasEveryTextWithItsPlaceholders() {
        val problems = ArrayList<String>()
        I18n.LANGUAGES.map { it.first }.filter { it != "fr" && it != "en" }.forEach { lang ->
            val file = File("../i18n/$lang.json")
            if (!file.exists()) { problems += "$lang: missing file"; return@forEach }
            val t = JSONObject(file.readText())
            source.keys().forEach { key ->
                val v = t.optString(key, "")
                val en = source.getString(key)
                when {
                    v.isEmpty() -> problems += "$lang: no translation for “$key”"
                    placeholder.findAll(en).map { it.value }.toSet() != placeholder.findAll(v).map { it.value }.toSet() ->
                        problems += "$lang: placeholders differ in “$key”"
                }
            }
        }
        assertTrue(problems.take(20).joinToString("\n"), problems.isEmpty())
    }

    @Test fun arabicIsRightToLeftAndLanguagesSwitch() {
        val app = ApplicationProvider.getApplicationContext<NovaApp>()
        I18n.setChoice(app, "ar")
        assertTrue(I18n.isRtl)
        assertNotEquals("Settings", tr("Settings"))
        I18n.setChoice(app, "ja")
        assertFalse(I18n.isRtl)
        assertNotEquals("Settings", tr("Settings"))
        assertEquals(tr("Results: {0}").replace("{0}", "3"), tr("Results: {0}", 3))
        I18n.setChoice(app, I18n.AUTO)
    }
}
