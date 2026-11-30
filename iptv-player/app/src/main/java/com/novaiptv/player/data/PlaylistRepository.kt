package com.novaiptv.player.data

import com.novaiptv.player.i18n.tr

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
    // ---------- profiles ----------
    // Per-profile keys: the default profile keeps the original names (data saved before profiles existed),
    // other profiles use "p_<id>_<name>".
    private val profilesKey = stringPreferencesKey("profiles")
    private val activeProfileKey = stringPreferencesKey("active_profile")
    private val askProfileKey = androidx.datastore.preferences.core.booleanPreferencesKey("ask_profile_on_start")

    private fun androidx.datastore.preferences.core.Preferences.pid() = this[activeProfileKey] ?: Profile.DEFAULT_ID
    private fun scoped(id: String, name: String) = if (id == Profile.DEFAULT_ID) name else "p_${id}_$name"
    private fun androidx.datastore.preferences.core.Preferences.favoritesKey() = stringSetPreferencesKey(scoped(pid(), "favorites"))
    private fun androidx.datastore.preferences.core.Preferences.lastPlayedKey() = stringPreferencesKey(scoped(pid(), "last_played"))
    private fun androidx.datastore.preferences.core.Preferences.progressKey() = stringPreferencesKey(scoped(pid(), "progress"))
    private fun androidx.datastore.preferences.core.Preferences.historyKey() = stringPreferencesKey(scoped(pid(), "history"))
    private fun androidx.datastore.preferences.core.Preferences.languagesKey() = stringSetPreferencesKey(scoped(pid(), "languages"))
    private fun androidx.datastore.preferences.core.Preferences.homeRecentFirstKey() =
        androidx.datastore.preferences.core.booleanPreferencesKey(scoped(pid(), "home_recent_first"))

    /** All profiles (a "default" one is created the first time). The guest profile is added by the UI. */
    val profiles: Flow<List<Profile>> = context.store.data.map { prefs ->
        Profile.listFromJson(prefs[profilesKey]).ifEmpty { Profile.DEFAULTS }
    }

    val activeProfileId: Flow<String> = context.store.data.map { it.pid() }

    /** Show tr("Who's watching?") when the app starts. */
    val askProfileOnStart: Flow<Boolean> = context.store.data.map { it[askProfileKey] ?: true }

    suspend fun setAskProfileOnStart(value: Boolean) {
        context.store.edit { it[askProfileKey] = value }
    }

    suspend fun saveProfiles(list: List<Profile>) {
        context.store.edit { it[profilesKey] = Profile.listToJson(list.filterNot { p -> p.isGuest }) }
    }

    /** Switches profile; the guest profile starts empty each time. */
    suspend fun setActiveProfile(id: String) {
        context.store.edit { prefs ->
            prefs[activeProfileKey] = id
            if (id == Profile.GUEST_ID) {
                listOf("favorites", "last_played", "progress", "history", "languages", "home_recent_first").forEach { n ->
                    prefs.asMap().keys.filter { it.name == scoped(id, n) }.forEach { k -> prefs.remove(k) }
                }
            }
        }
    }

    /** Deletes a profile and its data. */
    suspend fun deleteProfile(id: String) {
        if (id == Profile.DEFAULT_ID) return
        context.store.edit { prefs ->
            prefs.asMap().keys.filter { it.name.startsWith("p_${id}_") }.forEach { prefs.remove(it) }
            prefs[profilesKey] = Profile.listToJson(Profile.listFromJson(prefs[profilesKey]).filterNot { it.id == id })
            if (prefs.pid() == id) prefs[activeProfileKey] = Profile.DEFAULT_ID
        }
    }
    private val bufferKey = androidx.datastore.preferences.core.intPreferencesKey("buffer_seconds")

    private val castCheckKey = androidx.datastore.preferences.core.booleanPreferencesKey("cast_check")
    private val castHevcKey = stringPreferencesKey("cast_hevc")
    private val castVodHlsKey = androidx.datastore.preferences.core.booleanPreferencesKey("cast_vod_hls")
    private val castLiveHlsKey = androidx.datastore.preferences.core.booleanPreferencesKey("cast_live_hls")

    val castSettings: Flow<com.novaiptv.player.playback.CastSettings> = context.store.data.map {
        val d = com.novaiptv.player.playback.CastSettings()
        com.novaiptv.player.playback.CastSettings(
            checkBeforeCast = it[castCheckKey] ?: d.checkBeforeCast,
            hevc = it[castHevcKey]?.let { v -> runCatching { com.novaiptv.player.playback.HevcSupport.valueOf(v) }.getOrNull() } ?: d.hevc,
            vodAsHls = it[castVodHlsKey] ?: d.vodAsHls,
            liveAsHls = it[castLiveHlsKey] ?: d.liveAsHls,
        )
    }

    suspend fun setCastSettings(s: com.novaiptv.player.playback.CastSettings) {
        context.store.edit {
            it[castCheckKey] = s.checkBeforeCast
            it[castHevcKey] = s.hevc.name
            it[castVodHlsKey] = s.vodAsHls
            it[castLiveHlsKey] = s.liveAsHls
        }
    }


    /** Home rows: favorites first (false, default) or recently watched first (true). */
    val homeRecentFirst: Flow<Boolean> = context.store.data.map { it[it.homeRecentFirstKey()] ?: false }

    suspend fun setHomeRecentFirst(value: Boolean) {
        context.store.edit { it[it.homeRecentFirstKey()] = value }
    }

    private val disabledFeaturesKey = stringSetPreferencesKey("disabled_features")
    private val enabledExtrasKey = stringSetPreferencesKey("enabled_extras")

    /** Features that are off: recommended ones switched off by the user + optional ones not switched on. */
    val disabledFeatures: Flow<Set<Feature>> = context.store.data.map { prefs ->
        Feature.disabled(prefs[disabledFeaturesKey].orEmpty(), prefs[enabledExtrasKey].orEmpty())
    }

    suspend fun setFeature(feature: Feature, enabled: Boolean) {
        context.store.edit {
            if (feature.onByDefault) {
                val current = it[disabledFeaturesKey].orEmpty()
                it[disabledFeaturesKey] = if (enabled) current - feature.name else current + feature.name
            } else {
                val current = it[enabledExtrasKey].orEmpty()
                it[enabledExtrasKey] = if (enabled) current + feature.name else current - feature.name
            }
        }
    }

    /** Back to the recommended set. */
    suspend fun resetFeatures() {
        context.store.edit { it.remove(disabledFeaturesKey); it.remove(enabledExtrasKey) }
    }

    private val dnsKey = stringPreferencesKey("dns")
    private val dnsCustomKey = stringPreferencesKey("dns_custom")

    /** DNS used by the app, and the custom DNS-over-HTTPS URL. */
    val dns: Flow<Pair<DnsChoice, String>> = context.store.data.map {
        (it[dnsKey]?.let { v -> runCatching { DnsChoice.valueOf(v) }.getOrNull() } ?: DnsChoice.SYSTEM) to (it[dnsCustomKey] ?: "")
    }

    suspend fun setDns(choice: DnsChoice, customUrl: String) {
        context.store.edit { it[dnsKey] = choice.name; it[dnsCustomKey] = customUrl }
    }

    /** Playback buffer in seconds (0–60). */
    val bufferSeconds: Flow<Int> = context.store.data.map {
        it[bufferKey] ?: com.novaiptv.player.playback.PlaybackManager.DEFAULT_BUFFER_SECONDS
    }

    suspend fun setBufferSeconds(seconds: Int) {
        context.store.edit { it[bufferKey] = seconds.coerceIn(0, 60) }
    }

    val playlists: Flow<List<Playlist>> = context.store.data.map { decode(it[playlistsKey]) }
    val favorites: Flow<Set<String>> = context.store.data.map { it[it.favoritesKey()] ?: emptySet() }
    val lastPlayed: Flow<String?> = context.store.data.map { it[it.lastPlayedKey()] }
    val progress: Flow<Map<String, WatchProgress>> = context.store.data.map { decodeProgress(it[it.progressKey()]) }

    /** Language filter (FR, EN…); empty = everything. */
    val languages: Flow<Set<String>> = context.store.data.map { it[it.languagesKey()] ?: emptySet() }

    suspend fun setLanguages(codes: Set<String>) {
        context.store.edit { it[it.languagesKey()] = codes }
    }

    /** Recently watched movies / episodes, newest first. */
    val history: Flow<List<HistoryEntry>> = context.store.data.map { decodeHistory(it[it.historyKey()]) }

    suspend fun addToHistory(entry: HistoryEntry) {
        context.store.edit { prefs ->
            val list = listOf(entry) + decodeHistory(prefs[prefs.historyKey()]).filterNot { it.channel.key == entry.channel.key }
            prefs[prefs.historyKey()] = JSONArray().apply {
                list.take(100).forEach { h ->
                    put(JSONObject().put("name", h.channel.name).put("url", h.channel.url).put("logo", h.channel.logo ?: "")
                        .put("group", h.channel.group).put("type", h.channel.type.name)
                        .put("show", h.showName ?: "").put("info", h.showInfoUrl ?: "").put("t", h.time))
                }
            }.toString()
        }
    }

    private fun decodeHistory(json: String?): List<HistoryEntry> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val type = runCatching { ContentType.valueOf(o.optString("type")) }.getOrDefault(ContentType.MOVIE)
            HistoryEntry(
                Channel(o.optString("name"), o.optString("url"), o.optString("logo").ifBlank { null },
                    o.optString("group"), null, type),
                o.optString("show").ifBlank { null }, o.optString("info").ifBlank { null }, o.optLong("t"),
            )
        }
    }

    /** Remembers where a movie / episode was stopped (kept for the 200 most recent titles). */
    suspend fun saveProgress(key: String, position: Long, duration: Long) {
        if (duration <= 0) return
        context.store.edit { prefs ->
            val map = decodeProgress(prefs[prefs.progressKey()]).toMutableMap()
            map[key] = WatchProgress(position, duration, System.currentTimeMillis())
            val trimmed = map.entries.sortedByDescending { it.value.updated }.take(200)
            prefs[prefs.progressKey()] = JSONObject().apply {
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

    /** Sets ([code] not null) or removes the provider lock. */
    suspend fun setPlaylistLock(id: String, code: String?) {
        save(current().map { if (it.id == id) it.copy(lockHash = code?.let { c -> Playlist.lockHashOf(id, c) }) else it })
    }

    suspend fun removePlaylist(id: String) {
        cacheFile(id).delete()
        save(current().filterNot { it.id == id })
    }

    /**
     * Downloads (or reads) the playlist, caches it and returns the parsed channels.
     * Remote M3U links are retried with common player user-agents; Xtream Codes links
     * (get.php?username=…&password=…) fall back to the player_api.php API when the M3U export
     * is empty or disabled.
     */
    suspend fun refresh(playlist: Playlist, progress: Progress? = null): List<Channel> = withContext(Dispatchers.IO) {
        StalkerPortal.fromSource(playlist.source)?.let { portal ->
            val channels = try {
                StalkerClient(portal).loadLibrary(progress)
            } catch (e: Exception) {
                throw IllegalStateException(tr("Stalker portal: {0}", e.message ?: e.javaClass.simpleName))
            }
            if (channels.isEmpty()) throw IllegalStateException(tr("The provider returned an empty channel list"))
            cacheFile(playlist.id).writeText(M3uWriter.write(channels, null))
            save(current().map { if (it.id == playlist.id) it.copy(lastUpdated = System.currentTimeMillis(), channelCount = channels.size) else it })
            return@withContext channels
        }
        val remote = playlist.source.startsWith("http://", true) || playlist.source.startsWith("https://", true)
        var problem: String? = null
        var text: String? = null
        if (!remote) {
            text = open(playlist.source).use { Http.maybeGunzip(it).bufferedReader().readText() }
            if (!looksLikeM3u(text)) problem = describe(text)
        } else {
            for (ua in Http.PLAYLIST_USER_AGENTS) {
                val body = try {
                    Http.readText(playlist.source, ua, progress?.let { p -> { f: Float?, d: String -> p(f?.times(0.9f), "Downloading $d") } })
                } catch (e: HttpStatusException) {
                    problem = e.message; continue
                } catch (e: java.io.IOException) {
                    problem = "Cannot reach the server: ${e.message ?: e.javaClass.simpleName}"; continue
                }
                if (looksLikeM3u(body)) { text = body; problem = null; break }
                problem = describe(body)
            }
        }

        var epg: String? = text?.let { M3uParser.headerEpgUrls(it).joinToString(",").ifBlank { null } }
        if (text == null || problem != null) {
            val login = XtreamLogin.fromUrl(playlist.source)
                ?: throw IllegalStateException(problem ?: tr("Not a valid M3U playlist"))
            val channels = try {
                XtreamClient(login).loadLibrary(progress?.let { p -> { f: Float?, d: String -> p(f?.times(0.9f), "Provider API: $d") } })
            } catch (e: Exception) {
                throw IllegalStateException(
                    listOfNotNull(problem?.let { "M3U link: $it" }, "Provider API: ${e.message ?: e.javaClass.simpleName}")
                        .joinToString("\n").redactCredentials(),
                )
            }
            if (channels.isEmpty()) throw IllegalStateException(tr("The provider returned an empty channel list"))
            epg = login.xmltvUrl
            text = M3uWriter.write(channels, epg)
        }

        progress?.invoke(0.95f, tr("Reading playlist…"))
        cacheFile(playlist.id).writeText(text)
        val channels = M3uParser.parse(text)
        // Does the provider offer details for movies / series? If not, nothing is shown.
        val hasInfo = if (channels.any { it.isVod }) {
            progress?.invoke(0.97f, tr("Checking movie & series info…"))
            runCatching { XtreamClient.providerHasInfo(channels) }.getOrDefault(false)
        } else false
        save(current().map {
            if (it.id == playlist.id) it.copy(
                lastUpdated = System.currentTimeMillis(),
                channelCount = channels.size,
                epgUrl = it.epgUrl ?: epg,
                hasInfo = hasInfo,
            ) else it
        })
        channels
    }

    private fun looksLikeM3u(text: String) = text.contains("#EXTINF", ignoreCase = true) ||
        text.lineSequence().any { it.trim().matches(Regex("""(?i)^(https?|rtmp|rtsp|udp)://\S+$""")) }

    /** Short, credential-free description of what the server sent instead of a playlist. */
    private fun describe(body: String): String {
        val t = body.trim()
        return when {
            t.isEmpty() -> tr("the server sent an empty answer (it may block this app or have the M3U export disabled)")
            t.startsWith("<") -> tr("the server sent a web page instead of a playlist: ") +
                t.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().take(80)
            t.startsWith("{") || t.startsWith("[") -> "the server sent JSON instead of a playlist: ${t.take(80)}"
            else -> "the server sent ${t.length} characters that are not a playlist: ${t.take(60)}"
        }.redactCredentials()
    }

    private val infoDir get() = File(context.filesDir, "info").apply { mkdirs() }

    /** Movie / series details, cached on the device for 30 days (empty results for 2 days). */
    suspend fun mediaInfo(key: String, load: () -> MediaInfo?): MediaInfo? = withContext(Dispatchers.IO) {
        val file = File(infoDir, "${key.hashCode().toUInt()}.json")
        val age = System.currentTimeMillis() - file.lastModified()
        if (file.exists()) {
            val o = runCatching { JSONObject(file.readText()) }.getOrNull()
            val empty = o?.optBoolean("none") == true
            if (o != null && age < (if (empty) 2 else 30) * 24 * 3600_000L) return@withContext if (empty) null else MediaInfo.fromJson(o)
        }
        val info = runCatching { load() }.getOrElse { return@withContext null }
        runCatching { file.writeText((info?.toJson() ?: JSONObject().put("none", true)).toString()) }
        info
    }

    /** Returns cached channels, or null if this playlist was never downloaded. */
    suspend fun cached(playlist: Playlist): List<Channel>? = withContext(Dispatchers.IO) {
        val file = cacheFile(playlist.id)
        if (file.exists()) file.bufferedReader().useLines { M3uParser.parse(it) } else null
    }

    suspend fun toggleFavorite(key: String) {
        context.store.edit {
            val set = it[it.favoritesKey()] ?: emptySet()
            it[it.favoritesKey()] = if (key in set) set - key else set + key
        }
    }

    suspend fun setLastPlayed(key: String) {
        context.store.edit { it[it.lastPlayedKey()] = key }
    }

    private fun open(source: String): InputStream =
        if (source.startsWith("http://", true) || source.startsWith("https://", true)) Http.open(source)
        else context.contentResolver.openInputStream(Uri.parse(source)) ?: throw IllegalStateException("Cannot open $source")

    private fun cacheFile(id: String) = File(context.filesDir, "playlist_$id.m3u")

    private suspend fun current(): List<Playlist> = playlists.first()

    private suspend fun save(list: List<Playlist>) {
        context.store.edit { it[playlistsKey] = encode(list) }
    }

    // ---------- generic values (used by smaller features) ----------

    /** A stored string (JSON or plain), shared by all profiles. */
    fun text(name: String): Flow<String?> = context.store.data.map { it[stringPreferencesKey(name)] }

    suspend fun setText(name: String, value: String?) {
        context.store.edit { if (value == null) it.remove(stringPreferencesKey(name)) else it[stringPreferencesKey(name)] = value }
    }

    /** A stored string of the active profile. */
    fun profileText(name: String): Flow<String?> = context.store.data.map { it[stringPreferencesKey(scoped(it.pid(), name))] }

    suspend fun setProfileText(name: String, value: String?) {
        context.store.edit {
            val key = stringPreferencesKey(scoped(it.pid(), name))
            if (value == null) it.remove(key) else it[key] = value
        }
    }

    /** Maximum video height (0 = automatic): caps the quality to save data. */
    val maxQuality: Flow<Int> = text("max_quality").map { it?.toIntOrNull() ?: 0 }
    suspend fun setMaxQuality(height: Int) = setText("max_quality", height.toString())

    // ---------- backup & restore ----------

    /**
     * Everything the user set up (playlists, profiles, favorites, history, progress, settings, reminders, app
     * language) as one JSON file. Playlist links can contain provider logins: the file must be kept private.
     */
    suspend fun exportBackup(): String = withContext(Dispatchers.IO) {
        val prefs = JSONObject()
        context.store.data.first().asMap().forEach { (key, value) ->
            val (t, v) = when (value) {
                is String -> "s" to value
                is Boolean -> "b" to value
                is Int -> "i" to value
                is Long -> "l" to value
                is Float -> "f" to value.toDouble()
                is Double -> "d" to value
                is Set<*> -> "ss" to JSONArray(value.map { it.toString() })
                else -> return@forEach
            }
            prefs.put(key.name, JSONObject().put("t", t).put("v", v))
        }
        val shared = JSONObject()
        listOf("reminders", "i18n").forEach { file ->
            val sp = context.getSharedPreferences(file, Context.MODE_PRIVATE)
            shared.put(file, JSONObject().apply { sp.all.forEach { (k, v) -> if (v is String) put(k, v) } })
        }
        JSONObject().put("app", "IPTV Unlocked").put("format", 1).put("created", System.currentTimeMillis())
            .put("prefs", prefs).put("shared", shared).toString(2)
    }

    /** Restores a file made by [exportBackup]; returns the number of settings restored. */
    suspend fun importBackup(json: String): Int = withContext(Dispatchers.IO) {
        val root = JSONObject(json)
        require(root.optString("app") == "IPTV Unlocked" || root.optString("app") == "Nova IPTV") { tr("This is not an IPTV Unlocked backup file.") }
        val prefs = root.getJSONObject("prefs")
        var count = 0
        context.store.edit { store ->
            store.clear()
            prefs.keys().forEach { name ->
                val o = prefs.getJSONObject(name)
                when (o.getString("t")) {
                    "s" -> store[stringPreferencesKey(name)] = o.getString("v")
                    "b" -> store[androidx.datastore.preferences.core.booleanPreferencesKey(name)] = o.getBoolean("v")
                    "i" -> store[androidx.datastore.preferences.core.intPreferencesKey(name)] = o.getInt("v")
                    "l" -> store[androidx.datastore.preferences.core.longPreferencesKey(name)] = o.getLong("v")
                    "f" -> store[androidx.datastore.preferences.core.floatPreferencesKey(name)] = o.getDouble("v").toFloat()
                    "d" -> store[androidx.datastore.preferences.core.doublePreferencesKey(name)] = o.getDouble("v")
                    "ss" -> store[stringSetPreferencesKey(name)] = o.getJSONArray("v").let { a -> (0 until a.length()).map(a::getString).toSet() }
                    else -> return@forEach
                }
                count++
            }
        }
        root.optJSONObject("shared")?.let { shared ->
            shared.keys().forEach { file ->
                val values = shared.getJSONObject(file)
                context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().apply {
                    clear(); values.keys().forEach { putString(it, values.getString(it)) }
                }.commit()
            }
        }
        count
    }

    private fun guessName(source: String): String =
        Uri.parse(source).lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() } ?: tr("My playlist")

    private fun encode(list: List<Playlist>): String = JSONArray().apply {
        list.forEach {
            put(JSONObject().put("id", it.id).put("name", it.name).put("source", it.source)
                .put("updated", it.lastUpdated).put("count", it.channelCount).put("epg", it.epgUrl ?: "").put("info", when (it.hasInfo) { true -> 1; false -> 0; null -> -1 }).put("lock", it.lockHash ?: ""))
        }
    }.toString()

    private fun decode(json: String?): List<Playlist> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Playlist(o.getString("id"), o.getString("name"), o.getString("source"),
                o.optLong("updated"), o.optInt("count"), o.optString("epg").ifBlank { null },
                when (o.optInt("info", -1)) { 1 -> true; 0 -> false; else -> null },
                o.optString("lock").ifBlank { null })
        }
    }
}
