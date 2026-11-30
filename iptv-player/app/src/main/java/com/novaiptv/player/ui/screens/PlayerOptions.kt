package com.novaiptv.player.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.media3.common.C
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.Feature
import com.novaiptv.player.i18n.tr
import com.novaiptv.player.playback.PictureFormat
import com.novaiptv.player.playback.PlayerExtras
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.Chip
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.theme.Nova
import com.novaiptv.player.ui.theme.Radius

/** True when at least one option of the player panel is switched on. */
fun AppViewModel.hasPlayerOptions(): Boolean =
    listOf(Feature.TRACKS, Feature.PICTURE_FORMAT, Feature.SPEED, Feature.SLEEP_TIMER, Feature.STREAM_INFO, Feature.NIGHT_MODE,
        Feature.EXTERNAL_PLAYER, Feature.PIP).any { on(it) }

/**
 * One "Options" panel in the player instead of many buttons: audio, subtitles and picture format
 * (essential), then speed, sleep timer, stream info, external player and picture-in-picture (bonus).
 */
@Composable
fun PlayerOptionsDialog(vm: AppViewModel, channel: Channel, onPip: (() -> Unit)?, onDismiss: () -> Unit) {
    val player by vm.playback.player.collectAsState()
    val format by vm.playback.pictureFormat.collectAsState()
    val subtitleScale by vm.playback.subtitleScale.collectAsState()
    val sleepAt by vm.playback.sleepAt.collectAsState()
    val context = LocalContext.current
    // Tracks appear a moment after the stream starts: refresh when they change.
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { tick++ }
            override fun onTrackSelectionParametersChanged(parameters: androidx.media3.common.TrackSelectionParameters) { tick++ }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    tick

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 640.dp).heightIn(max = 620.dp).clip(RoundedCornerShape(Radius.Card)).background(Nova.Surface)
                .border(1.dp, Nova.Subtle.copy(alpha = 0.4f), RoundedCornerShape(Radius.Card))
                .verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(tr("Options"), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)

            if (vm.on(Feature.TRACKS)) {
                val audio = PlayerExtras.tracks(player, C.TRACK_TYPE_AUDIO)
                if (audio.size > 1) {
                    OptionTitle(tr("Audio"))
                    ChipRow(audio.map { it.label to it.selected }) { i -> PlayerExtras.select(player, C.TRACK_TYPE_AUDIO, audio[i]); tick++ }
                }
                val text = PlayerExtras.tracks(player, C.TRACK_TYPE_TEXT)
                OptionTitle(tr("Subtitles"))
                if (text.isEmpty()) {
                    Text(tr("This stream has no subtitles."), style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
                } else {
                    val off = PlayerExtras.subtitlesAreOff(player)
                    ChipRow(listOf(tr("Off") to off) + text.map { it.label to (!off && it.selected) }) { i ->
                        if (i == 0) PlayerExtras.subtitlesOff(player) else PlayerExtras.select(player, C.TRACK_TYPE_TEXT, text[i - 1])
                        tick++
                    }
                    ChipRow(PlayerExtras.SUBTITLE_SIZES.map { tr(it.second) to (it.first == subtitleScale) }) { i ->
                        vm.playback.subtitleScale.value = PlayerExtras.SUBTITLE_SIZES[i].first
                    }
                }
            }
            if (vm.on(Feature.PICTURE_FORMAT)) {
                OptionTitle(tr("Picture format"))
                ChipRow(PictureFormat.entries.map { it.label to (it == format) }) { i -> vm.playback.pictureFormat.value = PictureFormat.entries[i] }
            }
            if (vm.on(Feature.SPEED) && channel.isVod) {
                OptionTitle(tr("Playback speed"))
                val current = vm.playback.speed
                ChipRow(PlayerExtras.SPEEDS.map { "${it}×".replace(".0×", "×") to (it == current) }) { i ->
                    vm.playback.setSpeed(PlayerExtras.SPEEDS[i]); tick++
                }
            }
            if (vm.on(Feature.NIGHT_MODE) && vm.playback.nightMode.supported) {
                OptionTitle(tr("Night mode"))
                val night = vm.playback.nightMode.enabled
                ChipRow(listOf(tr("Off") to !night, tr("On") to night)) { i -> vm.playback.setNightMode(i == 1); tick++ }
            }
            if (vm.on(Feature.SLEEP_TIMER)) {
                OptionTitle(tr("Sleep timer"))
                val left = sleepAt?.let { ((it - System.currentTimeMillis()) / 60_000).coerceAtLeast(0) + 1 }
                ChipRow(listOf(tr("Off") to (sleepAt == null)) + PlayerExtras.SLEEP_MINUTES.map { tr("{0} min", it) to false }) { i ->
                    vm.playback.setSleepMinutes(if (i == 0) null else PlayerExtras.SLEEP_MINUTES[i - 1])
                }
                if (left != null) Text(tr("Playback stops in {0} min.", left), style = MaterialTheme.typography.bodyMedium, color = Nova.Accent)
            }
            if (vm.on(Feature.STREAM_INFO)) {
                OptionTitle(tr("Stream info"))
                Text(vm.playback.streamInfo.ifEmpty { tr("Not available while casting or loading.") },
                    style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
            }
            val canOpenOutside = vm.on(Feature.EXTERNAL_PLAYER) && !channel.url.startsWith("file:")
            if (canOpenOutside || (vm.on(Feature.PIP) && onPip != null)) {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (canOpenOutside) PillButton(tr("Open in another player"), Icons.AutoMirrored.Rounded.OpenInNew,
                        { openExternally(context, channel); onDismiss() })
                    if (vm.on(Feature.PIP) && onPip != null) PillButton(tr("Picture-in-picture"), Icons.Rounded.PictureInPictureAlt,
                        { onDismiss(); onPip() })
                }
            }
            Row(Modifier.padding(top = 8.dp)) { PillButton(tr("Close"), null, onDismiss, primary = true) }
        }
    }
}

@Composable
private fun OptionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = Nova.Accent, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun ChipRow(options: List<Pair<String, Boolean>>, onSelect: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
        items(options.size) { i -> Chip(options[i].first, options[i].second) { onSelect(i) } }
    }
}

/** Opens the stream in VLC, MX Player or any app that plays video URLs. */
fun openExternally(context: Context, channel: Channel) {
    val type = if (channel.type == com.novaiptv.player.data.ContentType.RADIO) "audio/*" else "video/*"
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(channel.url), type)
        .putExtra("title", channel.name)
        .apply { channel.userAgent?.let { putExtra("User-Agent", it) } }
    try {
        context.startActivity(Intent.createChooser(intent, tr("Open in another player")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, tr("No other video player is installed."), Toast.LENGTH_SHORT).show()
    }
}

/** Opens a YouTube trailer in the YouTube app (TV or phone), or in the browser. */
fun openTrailer(context: Context, youtubeId: String) {
    val id = youtubeId.substringAfter("v=").substringAfterLast('/').take(20)
    val app = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { context.startActivity(app) } catch (e: ActivityNotFoundException) {
        try { context.startActivity(web) } catch (e2: ActivityNotFoundException) {
            Toast.makeText(context, tr("No app can play this trailer."), Toast.LENGTH_SHORT).show()
        }
    }
}
