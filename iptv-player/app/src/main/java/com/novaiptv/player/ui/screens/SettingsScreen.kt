package com.novaiptv.player.ui.screens

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novaiptv.player.data.Playlist
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.CircleIconButton
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.theme.Nova

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val playlists by vm.playlists.collectAsState()
    val library by vm.library.collectAsState()
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var epg by rememberSaveable { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.addPlaylist(name, uri.toString(), epg)
    }

    val logoCache by vm.logoCache.collectAsState()

    NovaScaffold(vm, RailItem.SETTINGS) {
        Row(Modifier.fillMaxSize().padding(40.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            // ---- Add playlist form ----
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                Text("Playlists", style = MaterialTheme.typography.headlineMedium, color = Nova.Foreground)
                Spacer(Modifier.height(24.dp))
                Text("Add an M3U playlist", style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
                Text(
                    "Paste the M3U / M3U8 link from your IPTV provider, or open a playlist file stored on this device.",
                    style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
                )
                Spacer(Modifier.height(16.dp))
                Field(name, { name = it }, "Name (optional)", KeyboardType.Text)
                Spacer(Modifier.height(12.dp))
                Field(url, { url = it }, "http://provider.example/get.php?…&type=m3u_plus", KeyboardType.Uri)
                Spacer(Modifier.height(12.dp))
                Field(epg, { epg = it }, "TV guide XMLTV link (optional, auto-detected)", KeyboardType.Uri)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton("Add link", Icons.Rounded.Add, {
                        if (url.isNotBlank()) { vm.addPlaylist(name, url, epg); name = ""; url = ""; epg = "" }
                    }, primary = true)
                    PillButton("Open file", Icons.Rounded.FolderOpen, { picker.launch(arrayOf("*/*")) })
                }
                Spacer(Modifier.height(28.dp))
                Text("Channel logos", style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
                Text(
                    when {
                        logoCache.total == 0 -> "Logos are downloaded automatically after a playlist is loaded."
                        logoCache.running -> "Downloading logos… ${logoCache.done} / ${logoCache.total}"
                        else -> "${logoCache.total - logoCache.failed} of ${logoCache.total} logos saved for offline use" +
                            (if (logoCache.failed > 0) " (${logoCache.failed} unavailable)" else "")
                    },
                    style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
                )
                Text(
                    "Missing logos are looked up in the open iptv-org channel database.",
                    style = MaterialTheme.typography.labelMedium, color = Nova.Subtle,
                )
                Spacer(Modifier.height(10.dp))
                PillButton("Re-download logos", Icons.Rounded.Refresh, { vm.refreshLogos() })
                Spacer(Modifier.height(20.dp))
                Text(
                    "Only add playlists you have the right to watch. Nova IPTV is a player: it does not provide any channels.",
                    style = MaterialTheme.typography.labelMedium, color = Nova.Subtle,
                )
            }

            // ---- Saved playlists ----
            Column(Modifier.weight(1.2f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your playlists", style = MaterialTheme.typography.titleLarge, color = Nova.Foreground, modifier = Modifier.weight(1f))
                    if (library.loading) CircularProgressIndicator(Modifier.size(22.dp), color = Nova.Foreground, strokeWidth = 2.dp)
                    else if (playlists.isNotEmpty()) PillButton("Update all", Icons.Rounded.Refresh, { vm.loadAll(forceRefresh = true) })
                }
                library.message?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        it, style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground,
                        modifier = Modifier.fillMaxWidth().background(Nova.Live.copy(alpha = 0.3f), RoundedCornerShape(10.dp)).padding(12.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                if (playlists.isEmpty()) {
                    Text("No playlist yet.", style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground)
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(playlists, key = { it.id }) { PlaylistRow(it) { vm.removePlaylist(it.id) } }
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, placeholder: String, type: KeyboardType) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Nova.Accent, unfocusedBorderColor = Nova.Subtle,
            focusedContainerColor = Nova.Card, unfocusedContainerColor = Nova.Card,
            cursorColor = Nova.Accent,
        ),
    )
}

@Composable
private fun PlaylistRow(playlist: Playlist, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Nova.Card, RoundedCornerShape(12.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(playlist.name, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (playlist.source.startsWith("content://")) "Local file" else playlist.source,
                style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (playlist.lastUpdated == 0L) "Not downloaded yet"
                else "${playlist.channelCount} entries · updated ${DateUtils.getRelativeTimeSpanString(playlist.lastUpdated)}" +
                    (if (playlist.epgUrl != null) " · TV guide" else ""),
                style = MaterialTheme.typography.labelMedium, color = Nova.Subtle,
            )
        }
        CircleIconButton(Icons.Rounded.Delete, "Delete ${playlist.name}", onDelete, size = 44.dp, color = Nova.CardHigh)
    }
}
