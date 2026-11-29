package com.foliopdf.core.designsystem.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class SaveSealKind(val headline: String) {
    SAVED("Saved"),
    EXPORTED("Exported"),
    PDF_CREATED("PDF Created"),
    FILE_LOCKED("File Locked"),
}

enum class SaveFeedbackDecision {
    PLAY_FULL_SEAL,
    ALREADY_SAVED_PILL,
    SUPPRESSED,
}

data class SaveFeedbackEvent(
    val kind: SaveSealKind,
    val subtitle: String,
    val documentKey: String = "",
    val editRevision: Int = 0,
    val isAutoSave: Boolean = false,
    val isShareSheetLaunch: Boolean = false,
    val requiresSubstantiveChanges: Boolean = false,
    val hasSubstantiveChanges: Boolean = true,
)

/**
 * Pure, deterministic trigger policy implementing Folio's Strict Save Feedback Trigger Matrix:
 * - NEVER plays on background auto-saves, Share sheet launches, or zero-change exits.
 * - Guards duplicate explicit Save taps within 10s with no new edits -> shows subtle "Already saved" pill.
 * - Plays full "The Folio Seal" only on intentional completion events.
 */
class SaveFeedbackPolicy(
    private val duplicateWindowMs: Long = 10_000L,
) {
    private data class LastSaveStamp(val epochMs: Long, val editRevision: Int)

    private val lastSaves = mutableMapOf<String, LastSaveStamp>()

    fun evaluate(event: SaveFeedbackEvent, nowMs: Long = System.currentTimeMillis()): SaveFeedbackDecision {
        if (event.isAutoSave) return SaveFeedbackDecision.SUPPRESSED
        if (event.isShareSheetLaunch) return SaveFeedbackDecision.SUPPRESSED
        if (event.requiresSubstantiveChanges && !event.hasSubstantiveChanges) return SaveFeedbackDecision.SUPPRESSED

        val key = event.documentKey.takeIf { it.isNotBlank() }
        if (event.kind == SaveSealKind.SAVED && key != null) {
            val prev = lastSaves[key]
            if (prev != null &&
                prev.editRevision == event.editRevision &&
                (nowMs - prev.epochMs) in 0L until duplicateWindowMs
            ) {
                return SaveFeedbackDecision.ALREADY_SAVED_PILL
            }
            lastSaves[key] = LastSaveStamp(nowMs, event.editRevision)
        } else if (key != null) {
            lastSaves[key] = LastSaveStamp(nowMs, event.editRevision)
        }
        return SaveFeedbackDecision.PLAY_FULL_SEAL
    }

    fun resetDocument(documentKey: String) {
        lastSaves.remove(documentKey)
    }
}

@Stable
class SaveFeedbackController {
    private val policy = SaveFeedbackPolicy()

    var activeSeal by mutableStateOf<SaveFeedbackEvent?>(null)
        private set

    var showAlreadySavedPill by mutableStateOf(false)
        private set

    var sealGeneration by mutableStateOf(0)
        private set

    fun trigger(event: SaveFeedbackEvent): SaveFeedbackDecision {
        val decision = policy.evaluate(event)
        when (decision) {
            SaveFeedbackDecision.PLAY_FULL_SEAL -> {
                showAlreadySavedPill = false
                sealGeneration++
                activeSeal = event
            }
            SaveFeedbackDecision.ALREADY_SAVED_PILL -> {
                showAlreadySavedPill = true
            }
            SaveFeedbackDecision.SUPPRESSED -> Unit
        }
        return decision
    }

    fun dismissSeal() {
        activeSeal = null
    }

    fun dismissAlreadySavedPill() {
        showAlreadySavedPill = false
    }
}

val LocalSaveFeedbackController = compositionLocalOf { SaveFeedbackController() }

/**
 * Root host overlay mounted once in MainActivity so any screen can trigger "The Folio Seal"
 * or the subtle 1.2s "Already saved" pill without layout jitter.
 */
