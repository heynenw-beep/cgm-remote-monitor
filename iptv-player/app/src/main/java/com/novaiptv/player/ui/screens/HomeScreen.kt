package com.novaiptv.player.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import com.novaiptv.player.data.Feature
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.Titles
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.Route
import com.novaiptv.player.ui.Section
import com.novaiptv.player.ui.components.ChannelLogo
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.PillButton
import com.novaiptv.player.ui.components.Poster
import com.novaiptv.player.ui.components.ProgressLine
import com.novaiptv.player.ui.components.Tag
import com.novaiptv.player.ui.components.formatShort
import com.novaiptv.player.ui.theme.Nova

@Composable
fun HomeScreen(vm: AppViewModel) {
    val library by vm.library.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val progress by vm.progress.collectAsState()
    val favorites by vm.favorites.collectAsState()
    vm.lastPlayed.collectAsState().value // recompose when it changes
    val primary = remember { FocusRequester() }

    val noPlaylist = playlists.isEmpty() && library.channels.isEmpty()
    vm.disabledFeatures.collectAsState().value
    val recordingsCount = vm.recordings.collectAsState().value.count { it.status == com.novaiptv.player.record.RecordingStatus.DONE }
    val resume: Channel? = remember(library, progress) { vm.continueWatching() }
    val featured: Channel? = resume ?: remember(library) { library.movies.firstOrNull { it.logo != null } }
    val resumeProgress = resume?.let { progress[it.key] }?.takeIf { it.inProgress }

    LaunchedEffect(Unit) { runCatching { primary.requestFocus() } }

    NovaScaffold(vm, RailItem.HOME) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenH = maxHeight
            // Hero backdrop: poster of what you were watching (or a featured movie) on the right.
            if (featured != null && featured.isVod) {
                Poster(featured.name, featured.logo, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.62f).fillMaxHeight(0.78f), backdrop = true)
            } else if (featured != null) {
                ChannelLogo(featured, Modifier.align(Alignment.TopEnd).padding(top = 90.dp, end = 70.dp).size(260.dp, 170.dp))
            }
            Box(Modifier.fillMaxSize().heroScrim())

            Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 26.dp)) {
                TopBar(vm)
                Spacer(Modifier.weight(1f))

                when {
                    noPlaylist -> {
                        Text("Welcome", style = MaterialTheme.typography.displayMedium, color = Nova.Foreground)
                        Text(
                            "Add the M3U playlist from your IPTV provider to start watching.",
                            style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground,
                        )
                        VSpace(18.dp)
                        PillButton("Add playlist", Icons.Rounded.Add, { vm.navigateTop(Route.Settings) }, Modifier.focusRequester(primary), primary = true)
                    }
                    resume != null -> {
                        Text(
                            if (resumeProgress != null) "Continue Watching" else "Last watched",
                            style = MaterialTheme.typography.labelLarge, color = Nova.Accent,
                        )
                        Text(
                            Titles.clean(resume.name), style = MaterialTheme.typography.displayMedium, color = Nova.Foreground,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.6f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(resume.group, style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground)
                            resume.quality?.let { Tag(it) }
                            if (!resume.isVod) Tag("LIVE", Nova.Live, Nova.Foreground)
                        }
                        if (resumeProgress != null) {
                            VSpace(10.dp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ProgressLine(resumeProgress.fraction, Modifier.width(260.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("${formatShort(resumeProgress.remaining)} left", style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
                            }
                        }
                        VSpace(16.dp)
                        PillButton(
                            if (resumeProgress != null) "Resume" else if (resume.isVod) "Play" else "Watch live",
                            Icons.Rounded.PlayArrow, { vm.play(resume) }, Modifier.focusRequester(primary), primary = true,
                        )
                    }
                    else -> {
                        Text("Your TV", style = MaterialTheme.typography.displayMedium, color = Nova.Foreground)
                        Text(
                            "${library.live.size} channels · ${library.movies.size} movies · ${library.shows.size} series",
                            style = MaterialTheme.typography.bodyLarge, color = Nova.MutedForeground,
                        )
                        VSpace(16.dp)
                        PillButton("Watch live TV", Icons.Rounded.PlayArrow, { vm.navigateTop(Route.Channels(Section.LIVE)) },
                            Modifier.focusRequester(primary), primary = true)
                    }
                }
                if (library.loading) {
                    VSpace(10.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(14.dp), color = Nova.MutedForeground, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Updating playlists…", style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
                    }
                }

                VSpace(26.dp)
                val cardH = (screenH * 0.26f).coerceIn(110.dp, 170.dp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 10.dp, bottom = 10.dp, end = 40.dp)) {
                    val cards = listOf(
                        Cat("Live TV's", "+${library.live.size} Channels", Icons.Outlined.LiveTv, null) { vm.navigateTop(Route.Channels(Section.LIVE)) },
                        Cat("Movies", "+${library.movies.size} Movies", Icons.Outlined.Movie, "New".takeIf { library.movies.isNotEmpty() && recentlyUpdated(playlists.maxOfOrNull { it.lastUpdated }) }) { vm.navigateTop(Route.Movies) },
                        Cat("TV Shows", "+${library.shows.size} Series", Icons.Outlined.Tv, null) { vm.navigateTop(Route.Series) },
                        Cat("Radio", "+${library.radio.size} Stations", Icons.Outlined.Radio, null) { vm.navigateTop(Route.Channels(Section.RADIO)) },
                        Cat("Favorites", "${favorites.size} saved", Icons.Rounded.Star, null, Nova.Star) { vm.navigateTop(Route.Channels(Section.FAVORITES)) },
                        Cat("Recordings", "${recordingsCount} recorded", Icons.Outlined.VideoLibrary, null, Nova.Live) { vm.navigateTop(Route.Recordings) },
                    ).filter { c ->
                        // Sections switched off in Settings → Features are hidden.
                        when (c.title) {
                            "Movies" -> vm.on(Feature.MOVIES)
                            "TV Shows" -> vm.on(Feature.SERIES)
                            "Radio" -> vm.on(Feature.RADIO)
                            "Favorites" -> vm.on(Feature.FAVORITES)
                            "Recordings" -> vm.on(Feature.RECORDINGS)
                            else -> true
                        }
                    }
                    items(cards, key = { it.title }) { CategoryCard(it, cardH) }
                }
            }
        }
    }
}

private fun recentlyUpdated(t: Long?) = t != null && t > 0 && System.currentTimeMillis() - t < 3 * 24 * 3600_000L

private class Cat(
    val title: String, val subtitle: String, val icon: ImageVector, val badge: String?,
    val tint: androidx.compose.ui.graphics.Color = Nova.Foreground, val onClick: () -> Unit,
)

@Composable
private fun CategoryCard(cat: Cat, height: androidx.compose.ui.unit.Dp) {
    FocusSurface(
        cat.onClick, Modifier.width(height * 1.25f).height(height), RoundedCornerShape(14.dp),
        color = Nova.Card.copy(alpha = 0.88f), contentDescription = cat.title,
    ) { active ->
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Icon(cat.icon, null, tint = if (active) Nova.Accent else cat.tint, modifier = Modifier.size(34.dp))
                Spacer(Modifier.weight(1f))
                cat.badge?.let { Tag(it, Nova.Star, Nova.OnAccent) }
            }
            Spacer(Modifier.weight(1f))
            Text(cat.title, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground, maxLines = 1)
            Text(cat.subtitle, style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground, maxLines = 1)
        }
    }
}
