package com.novaiptv.player.i18n

import android.content.Context
import org.json.JSONObject
import java.util.Locale

/**
 * UI texts in French and English from the shared catalog (i18n/catalog.json, also used for the
 * iOS / tvOS / web ports). The key is the source text written in the code; a missing translation
 * shows the key itself. Language: the user's choice (Settings) or the device language.
 */
object I18n {
    const val AUTO = "auto"
    private const val PREFS = "i18n"

    /** Supported languages (code → name in that language). Files: i18n/catalog.json (fr, en) and i18n/<code>.json. */
    val LANGUAGES: List<Pair<String, String>> = listOf(
        "fr" to "Français", "en" to "English", "es" to "Español", "pt" to "Português", "de" to "Deutsch",
        "it" to "Italiano", "nl" to "Nederlands", "pl" to "Polski", "tr" to "Türkçe", "ru" to "Русский",
        "ar" to "العربية", "zh" to "中文", "hi" to "हिन्दी", "ja" to "日本語",
    )
    private val RTL = setOf("ar", "he", "fa", "ur")
    /** Device locale, kept to restore it when the user goes back to "automatic". */
    private val systemLocale: Locale = Locale.getDefault()

    private var table: Map<String, String> = emptyMap()
    private var english: Map<String, String> = emptyMap()

    @Volatile var language: String = "fr"
        private set

    /** Right-to-left layout (Arabic). */
    val isRtl: Boolean get() = language in RTL

    fun load(context: Context) {
        val chosen = choice(context)
        val device = systemLocale.language
        language = when {
            chosen != AUTO -> chosen
            LANGUAGES.any { it.first == device } -> device
            else -> "en"
        }
        // Dates and numbers follow the chosen language too.
        Locale.setDefault(if (chosen != AUTO) Locale.forLanguageTag(language) else systemLocale)
        val catalog = runCatching {
            JSONObject(context.assets.open("catalog.json").bufferedReader().use { it.readText() })
        }.getOrNull()
        fun fromCatalog(lang: String): Map<String, String> = buildMap {
            catalog?.keys()?.forEach { key ->
                catalog.optJSONObject(key)?.optString(lang)?.takeIf { it.isNotEmpty() }?.let { put(key, it) }
            }
        }
        english = fromCatalog("en")
        table = when (language) {
            "fr", "en" -> fromCatalog(language)
            else -> runCatching {
                val json = JSONObject(context.assets.open("$language.json").bufferedReader().use { it.readText() })
                buildMap { json.keys().forEach { k -> json.optString(k).takeIf { it.isNotEmpty() }?.let { put(k, it) } } }
            }.getOrDefault(emptyMap())
        }
    }

    /** Saved choice: "auto" or a language code (applied when the screen is recreated). */
    fun choice(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lang", AUTO) ?: AUTO

    fun setChoice(context: Context, value: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("lang", value).apply()
        load(context)
    }

    /** Translation for the current language, else English, else the source text. */
    fun translate(source: String): String =
        table[source] ?: if (language == "fr") source else english[source] ?: source
}

/** Translates a UI text (see [I18n]). */
fun tr(source: String): String = I18n.translate(source)

/** Translates a text with placeholders {0}, {1}… (same format on every platform). */
fun tr(source: String, vararg args: Any?): String =
    args.foldIndexed(I18n.translate(source)) { i, text, arg -> text.replace("{$i}", arg.toString()) }
