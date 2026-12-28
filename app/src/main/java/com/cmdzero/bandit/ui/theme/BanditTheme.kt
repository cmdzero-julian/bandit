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

// Clean borderless matte dark palette (tonal card lift)
val DarkBanditColors = BanditColors(
    bgCanvas = Color(0xFF131316),
    bgCard = Color(0xFF1F2024),
    bgPill = Color(0xFF2B2C31),
    borderSubtle = Color(0x14FFFFFF),
    borderBevelTop = Color(0x1FFFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF8E8E93),
    textTertiary = Color(0xFF636366),
    accentSleep = Color(0xFF5E5CE6),
    accentVitals = Color(0xFF30D158),
    accentActivity = Color(0xFFFF9F0A),
    accentGoogle = Color(0xFF0A84FF),
    isDark = true
)

// Clean Apple Health / iOS Light grouped palette
val LightBanditColors = BanditColors(
    bgCanvas = Color(0xFFF2F2F7),
    bgCard = Color(0xFFFFFFFF),
    bgPill = Color(0xFFE9E9EE),
    borderSubtle = Color(0x14000000),
    borderBevelTop = Color(0x14000000),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF6C6C70),
    textTertiary = Color(0xFF8E8E93),
    accentSleep = Color(0xFF5856D6),
    accentVitals = Color(0xFF28A745),
    accentActivity = Color(0xFFFF9500),
    accentGoogle = Color(0xFF007AFF),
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
