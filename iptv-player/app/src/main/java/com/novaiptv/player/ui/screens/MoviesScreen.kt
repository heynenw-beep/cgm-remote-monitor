package com.novaiptv.player.ui.screens

import com.novaiptv.player.i18n.tr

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
import androidx.compose.material.icons.rounded.Movie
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
import com.novaiptv.player.data.MediaInfo
import com.novaiptv.player.data.MovieTitle
import com.novaiptv.player.data.Versions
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
private const val RECENT = "\u0000recent"
private const val CONTINUE = "\u0000continue"
private const val WATCHLIST = "\u0000watchlist"

/**
 * Movies: one entry per film (duplicates in other languages / qualities are merged), a hero for the
 * focused film with its versions, filter chips and a poster row.
 */
@Composable
fun MoviesScreen(vm: AppViewModel) {
    val library by vm.library.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val progress by vm.progress.collectAsState()
    val history by vm.history.collectAsState()
    val languages by vm.languages.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }

    val recent = remember(library, history) { vm.recentTitles() }
    val inLanguage = remember(library, languages) { vm.titlesFor("", languages) }
    val available = remember(library) { vm.languagesIn(library.movies) }
    val groups = remember(inLanguage, languages) {
        inLanguage.flatMap { t -> t.versions.filter { vm.languageOk(it, languages) }.map { it.group } }.distinct()
    }
    // tr("Recently watched") is the default view once something was watched.
    val filter = chosen ?: if (recent.isNotEmpty()) RECENT else ALL
    val sort by vm.movieSort.collectAsState()
    val titles = remember(library, filter, favorites, progress, languages, query, recent, sort) {
        fun lastWatched(t: MovieTitle) = t.versions.maxOfOrNull { progress[it.key]?.updated ?: 0 } ?: 0
        when {
            query.isNotBlank() -> vm.titlesFor(query, languages)
            filter == RECENT -> recent
            filter == ALL -> com.novaiptv.player.data.Sorting.movies(inLanguage, sort, vm::ratingOf)
            filter == CONTINUE -> inLanguage.filter { t -> t.versions.any { progress[it.key]?.inProgress == true } }
                .sortedByDescending(::lastWatched)
            filter == WATCHLIST -> inLanguage.filter { t -> t.versions.any { it.key in favorites } }
            else -> com.novaiptv.player.data.Sorting.movies(inLanguage.filter { t -> t.versions.any { it.group == filter } }, sort, vm::ratingOf)
        }
    }
    var selected by remember(titles) { mutableStateOf(titles.firstOrNull()) }
    val firstPoster = remember { FocusRequester() }
    LaunchedEffect(titles.isNotEmpty()) { if (titles.isNotEmpty()) runCatching { firstPoster.requestFocus() } }

    NovaScaffold(vm, RailItem.MOVIES) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenH = maxHeight
            val hero = selected
            val infoMap by vm.info.collectAsState()
            LaunchedEffect(hero?.key) { hero?.let { vm.loadInfo(vm.bestVersion(it, languages)) } }
            val heroInfo = hero?.versions?.firstNotNullOfOrNull { infoMap[it.key] }
            if (hero != null) {
                Poster(hero.title, heroInfo?.backdrop ?: hero.poster ?: heroInfo?.poster,
                    Modifier.align(Alignment.TopEnd).fillMaxWidth(0.6f).fillMaxHeight(0.82f), backdrop = true)
                Box(Modifier.fillMaxSize().heroScrim())
            }
            Column(Modifier.fillMaxSize().padding(start = 36.dp, top = 22.dp)) {
                TopBar(vm, query, { query = it }, tr("Rechercher un film"), Modifier.padding(end = 36.dp))
                LanguageBar(vm, available, Modifier.padding(top = 6.dp))
                VSpace(8.dp)
                if (hero == null) {
                    Text(if (query.isNotBlank()) tr("No results") else tr("Movies"), style = MaterialTheme.typography.displayMedium, color = Nova.Foreground)
                    Text(
                        when {
                            library.movies.isEmpty() -> tr("Your playlists don't contain movies.")
                            query.isNotBlank() -> tr("No movie matches “{0}” in the selected languages.", query)
                            else -> tr("Nothing in this list yet.")
                        },
                        style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground,
                    )
                } else {
                    MovieHero(vm, hero, heroInfo, progress, favorites, languages, Modifier.fillMaxWidth(0.62f))
                }
                Spacer(Modifier.weight(1f))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 36.dp, top = 6.dp, bottom = 6.dp)) {
                    if (query.isNotBlank()) {
                        item { Chip(tr("Results: {0}", titles.size), true) { } }
                    } else {
                        item { Chip("⇅ " + sort.label, sort != com.novaiptv.player.data.SortOrder.DEFAULT) { vm.movieSort.value = sort.next() } }
                        if (recent.isNotEmpty()) item { Chip(tr("Récemment regardés"), filter == RECENT) { chosen = RECENT } }
                        item { Chip(tr("Tous"), filter == ALL) { chosen = ALL } }
                        if (progress.values.any { it.inProgress }) item { Chip(tr("En cours"), filter == CONTINUE) { chosen = CONTINUE } }
                        if (vm.on(com.novaiptv.player.data.Feature.FAVORITES)) item { Chip(tr("Ma liste"), filter == WATCHLIST) { chosen = WATCHLIST } }
                        items(groups) { g -> Chip(g, filter == g) { chosen = g } }
                    }
                }
                VSpace(10.dp)
                val posterH = (screenH * 0.29f).coerceIn(130.dp, 210.dp)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(end = 36.dp, top = 12.dp, bottom = 22.dp),
                ) {
                    itemsIndexed(titles, key = { _, t -> t.key }) { index, t ->
                        val best = vm.bestVersion(t, languages)
                        PosterCard(
                            t, progress.latestFor(t), posterH,
                            (if (index == 0) Modifier.focusRequester(firstPoster) else Modifier)
                                .onFocusChanged { if (it.isFocused) selected = t },
                        ) { vm.play(best) }
                    }
                }
            }
        }
    }
}

