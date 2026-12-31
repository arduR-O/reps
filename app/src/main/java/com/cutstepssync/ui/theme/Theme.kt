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
    WORLDS("Worlds"),
    MINIMAL("Minimal"),
    LIGHT("Light"),
}

enum class AmbientThemeStyle {
    NONE,
    SAKURA,
    TOKYO_RAIN,
    SYNTHWAVE,
    STARFIELD,
    ABYSSAL_DRIFT,
    SUNLIT_DUNES,
    AERIAL_TIDE,
    AURORA_FJORD,
    LIQUID_PRISM,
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
    IRON_CAT("iron_cat", "Bento", "Bento", "Bento · acrobat cat that hunts world particles"),
    EMBER_DRAKE("ember_drake", "Kip", "Kip", "Kip · winged dragon that hoards & forges PRs"),
    MINI_MECH("mini_mech", "Byte", "Byte", "Byte · live CRT telemetry bot with radar & EQ"),
    ZEN_KOI("zen_koi", "Sora", "Sora", "Sora · world-morphing spirit koi · Dragon Gate leaps"),
    CAPY_BRO("capy_bro", "Yuzu", "Yuzu", "Yuzu · skateboarding capybara · stacks & onsen"),
    ;

    companion object {
        fun parseKnownOrLegacy(raw: String?): GymCompanionId? {
            val norm = raw?.trim()?.lowercase() ?: return null
            if (norm == "pixel_shiba") return EMBER_DRAKE
            return entries.firstOrNull { it.id == norm }
        }

        fun fromId(raw: String?): GymCompanionId = parseKnownOrLegacy(raw) ?: NONE
    }
}

