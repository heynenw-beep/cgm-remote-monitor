package com.novaiptv.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.novaiptv.player.R

/**
 * Design tokens (IPTV Unlocked design system v1.1, colours from the logo in design/brand). Base: "Dark Mode (OLED)" system from UI/UX Pro Max (near-black surfaces,
 * high-contrast foreground, visible focus ring), tuned to the reference layouts: cyan focus
 * glow and primary actions, orange favorites, red "Live" tag.
 */
object Nova {
    // ---- IPTV Design System v1.0 ----
    /** Main background (logo outer #0B141D), with a radial #122333 (logo card) in the centre (see [Nova.backgroundBrush]). */
    val Background = Color(0xFF0B141D)
    val BackgroundCenter = Color(0xFF122333)
    val BackgroundTop = BackgroundCenter
    /** Glass surface: white 6 %, 1 px border white 12 %. Translucent, so it adapts to what is behind. */
    val Glass = Color.White.copy(alpha = 0.06f)
    val GlassBorder = Color.White.copy(alpha = 0.12f)
    val Card = Glass
    val CardHigh = Color.White.copy(alpha = 0.10f)
    val CardFocused = Color.White.copy(alpha = 0.12f)
    val Muted = Color.White.copy(alpha = 0.04f)
    /** Opaque surfaces for dialogs, menus and the side rail. */
    val Rail = Color(0xFF0A1219)
    val Surface = Color(0xFF122333)
    /** Titles 700 #FFFFFF, subtitles 400 #94A3B8. */
    val Foreground = Color(0xFFFFFFFF)
    val MutedForeground = Color(0xFF94A3B8)
    val Subtle = Color(0xFF5B6678)
    /** 10-foot UI focus accent: 2 px border, 24 px glow at 35 %, scale 1.03. */
    val Accent = Color(0xFF0EE6CF)
    /** Second colour of the logo gradient (teal → blue). */
    val AccentBlue = Color(0xFF14ADCF)
    /** Light grey of the padlock. */
    val BrandLight = Color(0xFFDFE8F1)
    val AccentGlow = Accent.copy(alpha = 0.35f)
    val OnAccent = Color(0xFF04201E)
    const val FOCUS_SCALE = 1.03f
    /** Kids badge. */
    val Kids = Color(0xFFF59E0B)
    val Star = Color(0xFFF59E0B)
    val Live = Color(0xFFEF4444)
    val Indigo = Color(0xFF4338CA)
    val Ring = Accent

    /** Design-system palette (teal family, mauve, salmon, grey, white). */
    val Palette = listOf(Color(0xFF1F5F63), Color(0xFF2A8C8C), Color(0xFF3F6B78), Color(0xFFB45A8C),
        Color(0xFFE8896A), Color(0xFF9AA4B2), Color(0xFFFFFFFF))

    val backgroundBrush: Brush
        get() = Brush.radialGradient(listOf(BackgroundCenter, Background), radius = 1800f)
}

/** Border radii: main cards 20, profile cards 18, CTA buttons 12, pills & toggle fully rounded. */
object Radius {
    val Card = 20.dp
    val Profile = 18.dp
    val Cta = 12.dp
}

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private fun style(size: Int, weight: FontWeight, spacing: Double = 0.0) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, fontWeight = weight, letterSpacing = spacing.sp)

private val NovaTypography = Typography(
    displayLarge = style(64, FontWeight.Normal, -1.5),
    displayMedium = style(44, FontWeight.Bold, -0.5),    // hero titles
    headlineMedium = style(28, FontWeight.Bold),
    titleLarge = style(22, FontWeight.Bold),
    titleMedium = style(17, FontWeight.SemiBold),
    bodyLarge = style(16, FontWeight.Normal),
    bodyMedium = style(14, FontWeight.Normal),
    labelLarge = style(14, FontWeight.Medium),
    labelMedium = style(12, FontWeight.Medium),
    labelSmall = style(10, FontWeight.Bold, 0.5),
)

@Composable
fun NovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Nova.Accent,
            surfaceContainer = Nova.Surface,
            surfaceContainerHigh = Nova.Surface,
            onPrimary = Nova.OnAccent,
            secondary = Nova.Indigo,
            background = Nova.Background,
            onBackground = Nova.Foreground,
            surface = Nova.Surface,
            onSurface = Nova.Foreground,
            surfaceVariant = Nova.CardHigh,
            onSurfaceVariant = Nova.MutedForeground,
            error = Nova.Live,
            outline = Nova.Subtle,
        ),
        typography = NovaTypography,
        content = content,
    )
}
