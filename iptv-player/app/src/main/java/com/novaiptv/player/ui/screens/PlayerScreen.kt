package com.novaiptv.player.ui.screens

import com.novaiptv.player.i18n.tr

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novaiptv.player.data.ContentType
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.BufferGauge
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.data.Feature
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Replay
import com.novaiptv.player.ui.components.CastButton
import com.novaiptv.player.ui.components.ChannelLogo
import com.novaiptv.player.ui.components.CircleIconButton
import com.novaiptv.player.ui.components.KeepScreenOn
import com.novaiptv.player.ui.components.Tag
import com.novaiptv.player.ui.components.VideoSurface
import com.novaiptv.player.ui.components.formatDuration
import com.novaiptv.player.ui.components.rememberPlayerUiState
import com.novaiptv.player.ui.theme.Nova
import kotlinx.coroutines.delay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Bedtime
import com.novaiptv.player.playback.PlayerExtras

/**
 * Full-screen player.
 * Remote: OK shows the controls; with controls hidden, Up/Down (or Channel +/-) zap channels
 * and Left/Right seek 10 s in movies.
 */
@Composable
fun PlayerScreen(vm: AppViewModel) {
    val channel by vm.playback.nowPlaying.collectAsState()
    val player by vm.playback.player.collectAsState()
    val casting by vm.playback.casting.collectAsState()
    val error by vm.playback.error.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val ui = rememberPlayerUiState(player)

    var overlay by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var tunedAt by remember(channel?.key) { mutableLongStateOf(System.currentTimeMillis()) }
    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }

    var showOptions by remember { mutableStateOf(false) }
    var lastInput by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var askStillWatching by remember { mutableStateOf(false) }
    var nextCountdown by remember(channel?.key) { mutableStateOf<Int?>(null) }
    var nextCancelled by remember(channel?.key) { mutableStateOf(false) }
    val inPip by vm.inPip.collectAsState()
    val format by vm.playback.pictureFormat.collectAsState()
    val subtitleScale by vm.playback.subtitleScale.collectAsState()
    val sleepAt by vm.playback.sleepAt.collectAsState()
    val seekable = ui.duration > 0 && !ui.isLive && !casting

    fun poke() { overlay = true; interaction++; lastInput = System.currentTimeMillis() }
    fun seekBy(ms: Long) { player.seekTo((player.currentPosition + ms).coerceIn(0, maxOf(ui.duration, 0))); poke() }

    // "Are you still watching?" (bonus): pause after 3 h without any key press.
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            if (vm.on(Feature.STILL_WATCHING) && player.isPlaying &&
                System.currentTimeMillis() - lastInput > PlayerExtras.STILL_WATCHING_MS
            ) { player.pause(); askStillWatching = true }
        }
    }
    // Next episode (essential): 10-second countdown when an episode ends.
    val nextEpisode = if (channel?.type == ContentType.SERIES && vm.on(Feature.AUTO_NEXT)) vm.nextEpisode() else null
    LaunchedEffect(ui.ended, nextEpisode?.key) {
        if (ui.ended && nextEpisode != null && !casting) {
            for (s in PlayerExtras.NEXT_EPISODE_SECONDS downTo 1) {
                if (nextCancelled) break
                nextCountdown = s; delay(1000)
            }
            nextCountdown = null
            if (!nextCancelled) { nextCancelled = true; vm.playQueued(nextEpisode) }
        }
    }

    LaunchedEffect(interaction, ui.isPlaying) {
        if (ui.isPlaying) { delay(5000); overlay = false }
    }
    LaunchedEffect(overlay) {
        runCatching { if (overlay) playFocus.requestFocus() else rootFocus.requestFocus() }
    }

    // Remember where movies / episodes were stopped (every 10 s and when leaving).
    LaunchedEffect(channel?.key, casting) {
        while (true) {
            delay(10_000)
            channel?.let { vm.saveProgress(it, player.currentPosition, player.duration) }
        }
    }
    DisposableEffect(channel?.key) {
        val current = channel
        onDispose { current?.let { vm.saveProgress(it, player.currentPosition, player.duration) } }
    }
    vm.epgVersion.collectAsState().value
    vm.disabledFeatures.collectAsState().value
    // A replay or a recording has no "now on air" programme.
    val programme = channel?.takeIf { it.replayOf == null && !it.url.startsWith("file:") }?.let { vm.nowOn(it) }

    KeepScreenOn()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                lastInput = System.currentTimeMillis()
                val code = e.nativeKeyEvent.keyCode
                when {
                    code == KeyEvent.KEYCODE_CHANNEL_UP -> { vm.zap(-1); poke(); true }
                    code == KeyEvent.KEYCODE_CHANNEL_DOWN -> { vm.zap(1); poke(); true }
                    code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { vm.playback.togglePause(); poke(); true }
                    overlay -> { interaction++; false }   // let D-pad move between buttons
                    code == KeyEvent.KEYCODE_DPAD_UP -> { vm.zap(-1); poke(); true }
                    code == KeyEvent.KEYCODE_DPAD_DOWN -> { vm.zap(1); poke(); true }
                    code == KeyEvent.KEYCODE_DPAD_LEFT && seekable -> { seekBy(-10_000); true }
                    code == KeyEvent.KEYCODE_DPAD_RIGHT && seekable -> { seekBy(10_000); true }
                    code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER -> { poke(); true }
                    else -> false
                }
            }
            .clickable(remember { MutableInteractionSource() }, indication = null) { if (overlay) overlay = false else poke() },
    ) {
        if (casting) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                channel?.let { ChannelLogo(it, Modifier.size(200.dp, 130.dp)) }
                Spacer(Modifier.height(16.dp))
                Text("Casting to ${vm.playback.castDeviceName ?: tr("your TV")}", style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
            }
        } else {
            if (channel?.type == ContentType.RADIO) {
                channel?.let { ChannelLogo(it, Modifier.align(Alignment.Center).size(300.dp, 200.dp)) }
            }
            VideoSurface(player, Modifier.fillMaxSize(), format = format, subtitleScale = subtitleScale)
        }

        if (ui.buffering && !casting) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Nova.Accent)
            Spacer(Modifier.height(14.dp))
            BufferGauge(ui.buffered, maxOf(vm.playback.bufferSeconds * 1000L, 1_000L),
                Modifier.background(Color.Black.copy(alpha = 0.6f), MaterialTheme.shapes.small).padding(horizontal = 12.dp, vertical = 8.dp))
        }
        error?.let {
            Text(
                it, color = Nova.Foreground, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Center).background(Nova.Live.copy(alpha = 0.85f), MaterialTheme.shapes.medium).padding(16.dp),
            )
        }

        AnimatedVisibility(overlay && !inPip, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.25f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f)),
                    ),
                )
                Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back"), { vm.back() }, size = 48.dp)
                    Spacer(Modifier.weight(1f))
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val ch0 = channel
                    val isLiveTv = ch0 != null && ch0.type == com.novaiptv.player.data.ContentType.LIVE && ch0.replayOf == null &&
                        !ch0.url.startsWith("file:")
                    if (isLiveTv && vm.on(Feature.REPLAY) && ch0!!.hasReplay) {
                        if (programme != null) {
                            PillButton(tr("Start over"), Icons.Rounded.Replay, { vm.startOver(ch0); poke() })
                            Spacer(Modifier.width(12.dp))
                        }
                        CircleIconButton(Icons.Rounded.History, tr("Replay: past programmes"),
                            { vm.navigate(com.novaiptv.player.ui.Route.Replay(ch0.key)) }, size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                    }
                    if (isLiveTv && vm.on(Feature.RECORDINGS)) {
                        val recording = vm.recordings.collectAsState().value.let { vm.isRecording(ch0!!) }
                        CircleIconButton(Icons.Rounded.FiberManualRecord, if (recording) tr("Recording…") else tr("Record"),
                            { vm.askRecord(ch0) }, size = 48.dp, tint = Nova.Live,
                            color = if (recording) Nova.Live.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.12f))
                        Spacer(Modifier.width(12.dp))
                    }
                    if (sleepAt != null && vm.on(Feature.SLEEP_TIMER)) {
                        val left = ((sleepAt!! - System.currentTimeMillis()) / 60_000).coerceAtLeast(0) + 1
                        androidx.compose.material3.Icon(Icons.Rounded.Bedtime, null, tint = Nova.Accent, modifier = Modifier.size(20.dp))
                        Text(" " + tr("{0} min", left), style = MaterialTheme.typography.labelLarge, color = Nova.Accent)
                        Spacer(Modifier.width(16.dp))
                    }
                    if (isLiveTv && vm.on(Feature.MULTIVIEW)) {
                        CircleIconButton(Icons.Rounded.GridView, tr("Multiview"), { vm.openMultiview(ch0) }, size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                    }
                    if (!casting && ch0 != null && vm.hasPlayerOptions()) {
                        CircleIconButton(Icons.Rounded.Tune, tr("Options"), { showOptions = true }, size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                    }
                    CircleIconButton(androidx.compose.material.icons.Icons.Rounded.ScreenShare, tr("Mirror the screen to a TV"),
                        { mirrorScreen(vm, context) }, size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    if (vm.playback.castSupported && vm.on(Feature.CHROMECAST)) CastButton(size = 48.dp)
                }

                val ch = channel
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 48.dp, vertical = 32.dp)) {
                    if (ch != null) {
                        when {
                            ch.replayOf != null -> Tag("Replay", Nova.Accent, Nova.OnAccent)
                            ch.url.startsWith("file:") -> Tag(tr("Recording"), Nova.CardHigh, Nova.Foreground)
                            !ch.isVod -> Tag("Live", Nova.Live)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(programme?.title ?: ch.replayOf ?: ch.name, style = MaterialTheme.typography.headlineMedium, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (programme != null) ch.name else ch.group, style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground, maxLines = 1)
                        programme?.description?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(0.6f).padding(top = 4.dp))
                        }
                    }
                    if (!casting && vm.on(Feature.STREAM_INFO)) {
                        vm.playback.streamInfo.takeIf { it.isNotEmpty() }?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium, color = Nova.Subtle, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    if (!casting && vm.on(Feature.BUFFER_GAUGE)) {
                        Spacer(Modifier.height(8.dp))
                        BufferGauge(ui.buffered, vm.playback.bufferTargetMs)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (ui.duration > 0 && !ui.isLive && !casting) {
                        Slider(
                            value = (ui.position.toFloat() / ui.duration).coerceIn(0f, 1f),
                            onValueChange = { player.seekTo((it * ui.duration).toLong()); interaction++ },
                            colors = SliderDefaults.colors(thumbColor = Nova.Accent, activeTrackColor = Nova.Accent, inactiveTrackColor = Nova.Subtle),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val elapsed = if (ui.duration > 0 && !ui.isLive) ui.position else System.currentTimeMillis() - tunedAt
                        Text(formatDuration(elapsed), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
                        if (ui.duration > 0 && !ui.isLive) {
                            Text(" / " + formatDuration(ui.duration), style = MaterialTheme.typography.titleMedium, color = Nova.MutedForeground)
                        }
                        Spacer(Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (seekable) CircleIconButton(Icons.Rounded.Replay10, tr("Back 10 seconds"), { seekBy(-10_000) }, size = 52.dp, color = Color.White.copy(alpha = 0.12f))
                            else CircleIconButton(Icons.Rounded.SkipPrevious, tr("Previous channel"), { vm.zap(-1); poke() }, size = 52.dp, color = Color.White.copy(alpha = 0.12f))
                            CircleIconButton(
                                if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (ui.isPlaying) "Pause" else tr("Play"),
                                { vm.playback.togglePause(); poke() },
                                modifier = Modifier.focusRequester(playFocus), size = 72.dp, color = Color.White.copy(alpha = 0.2f),
                            )
                            if (seekable) CircleIconButton(Icons.Rounded.Forward10, tr("Forward 10 seconds"), { seekBy(10_000) }, size = 52.dp, color = Color.White.copy(alpha = 0.12f))
                            else CircleIconButton(Icons.Rounded.SkipNext, tr("Next channel"), { vm.zap(1); poke() }, size = 52.dp, color = Color.White.copy(alpha = 0.12f))
                        }
                        Spacer(Modifier.weight(1f))
                        if (ch != null && vm.on(Feature.FAVORITES) && ch.replayOf == null) {
                            val fav = ch.key in favorites
                            CircleIconButton(
                                if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                if (fav) tr("Remove from favorites") else tr("Add to favorites"),
                                { vm.toggleFavorite(ch); poke() }, size = 52.dp, tint = Nova.Star, color = Color.White.copy(alpha = 0.12f),
                            )
                        }
                    }
                }
            }
        }
        // Next episode countdown.
        if (nextCountdown != null && nextEpisode != null && !inPip) {
            Column(
                Modifier.align(Alignment.BottomEnd).padding(40.dp).background(Nova.Surface.copy(alpha = 0.95f), MaterialTheme.shapes.large)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tr("Next episode in {0} s", nextCountdown!!), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
                Text(nextEpisode.name, style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.width(320.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val now = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { now.requestFocus() } }
                    PillButton(tr("Play now"), Icons.Rounded.SkipNext, { nextCancelled = true; nextCountdown = null; vm.playQueued(nextEpisode) },
                        Modifier.focusRequester(now), primary = true)
                    PillButton(tr("Cancel"), null, { nextCancelled = true; nextCountdown = null })
                }
            }
        }
        if (askStillWatching) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { askStillWatching = false; lastInput = System.currentTimeMillis(); player.play() }) {
                Column(
                    Modifier.background(Nova.Surface, MaterialTheme.shapes.large).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(tr("Are you still watching?"), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
                    Text(tr("Playback was paused to save data."), style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val yes = remember { FocusRequester() }
                        LaunchedEffect(Unit) { runCatching { yes.requestFocus() } }
                        PillButton(tr("Continue watching"), Icons.Rounded.PlayArrow,
                            { askStillWatching = false; lastInput = System.currentTimeMillis(); player.play() }, Modifier.focusRequester(yes), primary = true)
                        PillButton(tr("Back"), null, { askStillWatching = false; vm.back() })
                    }
                }
            }
        }
        if (showOptions) channel?.let { ch ->
            PlayerOptionsDialog(vm, ch, vm.pipLauncher, onDismiss = { showOptions = false; poke() })
        }
    }
}
