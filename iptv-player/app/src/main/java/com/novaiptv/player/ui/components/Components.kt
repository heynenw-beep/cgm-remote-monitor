package com.novaiptv.player.ui.components

import android.view.ContextThemeWrapper
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.google.android.gms.cast.framework.CastButtonFactory
import com.novaiptv.player.data.Channel
import com.novaiptv.player.ui.theme.Nova
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Cyan glow + ring used for the focused element (visible from the couch). */
fun Modifier.focusGlow(focused: Boolean, shape: Shape): Modifier =
    if (!focused) this
    else this
        .shadow(18.dp, shape, ambientColor = Nova.Accent, spotColor = Nova.Accent)
        .border(2.dp, Nova.Accent, shape)

/** A D-pad / touch / mouse friendly surface with lift + glow on focus. */
@Composable
fun FocusSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    color: Color = Nova.Card,
    focusedColor: Color = Nova.CardFocused,
    focusScale: Float = 1.04f,
    showRing: Boolean = true,
    contentDescription: String? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val active = focused || hovered
    val scale by animateFloatAsState(if (active) focusScale else 1f, tween(180), label = "focusScale")
    Box(
        modifier
            .scale(scale)
            .focusGlow(focused && showRing, shape)
            .clip(shape)
            .background(if (active) focusedColor else color)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
    ) { content(active) }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    tint: Color = Nova.Foreground,
    color: Color = Nova.Card,
) {
    FocusSurface(onClick, modifier.size(size), CircleShape, color = color, focusScale = 1.1f, contentDescription = contentDescription) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.align(Alignment.Center).size(size * 0.45f))
    }
}

/** Pill button: primary = cyan filled ("Watch Now"), secondary = grey ("+ Watchlist"). */
@Composable
fun PillButton(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    FocusSurface(
        onClick, modifier, RoundedCornerShape(10.dp),
        color = if (primary) Nova.Accent else Nova.CardHigh.copy(alpha = 0.9f),
        focusedColor = if (primary) Nova.Accent else Nova.CardFocused,
        focusScale = 1.05f, contentDescription = label,
    ) {
        val fg = if (primary) Nova.OnAccent else Nova.Foreground
        Row(Modifier.padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(label, style = MaterialTheme.typography.titleMedium, color = fg)
        }
    }
}

/** Filter chip ("All", "4K UHD", "Season 2"). */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(
        onClick, shape = RoundedCornerShape(50),
        color = if (selected) Nova.CardHigh else Nova.Card.copy(alpha = 0.85f),
        focusScale = 1.05f, contentDescription = label,
    ) {
        Text(
            label, style = MaterialTheme.typography.labelLarge,
            color = if (selected) Nova.Foreground else Nova.MutedForeground,
            modifier = Modifier
                .then(if (selected) Modifier.border(1.dp, Nova.Accent.copy(alpha = 0.7f), RoundedCornerShape(50)) else Modifier)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** Small badge: HD / 4K / EPG / New / Live. */
@Composable
fun Tag(text: String, background: Color = Color.Transparent, foreground: Color = Nova.MutedForeground, outlined: Boolean = background == Color.Transparent) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = foreground,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(background)
            .then(if (outlined) Modifier.border(1.dp, Nova.Subtle, RoundedCornerShape(4.dp)) else Modifier)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Thin cyan progress bar. */
@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 3.dp) {
    Box(modifier.height(height).clip(RoundedCornerShape(height)).background(Nova.Subtle.copy(alpha = 0.5f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).background(Nova.Accent))
    }
}

/**
 * Channel logo. Tries the playlist's tvg-logo first, then the logo found in the iptv-org
 * directory, then shows the channel initials. Images come from the disk cache when available.
 */
@Composable
fun ChannelLogo(channel: Channel, modifier: Modifier = Modifier, background: Color = Color(0xFF161920)) =
    LogoImage(channel.name, channel.logos, modifier, background)

@Composable
fun LogoImage(name: String, urls: List<String>, modifier: Modifier = Modifier, background: Color = Color(0xFF161920)) {
    var index by remember(urls) { mutableIntStateOf(0) }
    val context = LocalContext.current
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(background), contentAlignment = Alignment.Center) {
        val fallback: @Composable () -> Unit = {
            Text(initials(name), style = MaterialTheme.typography.titleLarge, color = Nova.MutedForeground, textAlign = TextAlign.Center)
        }
        val url = urls.getOrNull(index)
        if (url == null) fallback() else SubcomposeAsyncImage(
            model = ImageRequest.Builder(context).data(url).size(256).build(),
            contentDescription = name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(8.dp),
            loading = { fallback() },
            error = {
                LaunchedEffect(url) { index++ }
                fallback()
            },
        )
    }
}

