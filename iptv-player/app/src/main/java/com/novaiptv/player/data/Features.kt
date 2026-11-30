package com.novaiptv.player.data

import com.novaiptv.player.i18n.tr

/**
 * Optional features, all in one list in Settings → Features. [onByDefault]: the recommended set people use every day
 * is on; the rest is off until the user switches it on. A disabled feature is hidden and does no background work.
 */
enum class Feature(
    private val titleKey: String,
    private val descriptionKey: String,
    private val sectionKey: String,
    val onByDefault: Boolean,
) {
    // ---- On by default (recommended) ----
    MOVIES("Movies", "Movies section.", "Sections", true),
    SERIES("TV Shows", "TV shows section.", "Sections", true),
    FAVORITES("Favorites", "Favorites, watchlist and the star buttons.", "Sections", true),
    EPG("TV guide (EPG)", "Downloads the programme guide: now / next, progress bars, replay by programme.", "TV", true),
    REPLAY("Replay", "Watch past programmes and restart the current one on channels that offer it.", "TV", true),
    REMINDERS("Programme reminders", "A notification when a programme chosen in the guide starts.", "TV", true),
    MERGE_PROVIDERS("One list for all providers", "The same channel from several providers is shown once; if one provider fails, the next one takes over.", "TV", true),
    LIVE_PREVIEW("Live preview", "Plays the selected channel in the preview panel (otherwise opens full screen).", "TV", true),
    LOGO_LOOKUP("Missing logos lookup", "Finds missing channel logos in the iptv-org directory.", "Images", true),
    LOGO_CACHE("Logo pre-download", "Downloads all channel logos in the background for instant display.", "Images", true),
    MOVIE_INFO("Movie & series details", "Plot, cast, rating and backdrops from the provider.", "Movies & series", true),
    MERGE_VERSIONS("Merge duplicate films", "Shows one film with its language / quality versions.", "Movies & series", true),
    HISTORY("Recently watched", "Remembers the last movies and episodes.", "Movies & series", true),
    SERIES_FOLLOW("Follow series", "A Follow button on series and an alert when a new episode arrives.", "Movies & series", true),
    AUTO_NEXT("Next episode", "Plays the next episode after a 10-second countdown.", "Movies & series", true),
    LANGUAGE_FILTER("Language filter", "FR / EN / ES… chips in each section.", "Movies & series", true),
    TRACKS("Audio & subtitles", "Choose the audio language and the subtitles in the player.", "Playback", true),
    PICTURE_FORMAT("Picture format", "Fit, fill or stretch the picture.", "Playback", true),
    CHROMECAST("Chromecast", "Cast button and compatibility check.", "Playback", true),
    LOADING_PANEL("Loading gauges", "Progress panel for playlists, guide and logo downloads.", "Playback", true),

    // ---- Off by default (optional) ----
    RADIO("Radio", "Radio section.", "Sections", false),
    MULTIVIEW("Multiview", "Watch 2 or 4 channels at once (your provider must allow several connections).", "TV", false),
    RECORDINGS("Recordings", "Record live TV now or schedule recordings from the TV guide.", "TV", false),
    SLEEP_TIMER("Sleep timer", "Stops playback after 15, 30, 60 or 90 minutes.", "Playback", false),
    STILL_WATCHING("Are you still watching?", "After 3 hours without touching the remote, pauses until you confirm.", "Playback", false),
    SPEED("Playback speed", "0.5× to 2× for movies and episodes.", "Playback", false),
    NIGHT_MODE("Night mode", "Evens out the sound: dialogue louder, explosions quieter (Android 9+).", "Playback", false),
    STREAM_INFO("Stream info", "Resolution, codecs and bitrate in the player.", "Playback", false),
    PIP("Picture-in-picture", "The video keeps playing in a small window when you leave the app (phones and tablets).", "Playback", false),
    EXTERNAL_PLAYER("External player", "Open a stream in VLC, MX Player or another installed player.", "Playback", false),
    VIEWING_REPORT("Viewing report", "Time spent watching per day and most watched titles, per profile (stays on this device).", "Profiles", false),
    BUFFER_GAUGE("Buffer gauge", "Shows how much video is loaded ahead.", "Playback", false),
    VOICE_SEARCH("Voice search", "Microphone button in the search fields.", "Playback", false);

    val title: String get() = tr(titleKey)
    val description: String get() = tr(descriptionKey)
    val section: String get() = tr(sectionKey)

    companion object {
        val RECOMMENDED: List<Feature> get() = entries.filter { it.onByDefault }
        val OPTIONAL: List<Feature> get() = entries.filter { !it.onByDefault }

        /**
         * Features that are off, from what is stored: recommended ones the user switched off, plus optional
         * ones the user did not switch on.
         */
        fun disabled(switchedOff: Set<String>, switchedOn: Set<String>): Set<Feature> =
            entries.filter { if (it.onByDefault) it.name in switchedOff else it.name !in switchedOn }.toSet()
    }
}