@Composable
fun FolioSaveSealHost(
    controller: SaveFeedbackController,
    modifier: Modifier = Modifier,
) {
    val active = controller.activeSeal
    val pillVisible = controller.showAlreadySavedPill

    LaunchedEffect(pillVisible) {
        if (pillVisible) {
            delay(1200L)
            controller.dismissAlreadySavedPill()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle 1.2s non-blocking "Already saved" pill on duplicate Save taps within 10s
        AnimatedVisibility(
            visible = pillVisible && active == null,
            enter = fadeIn(tween(150)) + slideInVertically(tween(180)) { -it / 2 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(180)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp),
        ) {
            Row(
                modifier = Modifier
                    .shadow(8.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.16f))
                    .clip(CircleShape)
                    .background(FolioTheme.colors.surface)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = FolioTheme.colors.accent,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "Already saved",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = FolioTheme.colors.inkPrimary,
                )
            }
        }

        if (active != null) {
            FolioSaveSealOverlay(
                event = active,
                generation = controller.sealGeneration,
                onDismiss = controller::dismissSeal,
            )
        }
    }
}

/**
 * Signature Save Animation — "The Folio Seal" (~1.85s, 60/120fps, tap-anywhere dismiss):
 * 1. 0–220ms   : Soft translucent backdrop veil (0.65 Dark / 0.45 frosted Light)
 * 2. 100–650ms : Sculptural 3:4 vellum page glides up (rotateX 14° -> 0°, scale 0.84 -> 1.0),
 *                crisply folds its top-right corner via vector interpolation + diagonal specular sheen
 * 3. 600–1200ms: Luminous accent liquid droplet drops onto center -> blooms with spring physics into
 *                circular seal ring + continuous-stroke precision checkmark + single expanding ripple
 *                + two-beat tactile haptic (anticipation tick -> mechanical lock confirmation)
 * 4. 1150–1850ms: Editorial headline + filename subtitle fades up, holds ~500ms, dissolves smoothly.
 * Respects OS Reduce Motion (animator_duration_scale == 0f -> serene 300ms fade).
 */
