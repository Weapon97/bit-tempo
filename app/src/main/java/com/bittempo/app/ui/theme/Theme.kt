package com.bittempo.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.bittempo.app.domain.model.ThemeMode

object BrandColors {
    val Orange = Color(0xFFF56526)
    val OrangeSoft = Color(0xFFFFE6D8)
    val CreamBg = Color(0xFFFFF8EB)
    val PureWhite = Color(0xFFFFFFFF)
    val Charcoal = Color(0xFF252525)
    val WarmGray = Color(0xFF8C8883)
    val WarmBorder = Color(0xFFF0E6D6)
    val WarmSurfaceTint = Color(0xFFF7EFE0)
}

// Harmonized phase accent colors (Prepare amber, Work brand orange, Rest calm blue, Finish emerald)
object PhaseColors {
    val PrepareBg = Color(0xFFF59E0B)
    val PrepareFg = Color(0xFF252525)
    val WorkBg = Color(0xFFF56526)
    val WorkFg = Color(0xFFFFFFFF)
    val RestBg = Color(0xFF2563EB)
    val RestFg = Color(0xFFFFFFFF)
    val CooldownBg = Color(0xFF0D9488)
    val CooldownFg = Color(0xFFFFFFFF)
    val PausedBg = Color(0xFF8C8883)
    val PausedFg = Color(0xFFFFFFFF)
    val FinishedBg = Color(0xFF16A34A)
    val FinishedFg = Color(0xFFFFFFFF)
}

// Dual-mode identity colors: LIFE uses calm cool slate-blue; WORKOUT uses energetic warm orange & electric blue.
object ModeColors {
    val LifeAccentLight = Color(0xFF3B6B8C)
    val LifeAccentDark = Color(0xFF7FB3D5)
    val LifeBadgeBgLight = Color(0xFFE7F0F7)
    val LifeBadgeBgDark = Color(0xFF1E2E3B)
    val LifeBadgeFgLight = Color(0xFF254A63)
    val LifeBadgeFgDark = Color(0xFFC5DFF2)

    val WorkoutAccentLight = BrandColors.Orange
    val WorkoutAccentDark = Color(0xFFFF7A42)
    val WorkoutBadgeBgLight = Color(0xFFFFE6D8)
    val WorkoutBadgeBgDark = Color(0xFF472110)
    val WorkoutBadgeFgLight = Color(0xFFC2410C)
    val WorkoutBadgeFgDark = Color(0xFFFFD8C4)
    val TempoElectricBlue = Color(0xFF2563EB)
}

private val LightColorScheme = lightColorScheme(
    primary = BrandColors.Orange,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = BrandColors.OrangeSoft,
    onPrimaryContainer = Color(0xFF8C2D05),
    secondary = Color(0xFFE05214),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFEFE3),
    onSecondaryContainer = Color(0xFF7A2806),
    tertiary = Color(0xFFD97706),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = BrandColors.CreamBg,
    onBackground = BrandColors.Charcoal,
    surface = BrandColors.PureWhite,
    onSurface = BrandColors.Charcoal,
    surfaceVariant = BrandColors.WarmSurfaceTint,
    onSurfaceVariant = BrandColors.WarmGray,
    surfaceContainerLowest = BrandColors.PureWhite,
    surfaceContainerLow = BrandColors.PureWhite,
    surfaceContainer = BrandColors.PureWhite,
    surfaceContainerHigh = Color(0xFFFFFBF2),
    surfaceContainerHighest = BrandColors.WarmSurfaceTint,
    outline = Color(0xFFE4D8C5),
    outlineVariant = BrandColors.WarmBorder,
    error = Color(0xFFD93829),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEECEB),
    onErrorContainer = Color(0xFF8C1D18),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF7A42),
    onPrimary = Color(0xFF2E1103),
    primaryContainer = Color(0xFF5A220A),
    onPrimaryContainer = Color(0xFFFFE6D8),
    secondary = Color(0xFFFF9A6B),
    onSecondary = Color(0xFF2E1103),
    secondaryContainer = Color(0xFF472110),
    onSecondaryContainer = Color(0xFFFFE6D8),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF6B350C),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF181512),
    onBackground = Color(0xFFF7F2EA),
    surface = Color(0xFF231F1B),
    onSurface = Color(0xFFF7F2EA),
    surfaceVariant = Color(0xFF2E2924),
    onSurfaceVariant = Color(0xFFA9A29B),
    surfaceContainerLowest = Color(0xFF1D1A17),
    surfaceContainerLow = Color(0xFF231F1B),
    surfaceContainer = Color(0xFF26211D),
    surfaceContainerHigh = Color(0xFF2E2924),
    surfaceContainerHighest = Color(0xFF38322C),
    outline = Color(0xFF4B433C),
    outlineVariant = Color(0xFF36302B),
    error = Color(0xFFF87171),
    onError = Color(0xFF5C1111),
    errorContainer = Color(0xFF5C1A1A),
    onErrorContainer = Color(0xFFFEE2E2),
)

private val BitTempoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

private val BitTempoTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 54.sp,
        lineHeight = 60.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        letterSpacing = (-0.5).sp,
    ),
    headlineLarge = TextStyle(
        fontSize = 36.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun BitTempoTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    forceDarkStatusBarIcons: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                val lightIconsBackground = forceDarkStatusBarIcons ?: !darkTheme
                controller.isAppearanceLightStatusBars = lightIconsBackground
                controller.isAppearanceLightNavigationBars = lightIconsBackground
            }
        }
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        shapes = BitTempoShapes,
        typography = BitTempoTypography,
        content = content,
    )
}
