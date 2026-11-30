package com.novaiptv.player.data

import com.novaiptv.player.i18n.tr

import org.json.JSONArray
import org.json.JSONObject

/** Movie / series details ("fiche") as provided by an Xtream panel (often copied from TMDB). */
data class MediaInfo(
    val plot: String? = null,
    val genre: String? = null,
    val cast: String? = null,
    val director: String? = null,
    val rating: Double? = null,
    val durationMinutes: Int? = null,
    val releaseDate: String? = null,
    val backdrop: String? = null,
    val poster: String? = null,
    val trailerYoutubeId: String? = null,
    val tmdbId: String? = null,
) {
    /** True when there is something worth showing (otherwise the panel just returns empty fields). */
    val isUseful: Boolean get() = !plot.isNullOrBlank() || !cast.isNullOrBlank() || !director.isNullOrBlank() ||
        (rating ?: 0.0) > 0 || !backdrop.isNullOrBlank() || !genre.isNullOrBlank()

    fun toJson(): JSONObject = JSONObject().apply {
        plot?.let { put("plot", it) }; genre?.let { put("genre", it) }; cast?.let { put("cast", it) }
        director?.let { put("director", it) }; rating?.let { put("rating", it) }
        durationMinutes?.let { put("duration", it) }; releaseDate?.let { put("release", it) }
        backdrop?.let { put("backdrop", it) }; poster?.let { put("poster", it) }
        trailerYoutubeId?.let { put("trailer", it) }; tmdbId?.let { put("tmdb", it) }
    }

    companion object {
        fun fromJson(o: JSONObject) = MediaInfo(
            o.optString("plot").ifBlank { null }, o.optString("genre").ifBlank { null },
            o.optString("cast").ifBlank { null }, o.optString("director").ifBlank { null },
            o.optDouble("rating").takeIf { !it.isNaN() }, o.optInt("duration").takeIf { it > 0 },
            o.optString("release").ifBlank { null }, o.optString("backdrop").ifBlank { null },
            o.optString("poster").ifBlank { null }, o.optString("trailer").ifBlank { null },
            o.optString("tmdb").ifBlank { null },
        )

        /** Parses the "info" object of get_vod_info / get_series_info (field names vary between panels). */
        fun fromXtream(info: JSONObject?): MediaInfo? {
            if (info == null) return null
            fun str(vararg keys: String) = keys.firstNotNullOfOrNull { k ->
                info.opt(k)?.takeIf { it != JSONObject.NULL }?.toString()?.trim()?.takeIf { it.isNotBlank() && it != "null" && it != "N/A" }
            }
            val backdrop = when (val b = info.opt("backdrop_path")) {
                is JSONArray -> (0 until b.length()).map { b.optString(it) }.firstOrNull { it.startsWith("http") }
                is String -> b.takeIf { it.startsWith("http") }
                else -> null
            }
            val durationMin = str("duration_secs")?.toIntOrNull()?.div(60)
                ?: str("episode_run_time", "runtime")?.toIntOrNull()
                ?: str("duration")?.let { d -> // "01:52:00"
                    d.split(':').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 3 }?.let { it[0] * 60 + it[1] }
                }
            val rating = str("rating")?.replace(',', '.')?.toDoubleOrNull()
                ?: str("rating_5based")?.toDoubleOrNull()?.times(2)
            val info2 = MediaInfo(
                plot = str("plot", "description", "overview"),
                genre = str("genre"),
                cast = str("cast", "actors"),
                director = str("director"),
                rating = rating?.takeIf { it > 0 },
                durationMinutes = durationMin?.takeIf { it > 0 },
                releaseDate = str("releasedate", "release_date", "releaseDate"),
                backdrop = backdrop,
                poster = str("movie_image", "cover_big", "cover")?.takeIf { it.startsWith("http") },
                trailerYoutubeId = str("youtube_trailer"),
                tmdbId = str("tmdb_id", "tmdb"),
            )
            return info2.takeIf { it.isUseful }
        }
    }
}
