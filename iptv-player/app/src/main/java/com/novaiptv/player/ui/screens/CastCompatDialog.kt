package com.novaiptv.player.ui.screens

import com.novaiptv.player.i18n.tr

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.ui.platform.LocalContext
import com.novaiptv.player.data.Versions
import com.novaiptv.player.ui.Route
import com.novaiptv.player.ui.components.Chip
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.novaiptv.player.playback.PlaybackManager.CastChoice
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.theme.Nova

/**
 * Shown when a movie / episode probably won't play on the Chromecast (e.g. HEVC on a Chromecast
 * that can't decode it → sound with a black screen), plus a small "checking" card while the
 * format is being read.
 */
@Composable
fun CastCompatDialog(vm: AppViewModel) {
    val checking by vm.playback.castChecking.collectAsState()
    val warning by vm.playback.castWarning.collectAsState()

    checking?.let { ch ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.padding(top = 24.dp).width(380.dp).clip(RoundedCornerShape(14.dp))
                    .background(Nova.Rail.copy(alpha = 0.97f)).border(1.dp, Nova.Subtle.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Cast, null, tint = Nova.Accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(tr("Checking the video format for Chromecast…"), style = MaterialTheme.typography.labelLarge, color = Nova.Foreground)
                }
                Spacer(Modifier.height(4.dp))
                Text(ch.name, style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = Nova.Accent, trackColor = Nova.Subtle.copy(alpha = 0.5f))
            }
        }
    }

    val context = LocalContext.current
    val w = warning ?: return
    val first = remember(w) { FocusRequester() }
    LaunchedEffect(w) { runCatching { first.requestFocus() } }
    Dialog(onDismissRequest = { vm.playback.resolveCastWarning(CastChoice.CANCEL) }) {
        Column(
            Modifier.widthIn(max = 620.dp).clip(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card)).background(Nova.Surface)
                .border(1.dp, Nova.Subtle.copy(alpha = 0.4f), RoundedCornerShape(18.dp)).padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warning, null, tint = if (w.blocking) Nova.Live else Nova.Star, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    if (w.blocking) tr("This video won't play correctly on “{0}”", w.device) else tr("Casting to “{0}”: possible problem", w.device),
                    style = MaterialTheme.typography.titleLarge, color = Nova.Foreground,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(w.channel.name, style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(14.dp))
            w.issues.forEach {
                Row(Modifier.padding(bottom = 8.dp)) {
                    Text("•  ", color = if (it.blocking) Nova.Live else Nova.Star, style = MaterialTheme.typography.bodyLarge)
                    Text(it.message, style = MaterialTheme.typography.bodyLarge, color = Nova.Foreground)
                }
            }
            // Other versions of the same film (another language / quality may use a codec the Chromecast reads).
            val others = remember(w) {
                vm.versionsOf(w.channel).filter { it.key != w.channel.key }
                    .sortedBy { if (Versions.codec(it) == "HEVC") 1 else 0 }
            }
            if (others.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(tr("Other versions of this film"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                    items(others, key = { it.key }) { v ->
                        Chip(tr("Cast ") + Versions.label(v), false) {
                            vm.playback.resolveCastWarning(CastChoice.CANCEL)
                            vm.preview(v, vm.queue)   // goes through the format check again
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(tr("Play on this device"), Icons.Rounded.PhoneAndroid,
                        { vm.playback.resolveCastWarning(CastChoice.PLAY_HERE) }, Modifier.focusRequester(first), primary = true)
                    PillButton(tr("Try HLS version"), Icons.Rounded.Sync, { vm.playback.resolveCastWarning(CastChoice.TRY_HLS) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(tr("Mirror the screen"), Icons.Rounded.ScreenShare, { mirrorScreen(vm, context) })
                    PillButton(tr("Cast anyway"), Icons.Rounded.Cast, { vm.playback.resolveCastWarning(CastChoice.CAST_ANYWAY) })
                    PillButton(tr("Cancel"), null, { vm.playback.resolveCastWarning(CastChoice.CANCEL) })
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                tr("“Mirror the screen” plays the film on this device and opens Android's screen casting: pick your ") +
                    tr("Chromecast there and the TV shows this device's screen. ") +
                    "“Try HLS version” asks your provider for a converted stream; it only works if the provider supports it. " +
                    tr("Change these checks in Settings → Chromecast."),
                style = MaterialTheme.typography.labelMedium, color = Nova.Subtle,
            )
        }
    }
}

/**
 * Screen mirroring: stop casting, play the film full screen on this device, then open Android's
 * tr("Cast screen") settings so the user can mirror to the Chromecast. The device decodes the video,
 * so any format it can play works (picture quality is lower than real casting).
 */
fun mirrorScreen(vm: AppViewModel, context: Context) {
    if (vm.playback.castWarning.value != null) vm.playback.resolveCastWarning(CastChoice.PLAY_HERE)
    else vm.playback.stopCasting()
    if (vm.route != Route.Player) vm.navigate(Route.Player)
    val intents = listOf(
        Intent("android.settings.CAST_SETTINGS"),
        Intent(Settings.ACTION_DISPLAY_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
}
