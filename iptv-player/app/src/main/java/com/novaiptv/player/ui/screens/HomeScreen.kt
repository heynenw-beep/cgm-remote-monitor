package com.novaiptv.player.ui.screens

import com.novaiptv.player.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.Feature
import com.novaiptv.player.data.MovieTitle
import com.novaiptv.player.data.Show
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.Route
import com.novaiptv.player.ui.Section
import com.novaiptv.player.ui.components.CastButton
import com.novaiptv.player.ui.components.ChannelLogo
import com.novaiptv.player.ui.components.CircleIconButton
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.components.Poster
import com.novaiptv.player.ui.components.ProgressLine
import com.novaiptv.player.ui.components.Tag
import com.novaiptv.player.ui.components.formatTime
import com.novaiptv.player.ui.components.rememberNow
import com.novaiptv.player.ui.theme.Nova
import com.novaiptv.player.ui.components.NovaSwitch

/**
 * Home: three big tiles (Live TV, TV shows, Movies) side by side; under each, 5 favorites and/or
 * recently watched items; a switch at the bottom chooses favorites first or recent first.
 */
@Composable
fun HomeScreen(vm: AppViewModel) {
    val library by vm.library.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val history by vm.history.collectAsState()
    val progress by vm.progress.collectAsState()
    val recentFirst by vm.homeRecentFirst.collectAsState()
    val disabled by vm.disabledFeatures.collectAsState()
    vm.epgVersion.collectAsState().value
    val noPlaylist = playlists.isEmpty() && library.channels.isEmpty()
    val firstTile = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstTile.requestFocus() } }

    val tv = remember(library, favorites, history, recentFirst, disabled) { vm.homeTv(recentFirst) }
    val shows = remember(library, favorites, history, recentFirst, disabled) { vm.homeShows(recentFirst) }
    val movies = remember(library, favorites, history, recentFirst, disabled) { vm.homeMovies(recentFirst) }

    Box(Modifier.fillMaxSize().background(Nova.Background).background(Nova.backgroundBrush)) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 22.dp)) {
            val screenH = maxHeight
            Column(Modifier.fillMaxSize()) {
                HomeHeader(vm)
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    val tileH = (screenH * 0.36f).coerceIn(130.dp, 230.dp)
                    // ---- Live TV ----
                    HomeColumn(
                        Modifier.weight(1f), tr("DIRECT TV"), Icons.Outlined.LiveTv, tileH,
                        tileModifier = Modifier.focusRequester(firstTile),
                        heading = if (recentFirst) tr("RÉCENTS / FAVORIS") else tr("MES FAVORIS / RÉCENTS"),
                        caption = caption(tv.favorites, tv.recents, tr("TV favoris"), tr("Dernières chaînes regardées")),
                        onOpen = { vm.navigateTop(if (noPlaylist) Route.Settings else Route.Channels(Section.LIVE)) },
                        count = tv.items.size,
                    ) { i, w ->
                        val c = tv.items[i]
                        TvItem(vm, c, c.key in favorites, w) { vm.play(c) }
                    }
                    // ---- TV shows ----
                    if (Feature.SERIES !in disabled) HomeColumn(
                        Modifier.weight(1f), tr("SÉRIES TV"), Icons.Outlined.ViewCarousel, tileH,
                        heading = if (recentFirst) tr("REPRISES / FAVORIS") else tr("FAVORIS / REPRISES"),
                        caption = caption(shows.favorites, shows.recents, tr("Séries favorites"), tr("Dernières séries")),
                        onOpen = { vm.navigateTop(if (noPlaylist) Route.Settings else Route.Series) },
                        count = shows.items.size,
                    ) { i, w ->
                        val s = shows.items[i]
                        val p = s.episodes.mapNotNull { progress[it.channel.key] }.maxByOrNull { it.updated }
                        PosterItem(s.name, s.poster, w, p?.fraction, if (p?.inProgress == true) tr("Reprendre") else null,
                            vm.isFavoriteShow(s, favorites)) { vm.openShow(s) }
                    }
                    // ---- Movies ----
                    if (Feature.MOVIES !in disabled) HomeColumn(
                        Modifier.weight(1f), tr("FILMS"), Icons.Outlined.Movie, tileH,
                        heading = if (recentFirst) tr("RÉCEMMENT REGARDÉS") else tr("FAVORIS / RÉCENTS"),
                        caption = caption(movies.favorites, movies.recents, tr("Films favoris"), tr("Derniers films")),
                        onOpen = { vm.navigateTop(if (noPlaylist) Route.Settings else Route.Movies) },
                        count = movies.items.size,
                    ) { i, w ->
                        val t: MovieTitle = movies.items[i]
                        val p = t.versions.mapNotNull { progress[it.key] }.maxByOrNull { it.updated }
                        PosterItem(t.title, t.poster, w, p?.fraction,
                            when { p == null -> null; p.inProgress -> tr("{0}% vu", (p.fraction * 100).toInt()); else -> tr("Vu") },
                            t.versions.any { it.key in favorites }) { vm.playTitle(t) }
                    }
                }
                if (noPlaylist) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Ajoutez la playlist M3U de votre fournisseur pour commencer."),
                            style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground)
                        Spacer(Modifier.width(16.dp))
                        PillButton(tr("Ajouter une playlist"), Icons.Rounded.Add, { vm.navigateTop(Route.Settings) }, primary = true)
                    }
                } else {
                    PriorityToggle(recentFirst, vm.on(Feature.FAVORITES)) { vm.setHomeRecentFirst(it) }
                }
            }
        }
        if (library.loading) Row(Modifier.align(Alignment.BottomStart).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(14.dp), color = Nova.MutedForeground, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(tr("Mise à jour des playlists…"), style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
        }
    }
}

