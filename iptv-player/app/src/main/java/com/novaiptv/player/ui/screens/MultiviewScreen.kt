package com.novaiptv.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.StalkerClient
import com.novaiptv.player.i18n.tr
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.Chip
import com.novaiptv.player.ui.components.CircleIconButton
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.KeepScreenOn
import com.novaiptv.player.ui.components.VideoSurface
import com.novaiptv.player.ui.theme.Nova
import com.novaiptv.player.ui.theme.Radius
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Multiview: 2 or 4 live channels at once, each with its own light player. Only the selected tile has sound.
 * Each tile is a separate connection to the provider: many subscriptions allow only 1 or 2.
 */
@Composable
fun MultiviewScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val tiles by vm.multiview.collectAsState()
    val layout by vm.multiviewLayout.collectAsState()
    var active by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf<Int?>(null) }
    val players = remember {
        List(4) { ExoPlayer.Builder(context).build().apply { playWhenReady = true; repeatMode = Player.REPEAT_MODE_OFF } }
    }
    DisposableEffect(Unit) { onDispose { players.forEach { it.release() } } }
    KeepScreenOn()

    // Start / change the stream of each tile.
    tiles.forEachIndexed { i, channel ->
        LaunchedEffect(channel?.key, i < layout) {
            val p = players[i]
            if (channel == null || i >= layout) { p.stop(); p.clearMediaItems(); return@LaunchedEffect }
            val url = withContext(Dispatchers.IO) { runCatching { StalkerClient.resolve(channel.url) }.getOrNull() } ?: return@LaunchedEffect
            withContext(Dispatchers.Main) {
                p.setMediaSource(vm.playback.mediaSource(channel, url))
                p.prepare()
                p.play()
            }
        }
    }
    LaunchedEffect(active, layout) { players.forEachIndexed { i, p -> p.volume = if (i == active) 1f else 0f } }

    Column(Modifier.fillMaxSize().background(Color.Black).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back"), { vm.back() }, size = 44.dp)
            Text(tr("Multiview"), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
            Spacer(Modifier.weight(1f))
            Chip(tr("2 channels"), layout == 2) { vm.multiviewLayout.value = 2; if (active > 1) active = 0 }
            Chip(tr("4 channels"), layout == 4) { vm.multiviewLayout.value = 4 }
            tiles.getOrNull(active)?.let { ch ->
                CircleIconButton(Icons.Rounded.Fullscreen, tr("Full screen"), { vm.openPlayer(ch, listOf(ch)) }, size = 44.dp)
            }
        }
        Text(tr("OK on a tile: sound from that channel. Each tile uses one connection to your provider."),
            style = MaterialTheme.typography.labelMedium, color = Nova.Subtle, modifier = Modifier.padding(vertical = 6.dp))
        val rows = if (layout == 2) listOf(listOf(0, 1)) else listOf(listOf(0, 1), listOf(2, 3))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { i -> Tile(vm, tiles[i], players[i], i == active, Modifier.weight(1f).fillMaxSize(),
                        onClick = { if (tiles[i] == null) picking = i else if (active == i) picking = i else active = i }) }
                }
            }
        }
    }
    picking?.let { index ->
        ChannelPicker(vm, onPick = { vm.setMultiviewTile(index, it); active = index; picking = null }, onDismiss = { picking = null })
    }
}

@Composable
private fun Tile(vm: AppViewModel, channel: Channel?, player: ExoPlayer, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    FocusSurface(onClick, modifier, RoundedCornerShape(12.dp), color = Nova.Card, focusScale = 1.01f,
        contentDescription = channel?.name ?: tr("Add a channel")) {
        Box(Modifier.fillMaxSize().border(if (active) 2.dp else 0.dp, if (active) Nova.Accent else Color.Transparent, RoundedCornerShape(12.dp))) {
            if (channel == null) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Add, null, tint = Nova.MutedForeground, modifier = Modifier.size(40.dp))
                    Text(tr("Add a channel"), style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
                }
            } else {
                VideoSurface(player, Modifier.fillMaxSize())
                Row(Modifier.align(Alignment.BottomStart).padding(8.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (active) { Icon(Icons.Rounded.VolumeUp, null, tint = Nova.Accent, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
                    Text(channel.name, style = MaterialTheme.typography.labelLarge, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Searchable list of the live channels this profile may watch. */
@Composable
private fun ChannelPicker(vm: AppViewModel, onPick: (Channel?) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val list = remember(query) { vm.channelsFor(com.novaiptv.player.ui.Section.LIVE, query).take(200) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(Radius.Card)).background(Nova.Surface).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(tr("Choose a channel"), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
            OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(tr("Search")) },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Nova.Accent, unfocusedBorderColor = Nova.Subtle,
                    focusedTextColor = Nova.Foreground, unfocusedTextColor = Nova.Foreground, cursorColor = Nova.Accent))
            LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    FocusSurface({ onPick(null) }, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp), color = Nova.Card,
                        focusScale = Nova.FOCUS_SCALE, contentDescription = tr("Empty tile")) {
                        Text(tr("Empty tile"), style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                items(list, key = { it.key }) { c ->
                    FocusSurface({ onPick(c) }, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp), color = Nova.Card,
                        focusScale = Nova.FOCUS_SCALE, contentDescription = c.name) {
                        Text(c.name, style = MaterialTheme.typography.bodyLarge, color = Nova.Foreground, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
        }
    }
}
