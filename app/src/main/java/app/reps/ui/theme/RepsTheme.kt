package app.reps.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.reps.data.AppThemeMode
import app.reps.domain.model.MuscleGroup

private val RepsDarkColors = darkColorScheme(
    primary = Color(0xFFF5A623),
    onPrimary = Color(0xFF1A1100),
    primaryContainer = Color(0xFF3A2806),
    onPrimaryContainer = Color(0xFFFFDEA8),
    secondary = Color(0xFF58A6FF),
    onSecondary = Color(0xFF001C3B),
    secondaryContainer = Color(0xFF132946),
    onSecondaryContainer = Color(0xFFD3E5FF),
    tertiary = Color(0xFF2FD897),
    onTertiary = Color(0xFF002113),
    tertiaryContainer = Color(0xFF0B3625),
    onTertiaryContainer = Color(0xFFB7F7DA),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF330009),
    errorContainer = Color(0xFF47121C),
    onErrorContainer = Color(0xFFFFD9DE),
    background = Color(0xFF0A0D12),
    onBackground = Color(0xFFF2F5FA),
    surface = Color(0xFF12161F),
    onSurface = Color(0xFFF2F5FA),
    surfaceVariant = Color(0xFF1B212E),
    onSurfaceVariant = Color(0xFF9EA8BC),
    surfaceContainerLowest = Color(0xFF080A0E),
    surfaceContainerLow = Color(0xFF10141C),
    surfaceContainer = Color(0xFF141923),
    surfaceContainerHigh = Color(0xFF1A202D),
    surfaceContainerHighest = Color(0xFF222A3A),
    outline = Color(0xFF3B465E),
    outlineVariant = Color(0xFF242C3D),
)

private val RepsLightColors = lightColorScheme(
    primary = Color(0xFFB36B00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE2B5),
    onPrimaryContainer = Color(0xFF2E1800),
    secondary = Color(0xFF0B5ED7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8E6FF),
    onSecondaryContainer = Color(0xFF001A43),
    tertiary = Color(0xFF0A7B50),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC2F5DC),
    onTertiaryContainer = Color(0xFF002112),
    error = Color(0xFFC4233B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF40000A),
    background = Color(0xFFF5F7FB),
    onBackground = Color(0xFF111622),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111622),
    surfaceVariant = Color(0xFFE5EAF3),
    onSurfaceVariant = Color(0xFF455064),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F4F9),
    surfaceContainer = Color(0xFFECEFF6),
    surfaceContainerHigh = Color(0xFFE4E9F2),
    surfaceContainerHighest = Color(0xFFDCE2EE),
    outline = Color(0xFF6F7B91),
    outlineVariant = Color(0xFFCBD3E2),
)

/** Configure Material 3 typography with tabular numerals (`tnum`) everywhere. */
val RepsTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum",
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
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
        lineHeight = 22.sp,
        fontFeatureSettings = "tnum",
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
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
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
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

val LocalIsDarkTheme = staticCompositionLocalOf { true }

/** Return a high-contrast accent color for [group] in dark or light mode. */
@Composable
fun muscleGroupColor(group: MuscleGroup): Color {
    val dark = LocalIsDarkTheme.current
    return if (dark) {
        when (group) {
            MuscleGroup.CHEST -> Color(0xFFF472B6)
            MuscleGroup.BACK -> Color(0xFF38BDF8)
            MuscleGroup.LEGS -> Color(0xFF4ADE80)
            MuscleGroup.SHOULDERS -> Color(0xFFFBBF24)
            MuscleGroup.BICEPS -> Color(0xFFC084FC)
            MuscleGroup.TRICEPS -> Color(0xFF2DD4BF)
            MuscleGroup.CORE -> Color(0xFFFB923C)
            MuscleGroup.FOREARMS -> Color(0xFFA3E635)
            MuscleGroup.CARDIO -> Color(0xFF94A3B8)
            MuscleGroup.FULL_BODY -> Color(0xFF60A5FA)
        }
    } else {
        when (group) {
            MuscleGroup.CHEST -> Color(0xFFBE185D)
            MuscleGroup.BACK -> Color(0xFF0369A1)
            MuscleGroup.LEGS -> Color(0xFF15803D)
            MuscleGroup.SHOULDERS -> Color(0xFFB45309)
            MuscleGroup.BICEPS -> Color(0xFF7E22CE)
            MuscleGroup.TRICEPS -> Color(0xFF0F766E)
            MuscleGroup.CORE -> Color(0xFFC2410C)
            MuscleGroup.FOREARMS -> Color(0xFF4D7C0F)
            MuscleGroup.CARDIO -> Color(0xFF475569)
            MuscleGroup.FULL_BODY -> Color(0xFF1D4ED8)
        }
    }
}

/** Apply the Material 3 color scheme, system bar contrast, and tabular type. */
@Composable
fun RepsTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val scheme = if (darkTheme) RepsDarkColors else RepsLightColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = scheme,
            typography = RepsTypography,
            content = content,
        )
    }
}
