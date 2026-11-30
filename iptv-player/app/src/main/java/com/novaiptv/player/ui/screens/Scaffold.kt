package com.novaiptv.player.ui.screens

import com.novaiptv.player.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.Route
import com.novaiptv.player.ui.Section
import com.novaiptv.player.ui.components.CastButton
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.focusGlow
import com.novaiptv.player.ui.components.formatTime
import com.novaiptv.player.ui.components.rememberNow
import com.novaiptv.player.ui.theme.Nova

/** Starts the system voice recognizer and returns the spoken text. */
val LocalVoiceSearch = compositionLocalOf<((String) -> Unit) -> Unit> { {} }

enum class RailItem(val label: String, val icon: ImageVector, val route: Route) {
    HOME(tr("Home"), Icons.Outlined.Home, Route.Home),
    LIVE(tr("Live TV"), Icons.Outlined.LiveTv, Route.Channels(Section.LIVE)),
    MOVIES(tr("Movies"), Icons.Outlined.Movie, Route.Movies),
    SERIES(tr("TV Shows"), Icons.Outlined.Tv, Route.Series),
    RADIO("Radio", Icons.Outlined.Radio, Route.Channels(Section.RADIO)),
    RECORDINGS(tr("Recordings"), Icons.Outlined.VideoLibrary, Route.Recordings),
    SETTINGS(tr("Settings"), Icons.Outlined.Settings, Route.Settings),
}

/** Left navigation rail + page content, on the layered dark background. */
@Composable
fun NovaScaffold(vm: AppViewModel, selected: RailItem?, content: @Composable BoxScope.() -> Unit) {
    Row(Modifier.fillMaxSize().background(Nova.Background).background(Nova.backgroundBrush)) {
        Column(
            Modifier.fillMaxHeight().width(76.dp).background(Nova.Rail).padding(vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.6f))
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val disabled by vm.disabledFeatures.collectAsState()
                RailItem.entries.filter { item ->
                    when (item) {
                        RailItem.MOVIES -> com.novaiptv.player.data.Feature.MOVIES !in disabled
                        RailItem.SERIES -> com.novaiptv.player.data.Feature.SERIES !in disabled
                        RailItem.RADIO -> com.novaiptv.player.data.Feature.RADIO !in disabled
                        RailItem.RECORDINGS -> com.novaiptv.player.data.Feature.RECORDINGS !in disabled
                        RailItem.SETTINGS -> !vm.isKidsProfile
                        else -> true
                    }
                }.forEach { item ->
                    RailButton(item.icon, item.label, selected = item == selected) { vm.navigateTop(item.route) }
                }
            }
            Spacer(Modifier.weight(1f))
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.05f)))
        Box(Modifier.weight(1f).fillMaxHeight(), content = content)
    }
}

@Composable
private fun RailButton(icon: ImageVector, label: String, selected: Boolean, circle: Boolean = false, onClick: () -> Unit) {
    val shape = if (circle) CircleShape else RoundedCornerShape(12.dp)
    Box(contentAlignment = Alignment.CenterStart) {
        FocusSurface(
            onClick, Modifier.size(48.dp).then(if (selected) Modifier.focusGlow(true, shape) else Modifier), shape,
            color = if (selected) Nova.Accent.copy(alpha = 0.16f) else if (circle) Nova.Card else Color.Transparent,
            focusedColor = Nova.CardHigh, focusScale = Nova.FOCUS_SCALE, contentDescription = label,
        ) { active ->
            Icon(
                icon, label, modifier = Modifier.align(Alignment.Center).size(24.dp),
                tint = if (selected) Nova.Accent else if (active) Nova.Foreground else Nova.MutedForeground,
            )
        }
    }
}

/**
 * Header: mic + search field (searching only the current section) on the left;
 * clock, cast, profile on the right. Pass [onQueryChange] = null for no search field.
 */
@Composable
fun TopBar(
    vm: AppViewModel,
    query: String = "",
    onQueryChange: ((String) -> Unit)? = null,
    placeholder: String = tr("Search"),
    modifier: Modifier = Modifier,
) {
    val voice = LocalVoiceSearch.current
    val now = rememberNow()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (onQueryChange != null) Row(
            Modifier.widthIn(max = 380.dp).weight(1f, fill = false).clip(RoundedCornerShape(50)).background(Nova.Card),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (vm.on(com.novaiptv.player.data.Feature.VOICE_SEARCH)) {
                FocusSurface({ voice { onQueryChange(it) } }, Modifier.size(44.dp), CircleShape,
                    color = Nova.CardHigh, contentDescription = tr("Voice search")) {
                    Icon(Icons.Rounded.Mic, tr("Voice search"), tint = Nova.Foreground, modifier = Modifier.align(Alignment.Center).size(20.dp))
                }
            } else Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query, onValueChange = onQueryChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Nova.Foreground),
                cursorBrush = SolidColor(Nova.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { }),
                modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                decorationBox = { inner ->
                    Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground)
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) FocusSurface({ onQueryChange("") }, Modifier.size(44.dp), CircleShape,
                color = Nova.Card, contentDescription = tr("Clear search")) {
                Icon(Icons.Rounded.Close, tr("Clear search"), tint = Nova.MutedForeground, modifier = Modifier.align(Alignment.Center).size(18.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Text(formatTime(now), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
        if (vm.playback.castSupported && vm.on(com.novaiptv.player.data.Feature.CHROMECAST)) {
            Spacer(Modifier.width(14.dp))
            CastButton(size = 44.dp)
        }
        Spacer(Modifier.width(14.dp))
        ProfileButton(vm, compact = true)
    }
}

@Composable
fun Avatar(size: Dp = 44.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(Nova.Live), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Person, contentDescription = tr("Profile"), tint = Color.White, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = Nova.Foreground, modifier = modifier.padding(bottom = 10.dp))
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

/** Gradient scrim used over hero backdrops (left and bottom fade to the background). */
fun Modifier.heroScrim(): Modifier = this
    .background(
        androidx.compose.ui.graphics.Brush.horizontalGradient(
            0f to Nova.Background, 0.35f to Nova.Background.copy(alpha = 0.85f), 0.7f to Color.Transparent,
        ),
    )
    .background(
        androidx.compose.ui.graphics.Brush.verticalGradient(
            0.5f to Color.Transparent, 1f to Nova.Background,
        ),
    )


/**
 * Language filter chips (All, FR, EN, ES, IT…). Multi-select; the choice is saved and shared
 * by Live TV, Movies and TV Shows.
 */
@Composable
fun LanguageBar(vm: AppViewModel, available: List<String>, modifier: Modifier = Modifier) {
    val selected by vm.languages.collectAsState()
    if (!vm.on(com.novaiptv.player.data.Feature.LANGUAGE_FILTER)) return
    if (available.size <= 1 && selected.isEmpty()) return
    androidx.compose.foundation.lazy.LazyRow(
        modifier, horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item {
            Icon(Icons.Rounded.Language, tr("Language"), tint = Nova.MutedForeground, modifier = Modifier.size(20.dp))
        }
        item { com.novaiptv.player.ui.components.Chip(tr("Tous"), selected.isEmpty()) { vm.toggleLanguage(null) } }
        // Keep selected languages visible even when the current list has none of them.
        val codes = (available + selected.filter { it !in available }).distinct()
        items(codes.size) { i ->
            val code = codes[i]
            com.novaiptv.player.ui.components.Chip(com.novaiptv.player.data.Languages.label(code), code in selected) {
                vm.toggleLanguage(code)
            }
        }
    }
}
