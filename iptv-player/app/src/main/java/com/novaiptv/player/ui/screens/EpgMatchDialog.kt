package com.novaiptv.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.novaiptv.player.data.Channel
import com.novaiptv.player.i18n.tr
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.theme.Nova
import com.novaiptv.player.ui.theme.Radius

/** Links a channel to the right programme of the guide when its tvg-id is missing or wrong. */
@Composable
fun EpgMatchDialog(vm: AppViewModel, channel: Channel, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf(com.novaiptv.player.data.ProviderMerge.normName(channel.name).ifEmpty { channel.name }) }
    val results = remember(query) { vm.guideChannels(query) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 600.dp).clip(RoundedCornerShape(Radius.Card)).background(Nova.Surface)
                .border(1.dp, Nova.Subtle.copy(alpha = 0.4f), RoundedCornerShape(Radius.Card)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(tr("Match with the guide"), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
            Text(tr("Choose the guide channel that shows the programmes of {0}.", channel.name),
                style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
            if (!vm.guideAvailable()) {
                Text(tr("No TV guide is loaded: add a guide link to the playlist first."), style = MaterialTheme.typography.bodyMedium, color = Nova.Live)
            } else {
                OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(tr("Search the guide")) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Nova.Accent, unfocusedBorderColor = Nova.Subtle, focusedTextColor = Nova.Foreground,
                        unfocusedTextColor = Nova.Foreground, cursorColor = Nova.Accent,
                    ))
                LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(results, key = { it.first }) { (id, name) ->
                        FocusSurface({ vm.setEpgOverride(channel, id); onDismiss() }, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp),
                            color = Nova.Card, focusScale = Nova.FOCUS_SCALE, contentDescription = name) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(name, style = MaterialTheme.typography.bodyLarge, color = Nova.Foreground, modifier = Modifier.weight(1f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(id, style = MaterialTheme.typography.labelMedium, color = Nova.Subtle, maxLines = 1)
                            }
                        }
                    }
                }
                if (results.isEmpty()) Text(tr("No guide channel matches."), style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (vm.hasEpgOverride(channel)) PillButton(tr("Back to automatic"), null, { vm.setEpgOverride(channel, null); onDismiss() })
                PillButton(tr("Close"), null, onDismiss, primary = true)
            }
        }
    }
}
