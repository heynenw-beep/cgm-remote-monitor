package com.novaiptv.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaiptv.player.data.Profile
import com.novaiptv.player.ui.components.Chip
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.KidsBadge
import com.novaiptv.player.ui.components.NovaSwitch
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.components.ProfileAvatar
import com.novaiptv.player.ui.theme.Nova
import com.novaiptv.player.ui.theme.Radius

/** The design-system board rebuilt from the app's real components (screenshot only). */
@Composable
fun DesignKit() {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Nova.Background).background(Nova.backgroundBrush).padding(32.dp)) {
        Column {
            Text("IPTV DESIGN SYSTEM", style = MaterialTheme.typography.displayMedium.copy(fontSize = 34.sp), color = Nova.Foreground)
            Text("Component Kit & UI Assets — V1.0", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal), color = Nova.MutedForeground)
            Spacer(Modifier.height(18.dp))
            Text("BOUTONS PRINCIPAUX (NORMAL / FOCUS)", style = MaterialTheme.typography.labelLarge, color = Nova.MutedForeground)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(Triple("DIRECT TV", Icons.Outlined.LiveTv, true), Triple("SÉRIES TV", Icons.Outlined.ViewCarousel, false),
                    Triple("FILMS", Icons.Outlined.Movie, false)).forEach { (t, i, f) -> Tile(t, i, if (f) Modifier.focusRequester(focus) else Modifier) }
            }
            Spacer(Modifier.height(18.dp))
            Text("BOUTONS D'ACTION & TOGGLE", style = MaterialTheme.typography.labelLarge, color = Nova.MutedForeground)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton("Regarder", Icons.Rounded.PlayArrow, {}, primary = true)
                PillButton("Épisodes", null, {})
                PillButton("Gérer les profils", Icons.Outlined.Settings, {})
                Spacer(Modifier.width(14.dp))
                Chip("Tous", true) {}; Chip("4K UHD", false) {}; Chip("Action", false) {}
                Spacer(Modifier.width(14.dp))
                NovaSwitch(true)
            }
            Spacer(Modifier.height(22.dp))
            Text("AVATARS & PROFILS", style = MaterialTheme.typography.labelLarge, color = Nova.MutedForeground)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                (Profile.DEFAULTS + Profile.GUEST).forEach { p ->
                    Box(Modifier.size(130.dp, 128.dp).clip(RoundedCornerShape(Radius.Profile)).background(Nova.Glass)
                        .border(1.dp, Nova.GlassBorder, RoundedCornerShape(Radius.Profile))) {
                        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            ProfileAvatar(p, 64.dp); Spacer(Modifier.height(8.dp))
                            Text(p.name, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
                        }
                        if (p.kids) Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { KidsBadge() }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Color Palette", style = MaterialTheme.typography.labelLarge, color = Nova.MutedForeground)
                (listOf(Nova.Accent) + Nova.Palette).forEach { Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(it)) }
            }
        }
    }
}

@Composable
private fun Tile(title: String, icon: ImageVector, modifier: Modifier) {
    FocusSurface({}, modifier.size(210.dp, 118.dp), RoundedCornerShape(Radius.Card), color = Nova.Glass,
        focusedColor = Nova.Accent.copy(alpha = 0.12f), contentDescription = title) { active ->
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = if (active) Nova.Accent else Nova.Foreground, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
        }
    }
}
