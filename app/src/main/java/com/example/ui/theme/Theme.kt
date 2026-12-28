package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.WinnexThemeMode

private val PitchDarkScheme = darkColorScheme(
    primary = PitchEmerald,
    onPrimary = PitchBg,
    primaryContainer = PitchEmeraldDim,
    onPrimaryContainer = PitchText,
    secondary = InfoBlue,
    onSecondary = PitchBg,
    secondaryContainer = InfoBlueBgDark,
    onSecondaryContainer = PitchText,
    tertiary = HalfAmber,
    onTertiary = PitchBg,
    background = PitchBg,
    onBackground = PitchText,
    surface = PitchSurface,
    onSurface = PitchText,
    surfaceVariant = PitchSurfaceHigh,
    onSurfaceVariant = PitchTextMuted,
    surfaceContainerLowest = PitchBg,
    surfaceContainerLow = PitchSurface,
    surfaceContainer = PitchSurfaceHigh,
    surfaceContainerHigh = PitchSurfaceHighest,
    surfaceContainerHighest = Color(0xFF243451),
    outline = PitchBorder,
    outlineVariant = Color(0xFF1A263B),
    error = LossRed,
    onError = Color.White,
    errorContainer = LossRedBgDark,
    onErrorContainer = Color(0xFFFCA5A5),
)

private val StadiumLightScheme = lightColorScheme(
    primary = StadiumEmerald,
    onPrimary = Color.White,
    primaryContainer = StadiumEmeraldSoft,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = StadiumTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    background = StadiumBg,
    onBackground = StadiumText,
    surface = StadiumSurface,
    onSurface = StadiumText,
    surfaceVariant = StadiumSurfaceHigh,
    onSurfaceVariant = StadiumTextMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = StadiumSurface,
    surfaceContainer = StadiumSurfaceHigh,
    surfaceContainerHigh = StadiumSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD4DEE9),
    outline = StadiumBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = LossRedBgLight,
    onErrorContainer = Color(0xFF991B1B),
)

private val EmeraldNightScheme = darkColorScheme(
    primary = TurfAmber,
    onPrimary = TurfBg,
    primaryContainer = TurfAmberDim,
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = TurfMint,
    onSecondary = TurfBg,
    secondaryContainer = Color(0xFF0D3A2A),
    onSecondaryContainer = TurfText,
    tertiary = TurfMint,
    onTertiary = TurfBg,
    background = TurfBg,
    onBackground = TurfText,
    surface = TurfSurface,
    onSurface = TurfText,
    surfaceVariant = TurfSurfaceHigh,
    onSurfaceVariant = TurfTextMuted,
    surfaceContainerLowest = TurfBg,
    surfaceContainerLow = TurfSurface,
    surfaceContainer = TurfSurfaceHigh,
    surfaceContainerHigh = TurfSurfaceHighest,
    surfaceContainerHighest = Color(0xFF1F4C3A),
    outline = TurfBorder,
    outlineVariant = Color(0xFF143528),
    error = LossRed,
    onError = Color.White,
    errorContainer = LossRedBgDark,
    onErrorContainer = Color(0xFFFCA5A5),
)

private val PitchDarkSemantic = WinnexSemanticColors(
    isDark = true,
    oddsHighlight = PitchEmerald,
    oddsHighlightContainer = PitchEmeraldDim,
    onOddsHighlight = PitchBg,
    win = WinGreen,
    winContainer = WinGreenBgDark,
    warning = HalfAmber,
    warningContainer = HalfAmberBgDark,
    loss = LossRed,
    lossContainer = LossRedBgDark,
    info = InfoBlue,
    infoContainer = InfoBlueBgDark,
    neutralContainer = PushSlateDark,
    cardBorder = PitchBorder,
    pitchGradientStart = Color(0xFF0B1628),
    pitchGradientEnd = PitchBg,
    scrim = Color(0xD9070B12),
)

private val StadiumLightSemantic = WinnexSemanticColors(
    isDark = false,
    oddsHighlight = StadiumEmerald,
    oddsHighlightContainer = StadiumEmeraldSoft,
    onOddsHighlight = Color.White,
    win = StadiumEmerald,
    winContainer = WinGreenBgLight,
    warning = Color(0xFFB45309),
    warningContainer = HalfAmberBgLight,
    loss = Color(0xFFDC2626),
    lossContainer = LossRedBgLight,
    info = Color(0xFF0284C7),
    infoContainer = InfoBlueBgLight,
    neutralContainer = PushSlateLight,
    cardBorder = StadiumBorder,
    pitchGradientStart = Color(0xFFECFDF5),
    pitchGradientEnd = StadiumBg,
    scrim = Color(0xD90F172A),
)

private val EmeraldNightSemantic = WinnexSemanticColors(
    isDark = true,
    oddsHighlight = TurfAmber,
    oddsHighlightContainer = TurfAmberDim,
    onOddsHighlight = TurfBg,
    win = TurfMint,
    winContainer = Color(0xFF0D3A2A),
    warning = TurfAmber,
    warningContainer = TurfAmberDim,
    loss = LossRed,
    lossContainer = LossRedBgDark,
    info = Color(0xFF5EEAD4),
    infoContainer = Color(0xFF103736),
    neutralContainer = Color(0xFF1B3A2E),
    cardBorder = TurfBorder,
    pitchGradientStart = Color(0xFF0E2C20),
    pitchGradientEnd = TurfBg,
    scrim = Color(0xD905130E),
)

val LocalWinnexColors = staticCompositionLocalOf { PitchDarkSemantic }

val WinnexShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun WinnexTheme(
    themeMode: WinnexThemeMode = WinnexThemeMode.PITCH_DARK,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (themeMode) {
        WinnexThemeMode.PITCH_DARK -> PitchDarkScheme
        WinnexThemeMode.STADIUM_LIGHT -> StadiumLightScheme
        WinnexThemeMode.EMERALD_NIGHT -> EmeraldNightScheme
    }
    val semantic = when (themeMode) {
        WinnexThemeMode.PITCH_DARK -> PitchDarkSemantic
        WinnexThemeMode.STADIUM_LIGHT -> StadiumLightSemantic
        WinnexThemeMode.EMERALD_NIGHT -> EmeraldNightSemantic
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !semantic.isDark
                    isAppearanceLightNavigationBars = !semantic.isDark
                }
            }
        }
    }

    CompositionLocalProvider(LocalWinnexColors provides semantic) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WinnexTypography,
            shapes = WinnexShapes,
            content = content,
        )
    }
}

object WinnexThemeTokens {
    val colors: WinnexSemanticColors
        @Composable get() = LocalWinnexColors.current
}
