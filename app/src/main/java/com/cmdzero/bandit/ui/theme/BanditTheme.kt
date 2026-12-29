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
    Font(R.font.geist_mono_variable, weight = FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.geist_mono_variable, weight = FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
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

/**
 * RAD-Weather-inspired understated Terminal / Dot-Matrix palette:
 * Dark Terminal: deep matte charcoal (#0A0C0F) with 1dp hairline card frames & phosphor accents.
 */
val DarkBanditColors = BanditColors(
    bgCanvas = Color(0xFF0A0C0F),
    bgCard = Color(0xFF12151B),
    bgPill = Color(0xFF1B1F28),
    borderSubtle = Color(0x1EFFFFFF),
    borderBevelTop = Color(0x2EFFFFFF),
    textPrimary = Color(0xFFF3F6FA),
    textSecondary = Color(0xFF8C96A6),
    textTertiary = Color(0xFF5C6574),
    accentSleep = Color(0xFF7B88FF),
    accentVitals = Color(0xFF34D399),
    accentActivity = Color(0xFFF59E0B),
    accentGoogle = Color(0xFF38BDF8),
    isDark = true
)

/**
 * Paper Light twin (RAD Terminal Light): warm archival paper (#F4F3EE),
 * crisp slate ink (#14181F), and razor-thin printed frames.
 */
val LightBanditColors = BanditColors(
    bgCanvas = Color(0xFFF4F3EE),
    bgCard = Color(0xFFFCFCF9),
    bgPill = Color(0xFFEBE9E1),
    borderSubtle = Color(0x1A14181F),
    borderBevelTop = Color(0x2A14181F),
    textPrimary = Color(0xFF14181F),
    textSecondary = Color(0xFF566070),
    textTertiary = Color(0xFF848D9C),
    accentSleep = Color(0xFF4F46E5),
    accentVitals = Color(0xFF10B981),
    accentActivity = Color(0xFFD97706),
    accentGoogle = Color(0xFF0284C7),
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
