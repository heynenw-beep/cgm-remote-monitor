package com.novaiptv.player.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

/**
 * A viewer. Favorites, history, resume positions, language filter and the home "favorites / recent
 * first" switch are stored per profile. A kids profile hides adult content; a PIN can lock any profile.
 */
data class Profile(
    val id: String,
    val name: String,
    /** Index in [Avatars.GRADIENTS]. */
    val color: Int = 0,
    /** Icon name from [Avatars.ICONS], or null to show the initial. */
    val icon: String? = null,
    val kids: Boolean = false,
    /** Kids profile: show only kids / family categories (not just hide adult ones). */
    val kidsOnly: Boolean = false,
    /** SHA-256 of salt + PIN, null = no PIN. */
    val pinHash: String? = null,
    /** Daily viewing limit in minutes (0 = no limit). */
    val dailyLimit: Int = 0,
) {
    /** Name shown on screen: the guest profile is translated, others are the user's own name. */
    val label: String get() = if (id == GUEST_ID) com.novaiptv.player.i18n.tr("Invité") else name

    val isGuest get() = id == GUEST_ID
    val hasPin get() = pinHash != null

    fun checkPin(pin: String) = pinHash == hash(id, pin)
    fun withPin(pin: String?) = copy(pinHash = pin?.takeIf { it.isNotBlank() }?.let { hash(id, it) })

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("color", color).put("icon", icon ?: "")
        .put("kids", kids).put("kidsOnly", kidsOnly).put("pin", pinHash ?: "").put("limit", dailyLimit)

    companion object {
        /** The first profile keeps the data saved before profiles existed. */
        const val DEFAULT_ID = "default"
        const val GUEST_ID = "guest"

        val GUEST = Profile(GUEST_ID, "Invité", color = 7, icon = "img:av2_6h")

        /** Profiles of a fresh install (design system: Alex, Léa, Léo, Emma — kids — plus the guest). Editable. */
        val DEFAULTS = listOf(
            Profile(DEFAULT_ID, "Alex", color = 0, icon = "img:av1_1d"),
            Profile("lea", "Léa", color = 1, icon = "img:av1_1b"),
            Profile("leo", "Léo", color = 2, icon = "img:av1_1g"),
            Profile("emma", "Emma", color = 3, icon = "img:av2_4d", kids = true),
        )

        fun new(name: String, color: Int, icon: String?, kids: Boolean) =
            Profile(UUID.randomUUID().toString().take(8), name, color, icon, kids)

        fun fromJson(o: JSONObject) = Profile(
            o.getString("id"), o.optString("name"), o.optInt("color"), o.optString("icon").ifBlank { null },
            o.optBoolean("kids"), o.optBoolean("kidsOnly"), o.optString("pin").ifBlank { null }, o.optInt("limit"),
        )

        fun listToJson(list: List<Profile>) = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(json: String?): List<Profile> = runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        private fun hash(id: String, pin: String): String =
            MessageDigest.getInstance("SHA-256").digest("nova:$id:$pin".toByteArray())
                .joinToString("") { "%02x".format(it) }
    }
}

/** Avatar palette: gradients (start, end) and icon names, drawn by the UI. */
object Avatars {
    val GRADIENTS: List<Pair<Long, Long>> = listOf(
        0xFF2FE0D0 to 0xFF1F5F63,   // accent teal (design system)
        0xFFE48BC0 to 0xFF7C3AED,   // mauve → violet
        0xFF60A5FA to 0xFF1D4ED8,   // blue
        0xFFF5B36B to 0xFFE8896A,   // salmon / amber
        0xFF34D399 to 0xFF047857,   // green
        0xFFF87171 to 0xFFB91C1C,   // red
        0xFFA78BFA to 0xFF4338CA,   // lavender → indigo
        0xFF64748B to 0xFF334155,   // slate (guest)
    )
    val ICONS = listOf("letter", "face", "child", "pets", "game", "music", "sport", "star", "rocket", "movie")
}

/** Kids profiles: hides adult content, or keeps only kids / family categories. */
object ContentFilter {
    private val ADULT = Regex("""(?i)(\bxxx\b|\badult(e|es|s)?\b|\bporn|\bpr[o0]n\b|\+\s?18\b|\b18\s?\+|\berotic|\bérotique|\bsexy?\b|\bhentai\b|\bplayboy\b|\bbrazzers\b|\bfor adults\b|\bnsfw\b)""")
    private val KIDS = Regex("""(?i)(kid|enfant|jeunesse|junior|child|cartoon|dessin|animation|anime\b|disney|nick|toon|famil|pixar|dreamworks|baby|b[ée]b[ée]|gulli|boomerang|tiji|piwi|teletoon|pequeñ|bambin|ragazz)""")

    fun isAdult(name: String, group: String) = ADULT.containsMatchIn(group) || ADULT.containsMatchIn(name)
    fun isKids(name: String, group: String) = KIDS.containsMatchIn(group) || KIDS.containsMatchIn(name)

    /** Whether [profile] may see this item. */
    fun allowed(profile: Profile, name: String, group: String): Boolean = when {
        !profile.kids -> true
        isAdult(name, group) -> false
        profile.kidsOnly -> isKids(name, group)
        else -> true
    }
}
