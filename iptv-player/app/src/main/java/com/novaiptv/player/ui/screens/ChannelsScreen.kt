package com.novaiptv.player.ui.screens

import com.novaiptv.player.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.History
import com.novaiptv.player.data.Feature
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.novaiptv.player.data.Channel
import com.novaiptv.player.data.ContentType
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.Route
import com.novaiptv.player.ui.Section
import com.novaiptv.player.ui.components.BufferGauge
import com.novaiptv.player.ui.components.ChannelLogo
import com.novaiptv.player.ui.components.CircleIconButton
import com.novaiptv.player.ui.components.FocusSurface
import com.novaiptv.player.ui.components.KeepScreenOn
import com.novaiptv.player.ui.components.ProgressLine
import com.novaiptv.player.ui.components.Tag
import com.novaiptv.player.ui.components.VideoSurface
import com.novaiptv.player.ui.components.formatDuration
import com.novaiptv.player.ui.components.formatTime
import com.novaiptv.player.ui.components.initials
import com.novaiptv.player.ui.components.rememberNow
import com.novaiptv.player.ui.components.rememberPlayerUiState
import com.novaiptv.player.ui.theme.Nova
import com.novaiptv.player.ui.components.formatDate

private const val ALL = "\u0000all"
private const val FAV = "\u0000fav"
private const val GUIDE = "\u0000guide"

/** Live TV / Radio / Favorites / Search: groups | channel list | live preview with guide. */
@Composable
fun ChannelsScreen(vm: AppViewModel, route: Route.Channels) {
    val library by vm.library.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val nowPlaying by vm.playback.nowPlaying.collectAsState()
    val player by vm.playback.player.collectAsState()
    val casting by vm.playback.casting.collectAsState()
    val error by vm.playback.error.collectAsState()
    vm.epgVersion.collectAsState().value

    val languages by vm.languages.collectAsState()
    var query by rememberSaveable(route) { mutableStateOf("") }
    val section = route.section
    val inSection = remember(library, section, if (section == Section.FAVORITES) favorites else null) {
        vm.channelsFor(section, "", emptySet())
    }
    val available = remember(inSection) { vm.languagesIn(inSection) }
    val all = remember(library, section, query, languages, if (section == Section.FAVORITES) favorites else null) {
        vm.channelsFor(section, query, languages)
    }
    val groups = remember(all) { vm.groupsOf(all) }
    var group by rememberSaveable(route) { mutableStateOf(ALL) }
    // Search also looks at programme titles in the TV guide (live TV only).
    val guideHits = remember(query, library, vm.epgVersion.value) {
        if (section == Section.LIVE && query.trim().length >= 3 && vm.on(Feature.EPG)) vm.searchGuide(query) else emptyList()
    }
    val channels = remember(all, group, favorites) {
        when (group) {
            ALL -> all
            FAV -> all.filter { it.key in favorites }
            else -> all.filter { it.group == group }
        }
    }
    var focused by remember { mutableStateOf<Channel?>(null) }
    val listFocus = remember { FocusRequester() }
    LaunchedEffect(channels.isNotEmpty()) { if (channels.isNotEmpty()) runCatching { listFocus.requestFocus() } }

    val rail = when (route.section) {
        Section.LIVE -> RailItem.LIVE
        Section.RADIO -> RailItem.RADIO
        else -> null
    }
    NovaScaffold(vm, rail) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxWidth < 800.dp
            Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 22.dp)) {
                TopBar(vm, query, { query = it; group = ALL }, tr("Search in {0}", section.title), Modifier.padding(bottom = 6.dp))
                LanguageBar(vm, available, Modifier.padding(bottom = 10.dp))
                Row(Modifier.weight(1f)) {
                    // ---- Groups ----
                    LazyColumn(
                        Modifier.width(if (compact) 170.dp else 230.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(bottom = 20.dp, end = 10.dp, top = 4.dp, start = 4.dp),
                    ) {
                        if (vm.on(Feature.FAVORITES)) item(key = FAV) {
                            GroupRow(tr("Favorites"), all.count { it.key in favorites }, group == FAV, icon = Icons.Rounded.Star) { group = FAV }
                        }
                        item(key = ALL) {
                            GroupRow(
                                when {
                                    query.isNotBlank() -> tr("All Results")
                                    route.section == Section.RADIO -> tr("All Stations")
                                    else -> tr("All Channels")
                                },
                                all.size, group == ALL, icon = Icons.Rounded.Apps,
                            ) { group = ALL }
                        }
                        if (guideHits.isNotEmpty()) item(key = GUIDE) {
                            GroupRow(tr("In the TV guide"), guideHits.size, group == GUIDE, icon = Icons.Rounded.EditCalendar) { group = GUIDE }
                        }
                        items(groups, key = { it.name }) { g -> GroupRow(g.name, g.count, group == g.name) { group = g.name } }
                    }

                    // ---- Channels ----
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        when {
                            group == GUIDE && guideHits.isNotEmpty() -> GuideResults(vm, guideHits)
                            library.loading && all.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Nova.Accent)
                            channels.isEmpty() -> EmptyState(section, query, Modifier.align(Alignment.Center))
                            else -> LazyColumn(
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(channels, key = { _, c -> c.key }) { index, channel ->
                                    ChannelCard(
                                        vm, channel,
                                        favorite = channel.key in favorites,
                                        playing = nowPlaying?.key == channel.key,
                                        modifier = (if (index == 0) Modifier.focusRequester(listFocus) else Modifier)
                                            .onFocusChanged { if (it.isFocused) focused = channel },
                                    ) {
                                        // Without live preview, a click opens the full-screen player directly.
                                        if (nowPlaying?.key == channel.key || channel.isVod || !vm.on(Feature.LIVE_PREVIEW)) vm.openPlayer(channel, channels)
                                        else vm.preview(channel, channels)
                                    }
                                }
                            }
                        }
                    }

                    // ---- Preview + guide ----
                    PreviewPanel(
                        vm, channel = nowPlaying ?: focused ?: channels.firstOrNull(), playing = nowPlaying != null, player = player,
                        casting = casting, error = error,
                        favorite = (nowPlaying ?: focused ?: channels.firstOrNull())?.key in favorites,
                        modifier = Modifier.weight(if (compact) 0.85f else 0.95f).fillMaxHeight(),
                        onFullscreen = { nowPlaying?.let { vm.openPlayer(it, channels) } },
                    )
                }
            }
        }
    }
}

