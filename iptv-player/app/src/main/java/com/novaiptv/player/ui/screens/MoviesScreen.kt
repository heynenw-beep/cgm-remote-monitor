package com.novaiptv.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.Titles
import com.novaiptv.player.data.WatchProgress
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.components.Chip
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.components.Poster
import com.novaiptv.player.ui.components.ProgressLine
import com.novaiptv.player.ui.components.Tag
import com.novaiptv.player.ui.components.formatShort
import com.novaiptv.player.ui.theme.Nova

private const val ALL = "\u0000all"
private const val CONTINUE = "\u0000continue"
private const val WATCHLIST = "\u0000watchlist"

/** Movies: hero for the focused title, filter chips, poster row. */
@Composable
fun MoviesScreen(vm: AppViewModel) {
    val library by vm.library.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val progress by vm.progress.collectAsState()
    var filter by rememberSaveable { mutableStateOf(ALL) }
    val groups = remember(library) { library.movies.map { it.group }.distinct() }
    val movies = remember(library, filter, favorites, progress) {
        when (filter) {
            ALL -> library.movies
            CONTINUE -> library.movies.filter { progress[it.key]?.inProgress == true }
                .sortedByDescending { progress[it.key]?.updated }
            WATCHLIST -> library.movies.filter { it.key in favorites }
            else -> library.movies.filter { it.group == filter }
        }
    }
    var selected by remember(movies) { mutableStateOf(movies.firstOrNull()) }
    val firstPoster = remember { FocusRequester() }
    LaunchedEffect(movies.isNotEmpty()) { if (movies.isNotEmpty()) runCatching { firstPoster.requestFocus() } }

    NovaScaffold(vm, RailItem.MOVIES) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenH = maxHeight
            val hero = selected
            if (hero != null) {
                Poster(hero.name, hero.logo, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.6f).fillMaxHeight(0.82f), backdrop = true)
                Box(Modifier.fillMaxSize().heroScrim())
            }
            Column(Modifier.fillMaxSize().padding(start = 36.dp, top = 30.dp)) {
                if (hero == null) {
                    Text("Movies", style = MaterialTheme.typography.displayMedium, color = Nova.Foreground)
                    Text(
                        if (library.movies.isEmpty()) "Your playlists don't contain movies." else "Nothing in this list yet.",
                        style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground,
                    )
                } else {
                    MovieHero(hero, progress[hero.key], hero.key in favorites, Modifier.fillMaxWidth(0.55f),
                        onPlay = { vm.play(hero) }, onWatchlist = { vm.toggleFavorite(hero) })
                }
                Spacer(Modifier.weight(1f))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 36.dp, top = 6.dp, bottom = 6.dp)) {
                    item { Chip("All", filter == ALL) { filter = ALL } }
                    if (progress.values.any { it.inProgress }) item { Chip("Continue", filter == CONTINUE) { filter = CONTINUE } }
                    item { Chip("Watchlist", filter == WATCHLIST) { filter = WATCHLIST } }
                    items(groups) { g -> Chip(g, filter == g) { filter = g } }
                }
                VSpace(12.dp)
                val posterH = (screenH * 0.36f).coerceIn(150.dp, 230.dp)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(end = 36.dp, top = 12.dp, bottom = 24.dp),
                ) {
                    itemsIndexed(movies, key = { _, m -> m.key }) { index, movie ->
                        PosterCard(
                            movie, progress[movie.key], posterH,
                            (if (index == 0) Modifier.focusRequester(firstPoster) else Modifier)
                                .onFocusChanged { if (it.isFocused) selected = movie },
                        ) { vm.play(movie) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieHero(
    movie: Channel,
    progress: WatchProgress?,
    inWatchlist: Boolean,
    modifier: Modifier,
    onPlay: () -> Unit,
    onWatchlist: () -> Unit,
) {
    Column(modifier) {
        Text(
            Titles.clean(movie.name).uppercase(), style = MaterialTheme.typography.displayMedium, color = Nova.Foreground,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(movie.group, style = MaterialTheme.typography.titleLarge, color = Nova.Accent, maxLines = 1)
        VSpace(6.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val meta = listOfNotNull(
                Titles.year(movie.name)?.toString(),
                progress?.duration?.takeIf { it > 0 }?.let(::formatShort),
            ).joinToString("  •  ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodyLarge, color = Nova.Foreground)
            movie.quality?.let { Tag(if (it == "4K") "4K Ultra HD" else it) }
        }
        if (progress?.inProgress == true) {
            VSpace(10.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressLine(progress.fraction, Modifier.width(220.dp))
                Spacer(Modifier.width(10.dp))
                Text("${formatShort(progress.remaining)} left", style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
            }
        }
        VSpace(16.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(if (progress?.inProgress == true) "Resume" else "Watch Now", Icons.Rounded.PlayArrow, onPlay, primary = true)
            PillButton(if (inWatchlist) "In Watchlist" else "Watchlist", if (inWatchlist) Icons.Rounded.Check else Icons.Rounded.Add, onWatchlist)
        }
    }
}

/** 2:3 poster with title, year badge and watch progress. */
@Composable
fun PosterCard(movie: Channel, progress: WatchProgress?, height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    FocusSurface(onClick, modifier.width(height * 0.68f).height(height), shape, focusScale = 1.06f, contentDescription = movie.name) {
        Poster(Titles.clean(movie.name), movie.logo, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))))
        Titles.year(movie.name)?.let {
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { Tag(it.toString(), Color.Black.copy(alpha = 0.6f), Nova.Foreground, outlined = false) }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp)) {
            Text(Titles.clean(movie.name), style = MaterialTheme.typography.labelLarge, color = Nova.Foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (progress?.inProgress == true) {
                Spacer(Modifier.height(6.dp))
                ProgressLine(progress.fraction, Modifier.fillMaxWidth())
            }
        }
    }
}
