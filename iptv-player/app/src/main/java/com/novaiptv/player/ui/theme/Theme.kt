package com.novaiptv.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.novaiptv.player.R

/**
 * Design tokens. Base: "Dark Mode (OLED)" system from UI/UX Pro Max (near-black surfaces,
 * high-contrast foreground, visible focus ring), tuned to the reference layouts: cyan focus
 * glow and primary actions, orange favorites, red "Live" tag.
 */
object Nova {
    val Background = Color(0xFF0D0F14)
    val BackgroundTop = Color(0xFF151823)
    val Rail = Color(0xFF111319)
    val Card = Color(0xFF1E2129)
    val CardHigh = Color(0xFF2A2E39)
    val CardFocused = Color(0xFF323745)
    val Muted = Color(0xFF262A34)
    val Foreground = Color(0xFFF5F7FA)
    val MutedForeground = Color(0xFFA0A8B8)   // 7:1 on Card
    val Subtle = Color(0xFF5F6675)
    val Accent = Color(0xFF22D3EE)            // focus glow, primary buttons, progress
    val OnAccent = Color(0xFF06151A)
    val Star = Color(0xFFFF8A1F)              // favorites, "New"
    val Live = Color(0xFFE5484D)
    val Indigo = Color(0xFF4338CA)
    val Ring = Accent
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
    headlineMedium = style(28, FontWeight.SemiBold),
    titleLarge = style(22, FontWeight.SemiBold),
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
            onPrimary = Nova.OnAccent,
            secondary = Nova.Indigo,
            background = Nova.Background,
            onBackground = Nova.Foreground,
            surface = Nova.Card,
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
