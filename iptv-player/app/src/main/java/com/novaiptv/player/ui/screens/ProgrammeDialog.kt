package com.novaiptv.player.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.novaiptv.player.data.Feature
import com.novaiptv.player.i18n.tr
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.components.formatTime
import com.novaiptv.player.ui.theme.Nova
import com.novaiptv.player.ui.theme.Radius

/** Actions on an upcoming programme of the guide: remind me (essential) and record (bonus). */
@Composable
fun ProgrammeDialog(vm: AppViewModel) {
    val (channel, programme) = vm.programmeTarget.collectAsState().value ?: return
    vm.reminders.collectAsState().value
    vm.recordings.collectAsState().value
    val context = LocalContext.current
    val first = remember(programme) { FocusRequester() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(programme) { runCatching { first.requestFocus() } }
    val close = { vm.askProgramme(null, null) }
    Dialog(onDismissRequest = close) {
        Column(
            Modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(Radius.Card)).background(Nova.Surface)
                .border(1.dp, Nova.Subtle.copy(alpha = 0.4f), RoundedCornerShape(Radius.Card)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(programme.title, style = MaterialTheme.typography.titleLarge, color = Nova.Foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${channel.name} · ${formatTime(programme.start)} – ${formatTime(programme.stop)}",
                style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
            programme.description?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            var focusSet = false
            fun focusFirst(): Modifier = if (!focusSet) { focusSet = true; Modifier.focusRequester(first) } else Modifier
            if (vm.on(Feature.REMINDERS)) {
                val set = vm.hasReminder(channel, programme)
                PillButton(if (set) tr("Cancel the reminder") else tr("Remind me"),
                    if (set) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive, {
                        val added = vm.toggleReminder(channel, programme)
                        if (added && Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        close()
                    }, focusFirst(), primary = true)
            }
            if (vm.on(Feature.RECORDINGS)) {
                val scheduled = vm.isScheduled(channel, programme)
                PillButton(if (scheduled) tr("Recording scheduled") else tr("Schedule recording"), Icons.Rounded.FiberManualRecord,
                    { if (!scheduled) vm.scheduleRecording(channel, programme); close() }, focusFirst())
            }
            PillButton(tr("Close"), null, close, focusFirst().padding(top = 4.dp))
        }
    }
}
