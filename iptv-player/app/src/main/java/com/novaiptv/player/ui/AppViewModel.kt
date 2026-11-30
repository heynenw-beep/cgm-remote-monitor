package com.novaiptv.player.ui

import com.novaiptv.player.i18n.tr

import android.app.Application
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.novaiptv.player.NovaApp
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.ChannelGroup
import com.novaiptv.player.data.ContentType
import com.novaiptv.player.data.HistoryEntry
import com.novaiptv.player.data.Languages
import com.novaiptv.player.data.redactCredentials
import com.novaiptv.player.data.Playlist
import com.novaiptv.player.data.Programme
import com.novaiptv.player.data.SeriesGrouper
import com.novaiptv.player.data.Show
import com.novaiptv.player.data.WatchProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Lists shown with the channel layout (groups | channels | live preview). */
enum class Section(private val titleKey: String) {
    LIVE("Live TV"), RADIO("Radio"), FAVORITES("Favorites");

    val title: String get() = com.novaiptv.player.i18n.tr(titleKey)
}

/** Typed routes (no string routes). */
sealed interface Route {
    data object Home : Route
    data class Channels(val section: Section) : Route
    data object Movies : Route
    data object Series : Route
    data object Player : Route
    data object Settings : Route
    data object Recordings : Route
    /** tr("Who's watching?") (also the first screen at start-up). */
    data object Profiles : Route
    /** First frame while settings are read (no blocking of the main thread). */
    data object Loading : Route
    data object ManageProfiles : Route
    /** Replay (catch-up) of one channel, by channel key. */
    data class Replay(val channelKey: String) : Route
    data object Multiview : Route
}

class Library(
    val channels: List<Channel> = emptyList(),
    val loading: Boolean = false,
    val message: String? = null,
) {
    val live by lazy { channels.filter { it.type == ContentType.LIVE } }
    val radio by lazy { channels.filter { it.type == ContentType.RADIO } }
    val movies by lazy { channels.filter { it.type == ContentType.MOVIE } }
    val shows: List<Show> by lazy { SeriesGrouper.group(channels.filter { it.type == ContentType.SERIES }) }
    val byKey by lazy { channels.associateBy { it.key } }
    /** Movies with duplicates (other language / quality) merged into one title. */
    val movieTitles: List<com.novaiptv.player.data.MovieTitle> by lazy { com.novaiptv.player.data.MovieGrouper.group(movies) }
    val titleOfChannel: Map<String, com.novaiptv.player.data.MovieTitle> by lazy {
        movieTitles.flatMap { t -> t.versions.map { it.key to t } }.toMap()
    }
}

/** A background job shown as a gauge (playlist download, TV guide, logo caching). */
data class LoadTask(val id: String, val label: String, val fraction: Float?, val detail: String)

data class LogoCacheStatus(val done: Int = 0, val total: Int = 0, val failed: Int = 0) {
    val running get() = total > 0 && done < total
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val nova = app as NovaApp
    private val repo = nova.repository
    val playback = nova.playback
    private val epg = nova.epg

    val backStack = mutableStateListOf<Route>(Route.Loading)

    // ---------- profiles ----------

    /** Profiles, plus the guest profile at the end. */
    val profiles: StateFlow<List<com.novaiptv.player.data.Profile>> =
        repo.profiles.map { it + com.novaiptv.player.data.Profile.GUEST }
            .stateIn(viewModelScope, SharingStarted.Eagerly, listOf(com.novaiptv.player.data.Profile.GUEST))

    val activeProfile: StateFlow<com.novaiptv.player.data.Profile> =
        kotlinx.coroutines.flow.combine(repo.profiles, repo.activeProfileId) { list, id ->
            (list + com.novaiptv.player.data.Profile.GUEST).firstOrNull { it.id == id } ?: list.first()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, com.novaiptv.player.data.Profile(com.novaiptv.player.data.Profile.DEFAULT_ID, "Moi"))

    val askProfileOnStart: StateFlow<Boolean> = repo.askProfileOnStart.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    fun setAskProfileOnStart(v: Boolean) = viewModelScope.launch { repo.setAskProfileOnStart(v) }

    /** Switches to [profile] (the PIN, if any, was checked by the UI) and goes to the home page. */
    fun selectProfile(profile: com.novaiptv.player.data.Profile) = viewModelScope.launch {
        playback.stop()
        repo.setActiveProfile(profile.id)
        backStack.clear()
        backStack.add(Route.Home)
    }

    fun saveProfile(profile: com.novaiptv.player.data.Profile) = viewModelScope.launch {
        if (profile.isGuest) return@launch
        val list = repo.profiles.first()
        repo.saveProfiles(if (list.any { it.id == profile.id }) list.map { if (it.id == profile.id) profile else it } else list + profile)
    }

    fun deleteProfile(id: String) = viewModelScope.launch { repo.deleteProfile(id) }

    /** Kids profiles never see adult content (and optionally only kids / family categories). */
    fun allowed(c: Channel) = com.novaiptv.player.data.ContentFilter.allowed(activeProfile.value, c.name, c.group)
    fun allowed(s: Show) = com.novaiptv.player.data.ContentFilter.allowed(activeProfile.value, s.name, s.group)

    val isKidsProfile: Boolean get() = activeProfile.value.kids
    val route: Route get() = backStack.last()

    private val _library = MutableStateFlow(Library())
    val library: StateFlow<Library> = _library.asStateFlow()

    val playlists: StateFlow<List<Playlist>> =
        repo.playlists.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val favorites: StateFlow<Set<String>> =
        repo.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val lastPlayed: StateFlow<String?> =
        repo.lastPlayed.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val progress: StateFlow<Map<String, WatchProgress>> =
        repo.progress.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val history: StateFlow<List<HistoryEntry>> =
        repo.history.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Selected languages (FR, EN…); empty = show everything. Shared by TV, Movies and Series. */
    val languages: StateFlow<Set<String>> =
        repo.languages.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun toggleLanguage(code: String?) = viewModelScope.launch {
        val current = languages.value
        repo.setLanguages(
            when {
                code == null -> emptySet()
                code in current -> current - code
                else -> current + code
            },
        )
    }

    fun languageOk(c: Channel, selected: Set<String> = languages.value) =
        selected.isEmpty() || !on(com.novaiptv.player.data.Feature.LANGUAGE_FILTER) || Languages.of(c) in selected
    fun languageOk(s: Show, selected: Set<String> = languages.value) =
        selected.isEmpty() || !on(com.novaiptv.player.data.Feature.LANGUAGE_FILTER) || Languages.of(s) in selected

    /** Recently watched movies (newest first). Uses the current library entry when it still exists. */
    fun recentMovies(): List<Channel> {
        if (!on(com.novaiptv.player.data.Feature.HISTORY)) return emptyList()
        val lib = _library.value
        return history.value.filter { it.channel.type == ContentType.MOVIE }.map { lib.byKey[it.channel.key] ?: it.channel }
    }

