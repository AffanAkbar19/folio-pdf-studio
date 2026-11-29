package com.foliopdf.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.foliopdf.core.designsystem.theme.FolioMotion
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics
import com.foliopdf.core.designsystem.theme.tabular
import kotlinx.coroutines.launch

private val SilkyEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val LiquidSettleSpring = spring<Float>(
    dampingRatio = 0.76f,
    stiffness = 220f,
)

/**
 * Ultra-smooth, liquid-glide button press animation (unhurried, weighted, zero jerky snapping).
 * Gently compresses with eased velvet feel on press, then floats back smoothly to resting scale.
 */
fun Modifier.folioPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.935f,
    bounceOvershoot: Float = 1.016f,
): Modifier = composed {
    val scale = remember { Animatable(1f) }
    val pressAlpha = remember { Animatable(1f) }
    val haptics = rememberFolioHaptics()

    LaunchedEffect(interactionSource, pressedScale, bounceOvershoot) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    haptics.selection()
                    launch {
                        scale.animateTo(
                            targetValue = pressedScale,
                            animationSpec = tween(durationMillis = 150, easing = SilkyEaseOut),
                        )
                    }
                    launch {
                        pressAlpha.animateTo(
                            targetValue = 0.91f,
                            animationSpec = tween(durationMillis = 140, easing = SilkyEaseOut),
                        )
                    }
                }
                is PressInteraction.Release -> {
                    launch {
                        if (scale.value > pressedScale + 0.025f) {
                            scale.animateTo(
                                targetValue = pressedScale,
                                animationSpec = tween(durationMillis = 115, easing = SilkyEaseOut),
                            )
                        }
                        scale.animateTo(
                            targetValue = bounceOvershoot,
                            animationSpec = tween(durationMillis = 155, easing = SilkyEaseOut),
                        )
                        scale.animateTo(
                            targetValue = 1f,
                            animationSpec = LiquidSettleSpring,
                        )
                    }
                    launch {
                        pressAlpha.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 240, easing = SilkyEaseOut),
                        )
                    }
                }
                is PressInteraction.Cancel -> {
                    launch {
                        scale.animateTo(1f, LiquidSettleSpring)
                    }
                    launch {
                        pressAlpha.animateTo(1f, tween(durationMillis = 200, easing = SilkyEaseOut))
                    }
                }
            }
        }
    }

    this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        alpha = pressAlpha.value
    }
}

/**
 * Drop-in smooth clickable modifier with velvety press compression, fluid rebound, ripple, and haptic pulse.
 */
fun Modifier.folioBouncyClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    bounceOvershoot: Float = 1.016f,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    this
        .folioPressScale(
            interactionSource = interactionSource,
            pressedScale = pressedScale,
            bounceOvershoot = bounceOvershoot,
        )
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            role = role,
            onClick = onClick,
        )
}

/**
 * Subtle animated skeleton shimmer matching native Apple/Samsung loading placeholders.
 */
@Composable
fun FolioSkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
) {
    val isDark = FolioTheme.colors.isDark
    val base = if (isDark) Color(0xFF1F222A) else Color(0xFFE7E9EF)
    val highlight = if (isDark) Color(0xFF2B2F3A) else Color(0xFFF4F6FA)
    val infinite = rememberInfiniteTransition(label = "folio_shimmer")
    val shift by infinite.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_x",
    )
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(shift, 0f),
        end = Offset(shift + 320f, 220f),
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
    )
}

/**
 * Minimal, theme-harmonized floating notification pill (borderless tonal elevation + optional Undo/Action).
 */