@Composable
private fun FolioSaveSealOverlay(
    event: SaveFeedbackEvent,
    generation: Int,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberFolioHaptics()
    val isDark = FolioTheme.colors.isDark
    val accent = FolioTheme.colors.accent

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val backdropAlpha = remember(generation) { Animatable(0f) }
    val pageProgress = remember(generation) { Animatable(if (reduceMotion) 1f else 0f) }
    val foldProgress = remember(generation) { Animatable(if (reduceMotion) 1f else 0f) }
    val sheenProgress = remember(generation) { Animatable(if (reduceMotion) 1.4f else -0.4f) }
    val dropletDrop = remember(generation) { Animatable(if (reduceMotion) 1f else 0f) }
    val sealBloom = remember(generation) { Animatable(if (reduceMotion) 1f else 0f) }
    val checkProgress = remember(generation) { Animatable(if (reduceMotion) 1f else 0f) }
    val rippleProgress = remember(generation) { Animatable(0f) }
    val textProgress = remember(generation) { Animatable(if (reduceMotion) 1f else 0f) }
    val exitAlpha = remember(generation) { Animatable(1f) }

    LaunchedEffect(generation) {
        if (reduceMotion) {
            haptics.confirm()
            backdropAlpha.animateTo(1f, tween(280))
            delay(850L)
            exitAlpha.animateTo(0f, tween(300))
            onDismiss()
            return@LaunchedEffect
        }

        val expressiveEase = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
        coroutineScope {
            // Phase 1: 0–220ms backdrop veil
            launch {
                backdropAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            }
            // Phase 2: 100–650ms sculptural 3:4 vellum page glide + corner fold + specular sheen
            launch {
                delay(100L)
                launch {
                    pageProgress.animateTo(1f, tween(420, easing = expressiveEase))
                }
                launch {
                    delay(110L)
                    foldProgress.animateTo(1f, tween(340, easing = expressiveEase))
                }
                launch {
                    delay(180L)
                    sheenProgress.animateTo(1.45f, tween(420, easing = FastOutSlowInEasing))
                }
            }
            // Phase 3: 600–1200ms droplet landing -> liquid spring seal bloom -> precision checkmark + ripple + 2-beat haptic
            launch {
                delay(580L)
                haptics.selection() // Beat 1: light anticipation tick
                dropletDrop.animateTo(1f, tween(150, easing = CubicBezierEasing(0.45f, 0f, 1f, 0.65f)))
                launch {
                    sealBloom.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.64f, stiffness = Spring.StiffnessMedium),
                    )
                }
                launch {
                    rippleProgress.animateTo(1f, tween(520, easing = CubicBezierEasing(0.18f, 0.9f, 0.32f, 1f)))
                }
                delay(90L)
                haptics.confirm() // Beat 2: crisp mechanical lock thud
                checkProgress.animateTo(1f, tween(290, easing = expressiveEase))
            }
            // Phase 4: 1120–1850ms editorial confirmation + calm ~500ms hold + smooth dissolve
            launch {
                delay(1080L)
                textProgress.animateTo(1f, tween(260, easing = expressiveEase))
            }
        }
        delay(500L)
        exitAlpha.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
        onDismiss()
    }

    val scrimColor = if (isDark) {
        Color(0xFF050609).copy(alpha = 0.68f * backdropAlpha.value * exitAlpha.value)
    } else {
        Color(0xFFF4F6FA).copy(alpha = 0.72f * backdropAlpha.value * exitAlpha.value)
    }

    val vellumTop = if (isDark) Color(0xFF232630) else Color(0xFFFFFFFF)
    val vellumBottom = if (isDark) Color(0xFF181B24) else Color(0xFFF6F7FB)
    val foldBackColor = if (isDark) Color(0xFF2F3443) else Color(0xFFE7ECF5)
    val pageStrokeColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color(0xFF14161A).copy(alpha = 0.08f)
    val lineMuted = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFF14161A).copy(alpha = 0.08f)
    val headlineColor = if (isDark) Color(0xFFF7F8FA) else Color(0xFF111318)
    val subtitleColor = if (isDark) Color(0xFF9AA1B2) else Color(0xFF5B6170)

    val p = pageProgress.value
    val pageScale = 0.84f + 0.16f * p
    val pageRotX = 14f * (1f - p)
    val pageTranslateY = 34f * (1f - p)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scrimColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 36.dp)
                .graphicsLayer { alpha = exitAlpha.value },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Sculptural 3:4 Vellum Page + Vector Corner Fold + Specular Sheen + Liquid Seal
            Box(
                modifier = Modifier
                    .size(width = 128.dp, height = 166.dp)
                    .graphicsLayer {
                        alpha = p.coerceIn(0f, 1f)
                        scaleX = pageScale
                        scaleY = pageScale
                        rotationX = pageRotX
                        translationY = pageTranslateY
                        cameraDistance = 14f * density
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val pad = 10.dp.toPx()
                    val left = pad
                    val top = pad
                    val right = w - pad
                    val bottom = h - pad
                    val pw = right - left
                    val ph = bottom - top
                    val radius = 14.dp.toPx()
                    val fold = (28.dp.toPx()) * foldProgress.value

                    // Soft ambient elevation halo underneath page
                    drawRoundRect(
                        color = Color.Black.copy(alpha = if (isDark) 0.45f else 0.10f),
                        topLeft = Offset(left + 2.dp.toPx(), top + 8.dp.toPx()),
                        size = Size(pw, ph),
                        cornerRadius = CornerRadius(radius, radius),
                    )

                    // Vector path of the 3:4 vellum page with animated top-right folded dog-ear!
                    val pagePath = Path().apply {
                        moveTo(left + radius, top)
                        lineTo(right - fold, top)
                        if (fold > 0.5f) {
                            lineTo(right, top + fold)
                        } else {
                            quadraticTo(right, top, right, top + radius)
                        }
                        lineTo(right, bottom - radius)
                        quadraticTo(right, bottom, right - radius, bottom)
                        lineTo(left + radius, bottom)
                        quadraticTo(left, bottom, left, bottom - radius)
                        lineTo(left, top + radius)
                        quadraticTo(left, top, left + radius, top)
                        close()
                    }

                    // Vellum paper gradient fill
                    drawPath(
                        path = pagePath,
                        brush = Brush.verticalGradient(listOf(vellumTop, vellumBottom)),
                    )

                    // Subtle editorial ruled lines inside the miniature page (gives tactile document realism)
                    clipPath(pagePath) {
                        val lineX1 = left + 16.dp.toPx()
                        val lineX2 = right - 18.dp.toPx()
                        val lineYs = listOf(0.24f, 0.34f, 0.72f, 0.81f)
                        lineYs.forEachIndexed { i, frac ->
                            val ly = top + ph * frac
                            val endX = if (i == 0) left + pw * 0.52f else if (i == 3) left + pw * 0.64f else lineX2
                            drawLine(
                                color = lineMuted,
                                start = Offset(lineX1, ly),
                                end = Offset(endX, ly),
                                strokeWidth = 2.2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }

                        // Diagonal Specular Light Sheen sweeping across vellum & crease
                        val sheenX = left + pw * sheenProgress.value
                        val bandW = pw * 0.55f
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (isDark) 0.15f else 0.52f),
                                    Color.Transparent,
                                ),
                                start = Offset(sheenX - bandW, top),
                                end = Offset(sheenX + bandW, bottom),
                            ),
                            topLeft = Offset(left, top),
                            size = Size(pw, ph),
                        )
                    }

                    // Crisp hairline page perimeter
                    drawPath(
                        path = pagePath,
                        color = pageStrokeColor,
                        style = Stroke(width = 1.dp.toPx()),
                    )

                    // Folded top-right triangle flap + subtle drop shadow underneath crease
                    if (fold > 1f) {
                        val creaseShadow = Path().apply {
                            moveTo(right - fold, top + fold + 3.dp.toPx())
                            lineTo(right, top + fold + 3.dp.toPx())
                            lineTo(right - fold, top)
                            close()
                        }
                        drawPath(creaseShadow, Color.Black.copy(alpha = if (isDark) 0.32f else 0.08f))

                        val flapPath = Path().apply {
                            moveTo(right - fold, top)
                            lineTo(right - fold, top + fold - 4.dp.toPx().coerceAtMost(fold * 0.3f))
                            quadraticTo(right - fold, top + fold, right - fold + 4.dp.toPx().coerceAtMost(fold * 0.3f), top + fold)
                            lineTo(right, top + fold)
                            close()
                        }
                        drawPath(flapPath, foldBackColor)
                        drawPath(flapPath, pageStrokeColor, style = Stroke(width = 0.9.dp.toPx()))
                    }

                    // Center Coordinates for Liquid Droplet -> Seal Ring -> Checkmark
                    val cx = left + pw / 2f
                    val cy = top + ph * 0.53f
                    val sealRadius = 23.dp.toPx()

                    // Single delicate expanding light ripple ring
                    val rip = rippleProgress.value
                    if (rip > 0.01f && rip < 0.99f) {
                        val ripR = sealRadius * (1.0f + 1.15f * rip)
                        drawCircle(
                            color = accent.copy(alpha = (1f - rip) * 0.36f),
                            radius = ripR,
                            center = Offset(cx, cy),
                            style = Stroke(width = (2.0.dp.toPx() * (1f - rip * 0.6f)).coerceAtLeast(0.6f)),
                        )
                    }

                    // Phase 3A: Luminous liquid droplet descending before seal blooms
                    val dropT = dropletDrop.value
                    val bloom = sealBloom.value
                    if (dropT > 0.01f && bloom < 0.35f) {
                        val dropY = (cy - 44.dp.toPx()) + (44.dp.toPx() * dropT)
                        val dropR = (4.5.dp.toPx() + 3.dp.toPx() * dropT) * (1f - (bloom / 0.35f).coerceIn(0f, 1f))
                        drawCircle(
                            color = accent,
                            radius = dropR.coerceAtLeast(1f),
                            center = Offset(cx, dropY),
                        )
                    }

                    // Phase 3B: Blooming Circular Seal Ring + Translucent Inner Tint
                    if (bloom > 0.02f) {
                        val r = sealRadius * bloom
                        drawCircle(
                            color = accent.copy(alpha = (0.14f * bloom).coerceIn(0f, 0.16f)),
                            radius = r,
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = accent,
                            radius = r,
                            center = Offset(cx, cy),
                            style = Stroke(width = 2.4.dp.toPx()),
                        )
                    }

                    // Phase 3C: Precision Continuous-Stroke Checkmark via PathMeasure
                    val ck = checkProgress.value
                    if (ck > 0.01f) {
                        val checkFull = Path().apply {
                            moveTo(cx - 9.5.dp.toPx(), cy + 0.5.dp.toPx())
                            lineTo(cx - 2.5.dp.toPx(), cy + 7.5.dp.toPx())
                            lineTo(cx + 10.5.dp.toPx(), cy - 7.0.dp.toPx())
                        }
                        val pm = PathMeasure().apply { setPath(checkFull, false) }
                        val partial = Path()
                        pm.getSegment(0f, pm.length * ck.coerceIn(0f, 1f), partial, true)
                        drawPath(
                            path = partial,
                            color = accent,
                            style = Stroke(
                                width = 2.8.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Phase 4: Clean Editorial Confirmation Headline + Subtitle
            val tp = textProgress.value
            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = tp
                    translationY = (1f - tp) * 14f
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = event.kind.headline,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                    ),
                    color = headlineColor,
                    textAlign = TextAlign.Center,
                )
                if (event.subtitle.isNotBlank()) {
                    Text(
                        text = event.subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                        color = subtitleColor,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
