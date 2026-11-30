package com.novaiptv.player.ui.screens

import com.novaiptv.player.i18n.tr

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessAlarm
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.novaiptv.player.data.Channel
import com.novaiptv.player.record.Recording
import com.novaiptv.player.record.RecordingStatus
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.CircleIconButton
import com.novaiptv.player.ui.components.LogoImage
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.components.formatBytes
import com.novaiptv.player.ui.components.formatShort
import com.novaiptv.player.ui.theme.Nova
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Recordings: in progress, scheduled, recorded (play / delete). */
@Composable
fun RecordingsScreen(vm: AppViewModel) {
    val items by vm.recordings.collectAsState()
    val context = LocalContext.current
    val running = items.filter { it.status == RecordingStatus.RECORDING }
    val scheduled = items.filter { it.status == RecordingStatus.SCHEDULED }.sortedBy { it.startMs }
    val done = items.filter { it.status == RecordingStatus.DONE || it.status == RecordingStatus.FAILED || it.status == RecordingStatus.CANCELLED }
        .sortedByDescending { it.startMs }

    NovaScaffold(vm, RailItem.RECORDINGS) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 40.dp, vertical = 30.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(tr("Recordings"), style = MaterialTheme.typography.headlineMedium, color = Nova.Foreground)
                Text(
                    tr("Files are saved in {0}. Your provider may allow only one connection: ", vm.recordingsFolder.path) +
                        tr("watching another channel while recording can stop one of them."),
                    style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
                )
                if (scheduled.isNotEmpty() && !vm.canScheduleExactAlarms() && Build.VERSION.SDK_INT >= 31) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().background(Nova.Star.copy(alpha = 0.15f), RoundedCornerShape(10.dp)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow “Alarms & reminders” so scheduled recordings start on time.",
                            style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground, modifier = Modifier.weight(1f))
                        PillButton(tr("Allow"), Icons.Rounded.AccessAlarm, {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                            }
                        })
                    }
                }
            }
            if (items.isEmpty()) item {
                Text(tr("No recordings yet. Use the record button in the player or in the TV guide."),
                    style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground, modifier = Modifier.padding(top = 20.dp))
            }
            if (running.isNotEmpty()) item { SectionTitle(tr("Recording now")) }
            items(running, key = { it.id }) { RecordingRow(vm, it) }
            if (scheduled.isNotEmpty()) item { SectionTitle(tr("Scheduled")) }
            items(scheduled, key = { it.id }) { RecordingRow(vm, it) }
            if (done.isNotEmpty()) item { SectionTitle(tr("Recorded")) }
            items(done, key = { it.id }) { RecordingRow(vm, it) }
        }
    }
}

private val DATE = SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault())

@Composable
private fun RecordingRow(vm: AppViewModel, r: Recording) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nova.Card).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoImage(r.channelName, listOfNotNull(r.channelLogo), Modifier.height(56.dp).aspectRatio(1.4f))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (r.status == RecordingStatus.RECORDING) {
                    Icon(Icons.Rounded.FiberManualRecord, null, tint = Nova.Live, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(r.title, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                listOfNotNull(
                    r.channelName,
                    DATE.format(Date(r.startMs)) + " – " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(r.endMs)),
                    formatShort(r.endMs - r.startMs),
                    r.bytes.takeIf { it > 0 }?.let(::formatBytes),
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            r.error?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Nova.Live, maxLines = 2) }
            if (r.status == RecordingStatus.CANCELLED) Text(tr("Cancelled"), style = MaterialTheme.typography.labelMedium, color = Nova.Subtle)
        }
        Spacer(Modifier.width(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (r.file?.exists() == true) CircleIconButton(Icons.Rounded.PlayArrow, tr("Play"), { vm.playRecording(r) }, size = 44.dp)
            if (r.status == RecordingStatus.RECORDING || r.status == RecordingStatus.SCHEDULED) {
                CircleIconButton(Icons.Rounded.Stop, if (r.status == RecordingStatus.RECORDING) "Stop" else tr("Cancel"),
                    { vm.stopRecording(r.id) }, size = 44.dp, tint = Nova.Live)
            }
            CircleIconButton(Icons.Rounded.Delete, tr("Delete"), { vm.deleteRecording(r.id) }, size = 44.dp, color = Nova.CardHigh)
        }
    }
}

/** tr("Record") choices for a live channel: until the end of the programme, a duration, or until stopped. */
@Composable
fun RecordDialog(vm: AppViewModel) {
    val channel: Channel = vm.recordTarget.collectAsState().value ?: return
    val context = LocalContext.current
    val programme = vm.nowOn(channel)
    val first = remember(channel) { FocusRequester() }
    // Notification permission (Android 13+) for the recording notification; recording works either way.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(channel) {
        runCatching { first.requestFocus() }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    Dialog(onDismissRequest = { vm.askRecord(null) }) {
        Column(
            Modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card)).background(Nova.Surface)
                .border(1.dp, Nova.Subtle.copy(alpha = 0.4f), RoundedCornerShape(18.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FiberManualRecord, null, tint = Nova.Live, modifier = Modifier.size(22.dp).clip(CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(tr("Record {0}", channel.name), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (programme != null) {
                PillButton("Until the end of “${programme.title}” (${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(programme.stop))})",
                    Icons.Rounded.FiberManualRecord, { vm.recordNow(channel, null, untilProgrammeEnd = true) },
                    Modifier.focusRequester(first), primary = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(30 to tr("30 min"), 60 to "1 h", 120 to "2 h").forEachIndexed { i, (m, label) ->
                    PillButton(label, null, { vm.recordNow(channel, m, untilProgrammeEnd = false) },
                        if (programme == null && i == 0) Modifier.focusRequester(first) else Modifier)
                }
            }
            PillButton(tr("Until I stop it (6 h max)"), Icons.Rounded.Stop, { vm.recordNow(channel, null, untilProgrammeEnd = false) })
            PillButton(tr("Cancel"), null, { vm.askRecord(null) })
        }
    }
}
