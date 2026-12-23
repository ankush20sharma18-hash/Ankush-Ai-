package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Deep cosmic obsidian surfaces
val ObsidianBg = Color(0xFF090913)
val MidnightSurface = Color(0xFF101122)
val ElevatedSurface = Color(0xFF171932)
val SurfaceHigh = Color(0xFF202344)
val SurfaceHighest = Color(0xFF2A2E57)

// Luminous purple & electric blue accents
val ElectricViolet = Color(0xFF8B5CF6)
val SoftViolet = Color(0xFFA78BFA)
val DeepPurple = Color(0xFF5B21B6)
val ElectricBlue = Color(0xFF38BDF8)
val RoyalBlue = Color(0xFF3B82F6)
val DeepBlue = Color(0xFF1D4ED8)
val NebulaPink = Color(0xFFE879F9)

// Text & borders
val TextPrimary = Color(0xFFF3F4FF)
val TextSecondary = Color(0xFFAEB4D9)
val TextMuted = Color(0xFF7B82AC)
val OutlineSubtle = Color(0xFF2E325C)
val GlassStroke = Color(0x33A78BFA)

// Semantic feedback
val SuccessMint = Color(0xFF34D399)
val WarningAmber = Color(0xFFFBBF24)
val ErrorRose = Color(0xFFFB7185)
val ErrorContainerDark = Color(0xFF3B1222)

// Personality accent colors
val AccentFriendly = Color(0xFF38BDF8)
val AccentCaring = Color(0xFFF472B6)
val AccentRomantic = Color(0xFFE879F9)
val AccentFunny = Color(0xFFFBBF24)
val AccentSerious = Color(0xFF60A5FA)
val AccentAllInOne = Color(0xFFA78BFA)

// Signature gradients
object AnkushGradients {
    val CosmicBackground = Brush.verticalGradient(
        colors = listOf(Color(0xFF0F0D24), ObsidianBg, Color(0xFF070B18))
    )
    val PrimaryAccent = Brush.linearGradient(
        colors = listOf(ElectricViolet, RoyalBlue, ElectricBlue)
    )
    val UserBubble = Brush.linearGradient(
        colors = listOf(Color(0xFF6D28D9), Color(0xFF2563EB))
    )
    val CardGlow = Brush.linearGradient(
        colors = listOf(Color(0xFF1A1B3A), Color(0xFF131B35))
    )
    val VoiceAura = Brush.radialGradient(
        colors = listOf(
            Color(0x668B5CF6),
            Color(0x3338BDF8),
            Color(0x00090913)
        )
    )
}