@Composable
fun FolioSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val isDark = FolioTheme.colors.isDark
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    ) { data ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isDark) FolioTheme.colors.surfaceSecondary else FolioTheme.colors.inkPrimary,
            shadowElevation = if (isDark) 8.dp else 6.dp,
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = if (data.visuals.actionLabel != null) 8.dp else 16.dp,
                    top = 11.dp,
                    bottom = 11.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(FolioTheme.colors.accent),
                )
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDark) FolioTheme.colors.inkPrimary else Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                data.visuals.actionLabel?.let { actionText ->
                    TextButton(
                        onClick = { data.performAction() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = actionText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isDark) FolioTheme.colors.accent else Color(0xFF93C5FD),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Smooth liquid-glide IconButton with accessible 48dp touch target.
 */
@Composable
fun FolioIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 48.dp,
    containerColor: Color = Color.Transparent,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .folioPressScale(
                interactionSource = interactionSource,
                pressedScale = 0.88f,
                bounceOvershoot = 1.04f,
            )
            .clip(CircleShape)
            .background(containerColor)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Flagship borderless tonal card:
 * - Light Mode: pure white (#FFFFFF) with ultra-subtle ambient shadow (zero harsh grey wireframe borders)
 * - Dark Mode: refined elevated tonal surface (#16181D on #0B0C0E canvas)
 * An optional explicit borderColor is only applied when caller passes a non-transparent highlight border.
 */
@Composable
fun FolioSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = FolioTheme.colors.surface,
    borderColor: Color = Color.Transparent,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isDark = FolioTheme.colors.isDark
    val effectiveBorder = if (borderColor.alpha > 0.01f && borderColor != FolioTheme.colors.hairline) {
        BorderStroke(1.dp, borderColor)
    } else {
        null
    }
    val ambientShadowModifier = if (!isDark && containerColor == FolioTheme.colors.surface) {
        Modifier.shadow(
            elevation = 6.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.05f),
            spotColor = Color.Black.copy(alpha = 0.05f),
        )
    } else {
        Modifier
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier
                .then(ambientShadowModifier)
                .folioPressScale(
                    interactionSource = interactionSource,
                    pressedScale = 0.972f,
                    bounceOvershoot = 1.008f,
                ),
            shape = shape,
            color = containerColor,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = effectiveBorder,
            interactionSource = interactionSource,
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            modifier = modifier.then(ambientShadowModifier),
            shape = shape,
            color = containerColor,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = effectiveBorder,
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun FolioHairlineDivider(
    modifier: Modifier = Modifier,
    color: Color = FolioTheme.colors.hairline.copy(alpha = 0.55f),
) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.6.dp,
        color = color,
    )
}

@Composable
fun FolioSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = FolioTheme.colors.inkSecondary,
        )
        if (actionLabel != null && onActionClick != null) {
            FolioTextButton(
                text = actionLabel,
                onClick = onActionClick,
                color = FolioTheme.colors.accent,
            )
        }
    }
}

@Composable
fun FolioTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = FolioTheme.colors.inkSecondary,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier.folioPressScale(
            interactionSource = interactionSource,
            pressedScale = 0.93f,
            bounceOvershoot = 1.02f,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}

@Composable
fun FolioActionRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = FolioTheme.colors.inkPrimary,
    trailingText: String? = null,
    destructive: Boolean = false,
    showChevron: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val inkColor = if (destructive) FolioTheme.colors.destructive else FolioTheme.colors.inkPrimary
    val resolvedIconTint = if (destructive) FolioTheme.colors.destructive else iconTint

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.folioBouncyClick(
                        pressedScale = 0.972f,
                        bounceOvershoot = 1.008f,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedIconTint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = FolioTheme.colors.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingText != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = FolioTheme.colors.inkSecondary,
            )
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        } else if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = FolioTheme.colors.inkTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun <T> FolioSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = FolioTheme.colors.isDark
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FolioTheme.colors.surfaceSecondary)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) FolioTheme.colors.surface else Color.Transparent,
                animationSpec = FolioMotion.crispSpring(),
                label = "segment_bg",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) FolioTheme.colors.inkPrimary else FolioTheme.colors.inkSecondary,
                animationSpec = FolioMotion.crispSpring(),
                label = "segment_fg",
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (isSelected && !isDark) {
                            Modifier.shadow(
                                elevation = 3.dp,
                                shape = RoundedCornerShape(10.dp),
                                ambientColor = Color.Black.copy(alpha = 0.06f),
                                spotColor = Color.Black.copy(alpha = 0.06f),
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .folioBouncyClick(
                        pressedScale = 0.95f,
                        bounceOvershoot = 1.015f,
                        onClick = { onSelect(value) },
                    )
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun FolioTabularPill(
    text: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val bg = if (highlighted) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary
    val fg = if (highlighted) FolioTheme.colors.accent else FolioTheme.colors.inkSecondary

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun FolioSheetHeader(
    title: String,
    subtitle: String? = null,
    onDismiss: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = FolioTheme.colors.inkPrimary,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = FolioTheme.colors.inkSecondary,
                    )
                }
            }
            if (trailingAction != null) {
                trailingAction()
            }
            if (onDismiss != null) {
                FolioIconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = FolioTheme.colors.inkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        FolioHairlineDivider()
    }
}