    /** Recently watched shows (newest first). */
    fun recentShows(): List<Show> {
        if (!on(com.novaiptv.player.data.Feature.HISTORY)) return emptyList()
        val shows = _library.value.shows
        return history.value.filter { it.channel.type == ContentType.SERIES }
            .mapNotNull { h -> shows.firstOrNull { s -> (h.showInfoUrl != null && s.infoUrl == h.showInfoUrl) || s.name == h.showName } }
            .distinctBy { it.name }
    }

    /** The show an episode belongs to (M3U series or loaded Xtream episodes). */
    fun showOf(channel: Channel): Show? {
        val lib = _library.value
        lib.shows.firstOrNull { s -> s.episodes.any { it.channel.key == channel.key } }?.let { return it }
        val infoUrl = _episodes.value.entries.firstOrNull { (_, eps) -> eps.any { it.channel.key == channel.key } }?.key
        return lib.shows.firstOrNull { it.infoUrl != null && it.infoUrl == infoUrl }
    }

    private fun remember(channel: Channel) {
        // Movies, episodes and live channels (not replays, recordings or radio).
        val live = channel.type == ContentType.LIVE && channel.replayOf == null && !channel.url.startsWith("file:")
        if ((!channel.isVod && !live) || !on(com.novaiptv.player.data.Feature.HISTORY)) return
        val show = if (channel.type == ContentType.SERIES) showOf(channel) else null
        viewModelScope.launch {
            repo.addToHistory(HistoryEntry(channel, show?.name, show?.infoUrl, System.currentTimeMillis()))
        }
    }

    /** Features switched off by the user (Settings → Features). */
    val disabledFeatures: StateFlow<Set<com.novaiptv.player.data.Feature>> =
        repo.disabledFeatures.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun on(feature: com.novaiptv.player.data.Feature) = feature !in disabledFeatures.value

    fun setFeature(feature: com.novaiptv.player.data.Feature, enabled: Boolean) = viewModelScope.launch {
        repo.setFeature(feature, enabled)
        // Turning on a background feature (guide, logos) starts its work right away.
        if (enabled) loadExtras(false)
    }

    init {
        // Sleep timer (bonus): pause playback when the time is up, wherever the user is in the app.
        viewModelScope.launch {
            playback.sleepAt.collectLatest { at ->
                if (at != null) {
                    kotlinx.coroutines.delay((at - System.currentTimeMillis()).coerceAtLeast(0))
                    playback.player.value.pause()
                    playback.sleepAt.value = null
                }
            }
        }
    }

    /** Sort order of the movie and series lists (kept while the app runs). */
    val movieSort = MutableStateFlow(com.novaiptv.player.data.SortOrder.DEFAULT)
    val seriesSort = MutableStateFlow(com.novaiptv.player.data.SortOrder.DEFAULT)

    fun ratingOf(t: com.novaiptv.player.data.MovieTitle): Double? =
        t.versions.mapNotNull { it.rating }.maxOrNull() ?: t.versions.firstNotNullOfOrNull { info.value[it.key]?.rating }

    fun sortShows(shows: List<com.novaiptv.player.data.Show>, order: com.novaiptv.player.data.SortOrder) =
        com.novaiptv.player.data.Sorting.shows(shows, order,
            yearOf = { s -> Regex("""\b(19|20)\d{2}\b""").find(s.name)?.value?.toInt() },
            ratingOf = { s -> s.episodes.mapNotNull { it.channel.rating }.maxOrNull() ?: s.infoUrl?.let { info.value[it]?.rating } },
            addedOf = { s -> s.episodes.mapNotNull { it.channel.added }.maxOrNull() },
        )

    val maxQuality: StateFlow<Int> = repo.maxQuality.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    fun setMaxQuality(height: Int) = viewModelScope.launch { repo.setMaxQuality(height) }

    /** Backup & restore (Settings). [onDone] gets a message for the user. */
    fun exportBackup(write: (String) -> Unit, onDone: (String) -> Unit) = viewModelScope.launch {
        runCatching { write(repo.exportBackup()) }
            .onSuccess { onDone(tr("Backup saved. It contains your playlist links: keep it private.")) }
            .onFailure { onDone(tr("Backup failed: {0}", it.message?.redactCredentials() ?: it.javaClass.simpleName)) }
    }

    fun importBackup(read: () -> String, onDone: (String) -> Unit) = viewModelScope.launch {
        runCatching { repo.importBackup(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { read() }) }
            .onSuccess {
                nova.reminders.restore()
                onDone(tr("{0} settings restored. The app restarts its library.", it))
                loadAll(forceRefresh = false)
            }
            .onFailure { onDone(tr("Restore failed: {0}", it.message?.redactCredentials() ?: it.javaClass.simpleName)) }
    }

    /** Diagnostics report (Settings → Diagnostics), without credentials. */
    suspend fun diagnostics(): String = com.novaiptv.player.data.Diagnostics.report(
        getApplication(), playlists.value, _library.value, playback,
    )

    // ---------- manual guide matching ----------

    private var overridesCache: Map<String, String>? = null

    /** Channel key → guide id chosen by the user. */
    private suspend fun epgOverrides(): Map<String, String> = overridesCache ?: runCatching {
        val o = org.json.JSONObject(repo.text("epg_overrides").first() ?: "{}")
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap()).also { overridesCache = it }

    /** Guide channels whose name contains [query] (for the "Match with the guide" dialog). */
    fun guideChannels(query: String): List<Pair<String, String>> {
        val q = com.novaiptv.player.data.ProviderMerge.normName(query)
        return epg.channelNames.entries.asSequence()
            .filter { q.isEmpty() || com.novaiptv.player.data.ProviderMerge.normName(it.value).contains(q) || it.key.contains(query.lowercase()) }
            .sortedBy { it.value.length }.take(60).map { it.key to it.value }.toList()
    }

    fun guideAvailable(): Boolean = epg.channelNames.isNotEmpty()

    /** Links [channel] to the guide channel [guideId] (null = back to automatic). */
    fun setEpgOverride(channel: Channel, guideId: String?) = viewModelScope.launch {
        val map = epgOverrides().toMutableMap()
        if (guideId == null) map.remove(channel.key) else map[channel.key] = guideId
        overridesCache = map
        repo.setText("epg_overrides", org.json.JSONObject(map as Map<*, *>).toString())
        loadAll(forceRefresh = false)
    }

    fun hasEpgOverride(channel: Channel): Boolean = overridesCache?.containsKey(channel.key) == true

    /** Multiview: channels of the 2 or 4 tiles (null = empty tile). */
    val multiview = MutableStateFlow<List<Channel?>>(listOf(null, null, null, null))
    val multiviewLayout = MutableStateFlow(4)

