package com.foliopdf.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

object FolioPalette {
    // Light Mode — Flagship Native Layered Surfaces (Soft Off-White Canvas + Pure White Elevated Cards)
    val LightCanvas = Color(0xFFF5F6F8)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceSecondary = Color(0xFFECEEF2)
    val LightInkPrimary = Color(0xFF111318)
    val LightInkSecondary = Color(0xFF646975)
    val LightInkTertiary = Color(0xFF9196A3)
    val LightHairline = Color(0xFFE6E8EE)
    val LightAccent = Color(0xFF1A56DB)
    val LightOnAccent = Color(0xFFFFFFFF)
    val LightAccentSubtle = Color(0xFFEAF1FF)

    // Dark Mode — Flagship Deep Obsidian Tonal Layering (Zero Harsh Wireframes)
    val DarkCanvas = Color(0xFF0B0C0E)
    val DarkSurface = Color(0xFF16181D)
    val DarkSurfaceSecondary = Color(0xFF1F222A)
    val DarkInkPrimary = Color(0xFFF5F6F8)
    val DarkInkSecondary = Color(0xFF8E93A0)
    val DarkInkTertiary = Color(0xFF636875)
    val DarkHairline = Color(0xFF23262F)
    val DarkAccent = Color(0xFF4F8CFF)
    val DarkOnAccent = Color(0xFFFFFFFF)
    val DarkAccentSubtle = Color(0xFF17253B)

    // Pure AMOLED True Black Mode
    val AmoledCanvas = Color(0xFF000000)
    val AmoledSurface = Color(0xFF111318)
    val AmoledSurfaceSecondary = Color(0xFF1A1D24)
    val AmoledHairline = Color(0xFF1F222A)

    // Viewer Backdrop Canvas Colors (Strictly Chrome/Backdrop Only — NEVER Inverts Document Pages!)
    val ViewerBackdropLight = Color(0xFFECEEF2)
    val ViewerBackdropDark = Color(0xFF121316)
    val ViewerBackdropWarm = Color(0xFFE7DFD0)

    // Reading Reflow Surfaces (Typography-Only Reflow Mode)
    val SepiaCanvas = Color(0xFFEAE0C8)
    val SepiaPaper = Color(0xFFF6EFE0)
    val SepiaInkPrimary = Color(0xFF342A1E)
    val SepiaInkSecondary = Color(0xFF6E5E4B)

    // Semantic Colors (Muted, WCAG AA/AAA Compliant)
    val LightDestructive = Color(0xFFD93025)
    val LightDestructiveSubtle = Color(0xFFFCE8E6)
    val DarkDestructive = Color(0xFFF28B82)
    val DarkDestructiveSubtle = Color(0xFF3B1A19)

    val LightWarning = Color(0xFFB45309)
    val LightWarningSubtle = Color(0xFFFEF3C7)
    val DarkWarning = Color(0xFFFBBF24)
    val DarkWarningSubtle = Color(0xFF342710)

    val LightSuccess = Color(0xFF15803D)
    val LightSuccessSubtle = Color(0xFFE6F4EA)
    val DarkSuccess = Color(0xFF4ADE80)
    val DarkSuccessSubtle = Color(0xFF142E1E)

    // Editorial Annotation Swatches
    val AnnotationSwatches: List<Color> = listOf(
        Color(0xFFF6D55C), // Archival Canary
        Color(0xFF7EC8A0), // Muted Sage
        Color(0xFF7CB7E8), // Soft Cerulean
        Color(0xFFF29E8E), // Warm Terracotta
        Color(0xFFC5A8E0), // Muted Lavender
        Color(0xFF1A56DB), // Editorial Cobalt
        Color(0xFFD93025), // Crimson Markup
        Color(0xFF111318), // Carbon Ink
    )
}

@Immutable
data class FolioColorTokens(
    val canvas: Color,
    val surface: Color,
    val surfaceSecondary: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val hairline: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSubtle: Color,
    val destructive: Color,
    val destructiveSubtle: Color,
    val warning: Color,
    val warningSubtle: Color,
    val success: Color,
    val successSubtle: Color,
    val isDark: Boolean,
)

val LightFolioTokens = FolioColorTokens(
    canvas = FolioPalette.LightCanvas,
    surface = FolioPalette.LightSurface,
    surfaceSecondary = FolioPalette.LightSurfaceSecondary,
    inkPrimary = FolioPalette.LightInkPrimary,
    inkSecondary = FolioPalette.LightInkSecondary,
    inkTertiary = FolioPalette.LightInkTertiary,
    hairline = FolioPalette.LightHairline,
    accent = FolioPalette.LightAccent,
    onAccent = FolioPalette.LightOnAccent,
    accentSubtle = FolioPalette.LightAccentSubtle,
    destructive = FolioPalette.LightDestructive,
    destructiveSubtle = FolioPalette.LightDestructiveSubtle,
    warning = FolioPalette.LightWarning,
    warningSubtle = FolioPalette.LightWarningSubtle,
    success = FolioPalette.LightSuccess,
    successSubtle = FolioPalette.LightSuccessSubtle,
    isDark = false,
)

val DarkFolioTokens = FolioColorTokens(
    canvas = FolioPalette.DarkCanvas,
    surface = FolioPalette.DarkSurface,
    surfaceSecondary = FolioPalette.DarkSurfaceSecondary,
    inkPrimary = FolioPalette.DarkInkPrimary,
    inkSecondary = FolioPalette.DarkInkSecondary,
    inkTertiary = FolioPalette.DarkInkTertiary,
    hairline = FolioPalette.DarkHairline,
    accent = FolioPalette.DarkAccent,
    onAccent = FolioPalette.DarkOnAccent,
    accentSubtle = FolioPalette.DarkAccentSubtle,
    destructive = FolioPalette.DarkDestructive,
    destructiveSubtle = FolioPalette.DarkDestructiveSubtle,
    warning = FolioPalette.DarkWarning,
    warningSubtle = FolioPalette.DarkWarningSubtle,
    success = FolioPalette.DarkSuccess,
    successSubtle = FolioPalette.DarkSuccessSubtle,
    isDark = true,
)

val AmoledFolioTokens = DarkFolioTokens.copy(
    canvas = FolioPalette.AmoledCanvas,
    surface = FolioPalette.AmoledSurface,
    surfaceSecondary = FolioPalette.AmoledSurfaceSecondary,
    hairline = FolioPalette.AmoledHairline,
)
