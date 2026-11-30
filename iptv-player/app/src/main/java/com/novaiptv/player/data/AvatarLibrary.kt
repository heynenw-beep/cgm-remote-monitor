package com.novaiptv.player.data

import com.novaiptv.player.R

data class AvatarCategory(val title: String, val ids: List<String>)

/**
 * Illustrated avatar library (93 characters from the two avatar sheets supplied for the project),
 * stored as 256 px circular WebP in res/drawable-nodpi. A profile uses one with icon = "img:<id>".
 */
object AvatarLibrary {
    const val PREFIX = "img:"

    val categories = listOf(
        AvatarCategory("Fun & colorés", listOf("av1_1a", "av1_1b", "av1_1c", "av1_1d", "av1_1e", "av1_1f", "av1_1g", "av1_1h", "av1_1i")),
        AvatarCategory("Cartoon & expressifs", listOf("av1_2a", "av1_2b", "av1_2c", "av1_2d", "av1_2e", "av1_2f", "av1_2g", "av1_2h", "av1_2i")),
        AvatarCategory("Sérieux & corporate", listOf("av1_3a", "av1_3b", "av1_3c", "av1_3d", "av1_3e", "av1_3f", "av1_3g", "av1_3h", "av1_3i")),
        AvatarCategory("Décalés & fantaisistes", listOf("av1_4a", "av1_4b", "av1_4c", "av1_4d", "av1_4e", "av1_4f", "av1_4g", "av1_4h", "av1_4i")),
        AvatarCategory("Variés, geek & universels", listOf("av1_5a", "av1_5b", "av1_5c", "av1_5d", "av1_5e", "av1_5f", "av1_5g", "av1_5h", "av1_5i")),
        AvatarCategory("Science-fiction & espace", listOf("av2_1a", "av2_1b", "av2_1c", "av2_1d", "av2_1e", "av2_1f", "av2_1g", "av2_1h")),
        AvatarCategory("Fantastique & aventure", listOf("av2_2a", "av2_2b", "av2_2c", "av2_2d", "av2_2e", "av2_2f", "av2_2g", "av2_2h")),
        AvatarCategory("Super-héros & combat", listOf("av2_3a", "av2_3b", "av2_3c", "av2_3d", "av2_3e", "av2_3f", "av2_3g", "av2_3h")),
        AvatarCategory("Animation & cartoon", listOf("av2_4a", "av2_4b", "av2_4c", "av2_4d", "av2_4e", "av2_4f", "av2_4g", "av2_4h")),
        AvatarCategory("Policiers, mafieux & comédie", listOf("av2_5a", "av2_5b", "av2_5c", "av2_5d", "av2_5e", "av2_5f", "av2_5g", "av2_5h")),
        AvatarCategory("Horreur, mystère & western", listOf("av2_6a", "av2_6b", "av2_6c", "av2_6d", "av2_6e", "av2_6f", "av2_6g", "av2_6h")),
    )

