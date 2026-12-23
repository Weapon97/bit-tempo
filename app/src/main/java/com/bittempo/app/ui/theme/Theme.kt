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
    val Blue = Color(0xFF4169DC)
    val Orange = Color(0xFFE17937)
}

object PhaseColors {
    val CooldownBg = Color(0xFF138579)
}

object ModeColors {
    val TempoElectricBlue = BrandColors.Blue
}

private val LightColorScheme = lightColorScheme(
    primary = BrandColors.Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEBF0FF),
    onPrimaryContainer = Color(0xFF284BAF),
    secondary = Color(0xFF506591),
    secondaryContainer = Color(0xFFEDF1FA),
    onSecondaryContainer = Color(0xFF344C78),
    tertiary = Color(0xFF147668),
    tertiaryContainer = Color(0xFFE4F7F2),
    onTertiaryContainer = Color(0xFF175B53),
    background = Color.White,
    onBackground = Color(0xFF212633),
    surface = Color.White,
    onSurface = Color(0xFF212633),
    surfaceVariant = Color(0xFFF4F6FA),
    onSurfaceVariant = Color(0xFF687183),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFBFD),
    surfaceContainer = Color(0xFFF5F7FB),
    surfaceContainerHigh = Color(0xFFF0F3F9),
    surfaceContainerHighest = Color(0xFFEAEEF5),
    outline = Color(0xFFAFB7C6),
    outlineVariant = Color(0xFFE8EBF1),
    error = Color(0xFFC63D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFEFF0),
    onErrorContainer = Color(0xFF952D38),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF9BB7FF),
    onPrimary = Color(0xFF102C69),
    primaryContainer = Color(0xFF22375E),
    onPrimaryContainer = Color(0xFFD8E4FF),
    secondary = Color(0xFFB4C5E8),
    secondaryContainer = Color(0xFF2A374F),
    onSecondaryContainer = Color(0xFFD6E2FE),
    tertiary = Color(0xFF74D5C1),
    tertiaryContainer = Color(0xFF173F3B),
    onTertiaryContainer = Color(0xFFAEF5E2),
    background = Color(0xFF15171C),
    onBackground = Color(0xFFE9EBF2),
    surface = Color(0xFF15171C),
    onSurface = Color(0xFFE9EBF2),
    surfaceVariant = Color(0xFF232731),
    onSurfaceVariant = Color(0xFFAAB2C3),
    surfaceContainerLowest = Color(0xFF101216),
    surfaceContainerLow = Color(0xFF1B1E25),
    surfaceContainer = Color(0xFF21252F),
    surfaceContainerHigh = Color(0xFF292E39),
    surfaceContainerHighest = Color(0xFF343945),
    outline = Color(0xFF646E82),
    outlineVariant = Color(0xFF303641),
    error = Color(0xFFFFA0A4),
    onError = Color(0xFF530C16),
    errorContainer = Color(0xFF501E28),
    onErrorContainer = Color(0xFFFFD9DC),
)

private val BitTempoShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp),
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
        fontSize = 19.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Medium,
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
