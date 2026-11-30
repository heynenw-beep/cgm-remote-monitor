package com.novaiptv.player.ui.screens

import com.novaiptv.player.i18n.tr

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.novaiptv.player.data.Avatars
import com.novaiptv.player.data.Profile
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.Route
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.KidsBadge
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.components.PinDialog
import com.novaiptv.player.ui.components.ProfileAvatar
import com.novaiptv.player.ui.components.avatarIcon
import com.novaiptv.player.ui.components.focusGlow
import com.novaiptv.player.ui.components.formatTime
import com.novaiptv.player.ui.components.glass
import com.novaiptv.player.ui.components.rememberNow
import com.novaiptv.player.ui.theme.Nova
import com.novaiptv.player.ui.components.NovaSwitch

/** Vibrant layered background so the glass cards read (glassmorphism needs colour behind). */
@Composable
fun GlowBackground(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize()
            .background(Nova.Background).background(Nova.backgroundBrush)
            .background(Brush.radialGradient(listOf(Nova.Accent.copy(alpha = 0.16f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(250f, 120f), radius = 900f))
            .background(Brush.radialGradient(listOf(Nova.AccentBlue.copy(alpha = 0.16f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(3000f, 2000f), radius = 1600f)),
    ) { content() }
}

/** Selects a profile, asking for its PIN first when it has one. */
@Composable
private fun rememberProfileOpener(vm: AppViewModel, then: (Profile) -> Unit = vm::selectProfile): (Profile) -> Unit {
    var asking by remember { mutableStateOf<Profile?>(null) }
    var wrong by remember { mutableStateOf(false) }
    asking?.let { p ->
        PinDialog(tr("Profil {0}", p.label), tr("Entrez le code à 4 chiffres"), wrong,
            onPin = { pin -> if (p.checkPin(pin)) { asking = null; wrong = false; then(p) } else wrong = !wrong },
            onDismiss = { asking = null })
    }
    return { p -> if (p.hasPin) { wrong = false; asking = p } else then(p) }
}

/** tr("Qui regarde ?") — first screen at start-up and when switching profile. */
@Composable
fun ProfilesScreen(vm: AppViewModel) {
    val profiles by vm.profiles.collectAsState()
    val active by vm.activeProfile.collectAsState()
    val open = rememberProfileOpener(vm)
    val first = remember { FocusRequester() }
    LaunchedEffect(profiles.size) { runCatching { first.requestFocus() } }

    GlowBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ProfilesHeader(vm, showSettings = !active.kids)
            Spacer(Modifier.weight(0.6f))
            Text(tr("Qui regarde ?"), style = MaterialTheme.typography.displayMedium.copy(fontSize = 52.sp), color = Nova.Foreground)
            Spacer(Modifier.height(6.dp))
            Text(tr("Favoris, historiques et reprises personnalisés par utilisateur"),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal), color = Nova.MutedForeground)
            Spacer(Modifier.height(36.dp))
            // Cards shrink to fit every profile on one line (up to 6 profiles + guest).
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val n = profiles.size
                val w = ((maxWidth - 22.dp * (n - 1) - 48.dp) / n).coerceIn(120.dp, 176.dp)
                Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)) {
                    profiles.forEach { p ->
                        ProfileCard(p, Modifier.then(if (p.id == active.id) Modifier.focusRequester(first) else Modifier), width = w) { open(p) }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (!active.kids) GlassPill(tr("Gérer les profils"), Icons.Outlined.Settings) { vm.navigate(Route.ManageProfiles) }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ProfilesHeader(vm: AppViewModel, showSettings: Boolean) {
    val now = rememberNow()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        com.novaiptv.player.ui.components.BrandLogo(height = 44.dp)
        Spacer(Modifier.weight(1f))
        Text(formatTime(now), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
        if (showSettings) {
            Spacer(Modifier.width(16.dp))
            FocusSurface({ vm.navigate(Route.Settings) }, Modifier.size(44.dp), CircleShape, color = Color.Transparent,
                focusedColor = Nova.Card, contentDescription = tr("Réglages")) {
                Icon(Icons.Outlined.Settings, tr("Réglages"), tint = Nova.Foreground, modifier = Modifier.align(Alignment.Center).size(24.dp))
            }
        }
    }
}

/** Big glass card: avatar, name, tr("Enfant") badge; cyan glow when focused. */
@Composable
private fun ProfileCard(p: Profile, modifier: Modifier = Modifier, width: Dp = 176.dp, badge: @Composable () -> Unit = {}, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) Nova.FOCUS_SCALE else 1f, label = "card")
    val shape = RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Profile)
    Box(
        modifier.scale(scale).focusGlow(focused, shape).size(width, width * 1.06f)
            .glass(shape, if (focused) 1.6f else 1f)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = p.label, onClick = onClick),
    ) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            ProfileAvatar(p, width * 0.52f)
            Spacer(Modifier.height(width * 0.03f))
            Spacer(Modifier.height(width * 0.08f))
            Text(p.label, style = MaterialTheme.typography.titleLarge, color = if (focused) Nova.Foreground else Nova.Foreground.copy(alpha = 0.85f),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (p.kids) Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { KidsBadge() }
        Box(Modifier.align(Alignment.TopStart).padding(10.dp)) { badge() }
    }
}

