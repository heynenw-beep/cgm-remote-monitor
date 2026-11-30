package com.novaiptv.player.data

import com.novaiptv.player.i18n.tr

/**
 * Optional features. All are on by default; each can be switched off in Settings → Features to make
 * the app lighter: a disabled feature is hidden and does no background work.
 */
enum class Feature(private val titleKey: String, private val descriptionKey: String, private val sectionKey: String) {
    MOVIES("Movies", "Movies section.", "Sections"),
    SERIES("TV Shows", "TV shows section.", "Sections"),
    RADIO("Radio", "Radio section.", "Sections"),
    FAVORITES("Favorites", "Favorites, watchlist and the star buttons.", "Sections"),
    RECORDINGS("Recordings", "Record live TV now or schedule recordings from the TV guide.", "TV"),
    REPLAY("Replay", "Watch past programmes and restart the current one on channels that offer it.", "TV"),
    EPG("TV guide (EPG)", "Downloads the programme guide: now / next, progress bars, replay by programme.", "TV"),
    LIVE_PREVIEW("Live preview", "Plays the selected channel in the preview panel (otherwise opens full screen).", "TV"),
    LOGO_LOOKUP("Missing logos lookup", "Finds missing channel logos in the iptv-org directory.", "Images"),
    LOGO_CACHE("Logo pre-download", "Downloads all channel logos in the background for instant display.", "Images"),
    MOVIE_INFO("Movie & series details", "Plot, cast, rating and backdrops from the provider.", "Movies & series"),
    MERGE_VERSIONS("Merge duplicate films", "Shows one film with its language / quality versions.", "Movies & series"),
    HISTORY("Recently watched", "Remembers the last movies and episodes.", "Movies & series"),
    LANGUAGE_FILTER("Language filter", "FR / EN / ES… chips in each section.", "Movies & series"),
    CHROMECAST("Chromecast", "Cast button and compatibility check.", "Playback"),
    VOICE_SEARCH("Voice search", "Microphone button in the search fields.", "Playback"),
    BUFFER_GAUGE("Buffer gauge", "Shows how much video is loaded ahead.", "Playback"),
    LOADING_PANEL("Loading gauges", "Progress panel for playlists, guide and logo downloads.", "Playback");

    val title: String get() = tr(titleKey)
    val description: String get() = tr(descriptionKey)
    val section: String get() = tr(sectionKey)
}
