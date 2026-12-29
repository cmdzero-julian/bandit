package com.cmdzero.bandit.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.cmdzero.bandit.R

@OptIn(ExperimentalTextApi::class)
val GeistSans = FontFamily(
    Font(R.font.geist_variable, weight = FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.geist_variable, weight = FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.geist_variable, weight = FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.geist_variable, weight = FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
)

@OptIn(ExperimentalTextApi::class)
val GeistMono = FontFamily(
    Font(R.font.geist_mono_variable, weight = FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.geist_mono_variable, weight = FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.geist_mono_variable, weight = FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600)))
)

@Immutable
data class BanditColors(
    val bgCanvas: Color,
    val bgCard: Color,
    val bgPill: Color,
    val borderSubtle: Color,
    val borderBevelTop: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentSleep: Color,
    val accentVitals: Color,
    val accentActivity: Color,
    val accentGoogle: Color,
    val isDark: Boolean
)

// Refined Bevel-inspired dark matte palette
val DarkBanditColors = BanditColors(
    bgCanvas = Color(0xFF111216),
    bgCard = Color(0xFF1C1D22),
    bgPill = Color(0xFF272930),
    borderSubtle = Color(0x14FFFFFF),
    borderBevelTop = Color(0x22FFFFFF),
    textPrimary = Color(0xFFF8F9FC),
    textSecondary = Color(0xFF9497A3),
    textTertiary = Color(0xFF666A78),
    accentSleep = Color(0xFF6E72F5),
    accentVitals = Color(0xFF34D35C),
    accentActivity = Color(0xFFF59E0B),
    accentGoogle = Color(0xFF38BDF8),
    isDark = true
)

// Crisp Bevel-inspired alabaster & pure-white light palette
val LightBanditColors = BanditColors(
    bgCanvas = Color(0xFFF5F6FA),
    bgCard = Color(0xFFFFFFFF),
    bgPill = Color(0xFFECEEF4),
    borderSubtle = Color(0x120F172A),
    borderBevelTop = Color(0x180F172A),
    textPrimary = Color(0xFF111318),
    textSecondary = Color(0xFF636878),
    textTertiary = Color(0xFF9196A6),
    accentSleep = Color(0xFF6366F1),
    accentVitals = Color(0xFF22C55E),
    accentActivity = Color(0xFFF59E0B),
    accentGoogle = Color(0xFF0EA5E9),
    isDark = false
)

val LocalBanditColors = staticCompositionLocalOf { DarkBanditColors }

private val BanditTypography = Typography(
    headlineSmall = TextStyle(fontFamily = GeistSans, fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = (-0.7).sp),
    titleMedium = TextStyle(fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = (-0.25).sp),
    bodyMedium = TextStyle(fontFamily = GeistSans, fontWeight = FontWeight.Normal, fontSize = 13.sp),
    labelMedium = TextStyle(fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = GeistMono, fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

@Composable
fun BanditTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkBanditColors else LightBanditColors
    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            background = colors.bgCanvas,
            surface = colors.bgCard,
            primary = colors.textPrimary,
            onPrimary = colors.bgCanvas,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary
        )
    } else {
        lightColorScheme(
            background = colors.bgCanvas,
            surface = colors.bgCard,
            primary = colors.textPrimary,
            onPrimary = colors.bgCanvas,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary
        )
    }

    CompositionLocalProvider(LocalBanditColors provides colors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = BanditTypography,
            content = content
        )
    }
}
