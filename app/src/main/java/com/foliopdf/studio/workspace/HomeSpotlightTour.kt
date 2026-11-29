package com.foliopdf.studio.workspace

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.foliopdf.core.designsystem.components.FolioPrimaryButton
import com.foliopdf.core.designsystem.components.FolioTabularPill
import com.foliopdf.core.designsystem.components.FolioTextButton
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics

enum class HomeTourTarget(
    val title: String,
    val description: String,
) {
    AVATAR(
        title = "Profile, Photo & Settings",
        description = "Tap your avatar to add a profile photo, customize your greeting clock, switch themes, read Terms, or replay guides.",
    ),
    THEME(
        title = "Instant Light & Dark Mode",
        description = "Switch app appearance seamlessly between Light and Dark modes while keeping every document in its authentic original colors.",
    ),
    FAB_OPEN(
        title = "Open, Scan & Create",
        description = "Tap + to expand quick actions for opening PDF, Word, Excel, Slides & Images, scanning documents, or creating new files.",
    ),
    TAB_AI(
        title = "Folio AI · Creatrix Technologies",
        description = "Explore the upcoming Folio AI document studio powered by Creatrix Technologies.",
    ),
    TAB_TOOLS(
        title = "Studio Tools & Vault Lock",
        description = "Jump directly into Scan, Create PDF, Merge, Vault Password Lock, Organize, Annotate, Edit, Sign, and AES-256.",
    ),
}

/**
 * Pixel-accurate Main-Button Spotlight ("Shadow-Light") Tour:
 * - Translates every target Rect cleanly by the overlay's own `positionInRoot()` so cutouts align with 0.0px error
 *   across notches, gesture bars, Portrait, Landscape, and Tablets!
 * - Smoothly glides the luminous spotlight cutout between buttons via `animateRectAsState`.
 * - Smartly positions the tooltip card away from the highlighted button so it never overlaps on any screen!
 */
@Composable
fun HomeSpotlightTourOverlay(
    targets: Map<HomeTourTarget, Rect>,
    onFinish: () -> Unit,
) {
    val steps = remember { HomeTourTarget.entries }
    var currentIndex by remember { mutableIntStateOf(0) }
    val currentTarget = steps[currentIndex]

    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var overlaySize by remember { mutableStateOf(Size.Zero) }

    val haptics = rememberFolioHaptics()
    val density = LocalDensity.current

    val rawRect = targets[currentTarget]
    val localRect = remember(rawRect, overlayOrigin) {
        if (rawRect != null && rawRect.width > 0f && rawRect.height > 0f) {
            rawRect.translate(-overlayOrigin.x, -overlayOrigin.y)
        } else {
            Rect.Zero
        }
    }

    val animatedSpot by animateRectAsState(
        targetValue = localRect,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 240f),
        label = "spotlight_glide",
    )

    val infinite = rememberInfiniteTransition(label = "tour_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ring_pulse",
    )

    val accent = FolioTheme.colors.accent
    val surface = FolioTheme.colors.surface
    val isLast = currentIndex == steps.lastIndex

    // Place card on the opposite vertical half from the highlighted button!
    val targetIsInBottomHalf = if (overlaySize.height > 0f && localRect.height > 0f) {
        localRect.center.y > overlaySize.height * 0.52f
    } else {
        currentTarget == HomeTourTarget.FAB_OPEN || currentTarget == HomeTourTarget.TAB_AI || currentTarget == HomeTourTarget.TAB_TOOLS
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                overlayOrigin = coords.positionInRoot()
                overlaySize = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
            }
            .pointerInput(Unit) {
                detectTapGestures { /* Intercept touches cleanly during tour */ }
            },
    ) {
        // Real Offscreen BlendMode.Clear Shadow-Light Cutout + Smooth Gliding Cobalt Halo
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            drawRect(color = Color(0xC8071022))

            if (animatedSpot.width > 4f && animatedSpot.height > 4f) {
                val pad = with(density) { 8.dp.toPx() }
                val cutTopLeft = Offset(animatedSpot.left - pad, animatedSpot.top - pad)
                val cutSize = Size(animatedSpot.width + pad * 2f, animatedSpot.height + pad * 2f)
                val corner = CornerRadius(with(density) { 16.dp.toPx() })

                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = cutTopLeft,
                    size = cutSize,
                    cornerRadius = corner,
                    blendMode = BlendMode.Clear,
                )

                // Soft inner illuminated rim
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = cutTopLeft,
                    size = cutSize,
                    cornerRadius = corner,
                    style = Stroke(width = with(density) { 2.dp.toPx() }),
                )

                // Breathing outer cobalt focus glow
                val expand = with(density) { (4f + 8f * pulse).dp.toPx() }
                drawRoundRect(
                    color = Color(0xFF60A5FA).copy(alpha = 0.72f - 0.42f * pulse),
                    topLeft = Offset(cutTopLeft.x - expand, cutTopLeft.y - expand),
                    size = Size(cutSize.width + expand * 2f, cutSize.height + expand * 2f),
                    cornerRadius = CornerRadius(with(density) { 21.dp.toPx() }),
                    style = Stroke(width = with(density) { 2.5.dp.toPx() }),
                )
            }
        }

        // Responsive Tooltip Card (always clear of the highlighted target!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 72.dp),
            contentAlignment = if (targetIsInBottomHalf) Alignment.TopCenter else Alignment.BottomCenter,
        ) {
            AnimatedContent(
                targetState = currentTarget,
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.94f)) togetherWith
                        (fadeOut(tween(150)) + scaleOut(targetScale = 0.96f))
                },
                label = "tour_card_anim",
            ) { step ->
                Column(
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(surface)
                        .border(1.5.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .padding(20.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FolioTabularPill(
                            text = "TOUR · ${currentIndex + 1} / ${steps.size}",
                            highlighted = true,
                        )
                        FolioTextButton(
                            text = "Skip",
                            color = FolioTheme.colors.inkSecondary,
                            onClick = {
                                haptics.selection()
                                onFinish()
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = FolioTheme.colors.inkPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = step.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FolioTheme.colors.inkSecondary,
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    FolioPrimaryButton(
                        text = if (isLast) "Start Using Folio" else "Next",
                        icon = if (isLast) Icons.Outlined.Check else Icons.AutoMirrored.Outlined.ArrowForward,
                        modifier = Modifier.fillMaxWidth(),
                        height = 46.dp,
                        onClick = {
                            if (isLast) {
                                haptics.confirm()
                                onFinish()
                            } else {
                                haptics.snap()
                                currentIndex += 1
                            }
                        },
                    )
                }
            }
        }
    }
}
