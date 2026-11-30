package com.novaiptv.player.ui.screens

import com.novaiptv.player.data.redactCredentials

import com.novaiptv.player.i18n.tr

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
import androidx.compose.material.icons.rounded.NoEncryption
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Lock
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
import com.novaiptv.player.ui.components.Chip
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.components.StorageGauge
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.novaiptv.player.playback.HevcSupport
import com.novaiptv.player.ui.theme.Nova
import com.novaiptv.player.ui.components.NovaSwitch

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val playlists by vm.playlists.collectAsState()
    val library by vm.library.collectAsState()
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var epg by rememberSaveable { mutableStateOf("") }
    var stalker by rememberSaveable { mutableStateOf(false) }
    var mac by rememberSaveable { mutableStateOf("00:1A:79:") }
    var formError by remember { mutableStateOf<String?>(null) }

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
                Text(tr("Add an M3U playlist"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
                Text(
                    tr("Paste the M3U / M3U8 link from your IPTV provider, or open a playlist file stored on this device."),
                    style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(tr("M3U / Xtream link"), !stalker) { stalker = false; formError = null }
                    Chip(tr("Stalker portal (MAC)"), stalker) { stalker = true; formError = null }
                }
                Spacer(Modifier.height(12.dp))
                Field(name, { name = it }, tr("Name (optional)"), KeyboardType.Text)
                Spacer(Modifier.height(12.dp))
                if (stalker) {
                    Field(url, { url = it }, "http://portal.example:8080/c/", KeyboardType.Uri)
                    Spacer(Modifier.height(12.dp))
                    Field(mac, { mac = it.uppercase().take(17) }, tr("MAC address (00:1A:79:…)"), KeyboardType.Ascii)
                } else {
                    Field(url, { url = it }, "http://provider.example/get.php?…&type=m3u_plus", KeyboardType.Uri)
                }
                Spacer(Modifier.height(12.dp))
                Field(epg, { epg = it }, tr("TV guide XMLTV link (optional, auto-detected)"), KeyboardType.Uri)
                Spacer(Modifier.height(16.dp))
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(if (stalker) tr("Add portal") else tr("Add link"), Icons.Rounded.Add, {
                        when {
                            url.isBlank() -> Unit
                            stalker && !com.novaiptv.player.data.StalkerPortal.MAC.matches(mac.trim()) ->
                                formError = tr("The MAC address must look like 00:1A:79:12:34:56.")
                            stalker -> {
                                val portal = url.trim().let { if (it.startsWith("http")) it else "http://$it" }
                                vm.addPlaylist(name, com.novaiptv.player.data.StalkerPortal(portal, mac.trim().uppercase()).source, epg)
                                name = ""; url = ""; epg = ""; formError = null
                            }
                            else -> { vm.addPlaylist(name, url, epg); name = ""; url = ""; epg = ""; formError = null }
                        }
                    }, primary = true)
                    if (!stalker) PillButton(tr("Open file"), Icons.Rounded.FolderOpen, { picker.launch(arrayOf("*/*")) })
                }
                formError?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Nova.Live, modifier = Modifier.padding(top = 6.dp)) }
                Spacer(Modifier.height(28.dp))
                AppLanguageSection()
                Spacer(Modifier.height(28.dp))
                AboutSection()
                Spacer(Modifier.height(28.dp))
                FeaturesSection(vm)
                Spacer(Modifier.height(28.dp))
                Text(tr("Channel logos"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
                Text(
                    when {
                        logoCache.total == 0 -> tr("Logos are downloaded automatically after a playlist is loaded.")
                        logoCache.running -> tr("Downloading logos… {0} / {1}", logoCache.done, logoCache.total)
                        else -> tr("{0} of {1} logos saved for offline use", logoCache.total - logoCache.failed, logoCache.total) +
                            (if (logoCache.failed > 0) tr(" ({0} unavailable)", logoCache.failed) else "")
                    },
                    style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
                )
                Text(
                    tr("Missing logos are looked up in the open iptv-org channel database."),
                    style = MaterialTheme.typography.labelMedium, color = Nova.Subtle,
                )
                Spacer(Modifier.height(10.dp))
                PillButton(tr("Re-download logos"), Icons.Rounded.Refresh, { vm.refreshLogos() })
                Spacer(Modifier.height(28.dp))
                BufferSettings(vm)
                Spacer(Modifier.height(28.dp))
                QualitySection(vm)
                Spacer(Modifier.height(28.dp))
                if (vm.on(com.novaiptv.player.data.Feature.CHROMECAST)) {
                    CastSettingsSection(vm)
                    Spacer(Modifier.height(28.dp))
                }
                DnsSection(vm)
                Spacer(Modifier.height(28.dp))
                StorageSettings(vm)
                Spacer(Modifier.height(28.dp))
                BackupSection(vm)
                Spacer(Modifier.height(28.dp))
                DiagnosticsSection(vm)
                if (vm.on(com.novaiptv.player.data.Feature.VIEWING_REPORT)) {
                    Spacer(Modifier.height(28.dp))
                    ViewingReportSection(vm)
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    tr("Only add playlists you have the right to watch. IPTV Unlocked is a player: it does not provide any channels."),
                    style = MaterialTheme.typography.labelMedium, color = Nova.Subtle,
                )
            }

            // ---- Saved playlists ----
            Column(Modifier.weight(1.2f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Your playlists"), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground, modifier = Modifier.weight(1f))
                    if (library.loading) CircularProgressIndicator(Modifier.size(22.dp), color = Nova.Foreground, strokeWidth = 2.dp)
                    else if (playlists.isNotEmpty()) PillButton(tr("Update all"), Icons.Rounded.Refresh, { vm.loadAll(forceRefresh = true) })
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
                    Text(tr("No playlist yet."), style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground)
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(playlists, key = { it.id }) { PlaylistRow(vm, it) { vm.removePlaylist(it.id) } }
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
private fun PlaylistRow(vm: AppViewModel, playlist: Playlist, onDelete: () -> Unit) {
    val unlocked by vm.unlockedPlaylists.collectAsState()
    var pinMode by remember { mutableStateOf<String?>(null) }   // "set", "unlock", "remove"
    var wrong by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(Nova.Card, RoundedCornerShape(12.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(playlist.name, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    playlist.source.startsWith("content://") -> tr("Local file")
                    playlist.source.startsWith("stalker:") -> com.novaiptv.player.data.StalkerPortal.fromSource(playlist.source)
                        ?.let { tr("Stalker portal") + " · " + it.portal + " · " + it.mac.take(9) + "…" } ?: playlist.source
                    playlist.locked && playlist.id !in vm.unlockedPlaylists.value -> tr("Locked: channels hidden")
                    else -> playlist.source.redactCredentials()
                },
                style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (playlist.lastUpdated == 0L) tr("Not downloaded yet")
                else tr("{0} entries · updated {1}", playlist.channelCount, DateUtils.getRelativeTimeSpanString(playlist.lastUpdated)) +
                    (if (playlist.epgUrl != null) tr(" · TV guide") else "") +
                    (if (playlist.hasInfo == true) " · Movie & series info" else ""),
                style = MaterialTheme.typography.labelMedium, color = Nova.Subtle,
            )
        }
        val open = playlist.id in unlocked
        when {
            !playlist.locked -> CircleIconButton(Icons.Rounded.LockOpen, tr("Lock this provider with a code"), { pinMode = "set" },
                size = 44.dp, color = Nova.CardHigh)
            !open -> CircleIconButton(Icons.Rounded.Lock, tr("Unlock for this session"), { pinMode = "unlock" },
                size = 44.dp, color = Nova.CardHigh, tint = Nova.Kids)
            else -> {
                CircleIconButton(Icons.Rounded.Lock, tr("Lock again"), { vm.relockPlaylist(playlist.id) }, size = 44.dp, color = Nova.CardHigh)
                Spacer(Modifier.width(8.dp))
                CircleIconButton(Icons.Rounded.NoEncryption, tr("Remove the code"), { pinMode = "remove" }, size = 44.dp, color = Nova.CardHigh)
            }
        }
        Spacer(Modifier.width(8.dp))
        if (!playlist.locked || open) CircleIconButton(Icons.Rounded.Delete, "Delete ${playlist.name}", onDelete, size = 44.dp, color = Nova.CardHigh)
    }
    pinMode?.let { mode ->
        com.novaiptv.player.ui.components.PinDialog(
            playlist.name,
            when (mode) { "set" -> tr("Choose a 4-digit code to hide this provider"); else -> tr("Enter the provider's code") },
            wrong,
            onPin = { code ->
                val ok = when (mode) {
                    "set" -> { vm.lockPlaylist(playlist.id, code); true }
                    "unlock" -> vm.unlockPlaylist(playlist, code)
                    else -> vm.removePlaylistLock(playlist, code)
                }
                wrong = !ok
                if (ok) pinMode = null
            },
            onDismiss = { pinMode = null; wrong = false },
        )
    }
}

/** Playback buffer: 0–60 s, with a slider (D-pad left / right) and quick presets. */
@Composable
private fun BufferSettings(vm: AppViewModel) {
    val saved by vm.bufferSeconds.collectAsState()
    var value by remember(saved) { mutableFloatStateOf(saved.toFloat()) }
    Text(tr("Playback buffer"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Text(
        "Video loaded in advance before a channel or movie starts. More buffer = fewer freezes on a slow " +
            "connection, but channels take longer to start. 0 s = start immediately.",
        style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
    )
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            value = value,
            onValueChange = { value = it },
            onValueChangeFinished = { vm.setBufferSeconds(value.roundToInt()) },
            valueRange = 0f..60f,
            steps = 59,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = Nova.Accent, activeTrackColor = Nova.Accent, inactiveTrackColor = Nova.Subtle,
                activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
            ),
        )
        Spacer(Modifier.width(14.dp))
        Text("${value.roundToInt()} s", style = MaterialTheme.typography.titleLarge, color = Nova.Foreground,
            modifier = Modifier.width(64.dp))
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
        items(listOf(0, 2, 5, 10, 20, 30, 45, 60)) { s ->
            Chip("$s s", saved == s) { value = s.toFloat(); vm.setBufferSeconds(s) }
        }
    }
}

/** Cache gauges: logos / posters (image cache) and saved playlists / TV guides. */
@Composable
private fun StorageSettings(vm: AppViewModel) {
    val storage by vm.storage.collectAsState()
    val logoCache by vm.logoCache.collectAsState()
    LaunchedEffect(logoCache.done / 50, logoCache.running) { vm.refreshStorage() }
    Text("Cache", style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Spacer(Modifier.height(10.dp))
    StorageGauge("Logos & posters", storage.imagesBytes, storage.imagesMaxBytes)
    Spacer(Modifier.height(12.dp))
    StorageGauge("Playlists & TV guide", storage.dataBytes, 0)
    if (storage.recordingsBytes > 0) {
        Spacer(Modifier.height(12.dp))
        StorageGauge(tr("Recordings"), storage.recordingsBytes, 0)
    }
    Spacer(Modifier.height(12.dp))
    PillButton(tr("Clear logo & poster cache"), Icons.Rounded.Delete, { vm.clearImageCache() })
}

/** Chromecast options that avoid "sound but black screen" and similar problems. */
@Composable
private fun CastSettingsSection(vm: AppViewModel) {
    val cs by vm.castSettings.collectAsState()
    Text("Chromecast", style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Text(
        tr("A black screen with sound when casting means the Chromecast can't decode the video (often H.265/HEVC, ") +
            tr("10-bit or DivX files)."),
        style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
    )
    Spacer(Modifier.height(10.dp))
    ToggleRow(
        tr("Check the video before casting"),
        tr("Reads the file format and warns you, with options, if it won't play on your Chromecast."),
        cs.checkBeforeCast,
    ) { v -> vm.updateCastSettings { it.copy(checkBeforeCast = v) } }
    Spacer(Modifier.height(12.dp))
    Text(tr("My Chromecast plays H.265 / HEVC and 4K"), style = MaterialTheme.typography.bodyLarge, color = Nova.Foreground)
    Text(
        tr("Auto: yes for Chromecast Ultra, Chromecast with Google TV and TVs with Chromecast built in; no for other Chromecasts."),
        style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground,
    )
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(HevcSupport.AUTO to "Auto", HevcSupport.YES to tr("Yes"), HevcSupport.NO to tr("No")).forEach { (v, label) ->
            Chip(label, cs.hevc == v) { vm.updateCastSettings { it.copy(hevc = v) } }
        }
    }
    Spacer(Modifier.height(12.dp))
    ToggleRow(
        tr("Cast movies & series as HLS (experimental)"),
        tr("Asks the provider for a converted .m3u8 stream instead of the original file. Fixes black screens only ") +
            tr("if your provider converts the video; otherwise nothing plays."),
        cs.vodAsHls,
    ) { v -> vm.updateCastSettings { it.copy(vodAsHls = v) } }
    Spacer(Modifier.height(8.dp))
    ToggleRow(
        tr("Cast live channels as HLS"),
        "Recommended: Chromecast can't play raw MPEG-TS (.ts) live streams.",
        cs.liveAsHls,
    ) { v -> vm.updateCastSettings { it.copy(liveAsHls = v) } }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    com.novaiptv.player.ui.components.FocusSurface(
        { onChange(!checked) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp),
        color = Nova.Card, focusScale = Nova.FOCUS_SCALE, contentDescription = title,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = Nova.Foreground)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
            }
            Spacer(Modifier.width(12.dp))
            NovaSwitch(checked)
        }
    }
}

