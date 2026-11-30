package com.novaiptv.player.ui.components

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

/** Bare video surface (our own Compose controls are drawn on top). */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(
    player: Player,
    modifier: Modifier = Modifier,
    zoom: Boolean = false,
    format: com.novaiptv.player.playback.PictureFormat = com.novaiptv.player.playback.PictureFormat.FIT,
    subtitleScale: Float = 1f,
) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                isFocusable = false
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                setKeepContentOnPlayerReset(true)
            }
        },
        update = {
            it.player = player
            it.resizeMode = when {
                zoom || format == com.novaiptv.player.playback.PictureFormat.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                format == com.novaiptv.player.playback.PictureFormat.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            it.subtitleView?.setFractionalTextSize(androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subtitleScale)
        },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}

class PlayerUiState(
    val isPlaying: Boolean,
    val buffering: Boolean,
    val position: Long,
    val duration: Long,
    val isLive: Boolean,
    /** Milliseconds of media loaded ahead of the playback position. */
    val buffered: Long,
    /** The movie / episode reached its end. */
    val ended: Boolean = false,
)

/** Observes a Player and refreshes position twice per second. */
@Composable
fun rememberPlayerUiState(player: Player): PlayerUiState {
    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    var state by remember(player) { mutableStateOf(player.playbackState) }
    var position by remember(player) { mutableLongStateOf(0L) }
    var duration by remember(player) { mutableLongStateOf(0L) }
    var live by remember(player) { mutableStateOf(false) }
    var buffered by remember(player) { mutableLongStateOf(0L) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(s: Int) { state = s }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.takeIf { it > 0 } ?: 0L
            live = player.isCurrentMediaItemLive
            buffered = player.totalBufferedDuration.coerceAtLeast(0)
            delay(500)
        }
    }
    return PlayerUiState(isPlaying, state == Player.STATE_BUFFERING, position, duration, live, buffered, state == Player.STATE_ENDED)
}

/** Keeps the screen awake while this composable is shown. */
@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
