package com.cutstepssync.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class RepsThemeCategory(val label: String) {
    ALL("All"),
    ANIMATED("Animated"),
    CLASSIC("Classic"),
    LIGHT("Light"),
}

enum class AmbientThemeStyle {
    NONE,
    SAKURA,
    AURORA,
    ASCII,
    SYNTHWAVE,
    TOPO,
    TOKYO_RAIN,
    EMBER,
    STARFIELD,
    SUNLIGHT,
}

enum class ThemeMotionLevel(val id: String, val label: String) {
    OFF("off", "Still"),
    SUBTLE("subtle", "Subtle"),
    VIVID("vivid", "Vivid"),
    ;

    companion object {
        fun fromId(raw: String?): ThemeMotionLevel = when (raw?.trim()?.lowercase()) {
            "off", "still" -> OFF
            "vivid" -> VIVID
            else -> SUBTLE
        }
    }
}

enum class GymCompanionId(
    val id: String,
    val label: String,
    val shortLabel: String,
    val tagline: String,
) {
    NONE("none", "None", "Off", "Minimalist · no companion"),
    IRON_CAT("iron_cat", "Iron Cat", "Cat", "Iron Cat · lifts with every set"),
    PIXEL_SHIBA("pixel_shiba", "Shiba", "Shiba", "Shiba · cheers on PRs"),
    MINI_MECH("mini_mech", "Iron Bot", "Bot", "Iron Bot · curls on every set"),
    ZEN_KOI("zen_koi", "Zen Koi", "Koi", "Zen Koi · ripples on sets"),
    ;

    companion object {
        fun fromId(raw: String?): GymCompanionId =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class RepsPaletteId(
    val id: String,
    val label: String,
    val subtitle: String,
    val category: RepsThemeCategory,
    val ambientStyle: AmbientThemeStyle,
    val isLight: Boolean = false,
) {
    CARBON("carbon", "Carbon", "Obsidian OLED · forged copper", RepsThemeCategory.CLASSIC, AmbientThemeStyle.NONE),
    PITCH("pitch", "Pitch OLED", "Pure black · electric teal", RepsThemeCategory.CLASSIC, AmbientThemeStyle.NONE),
    MONOCHROME("monochrome", "Monochrome", "Graphite · titanium white", RepsThemeCategory.CLASSIC, AmbientThemeStyle.NONE),
    SAKURA("sakura", "Kyoto Sakura", "Drifting blossoms · plum dusk", RepsThemeCategory.ANIMATED, AmbientThemeStyle.SAKURA),
    AURORA("aurora", "Aurora", "Northern rays · arctic night", RepsThemeCategory.ANIMATED, AmbientThemeStyle.AURORA),
    ASCII("ascii", "ASCII Wave", "Generative glyphs · phosphor", RepsThemeCategory.ANIMATED, AmbientThemeStyle.ASCII),
    SYNTHWAVE("synthwave", "Synthwave", "Outrun grid · dusk horizon", RepsThemeCategory.ANIMATED, AmbientThemeStyle.SYNTHWAVE),
    TOPO("topo", "Topo Alpine", "Contour rings · mossy dark", RepsThemeCategory.ANIMATED, AmbientThemeStyle.TOPO),
    TOKYO_RAIN("tokyo_rain", "Tokyo Rain", "Parallax drizzle · midnight", RepsThemeCategory.ANIMATED, AmbientThemeStyle.TOKYO_RAIN),
    EMBER("ember", "Ember Forge", "Bokeh sparks · molten hearth", RepsThemeCategory.ANIMATED, AmbientThemeStyle.EMBER),
    STARFIELD("starfield", "Starfield", "Constellations · deep cosmos", RepsThemeCategory.ANIMATED, AmbientThemeStyle.STARFIELD),
    PAPER("paper", "Daylight Paper", "Swiss alabaster · sunlit", RepsThemeCategory.LIGHT, AmbientThemeStyle.SUNLIGHT, isLight = true),
    ;

    val isAnimated: Boolean get() = ambientStyle != AmbientThemeStyle.NONE && ambientStyle != AmbientThemeStyle.SUNLIGHT
    val hasAtmosphericBackdrop: Boolean get() = ambientStyle != AmbientThemeStyle.NONE

    companion object {
        val ALL_IDS: Set<String> = entries.map { it.id }.toSet()

        fun fromId(raw: String?): RepsPaletteId = when (raw?.trim()?.lowercase()) {
            "matrix" -> ASCII
            "slate" -> TOKYO_RAIN
            else -> entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: CARBON
        }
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
    val ambientPrimary: Color = accent,
    val ambientSecondary: Color = chartBlue,
    val isLight: Boolean = id.isLight,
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
        gain = Color(0xFF56C999),
        gainSubtle = Color(0xFF10251C),
        alert = Color(0xFFF26D82),
        alertSubtle = Color(0xFF2B141A),
    )

    val PITCH = RepsPalette(
        id = RepsPaletteId.PITCH,
        canvas = Color(0xFF000000),
        surface = Color(0xFF0D0E12),
        surfaceRaised = Color(0xFF15171E),
        inputSurface = Color(0xFF181A22),
        navBarSurface = Color(0xFF050608),
        border = Color(0xFF1E212B),
        borderStrong = Color(0xFF2F3443),
        textPrimary = Color(0xFFF5F5F7),
        textSecondary = Color(0xFFA1A6B2),
        textMuted = Color(0xFF727784),
        accent = Color(0xFF2DD4BF),
        onAccent = Color(0xFF031917),
        accentSubtle = Color(0xFF0A2422),
        prAccent = Color(0xFFF5B041),
        prAccentSubtle = Color(0xFF291F0F),
        chartBlue = Color(0xFF60A5FA),
        chartBlueSubtle = Color(0xFF0F1F33),
        gain = Color(0xFF7DD3FC),
        gainSubtle = Color(0xFF0C2233),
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
        prAccent = Color(0xFFFDE047),
        prAccentSubtle = Color(0xFF2A2610),
        chartBlue = Color(0xFF7DD3FC),
        chartBlueSubtle = Color(0xFF102430),
        gain = Color(0xFF6EE7B7),
        gainSubtle = Color(0xFF0E251B),
        alert = Color(0xFFF87171),
        alertSubtle = Color(0xFF2B1416),
    )

    // Rosé Pine-harmonized plum dusk: blossom pink + soft jade-sage completion + champagne gold PR
    val SAKURA = RepsPalette(
        id = RepsPaletteId.SAKURA,
        canvas = Color(0xFF110C18),
        surface = Color(0xFF1B1426),
        surfaceRaised = Color(0xFF261D35),
        inputSurface = Color(0xFF271E36),
        navBarSurface = Color(0xFF140F1D),
        border = Color(0xFF332645),
        borderStrong = Color(0xFF4A3863),
        textPrimary = Color(0xFFFAF3F7),
        textSecondary = Color(0xFFC2B0CE),
        textMuted = Color(0xFF8E7B9C),
        accent = Color(0xFFF296B5),
        onAccent = Color(0xFF1E0B14),
        accentSubtle = Color(0xFF361C2E),
        prAccent = Color(0xFFF6C785),
        prAccentSubtle = Color(0xFF33251D),
        chartBlue = Color(0xFF9CC5F8),
        chartBlueSubtle = Color(0xFF1A243C),
        gain = Color(0xFF7ED4B2),
        gainSubtle = Color(0xFF152926),
        alert = Color(0xFFFF7A90),
        alertSubtle = Color(0xFF331620),
        ambientPrimary = Color(0xFFF49AB9),
        ambientSecondary = Color(0xFFFBD1E3),
    )

    // Arctic northern sky: refined glacial teal + ice-mint completion + warm arctic gold PR (clean Nordic triad)
    val AURORA = RepsPalette(
        id = RepsPaletteId.AURORA,
        canvas = Color(0xFF060D14),
        surface = Color(0xFF0F1924),
        surfaceRaised = Color(0xFF172636),
        inputSurface = Color(0xFF182838),
        navBarSurface = Color(0xFF09121B),
        border = Color(0xFF1F3346),
        borderStrong = Color(0xFF304D67),
        textPrimary = Color(0xFFF0FDFA),
        textSecondary = Color(0xFF9FB9C9),
        textMuted = Color(0xFF708B9E),
        accent = Color(0xFF35D6BA),
        onAccent = Color(0xFF041A16),
        accentSubtle = Color(0xFF0B2A27),
        prAccent = Color(0xFFF6CB72),
        prAccentSubtle = Color(0xFF2B2314),
        chartBlue = Color(0xFF60A5FA),
        chartBlueSubtle = Color(0xFF112339),
        gain = Color(0xFF7DD3FC),
        gainSubtle = Color(0xFF0E2538),
        alert = Color(0xFFFB7185),
        alertSubtle = Color(0xFF2E141B),
        ambientPrimary = Color(0xFF35D6BA),
        ambientSecondary = Color(0xFFA78BFA),
    )

    // Generative ASCII Wave phosphor terminal: calm emerald + pale mint completion + CRT amber PR
    val ASCII = RepsPalette(
        id = RepsPaletteId.ASCII,
        canvas = Color(0xFF050B08),
        surface = Color(0xFF0C1812),
        surfaceRaised = Color(0xFF14261D),
        inputSurface = Color(0xFF15281E),
        navBarSurface = Color(0xFF08110C),
        border = Color(0xFF1D3829),
        borderStrong = Color(0xFF2D543E),
        textPrimary = Color(0xFFECFFF4),
        textSecondary = Color(0xFF95C2A9),
        textMuted = Color(0xFF678E78),
        accent = Color(0xFF2FD882),
        onAccent = Color(0xFF041C10),
        accentSubtle = Color(0xFF0C2B1B),
        prAccent = Color(0xFFF7C66A),
        prAccentSubtle = Color(0xFF2E2411),
        chartBlue = Color(0xFF56CCF2),
        chartBlueSubtle = Color(0xFF0D2532),
        gain = Color(0xFF7AF0B8),
        gainSubtle = Color(0xFF0D291D),
        alert = Color(0xFFFB7185),
        alertSubtle = Color(0xFF2D1219),
        ambientPrimary = Color(0xFF2FD882),
        ambientSecondary = Color(0xFF188C54),
    )

    // Outrun dusk horizon: sunset magenta-coral + synth-cyan completion + solar gold PR
    val SYNTHWAVE = RepsPalette(
        id = RepsPaletteId.SYNTHWAVE,
        canvas = Color(0xFF0B0718),
        surface = Color(0xFF151029),
        surfaceRaised = Color(0xFF20183D),
        inputSurface = Color(0xFF221A40),
        navBarSurface = Color(0xFF0F0B1F),
        border = Color(0xFF2E2352),
        borderStrong = Color(0xFF453678),
        textPrimary = Color(0xFFF9F2FF),
        textSecondary = Color(0xFFBBAED8),
        textMuted = Color(0xFF8779A8),
        accent = Color(0xFFFF669D),
        onAccent = Color(0xFF220612),
        accentSubtle = Color(0xFF36142B),
        prAccent = Color(0xFFFFD166),
        prAccentSubtle = Color(0xFF332612),
        chartBlue = Color(0xFF38BDF8),
        chartBlueSubtle = Color(0xFF10243C),
        gain = Color(0xFF4EE1F5),
        gainSubtle = Color(0xFF0F2938),
        alert = Color(0xFFFF6B81),
        alertSubtle = Color(0xFF341420),
        ambientPrimary = Color(0xFFFF669D),
        ambientSecondary = Color(0xFF7C5CFF),
    )

    // Everforest-inspired alpine cartography: mossy dark + warm cream ink + sage + autumn gold PR
    val TOPO = RepsPalette(
        id = RepsPaletteId.TOPO,
        canvas = Color(0xFF0D1311),
        surface = Color(0xFF161F1C),
        surfaceRaised = Color(0xFF202D29),
        inputSurface = Color(0xFF22302B),
        navBarSurface = Color(0xFF101715),
        border = Color(0xFF293B35),
        borderStrong = Color(0xFF3D574E),
        textPrimary = Color(0xFFEDE6D6),
        textSecondary = Color(0xFFAAB8AE),
        textMuted = Color(0xFF79897F),
        accent = Color(0xFF87C995),
        onAccent = Color(0xFF0C1C11),
        accentSubtle = Color(0xFF192E22),
        prAccent = Color(0xFFE5C07B),
        prAccentSubtle = Color(0xFF2D2719),
        chartBlue = Color(0xFF7FB5C9),
        chartBlueSubtle = Color(0xFF162830),
        gain = Color(0xFFA7D88A),
        gainSubtle = Color(0xFF1C2D1C),
        alert = Color(0xFFE67E80),
        alertSubtle = Color(0xFF301A1B),
        ambientPrimary = Color(0xFF87C995),
        ambientSecondary = Color(0xFF7FB5C9),
    )

    // Tokyo Night rainy window: deep midnight blue + neon sky blue + warm lantern gold PR
    val TOKYO_RAIN = RepsPalette(
        id = RepsPaletteId.TOKYO_RAIN,
        canvas = Color(0xFF0A0E1A),
        surface = Color(0xFF13192B),
        surfaceRaised = Color(0xFF1C243D),
        inputSurface = Color(0xFF1E2742),
        navBarSurface = Color(0xFF0D1221),
        border = Color(0xFF253152),
        borderStrong = Color(0xFF384978),
        textPrimary = Color(0xFFEDF2FF),
        textSecondary = Color(0xFFA0B0D8),
        textMuted = Color(0xFF7282AA),
        accent = Color(0xFF7AA2F7),
        onAccent = Color(0xFF071126),
        accentSubtle = Color(0xFF152242),
        prAccent = Color(0xFFF4C972),
        prAccentSubtle = Color(0xFF2A2315),
        chartBlue = Color(0xFF7DCFFF),
        chartBlueSubtle = Color(0xFF11263B),
        gain = Color(0xFF5CE0A8),
        gainSubtle = Color(0xFF0F2A24),
        alert = Color(0xFFF7768E),
        alertSubtle = Color(0xFF301622),
        ambientPrimary = Color(0xFF7AA2F7),
        ambientSecondary = Color(0xFFBB9AF7),
    )

    // Warm molten forge: charcoal-obsidian + glowing copper + warm jade completion + molten gold PR
    val EMBER = RepsPalette(
        id = RepsPaletteId.EMBER,
        canvas = Color(0xFF0E0807),
        surface = Color(0xFF1A110E),
        surfaceRaised = Color(0xFF261915),
        inputSurface = Color(0xFF281B17),
        navBarSurface = Color(0xFF120B09),
        border = Color(0xFF36231E),
        borderStrong = Color(0xFF52352D),
        textPrimary = Color(0xFFFBF5F2),
        textSecondary = Color(0xFFC7ADA4),
        textMuted = Color(0xFF917870),
        accent = Color(0xFFFF8559),
        onAccent = Color(0xFF200B04),
        accentSubtle = Color(0xFF361A11),
        prAccent = Color(0xFFFFCA57),
        prAccentSubtle = Color(0xFF33260F),
        chartBlue = Color(0xFF7CB7F5),
        chartBlueSubtle = Color(0xFF152232),
        gain = Color(0xFF5CE0A8),
        gainSubtle = Color(0xFF11291F),
        alert = Color(0xFFFF667F),
        alertSubtle = Color(0xFF33131A),
        ambientPrimary = Color(0xFFFF8559),
        ambientSecondary = Color(0xFFFFCA57),
    )

    // Deep indigo cosmos: constellations + starlight periwinkle + aurora mint + star gold PR
    val STARFIELD = RepsPalette(
        id = RepsPaletteId.STARFIELD,
        canvas = Color(0xFF050710),
        surface = Color(0xFF0F1426),
        surfaceRaised = Color(0xFF18203B),
        inputSurface = Color(0xFF1B2442),
        navBarSurface = Color(0xFF090D1A),
        border = Color(0xFF232E52),
        borderStrong = Color(0xFF384A80),
        textPrimary = Color(0xFFF2F5FF),
        textSecondary = Color(0xFFA4B2DB),
        textMuted = Color(0xFF7685B0),
        accent = Color(0xFF94A0FF),
        onAccent = Color(0xFF090C24),
        accentSubtle = Color(0xFF1D244D),
        prAccent = Color(0xFFFCD34D),
        prAccentSubtle = Color(0xFF302810),
        chartBlue = Color(0xFF60A5FA),
        chartBlueSubtle = Color(0xFF12233E),
        gain = Color(0xFF5CE0A8),
        gainSubtle = Color(0xFF0E2922),
        alert = Color(0xFFFB7185),
        alertSubtle = Color(0xFF2E141D),
        ambientPrimary = Color(0xFFD6E0FF),
        ambientSecondary = Color(0xFF8B98FF),
    )

    // Swiss archival paper: warm alabaster + sunlit corner wash + refined Braun terracotta + botanical sage
    val PAPER = RepsPalette(
        id = RepsPaletteId.PAPER,
        canvas = Color(0xFFF4F1EA),
        surface = Color(0xFFFFFFFF),
        surfaceRaised = Color(0xFFECE7DD),
        inputSurface = Color(0xFFF8F6F1),
        navBarSurface = Color(0xFFFAF8F3),
        border = Color(0xFFDFD8CC),
        borderStrong = Color(0xFFC2B9AA),
        textPrimary = Color(0xFF16161A),
        textSecondary = Color(0xFF4A4A52),
        textMuted = Color(0xFF5B5B66),
        accent = Color(0xFFB54724),
        onAccent = Color(0xFFFFFFFF),
        accentSubtle = Color(0xFFF9EAE3),
        prAccent = Color(0xFF92400E),
        prAccentSubtle = Color(0xFFFEF3C7),
        chartBlue = Color(0xFF2563EB),
        chartBlueSubtle = Color(0xFFDBEAFE),
        gain = Color(0xFF2D6A4F),
        gainSubtle = Color(0xFFE2F0E8),
        alert = Color(0xFFDC2626),
        alertSubtle = Color(0xFFFEE2E2),
        ambientPrimary = Color(0xFFE6A756),
        ambientSecondary = Color(0xFFB54724),
        isLight = true,
    )

    fun forId(id: RepsPaletteId): RepsPalette = when (id) {
        RepsPaletteId.CARBON -> CARBON
        RepsPaletteId.PITCH -> PITCH
        RepsPaletteId.MONOCHROME -> MONOCHROME
        RepsPaletteId.SAKURA -> SAKURA
        RepsPaletteId.AURORA -> AURORA
        RepsPaletteId.ASCII -> ASCII
        RepsPaletteId.SYNTHWAVE -> SYNTHWAVE
        RepsPaletteId.TOPO -> TOPO
        RepsPaletteId.TOKYO_RAIN -> TOKYO_RAIN
        RepsPaletteId.EMBER -> EMBER
        RepsPaletteId.STARFIELD -> STARFIELD
        RepsPaletteId.PAPER -> PAPER
    }
}

val LocalRepsPalette = compositionLocalOf { RepsPalettes.CARBON }
val LocalThemeMotionLevel = compositionLocalOf { ThemeMotionLevel.SUBTLE }
val LocalGymCompanionId = compositionLocalOf { GymCompanionId.NONE }
val LocalAmbientBackdropActive = compositionLocalOf { false }
val LocalReduceMotion = compositionLocalOf { false }

/**
 * Active palette resolved directly from `LocalRepsPalette` (`@ReadOnlyComposable`) so every
 * theme switch happens in a single composition pass with zero global mutable state or
 * mixed dark/light intermediate frames.
 */
object RepsColors {
    val ActivePalette: RepsPalette
        @Composable @ReadOnlyComposable
        get() = LocalRepsPalette.current

    val IsLight: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalRepsPalette.current.isLight

    val Canvas: Color
        @Composable @ReadOnlyComposable
        get() = LocalRepsPalette.current.canvas

    val ScreenBackground: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalAmbientBackdropActive.current) Color.Transparent else LocalRepsPalette.current.canvas

    /** Lightly frosted surface on atmospheric themes so ambient art breathes softly behind cards. */
    val CardSurface: Color
        @Composable @ReadOnlyComposable
        get() {
            val palette = LocalRepsPalette.current
            return if (LocalAmbientBackdropActive.current && palette.id.hasAtmosphericBackdrop) {
                palette.surface.copy(alpha = if (palette.isLight) 0.92f else 0.87f)
            } else {
                palette.surface
            }
        }

    val Surface: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.surface
    val SurfaceRaised: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.surfaceRaised
    val InputSurface: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.inputSurface
    val NavBarSurface: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.navBarSurface
    val Border: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.border
    val BorderStrong: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.borderStrong

    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.textSecondary
    val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.textMuted

    val Accent: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.accent
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.onAccent
    val AccentSubtle: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.accentSubtle
    val PrAccent: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.prAccent
    val PrAccentSubtle: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.prAccentSubtle

    val ChartBlue: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.chartBlue
    val ChartBlueSubtle: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.chartBlueSubtle
    val Gain: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.gain
    val GainSubtle: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.gainSubtle
    val Alert: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.alert
    val AlertSubtle: Color @Composable @ReadOnlyComposable get() = LocalRepsPalette.current.alertSubtle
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

    @Composable
    @ReadOnlyComposable
    fun colorFor(category: String): Color {
        val palette = LocalRepsPalette.current
        val isLight = palette.isLight
        return when (category.trim().lowercase()) {
            "chest" -> if (isLight) Color(0xFFBE185D) else Chest
            "back" -> if (isLight) Color(0xFF1D4ED8) else Back
            "legs", "quads", "hamstrings", "glutes", "calves" -> if (isLight) Color(0xFF2D6A4F) else Legs
            "shoulders", "delts", "traps" -> if (isLight) Color(0xFF4338CA) else Shoulders
            "biceps" -> if (isLight) Color(0xFF6D28D9) else Biceps
            "triceps" -> if (isLight) Color(0xFF0F766E) else Triceps
            "abs", "core" -> if (isLight) Color(0xFFC2410C) else Abs
            "cardio" -> if (isLight) Color(0xFF475569) else Cardio
            else -> palette.chartBlue
        }
    }

    fun parseHexOrDefault(hex: String?, fallback: Color = RepsPalettes.CARBON.accent): Color {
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

private fun buildColorScheme(palette: RepsPalette) = if (palette.isLight) {
    lightColorScheme(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        primaryContainer = palette.accentSubtle,
        onPrimaryContainer = palette.accent,
        secondary = palette.chartBlue,
        onSecondary = Color.White,
        secondaryContainer = palette.chartBlueSubtle,
        onSecondaryContainer = palette.chartBlue,
        tertiary = palette.gain,
        onTertiary = Color.White,
        background = palette.canvas,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.inputSurface,
        onSurfaceVariant = palette.textSecondary,
        surfaceContainerLowest = palette.surface,
        surfaceContainerLow = palette.navBarSurface,
        surfaceContainer = palette.surface,
        surfaceContainerHigh = palette.surfaceRaised,
        surfaceContainerHighest = palette.borderStrong,
        outline = palette.border,
        outlineVariant = palette.border,
        error = palette.alert,
        onError = Color.White,
    )
} else {
    darkColorScheme(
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
}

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
    motionLevel: ThemeMotionLevel = ThemeMotionLevel.SUBTLE,
    companionId: GymCompanionId = GymCompanionId.NONE,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val targetPalette = RepsPalettes.forId(paletteId)
    val colorScheme = remember(targetPalette) { buildColorScheme(targetPalette) }
    CompositionLocalProvider(
        LocalRepsPalette provides targetPalette,
        LocalThemeMotionLevel provides motionLevel,
        LocalGymCompanionId provides companionId,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RepsTypography,
            content = content,
        )
    }
}
