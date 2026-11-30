package com.novaiptv.player.playback

import com.novaiptv.player.i18n.tr

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.google.android.gms.cast.framework.CastContext
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.ContentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the local ExoPlayer and, when Google Play services are present, a CastPlayer.
 * When a Cast session starts the current stream moves to the TV; when it ends it comes back.
 */
@OptIn(UnstableApi::class)
class PlaybackManager(private val context: Context) : SessionAvailabilityListener {

    /** Seconds of video loaded before playback starts / resumes (user setting, 0–60). */
    var bufferSeconds: Int = DEFAULT_BUFFER_SECONDS
        private set

    /** Seconds ExoPlayer tries to keep loaded ahead while playing (shown as the buffer gauge's full scale). */
    val bufferTargetMs: Long get() = targetBufferMs(bufferSeconds).toLong()

    var exoPlayer: ExoPlayer = buildExoPlayer(bufferSeconds)
        private set

    private fun buildExoPlayer(seconds: Int): ExoPlayer {
        val startMs = seconds * 1000
        val target = targetBufferMs(seconds)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ target,
                /* maxBufferMs = */ target + 30_000,
                /* bufferForPlaybackMs = */ startMs,
                /* bufferForPlaybackAfterRebufferMs = */ maxOf(startMs, 1_000),
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        return ExoPlayer.Builder(context).setLoadControl(loadControl).build().apply {
            playWhenReady = true
            applyMaxQuality(this)
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) = handleLocalError(error)
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) _error.value = null
                }
                override fun onAudioSessionIdChanged(audioSessionId: Int) { nightMode.apply(audioSessionId) }
            })
        }
    }

    /**
     * Changes the buffer. ExoPlayer's buffer sizes are fixed when it is created, so the local player
     * is rebuilt and the current stream restarted (at the same position for movies).
     */
    fun setBufferSeconds(seconds: Int) {
        val s = seconds.coerceIn(0, 60)
        if (s == bufferSeconds) return
        bufferSeconds = s
        val old = exoPlayer
        val wasActive = _player.value === old
        val channel = _nowPlaying.value
        val position = if (channel?.isVod == true) old.currentPosition.coerceAtLeast(0) else 0L
        val restart = wasActive && channel != null && old.playbackState != Player.STATE_IDLE
        exoPlayer = buildExoPlayer(s)
        if (wasActive) { _player.value = exoPlayer; syncSession() }
        old.release()
        if (restart) play(channel!!, position)
    }

    private val castContext: CastContext? =
        runCatching { @Suppress("DEPRECATION") CastContext.getSharedInstance(context) }.getOrNull()

    private val castPlayer: CastPlayer? = castContext?.let { ctx ->
        CastPlayer(ctx).also { it.setSessionAvailabilityListener(this) }
    }

    /** True when the device can cast (Google Play services available). */
    val castSupported: Boolean get() = castPlayer != null

    /** System media session (media keys, Assistant, "now playing", background radio). */
    val session: androidx.media3.session.MediaSession by lazy {
        androidx.media3.session.MediaSession.Builder(context, _player.value)
            .setSessionActivity(
                android.app.PendingIntent.getActivity(
                    context, 0,
                    android.content.Intent(context, com.novaiptv.player.MainActivity::class.java),
                    android.app.PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
    }

    private fun syncSession() {
        if (sessionStarted) runCatching { session.player = _player.value }
    }

    private var sessionStarted = false

    /** Starts the media service the first time something plays (the app is in the foreground then). */
    private fun ensureService() {
        if (sessionStarted) return
        sessionStarted = true
        session
        runCatching { context.startService(android.content.Intent(context, PlaybackService::class.java)) }
    }

    private val _player = MutableStateFlow<Player>(
        if (castPlayer?.isCastSessionAvailable == true) castPlayer else exoPlayer,
    )
    val player: StateFlow<Player> = _player.asStateFlow()

    private val _casting = MutableStateFlow(_player.value === castPlayer)
    val casting: StateFlow<Boolean> = _casting.asStateFlow()

    private val _nowPlaying = MutableStateFlow<Channel?>(null)
    val nowPlaying: StateFlow<Channel?> = _nowPlaying.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var triedHlsFallback = false

    // ---------- Chromecast compatibility ----------

    var castSettings = CastSettings()

    /** A video that probably won't play on the Chromecast, waiting for the user's choice. */
    data class CastWarning(val channel: Channel, val position: Long, val device: String, val issues: List<CastIssue>) {
        val blocking get() = issues.any { it.blocking }
    }

    enum class CastChoice { CAST_ANYWAY, TRY_HLS, PLAY_HERE, CANCEL }

    private val _castWarning = MutableStateFlow<CastWarning?>(null)
    val castWarning: StateFlow<CastWarning?> = _castWarning.asStateFlow()

    private val _castChecking = MutableStateFlow<Channel?>(null)
    /** The item whose format is being checked before casting (for a "checking…" indicator). */
    val castChecking: StateFlow<Channel?> = _castChecking.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var checkJob: Job? = null
    /** Tracks of what was playing locally just before a cast session started. */
    private var lastLocalTracks: Pair<String, MediaTracks?>? = null
    private var pendingLocalStart: Long? = null

    private fun checkThenCast(channel: Channel, start: Long) {
        checkJob?.cancel()
        _castWarning.value = null
        _castChecking.value = channel
        checkJob = scope.launch {
            val device = castContext?.sessionManager?.currentCastSession?.castDevice
            val local = lastLocalTracks?.takeIf { it.first == channel.key }?.second
            val tracks = local ?: if (channel.isVod) withContext(Dispatchers.IO) {
                withTimeoutOrNull(12_000) {
                    runInterruptible {
                        CastCompat.probe(urlOf(channel), buildMap {
                            put("User-Agent", channel.userAgent ?: com.novaiptv.player.data.Http.PLAYER_USER_AGENT)
                            channel.referrer?.let { put("Referer", it) }
                        })
                    }
                }
            } else null
            val issues = CastCompat.issues(
                tracks ?: CastCompat.fromName(channel.name),
                device?.modelName,
                device?.hasCapability(com.google.android.gms.cast.CastDevice.CAPABILITY_VIDEO_OUT) ?: true,
                castSettings,
            )
            _castChecking.value = null
            if (issues.isEmpty()) castNow(channel, start)
            else _castWarning.value = CastWarning(channel, start, device?.friendlyName ?: "Chromecast", issues)
        }
    }

    private fun castNow(channel: Channel, start: Long, forceHls: Boolean = false) {
        val cp = castPlayer ?: return
        if (_player.value !== cp) return
        cp.setMediaItem(castMediaItem(channel, forceHls), start)
        cp.playWhenReady = true
        cp.prepare()
    }

    fun resolveCastWarning(choice: CastChoice) {
        val w = _castWarning.value ?: return
        _castWarning.value = null
        when (choice) {
            CastChoice.CAST_ANYWAY -> castNow(w.channel, w.position)
            CastChoice.TRY_HLS -> castNow(w.channel, w.position, forceHls = true)
            CastChoice.PLAY_HERE -> {
                // End the Cast session; playback then continues on this device.
                _nowPlaying.value = w.channel
                pendingLocalStart = w.position
                castContext?.sessionManager?.endCurrentSession(true)
            }
            CastChoice.CANCEL -> Unit
        }
    }

    /** Ends the Cast session; playback continues on this device. */
    fun stopCasting() {
        if (_player.value === castPlayer) castContext?.sessionManager?.endCurrentSession(true)
    }

    val castDeviceName: String?
        get() = castContext?.sessionManager?.currentCastSession?.castDevice?.friendlyName

    /** Night mode (sound compression), from the player options. */
    val nightMode = NightMode()

    fun setNightMode(on: Boolean) = nightMode.set(on, exoPlayer.audioSessionId)

    /** Maximum video height (0 = automatic), from Settings → Quality. */
    var maxQuality: Int = 0
        private set

    fun setMaxQuality(height: Int) {
        maxQuality = height
        applyMaxQuality(exoPlayer)
    }

    private fun applyMaxQuality(p: Player) {
        val b = p.trackSelectionParameters.buildUpon()
        p.trackSelectionParameters = (if (maxQuality > 0) b.setMaxVideoSize(Int.MAX_VALUE, maxQuality) else b.clearVideoSizeConstraints()).build()
    }

    /** Picture format and subtitle size chosen in the player options (kept for the session). */
    val pictureFormat = kotlinx.coroutines.flow.MutableStateFlow(PictureFormat.FIT)
    val subtitleScale = kotlinx.coroutines.flow.MutableStateFlow(1f)

    /** Time at which the sleep timer stops playback, or null. */
    val sleepAt = kotlinx.coroutines.flow.MutableStateFlow<Long?>(null)

    fun setSleepMinutes(minutes: Int?) {
        sleepAt.value = minutes?.let { System.currentTimeMillis() + it * 60_000L }
    }

    /** Playback speed (movies and episodes); live channels always play at 1×. */
    fun setSpeed(speed: Float) {
        _player.value.setPlaybackSpeed(speed)
    }

    val speed: Float get() = _player.value.playbackParameters.speed

    /** Resolution, codecs and bitrate of what is playing locally, or "" when casting / unknown. */
    val streamInfo: String
        get() = if (_player.value !== exoPlayer) "" else PlayerExtras.streamInfo(exoPlayer.videoFormat, exoPlayer.audioFormat)

    /** Real links of portal channels (Stalker), asked just before playing because they expire. */
    private val resolved = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun urlOf(channel: Channel): String = resolved[channel.url] ?: channel.url

    fun play(channel: Channel, startPositionMs: Long = 0) {
        alternative = 0
        if (channel.alternatives.isNotEmpty() && !com.novaiptv.player.data.StalkerClient.needsResolve(channel.url)) resolved.remove(channel.url)
        if (com.novaiptv.player.data.StalkerClient.needsResolve(channel.url)) {
            ensureService()
            _nowPlaying.value = channel
            _error.value = null
            scope.launch {
                val link = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    runCatching { com.novaiptv.player.data.StalkerClient.resolve(channel.url) }
                }
                if (_nowPlaying.value?.key != channel.key) return@launch
                link.onSuccess { resolved[channel.url] = it; playResolved(channel, startPositionMs) }
                    .onFailure { _error.value = it.message ?: it.javaClass.simpleName }
            }
            return
        }
        playResolved(channel, startPositionMs)
    }

    /** Merged list: index of the backup provider being tried (0 = the channel's own stream). */
    private var alternative = 0

    private fun playResolved(channel: Channel, startPositionMs: Long) {
        ensureService()
        if (channel.isVod.not()) runCatching { _player.value.setPlaybackSpeed(1f) }
        _nowPlaying.value = channel
        _error.value = null
        triedHlsFallback = false
        val target = _player.value
        if (target === castPlayer) {
            if (castSettings.checkBeforeCast && channel.type != ContentType.RADIO) checkThenCast(channel, startPositionMs)
            else castNow(channel, startPositionMs)
        } else {
            startLocal(channel, mimeFor(urlOf(channel)), startPositionMs)
        }
    }

    fun togglePause() {
        val p = _player.value
        if (p.isPlaying) p.pause() else {
            if (p.playbackState == Player.STATE_IDLE) _nowPlaying.value?.let { play(it) } else p.play()
        }
    }

    fun stop() {
        _player.value.stop()
        _nowPlaying.value = null
    }

    /** Called when the app goes to background. Casting and radio keep playing; video pauses. */
    fun onBackground() {
        if (_player.value === exoPlayer && _nowPlaying.value?.type != ContentType.RADIO) exoPlayer.pause()
    }

    fun release() {
        if (sessionStarted) runCatching { session.release() }
        castPlayer?.setSessionAvailabilityListener(null)
        castPlayer?.release()
        exoPlayer.release()
    }

    override fun onCastSessionAvailable() = switchTo(castPlayer!!)

    override fun onCastSessionUnavailable() = switchTo(exoPlayer)

    private fun switchTo(target: Player) {
        val previous = _player.value
        if (previous === target) return
        val channel = _nowPlaying.value
        val position = pendingLocalStart?.takeIf { target === exoPlayer }
            ?: if (channel?.isVod == true) previous.currentPosition.coerceAtLeast(0) else 0L
        pendingLocalStart = null
        if (previous === exoPlayer && channel != null) {
            lastLocalTracks = channel.key to CastCompat.fromFormats(exoPlayer.videoFormat, exoPlayer.audioFormat)
        }
        checkJob?.cancel()
        _castChecking.value = null
        _castWarning.value = null
        previous.stop()
        previous.clearMediaItems()
        _player.value = target
        _casting.value = target === castPlayer
        syncSession()
        channel?.let { play(it, position) }
    }

    /** Media source with the channel's user agent / referrer over the app-wide OkHttp client (DNS setting). */
    fun mediaSource(channel: Channel, url: String = urlOf(channel), mimeType: String? = mimeFor(url)): androidx.media3.exoplayer.source.MediaSource {
        val http = OkHttpDataSource.Factory(com.novaiptv.player.data.Net.callFactory)
            .setUserAgent(channel.userAgent ?: com.novaiptv.player.data.Http.PLAYER_USER_AGENT)
        channel.referrer?.let { http.setDefaultRequestProperties(mapOf("Referer" to it)) }
        val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http))
        return factory.createMediaSource(MediaItem.Builder().setUri(url).setMimeType(mimeType).build())
    }

    private fun startLocal(channel: Channel, mimeType: String?, startPositionMs: Long) {
        // OkHttp with the app-wide client: the DNS chosen in Settings is used for streams too.
        val http = OkHttpDataSource.Factory(com.novaiptv.player.data.Net.callFactory)
            .setUserAgent(channel.userAgent ?: com.novaiptv.player.data.Http.PLAYER_USER_AGENT)
        channel.referrer?.let { http.setDefaultRequestProperties(mapOf("Referer" to it)) }
        val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http))
        val source = factory.createMediaSource(baseItem(channel, mimeType))
        exoPlayer.setMediaSource(source, startPositionMs)
        exoPlayer.prepare()
        exoPlayer.play()
    }

    private fun handleLocalError(error: PlaybackException) {
        val channel = _nowPlaying.value
        // Merged list: this provider fails, switch to the same channel from the next provider.
        if (channel != null && alternative < channel.alternatives.size && !channel.isVod) {
            val backup = channel.alternatives[alternative++]
            _error.value = tr("This provider does not answer: switching to another one…")
            scope.launch {
                val link = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    runCatching { com.novaiptv.player.data.StalkerClient.resolve(backup.url) }.getOrNull()
                }
                if (_nowPlaying.value?.key != channel.key || link == null) return@launch
                resolved[channel.url] = link
                triedHlsFallback = false
                if (_player.value === exoPlayer) startLocal(channel.copy(userAgent = backup.userAgent, referrer = backup.referrer), mimeFor(link), 0)
            }
            return
        }
        // Many IPTV servers serve HLS from URLs without a .m3u8 extension: retry once as HLS.
        if (channel != null && !triedHlsFallback && mimeFor(urlOf(channel)) == null &&
            error.errorCode in HLS_RETRY_CODES
        ) {
            triedHlsFallback = true
            startLocal(channel, MimeTypes.APPLICATION_M3U8, 0)
            return
        }
        _error.value = when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Network error: cannot reach the stream"
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "The server refused the stream (check your subscription)"
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED -> "This stream format is not supported"
            else -> "Playback error: ${error.errorCodeName}"
        }
    }

    private fun baseItem(channel: Channel, mimeType: String?): MediaItem =
        MediaItem.Builder()
            .setUri(urlOf(channel))
            .setMimeType(mimeType)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(channel.name)
                    .setSubtitle(channel.group)
                    .setArtworkUri(channel.logo?.let(Uri::parse))
                    .build(),
            )
            .apply {
                if (!channel.isVod && channel.type != ContentType.RADIO) {
                    setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(C.TIME_UNSET).build())
                }
            }
            .build()

    /** Chromecast receivers cannot play raw MPEG-TS, so Xtream-style /live/…/id.ts URLs are asked for as HLS. */
    /**
     * Item sent to the Chromecast. Chromecast can't play raw MPEG-TS, so Xtream-style live links
     * are asked for as HLS (.m3u8); movies / episodes too when the user enabled it (or chose "Try HLS").
     */
    private fun castMediaItem(channel: Channel, forceHls: Boolean = false): MediaItem {
        val (url, mime) = castUrl(urlOf(channel), castSettings, forceHls)
        val fallback = if (channel.type == ContentType.RADIO) MimeTypes.AUDIO_MPEG else MimeTypes.APPLICATION_M3U8
        return baseItem(channel.copy(url = url), mime ?: fallback)
    }

    companion object {
        private val HLS_RETRY_CODES = setOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        )

        const val DEFAULT_BUFFER_SECONDS = 5

        /** URL and MIME type sent to the Chromecast for a stream URL. */
        fun castUrl(original: String, settings: CastSettings, forceHls: Boolean = false): Pair<String, String?> {
            val mime = mimeFor(original)
            val vod = original.contains("/movie/") || original.contains("/series/")
            val asHls = (mime == MimeTypes.VIDEO_MP2T && original.contains("/live/") && settings.liveAsHls) ||
                (vod && (forceHls || settings.vodAsHls))
            if (!asHls) return original to mime
            return original.replace(Regex("""\.[A-Za-z0-9]{2,4}(\?|$)"""), ".m3u8$1") to MimeTypes.APPLICATION_M3U8
        }

        /** Keep at least 15 s (or the chosen start buffer) loaded ahead. */
        fun targetBufferMs(seconds: Int) = maxOf(15_000, seconds * 1000)

        fun mimeFor(url: String): String? {
            val path = url.substringBefore('?').substringBefore('#').lowercase()
            return when {
                path.endsWith(".m3u8") || path.endsWith(".m3u") -> MimeTypes.APPLICATION_M3U8
                path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
                path.endsWith(".mp4") || path.endsWith(".m4v") -> MimeTypes.VIDEO_MP4
                path.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
                path.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
                path.endsWith(".ts") -> MimeTypes.VIDEO_MP2T
                path.endsWith(".mp3") -> MimeTypes.AUDIO_MPEG
                path.endsWith(".aac") -> MimeTypes.AUDIO_AAC
                path.endsWith(".ogg") || path.endsWith(".opus") -> MimeTypes.AUDIO_OGG
                else -> null
            }
        }
    }
}
