package com.novaiptv.player.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novaiptv.player.ui.LoadTask
import com.novaiptv.player.ui.theme.Nova

/**
 * Loading / caching gauges (playlist download, provider API steps, TV guide, logo caching).
 * Each job shows a bar with its percentage, or an animated bar when the size is unknown.
 */
@Composable
fun LoadingPanel(tasks: List<LoadTask>, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        tasks.isNotEmpty(), modifier,
        enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        Column(
            Modifier
                .width(360.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Nova.Rail.copy(alpha = 0.96f))
                .border(1.dp, Nova.Subtle.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            tasks.forEach { TaskGauge(it) }
        }
    }
}

@Composable
private fun TaskGauge(task: LoadTask) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(task.label, style = MaterialTheme.typography.labelLarge, color = Nova.Foreground,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            task.fraction?.let {
                Spacer(Modifier.width(8.dp))
                Text("${(it * 100).toInt()} %", style = MaterialTheme.typography.labelLarge, color = Nova.Accent)
            }
        }
        Spacer(Modifier.height(6.dp))
        val fraction = task.fraction
        if (fraction == null) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = Nova.Accent, trackColor = Nova.Subtle.copy(alpha = 0.5f),
            )
        } else {
            val animated by animateFloatAsState(fraction, tween(300), label = "gauge")
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Nova.Subtle.copy(alpha = 0.5f))) {
                Box(Modifier.fillMaxWidth(animated).height(6.dp).background(Nova.Accent))
            }
        }
        if (task.detail.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(task.detail, style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
