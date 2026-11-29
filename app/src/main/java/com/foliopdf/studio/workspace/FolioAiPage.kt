package com.foliopdf.studio.workspace

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foliopdf.core.designsystem.components.folioBouncyClick
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private class LivingParticle(
    val layer: Int,          // 0 = Far Field, 1 = Midground, 2 = Foreground
    val homeNormX: Float,    // -1..1 organic home coordinate
    val homeNormY: Float,    // -1..1 organic home coordinate
    val depth: Float,        // Perspective depth factor
    val parallaxMult: Float, // Tilt & flow velocity multiplier by layer
    val phase: Float,        // Unique flow phase offset
    val freqX: Float,
    val freqY: Float,
    val baseRadiusDp: Float,
    val isFocal: Boolean,    // Restrained cobalt focal light nodes
    var dispX: Float = 0f,   // Live vortex/repulsion displacement (px)
    var dispY: Float = 0f,
    var velX: Float = 0f,    // Live fluid spring velocity
    var velY: Float = 0f,
    var energy: Float = 0f,  // 0..1 combined touch + travelling pulse excitation
    var screenX: Float = 0f, // Cached screen coordinate for constellation links
    var screenY: Float = 0f,
)

private class MagneticRipple(
    val originX: Float,
    val originY: Float,
    var progress: Float = 0f, // 0..1 expanding wave
)

/**
 * Folio AI — Elevated Google Antigravity-Inspired Minimal Graphic Experience.
 *
 * - Full-bleed pure canvas (#FFFFFF Light / #08090C Dark), zero wrapper cards, zero AI-slop badges
 * - 3-layer 3D-projected living kinetic particle simulation at 60/120fps:
 *   * Far Field, Midground, and Foreground depth planes with differentiated scale & tilt parallax
 *   * Organic curl-flow currents with periodic convergence into a serene luminous horizon wave
 *   * Architectural pearl/silver & restrained cobalt travelling light-wave pulses
 *   * Silky touch antigravity vortex + expanding magnetic ripple + critically damped equilibrium
 * - Razor-clean editorial typography & persistent monochrome pill CTA
 */
@Composable
fun FolioAiComingSoonPage(
    isSubscribed: Boolean,
    onToggleNotify: (Boolean) -> Unit,
) {
    val haptics = rememberFolioHaptics()
    val isDark = FolioTheme.colors.isDark
    val cfg = LocalConfiguration.current
    val isLandscapeWide = cfg.screenWidthDp > cfg.screenHeightDp && cfg.screenWidthDp >= 600

    val canvasBg = if (isDark) Color(0xFF08090C) else Color(0xFFFFFFFF)
    val inkPrimary = if (isDark) Color(0xFFF5F6F8) else Color(0xFF111216)
    val inkSecondary = if (isDark) Color(0xFF8E93A0) else Color(0xFF6B7280)
    val inkTertiary = if (isDark) Color(0xFF5D6270) else Color(0xFF9CA3AF)
    val cobaltAccent = if (isDark) Color(0xFF4F8CFF) else Color(0xFF1A56DB)

    val pillBg by animateColorAsState(
        targetValue = when {
            isSubscribed && isDark -> Color(0xFF181C24)
            isSubscribed && !isDark -> Color(0xFFF1F3F6)
            isDark -> Color(0xFFFFFFFF)
            else -> Color(0xFF111216)
        },
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
        label = "ai_cta_bg",
    )
    val pillFg by animateColorAsState(
        targetValue = when {
            isSubscribed -> cobaltAccent
            isDark -> Color(0xFF0B0C0E)
            else -> Color(0xFFFFFFFF)
        },
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
        label = "ai_cta_fg",
    )

    val editorialBlock: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod.padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Folio AI",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.8).sp,
                    ),
                    color = inkPrimary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Document intelligence. Arriving in 2.0.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    color = inkSecondary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "Summaries  ·  Table Extraction  ·  Deep Search",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        letterSpacing = 0.15.sp,
                    ),
                    color = inkTertiary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(30.dp))

                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .folioBouncyClick(pressedScale = 0.95f) {
                            val next = !isSubscribed
                            if (next) haptics.confirm() else haptics.selection()
                            onToggleNotify(next)
                        }
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = Spring.StiffnessMediumLow,
                            )
                        )
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = isSubscribed,
                        transitionSpec = {
                            fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                        },
                        label = "ai_cta_label",
                    ) { joined ->
                        Text(
                            text = if (joined) "You're on the list ✓" else "Notify me",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.1.sp,
                            ),
                            color = pillFg,
                            maxLines = 1,
                        )
                    }
                }
            }

            Text(
                text = "Creatrix Technologies",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 1.4.sp,
                ),
                color = inkTertiary.copy(alpha = 0.80f),
                modifier = Modifier.padding(top = 20.dp, bottom = 18.dp),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        if (isLandscapeWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AntigravityLivingField(
                    isDark = isDark,
                    accentColor = cobaltAccent,
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight(),
                )
                editorialBlock(
                    Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .padding(top = 24.dp),
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AntigravityLivingField(
                    isDark = isDark,
                    accentColor = cobaltAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1.08f),
                )
                editorialBlock(
                    Modifier
                        .fillMaxWidth()
                        .weight(0.92f)
                        .padding(top = 4.dp),
                )
            }
        }
    }
}

