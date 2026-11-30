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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationAdd
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novaiptv.player.data.Episode
import com.novaiptv.player.data.Show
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

/** TV shows: hero for the selected show, seasons, episodes, then all series. */
@Composable
fun SeriesScreen(vm: AppViewModel) {
    val library by vm.library.collectAsState()
    val progress by vm.progress.collectAsState()
    val loaded by vm.episodes.collectAsState()
    val history by vm.history.collectAsState()
    val languages by vm.languages.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val shows = remember(library, languages) { vm.showsFor("", languages) }
    val available = remember(library) { vm.languagesInShows(library.shows) }
    val recentShows = remember(library, history) { vm.recentShows() }
    val results = remember(library, languages, query) { if (query.isBlank()) emptyList() else vm.showsFor(query, languages) }
    var showName by rememberSaveable { mutableStateOf(vm.pendingShow.also { vm.pendingShow = null }) }
    val favorites by vm.favorites.collectAsState()
    val picked = library.shows.firstOrNull { it.name == showName } ?: remember(shows, recentShows, progress) {
        // Default: the show you watched most recently.
        recentShows.firstOrNull()
            ?: shows.maxByOrNull { s -> s.episodes.maxOfOrNull { progress[it.channel.key]?.updated ?: 0 } ?: 0 }
    }
    LaunchedEffect(picked?.infoUrl) { picked?.let { vm.loadEpisodes(it); vm.loadInfo(it) } }
    LaunchedEffect(picked?.name) { picked?.let { vm.seenShow(it) } }
    val followed by vm.followedShows.collectAsState()
    val newEps by vm.newEpisodes.collectAsState()
    val infoMap by vm.info.collectAsState()
    val showInfo = picked?.infoUrl?.let { infoMap[it] }
    val show = remember(picked, loaded) { picked?.let(vm::withEpisodes) }
    val episodesPending = show != null && show.infoUrl != null && show.infoUrl !in loaded
    val resume = remember(show, progress) { show?.let { resumeEpisode(it, progress) } }
    var season by remember(show?.name, show?.episodes?.size) { mutableIntStateOf(resume?.season ?: show?.seasons?.firstOrNull() ?: 1) }
    val primary = remember { FocusRequester() }
    val episodesFocus = remember { FocusRequester() }
    LaunchedEffect(show?.name, show?.episodes?.isNotEmpty()) { runCatching { primary.requestFocus() } }

    val context = androidx.compose.ui.platform.LocalContext.current
    NovaScaffold(vm, RailItem.SERIES) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenH = maxHeight
            if (show != null) {
                Poster(show.name, showInfo?.backdrop ?: show.poster, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.6f).fillMaxHeight(0.62f), backdrop = true)
                Box(Modifier.fillMaxSize().heroScrim())
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 36.dp, top = 22.dp, bottom = 24.dp)) {
                TopBar(vm, query, { query = it }, tr("Rechercher une série"), Modifier.padding(end = 36.dp))
                if (newEps.isNotEmpty() && vm.on(com.novaiptv.player.data.Feature.SERIES_FOLLOW)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                        items(newEps.keys.toList()) { name ->
                            Chip(tr("New: {0} ({1})", name, newEps[name] ?: 1), true) { showName = name }
                        }
                    }
                }
                LanguageBar(vm, available, Modifier.padding(top = 6.dp))
                VSpace(10.dp)
                if (query.isNotBlank()) {
                    // Search only looks at TV shows.
                    SectionTitle(if (results.isEmpty()) tr("No TV show matches “{0}”", query) else tr("Results ({0})", results.size))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 36.dp, top = 8.dp, bottom = 8.dp)) {
                        items(results, key = { it.name }) { s ->
                            ShowCard(s, (screenH * 0.34f).coerceIn(150.dp, 210.dp)) { showName = s.name; query = "" }
                        }
                    }
                    return@Column
                }
                if (show == null) {
                    Text(tr("TV Shows"), style = MaterialTheme.typography.displayMedium, color = Nova.Foreground)
                    Text(if (library.shows.isEmpty()) tr("Your playlists don't contain series.") else tr("No series in the selected languages."), style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground)
                    return@Column
                }
                Text(showInfo?.genre ?: show.group, style = MaterialTheme.typography.labelLarge, color = Nova.Accent)
                Text(
                    show.name.uppercase(), style = MaterialTheme.typography.displayMedium, color = Nova.Foreground,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.6f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (episodesPending) Tag(tr("Loading episodes…"))
                    else if (show.episodes.isEmpty()) Tag(tr("No episodes available"))
                    show.episodes.firstNotNullOfOrNull { it.channel.quality }?.let { Tag(it) }
                    if (show.episodes.isNotEmpty()) {
                        Tag("${show.seasons.size} Season${if (show.seasons.size > 1) "s" else ""}")
                        Tag(tr("{0} episodes", show.episodes.size))
                    }
                }
                // Details from the provider, only when it offers them.
                showInfo?.let { inf ->
                    val meta = listOfNotNull(inf.releaseDate?.take(4), inf.rating?.let { "★ %.1f".format(it) }).joinToString("  •  ")
                    if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground, modifier = Modifier.padding(top = 6.dp))
                    inf.plot?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground.copy(alpha = 0.9f), maxLines = 2,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.6f).padding(top = 4.dp))
                    }
                    inf.cast?.let {
                        Text(tr("Cast: {0}", it), style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.6f))
                    }
                }
                VSpace(16.dp)
                val target = resume ?: show.episodes.firstOrNull()
                if (target != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val started = progress[target.channel.key]?.inProgress == true
                    PillButton(
                        "${if (started) tr("Reprendre") else tr("Regarder")} S${target.season} E${target.number}",
                        Icons.Rounded.PlayArrow, { vm.play(target.channel) }, Modifier.focusRequester(primary), primary = true,
                    )
                    PillButton(tr("Épisodes"), null, { runCatching { episodesFocus.requestFocus() } })
                    if (vm.on(com.novaiptv.player.data.Feature.SERIES_FOLLOW)) {
                        val following = show.name in followed
                        PillButton(if (following) tr("Following") else tr("Follow"),
                            if (following) androidx.compose.material.icons.Icons.Rounded.NotificationsActive else androidx.compose.material.icons.Icons.Rounded.NotificationAdd,
                            { vm.toggleFollow(show) })
                    }
                    showInfo?.trailerYoutubeId?.let { id -> PillButton(tr("Trailer"), androidx.compose.material.icons.Icons.Rounded.Movie, { openTrailer(context, id) }) }
                    if (vm.on(com.novaiptv.player.data.Feature.FAVORITES)) {
                        val fav = vm.isFavoriteShow(show, favorites)
                        PillButton(if (fav) tr("Dans mes favoris") else tr("Favori"),
                            if (fav) androidx.compose.material.icons.Icons.Rounded.Star else androidx.compose.material.icons.Icons.Rounded.StarBorder,
                            { vm.toggleFavoriteShow(show) })
                    }
                }
                VSpace(22.dp)
                if (show.seasons.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                        items(show.seasons) { s -> Chip(tr("Saison {0}", s), s == season) { season = s } }
                    }
                    VSpace(10.dp)
                }
                val epH = (screenH * 0.24f).coerceIn(110.dp, 150.dp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 36.dp, top = 10.dp, bottom = 10.dp)) {
                    itemsIndexed(show.episodesOf(season), key = { _, e -> e.channel.key }) { i, ep ->
                        EpisodeCard(ep, show, progress[ep.channel.key], epH,
                            if (i == 0) Modifier.focusRequester(episodesFocus) else Modifier) { vm.play(ep.channel) }
                    }
                }
                VSpace(22.dp)
                if (recentShows.isNotEmpty()) {
                    SectionTitle(tr("Récemment regardées"))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 36.dp, top = 8.dp, bottom = 8.dp)) {
                        items(recentShows, key = { "recent-" + it.name }) { s ->
                            ShowCard(s, (screenH * 0.32f).coerceIn(140.dp, 200.dp)) { showName = s.name }
                        }
                    }
                    VSpace(18.dp)
                }
                val sort by vm.seriesSort.collectAsState()
                val sortedShows = remember(shows, sort) { vm.sortShows(shows, sort) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SectionTitle(tr("Toutes les séries"))
                    Chip("⇅ " + sort.label, sort != com.novaiptv.player.data.SortOrder.DEFAULT) { vm.seriesSort.value = sort.next() }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 36.dp, top = 8.dp, bottom = 8.dp)) {
                    items(sortedShows, key = { it.name }) { s ->
                        ShowCard(s, (screenH * 0.32f).coerceIn(140.dp, 200.dp)) { showName = s.name }
                    }
                }
            }
        }
    }
}

