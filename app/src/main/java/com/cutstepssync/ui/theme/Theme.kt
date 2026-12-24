package com.cutstepssync.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Precision OLED Carbon-Obsidian palette calibrated for high-contrast legibility
 * on the OnePlus 15R AMOLED display in gym lighting and dark rooms.
 */
object RepsColors {
    val Canvas = Color(0xFF090B0E)
    val Surface = Color(0xFF141821)
    val SurfaceRaised = Color(0xFF1B202C)
    val InputSurface = Color(0xFF1C222F)
    val NavBarSurface = Color(0xFF0E1117)
    val Border = Color(0xFF1E2432)
    val BorderStrong = Color(0xFF2F384B)

    val TextPrimary = Color(0xFFF3F6FA)
    val TextSecondary = Color(0xFF9BA4B5)
    val TextMuted = Color(0xFF727C91)

    val Accent = Color(0xFFF5A623)
    val OnAccent = Color(0xFF090B0E)
    val AccentSubtle = Color(0xFF2B2110)

    val ChartBlue = Color(0xFF56A8FF)
    val ChartBlueSubtle = Color(0xFF132236)
    val Gain = Color(0xFF2EE09A)
    val GainSubtle = Color(0xFF0E261E)
    val Alert = Color(0xFFFF6B81)
    val AlertSubtle = Color(0xFF2C141A)
}

object MuscleGroupColors {
    val Chest = Color(0xFFF472B6)
    val Back = Color(0xFF56A8FF)
    val Legs = Color(0xFF2EE09A)
    val Shoulders = Color(0xFFFBBF24)
    val Biceps = Color(0xFFB78BFA)
    val Triceps = Color(0xFF2DD4BF)
    val Abs = Color(0xFFFB923C)
    val Cardio = Color(0xFF94A3B8)

    val StandardCategories: List<String> = listOf(
        "Chest",
        "Back",
        "Legs",
        "Shoulders",
        "Biceps",
        "Triceps",
        "Abs",
        "Cardio",
    )

    fun colorFor(category: String): Color = when (category.trim().lowercase()) {
        "chest" -> Chest
        "back" -> Back
        "legs", "quads", "hamstrings", "glutes", "calves" -> Legs
        "shoulders", "delts", "traps" -> Shoulders
        "biceps" -> Biceps
        "triceps" -> Triceps
        "abs", "core" -> Abs
        "cardio" -> Cardio
        else -> RepsColors.ChartBlue
    }

    fun parseHexOrDefault(hex: String?, fallback: Color = RepsColors.Accent): Color {
        if (hex.isNullOrBlank()) return fallback
        return runCatching {
            val cleaned = hex.trim().removePrefix("#")
            val parsed = cleaned.toLong(16)
            when (cleaned.length) {
                6 -> Color((0xFF000000L or parsed).toInt())
                8 -> Color(parsed.toInt())
                else -> fallback
            }
        }.getOrDefault(fallback)
    }
}

private val RepsColorScheme = darkColorScheme(
    primary = RepsColors.Accent,
    onPrimary = RepsColors.OnAccent,
    primaryContainer = RepsColors.AccentSubtle,
    onPrimaryContainer = RepsColors.Accent,
    secondary = RepsColors.ChartBlue,
    onSecondary = Color(0xFF051324),
    secondaryContainer = RepsColors.ChartBlueSubtle,
    onSecondaryContainer = RepsColors.ChartBlue,
    tertiary = RepsColors.Gain,
    onTertiary = Color(0xFF041C12),
    background = RepsColors.Canvas,
    onBackground = RepsColors.TextPrimary,
    surface = RepsColors.Surface,
    onSurface = RepsColors.TextPrimary,
    surfaceVariant = RepsColors.InputSurface,
    onSurfaceVariant = RepsColors.TextSecondary,
    surfaceContainerLowest = RepsColors.Canvas,
    surfaceContainerLow = RepsColors.NavBarSurface,
    surfaceContainer = RepsColors.Surface,
    surfaceContainerHigh = RepsColors.SurfaceRaised,
    surfaceContainerHighest = Color(0xFF232938),
    outline = RepsColors.Border,
    outlineVariant = RepsColors.Border,
    error = RepsColors.Alert,
    onError = Color(0xFF25050B),
)

val RepsTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp,
        fontFeatureSettings = "tnum",
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontFeatureSettings = "tnum",
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    ),
)

@Composable
fun RepsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RepsColorScheme,
        typography = RepsTypography,
        content = content,
    )
}