/** Programmes of the guide whose title matches the search: on air → play, later → remind / record. */
@Composable
private fun GuideResults(vm: AppViewModel, hits: List<Pair<Channel, com.novaiptv.player.data.Programme>>) {
    val now = System.currentTimeMillis()
    LazyColumn(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(hits.size) { i ->
            val (channel, p) = hits[i]
            val onAir = now in p.start until p.stop
            FocusSurface({
                if (onAir || (!vm.on(Feature.REMINDERS) && !vm.on(Feature.RECORDINGS))) vm.openPlayer(channel, listOf(channel))
                else vm.askProgramme(channel, p)
            }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), color = Nova.Card, focusScale = Nova.FOCUS_SCALE, contentDescription = p.title) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelLogo(channel, Modifier.size(56.dp, 36.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${channel.name} · " + (if (onAir) tr("On air") else formatDate(java.util.Date(p.start)) + " " + formatTime(p.start)),
                            style = MaterialTheme.typography.bodyMedium, color = if (onAir) Nova.Accent else Nova.MutedForeground, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupRow(name: String, count: Int, selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    FocusSurface(
        onClick, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp),
        color = Color.Transparent, focusedColor = Nova.Card, focusScale = Nova.FOCUS_SCALE, showRing = false,
        contentDescription = name,
    ) { active ->
        Row(Modifier.padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp)
                    .then(if (selected) Modifier.border(2.dp, Nova.Accent, CircleShape) else Modifier)
                    .padding(if (selected) 3.dp else 0.dp)
                    .clip(CircleShape)
                    .background(if (icon != null) Nova.CardHigh else groupColor(name)),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) Icon(icon, null, tint = Nova.Foreground, modifier = Modifier.size(18.dp))
                else Text(initials(name), style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = if (selected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                    color = if (selected || active) Nova.Foreground else Nova.MutedForeground,
                )
                if (selected) Text(tr("{0} channels", count), style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
            }
        }
    }
}

private val GROUP_COLORS = listOf(
    Color(0xFF2563EB), Color(0xFF0E7490), Color(0xFFB45309), Color(0xFF15803D),
    Color(0xFFBE123C), Color(0xFF7E22CE), Color(0xFF1D4ED8), Color(0xFF9A3412),
)

private fun groupColor(name: String) = GROUP_COLORS[(name.hashCode() and 0x7fffffff) % GROUP_COLORS.size]

@Composable
private fun ChannelCard(
    vm: AppViewModel,
    channel: Channel,
    favorite: Boolean,
    playing: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val programme = vm.nowOn(channel)
    FocusSurface(
        onClick, modifier.fillMaxWidth().height(92.dp), RoundedCornerShape(12.dp),
        color = Nova.Card, focusedColor = Nova.CardHigh, focusScale = Nova.FOCUS_SCALE, contentDescription = channel.name,
    ) {
        Row(Modifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(channel, Modifier.fillMaxHeight().aspectRatio(1.3f))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(channel.name, style = MaterialTheme.typography.titleMedium, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            playing -> tr("Playing now")
                            programme != null -> programme.title
                            else -> channel.group
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (playing) Nova.Accent else Nova.MutedForeground,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    channel.quality?.let { Tag(it) }
                    if (channel.hasEpg) Tag("EPG")
                    if (channel.type == ContentType.RADIO) Tag("RADIO")
                    if (channel.hasReplay && vm.on(Feature.REPLAY)) Tag("REPLAY")
                    Spacer(Modifier.weight(1f))
                    if (favorite) Icon(Icons.Rounded.Star, tr("Favorite"), tint = Nova.Star, modifier = Modifier.size(18.dp))
                }
                if (programme != null) ProgressLine(programme.progress(System.currentTimeMillis()), Modifier.fillMaxWidth(0.75f))
            }
        }
    }
}

@Composable
private fun EmptyState(section: Section, query: String, modifier: Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when {
                query.isNotBlank() -> tr("No results for “{0}”", query)
                section == Section.FAVORITES -> tr("No favorites yet")
                else -> tr("Nothing here")
            },
            style = MaterialTheme.typography.titleLarge, color = Nova.Foreground,
        )
        VSpace(8.dp)
        Text(
            when {
                query.isNotBlank() -> tr("Only {0} is searched. Check the language filter too.", section.title)
                section == Section.FAVORITES -> tr("Use the star to add channels here.")
                else -> tr("Nothing matches the selected languages.")
            },
            style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground,
        )
    }
}