/** Movie / series poster or backdrop (cropped). Falls back to a titled card. */
@Composable
fun Poster(
    title: String,
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    backdrop: Boolean = false,
) {
    Box(if (backdrop) modifier else modifier.background(Nova.CardHigh), contentAlignment = Alignment.Center) {
        val fallback: @Composable () -> Unit = if (backdrop) ({}) else ({
            Text(title, style = MaterialTheme.typography.titleMedium, color = Nova.MutedForeground, textAlign = TextAlign.Center,
                modifier = Modifier.padding(12.dp))
        })
        if (url.isNullOrBlank()) fallback() else SubcomposeAsyncImage(
            model = url, contentDescription = title, contentScale = contentScale,
            modifier = Modifier.fillMaxSize(), loading = { fallback() }, error = { fallback() },
        )
    }
}

fun initials(text: String): String =
    text.split(' ', '-', '_', '|', ':').filter { it.isNotBlank() && it[0].isLetterOrDigit() }
        .take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "TV" }

@Composable
fun rememberNow(): Date {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
    }
    return Date(now)
}

fun formatTime(date: Date): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
fun formatTime(ms: Long): String = formatTime(Date(ms))
fun formatDate(date: Date): String = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(date)

fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

/** "1h 52m" / "45m". */
fun formatShort(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0)
    return when {
        m >= 60 && m % 60 == 0L -> "${m / 60}h"
        m >= 60 -> "${m / 60}h ${m % 60}m"
        else -> "${m}m"
    }
}

/** Google Cast button (device chooser). */
@Composable
fun CastButton(modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Box(modifier.size(size).clip(CircleShape).background(Nova.Card), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                MediaRouteButton(ContextThemeWrapper(ctx, androidx.appcompat.R.style.Theme_AppCompat)).also {
                    runCatching { CastButtonFactory.setUpMediaRouteButton(ctx.applicationContext, it) }
                    it.contentDescription = "Cast to TV"
                }
            },
            modifier = Modifier.size(size * 0.8f),
        )
    }
}

/**
 * Buffer gauge: how many seconds of video are loaded ahead, against the target buffer.
 * Turns red when fewer than 2 seconds are left (playback about to stall).
 */
@Composable
fun BufferGauge(bufferedMs: Long, targetMs: Long, modifier: Modifier = Modifier) {
    val fraction = if (targetMs > 0) bufferedMs.toFloat() / targetMs else 0f
    val low = bufferedMs < 2_000
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("Buffer", style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(120.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Nova.Subtle.copy(alpha = 0.5f))) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).background(if (low) Nova.Live else Nova.Accent))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "%.0f s / %d s".format(bufferedMs / 1000f, targetMs / 1000),
            style = MaterialTheme.typography.labelMedium, color = if (low) Nova.Live else Nova.MutedForeground,
        )
    }
}

/** Storage gauge with a label and "used / total" text. */
@Composable
fun StorageGauge(label: String, usedBytes: Long, maxBytes: Long, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Nova.Foreground, modifier = Modifier.weight(1f))
            Text(
                if (maxBytes > 0) "${formatBytes(usedBytes)} / ${formatBytes(maxBytes)}" else formatBytes(usedBytes),
                style = MaterialTheme.typography.labelMedium, color = Nova.MutedForeground,
            )
        }
        Spacer(Modifier.height(6.dp))
        val fraction = if (maxBytes > 0) usedBytes.toFloat() / maxBytes else 0f
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Nova.Subtle.copy(alpha = 0.5f))) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp)
                .background(if (fraction > 0.9f) Nova.Star else Nova.Accent))
        }
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toFloat())
    bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toFloat())
    bytes >= 1L shl 10 -> "%.0f KB".format(bytes / (1L shl 10).toFloat())
    else -> "$bytes B"
}
