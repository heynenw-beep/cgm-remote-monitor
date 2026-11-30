package com.novaiptv.player.ui.screens

import com.novaiptv.player.i18n.tr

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.Route
import com.novaiptv.player.ui.components.ChannelLogo
import com.novaiptv.player.ui.components.Chip
import com.novaiptv.player.ui.components.CircleIconButton
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.ProgressLine
import com.novaiptv.player.ui.components.formatShort
import com.novaiptv.player.ui.components.formatTime
import com.novaiptv.player.ui.theme.Nova
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Replay of one channel: pick a day, then a past programme (or go back a fixed time without a guide). */
@Composable
fun ReplayScreen(vm: AppViewModel, route: Route.Replay) {
    val library by vm.library.collectAsState()
    vm.epgVersion.collectAsState().value
    val channel = library.byKey[route.channelKey] ?: return
    val days = channel.catchupDays.coerceIn(1, 14)
    var dayOffset by rememberSaveable { mutableIntStateOf(0) }
    val now = System.currentTimeMillis()
    val dayStart = remember(dayOffset) {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -dayOffset)
        }.timeInMillis
    }
    val earliest = now - days * 24 * 3600_000L
    val programmes = remember(dayStart, vm.epgVersion.value) {
        vm.programmes(channel, maxOf(dayStart, earliest), minOf(dayStart + 24 * 3600_000L, now))
            .filter { it.start < now }.reversed()
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(dayOffset) { runCatching { first.requestFocus() } }

    NovaScaffold(vm, RailItem.LIVE) {
        Column(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back"), { vm.back() })
                Spacer(Modifier.width(16.dp))
                ChannelLogo(channel, Modifier.height(48.dp).aspectRatio(1.4f))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(tr("Replay · {0}", channel.name), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
                    Text("Available for the last $days day${if (days > 1) "s" else ""}",
                        style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
                }
            }
            VSpace(14.dp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                items((0 until days).toList()) { d ->
                    Chip(dayLabel(d), d == dayOffset) { dayOffset = d }
                }
            }
            VSpace(10.dp)
            if (programmes.isEmpty()) {
                // No guide for this day: go back a fixed amount of time.
                Text(
                    if (dayOffset == 0) tr("No TV guide for this channel. Go back in time:") else tr("No TV guide for this day."),
                    style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground,
                )
                if (dayOffset == 0) {
                    VSpace(10.dp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                        items(listOf(15, 30, 60, 120, 180, 360)) { m ->
                            Chip("−" + formatShort(m * 60_000L), false) {
                                vm.playReplay(channel, now - m * 60_000L, now, "${channel.name} (−${formatShort(m * 60_000L)})")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(programmes.size) { i ->
                        val p = programmes[i]
                        val live = now in p.start until p.stop
                        FocusSurface(
                            { vm.playReplay(channel, p.start, minOf(p.stop, now), p.title) },
                            (if (i == 0) Modifier.focusRequester(first) else Modifier).fillMaxWidth(),
                            RoundedCornerShape(12.dp), color = Nova.Card, focusScale = Nova.FOCUS_SCALE, contentDescription = p.title,
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${formatTime(p.start)} – ${formatTime(p.stop)}", style = MaterialTheme.typography.titleMedium,
                                    color = if (live) Nova.Accent else Nova.MutedForeground, modifier = Modifier.width(150.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.title, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    p.description?.let {
                                        Text(it, style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (live) ProgressLine(p.progress(now), Modifier.fillMaxWidth(0.5f).padding(top = 4.dp))
                                }
                                Icon(Icons.Rounded.Replay, if (live) tr("Watch from the start") else "Replay", tint = Nova.Accent)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun dayLabel(offset: Int): String = when (offset) {
    0 -> tr("Today")
    1 -> tr("Yesterday")
    else -> SimpleDateFormat("EEE d", Locale.getDefault()).format(
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }.time,
    )
}