@Composable
private fun PreviewPanel(
    vm: AppViewModel,
    channel: Channel?,
    playing: Boolean,
    player: Player,
    casting: Boolean,
    error: String?,
    favorite: Boolean,
    modifier: Modifier,
    onFullscreen: () -> Unit,
) {
    val nowTime = rememberNow().time
    Column(modifier.padding(start = 10.dp, bottom = 20.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16 / 10f).clip(RoundedCornerShape(16.dp)).background(Color.Black)) {
            if (playing && !casting) {
                KeepScreenOn()
                VideoSurface(player, Modifier.fillMaxSize(), zoom = true)
            } else if (channel != null) {
                ChannelLogo(channel, Modifier.fillMaxSize().padding(36.dp), background = Color.Black)
            }
            if (casting && playing) Text(
                "Casting to ${vm.playback.castDeviceName ?: "TV"}", style = MaterialTheme.typography.titleMedium,
                color = Nova.Foreground, modifier = Modifier.align(Alignment.Center),
            )
            if (playing && channel?.isVod == false) Box(Modifier.padding(12.dp)) { Tag("Live", Nova.Live, Nova.Foreground) }
            if (error != null && playing) Text(
                error, style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground,
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Nova.Live.copy(alpha = 0.85f)).padding(10.dp),
            )
        }
        if (channel == null) return@Column
        val ui = rememberPlayerUiState(player)
        val programme = vm.nowOn(channel)
        VSpace(14.dp)
        if (!channel.isVod && playing) Tag("Live", Nova.Live, Nova.Foreground)
        VSpace(4.dp)
        Text(if (playing) tr("Now Playing") else tr("Press OK to preview"), style = MaterialTheme.typography.labelLarge, color = Nova.MutedForeground)
        Text(
            programme?.title ?: channel.name, style = MaterialTheme.typography.headlineMedium, color = Nova.Foreground,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(if (programme != null) channel.name else channel.group, style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground, maxLines = 1)
        VSpace(10.dp)
        when {
            programme != null -> {
                ProgressLine(programme.progress(nowTime), Modifier.fillMaxWidth(), 4.dp)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(formatTime(programme.start), style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
                    Spacer(Modifier.weight(1f))
                    Text(formatTime(programme.stop), style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
                }
            }
            playing && ui.duration > 0 && !ui.isLive -> {
                ProgressLine(ui.position.toFloat() / ui.duration, Modifier.fillMaxWidth(), 4.dp)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(formatDuration(ui.position), style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
                    Spacer(Modifier.weight(1f))
                    Text(formatDuration(ui.duration), style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
                }
            }
        }
        if (playing && !casting && vm.on(Feature.BUFFER_GAUGE)) {
            VSpace(8.dp)
            BufferGauge(ui.buffered, if (ui.buffering) maxOf(vm.playback.bufferSeconds * 1000L, 1_000L) else vm.playback.bufferTargetMs)
        }
        val next = vm.upNext(channel)
        if (next.isNotEmpty()) {
            VSpace(12.dp)
            Text(tr("Up Next"), style = MaterialTheme.typography.titleMedium, color = Nova.Foreground)
            val canRecord = vm.on(Feature.RECORDINGS) && channel.type == ContentType.LIVE
            val canRemind = vm.on(Feature.REMINDERS) && channel.type == ContentType.LIVE
            vm.recordings.collectAsState().value
            vm.reminders.collectAsState().value
            next.forEach { p ->
                if (canRecord || canRemind) {
                    // Select an upcoming programme: reminder and / or recording.
                    val scheduled = canRecord && vm.isScheduled(channel, p)
                    val reminded = canRemind && vm.hasReminder(channel, p)
                    FocusSurface({ vm.askProgramme(channel, p) }, Modifier.fillMaxWidth().padding(top = 2.dp),
                        RoundedCornerShape(8.dp), color = Color.Transparent, focusedColor = Nova.Card, focusScale = Nova.FOCUS_SCALE,
                        contentDescription = p.title) {
                        Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${formatTime(p.start)} - ", style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
                            Text(p.title, style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (reminded) Icon(Icons.Rounded.NotificationsActive, tr("Reminder set"), tint = Nova.Accent,
                                modifier = Modifier.padding(start = 4.dp).size(14.dp))
                            if (scheduled) Icon(Icons.Rounded.FiberManualRecord, tr("Recording scheduled"), tint = Nova.Live,
                                modifier = Modifier.padding(start = 4.dp).size(14.dp))
                        }
                    }
                } else Row(Modifier.padding(top = 4.dp)) {
                    Text("${formatTime(p.start)} - ", style = MaterialTheme.typography.bodyMedium, color = Nova.MutedForeground)
                    Text(p.title, style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (playing) CircleIconButton(Icons.Rounded.Fullscreen, tr("Full screen"), onFullscreen)
            if (vm.on(Feature.FAVORITES)) CircleIconButton(
                if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                if (favorite) tr("Remove from favorites") else tr("Add to favorites"),
                { vm.toggleFavorite(channel) }, tint = Nova.Star,
            )
            if (channel.type == ContentType.LIVE && vm.on(Feature.RECORDINGS)) {
                CircleIconButton(Icons.Rounded.FiberManualRecord, tr("Record"), { vm.askRecord(channel) }, tint = Nova.Live)
            }
            if (channel.type == ContentType.LIVE && vm.on(Feature.MULTIVIEW)) {
                CircleIconButton(Icons.Rounded.GridView, tr("Multiview"), { vm.openMultiview(channel) })
            }
            if (channel.type == ContentType.LIVE && vm.on(Feature.EPG)) {
                var matching by remember { mutableStateOf(false) }
                CircleIconButton(Icons.Rounded.EditCalendar, tr("Match with the guide"), { matching = true })
                if (matching) EpgMatchDialog(vm, channel) { matching = false }
            }
            if (channel.hasReplay && vm.on(Feature.REPLAY)) {
                CircleIconButton(Icons.Rounded.History, "Replay", { vm.navigate(Route.Replay(channel.key)) }, tint = Nova.Accent)
            }
        }
    }
}
