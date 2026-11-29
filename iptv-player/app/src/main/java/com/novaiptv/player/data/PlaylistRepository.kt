package com.novaiptv.player.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID

private val Context.store by preferencesDataStore("nova_iptv")

/**
 * Keeps the list of playlists and favorites in DataStore and a cached copy of every
 * downloaded playlist in app storage, so the app starts instantly and works offline.
 */
class PlaylistRepository(private val context: Context) {

    private val playlistsKey = stringPreferencesKey("playlists")
    private val favoritesKey = stringSetPreferencesKey("favorites")
    private val lastPlayedKey = stringPreferencesKey("last_played")
    private val progressKey = stringPreferencesKey("progress")

    val playlists: Flow<List<Playlist>> = context.store.data.map { decode(it[playlistsKey]) }
    val favorites: Flow<Set<String>> = context.store.data.map { it[favoritesKey] ?: emptySet() }
    val lastPlayed: Flow<String?> = context.store.data.map { it[lastPlayedKey] }
    val progress: Flow<Map<String, WatchProgress>> = context.store.data.map { decodeProgress(it[progressKey]) }

    /** Remembers where a movie / episode was stopped (kept for the 200 most recent titles). */
    suspend fun saveProgress(key: String, position: Long, duration: Long) {
        if (duration <= 0) return
        context.store.edit { prefs ->
            val map = decodeProgress(prefs[progressKey]).toMutableMap()
            map[key] = WatchProgress(position, duration, System.currentTimeMillis())
            val trimmed = map.entries.sortedByDescending { it.value.updated }.take(200)
            prefs[progressKey] = JSONObject().apply {
                trimmed.forEach { (k, v) -> put(k, JSONObject().put("p", v.position).put("d", v.duration).put("t", v.updated)) }
            }.toString()
        }
    }

    private fun decodeProgress(json: String?): Map<String, WatchProgress> {
        if (json.isNullOrBlank()) return emptyMap()
        val o = JSONObject(json)
        return o.keys().asSequence().associateWith {
            val e = o.getJSONObject(it)
            WatchProgress(e.getLong("p"), e.getLong("d"), e.getLong("t"))
        }
    }

    suspend fun addPlaylist(name: String, source: String, epgUrl: String? = null): Playlist {
        val playlist = Playlist(UUID.randomUUID().toString(), name.ifBlank { guessName(source) }, source, 0,
            epgUrl = epgUrl?.trim()?.ifBlank { null })
        if (source.startsWith("content://")) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    Uri.parse(source), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        save(current() + playlist)
        return playlist
    }

    suspend fun removePlaylist(id: String) {
        cacheFile(id).delete()
        save(current().filterNot { it.id == id })
    }

    /** Downloads (or reads) the playlist source, caches it and returns the parsed channels. */
    suspend fun refresh(playlist: Playlist): List<Channel> = withContext(Dispatchers.IO) {
        val text = open(playlist.source).use { it.bufferedReader().readText() }
        require(text.contains("#EXTINF", ignoreCase = true) || text.contains("://")) {
            "\"${playlist.name}\" is not a valid M3U playlist"
        }
        cacheFile(playlist.id).writeText(text)
        val channels = M3uParser.parse(text)
        val headerEpg = M3uParser.headerEpgUrls(text).joinToString(",").ifBlank { null }
        save(current().map {
            if (it.id == playlist.id) it.copy(
                lastUpdated = System.currentTimeMillis(),
                channelCount = channels.size,
                epgUrl = it.epgUrl ?: headerEpg,
            ) else it
        })
        channels
    }

    /** Returns cached channels, or null if this playlist was never downloaded. */
    suspend fun cached(playlist: Playlist): List<Channel>? = withContext(Dispatchers.IO) {
        val file = cacheFile(playlist.id)
        if (file.exists()) file.bufferedReader().useLines { M3uParser.parse(it) } else null
    }

    suspend fun toggleFavorite(key: String) {
        context.store.edit {
            val set = it[favoritesKey] ?: emptySet()
            it[favoritesKey] = if (key in set) set - key else set + key
        }
    }

    suspend fun setLastPlayed(key: String) {
        context.store.edit { it[lastPlayedKey] = key }
    }

    private fun open(source: String): InputStream =
        if (source.startsWith("http://", true) || source.startsWith("https://", true)) Http.open(source)
        else context.contentResolver.openInputStream(Uri.parse(source)) ?: throw IllegalStateException("Cannot open $source")

    private fun cacheFile(id: String) = File(context.filesDir, "playlist_$id.m3u")

    private suspend fun current(): List<Playlist> = playlists.first()

    private suspend fun save(list: List<Playlist>) {
        context.store.edit { it[playlistsKey] = encode(list) }
    }

    private fun guessName(source: String): String =
        Uri.parse(source).lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() } ?: "My playlist"

    private fun encode(list: List<Playlist>): String = JSONArray().apply {
        list.forEach {
            put(JSONObject().put("id", it.id).put("name", it.name).put("source", it.source)
                .put("updated", it.lastUpdated).put("count", it.channelCount).put("epg", it.epgUrl ?: ""))
        }
    }.toString()

    private fun decode(json: String?): List<Playlist> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Playlist(o.getString("id"), o.getString("name"), o.getString("source"),
                o.optLong("updated"), o.optInt("count"), o.optString("epg").ifBlank { null })
        }
    }
}
