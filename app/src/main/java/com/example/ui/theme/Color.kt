package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Pitch Dark (Default): Deep navy/slate + emerald
val PitchBg = Color(0xFF070B12)
val PitchSurface = Color(0xFF0D1422)
val PitchSurfaceHigh = Color(0xFF141E30)
val PitchSurfaceHighest = Color(0xFF1C2940)
val PitchBorder = Color(0xFF213049)
val PitchText = Color(0xFFF1F5F9)
val PitchTextMuted = Color(0xFF94A3B8)
val PitchEmerald = Color(0xFF10B981)
val PitchEmeraldDim = Color(0xFF064E3B)

// Stadium Light: Clean light slate + high-contrast dark text + emerald/teal
val StadiumBg = Color(0xFFF8FAFC)
val StadiumSurface = Color(0xFFFFFFFF)
val StadiumSurfaceHigh = Color(0xFFF1F5F9)
val StadiumSurfaceHighest = Color(0xFFE2E8F0)
val StadiumBorder = Color(0xFFCBD5E1)
val StadiumText = Color(0xFF0F172A)
val StadiumTextMuted = Color(0xFF475569)
val StadiumEmerald = Color(0xFF059669)
val StadiumTeal = Color(0xFF0D9488)
val StadiumEmeraldSoft = Color(0xFFD1FAE5)

// Emerald Night: Rich stadium-turf dark tint + gold/amber odds highlights
val TurfBg = Color(0xFF05130E)
val TurfSurface = Color(0xFF0A1F17)
val TurfSurfaceHigh = Color(0xFF102C21)
val TurfSurfaceHighest = Color(0xFF173B2D)
val TurfBorder = Color(0xFF1F4E3C)
val TurfText = Color(0xFFECFDF5)
val TurfTextMuted = Color(0xFF8FB8A6)
val TurfAmber = Color(0xFFF59E0B)
val TurfAmberDim = Color(0xFF451A03)
val TurfMint = Color(0xFF34D399)

// Shared semantic accents
val WinGreen = Color(0xFF10B981)
val WinGreenBgDark = Color(0xFF063A2B)
val WinGreenBgLight = Color(0xFFD1FAE5)
val HalfAmber = Color(0xFFF59E0B)
val HalfAmberBgDark = Color(0xFF3D2404)
val HalfAmberBgLight = Color(0xFFFEF3C7)
val LossRed = Color(0xFFEF4444)
val LossRedBgDark = Color(0xFF450E12)
val LossRedBgLight = Color(0xFFFEE2E2)
val InfoBlue = Color(0xFF38BDF8)
val InfoBlueBgDark = Color(0xFF0C2D42)
val InfoBlueBgLight = Color(0xFFE0F2FE)
val PushSlateDark = Color(0xFF334155)
val PushSlateLight = Color(0xFFE2E8F0)

@Immutable
data class WinnexSemanticColors(
    val isDark: Boolean,
    val oddsHighlight: Color,
    val oddsHighlightContainer: Color,
    val onOddsHighlight: Color,
    val win: Color,
    val winContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val loss: Color,
    val lossContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val neutralContainer: Color,
    val cardBorder: Color,
    val pitchGradientStart: Color,
    val pitchGradientEnd: Color,
    val scrim: Color,
)
