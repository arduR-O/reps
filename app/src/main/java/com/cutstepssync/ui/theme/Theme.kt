package com.cutstepssync.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class RepsPaletteId(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    CARBON("carbon", "Carbon", "Neutral OLED with warm copper"),
    PITCH("pitch", "Pitch Black", "Pure black OLED with emerald"),
    MONOCHROME("monochrome", "Monochrome", "Graphite with stark white & ice"),
    SLATE("slate", "Slate", "Cool dark slate with crisp blue"),
    ;

    companion object {
        fun fromId(raw: String?): RepsPaletteId =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: CARBON
    }
}

@Immutable
data class RepsPalette(
    val id: RepsPaletteId,
    val canvas: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val inputSurface: Color,
    val navBarSurface: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSubtle: Color,
    val prAccent: Color,
    val prAccentSubtle: Color,
    val chartBlue: Color,
    val chartBlueSubtle: Color,
    val gain: Color,
    val gainSubtle: Color,
    val alert: Color,
    val alertSubtle: Color,
)

object RepsPalettes {
    val CARBON = RepsPalette(
        id = RepsPaletteId.CARBON,
        canvas = Color(0xFF08080A),
        surface = Color(0xFF121215),
        surfaceRaised = Color(0xFF1A1A1F),
        inputSurface = Color(0xFF1C1C22),
        navBarSurface = Color(0xFF0C0C0F),
        border = Color(0xFF23232A),
        borderStrong = Color(0xFF34343F),
        textPrimary = Color(0xFFF4F4F6),
        textSecondary = Color(0xFFA1A1AA),
        textMuted = Color(0xFF767681),
        accent = Color(0xFFE8A43C),
        onAccent = Color(0xFF08080A),
        accentSubtle = Color(0xFF271E11),
        prAccent = Color(0xFFE8A43C),
        prAccentSubtle = Color(0xFF271E11),
        chartBlue = Color(0xFF6BA3E8),
        chartBlueSubtle = Color(0xFF132032),
        gain = Color(0xFF4ADE9B),
        gainSubtle = Color(0xFF0E251B),
        alert = Color(0xFFF26D82),
        alertSubtle = Color(0xFF2B141A),
    )

    val PITCH = RepsPalette(
        id = RepsPaletteId.PITCH,
        canvas = Color(0xFF000000),
        surface = Color(0xFF0E0E11),
        surfaceRaised = Color(0xFF16161B),
        inputSurface = Color(0xFF18181E),
        navBarSurface = Color(0xFF060608),
        border = Color(0xFF1F1F26),
        borderStrong = Color(0xFF30303B),
        textPrimary = Color(0xFFF5F5F7),
        textSecondary = Color(0xFFA1A1AA),
        textMuted = Color(0xFF74747E),
        accent = Color(0xFF34D399),
        onAccent = Color(0xFF041A11),
        accentSubtle = Color(0xFF0B271D),
        prAccent = Color(0xFFE8A43C),
        prAccentSubtle = Color(0xFF271E11),
        chartBlue = Color(0xFF60A5FA),
        chartBlueSubtle = Color(0xFF0F1F33),
        gain = Color(0xFF34D399),
        gainSubtle = Color(0xFF0B271D),
        alert = Color(0xFFFB7185),
        alertSubtle = Color(0xFF2C1219),
    )

    val MONOCHROME = RepsPalette(
        id = RepsPaletteId.MONOCHROME,
        canvas = Color(0xFF09090B),
        surface = Color(0xFF131317),
        surfaceRaised = Color(0xFF1B1B21),
        inputSurface = Color(0xFF1D1D24),
        navBarSurface = Color(0xFF0D0D10),
        border = Color(0xFF24242C),
        borderStrong = Color(0xFF373743),
        textPrimary = Color(0xFFFAFAFA),
        textSecondary = Color(0xFFA1A1AA),
        textMuted = Color(0xFF767681),
        accent = Color(0xFFF4F4F5),
        onAccent = Color(0xFF09090B),
        accentSubtle = Color(0xFF25252C),
        prAccent = Color(0xFFE4E4E7),
        prAccentSubtle = Color(0xFF26262E),
        chartBlue = Color(0xFF7DD3FC),
        chartBlueSubtle = Color(0xFF102430),
        gain = Color(0xFFD4D4D8),
        gainSubtle = Color(0xFF23232A),
        alert = Color(0xFFF87171),
        alertSubtle = Color(0xFF2B1416),
    )

