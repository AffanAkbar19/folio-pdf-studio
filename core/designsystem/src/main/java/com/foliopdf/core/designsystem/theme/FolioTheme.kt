package com.foliopdf.core.designsystem.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class FolioThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED,
}

val LocalFolioColors = compositionLocalOf { LightFolioTokens }

val FolioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

object FolioTheme {
    val colors: FolioColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalFolioColors.current
}

@Composable
private fun animateThemeColor(target: Color, label: String): Color {
    val color by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = label,
    )
    return color
}

@Composable
fun FolioTheme(
    themeMode: FolioThemeMode = FolioThemeMode.SYSTEM,
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val rawTokens = when (themeMode) {
        FolioThemeMode.LIGHT -> LightFolioTokens
        FolioThemeMode.DARK -> DarkFolioTokens
        FolioThemeMode.AMOLED -> AmoledFolioTokens
        FolioThemeMode.SYSTEM -> if (systemDark) DarkFolioTokens else LightFolioTokens
    }

    val tokens = FolioColorTokens(
        canvas = animateThemeColor(rawTokens.canvas, "t_canvas"),
        surface = animateThemeColor(rawTokens.surface, "t_surface"),
        surfaceSecondary = animateThemeColor(rawTokens.surfaceSecondary, "t_surface2"),
        inkPrimary = animateThemeColor(rawTokens.inkPrimary, "t_ink1"),
        inkSecondary = animateThemeColor(rawTokens.inkSecondary, "t_ink2"),
        inkTertiary = animateThemeColor(rawTokens.inkTertiary, "t_ink3"),
        hairline = animateThemeColor(rawTokens.hairline, "t_hairline"),
        accent = animateThemeColor(rawTokens.accent, "t_accent"),
        onAccent = animateThemeColor(rawTokens.onAccent, "t_on_accent"),
        accentSubtle = animateThemeColor(rawTokens.accentSubtle, "t_accent_sub"),
        destructive = animateThemeColor(rawTokens.destructive, "t_dest"),
        destructiveSubtle = animateThemeColor(rawTokens.destructiveSubtle, "t_dest_sub"),
        warning = animateThemeColor(rawTokens.warning, "t_warn"),
        warningSubtle = animateThemeColor(rawTokens.warningSubtle, "t_warn_sub"),
        success = animateThemeColor(rawTokens.success, "t_succ"),
        successSubtle = animateThemeColor(rawTokens.successSubtle, "t_succ_sub"),
        isDark = rawTokens.isDark,
    )

    val materialScheme = if (tokens.isDark) {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            primaryContainer = tokens.accentSubtle,
            onPrimaryContainer = tokens.accent,
            secondary = tokens.inkSecondary,
            onSecondary = tokens.surface,
            secondaryContainer = tokens.surfaceSecondary,
            onSecondaryContainer = tokens.inkPrimary,
            background = tokens.canvas,
            onBackground = tokens.inkPrimary,
            surface = tokens.surface,
            onSurface = tokens.inkPrimary,
            surfaceVariant = tokens.surfaceSecondary,
            onSurfaceVariant = tokens.inkSecondary,
            surfaceDim = tokens.canvas,
            surfaceBright = tokens.surfaceSecondary,
            surfaceContainerLowest = tokens.canvas,
            surfaceContainerLow = tokens.surface,
            surfaceContainer = tokens.surface,
            surfaceContainerHigh = tokens.surfaceSecondary,
            surfaceContainerHighest = tokens.surfaceSecondary,
            outline = tokens.hairline,
            outlineVariant = tokens.hairline,
            error = tokens.destructive,
            onError = tokens.onAccent,
            errorContainer = tokens.destructiveSubtle,
            onErrorContainer = tokens.destructive,
        )
    } else {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            primaryContainer = tokens.accentSubtle,
            onPrimaryContainer = tokens.accent,
            secondary = tokens.inkSecondary,
            onSecondary = tokens.surface,
            secondaryContainer = tokens.surfaceSecondary,
            onSecondaryContainer = tokens.inkPrimary,
            background = tokens.canvas,
            onBackground = tokens.inkPrimary,
            surface = tokens.surface,
            onSurface = tokens.inkPrimary,
            surfaceVariant = tokens.surfaceSecondary,
            onSurfaceVariant = tokens.inkSecondary,
            surfaceDim = tokens.canvas,
            surfaceBright = tokens.surface,
            surfaceContainerLowest = tokens.surface,
            surfaceContainerLow = tokens.surface,
            surfaceContainer = tokens.surfaceSecondary,
            surfaceContainerHigh = tokens.surfaceSecondary,
            surfaceContainerHighest = tokens.canvas,
            outline = tokens.hairline,
            outlineVariant = tokens.hairline,
            error = tokens.destructive,
            onError = tokens.onAccent,
            errorContainer = tokens.destructiveSubtle,
            onErrorContainer = tokens.destructive,
        )
    }

    CompositionLocalProvider(
        LocalFolioColors provides tokens,
        LocalFolioHapticsEnabled provides hapticsEnabled,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = FolioTypography,
            shapes = FolioShapes,
            content = content,
        )
    }
}