private fun Map<String, WatchProgress>.latestFor(t: MovieTitle): WatchProgress? =
    t.versions.mapNotNull { this[it.key] }.maxByOrNull { it.updated }

@Composable
private fun MovieHero(
    vm: AppViewModel,
    movie: MovieTitle,
    info: MediaInfo?,
    progressMap: Map<String, WatchProgress>,
    favorites: Set<String>,
    languages: Set<String>,
    modifier: Modifier,
) {
    // Version to play: the one last watched, else the best for the selected languages.
    val default = remember(movie, languages) {
        movie.versions.filter { progressMap[it.key] != null }.maxByOrNull { progressMap[it.key]!!.updated }
            ?: vm.bestVersion(movie, languages)
    }
    var version by remember(movie.key) { mutableStateOf(default) }
    val progress = progressMap[version.key]
    val inWatchlist = movie.versions.any { it.key in favorites }
    Column(modifier) {
        Text(
            movie.title.uppercase(),
            style = MaterialTheme.typography.displayMedium.copy(fontSize = MaterialTheme.typography.displayMedium.fontSize * 0.8f),
            color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(info?.genre ?: version.group, style = MaterialTheme.typography.titleMedium, color = Nova.Accent, maxLines = 1)
        VSpace(4.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val meta = listOfNotNull(
                (movie.year ?: info?.releaseDate?.take(4)?.toIntOrNull())?.toString(),
                info?.durationMinutes?.let { formatShort(it * 60_000L) } ?: progress?.duration?.takeIf { it > 0 }?.let(::formatShort),
                info?.rating?.let { "★ %.1f".format(it) },
            ).joinToString("  •  ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodyLarge, color = Nova.Foreground)
            if (movie.versions.size == 1) Tag(Versions.label(version))
            else Text("${movie.versions.size} versions", style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
        }
        // Details from the provider, only when it offers them.
        info?.plot?.let {
            VSpace(6.dp)
            Text(it, style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground.copy(alpha = 0.9f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val credits = listOfNotNull(info?.director?.let { tr("Director: {0}", it) }, info?.cast?.let { tr("Cast: {0}", it) }).joinToString("   ")
        if (credits.isNotBlank()) {
            Text(credits, style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (movie.versions.size > 1) {
            // All versions of this film: language · quality · codec.
            VSpace(8.dp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                items(movie.versions, key = { it.key }) { v ->
                    Chip(Versions.label(v), v.key == version.key) { version = v }
                }
            }
        }
        if (progress?.inProgress == true) {
            VSpace(8.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressLine(progress.fraction, Modifier.width(220.dp))
                Spacer(Modifier.width(10.dp))
                Text(tr("{0} left", formatShort(progress.remaining)), style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
            }
        }
        VSpace(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(if (progress?.inProgress == true) tr("Reprendre") else tr("Regarder"), Icons.Rounded.PlayArrow, { vm.play(version) }, primary = true)
            if (vm.on(com.novaiptv.player.data.Feature.FAVORITES)) PillButton(
                if (inWatchlist) tr("Dans ma liste") else tr("Ma liste"),
                if (inWatchlist) Icons.Rounded.Check else Icons.Rounded.Add,
                {
                    val inList = movie.versions.filter { it.key in favorites }
                    if (inList.isNotEmpty()) inList.forEach(vm::toggleFavorite) else vm.toggleFavorite(version)
                },
            )
            val context = androidx.compose.ui.platform.LocalContext.current
            info?.trailerYoutubeId?.let { id -> PillButton(tr("Trailer"), androidx.compose.material.icons.Icons.Rounded.Movie, { openTrailer(context, id) }) }
        }
    }
}

/** 2:3 poster with title, year, number of versions / languages and watch progress. */
@Composable
fun PosterCard(movie: MovieTitle, progress: WatchProgress?, height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FocusSurface(onClick, modifier.width(height * 0.68f).height(height), RoundedCornerShape(12.dp), focusScale = Nova.FOCUS_SCALE,
        contentDescription = movie.title) {
        Poster(movie.title, movie.poster, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.92f))))
        movie.year?.let {
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { Tag(it.toString(), Color.Black.copy(alpha = 0.6f), Nova.Foreground, outlined = false) }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp)) {
            Text(movie.title, style = MaterialTheme.typography.labelLarge, color = Nova.Foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (movie.versions.size > 1 || movie.languages.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    movie.languages.joinToString(" ").ifBlank { "${movie.versions.size} versions" },
                    style = MaterialTheme.typography.labelSmall, color = Nova.Accent, maxLines = 1,
                )
            }
            if (progress?.inProgress == true) {
                Spacer(Modifier.height(6.dp))
                ProgressLine(progress.fraction, Modifier.fillMaxWidth())
            }
        }
    }
}