/**
 * 3-Layer Multi-Depth Living Antigravity Particle & Light-Wave Field (60/120fps VSYNC):
 * - Layer 0 (Far Field, 76 nodes): fine depth dust with gentle drift
 * - Layer 1 (Midground, 92 nodes): organic curl-flow currents + periodic serene horizon wave convergence
 * - Layer 2 (Foreground, 42 nodes): crisp near-field focal nodes + whisper-thin constellation filaments
 * - Real-time touch antigravity vortex + magnetic ripple + subtle gyroscope/gravity tilt parallax
 */
@Composable
private fun AntigravityLivingField(
    isDark: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val particles = remember {
        val list = ArrayList<LivingParticle>(210)
        val golden = 2.3999632f

        fun addLayer(layer: Int, count: Int, spreadX: Float, spreadY: Float, parallax: Float, rMin: Float, rMax: Float) {
            for (i in 0 until count) {
                val t = (i + 0.5f) / count.toFloat()
                val rad = sqrt(t)
                val theta = i * golden + layer * 1.13f
                val nx = cos(theta) * rad * spreadX
                val ny = sin(theta) * rad * spreadY
                val localDepth = when (layer) {
                    0 -> 0.28f + 0.22f * (0.5f + 0.5f * cos(theta * 0.7f))
                    1 -> 0.54f + 0.26f * (0.5f + 0.5f * sin(rad * 4.1f + theta * 0.4f))
                    else -> 0.82f + 0.18f * (0.5f + 0.5f * cos(rad * 3.2f - theta * 0.5f))
                }
                val isFocal = (layer == 2 && i % 4 == 0) || (layer == 1 && i % 15 == 3)
                val r = if (isFocal) rMax * 1.12f else (rMin + (rMax - rMin) * ((localDepth - 0.25f) / 0.75f).coerceIn(0f, 1f))
                list.add(
                    LivingParticle(
                        layer = layer,
                        homeNormX = nx,
                        homeNormY = ny,
                        depth = localDepth,
                        parallaxMult = parallax,
                        phase = i * 0.37f + layer * 2.1f,
                        freqX = (0.38f + (i % 5) * 0.08f) * (0.75f + layer * 0.22f),
                        freqY = (0.34f + (i % 7) * 0.07f) * (0.75f + layer * 0.22f),
                        baseRadiusDp = r,
                        isFocal = isFocal,
                    )
                )
            }
        }

        // 3 Depth Layers: Far Field (76), Midground (92), Foreground (42)
        addLayer(layer = 0, count = 76, spreadX = 1.02f, spreadY = 0.88f, parallax = 0.36f, rMin = 0.90f, rMax = 1.35f)
        addLayer(layer = 1, count = 92, spreadX = 0.95f, spreadY = 0.78f, parallax = 0.76f, rMin = 1.45f, rMax = 2.15f)
        addLayer(layer = 2, count = 42, spreadX = 0.84f, spreadY = 0.68f, parallax = 1.24f, rMin = 2.10f, rMax = 2.95f)
        list
    }

    val ripples = remember { mutableListOf<MagneticRipple>() }
    var touchPoint by remember { mutableStateOf<Offset?>(null) }
    var prevTouch by remember { mutableStateOf<Offset?>(null) }
    val tiltState = remember { floatArrayOf(0f, 0f) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var elapsedSec by remember { mutableStateOf(0f) }
    var canvasWidthPx by remember { mutableStateOf(0f) }
    var canvasHeightPx by remember { mutableStateOf(0f) }

    // Subtle gyroscope/gravity parallax sensor
    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = if (sm != null && sensor != null) {
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val tx = (-event.values[0] / 9.81f).coerceIn(-1f, 1f)
                    val ty = ((event.values[1] - 4.5f) / 9.81f).coerceIn(-1f, 1f)
                    tiltState[0] = tiltState[0] * 0.91f + tx * 0.09f
                    tiltState[1] = tiltState[1] * 0.91f + ty * 0.09f
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }.also {
                runCatching { sm.registerListener(it, sensor, SensorManager.SENSOR_DELAY_GAME) }
            }
        } else null

        onDispose {
            if (sm != null && listener != null) {
                runCatching { sm.unregisterListener(listener) }
            }
        }
    }

    // 60/120fps VSYNC physics + curl-flow + luminous pulse integrator
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val dt = if (lastNanos == 0L) 0.016f
                else ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                lastNanos = nowNanos
                elapsedSec += dt

                // Advance expanding magnetic touch ripples
                val rIter = ripples.iterator()
                while (rIter.hasNext()) {
                    val rip = rIter.next()
                    rip.progress += dt * 1.15f
                    if (rip.progress >= 1f) rIter.remove()
                }

                val w = canvasWidthPx
                val h = canvasHeightPx
                if (w > 10f && h > 10f) {
                    val cx = w * 0.5f
                    val cy = h * 0.52f
                    val rx = w * 0.45f
                    val ry = h * 0.41f
                    val t = elapsedSec
                    val touch = touchPoint
                    val pTouch = prevTouch
                    val touchVelX = if (touch != null && pTouch != null) (touch.x - pTouch.x) / dt else 0f
                    val touchVelY = if (touch != null && pTouch != null) (touch.y - pTouch.y) / dt else 0f
                    prevTouch = touch

                    val repulseRadius = minOf(w, h) * 0.36f
                    val tiltX = tiltState[0] * 28f
                    val tiltY = tiltState[1] * 22f

                    // Periodic serene convergence toward a luminous horizon wave (~11s breathing cycle)
                    val waveConverge = (0.5f - 0.5f * cos(t * 0.56f)).pow(2.1f) * 0.44f
                    // Travelling architectural diagonal light pulse across the 3D field (~4.8s period)
                    val pulseCoord = ((t * 0.42f) % 2.8f) - 1.4f
                    // Soft radial breathing light ring every ~6.5s
                    val radialPulse = (t * 0.31f) % 1.6f

                    val springK = 20f
                    val damp = exp(-5.4f * dt)

                    for (i in particles.indices) {
                        val p = particles[i]

                        // Smooth harmonic curl-noise fluid current
                        val curlX = cos(p.homeNormY * 2.5f + t * 0.44f + p.layer) * sin(p.homeNormX * 1.9f - t * 0.32f) * 0.095f
                        val curlY = sin(p.homeNormX * 2.3f + t * 0.39f - p.layer) * cos(p.homeNormY * 1.8f + t * 0.28f) * 0.085f
                        val driftX = sin(t * p.freqX + p.phase) * 0.032f
                        val driftY = cos(t * p.freqY + p.phase * 1.13f) * 0.028f

                        val flowNormX = p.homeNormX + curlX + driftX
                        val rawNormY = p.homeNormY + curlY + driftY

                        // Midground & foreground gently breathe into a serene horizon wave then disperse
                        val horizonY = sin(flowNormX * 3.1f + t * 0.85f) * 0.22f + p.layer * 0.04f
                        val convergeWeight = if (p.layer == 0) waveConverge * 0.25f else waveConverge
                        val curNormY = rawNormY * (1f - convergeWeight) + horizonY * convergeWeight

                        val baseX = cx + flowNormX * rx + tiltX * p.parallaxMult
                        val baseY = cy + curNormY * ry + tiltY * p.parallaxMult

                        val curX = baseX + p.dispX
                        val curY = baseY + p.dispY

                        // Ambient travelling energy wave excitation (diagonal + radial)
                        val diagPos = flowNormX * 0.72f + curNormY * 0.68f
                        val diagDist = kotlin.math.abs(diagPos - pulseCoord)
                        val diagGlow = (1f - (diagDist / 0.30f)).coerceIn(0f, 1f).pow(2) * 0.58f
                        val radDist = kotlin.math.abs(hypot(flowNormX, curNormY) - radialPulse)
                        val radGlow = (1f - (radDist / 0.24f)).coerceIn(0f, 1f).pow(2) * 0.36f
                        var targetEnergy = (diagGlow + radGlow + convergeWeight * 0.35f).coerceIn(0f, 0.82f)

                        // Real-time Touch Antigravity Vortex (radial parting + silky fluid swirl!)
                        if (touch != null) {
                            val dx = curX - touch.x
                            val dy = curY - touch.y
                            val dist = hypot(dx, dy)
                            if (dist < repulseRadius) {
                                val norm = 1f - (dist / repulseRadius)
                                val sq = norm * norm
                                val invD = if (dist > 0.5f) 1f / dist else 1f
                                val nx = dx * invD
                                val ny = dy * invD
                                // Radial push + gentle tangential vortex swirl + subtle drag wake
                                val pushForce = sq * 1380f * (0.55f + 0.55f * p.depth)
                                val swirlForce = sq * 460f * p.parallaxMult
                                p.velX += (nx * pushForce - ny * swirlForce + touchVelX.coerceIn(-700f, 700f) * sq * 0.28f) * dt
                                p.velY += (ny * pushForce + nx * swirlForce + touchVelY.coerceIn(-700f, 700f) * sq * 0.28f) * dt
                                targetEnergy = maxOf(targetEnergy, norm.coerceIn(0f, 1f))
                            }
                        }

                        // Harmonic spring restoration toward floating equilibrium
                        p.velX += (-p.dispX * springK) * dt
                        p.velY += (-p.dispY * springK) * dt
                        p.velX *= damp
                        p.velY *= damp
                        p.dispX += p.velX * dt
                        p.dispY += p.velY * dt

                        val eRate = if (targetEnergy > p.energy) 9.5f else 3.2f
                        p.energy += (targetEnergy - p.energy) * (1f - exp(-eRate * dt))

                        p.screenX = baseX + p.dispX
                        p.screenY = baseY + p.dispY
                    }
                }
                frameTick = nowNanos
            }
        }
    }

    val farInk = if (isDark) Color(0xFF3E4454) else Color(0xFFB8C0CE)
    val midInk = if (isDark) Color(0xFF9EA6B8) else Color(0xFF5A6170)
    val nearInk = if (isDark) Color(0xFFEDF1F8) else Color(0xFF14171F)
    val pearlHighlight = if (isDark) Color(0xFFFFFFFF) else Color(0xFF2855C9)

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touchPoint = down.position
                    prevTouch = down.position
                    if (ripples.size < 4) {
                        ripples.add(MagneticRipple(down.position.x, down.position.y))
                    }
                    do {
                        val event = awaitPointerEvent()
                        val active = event.changes.firstOrNull { it.pressed }
                        touchPoint = active?.position
                    } while (active != null)
                    touchPoint = null
                    prevTouch = null
                }
            },
    ) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTick

        val w = size.width
        val h = size.height
        canvasWidthPx = w
        canvasHeightPx = h
        if (w <= 0f || h <= 0f) return@Canvas

        // 1. Subtle expanding magnetic touch ripples
        val maxRippleR = minOf(w, h) * 0.42f
        for (rip in ripples) {
            val eased = 1f - (1f - rip.progress).pow(2.4f)
            val r = maxRippleR * (0.06f + 0.94f * eased)
            val alpha = ((1f - rip.progress).pow(1.8f) * (if (isDark) 0.26f else 0.20f)).coerceIn(0f, 0.28f)
            drawCircle(
                color = accentColor.copy(alpha = alpha),
                radius = r,
                center = Offset(rip.originX, rip.originY),
                style = Stroke(width = (1.6f * density * (1f - rip.progress * 0.65f)).coerceAtLeast(0.5f)),
            )
        }

        // 2. Whisper-thin luminous constellation arcs linking nearby foreground focal nodes
        val linkMaxDist = minOf(w, h) * 0.21f
        val fgStart = 76 + 92 // Foreground layer index start
        for (i in fgStart until particles.size) {
            val a = particles[i]
            if (!a.isFocal && a.energy < 0.35f) continue
            for (j in i + 1 until particles.size) {
                val b = particles[j]
                if (!b.isFocal && b.energy < 0.35f) continue
                val d = hypot(a.screenX - b.screenX, a.screenY - b.screenY)
                if (d < linkMaxDist) {
                    val prox = 1f - (d / linkMaxDist)
                    val linkAlpha = (prox * (0.06f + 0.10f * maxOf(a.energy, b.energy))).coerceIn(0f, 0.16f)
                    drawLine(
                        color = accentColor.copy(alpha = linkAlpha),
                        start = Offset(a.screenX, a.screenY),
                        end = Offset(b.screenX, b.screenY),
                        strokeWidth = 0.75f * density,
                    )
                }
            }
        }

        // 3. Draw 3 Depth Layers cleanly back-to-front (Far -> Mid -> Foreground)
        for (i in particles.indices) {
            val p = particles[i]
            val baseCol = when (p.layer) {
                0 -> farInk
                1 -> midInk
                else -> if (p.isFocal) accentColor else nearInk
            }
            val energizedCol = when {
                p.isFocal -> lerp(accentColor, pearlHighlight, (p.energy * 0.45f).coerceIn(0f, 0.5f))
                p.energy > 0.05f -> lerp(baseCol, accentColor, (p.energy * 0.78f).coerceIn(0f, 0.85f))
                else -> baseCol
            }
            val alpha = when (p.layer) {
                0 -> (0.18f + 0.24f * p.depth + 0.26f * p.energy).coerceIn(0f, 0.68f)
                1 -> (0.32f + 0.38f * p.depth + 0.26f * p.energy).coerceIn(0f, 0.90f)
                else -> (0.58f + 0.34f * p.depth + 0.14f * p.energy).coerceIn(0f, 0.98f)
            }
            val radiusPx = (p.baseRadiusDp * density) * (1f + p.energy * 0.32f)

            // Whisper-soft luminous halo ONLY on energized focal/foreground nodes (never muddy glow)
            if (p.layer == 2 && (p.isFocal || p.energy > 0.45f)) {
                drawCircle(
                    color = accentColor.copy(alpha = (0.10f + 0.14f * p.energy).coerceIn(0f, 0.24f)),
                    radius = radiusPx * 2.35f,
                    center = Offset(p.screenX, p.screenY),
                )
            }

            drawCircle(
                color = energizedCol.copy(alpha = alpha),
                radius = radiusPx,
                center = Offset(p.screenX, p.screenY),
            )
        }
    }
}