private fun resumeEpisode(show: Show, progress: Map<String, WatchProgress>): Episode? {
    val last = show.episodes.filter { progress[it.channel.key] != null }.maxByOrNull { progress[it.channel.key]!!.updated }
        ?: return null
    if (progress[last.channel.key]!!.inProgress) return last
    // Finished: suggest the next episode.
    val i = show.episodes.indexOf(last)
    return show.episodes.getOrNull(i + 1) ?: last
}

@Composable
private fun EpisodeCard(ep: Episode, show: Show, progress: WatchProgress?, height: Dp, modifier: Modifier, onClick: () -> Unit) {
    FocusSurface(onClick, modifier.width(height * 1.75f).height(height), RoundedCornerShape(12.dp), focusScale = Nova.FOCUS_SCALE,
        contentDescription = "Episode ${ep.number}") {
        Poster(ep.title, ep.channel.logo ?: show.poster, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.92f))))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "E${ep.number}" + (ep.title.takeIf { it.isNotBlank() && it != ep.channel.name }?.let { " • $it" } ?: ""),
                    style = MaterialTheme.typography.titleMedium, color = Nova.Foreground,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                progress?.let {
                    Text(
                        if (it.inProgress) tr("{0} left", formatShort(it.remaining)) else formatShort(it.duration),
                        style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground,
                    )
                }
            }
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                ProgressLine(progress.fraction, Modifier.fillMaxWidth(), 4.dp)
            }
        }
    }
}

@Composable
private fun ShowCard(show: Show, height: Dp, onClick: () -> Unit) {
    FocusSurface(onClick, Modifier.width(height * 0.68f).height(height), RoundedCornerShape(12.dp), focusScale = Nova.FOCUS_SCALE,
        contentDescription = show.name) {
        Poster(show.name, show.poster, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))))
        Text(
            show.name, style = MaterialTheme.typography.labelLarge, color = Nova.Foreground, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
        )
    }
}