    fun openMultiview(start: Channel?) {
        if (start != null && multiview.value.none { it?.key == start.key }) {
            multiview.update { tiles -> tiles.toMutableList().also { it[it.indexOfFirst { t -> t == null }.coerceAtLeast(0)] = start } }
        }
        playback.stop()
        navigate(Route.Multiview)
    }

    fun setMultiviewTile(index: Int, channel: Channel?) = multiview.update { it.toMutableList().also { l -> l[index] = channel } }

    // ---------- daily viewing limit & viewing report ----------

    val watchLog: StateFlow<com.novaiptv.player.data.WatchLog> = repo.profileText("watch_log")
        .map { com.novaiptv.player.data.WatchLog.fromJson(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.novaiptv.player.data.WatchLog())

    /** Shown when the active profile used its daily viewing time. */
    val timeUp = MutableStateFlow(false)

    /** Extra seconds granted today with a parent's PIN, per profile. */
    private val bonus = HashMap<String, Int>()

    private fun limitSeconds(): Int? = activeProfile.value.dailyLimit.takeIf { it > 0 }
        ?.let { it * 60 + (bonus[activeProfile.value.id + com.novaiptv.player.data.WatchLog.day(System.currentTimeMillis())] ?: 0) }

    /** True (and the "time is up" message shown) when the active profile cannot watch more today. */
    fun limitReached(): Boolean {
        val limit = limitSeconds() ?: return false
        if (watchLog.value.today() < limit) return false
        playback.stop()
        timeUp.value = true
        return true
    }

    /** A parent profile's PIN (non-kids profile with a PIN) adds 30 minutes for today. */
    fun extendWithParentPin(pin: String): Boolean {
        val parent = profiles.value.any { !it.kids && !it.isGuest && it.hasPin && it.checkPin(pin) }
        if (!parent) return false
        val key = activeProfile.value.id + com.novaiptv.player.data.WatchLog.day(System.currentTimeMillis())
        bonus[key] = (bonus[key] ?: 0) + 30 * 60
        timeUp.value = false
        return true
    }

    fun parentPinExists(): Boolean = profiles.value.any { !it.kids && !it.isGuest && it.hasPin }

    init {
        // Counts viewing time every 30 s while something plays (only when a limit or the report needs it).
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(30_000)
                val playing = playback.nowPlaying.value ?: continue
                if (!playback.player.value.isPlaying) continue
                if (activeProfile.value.dailyLimit <= 0 && !on(com.novaiptv.player.data.Feature.VIEWING_REPORT)) continue
                val title = if (playing.type == ContentType.SERIES) showOf(playing)?.name ?: playing.name else playing.name
                val log = watchLog.value.add(title, 30)
                repo.setProfileText("watch_log", log.toJson())
                limitSeconds()?.let { if (log.today() >= it) { playback.stop(); timeUp.value = true } }
            }
        }
    }

    // ---------- followed series ----------

    val followedShows: StateFlow<Map<String, Int>> = repo.profileText("followed_shows")
        .map { com.novaiptv.player.data.FollowedShows.fromJson(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Followed shows with new episodes not opened yet: name → number of new episodes. */
    val newEpisodes: StateFlow<Map<String, Int>> = repo.profileText("followed_new")
        .map { com.novaiptv.player.data.FollowedShows.fromJson(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun toggleFollow(show: Show) = viewModelScope.launch {
        val map = followedShows.value.toMutableMap()
        if (show.name in map) map.remove(show.name) else map[show.name] = withEpisodes(show).episodes.size.takeIf { it > 0 } ?: -1
        repo.setProfileText("followed_shows", com.novaiptv.player.data.FollowedShows.toJson(map))
        if (map[show.name] == -1) checkFollowedShows()
    }

    /** Opening a show clears its "new episodes" badge. */
    fun seenShow(show: Show) = viewModelScope.launch {
        if (show.name !in newEpisodes.value) return@launch
        repo.setProfileText("followed_new", com.novaiptv.player.data.FollowedShows.toJson(newEpisodes.value - show.name))
    }

    /** Counts the episodes of followed shows and tells the user about new ones (notification + badge). */
    fun checkFollowedShows() = viewModelScope.launch(Dispatchers.IO) {
        if (!on(com.novaiptv.player.data.Feature.SERIES_FOLLOW)) return@launch
        val followed = followedShows.value.ifEmpty { return@launch }
        val shows = _library.value.shows.associateBy { it.name }
        val counts = followed.keys.mapNotNull { name ->
            val show = shows[name] ?: return@mapNotNull null
            val count = if (show.infoUrl != null) runCatching {
                com.novaiptv.player.data.XtreamClient.loadEpisodes(show.infoUrl, show.name, show.group).also { list ->
                    _episodes.update { it + (show.infoUrl to list) }
                }.size
            }.getOrNull() else show.episodes.size
            count?.let { name to it }
        }.toMap()
        val fresh = com.novaiptv.player.data.FollowedShows.newEpisodes(followed, counts)
        // First count of a newly followed show: no alert.
        val updated = followed.toMutableMap().apply { counts.forEach { (n, c) -> this[n] = c } }
        repo.setProfileText("followed_shows", com.novaiptv.player.data.FollowedShows.toJson(updated))
        if (fresh.isNotEmpty()) {
            val badges = newEpisodes.value.toMutableMap().apply { fresh.forEach { (n, c) -> this[n] = (this[n] ?: 0) + c } }
            repo.setProfileText("followed_new", com.novaiptv.player.data.FollowedShows.toJson(badges))
            fresh.forEach { (name, count) -> com.novaiptv.player.remind.SeriesAlerts.notify(getApplication(), name, count) }
        }
    }

    /** Opens a show by its name (notification tap). */
    fun openShowByName(name: String) = viewModelScope.launch {
        kotlinx.coroutines.withTimeoutOrNull(60_000) { _library.first { lib -> lib.shows.any { it.name == name } } } ?: return@launch
        pendingShow = name
        navigate(Route.Series)
    }

    fun resetFeatures() = viewModelScope.launch { repo.resetFeatures(); loadExtras(false) }

    /** Bumped whenever the program guide is (re)loaded, so screens recompose. */
    private val _epgVersion = MutableStateFlow(0)
    val epgVersion: StateFlow<Int> = _epgVersion.asStateFlow()

    /** Episodes of Xtream series, loaded when a show is opened (key = show.infoUrl). */
    private val _episodes = MutableStateFlow<Map<String, List<com.novaiptv.player.data.Episode>>>(emptyMap())
    val episodes: StateFlow<Map<String, List<com.novaiptv.player.data.Episode>>> = _episodes.asStateFlow()
    private val episodeErrors = HashSet<String>()

    fun loadEpisodes(show: Show) {
        val url = show.infoUrl ?: return
        if (url in _episodes.value || url in episodeErrors) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { com.novaiptv.player.data.XtreamClient.loadEpisodes(url, show.name, show.group) }
                .onSuccess { list -> _episodes.update { it + (url to list) } }
                .onFailure { episodeErrors += url; _episodes.update { it + (url to emptyList()) } }
        }
    }

    /** The show with its episodes (loaded on demand for Xtream series). */
    fun withEpisodes(show: Show): Show =
        if (show.infoUrl == null) show else show.copy(episodes = _episodes.value[show.infoUrl].orEmpty())

    private val _tasks = MutableStateFlow<List<LoadTask>>(emptyList())
    /** Loading / caching jobs in progress, for the loading gauges. */
    val tasks: StateFlow<List<LoadTask>> = _tasks.asStateFlow()

    private fun task(id: String, label: String, fraction: Float?, detail: String) = _tasks.update { list ->
        val t = LoadTask(id, label, fraction?.coerceIn(0f, 1f), detail)
        if (list.any { it.id == id }) list.map { if (it.id == id) t else it } else list + t
    }

    private fun endTask(id: String) = _tasks.update { list -> list.filterNot { it.id == id } }

    // ---------- movie / series details from the provider ----------

    private val _info = MutableStateFlow<Map<String, com.novaiptv.player.data.MediaInfo?>>(emptyMap())
    /** Loaded details by channel key (movies) or info URL (series); null value = provider has none. */
    val info: StateFlow<Map<String, com.novaiptv.player.data.MediaInfo?>> = _info.asStateFlow()

    private fun hostOf(url: String) = runCatching { java.net.URI(url).let { "${it.host}:${it.port}" } }.getOrNull()

    /** Details are only requested from providers that were found to offer them. */
    private fun providerHasInfo(url: String): Boolean {
        if (!on(com.novaiptv.player.data.Feature.MOVIE_INFO)) return false
        val host = hostOf(url) ?: return false
        return playlists.value.any { it.hasInfo == true && hostOf(it.source) == host }
    }

    fun loadInfo(movie: Channel) = loadInfo(movie.key, movie.url) { com.novaiptv.player.data.XtreamClient.movieInfo(movie.url) }

    fun loadInfo(show: Show) {
        val url = show.infoUrl ?: return
        loadInfo(url, url) { com.novaiptv.player.data.XtreamClient.seriesInfo(url) }
    }

    private fun loadInfo(key: String, url: String, load: () -> com.novaiptv.player.data.MediaInfo?) {
        if (key in _info.value || !providerHasInfo(url)) return
        _info.update { it + (key to null) }
        viewModelScope.launch {
            val result = repo.mediaInfo(key, load)
            _info.update { it + (key to result) }
        }
    }

    private val _logoCache = MutableStateFlow(LogoCacheStatus())
    val logoCache: StateFlow<LogoCacheStatus> = _logoCache.asStateFlow()

    /** Items used for next / previous in the full-screen player. */
    var queue: List<Channel> = emptyList()
        private set

    private var extrasJob: Job? = null
    private var previewMode = false

    /** Used by screenshot tests to show sample content instead of the user's playlists. */
    @androidx.annotation.VisibleForTesting
    fun showLibraryForPreview(library: Library) {
        previewMode = true
        extrasJob?.cancel()
        _library.value = library
    }

    val bufferSeconds: StateFlow<Int> =
        repo.bufferSeconds.stateIn(viewModelScope, SharingStarted.Eagerly, com.novaiptv.player.playback.PlaybackManager.DEFAULT_BUFFER_SECONDS)

    val castSettings: StateFlow<com.novaiptv.player.playback.CastSettings> =
        repo.castSettings.stateIn(viewModelScope, SharingStarted.Eagerly, com.novaiptv.player.playback.CastSettings())

    fun updateCastSettings(change: (com.novaiptv.player.playback.CastSettings) -> com.novaiptv.player.playback.CastSettings) =
        viewModelScope.launch { repo.setCastSettings(change(castSettings.value)) }

    fun setBufferSeconds(seconds: Int) = viewModelScope.launch { repo.setBufferSeconds(seconds) }

    data class StorageInfo(val imagesBytes: Long = 0, val imagesMaxBytes: Long = 0, val dataBytes: Long = 0, val recordingsBytes: Long = 0)

    private val _storage = MutableStateFlow(StorageInfo())
    val storage: StateFlow<StorageInfo> = _storage.asStateFlow()

    /** Measures the image cache (logos, posters) and saved playlists / TV guides. */
    fun refreshStorage() = viewModelScope.launch(Dispatchers.IO) {
        val app = getApplication<Application>()
        val disk = app.imageLoader.diskCache
        val data = app.filesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        _storage.value = StorageInfo(disk?.size ?: 0, disk?.maxSize ?: 0, data, nova.recordings.totalBytes())
    }

    /** Empties the logo / poster cache; logos are downloaded again in the background. */
    fun clearImageCache() {
        extrasJob?.cancel()
        extrasJob = viewModelScope.launch(Dispatchers.IO) {
            getApplication<Application>().imageLoader.let { it.diskCache?.clear(); it.memoryCache?.clear() }
            refreshStorage().join()
            prefetchLogos()
            refreshStorage()
        }
    }

    // ---------- DNS ----------

    val dns: StateFlow<Pair<com.novaiptv.player.data.DnsChoice, String>> =
        repo.dns.stateIn(viewModelScope, SharingStarted.Eagerly, com.novaiptv.player.data.DnsChoice.SYSTEM to "")

    fun setDns(choice: com.novaiptv.player.data.DnsChoice, customUrl: String = dns.value.second) =
        viewModelScope.launch { repo.setDns(choice, customUrl.trim()) }

    data class DnsTestResult(
        val choice: com.novaiptv.player.data.DnsChoice,
        val address: String? = null,
        val dnsMs: Long? = null,
        val firstByteMs: Long? = null,
        val mbps: Double? = null,
        val error: String? = null,
    )

    private val _dnsTest = MutableStateFlow<List<DnsTestResult>>(emptyList())
    val dnsTest: StateFlow<List<DnsTestResult>> = _dnsTest.asStateFlow()
    private var dnsTestJob: Job? = null

    /**
     * Compares DNS servers on the user's own provider: name resolution time, time to the first byte
     * of a live stream and download speed over ~5 s. Playback is stopped during the test so the
     * provider's connection limit isn't exceeded.
     */
    fun runDnsTest() {
        dnsTestJob?.cancel()
        dnsTestJob = viewModelScope.launch(Dispatchers.IO) {
            val lib = _library.value
            val target = lib.live.firstOrNull()?.url ?: lib.movies.firstOrNull()?.url
                ?: playlists.value.firstOrNull { it.source.startsWith("http") }?.source
            if (target == null) {
                _dnsTest.value = listOf(DnsTestResult(com.novaiptv.player.data.DnsChoice.SYSTEM, error = tr("Add a playlist first")))
                return@launch
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) { playback.stop() }
            val host = java.net.URI(target).host
            val custom = dns.value.second
            val choices = com.novaiptv.player.data.DnsChoice.entries.filter {
                it != com.novaiptv.player.data.DnsChoice.CUSTOM || custom.isNotBlank()
            }
            _dnsTest.value = emptyList()
            try {
                choices.forEachIndexed { i, c ->
                    task("dnstest", tr("Testing DNS"), i.toFloat() / choices.size, c.label)
                    _dnsTest.update { it + measure(c, custom, host, target) }
                }
            } finally {
                endTask("dnstest")
            }
        }
    }

    private fun measure(c: com.novaiptv.player.data.DnsChoice, custom: String, host: String, url: String): DnsTestResult {
        val net = com.novaiptv.player.data.Net
        return try {
            val t0 = System.nanoTime()
            val addresses = net.dnsFor(c, custom).lookup(host)
            val dnsMs = (System.nanoTime() - t0) / 1_000_000
            val client = net.clientFor(c, custom).newBuilder()
                .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS).build()
            val request = okhttp3.Request.Builder().url(url)
                .header("User-Agent", com.novaiptv.player.data.Http.PLAYER_USER_AGENT).build()
            val t1 = System.nanoTime()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return DnsTestResult(c, addresses.firstOrNull()?.hostAddress, dnsMs,
                    error = "HTTP ${response.code}")
                val stream = response.body!!.byteStream()
                val buffer = ByteArray(64 * 1024)
                var first = -1L
                var bytes = 0L
                val start = System.nanoTime()
                while (bytes < 8_000_000 && System.nanoTime() - start < 5_000_000_000L) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    if (first < 0) first = (System.nanoTime() - t1) / 1_000_000
                    bytes += n
                }
                val seconds = (System.nanoTime() - start) / 1e9
                DnsTestResult(c, addresses.firstOrNull()?.hostAddress, dnsMs, first.takeIf { it >= 0 },
                    if (seconds > 0 && bytes > 0) bytes * 8 / seconds / 1e6 else null)
            }
        } catch (e: Exception) {
            DnsTestResult(c, error = e.message?.redactCredentials() ?: e.javaClass.simpleName)
        }
    }

    init {
        // Start on tr("Who's watching?") when asked, or when the current profile is locked by a PIN (read off the main thread).
        viewModelScope.launch {
            val ask = repo.askProfileOnStart.first()
            val id = repo.activeProfileId.first()
            val locked = repo.profiles.first().firstOrNull { it.id == id }?.hasPin == true
            if (backStack.lastOrNull() == Route.Loading) {
                backStack.clear()
                backStack.add(if (ask || locked) Route.Profiles else Route.Home)
            }
        }
        // Apply the saved DNS to every network call of the app.
        viewModelScope.launch { repo.dns.collect { (c, url) -> com.novaiptv.player.data.Net.configure(c, url) } }
        // Apply the saved buffer (and later changes) to the player.
        viewModelScope.launch { repo.bufferSeconds.collect { playback.setBufferSeconds(it) } }
        viewModelScope.launch { repo.maxQuality.collect { playback.setMaxQuality(it) } }
        viewModelScope.launch { repo.castSettings.collect { playback.castSettings = it } }
        loadAll(forceRefresh = false)
    }

    // ---------- navigation ----------

    fun navigate(route: Route) { backStack.add(route) }

    /** Side-rail destinations replace everything above Home. */
    fun navigateTop(route: Route) {
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (route != Route.Home) backStack.add(route)
    }

    /** Returns false when already on the home screen (let the system close the app). */
    fun back(): Boolean {
        if (backStack.size <= 1) return false
        val leaving = backStack.removeAt(backStack.lastIndex)
        if (leaving == Route.Player && backStack.last() !is Route.Channels) playback.stop()
        return true
    }

    // ---------- library ----------

    fun loadAll(forceRefresh: Boolean) = viewModelScope.launch {
        if (previewMode) return@launch
        _library.update { Library(it.channels, loading = true) }
        nova.logos.load()
        val lists = repo.playlists.first()
        val perPlaylist = ArrayList<List<Channel>>()
        val errors = ArrayList<String>()
        for (p in lists) {
            if (p.locked && p.id !in unlockedPlaylists.value) continue     // provider lock: hidden until unlocked
            val cached = if (forceRefresh) null else runCatching { repo.cached(p) }.getOrNull()
            val id = "playlist-${p.id}"
            if (cached == null) task(id, "Playlist “${p.name}”", 0f, tr("Connecting…"))
            val channels = cached ?: runCatching {
                repo.refresh(p) { f, d -> task(id, "Playlist “${p.name}”", f, d) }
            }.also { endTask(id) }
                .onFailure { errors += "${p.name}: ${it.message ?: it.javaClass.simpleName}" }
                .getOrNull()
            channels?.let(perPlaylist::add)
        }
        val all = if (on(com.novaiptv.player.data.Feature.MERGE_PROVIDERS)) com.novaiptv.player.data.ProviderMerge.merge(perPlaylist)
            else perPlaylist.flatten()
        val overrides = epgOverrides()
        val enriched = all.distinctBy { it.key }.map { c -> overrides[c.key]?.let { c.copy(tvgId = it) } ?: c }.map { c ->
            if ((c.type == ContentType.LIVE || c.type == ContentType.RADIO) && on(com.novaiptv.player.data.Feature.LOGO_LOOKUP)) {
                c.copy(altLogo = nova.logos.find(c))
            } else c
        }
        if (previewMode) return@launch
        val built = Library(enriched, loading = false, message = errors.takeIf { it.isNotEmpty() }?.joinToString("\n"))
        kotlinx.coroutines.withContext(Dispatchers.Default) { built.titleOfChannel; built.shows }
        _library.value = built
        loadExtras(forceRefresh)
        checkFollowedShows()
    }

    /** Program guide, logo directory refresh and logo pre-download, in the background. */
    private fun loadExtras(force: Boolean) {
        extrasJob?.cancel()
        extrasJob = viewModelScope.launch(Dispatchers.IO) {
            launch {
                val lib = _library.value
                val urls = playlists.value.flatMap { it.epgUrl?.split(',').orEmpty() }.map { it.trim() }.filter { it.isNotEmpty() }
                if (!on(com.novaiptv.player.data.Feature.EPG)) return@launch
                if (urls.isNotEmpty()) task("epg", tr("TV guide"), null, tr("Checking…"))
                // Channels without a guide id are matched with the guide by name.
                val unnamed = lib.channels.filter { it.tvgId.isNullOrBlank() && (it.type == ContentType.LIVE || it.type == ContentType.RADIO) }
                try {
                    epg.load(
                        urls, lib.channels.mapNotNull { it.tvgId }.toSet(), force,
                        wantedNames = unnamed.mapTo(HashSet()) { com.novaiptv.player.data.ProviderMerge.normName(it.name) },
                        progress = { f, d -> task("epg", tr("TV guide"), f, d) },
                        replayIds = if (on(com.novaiptv.player.data.Feature.REPLAY)) lib.live.filter { it.hasReplay }.mapNotNull { it.tvgId }.toSet() else emptySet(),
                    )
                } finally {
                    endTask("epg")
                }
                val matches = epg.nameMatches
                if (matches.isNotEmpty()) {
                    val current = _library.value
                    _library.value = Library(current.channels.map { c ->
                        if (c.tvgId.isNullOrBlank()) matches[com.novaiptv.player.data.ProviderMerge.normName(c.name)]?.let { c.copy(tvgId = it) } ?: c else c
                    }, current.loading, current.message)
                }
                _epgVersion.update { it + 1 }
            }
            if (on(com.novaiptv.player.data.Feature.LOGO_LOOKUP)) nova.logos.refreshIfStale(force)
            if (on(com.novaiptv.player.data.Feature.LOGO_CACHE)) prefetchLogos()
        }
    }

    /** Downloads every channel logo into the image disk cache so lists render instantly / offline. */
    private suspend fun prefetchLogos() = coroutineScope {
        val app = getApplication<Application>()
        val targets = _library.value.let { it.live + it.radio }.filter { it.logos.isNotEmpty() }.distinctBy { it.logos }
        _logoCache.value = LogoCacheStatus(0, targets.size)
        if (targets.isEmpty()) return@coroutineScope
        task("logos", tr("Caching channel logos"), 0f, "0 / ${targets.size}")
        val gate = Semaphore(6)
        val failed = AtomicInteger()
        try {
        targets.chunked(200).forEach { chunk ->
            chunk.map { c ->
                async {
                    gate.withPermit {
                        val ok = c.logos.any { url ->
                            val request = ImageRequest.Builder(app).data(url).size(256)
                                .memoryCachePolicy(CachePolicy.DISABLED).build()
                            app.imageLoader.execute(request) is SuccessResult
                        }
                        if (!ok) failed.incrementAndGet()
                        val st = _logoCache.updateAndGet { it.copy(done = it.done + 1, failed = failed.get()) }
                        if (st.done % 10 == 0 || st.done == st.total) {
                            task("logos", tr("Caching channel logos"), st.done.toFloat() / st.total, "${st.done} / ${st.total}")
                        }
                    }
                }
            }.awaitAll()
        }
        } finally {
            endTask("logos")
        }
    }

    fun refreshLogos() {
        extrasJob?.cancel()
        extrasJob = viewModelScope.launch(Dispatchers.IO) {
            nova.logos.refreshIfStale(force = true)
            nova.logos.load()
            prefetchLogos()
        }
    }

    fun addPlaylist(name: String, source: String, epgUrl: String? = null) = viewModelScope.launch {
        if (source.isBlank()) return@launch
        repo.addPlaylist(name.trim(), source.trim(), epgUrl)
        loadAll(forceRefresh = false).join()
    }

    /** Providers unlocked with their code for this session. */
    val unlockedPlaylists = MutableStateFlow<Set<String>>(emptySet())

    fun lockPlaylist(id: String, code: String) = viewModelScope.launch {
        repo.setPlaylistLock(id, code)
        unlockedPlaylists.update { it - id }
        loadAll(forceRefresh = false)
    }

    /** Unlocks for this session; returns false for a wrong code. */
    fun unlockPlaylist(p: Playlist, code: String): Boolean {
        if (!p.checkCode(code)) return false
        unlockedPlaylists.update { it + p.id }
        loadAll(forceRefresh = false)
        return true
    }

    fun relockPlaylist(id: String) { unlockedPlaylists.update { it - id }; loadAll(forceRefresh = false) }

    fun removePlaylistLock(p: Playlist, code: String): Boolean {
        if (!p.checkCode(code)) return false
        viewModelScope.launch { repo.setPlaylistLock(p.id, null); loadAll(forceRefresh = false) }
        return true
    }

    fun removePlaylist(id: String) = viewModelScope.launch {
        repo.removePlaylist(id)
        loadAll(forceRefresh = false)
    }

    fun toggleFavorite(channel: Channel) = viewModelScope.launch { repo.toggleFavorite(channel.key) }

    /** Channels of one section, filtered by language and by a search limited to that section. */
    fun channelsFor(section: Section, query: String = "", selected: Set<String> = languages.value): List<Channel> {
        val lib = _library.value
        val base = when (section) {
            Section.LIVE -> lib.live
            Section.RADIO -> lib.radio
            Section.FAVORITES -> favorites.value.let { fav -> lib.channels.filter { it.key in fav } }
        }
        val q = query.trim()
        return base.filter { allowed(it) && languageOk(it, selected) && (q.isEmpty() || matches(it.name, it.group, q)) }
    }

    /** Selected languages in display order; the device language when no filter is set. */
    fun preferredLanguages(selected: Set<String> = languages.value): List<String> =
        (Languages.ORDER.filter { it in selected } + selected.filter { it !in Languages.ORDER })
            .ifEmpty { listOf(java.util.Locale.getDefault().language.uppercase()) }

    fun bestVersion(t: com.novaiptv.player.data.MovieTitle, selected: Set<String> = languages.value) =
        t.best(preferredLanguages(selected))

    /** One title per film (merged versions), or one per entry when tr("Merge duplicate films") is off. */
    private fun allTitles(): List<com.novaiptv.player.data.MovieTitle> {
        val lib = _library.value
        if (on(com.novaiptv.player.data.Feature.MERGE_VERSIONS)) return lib.movieTitles
        return lib.movies.map { m ->
            com.novaiptv.player.data.MovieTitle(m.key, com.novaiptv.player.data.Titles.clean(m.name), com.novaiptv.player.data.Titles.year(m.name), listOf(m))
        }
    }

    fun titleOf(c: Channel): com.novaiptv.player.data.MovieTitle? =
        if (on(com.novaiptv.player.data.Feature.MERGE_VERSIONS)) _library.value.titleOfChannel[c.key]
        else allTitles().firstOrNull { it.key == c.key }

    /** All versions of the film this entry belongs to (just itself for live channels / episodes). */
    fun versionsOf(c: Channel): List<Channel> = titleOf(c)?.versions ?: listOf(c)

    /** Films (duplicates merged) having at least one version in the selected languages, matching [query]. */
    fun titlesFor(query: String, selected: Set<String> = languages.value): List<com.novaiptv.player.data.MovieTitle> {
        val q = query.trim()
        return allTitles().filter { t ->
            t.versions.any { allowed(it) && languageOk(it, selected) } &&
                (q.isEmpty() || t.title.contains(q, true) || t.versions.any { matches(it.name, it.group, q) })
        }
    }

    fun recentTitles(): List<com.novaiptv.player.data.MovieTitle> =
        recentMovies().mapNotNull { titleOf(it) }.distinctBy { it.key }

    fun moviesFor(query: String, selected: Set<String> = languages.value): List<Channel> {
        val q = query.trim()
        return _library.value.movies.filter { languageOk(it, selected) && (q.isEmpty() || matches(it.name, it.group, q)) }
    }

    fun showsFor(query: String, selected: Set<String> = languages.value): List<Show> {
        val q = query.trim()
        return _library.value.shows.filter { allowed(it) && languageOk(it, selected) && (q.isEmpty() || matches(it.name, it.group, q)) }
    }

    /** Languages found in a list, for the filter chips. */
    fun languagesIn(channels: List<Channel>) = Languages.available(channels.map(Languages::of))
    fun languagesInShows(shows: List<Show>) = Languages.available(shows.map(Languages::of))

    private fun matches(name: String, group: String, q: String) =
        name.contains(q, ignoreCase = true) || group.contains(q, ignoreCase = true)

    fun groupsOf(channels: List<Channel>): List<ChannelGroup> =
        channels.groupingBy { it.group }.eachCount().map { ChannelGroup(it.key, it.value) }

    // ---------- guide ----------

    /** Programmes (on air or later) whose title matches [query], on the live channels this profile may watch. */
    fun searchGuide(query: String): List<Pair<Channel, Programme>> {
        val q = com.novaiptv.player.data.ProviderMerge.normName(query)
        if (q.length < 3) return emptyList()
        val now = System.currentTimeMillis()
        val guide = epg.guide
        return _library.value.live.asSequence().filter { !it.tvgId.isNullOrBlank() && allowed(it) }
            .distinctBy { it.tvgId!!.lowercase() }
            .flatMap { c -> guide[c.tvgId!!.lowercase()].orEmpty().asSequence().filter { it.stop > now }.map { c to it } }
            .filter { (_, p) -> com.novaiptv.player.data.ProviderMerge.normName(p.title).contains(q) }
            .sortedBy { it.second.start }.take(100).toList()
    }

    fun nowOn(channel: Channel?): Programme? =
        channel?.takeIf { on(com.novaiptv.player.data.Feature.EPG) }?.let { epg.now(it.tvgId) }
    fun upNext(channel: Channel?, count: Int = 3): List<Programme> =
        channel?.takeIf { on(com.novaiptv.player.data.Feature.EPG) }?.let { epg.upcoming(it.tvgId, count) } ?: emptyList()

    // ---------- playback ----------

    /** Starts playback (shown in the preview panel) without leaving the list. */
    fun preview(channel: Channel, queue: List<Channel>) {
        if (limitReached()) return
        this.queue = queue
        if (playback.nowPlaying.value?.key != channel.key) {
            playback.play(channel)
            viewModelScope.launch { repo.setLastPlayed(channel.key) }
            remember(channel)
        }
    }

    fun openPlayer(channel: Channel, queue: List<Channel>, resume: Boolean = true) {
        if (limitReached()) return
        this.queue = queue
        val start = if (resume && channel.isVod) progress.value[channel.key]?.takeIf { it.inProgress }?.position ?: 0 else 0
        if (playback.nowPlaying.value?.key != channel.key || start > 0) playback.play(channel, start)
        viewModelScope.launch { repo.setLastPlayed(channel.key) }
        remember(channel)
        navigate(Route.Player)
    }

    /** Next episode of the series being played (the queue holds the show's episodes in order), or null. */
    fun nextEpisode(): Channel? {
        val current = playback.nowPlaying.value ?: return null
        if (current.type != ContentType.SERIES) return null
        val i = queue.indexOfFirst { it.key == current.key }
        return if (i >= 0) queue.getOrNull(i + 1) else null
    }

    /** Plays another item of the current queue (next episode), from the start. */
    fun playQueued(channel: Channel) {
        if (limitReached()) return
        playback.play(channel)
        viewModelScope.launch { repo.setLastPlayed(channel.key) }
        remember(channel)
    }

    /** Picture-in-picture: set by the activity; [pipLauncher] is null where PiP is not available. */
    val inPip = MutableStateFlow(false)
    var pipLauncher: (() -> Unit)? = null

    fun zap(step: Int) {
        val current = playback.nowPlaying.value ?: return
        if (queue.isEmpty()) return
        val index = queue.indexOfFirst { it.key == current.key }.coerceAtLeast(0)
        val next = queue[(index + step).mod(queue.size)]
        playback.play(next)
        viewModelScope.launch { repo.setLastPlayed(next.key) }
        remember(next)
    }

    fun saveProgress(channel: Channel, position: Long, duration: Long) {
        if (!channel.isVod) return
        viewModelScope.launch { repo.saveProgress(channel.key, position, duration) }
    }

    /** Most recent unfinished movie / episode, else the last live channel. */
    fun continueWatching(): Channel? {
        val lib = _library.value
        val vod = progress.value.entries.filter { it.value.inProgress }.sortedByDescending { it.value.updated }
            .firstNotNullOfOrNull { e -> lib.byKey[e.key] ?: loadedEpisode(e.key) ?: history.value.firstOrNull { it.channel.key == e.key }?.channel }
            ?: history.value.firstOrNull()?.let { lib.byKey[it.channel.key] ?: it.channel }
        return vod ?: lastPlayed.value?.let { lib.byKey[it] ?: loadedEpisode(it) }
    }

    private fun loadedEpisode(key: String): Channel? =
        _episodes.value.values.asSequence().flatten().firstOrNull { it.channel.key == key }?.channel

    // ---------- home page ----------

    val homeRecentFirst: StateFlow<Boolean> = repo.homeRecentFirst.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    fun setHomeRecentFirst(value: Boolean) = viewModelScope.launch { repo.setHomeRecentFirst(value) }

    /** Key used to mark a whole TV show as favorite. */
    fun showKey(show: Show) = show.infoUrl ?: "show:${show.name}"

    fun isFavoriteShow(show: Show, favs: Set<String> = favorites.value) =
        showKey(show) in favs || show.episodes.any { it.channel.key in favs }

    fun toggleFavoriteShow(show: Show) = viewModelScope.launch { repo.toggleFavorite(showKey(show)) }

    /** Recently watched live channels, newest first. */
    fun recentLive(): List<Channel> {
        if (!on(com.novaiptv.player.data.Feature.HISTORY)) return emptyList()
        val lib = _library.value
        return history.value.filter { it.channel.type == ContentType.LIVE }
            .mapNotNull { lib.byKey[it.channel.key] }.distinctBy { it.key }
    }

    /** Favorites first then recents (or the reverse), without duplicates, [count] items. */
    private fun <T> mix(favs: List<T>, recents: List<T>, recentFirst: Boolean, count: Int, key: (T) -> String): List<T> {
        val useFavs = if (on(com.novaiptv.player.data.Feature.FAVORITES)) favs else emptyList()
        return (if (recentFirst) recents + useFavs else useFavs + recents).distinctBy(key).take(count)
    }

    data class HomeRow<T>(val items: List<T>, val favorites: Int, val recents: Int)

    fun homeTv(recentFirst: Boolean, count: Int = 5): HomeRow<Channel> {
        val live = _library.value.live.filter(::allowed)
        val favs = favorites.value.let { f -> live.filter { it.key in f } }
        val recents = recentLive().filter(::allowed)
        var items = mix(favs, recents, recentFirst, count) { it.key }
        // Nothing yet: suggest the first channels so the row isn't empty.
        if (items.size < count) items = (items + live).distinctBy { it.key }.take(count)
        return HomeRow(items, items.count { it in favs }, items.count { it in recents })
    }

    fun homeShows(recentFirst: Boolean, count: Int = 5): HomeRow<Show> {
        val shows = _library.value.shows.filter(::allowed)
        val favs = shows.filter { isFavoriteShow(it) }
        val recents = recentShows().filter(::allowed)
        var items = mix(favs, recents, recentFirst, count) { it.name }
        if (items.size < count) items = (items + shows).distinctBy { it.name }.take(count)
        return HomeRow(items, items.count { it in favs }, items.count { it in recents })
    }

    fun homeMovies(recentFirst: Boolean, count: Int = 5): HomeRow<com.novaiptv.player.data.MovieTitle> {
        val titles = allTitles().filter { t -> t.versions.any(::allowed) }
        val favs = favorites.value.let { f -> titles.filter { t -> t.versions.any { it.key in f } } }
        val recents = recentTitles().filter { t -> t.versions.any(::allowed) }
        var items = mix(favs, recents, recentFirst, count) { it.key }
        if (items.size < count) items = (items + titles).distinctBy { it.key }.take(count)
        return HomeRow(items, items.count { it in favs }, items.count { it in recents })
    }

    /** Show to open when arriving on the TV Shows screen (from the home page). */
    var pendingShow: String? = null

    fun openShow(show: Show) {
        pendingShow = show.name
        navigate(Route.Series)
    }

    /** Plays a film: the version last watched, else the best one for the selected languages. */
    fun playTitle(t: com.novaiptv.player.data.MovieTitle) {
        val last = t.versions.filter { progress.value[it.key] != null }.maxByOrNull { progress.value[it.key]!!.updated }
        play(last ?: bestVersion(t))
    }

    // ---------- recordings ----------

    private val recorder = nova.recordings
    val recordings = recorder.items

    /** Channel for which the tr("Record") choice dialog is open. */
    private val _recordTarget = MutableStateFlow<Channel?>(null)
    val recordTarget: StateFlow<Channel?> = _recordTarget.asStateFlow()

    fun askRecord(channel: Channel?) { _recordTarget.value = channel }

    // ---- Programme reminders and the programme action dialog ----
    private val reminderStore = nova.reminders
    val reminders = reminderStore.items

    /** Programme of the guide whose actions (remind / record) are shown. */
    private val _programmeTarget = MutableStateFlow<Pair<Channel, com.novaiptv.player.data.Programme>?>(null)
    val programmeTarget: StateFlow<Pair<Channel, com.novaiptv.player.data.Programme>?> = _programmeTarget.asStateFlow()

    fun askProgramme(channel: Channel?, programme: com.novaiptv.player.data.Programme?) {
        _programmeTarget.value = if (channel != null && programme != null) channel to programme else null
    }

    fun hasReminder(channel: Channel, programme: com.novaiptv.player.data.Programme) = reminderStore.isSet(channel.key, programme.start)

    fun toggleReminder(channel: Channel, programme: com.novaiptv.player.data.Programme): Boolean =
        reminderStore.toggle(com.novaiptv.player.remind.Reminder(channel.key, channel.name, programme.title, programme.start))

    /** Opens a channel by its key (reminder notification), waiting for the playlists to be loaded. */
    fun playByKey(key: String) = viewModelScope.launch {
        val channel = kotlinx.coroutines.withTimeoutOrNull(60_000) {
            _library.first { lib -> lib.channels.any { it.key == key } }.channels.first { it.key == key }
        } ?: return@launch
        play(channel)
    }

    /** Records [channel] now: until the end of the current programme, for [minutes], or until stopped. */
    fun recordNow(channel: Channel, minutes: Int?, untilProgrammeEnd: Boolean) {
        val programme = if (untilProgrammeEnd) nowOn(channel) else null
        val end = programme?.stop ?: minutes?.let { System.currentTimeMillis() + it * 60_000L }
        recorder.recordNow(channel, programme?.title ?: channel.name, end)
        _recordTarget.value = null
    }

    /** Schedules a programme from the TV guide. */
    fun scheduleRecording(channel: Channel, programme: com.novaiptv.player.data.Programme) =
        recorder.schedule(channel, programme.title, programme.start, programme.stop)

    fun isScheduled(channel: Channel, programme: com.novaiptv.player.data.Programme) = recordings.value.any {
        it.streamUrl == channel.url && it.startMs == programme.start - com.novaiptv.player.record.RecordingManager.PRE_ROLL &&
            (it.status == com.novaiptv.player.record.RecordingStatus.SCHEDULED || it.status == com.novaiptv.player.record.RecordingStatus.RECORDING)
    }

    fun isRecording(channel: Channel) = recordings.value.any {
        it.streamUrl == channel.url && it.status == com.novaiptv.player.record.RecordingStatus.RECORDING
    }

    fun stopRecording(id: String) = recorder.stop(id)
    fun deleteRecording(id: String) = recorder.delete(id)
    fun canScheduleExactAlarms() = recorder.canScheduleExact()
    val recordingsFolder get() = recorder.folder

    fun playRecording(rec: com.novaiptv.player.record.Recording) {
        val item = rec.asChannel() ?: return
        openPlayer(item, listOf(item))
    }

    // ---------- replay ----------

    /** Programmes of [channel] between two times (from the guide). */
    fun programmes(channel: Channel, from: Long, to: Long) = epg.between(channel.tvgId, from, to)

    /** Plays a past programme (or a span of time) of a channel with replay. */
    fun playReplay(channel: Channel, startMs: Long, endMs: Long, title: String) {
        val item = com.novaiptv.player.data.Catchup.replayItem(channel, startMs, endMs, title) ?: return
        openPlayer(item, listOf(item), resume = false)
    }

    /** Restarts the programme currently on air from its beginning. */
    fun startOver(channel: Channel): Boolean {
        val programme = nowOn(channel) ?: return false
        playReplay(channel, programme.start, programme.stop, programme.title)
        return true
    }

    fun play(channel: Channel) {
        val lib = _library.value
        val queue = when (channel.type) {
            ContentType.LIVE -> lib.live.filter { it.group == channel.group }
            ContentType.RADIO -> lib.radio.filter { it.group == channel.group }
            ContentType.MOVIE -> lib.movies.filter { it.group == channel.group }
            ContentType.SERIES -> (lib.shows.map(::withEpisodes))
                .firstOrNull { s -> s.episodes.any { it.channel.key == channel.key } }
                ?.episodes?.map { it.channel } ?: listOf(channel)
        }
        openPlayer(channel, queue)
    }
}