@Composable
fun FolioEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(FolioTheme.colors.surfaceSecondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = FolioTheme.colors.inkSecondary,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = FolioTheme.colors.inkPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = FolioTheme.colors.inkSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(20.dp))
            FolioPrimaryButton(
                text = actionLabel,
                onClick = onActionClick,
            )
        }
    }
}

@Composable
fun FolioPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    height: Dp = 46.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val pulseScale = remember { Animatable(1f) }
    val haptics = rememberFolioHaptics()

    Button(
        onClick = {
            haptics.snap()
            scope.launch {
                pulseScale.animateTo(0.95f, tween(110, easing = SilkyEaseOut))
                pulseScale.animateTo(1.014f, tween(150, easing = SilkyEaseOut))
                pulseScale.animateTo(1f, LiquidSettleSpring)
            }
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .folioPressScale(interactionSource, pressedScale = 0.945f, bounceOvershoot = 1.014f)
            .graphicsLayer {
                scaleX = pulseScale.value
                scaleY = pulseScale.value
            }
            .height(height),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = FolioTheme.colors.accent,
            contentColor = FolioTheme.colors.onAccent,
            disabledContainerColor = FolioTheme.colors.accent.copy(alpha = 0.35f),
            disabledContentColor = FolioTheme.colors.onAccent.copy(alpha = 0.7f),
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun FolioSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    height: Dp = 48.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val pulseScale = remember { Animatable(1f) }
    val haptics = rememberFolioHaptics()

    Button(
        onClick = {
            haptics.selection()
            scope.launch {
                pulseScale.animateTo(0.95f, tween(110, easing = SilkyEaseOut))
                pulseScale.animateTo(1.012f, tween(150, easing = SilkyEaseOut))
                pulseScale.animateTo(1f, LiquidSettleSpring)
            }
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .folioPressScale(interactionSource, pressedScale = 0.945f, bounceOvershoot = 1.012f)
            .graphicsLayer {
                scaleX = pulseScale.value
                scaleY = pulseScale.value
            }
            .height(height),
        shape = RoundedCornerShape(12.dp),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = FolioTheme.colors.surfaceSecondary,
            contentColor = FolioTheme.colors.inkPrimary,
            disabledContainerColor = FolioTheme.colors.surfaceSecondary.copy(alpha = 0.5f),
            disabledContentColor = FolioTheme.colors.inkTertiary,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun FolioProgressDialog(
    title: String,
    message: String,
    progress: Float? = null,
    onCancel: (() -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = { onCancel?.invoke() },
        properties = DialogProperties(dismissOnBackPress = onCancel != null, dismissOnClickOutside = false),
    ) {
        FolioSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = FolioTheme.colors.inkPrimary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = FolioTheme.colors.inkSecondary,
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = FolioTheme.colors.accent,
                        trackColor = FolioTheme.colors.surfaceSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = FolioTheme.colors.inkSecondary,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = FolioTheme.colors.accent,
                        trackColor = FolioTheme.colors.surfaceSecondary,
                    )
                }
                if (onCancel != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        FolioTextButton(text = "Cancel", onClick = onCancel)
                    }
                }
            }
        }
    }
}