/** Caption under a row, e.g. "3 favoris · 2 récents", tr("Dernières séries regardées"), tr("Suggestions"). */
private fun caption(favs: Int, recents: Int, favLabel: String, recentLabel: String): String = when {
    favs > 0 && recents > 0 -> tr("{0} favoris · {1} récents", favs, recents)
    favs > 0 -> favLabel
    recents > 0 -> recentLabel
    else -> tr("Suggestions")
}

@Composable
private fun HomeHeader(vm: AppViewModel) {
    val now = rememberNow()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        if (vm.on(Feature.RADIO)) {
            CircleIconButton(Icons.Outlined.Radio, "Radio", { vm.navigateTop(Route.Channels(Section.RADIO)) }, size = 44.dp)
            Spacer(Modifier.width(12.dp))
        }
        if (vm.on(Feature.FAVORITES)) {
            CircleIconButton(Icons.Rounded.Star, tr("Favoris"), { vm.navigateTop(Route.Channels(Section.FAVORITES)) }, size = 44.dp, tint = Nova.Star)
            Spacer(Modifier.width(12.dp))
        }
        if (vm.on(Feature.RECORDINGS)) {
            CircleIconButton(Icons.Outlined.VideoLibrary, tr("Enregistrements"), { vm.navigateTop(Route.Recordings) }, size = 44.dp)
            Spacer(Modifier.width(12.dp))
        }
        if (!vm.isKidsProfile) {
            CircleIconButton(Icons.Outlined.Settings, tr("Réglages"), { vm.navigateTop(Route.Settings) }, size = 44.dp)
        }
        Spacer(Modifier.width(18.dp))
        Text(formatTime(now), style = MaterialTheme.typography.titleLarge, color = Nova.Foreground)
        if (vm.playback.castSupported && vm.on(Feature.CHROMECAST)) {
            Spacer(Modifier.width(14.dp))
            CastButton(size = 44.dp)
        }
        Spacer(Modifier.width(14.dp))
        ProfileButton(vm)
    }
}

