package com.novaiptv.player.ui.components

import com.novaiptv.player.i18n.tr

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

/** 10-foot UI focus (design system): 2 px #2FE0D0 border + 24 px glow at 35 % (scale 1.03 is applied by the caller). */
fun Modifier.focusGlow(focused: Boolean, shape: Shape): Modifier =
    if (!focused) this
    else this
        .shadow(24.dp, shape, ambientColor = Nova.AccentGlow, spotColor = Nova.Accent)
        .border(2.dp, Nova.Accent, shape)

/** A D-pad / touch / mouse friendly surface with lift + glow on focus. */
@Composable
fun FocusSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    color: Color = Nova.Card,
    focusedColor: Color = Nova.CardFocused,
    focusScale: Float = Nova.FOCUS_SCALE,
    showRing: Boolean = true,
    contentDescription: String? = null,
    /** Glass border (1 px white 12 %) when not focused. */
    outlined: Boolean = color.alpha in 0.01f..0.5f,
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
            .then(if (outlined && !(focused && showRing)) Modifier.border(1.dp, Nova.GlassBorder, shape) else Modifier)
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
    FocusSurface(onClick, modifier.size(size), CircleShape, color = color, contentDescription = contentDescription) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.align(Alignment.Center).size(size * 0.45f))
    }
}

/** Pill button: primary = cyan filled (tr("Watch Now")), secondary = grey (tr("+ Watchlist")). */
@Composable
fun PillButton(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    FocusSurface(
        onClick, modifier, RoundedCornerShape(com.novaiptv.player.ui.theme.Radius.Cta),
        color = if (primary) Nova.Accent else Nova.Glass,
        focusedColor = if (primary) Nova.Accent else Nova.CardFocused,
        contentDescription = label,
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

/** Filter chip: active = cyan outline + tint (tr("Tous") actif), default = glass pill. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(
        onClick, shape = RoundedCornerShape(50),
        color = if (selected) Nova.Accent.copy(alpha = 0.14f) else Nova.Glass,
        focusedColor = if (selected) Nova.Accent.copy(alpha = 0.22f) else Nova.CardFocused,
        outlined = !selected, contentDescription = label,
    ) {
        Text(
            label, style = MaterialTheme.typography.labelLarge,
            color = if (selected) Nova.Foreground else Nova.MutedForeground,
            modifier = Modifier
                .then(if (selected) Modifier.border(1.5.dp, Nova.Accent, RoundedCornerShape(50)) else Modifier)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** iOS-style switch (56 × 32): active track #2FE0D0 with a soft glow, white thumb. */
@Composable
fun NovaSwitch(checked: Boolean, modifier: Modifier = Modifier, alwaysActive: Boolean = false) {
    val lit = checked || alwaysActive
    val offset by androidx.compose.animation.core.animateDpAsState(if (checked) 26.dp else 2.dp, label = "thumb")
    Box(
        modifier.size(56.dp, 32.dp)
            .then(if (lit) Modifier.shadow(12.dp, RoundedCornerShape(50), ambientColor = Nova.AccentGlow, spotColor = Nova.Accent) else Modifier)
            .clip(RoundedCornerShape(50))
            .background(if (lit) Nova.Accent else Color.White.copy(alpha = 0.14f))
            .border(1.dp, if (lit) Nova.Accent else Nova.GlassBorder, RoundedCornerShape(50)),
    ) {
        Box(Modifier.padding(start = offset).align(Alignment.CenterStart).size(28.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White))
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
    Box(modifier.size(size).clip(CircleShape).background(Nova.Card).border(1.dp, Nova.GlassBorder, CircleShape), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                MediaRouteButton(ContextThemeWrapper(ctx, androidx.appcompat.R.style.Theme_AppCompat)).also {
                    runCatching { CastButtonFactory.setUpMediaRouteButton(ctx.applicationContext, it) }
                    it.contentDescription = tr("Cast to TV")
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

/** IPTV Unlocked logo: padlock-play symbol + "IPTV / UNLOCKED" wordmark (from design/brand, see tools/build_brand.py). */
@Composable
fun BrandLogo(modifier: Modifier = Modifier, height: Dp = 44.dp, wordmark: Boolean = true) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(com.novaiptv.player.R.drawable.brand_symbol), "IPTV Unlocked",
            Modifier.size(height),
        )
        if (wordmark) {
            Spacer(Modifier.width(height * 0.3f))
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(com.novaiptv.player.R.drawable.brand_wordmark), null,
                Modifier.height(height * 0.8f),
            )
        }
    }
}
