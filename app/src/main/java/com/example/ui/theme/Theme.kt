package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = SignalCyan,
    onPrimary = OnSignalCyan,
    primaryContainer = SignalCyanContainer,
    onPrimaryContainer = OnSignalCyanContainer,
    secondary = ElectricCobalt,
    onSecondary = OnElectricCobalt,
    secondaryContainer = ElectricCobaltContainer,
    onSecondaryContainer = OnElectricCobaltContainer,
    tertiary = AmberAlert,
    onTertiary = OnAmberAlert,
    tertiaryContainer = AmberAlertContainer,
    onTertiaryContainer = OnAmberAlertContainer,
    background = MidnightSlateBg,
    onBackground = Color(0xFFE8EEF8),
    surface = MidnightSlateSurface,
    onSurface = Color(0xFFE8EEF8),
    surfaceVariant = MidnightSlateSurfaceVariant,
    onSurfaceVariant = Color(0xFFA8B8D0),
    surfaceContainerLow = MidnightSlateSurface,
    surfaceContainer = MidnightSlateSurfaceVariant,
    surfaceContainerHigh = MidnightSlateSurfaceHigh,
    outline = MidnightOutline,
    outlineVariant = MidnightOutlineVariant
)

private val LightColorScheme = lightColorScheme(
    primary = MarineCobalt,
    onPrimary = OnMarineCobalt,
    primaryContainer = MarineCobaltContainer,
    onPrimaryContainer = OnMarineCobaltContainer,
    secondary = DeepTeal,
    onSecondary = OnDeepTeal,
    secondaryContainer = DeepTealContainer,
    onSecondaryContainer = OnDeepTealContainer,
    tertiary = WarmAmber,
    onTertiary = OnWarmAmber,
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = OnWarmAmberContainer,
    background = ArcticBg,
    onBackground = Color(0xFF0E1726),
    surface = ArcticSurface,
    onSurface = Color(0xFF0E1726),
    surfaceVariant = ArcticSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLow = ArcticSurface,
    surfaceContainer = ArcticSurfaceVariant,
    surfaceContainerHigh = ArcticSurfaceHigh,
    outline = ArcticOutline,
    outlineVariant = ArcticOutlineVariant
)

val MoveOnShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MoveOnGpsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = MoveOnShapes,
        content = content
    )
}