    private val drawables: Map<String, Int> = mapOf(
        "av1_1a" to R.drawable.av1_1a,
        "av1_1b" to R.drawable.av1_1b,
        "av1_1c" to R.drawable.av1_1c,
        "av1_1d" to R.drawable.av1_1d,
        "av1_1e" to R.drawable.av1_1e,
        "av1_1f" to R.drawable.av1_1f,
        "av1_1g" to R.drawable.av1_1g,
        "av1_1h" to R.drawable.av1_1h,
        "av1_1i" to R.drawable.av1_1i,
        "av1_2a" to R.drawable.av1_2a,
        "av1_2b" to R.drawable.av1_2b,
        "av1_2c" to R.drawable.av1_2c,
        "av1_2d" to R.drawable.av1_2d,
        "av1_2e" to R.drawable.av1_2e,
        "av1_2f" to R.drawable.av1_2f,
        "av1_2g" to R.drawable.av1_2g,
        "av1_2h" to R.drawable.av1_2h,
        "av1_2i" to R.drawable.av1_2i,
        "av1_3a" to R.drawable.av1_3a,
        "av1_3b" to R.drawable.av1_3b,
        "av1_3c" to R.drawable.av1_3c,
        "av1_3d" to R.drawable.av1_3d,
        "av1_3e" to R.drawable.av1_3e,
        "av1_3f" to R.drawable.av1_3f,
        "av1_3g" to R.drawable.av1_3g,
        "av1_3h" to R.drawable.av1_3h,
        "av1_3i" to R.drawable.av1_3i,
        "av1_4a" to R.drawable.av1_4a,
        "av1_4b" to R.drawable.av1_4b,
        "av1_4c" to R.drawable.av1_4c,
        "av1_4d" to R.drawable.av1_4d,
        "av1_4e" to R.drawable.av1_4e,
        "av1_4f" to R.drawable.av1_4f,
        "av1_4g" to R.drawable.av1_4g,
        "av1_4h" to R.drawable.av1_4h,
        "av1_4i" to R.drawable.av1_4i,
        "av1_5a" to R.drawable.av1_5a,
        "av1_5b" to R.drawable.av1_5b,
        "av1_5c" to R.drawable.av1_5c,
        "av1_5d" to R.drawable.av1_5d,
        "av1_5e" to R.drawable.av1_5e,
        "av1_5f" to R.drawable.av1_5f,
        "av1_5g" to R.drawable.av1_5g,
        "av1_5h" to R.drawable.av1_5h,
        "av1_5i" to R.drawable.av1_5i,
        "av2_1a" to R.drawable.av2_1a,
        "av2_1b" to R.drawable.av2_1b,
        "av2_1c" to R.drawable.av2_1c,
        "av2_1d" to R.drawable.av2_1d,
        "av2_1e" to R.drawable.av2_1e,
        "av2_1f" to R.drawable.av2_1f,
        "av2_1g" to R.drawable.av2_1g,
        "av2_1h" to R.drawable.av2_1h,
        "av2_2a" to R.drawable.av2_2a,
        "av2_2b" to R.drawable.av2_2b,
        "av2_2c" to R.drawable.av2_2c,
        "av2_2d" to R.drawable.av2_2d,
        "av2_2e" to R.drawable.av2_2e,
        "av2_2f" to R.drawable.av2_2f,
        "av2_2g" to R.drawable.av2_2g,
        "av2_2h" to R.drawable.av2_2h,
        "av2_3a" to R.drawable.av2_3a,
        "av2_3b" to R.drawable.av2_3b,
        "av2_3c" to R.drawable.av2_3c,
        "av2_3d" to R.drawable.av2_3d,
        "av2_3e" to R.drawable.av2_3e,
        "av2_3f" to R.drawable.av2_3f,
        "av2_3g" to R.drawable.av2_3g,
        "av2_3h" to R.drawable.av2_3h,
        "av2_4a" to R.drawable.av2_4a,
        "av2_4b" to R.drawable.av2_4b,
        "av2_4c" to R.drawable.av2_4c,
        "av2_4d" to R.drawable.av2_4d,
        "av2_4e" to R.drawable.av2_4e,
        "av2_4f" to R.drawable.av2_4f,
        "av2_4g" to R.drawable.av2_4g,
        "av2_4h" to R.drawable.av2_4h,
        "av2_5a" to R.drawable.av2_5a,
        "av2_5b" to R.drawable.av2_5b,
        "av2_5c" to R.drawable.av2_5c,
        "av2_5d" to R.drawable.av2_5d,
        "av2_5e" to R.drawable.av2_5e,
        "av2_5f" to R.drawable.av2_5f,
        "av2_5g" to R.drawable.av2_5g,
        "av2_5h" to R.drawable.av2_5h,
        "av2_6a" to R.drawable.av2_6a,
        "av2_6b" to R.drawable.av2_6b,
        "av2_6c" to R.drawable.av2_6c,
        "av2_6d" to R.drawable.av2_6d,
        "av2_6e" to R.drawable.av2_6e,
        "av2_6f" to R.drawable.av2_6f,
        "av2_6g" to R.drawable.av2_6g,
        "av2_6h" to R.drawable.av2_6h,
    )

    fun drawable(icon: String?): Int? = icon?.takeIf { it.startsWith(PREFIX) }?.let { drawables[it.removePrefix(PREFIX)] }

    fun icon(id: String) = PREFIX + id

    /** A random avatar, always different from [current]. */
    fun random(current: String?, random: kotlin.random.Random = kotlin.random.Random.Default): String {
        val all = categories.flatMap { it.ids }.map(::icon).filter { it != current }
        return all[random.nextInt(all.size)]
    }

    fun categoryOf(icon: String?): Int = categories.indexOfFirst { c -> c.ids.any { icon(it) == icon } }
}
