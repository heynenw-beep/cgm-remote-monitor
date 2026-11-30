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
    private var table: Map<String, String> = emptyMap()

    @Volatile var language: String = "fr"
        private set

    fun load(context: Context) {
        val chosen = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lang", AUTO) ?: AUTO
        language = if (chosen == AUTO) (if (Locale.getDefault().language == "fr") "fr" else "en") else chosen
        table = runCatching {
            val json = JSONObject(context.assets.open("catalog.json").bufferedReader().use { it.readText() })
            buildMap {
                json.keys().forEach { key ->
                    json.optJSONObject(key)?.optString(language)?.takeIf { it.isNotEmpty() }?.let { put(key, it) }
                }
            }
        }.getOrDefault(emptyMap())
    }

    /** Saved choice: "auto", "fr" or "en" (applied on the next start / activity recreation). */
    fun choice(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lang", AUTO) ?: AUTO

    fun setChoice(context: Context, value: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("lang", value).apply()
        load(context)
    }

    fun translate(source: String): String = table[source] ?: source
}

/** Translates a UI text (see [I18n]). */
fun tr(source: String): String = I18n.translate(source)

/** Translates a text with placeholders {0}, {1}… (same format on every platform). */
fun tr(source: String, vararg args: Any?): String =
    args.foldIndexed(I18n.translate(source)) { i, text, arg -> text.replace("{$i}", arg.toString()) }