    val SLATE = RepsPalette(
        id = RepsPaletteId.SLATE,
        canvas = Color(0xFF0B0E14),
        surface = Color(0xFF131822),
        surfaceRaised = Color(0xFF1B2230),
        inputSurface = Color(0xFF1D2534),
        navBarSurface = Color(0xFF0F131B),
        border = Color(0xFF222B3B),
        borderStrong = Color(0xFF334157),
        textPrimary = Color(0xFFF1F5F9),
        textSecondary = Color(0xFF94A3B8),
        textMuted = Color(0xFF6E7E95),
        accent = Color(0xFF5EA8FF),
        onAccent = Color(0xFF061325),
        accentSubtle = Color(0xFF13233A),
        prAccent = Color(0xFFE8A43C),
        prAccentSubtle = Color(0xFF271E11),
        chartBlue = Color(0xFF5EA8FF),
        chartBlueSubtle = Color(0xFF13233A),
        gain = Color(0xFF34D399),
        gainSubtle = Color(0xFF0E261E),
        alert = Color(0xFFFB7185),
        alertSubtle = Color(0xFF2C141A),
    )

    fun forId(id: RepsPaletteId): RepsPalette = when (id) {
        RepsPaletteId.CARBON -> CARBON
        RepsPaletteId.PITCH -> PITCH
        RepsPaletteId.MONOCHROME -> MONOCHROME
        RepsPaletteId.SLATE -> SLATE
    }
}

val LocalRepsPalette = compositionLocalOf { RepsPalettes.CARBON }

/**
 * Active OLED palette backed by Compose snapshot state so every screen, dialog,
 * and Canvas draw scope updates instantaneously when the user switches themes.
 */
object RepsColors {
    private var _activePalette by mutableStateOf(RepsPalettes.CARBON)

    fun setActivePalette(palette: RepsPalette) {
        if (_activePalette != palette) {
            _activePalette = palette
        }
    }

    val Canvas: Color get() = _activePalette.canvas
    val Surface: Color get() = _activePalette.surface
    val SurfaceRaised: Color get() = _activePalette.surfaceRaised
    val InputSurface: Color get() = _activePalette.inputSurface
    val NavBarSurface: Color get() = _activePalette.navBarSurface
    val Border: Color get() = _activePalette.border
    val BorderStrong: Color get() = _activePalette.borderStrong

    val TextPrimary: Color get() = _activePalette.textPrimary
    val TextSecondary: Color get() = _activePalette.textSecondary
    val TextMuted: Color get() = _activePalette.textMuted

    val Accent: Color get() = _activePalette.accent
    val OnAccent: Color get() = _activePalette.onAccent
    val AccentSubtle: Color get() = _activePalette.accentSubtle
    val PrAccent: Color get() = _activePalette.prAccent
    val PrAccentSubtle: Color get() = _activePalette.prAccentSubtle

    val ChartBlue: Color get() = _activePalette.chartBlue
    val ChartBlueSubtle: Color get() = _activePalette.chartBlueSubtle
    val Gain: Color get() = _activePalette.gain
    val GainSubtle: Color get() = _activePalette.gainSubtle
    val Alert: Color get() = _activePalette.alert
    val AlertSubtle: Color get() = _activePalette.alertSubtle
}

object MuscleGroupColors {
    val Chest = Color(0xFFE07A9A)
    val Back = Color(0xFF6BA3E8)
    val Legs = Color(0xFF4FD19B)
    val Shoulders = Color(0xFF818CF8)
    val Biceps = Color(0xFFA78BFA)
    val Triceps = Color(0xFF45C4B6)
    val Abs = Color(0xFFE8925C)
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

private fun buildColorScheme(palette: RepsPalette) = darkColorScheme(
    primary = palette.accent,
    onPrimary = palette.onAccent,
    primaryContainer = palette.accentSubtle,
    onPrimaryContainer = palette.accent,
    secondary = palette.chartBlue,
    onSecondary = Color(0xFF051324),
    secondaryContainer = palette.chartBlueSubtle,
    onSecondaryContainer = palette.chartBlue,
    tertiary = palette.gain,
    onTertiary = Color(0xFF041C12),
    background = palette.canvas,
    onBackground = palette.textPrimary,
    surface = palette.surface,
    onSurface = palette.textPrimary,
    surfaceVariant = palette.inputSurface,
    onSurfaceVariant = palette.textSecondary,
    surfaceContainerLowest = palette.canvas,
    surfaceContainerLow = palette.navBarSurface,
    surfaceContainer = palette.surface,
    surfaceContainerHigh = palette.surfaceRaised,
    surfaceContainerHighest = palette.borderStrong,
    outline = palette.border,
    outlineVariant = palette.border,
    error = palette.alert,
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
fun RepsTheme(
    paletteId: RepsPaletteId = RepsPaletteId.CARBON,
    content: @Composable () -> Unit,
) {
    val palette = RepsPalettes.forId(paletteId)
    RepsColors.setActivePalette(palette)
    CompositionLocalProvider(LocalRepsPalette provides palette) {
        MaterialTheme(
            colorScheme = buildColorScheme(palette),
            typography = RepsTypography,
            content = content,
        )
    }
}
