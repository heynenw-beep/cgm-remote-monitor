package com.novaiptv.player.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.novaiptv.player.i18n.tr
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.Chip
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.theme.Nova
import kotlinx.coroutines.launch
import java.io.File

/** Maximum quality: automatic, or capped to save data on slow connections. */
@Composable
fun QualitySection(vm: AppViewModel) {
    val max by vm.maxQuality.collectAsState()
    Text(tr("Maximum quality"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Text(tr("Lower it to save data or on a slow connection (streams that offer several qualities)."),
        style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
    Spacer(Modifier.height(8.dp))
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0 to tr("Automatic"), 1080 to "1080p", 720 to "720p", 480 to "480p").forEach { (h, label) ->
            Chip(label, max == h) { vm.setMaxQuality(h) }
        }
    }
}

/**
 * Backup & restore of the whole set-up as one JSON file. Uses the system file picker; Android TV devices without one
 * save to / read from the app's folder on the device storage instead.
 */
@Composable
fun BackupSection(vm: AppViewModel) {
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    val fallback = remember { File(context.getExternalFilesDir(null) ?: context.filesDir, "iptv-unlocked-backup.json") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup({ text ->
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
        }) { message = it }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackup({
            context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        }) { message = it }
    }
    Text(tr("Backup & restore"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Text(tr("Saves playlists, profiles, favorites, history and settings in one file, to move them to another device."),
        style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
    Spacer(Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton(tr("Save a backup"), Icons.Rounded.Download, {
            try { save.launch("iptv-unlocked-backup.json") } catch (e: ActivityNotFoundException) {
                vm.exportBackup({ fallback.writeText(it) }) { m -> message = m + "\n" + fallback.path }
            }
        })
        PillButton(tr("Restore"), Icons.Rounded.Upload, {
            try { open.launch(arrayOf("application/json", "text/plain", "*/*")) } catch (e: ActivityNotFoundException) {
                vm.importBackup({ fallback.readText() }) { m -> message = m }
            }
        })
    }
    message?.let {
        Spacer(Modifier.height(6.dp))
        Text(it, style = MaterialTheme.typography.bodyMedium, color = Nova.Accent)
    }
}

/** Readable diagnostics (device, network, playlists without logins, last crash), to share with support. */
@Composable
fun DiagnosticsSection(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    Text(tr("Diagnostics"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    Text(tr("Checks your connection to each provider and gathers what support needs. Logins are never included."),
        style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
    Spacer(Modifier.height(8.dp))
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton(if (running) tr("Checking…") else tr("Run diagnostics"), Icons.Rounded.MonitorHeart, {
            if (!running) scope.launch { running = true; report = vm.diagnostics(); running = false }
        })
        report?.let { r ->
            PillButton(tr("Share"), Icons.Rounded.Share, {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r)
                runCatching { context.startActivity(Intent.createChooser(send, tr("Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            })
        }
    }
    report?.let {
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().background(Nova.Card, RoundedCornerShape(12.dp)).padding(12.dp)) {
            Text(it, style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
        }
    }
}
