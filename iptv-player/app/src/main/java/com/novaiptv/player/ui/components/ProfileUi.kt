package com.novaiptv.player.ui.components

import com.novaiptv.player.i18n.tr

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.novaiptv.player.data.Avatars
import com.novaiptv.player.data.Profile
import com.novaiptv.player.ui.theme.Nova
import kotlinx.coroutines.delay

/**
 * Glassmorphism surface (UI/UX Pro Max "glassmorphism" style): translucent white 8–12 %,
 * 1 px light border, a soft top sheen for depth.
 */
fun Modifier.glass(shape: Shape, strength: Float = 1f): Modifier = this
    .clip(shape)
    .background(Nova.Glass.copy(alpha = 0.06f * strength))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.05f * strength), Color.Transparent)))
    .border(1.dp, Nova.GlassBorder.copy(alpha = (0.12f * strength).coerceAtMost(0.3f)), shape)

fun avatarIcon(name: String?): ImageVector? = when (name) {
    "face" -> Icons.Rounded.Face
    "child" -> Icons.Rounded.ChildCare
    "pets" -> Icons.Rounded.Pets
    "game" -> Icons.Rounded.SportsEsports
    "music" -> Icons.Rounded.MusicNote
    "sport" -> Icons.Rounded.SportsSoccer
    "star" -> Icons.Rounded.Star
    "rocket" -> Icons.Rounded.RocketLaunch
    "movie" -> Icons.Rounded.Movie
    "guest" -> Icons.Rounded.TheaterComedy
    else -> null
}

/** Gradient avatar with the profile's icon or initial. */
@Composable
fun ProfileAvatar(profile: Profile, size: Dp, modifier: Modifier = Modifier) {
    val (a, b) = Avatars.GRADIENTS[profile.color.mod(Avatars.GRADIENTS.size)]
    Box(modifier.size(size)) {
        val picture = com.novaiptv.player.data.AvatarLibrary.drawable(profile.icon)
        if (picture != null) {
            // Illustrated avatar from the library.
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(picture), profile.label,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape).background(Nova.Surface)
                    .border(2.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            )
        } else Box(
            Modifier.fillMaxSize().clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(a), Color(b))))
                .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Soft highlight for a 3D feel.
            Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent))))
            val icon = avatarIcon(profile.icon)
            if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.52f))
            else Text(
                profile.name.trim().take(1).uppercase().ifBlank { "?" },
                color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp,
            )
        }
        // Lock badge outside the circle's clip so it is fully visible.
        if (profile.hasPin) Box(
            Modifier.align(Alignment.BottomEnd).size(size * 0.32f).clip(CircleShape).background(Nova.Background)
                .border(1.5.dp, Color.White.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Lock, tr("Locked"), tint = Nova.Foreground, modifier = Modifier.size(size * 0.18f)) }
    }
}

/** tr("Enfant") badge. */
@Composable
fun KidsBadge() {
    Text(
        tr("Enfant"), style = MaterialTheme.typography.labelMedium, color = Nova.Kids,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Nova.Kids.copy(alpha = 0.8f), RoundedCornerShape(50))
            .background(Nova.Kids.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/**
 * 4-digit PIN pad usable with the remote (D-pad + OK) or touch. Calls [onPin] when 4 digits are
 * entered; shows [error] (and clears) when the parent rejects it.
 */
@Composable
fun PinDialog(title: String, subtitle: String, error: Boolean, onPin: (String) -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    LaunchedEffect(error) { if (error) { delay(150); pin = "" } }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card)).background(Nova.Surface)
                .glass(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
            Text(if (error) tr("Code incorrect, réessayez") else subtitle, style = MaterialTheme.typography.bodyMedium,
                color = if (error) Nova.Live else Nova.MutedForeground)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(4) { i ->
                    Box(Modifier.size(16.dp).clip(CircleShape)
                        .background(if (i < pin.length) Nova.Accent else Color.White.copy(alpha = 0.15f)))
                }
            }
            Spacer(Modifier.height(20.dp))
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫")
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    row.forEach { k ->
                        if (k.isEmpty()) Spacer(Modifier.size(64.dp)) else FocusSurface(
                            {
                                if (k == "⌫") pin = pin.dropLast(1)
                                else if (pin.length < 4) {
                                    pin += k
                                    if (pin.length == 4) onPin(pin)
                                }
                            },
                            (if (k == "1") Modifier.focusRequester(first) else Modifier).size(64.dp),
                            CircleShape, color = Color.White.copy(alpha = 0.08f), focusScale = Nova.FOCUS_SCALE,
                            contentDescription = if (k == "⌫") tr("Effacer") else k,
                        ) {
                            if (k == "⌫") Icon(Icons.AutoMirrored.Rounded.Backspace, tr("Effacer"), tint = Nova.Foreground,
                                modifier = Modifier.align(Alignment.Center).size(22.dp))
                            else Text(k, style = MaterialTheme.typography.headlineMedium, color = Nova.Foreground,
                                modifier = Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
            PillButton(tr("Annuler"), null, onDismiss)
        }
    }
}
