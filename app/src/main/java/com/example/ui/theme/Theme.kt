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
    primary = BrightAzure,
    onPrimary = Color(0xFF002A66),
    primaryContainer = Color(0xFF103A7A),
    onPrimaryContainer = Color(0xFFDCE9FF),
    secondary = SkyCyan,
    onSecondary = Color(0xFF002F47),
    secondaryContainer = Color(0xFF0D3A54),
    onSecondaryContainer = Color(0xFFCEECFF),
    tertiary = AccentEmerald,
    onTertiary = Color(0xFF003826),
    tertiaryContainer = Color(0xFF0B4634),
    onTertiaryContainer = Color(0xFFBEF5DF),
    background = MidnightNavy,
    onBackground = Color(0xFFEAF0FA),
    surface = DeepSlateSurface,
    onSurface = Color(0xFFEAF0FA),
    surfaceVariant = ElevatedSlateCard,
    onSurfaceVariant = Color(0xFFA7B8D6),
    surfaceContainerLow = Color(0xFF10192B),
    surfaceContainer = ElevatedSlateCard,
    surfaceContainerHigh = Color(0xFF213152),
    outline = DarkOutline,
    outlineVariant = Color(0xFF1E2D4A),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF4F0010),
    errorContainer = Color(0xFF5B1220),
    onErrorContainer = Color(0xFFFFD9DF)
)

private val LightColorScheme = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = CrispWhite,
    primaryContainer = SoftBlueTint,
    onPrimaryContainer = DeepRoyalBlue,
    secondary = SkyCyan,
    onSecondary = CrispWhite,
    secondaryContainer = Color(0xFFDDF3FF),
    onSecondaryContainer = Color(0xFF054B70),
    tertiary = AccentEmerald,
    onTertiary = CrispWhite,
    tertiaryContainer = Color(0xFFD9F9EC),
    onTertiaryContainer = Color(0xFF065F46),
    background = IceBlueSurface,
    onBackground = Color(0xFF0F1B33),
    surface = CrispWhite,
    onSurface = Color(0xFF0F1B33),
    surfaceVariant = Color(0xFFEBF2FC),
    onSurfaceVariant = Color(0xFF4D6080),
    surfaceContainerLow = Color(0xFFF8FAFF),
    surfaceContainer = CrispWhite,
    surfaceContainerHigh = Color(0xFFEAF1FD),
    outline = LightOutline,
    outlineVariant = Color(0xFFE1EBFA),
    error = AccentCoral,
    onError = CrispWhite,
    errorContainer = Color(0xFFFFE4E8),
    onErrorContainer = Color(0xFF9F1239)
)

val CleanerShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun SmartAiCleanerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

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
        shapes = CleanerShapes,
        content = content
    )
}
