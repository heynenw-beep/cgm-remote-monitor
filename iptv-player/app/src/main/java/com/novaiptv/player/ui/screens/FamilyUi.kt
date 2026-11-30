package com.novaiptv.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.novaiptv.player.i18n.tr
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.components.PinDialog
import com.novaiptv.player.ui.theme.Nova

/** "Time is up for today": shown when the profile reached its daily limit. A parent's PIN adds 30 minutes. */
@Composable
fun TimeUpDialog(vm: AppViewModel) {
    val up by vm.timeUp.collectAsState()
    if (!up) return
    var asking by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = { vm.timeUp.value = false; vm.back() }) {
        Column(Modifier.background(Nova.Surface, MaterialTheme.shapes.large).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("That's all for today!"), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
            Text(tr("{0} has used today's viewing time.", vm.activeProfile.value.label), style = MaterialTheme.typography.bodyMedium,
                color = Nova.MutedForeground)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("OK"), null, { vm.timeUp.value = false; vm.back() }, primary = true)
                if (vm.parentPinExists()) PillButton(tr("Parent: +30 min"), Icons.Rounded.Lock, { asking = true })
            }
        }
    }
    if (asking) PinDialog(tr("Parent code"), tr("PIN of a parent profile"), wrong,
        onPin = { pin -> wrong = !vm.extendWithParentPin(pin); if (!wrong) asking = false },
        onDismiss = { asking = false; wrong = false })
}

/** Viewing report of the active profile: last 7 days and most watched titles (stored only on the device). */
@Composable
fun ViewingReportSection(vm: AppViewModel) {
    val log by vm.watchLog.collectAsState()
    val profile by vm.activeProfile.collectAsState()
    Text(tr("Viewing report – {0}", profile.label), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
    val days = log.lastDays(7)
    val max = (days.maxOfOrNull { it.second } ?: 0).coerceAtLeast(60)
    Text(tr("Today: {0} · 7 days: {1}", minutes(log.today()), minutes(days.sumOf { it.second })) +
        (if (profile.dailyLimit > 0) " · " + tr("Daily limit: {0} min", profile.dailyLimit) else ""),
        style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth().height(90.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        days.forEach { (day, sec) ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Box(Modifier.fillMaxWidth(0.6f).fillMaxHeight((sec.toFloat() / max).coerceIn(0.02f, 0.8f))
                    .background(if (sec > 0) Nova.Accent else Nova.Subtle, RoundedCornerShape(4.dp)))
                Text(day.takeLast(5), style = MaterialTheme.typography.labelSmall, color = Nova.Subtle)
            }
        }
    }
    val top = log.top(5)
    if (top.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text(tr("Most watched (7 days)"), style = MaterialTheme.typography.labelLarge, color = Nova.Accent)
        top.forEach { (title, sec) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(minutes(sec), style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
            }
        }
    }
}

private fun minutes(sec: Int): String = if (sec >= 3600) "${sec / 3600} h ${(sec % 3600) / 60} min" else "${sec / 60} min"