/** One of the three columns: big tile, heading, 5 items, caption. */
@Composable
private fun HomeColumn(
    modifier: Modifier,
    title: String,
    icon: ImageVector,
    tileHeight: Dp,
    heading: String,
    caption: String,
    onOpen: () -> Unit,
    count: Int,
    tileModifier: Modifier = Modifier,
    item: @Composable (index: Int, width: Dp) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val itemW = (maxWidth - 8.dp * 4) / 5
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FocusSurface(
                onOpen, tileModifier.fillMaxWidth().height(tileHeight), RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Card),
                color = Nova.Glass, focusedColor = Nova.Accent.copy(alpha = 0.12f),
                focusScale = Nova.FOCUS_SCALE, contentDescription = title,
            ) { active ->
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.Transparent))))
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, null, tint = if (active) Nova.Accent else Nova.Foreground.copy(alpha = 0.85f), modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(title, style = MaterialTheme.typography.displayMedium.copy(fontSize = 34.sp, fontWeight = FontWeight.Bold),
                        color = Nova.Foreground, textAlign = TextAlign.Center, maxLines = 1)
                    Text(tr("Accéder"), style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(heading, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Nova.Foreground, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(count) { i -> item(i, itemW) }
            }
            Spacer(Modifier.height(6.dp))
            Text(caption, style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
        }
    }
}

@Composable
private fun TvItem(vm: AppViewModel, c: Channel, favorite: Boolean, width: Dp, onClick: () -> Unit) {
    val programme = vm.nowOn(c)
    FocusSurface(onClick, Modifier.width(width).aspectRatio(0.86f), RoundedCornerShape(10.dp),
        color = Nova.Card, focusScale = Nova.FOCUS_SCALE, contentDescription = c.name) {
        ChannelLogo(c, Modifier.fillMaxSize().padding(bottom = 18.dp), background = Color.Transparent)
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (c.hasEpg) Tag("EPG")
                Spacer(Modifier.weight(1f))
                if (favorite) Icon(Icons.Rounded.Star, null, tint = Nova.Star, modifier = Modifier.size(12.dp))
            }
            if (programme != null) {
                Spacer(Modifier.height(3.dp))
                ProgressLine(programme.progress(System.currentTimeMillis()), Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PosterItem(title: String, poster: String?, width: Dp, fraction: Float?, label: String?, favorite: Boolean, onClick: () -> Unit) {
    FocusSurface(onClick, Modifier.width(width).aspectRatio(0.68f), RoundedCornerShape(10.dp),
        focusScale = Nova.FOCUS_SCALE, contentDescription = title) {
        Poster(title, poster, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))))
        if (favorite) Icon(Icons.Rounded.Star, null, tint = Nova.Star, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(12.dp))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label ?: title, style = MaterialTheme.typography.labelSmall, color = Nova.Foreground, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            if (fraction != null) {
                Spacer(Modifier.height(3.dp))
                ProgressLine(fraction, Modifier.fillMaxWidth())
            }
        }
    }
}

/** iPhone-style switch: favorites first (off) / recent first (on). */
@Composable
private fun PriorityToggle(recentFirst: Boolean, favoritesEnabled: Boolean, onChange: (Boolean) -> Unit) {
    if (!favoritesEnabled) return
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Favoris en priorité"), style = MaterialTheme.typography.titleMedium,
            color = if (!recentFirst) Nova.Foreground else Nova.MutedForeground)
        Spacer(Modifier.width(16.dp))
        FocusSurface({ onChange(!recentFirst) }, shape = RoundedCornerShape(50), color = Color.Transparent,
            focusedColor = Nova.Card, focusScale = Nova.FOCUS_SCALE, contentDescription = tr("Priorité de l'accueil")) {
            // Mode selector (not on / off): the track stays accent in both positions.
            NovaSwitch(recentFirst, Modifier.padding(4.dp), alwaysActive = true)
        }
        Spacer(Modifier.width(16.dp))
        Text(tr("Récents en priorité"), style = MaterialTheme.typography.titleMedium,
            color = if (recentFirst) Nova.Foreground else Nova.MutedForeground)
    }
}