@Composable
private fun GlassPill(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(50)
    Row(
        modifier.scale(if (focused) Nova.FOCUS_SCALE else 1f).focusGlow(focused, shape).glass(shape, if (focused) 1.6f else 1f)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
        if (icon != null) {
            Spacer(Modifier.width(10.dp))
            Icon(icon, null, tint = Nova.MutedForeground, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------------------------------------------------------------- manage / edit

/** Add, edit (name, avatar, kids, PIN) and delete profiles. */
@Composable
fun ManageProfilesScreen(vm: AppViewModel) {
    val profiles by vm.profiles.collectAsState()
    val ask by vm.askProfileOnStart.collectAsState()
    var editing by remember { mutableStateOf<Profile?>(null) }
    // Editing a PIN-protected profile needs its PIN.
    val openEditor = rememberProfileOpener(vm) { editing = it }
    val editable = profiles.filterNot { it.isGuest }

    GlowBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ProfilesHeader(vm, showSettings = false)
            Spacer(Modifier.weight(0.5f))
            Text(tr("Gérer les profils"), style = MaterialTheme.typography.displayMedium, color = Nova.Foreground)
            Text(tr("Choisissez un profil à modifier"), style = MaterialTheme.typography.titleMedium, color = Nova.MutedForeground)
            Spacer(Modifier.height(28.dp))
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val n = editable.size + if (editable.size < 6) 1 else 0
                val w = ((maxWidth - 22.dp * (n - 1) - 48.dp) / n).coerceIn(120.dp, 176.dp)
                Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)) {
                    editable.forEach { p ->
                        ProfileCard(p, width = w, badge = {
                            Box(Modifier.size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Edit, tr("Modifier"), tint = Nova.Foreground, modifier = Modifier.size(16.dp))
                            }
                        }) { openEditor(p) }
                    }
                    if (editable.size < 6) {
                        val newProfile = remember(editable.size) {
                            Profile.new("", editable.size % (Avatars.GRADIENTS.size - 1), null, kids = false)
                        }
                        AddCard(w) { editing = newProfile }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Demander qui regarde au démarrage"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
                Spacer(Modifier.width(14.dp))
                FocusSurface({ vm.setAskProfileOnStart(!ask) }, shape = RoundedCornerShape(50), color = Color.Transparent,
                    focusedColor = Nova.Card, contentDescription = tr("Demander au démarrage")) {
                    NovaSwitch(ask, Modifier.padding(4.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            GlassPill(tr("Terminé"), Icons.Rounded.Check) { vm.back() }
            Spacer(Modifier.height(10.dp))
        }
    }
    editing?.let { p ->
        ProfileEditor(
            p, isNew = editable.none { it.id == p.id }, canDelete = p.id != Profile.DEFAULT_ID && editable.any { it.id == p.id },
            onSave = { vm.saveProfile(it); editing = null },
            onDelete = { vm.deleteProfile(p.id); editing = null },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun AddCard(width: Dp, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Profile)
    Box(
        Modifier.scale(if (focused) Nova.FOCUS_SCALE else 1f).focusGlow(focused, shape).size(width, width * 1.06f).glass(shape, 0.6f)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = tr("Ajouter un profil"), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(width * 0.52f).clip(CircleShape).border(2.dp, Color.White.copy(alpha = 0.3f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, null, tint = Nova.Foreground, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(tr("Ajouter"), style = MaterialTheme.typography.titleLarge, color = Nova.MutedForeground)
        }
    }
}

@Composable
private fun switchColors() = SwitchDefaults.colors(
    checkedThumbColor = Nova.OnAccent, checkedTrackColor = Nova.Accent,
    uncheckedThumbColor = Nova.MutedForeground, uncheckedTrackColor = Nova.CardHigh,
)

@Composable
private fun ProfileEditor(
    initial: Profile, isNew: Boolean, canDelete: Boolean,
    onSave: (Profile) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit,
) {
    var p by remember(initial.id) { mutableStateOf(initial) }
    var settingPin by remember { mutableStateOf(false) }
    var pickingAvatar by remember { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { nameFocus.requestFocus() } }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 640.dp).clip(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card)).background(Nova.Surface).glass(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card))
                .verticalScroll(rememberScrollState()).padding(26.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(p.copy(name = p.name.ifBlank { "?" }), 72.dp)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (isNew) tr("Nouveau profil") else tr("Modifier le profil"), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
                    OutlinedTextField(
                        p.name, { p = p.copy(name = it.take(16)) }, singleLine = true,
                        placeholder = { Text(tr("Prénom")) }, modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Nova.Accent, unfocusedBorderColor = Nova.Subtle, cursorColor = Nova.Accent),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(tr("Couleur"), style = MaterialTheme.typography.labelLarge, color = Nova.MutedForeground)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(4.dp)) {
                items(Avatars.GRADIENTS.indices.toList()) { i ->
                    val (a, b) = Avatars.GRADIENTS[i]
                    FocusSurface({ p = p.copy(color = i) }, Modifier.size(40.dp), CircleShape,
                        color = Color.Transparent, focusScale = Nova.FOCUS_SCALE, contentDescription = "Couleur ${i + 1}") {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(Brush.linearGradient(listOf(Color(a), Color(b)))))
                        if (p.color == i) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(20.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Personnage"), style = MaterialTheme.typography.labelLarge, color = Nova.MutedForeground, modifier = Modifier.weight(1f))
                PillButton(tr("Aléatoire"), Icons.Rounded.Casino, { p = p.copy(icon = com.novaiptv.player.data.AvatarLibrary.random(p.icon)) })
                Spacer(Modifier.width(8.dp))
                PillButton(tr("Choisir un avatar"), Icons.Rounded.Edit, { pickingAvatar = true })
            }
            Spacer(Modifier.height(12.dp))
            Text(tr("Ou une icône sur la couleur choisie"), style = MaterialTheme.typography.labelLarge, color = Nova.MutedForeground)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(4.dp)) {
                items(Avatars.ICONS) { name ->
                    val selected = (p.icon ?: "letter") == name
                    FocusSurface({ p = p.copy(icon = name.takeIf { it != "letter" }) }, Modifier.size(44.dp), CircleShape,
                        color = if (selected) Nova.Accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f),
                        focusScale = Nova.FOCUS_SCALE, contentDescription = name) {
                        val icon = avatarIcon(name)
                        if (icon != null) Icon(icon, null, tint = Nova.Foreground, modifier = Modifier.align(Alignment.Center).size(22.dp))
                        else Text(p.name.take(1).uppercase().ifBlank { "A" }, color = Nova.Foreground, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            EditorToggle(tr("Profil enfant"), tr("Masque les contenus pour adultes (+18, XXX…)"), p.kids) { p = p.copy(kids = it, kidsOnly = it && p.kidsOnly) }
            if (p.kids) {
                Spacer(Modifier.height(8.dp))
                EditorToggle(tr("Uniquement jeunesse"), tr("Ne montre que les catégories enfants / famille / dessins animés"), p.kidsOnly) { p = p.copy(kidsOnly = it) }
            }
            Spacer(Modifier.height(10.dp))
            Text(tr("Daily viewing time"), style = MaterialTheme.typography.labelLarge, color = Nova.MutedForeground)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                items(listOf(0, 30, 60, 90, 120, 180)) { m ->
                    com.novaiptv.player.ui.components.Chip(if (m == 0) tr("No limit") else if (m < 60) "$m min" else "${m / 60} h" + (if (m % 60 > 0) " ${m % 60}" else ""),
                        p.dailyLimit == m) { p = p.copy(dailyLimit = m) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (p.hasPin) Icons.Rounded.Lock else Icons.Rounded.LockOpen, null, tint = Nova.MutedForeground)
                Spacer(Modifier.width(10.dp))
                Text(if (p.hasPin) tr("Code PIN activé") else tr("Pas de code PIN"), style = MaterialTheme.typography.bodyLarge,
                    color = Nova.Foreground, modifier = Modifier.weight(1f))
                PillButton(if (p.hasPin) tr("Changer") else tr("Définir un code"), null, { settingPin = true })
                if (p.hasPin) {
                    Spacer(Modifier.width(8.dp))
                    PillButton(tr("Retirer"), null, { p = p.withPin(null) })
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("Enregistrer"), Icons.Rounded.Check, { if (p.name.isNotBlank()) onSave(p.copy(name = p.name.trim())) }, primary = true)
                PillButton(tr("Annuler"), null, onDismiss)
                if (canDelete) PillButton(tr("Supprimer"), Icons.Rounded.Delete, onDelete)
            }
        }
    }
    if (pickingAvatar) AvatarPicker(
        p.icon,
        onPick = { p = p.copy(icon = it); pickingAvatar = false },
        onDismiss = { pickingAvatar = false },
        onRandom = { p = p.copy(icon = it) },
    )
    if (settingPin) PinDialog(tr("Nouveau code PIN"), tr("4 chiffres pour verrouiller ce profil"), false,
        onPin = { pin -> p = p.withPin(pin); settingPin = false }, onDismiss = { settingPin = false })
}

@Composable
private fun EditorToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    FocusSurface({ onChange(!checked) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.05f), focusScale = Nova.FOCUS_SCALE, contentDescription = title) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = Nova.Foreground)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
            }
            NovaSwitch(checked)
        }
    }
}

// ---------------------------------------------------------------- header pill + floating menu

/**
 * Active-profile pill (avatar + name + chevron) opening a floating tr("Qui regarde ?") menu to switch
 * profile in one click. [compact] shows only the avatar.
 */
@Composable
fun ProfileButton(vm: AppViewModel, compact: Boolean = false, size: Dp = 44.dp) {
    val active by vm.activeProfile.collectAsState()
    var open by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(50)
    Box {
        Row(
            Modifier.scale(if (focused) Nova.FOCUS_SCALE else 1f).focusGlow(focused || open, shape).glass(shape, if (focused) 1.6f else 1f)
                .clickable(interaction, indication = null, role = Role.Button, onClickLabel = tr("Changer de profil")) { open = true }
                .padding(start = 4.dp, end = if (compact) 4.dp else 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(active, size - 8.dp)
            if (!compact) {
                Spacer(Modifier.width(10.dp))
                Text(active.label, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground, maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Nova.MutedForeground, modifier = Modifier.size(20.dp))
            }
        }
        if (open) ProfileMenu(vm, active) { open = false }
    }
}

@Composable
private fun ProfileMenu(vm: AppViewModel, active: Profile, onClose: () -> Unit) {
    val profiles by vm.profiles.collectAsState()
    val switchTo = rememberProfileOpener(vm) { onClose(); vm.selectProfile(it) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Popup(
        alignment = Alignment.TopEnd, offset = IntOffset(0, 140),
        onDismissRequest = onClose, properties = PopupProperties(focusable = true),
    ) {
        Column(
            Modifier.width(300.dp).clip(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card)).background(Nova.Surface)
                .glass(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(tr("QUI REGARDE ?"), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp),
                color = Nova.MutedForeground, modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 6.dp))
            profiles.forEach { p ->
                val isActive = p.id == active.id
                FocusSurface(
                    { if (isActive) onClose() else switchTo(p) },
                    (if (isActive) Modifier.focusRequester(first) else Modifier).fillMaxWidth(), RoundedCornerShape(14.dp),
                    color = if (isActive) Nova.Accent.copy(alpha = 0.10f) else Color.Transparent,
                    focusedColor = Color.White.copy(alpha = 0.10f), focusScale = Nova.FOCUS_SCALE, contentDescription = p.label,
                ) {
                    Row(
                        Modifier.then(if (isActive) Modifier.border(1.dp, Nova.Accent.copy(alpha = 0.7f), RoundedCornerShape(14.dp)) else Modifier)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProfileAvatar(p, 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(p.label, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground, modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p.kids) KidsBadge()
                        if (isActive) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.Check, tr("Profil actif"), tint = Nova.Accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(Color.White.copy(alpha = 0.1f)))
            FocusSurface({ onClose(); vm.navigate(Route.Profiles) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp),
                color = Color.Transparent, focusedColor = Color.White.copy(alpha = 0.10f), focusScale = Nova.FOCUS_SCALE,
                contentDescription = tr("Changer / Gérer les profils")) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Changer / Gérer les profils"), style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
                        modifier = Modifier.weight(1f))
                    Icon(Icons.Outlined.Settings, null, tint = Nova.MutedForeground, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** Avatar library: category chips and a grid of the 93 illustrated characters. */
@Composable
internal fun AvatarPicker(current: String?, onPick: (String) -> Unit, onDismiss: () -> Unit, onRandom: (String) -> Unit = {}) {
    val categories = com.novaiptv.player.data.AvatarLibrary.categories
    var category by remember {
        mutableStateOf(com.novaiptv.player.data.AvatarLibrary.categoryOf(current).coerceAtLeast(0))
    }
    // A random draw jumps to the drawn avatar's category; the picker stays open for another try.
    LaunchedEffect(current) {
        com.novaiptv.player.data.AvatarLibrary.categoryOf(current).takeIf { it >= 0 }?.let { category = it }
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(category) { runCatching { first.requestFocus() } }
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.9f).clip(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card)).background(Nova.Surface)
                .glass(RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card)).padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (current != null) {
                    ProfileAvatar(Profile("x", "", icon = current), 72.dp)
                    Spacer(Modifier.width(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(tr("Bibliothèque d'avatars"), style = MaterialTheme.typography.headlineMedium, color = Nova.Foreground)
                    Text(tr("{0} personnages", categories.sumOf { it.ids.size }), style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
                }
                PillButton(tr("Aléatoire"), Icons.Rounded.Casino, { onRandom(com.novaiptv.player.data.AvatarLibrary.random(current)) }, primary = true)
            }
            Spacer(Modifier.height(12.dp))
            // Opens scrolled to the category of the current avatar.
            val chips = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (category - 1).coerceAtLeast(0))
            LazyRow(state = chips, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                items(categories.indices.toList()) { i ->
                    com.novaiptv.player.ui.components.Chip(categories[i].title, i == category) { category = i }
                }
            }
            Spacer(Modifier.height(14.dp))
            val ids = categories[category].ids
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Size the avatars so a whole category (8–9) fits on one line.
            val cell = ((maxWidth - 14.dp * 8) / 9).coerceAtMost(104.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
                ids.forEachIndexed { i, id ->
                    val icon = com.novaiptv.player.data.AvatarLibrary.icon(id)
                    val selected = icon == current
                    FocusSurface({ onPick(icon) }, (if (i == 0) Modifier.focusRequester(first) else Modifier).size(cell), CircleShape,
                        color = Color.Transparent, outlined = false, contentDescription = "Avatar ${i + 1}") {
                        ProfileAvatar(Profile("x", "", icon = icon), cell)
                        if (selected) Box(Modifier.fillMaxSize().border(3.dp, Nova.Accent, CircleShape))
                    }
                }
            }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (current != null) PillButton(tr("Valider"), Icons.Rounded.Check, { onPick(current) }, primary = true)
                PillButton(tr("Fermer"), null, onDismiss)
            }
        }
    }
}