enum class CompanionCosmeticId(
    val id: String,
    val label: String,
    val requirementLabel: String,
) {
    NONE("none", "None", "Base look"),
    CHALK_CLOUD("chalk_cloud", "Chalk Puff", "50+ lifetime sets"),
    LIFTING_BELT("lifting_belt", "Power Belt", "25,000+ kg lifetime volume"),
    GOLD_HEADBAND("gold_headband", "Champ Band", "5+ lifetime PRs"),
    IRON_CROWN("iron_crown", "Iron Crown", "100 kg+ lift or 250+ sets"),
    ;

    companion object {
        fun fromId(raw: String?): CompanionCosmeticId =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

@Immutable
data class CompanionMilestoneStatus(
    val totalSets: Int,
    val totalVolumeKg: Double,
    val totalPrs: Int,
    val heaviestLiftKg: Double,
    val unlocked: Set<CompanionCosmeticId>,
) {
    fun progressLabel(cosmetic: CompanionCosmeticId): String = when (cosmetic) {
        CompanionCosmeticId.NONE -> "Always unlocked"
        CompanionCosmeticId.CHALK_CLOUD ->
            if (cosmetic in unlocked) "Unlocked · $totalSets sets" else "$totalSets / 50 sets"
        CompanionCosmeticId.LIFTING_BELT ->
            if (cosmetic in unlocked) "Unlocked · ${totalVolumeKg.toLong()} kg" else "${totalVolumeKg.toLong()} / 25,000 kg"
        CompanionCosmeticId.GOLD_HEADBAND ->
            if (cosmetic in unlocked) "Unlocked · $totalPrs PRs" else "$totalPrs / 5 PRs"
        CompanionCosmeticId.IRON_CROWN ->
            if (cosmetic in unlocked) "Unlocked" else "${heaviestLiftKg.toInt()} / 100 kg or $totalSets / 250 sets"
    }
}

/** Retroactively evaluates earned pixel companion gear from local Room workout history (zero streak loss). */
fun evaluateCompanionMilestones(
    allSets: List<com.cutstepssync.data.db.WorkoutSetWithExercise>,
): CompanionMilestoneStatus {
    var totalSets = 0
    var totalVolume = 0.0
    var totalPrs = 0
    var maxWeight = 0.0
    for (i in allSets.indices) {
        val s = allSets[i].set
        totalSets++
        val w = s.weightKg ?: 0.0
        val r = s.reps ?: 0
        if (w > 0.0 && r > 0) totalVolume += w * r
        if (w > maxWeight) maxWeight = w
        if (s.isWeightPr || s.isRepPr || s.isE1rmPr) totalPrs++
    }
    val unlocked = buildSet {
        add(CompanionCosmeticId.NONE)
        if (totalSets >= 50) add(CompanionCosmeticId.CHALK_CLOUD)
        if (totalVolume >= 25_000.0) add(CompanionCosmeticId.LIFTING_BELT)
        if (totalPrs >= 5) add(CompanionCosmeticId.GOLD_HEADBAND)
        if (maxWeight >= 100.0 || totalSets >= 250) add(CompanionCosmeticId.IRON_CROWN)
    }
    return CompanionMilestoneStatus(
        totalSets = totalSets,
        totalVolumeKg = totalVolume,
        totalPrs = totalPrs,
        heaviestLiftKg = maxWeight,
        unlocked = unlocked,
    )
}

enum class RepsPaletteId(
    val id: String,
    val label: String,
    val subtitle: String,
    val ambientStyle: AmbientThemeStyle,
    val isLight: Boolean = false,
) {
    CARBON("carbon", "Carbon", "Obsidian OLED · copper", AmbientThemeStyle.NONE),
    PITCH("pitch", "Pitch OLED", "Pure black · electric teal", AmbientThemeStyle.NONE),
    PAPER("paper", "Daylight Paper", "Swiss alabaster · sunlit", AmbientThemeStyle.SUNLIGHT, isLight = true),
    SAKURA("sakura", "Kyoto Sakura", "Cherry bough · lantern pond", AmbientThemeStyle.SAKURA),
    TOKYO_RAIN("tokyo_rain", "Tokyo Rain", "Shinjuku rain · wet neon", AmbientThemeStyle.TOKYO_RAIN),
    SYNTHWAVE("synthwave", "Synthwave", "Outrun highway · neon mesas", AmbientThemeStyle.SYNTHWAVE),
    STARFIELD("starfield", "Starfield", "Milky Way · alpine observatory", AmbientThemeStyle.STARFIELD),
    ABYSSAL_DRIFT("abyssal_drift", "Abyssal Drift", "Bioluminescent jellyfish · OLED", AmbientThemeStyle.ABYSSAL_DRIFT),
    SUNLIT_DUNES("sunlit_dunes", "Sunlit Dunes", "Golden desert · wind pennant", AmbientThemeStyle.SUNLIT_DUNES, isLight = true),
    AERIAL_TIDE("aerial_tide", "Aerial Tide", "Top-down turquoise surf", AmbientThemeStyle.AERIAL_TIDE, isLight = true),
    AURORA_FJORD("aurora_fjord", "Aurora Fjord", "Nordic curtains · mirror lake", AmbientThemeStyle.AURORA_FJORD),
    LIQUID_PRISM("liquid_prism", "Liquid Prism", "OLED ferrofluid · touch ripples", AmbientThemeStyle.LIQUID_PRISM),
    ;

    val isAnimated: Boolean get() = ambientStyle != AmbientThemeStyle.NONE && ambientStyle != AmbientThemeStyle.SUNLIGHT
    val hasAtmosphericBackdrop: Boolean get() = ambientStyle != AmbientThemeStyle.NONE

    fun matchesCategory(filter: RepsThemeCategory): Boolean = when (filter) {
        RepsThemeCategory.ALL -> true
        RepsThemeCategory.WORLDS -> isAnimated
        RepsThemeCategory.MINIMAL -> !isAnimated
        RepsThemeCategory.LIGHT -> isLight
    }

    companion object {
        val CURATED_ENTRIES: List<RepsPaletteId> = entries
        val ALL_IDS: Set<String> = entries.map { it.id }.toSet()

        /** Parses a current or removed legacy theme ID, returning null for unknown strings. */
        fun parseKnownOrLegacy(raw: String?): RepsPaletteId? {
            val normalized = raw?.trim()?.lowercase() ?: return null
            return when (normalized) {
                "monochrome", "custom" -> CARBON
                "aurora" -> AURORA_FJORD
                "ascii", "matrix", "slate" -> TOKYO_RAIN
                "topo" -> STARFIELD
                "ember" -> SUNLIT_DUNES
                else -> entries.firstOrNull { it.id == normalized }
            }
        }

        /** Safely migrates removed legacy theme IDs onto their closest curated successor. */
        fun fromId(raw: String?): RepsPaletteId = parseKnownOrLegacy(raw) ?: CARBON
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

    // Rosé Pine-harmonized plum dusk: Kyoto cherry bough + lantern pond + champagne gold PR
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
        ambientSecondary = Color(0xFFFFBA6B),
    )

    // Outrun dusk highway: sunset magenta-coral + synth-cyan rails + solar gold PR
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
        ambientSecondary = Color(0xFF4EE1F5),
    )

    // Tokyo Night wet crosswalk: Shinjuku midnight + electric cyan/blue + warm lantern amber PR
    val TOKYO_RAIN = RepsPalette(
        id = RepsPaletteId.TOKYO_RAIN,
        canvas = Color(0xFF080C18),
        surface = Color(0xFF11182A),
        surfaceRaised = Color(0xFF1A233C),
        inputSurface = Color(0xFF1C2641),
        navBarSurface = Color(0xFF0B1020),
        border = Color(0xFF243052),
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
        ambientPrimary = Color(0xFF4CC9F0),
        ambientSecondary = Color(0xFFFF5D8F),
    )

    // Alpine Observatory cosmos: sweeping Milky Way + periwinkle accent + star gold PR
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
        ambientSecondary = Color(0xFF7CCBFF),
    )

    // Zero-horizon bioluminescent deep ocean: pitch OLED trench + luminous jellyfish cyan + violet glow
    val ABYSSAL_DRIFT = RepsPalette(
        id = RepsPaletteId.ABYSSAL_DRIFT,
        canvas = Color(0xFF00050A),
        surface = Color(0xFF08141E),
        surfaceRaised = Color(0xFF0E2130),
        inputSurface = Color(0xFF102434),
        navBarSurface = Color(0xFF040B12),
        border = Color(0xFF153145),
        borderStrong = Color(0xFF234D6B),
        textPrimary = Color(0xFFECFEFF),
        textSecondary = Color(0xFF93C5D8),
        textMuted = Color(0xFF6394A8),
        accent = Color(0xFF38E8D6),
        onAccent = Color(0xFF021A18),
        accentSubtle = Color(0xFF0A2A2D),
        prAccent = Color(0xFFF6CB72),
        prAccentSubtle = Color(0xFF292112),
        chartBlue = Color(0xFF60A5FA),
        chartBlueSubtle = Color(0xFF0F2138),
        gain = Color(0xFF6EE7B7),
        gainSubtle = Color(0xFF0B2720),
        alert = Color(0xFFFB7185),
        alertSubtle = Color(0xFF2C131B),
        ambientPrimary = Color(0xFF38E8D6),
        ambientSecondary = Color(0xFF8B8FFF),
    )

    // Sunlit Dunes (Journey x Alto's Odyssey): warm daylight apricot + espresso ink + Journey scarlet
    val SUNLIT_DUNES = RepsPalette(
        id = RepsPaletteId.SUNLIT_DUNES,
        canvas = Color(0xFFF7ECE0),
        surface = Color(0xFFFFFBF6),
        surfaceRaised = Color(0xFFF0DFCD),
        inputSurface = Color(0xFFFAF3EB),
        navBarSurface = Color(0xFFFDF7F0),
        border = Color(0xFFE3CBB3),
        borderStrong = Color(0xFFC8A98A),
        textPrimary = Color(0xFF211612),
        textSecondary = Color(0xFF56423A),
        textMuted = Color(0xFF624D43),
        accent = Color(0xFFB83B28),
        onAccent = Color(0xFFFFFFFF),
        accentSubtle = Color(0xFFFCE5DD),
        prAccent = Color(0xFF8C4A0B),
        prAccentSubtle = Color(0xFFFEF0C7),
        chartBlue = Color(0xFF2563EB),
        chartBlueSubtle = Color(0xFFDBEAFE),
        gain = Color(0xFF246A4F),
        gainSubtle = Color(0xFFDEF0E7),
        alert = Color(0xFFCC2229),
        alertSubtle = Color(0xFFFEE2E2),
        ambientPrimary = Color(0xFFD97736),
        ambientSecondary = Color(0xFFC43B2B),
        isLight = true,
    )

    // Aerial Tide (90-degree top-down coastal drone): sunlit Aegean sea-glass + turquoise + champagne sand
    val AERIAL_TIDE = RepsPalette(
        id = RepsPaletteId.AERIAL_TIDE,
        canvas = Color(0xFFEBF6F7),
        surface = Color(0xFFFAFEFF),
        surfaceRaised = Color(0xFFDCEEEF),
        inputSurface = Color(0xFFF1F9FA),
        navBarSurface = Color(0xFFF5FBFC),
        border = Color(0xFFC2DFE3),
        borderStrong = Color(0xFF9BC4CA),
        textPrimary = Color(0xFF0B222A),
        textSecondary = Color(0xFF2E5460),
        textMuted = Color(0xFF3E636E),
        accent = Color(0xFF0B7285),
        onAccent = Color(0xFFFFFFFF),
        accentSubtle = Color(0xFFD6F2F5),
        prAccent = Color(0xFF9A4D06),
        prAccentSubtle = Color(0xFFFEF3C7),
        chartBlue = Color(0xFF1D4ED8),
        chartBlueSubtle = Color(0xFFDBEAFE),
        gain = Color(0xFF147A57),
        gainSubtle = Color(0xFFD9F3E9),
        alert = Color(0xFFDC2626),
        alertSubtle = Color(0xFFFEE2E2),
        ambientPrimary = Color(0xFF149EB0),
        ambientSecondary = Color(0xFFE4B97A),
        isLight = true,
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

    val AURORA_FJORD = RepsPalette(
        id = RepsPaletteId.AURORA_FJORD,
        canvas = Color(0xFF030811),
        surface = Color(0xFF0A1422),
        surfaceRaised = Color(0xFF122135),
        inputSurface = Color(0xFF14253B),
        navBarSurface = Color(0xFF050C17),
        border = Color(0xFF1E334E),
        borderStrong = Color(0xFF2E4D73),
        textPrimary = Color(0xFFF0F8FF),
        textSecondary = Color(0xFFA7C1D9),
        textMuted = Color(0xFF6F8BA6),
        accent = Color(0xFF4FF2B8),
        onAccent = Color(0xFF041410),
        accentSubtle = Color(0xFF112C2A),
        prAccent = Color(0xFFF7CA64),
        prAccentSubtle = Color(0xFF2B2412),
        chartBlue = Color(0xFF81A8FF),
        chartBlueSubtle = Color(0xFF15223D),
        gain = Color(0xFF6AE8E0),
        gainSubtle = Color(0xFF102A30),
        alert = Color(0xFFF46D7A),
        alertSubtle = Color(0xFF33151D),
        ambientPrimary = Color(0xFF3CE8AE),
        ambientSecondary = Color(0xFF9C7DFF),
    )

    val LIQUID_PRISM = RepsPalette(
        id = RepsPaletteId.LIQUID_PRISM,
        canvas = Color(0xFF020206),
        surface = Color(0xFF0C0D16),
        surfaceRaised = Color(0xFF161826),
        inputSurface = Color(0xFF191B2C),
        navBarSurface = Color(0xFF05060B),
        border = Color(0xFF262A40),
        borderStrong = Color(0xFF3B4161),
        textPrimary = Color(0xFFF6F7FC),
        textSecondary = Color(0xFFB5B9D4),
        textMuted = Color(0xFF7D82A3),
        accent = Color(0xFF7CE8FF),
        onAccent = Color(0xFF05131A),
        accentSubtle = Color(0xFF142736),
        prAccent = Color(0xFFF8B862),
        prAccentSubtle = Color(0xFF2D2111),
        chartBlue = Color(0xFFA78BFA),
        chartBlueSubtle = Color(0xFF201A3B),
        gain = Color(0xFF4BE0A8),
        gainSubtle = Color(0xFF0E2922),
        alert = Color(0xFFFB6D84),
        alertSubtle = Color(0xFF34141D),
        ambientPrimary = Color(0xFF6CE0FF),
        ambientSecondary = Color(0xFFE07BFF),
    )

    fun forId(id: RepsPaletteId): RepsPalette = when (id) {
        RepsPaletteId.CARBON -> CARBON
        RepsPaletteId.PITCH -> PITCH
        RepsPaletteId.PAPER -> PAPER
        RepsPaletteId.SAKURA -> SAKURA
        RepsPaletteId.TOKYO_RAIN -> TOKYO_RAIN
        RepsPaletteId.SYNTHWAVE -> SYNTHWAVE
        RepsPaletteId.STARFIELD -> STARFIELD
        RepsPaletteId.ABYSSAL_DRIFT -> ABYSSAL_DRIFT
        RepsPaletteId.SUNLIT_DUNES -> SUNLIT_DUNES
        RepsPaletteId.AERIAL_TIDE -> AERIAL_TIDE
        RepsPaletteId.AURORA_FJORD -> AURORA_FJORD
        RepsPaletteId.LIQUID_PRISM -> LIQUID_PRISM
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

    /** Softly scrimmed canvas for utility screens (Settings, Theme Studio) so stacked cards never collide with focal world art. */
    val UtilityScreenBackground: Color
        @Composable @ReadOnlyComposable
        get() {
            val palette = LocalRepsPalette.current
            return if (LocalAmbientBackdropActive.current && palette.id.hasAtmosphericBackdrop) {
                palette.canvas.copy(alpha = if (palette.isLight) 0.88f else 0.86f)
            } else {
                palette.canvas
            }
        }

    /** Lightly frosted surface on atmospheric themes so ambient art breathes softly behind crisp readable cards. */
    val CardSurface: Color
        @Composable @ReadOnlyComposable
        get() {
            val palette = LocalRepsPalette.current
            return if (LocalAmbientBackdropActive.current && palette.id.hasAtmosphericBackdrop) {
                palette.surface.copy(alpha = if (palette.isLight) 0.93f else 0.90f)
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
    gyroParallaxEnabled: Boolean = false,
    companionCosmeticId: CompanionCosmeticId = CompanionCosmeticId.NONE,
    worldEventState: AmbientWorldEventState = remember { AmbientWorldEventState() },
    companionDirectorState: CompanionDirectorState = remember { CompanionDirectorState() },
    content: @Composable () -> Unit,
) {
    val targetPalette = remember(paletteId) {
        RepsPalettes.forId(paletteId)
    }
    val colorScheme = remember(targetPalette) { buildColorScheme(targetPalette) }
    CompositionLocalProvider(
        LocalRepsPalette provides targetPalette,
        LocalThemeMotionLevel provides motionLevel,
        LocalGymCompanionId provides companionId,
        LocalReduceMotion provides reduceMotion,
        LocalGyroParallaxEnabled provides gyroParallaxEnabled,
        LocalCompanionCosmetic provides companionCosmeticId,
        LocalWorldEventState provides worldEventState,
        LocalCompanionDirector provides companionDirectorState,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RepsTypography,
            content = content,
        )
    }
}