/** DNS used by the app (DNS-over-HTTPS) with a comparison test on the user's own provider. */
@Composable
private fun DnsSection(vm: AppViewModel) {
    val (choice, savedCustom) = vm.dns.collectAsState().value
    val results by vm.dnsTest.collectAsState()
    val tasks by vm.tasks.collectAsState()
    val testing = tasks.any { it.id == "dnstest" }
    var custom by rememberSaveable(savedCustom) { mutableStateOf(savedCustom) }

    Text(tr("Network (DNS)"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Text(
        tr("Uses another DNS for this app only (encrypted DNS-over-HTTPS). It helps when your internet box's DNS is slow, ") +
            tr("unreliable or doesn't find your provider's server. It does not increase your connection speed: use the ") +
            tr("test to compare on your own provider. A Chromecast keeps its own DNS."),
        style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
    )
    Spacer(Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
        items(com.novaiptv.player.data.DnsChoice.entries.size) { i ->
            val c = com.novaiptv.player.data.DnsChoice.entries[i]
            Chip(c.label, c == choice) { vm.setDns(c, custom) }
        }
    }
    if (choice == com.novaiptv.player.data.DnsChoice.CUSTOM) {
        Spacer(Modifier.height(8.dp))
        Field(custom, { custom = it }, "https://dns.example/dns-query", KeyboardType.Uri)
        Spacer(Modifier.height(8.dp))
        PillButton(tr("Save DNS address"), Icons.Rounded.Check, { vm.setDns(com.novaiptv.player.data.DnsChoice.CUSTOM, custom) })
    }
    Spacer(Modifier.height(12.dp))
    PillButton(if (testing) tr("Testing…") else tr("Test DNS speed"), Icons.Rounded.Speed, { if (!testing) vm.runDnsTest() })
    if (results.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        val best = results.filter { it.mbps != null }.maxByOrNull { it.mbps!! }
        results.forEach { r ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    .background(if (r == best) Nova.Accent.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.choice.label + if (r == best) tr("  (fastest)") else "", style = MaterialTheme.typography.bodyMedium,
                        color = if (r == best) Nova.Accent else Nova.Foreground)
                    Text(
                        r.error ?: listOfNotNull(
                            r.dnsMs?.let { "DNS $it ms" }, r.firstByteMs?.let { tr("first data {0} ms", it) },
                            r.mbps?.let { "%.1f Mbit/s".format(it) }, r.address,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium, color = if (r.error != null) Nova.Live else Nova.MutedForeground,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (r.error == null && r.choice != choice) {
                    Spacer(Modifier.width(8.dp))
                    Chip(tr("Use"), false) { vm.setDns(r.choice, custom) }
                }
            }
        }
        Text(
            tr("Speeds vary from one test to the next; run it 2–3 times before deciding. Playback was stopped during the test."),
            style = MaterialTheme.typography.labelMedium, color = Nova.Subtle, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/**
 * Every optional feature can be switched off to make the app lighter: it is then hidden and
 * does no background work (no guide download, no logo download, no detail requests…).
 */
@Composable
private fun FeaturesSection(vm: AppViewModel) {
    val disabled by vm.disabledFeatures.collectAsState()
    Text(tr("Features"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Text(
        tr("The recommended features are on; the others are optional. ") +
            tr("A disabled feature is hidden and does no background work."),
        style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
    )
    com.novaiptv.player.data.Feature.entries.groupBy { it.section }.forEach { (section, features) ->
        Spacer(Modifier.height(12.dp))
        Text(section, style = MaterialTheme.typography.labelLarge, color = Nova.Accent)
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            features.forEach { f -> ToggleRow(f.title, f.description, f !in disabled) { on -> vm.setFeature(f, on) } }
        }
    }
    if (disabled != com.novaiptv.player.data.Feature.OPTIONAL.toSet()) {
        Spacer(Modifier.height(10.dp))
        PillButton(tr("Back to the recommended settings"), Icons.Rounded.Refresh, { vm.resetFeatures() })
    }
}

/** App language: automatic (device), French or English. The screen is reloaded in the new language. */
@Composable
private fun AppLanguageSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val choice = remember { mutableStateOf(com.novaiptv.player.i18n.I18n.choice(context)) }
    Text(tr("Language of the app"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Spacer(Modifier.height(8.dp))
    val options = listOf(com.novaiptv.player.i18n.I18n.AUTO to tr("Automatic (device language)")) + com.novaiptv.player.i18n.I18n.LANGUAGES
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
        items(options) { (code, label) ->
            Chip(label, choice.value == code) {
                if (choice.value != code) {
                    choice.value = code
                    com.novaiptv.player.i18n.I18n.setChoice(context, code)
                    (context as? android.app.Activity)?.recreate()
                }
            }
        }
    }
}

/** About & privacy (summary of docs/PRIVACY.md, required by the stores). */
@Composable
private fun AboutSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    Text(tr("About & privacy"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Text(tr("Version {0}", version), style = MaterialTheme.typography.labelMedium, color = Nova.Subtle)
    Spacer(Modifier.height(6.dp))
    listOf(
        "IPTV Unlocked is a player: it does not provide, host or sell any channel, film or series.",
        "No account, no ads, no analytics: no personal data is collected.",
        "Playlists, profiles, favorites, history and recordings stay on this device.",
        "Network: your provider, the iptv-org logo directory, the DNS you choose and Google Cast when casting.",
        "Open-source components: AndroidX Media3, OkHttp, Coil (Apache 2.0), Inter font (SIL OFL), iptv-org data.",
    ).forEach { Text("• " + tr(it), style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground) }
}
