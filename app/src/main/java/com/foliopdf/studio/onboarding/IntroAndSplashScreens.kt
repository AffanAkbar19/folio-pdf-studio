package com.foliopdf.studio.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foliopdf.core.designsystem.components.FolioTextButton
import com.foliopdf.core.designsystem.components.folioBouncyClick
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.pow

data class OnboardingProfileData(
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = "",
    val organization: String = "",
)

val FOLIO_TERMS_SECTIONS: List<Pair<String, String>> = listOf(
    "1. License & Scope of Use" to
        "Folio Document Studio is licensed to you by Creatrix Technologies for personal, academic, and commercial document viewing, editing, signing, and conversion on Android devices.",
    "2. On-Device Privacy & Local Processing" to
        "Your PDF, Word, Excel, PowerPoint, and image files remain stored privately on your device. Rendering, markup, text recognition, compression, encryption, and Vault Locking run locally without uploading your documents to Creatrix Technologies servers.",
    "3. On-Demand Permissions" to
        "Folio never forces unnecessary permissions on startup. Camera access is requested only when scanning documents, microphone access only when recording voice notes, and photo or storage access only when you pick a profile picture or browse files.",
    "4. File Vault Lock & Recovery" to
        "Documents locked in Folio Vault are encrypted on-device with AES-256 backed by Android Keystore and PBKDF2 password hashing. You can unlock or recover files offline using your Recovery Key, Biometrics, or Personal Security Question.",
    "5. Folio AI & Future Services" to
        "Folio AI (by Creatrix Technologies) is evolving toward release 2.0. Optional cloud AI providers require your explicit configuration and API key.",
    "6. Intellectual Property & Liability" to
        "All Folio branding, vector iconography, and interface software remain the property of Creatrix Technologies. Always retain backups of critical archival files before applying irreversible operations such as permanent redaction.",
)

@Composable
fun FolioTermsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FolioTheme.colors.surface,
        title = {
            Column {
                Text("Terms & Privacy", style = MaterialTheme.typography.titleLarge, color = FolioTheme.colors.inkPrimary)
                Text("Folio by Creatrix Technologies", style = MaterialTheme.typography.labelMedium, color = FolioTheme.colors.accent)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FOLIO_TERMS_SECTIONS.forEach { (heading, body) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(heading, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = FolioTheme.colors.inkPrimary)
                        Text(body, style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                    }
                }
            }
        },
        confirmButton = { FolioTextButton(text = "Close", color = FolioTheme.colors.accent, onClick = onDismiss) },
    )
}

/**
 * Gallery-Grade Minimal Launch Screen (Apple "hello"-inspired, unmistakably unique to Folio):
 * - Pure deep obsidian (#07080A) in Dark Mode or crisp alabaster (#FAFAFC) in Light Mode
 * - Continuous flowing calligraphic stroke-trim vector wordmark ("Folio") via PathMeasure (~1.1s)
 * - Water-Drop Full Stop (".") physics pop: gravity fall -> liquid squash-and-stretch spring
 *   + 2 ultra-delicate translucent glass ripple rings + single ultra-light haptic landing tap
 * - Whisper-quiet "Ready, [Name]" under wordmark (if saved) + understated bottom "by Creatrix Technologies"
 * - Snappy ~2.0s total duration, tap-to-skip anywhere, smooth crossfade dissolve into Home
 */
@Composable
fun FolioOpeningSplash(
    userName: String = "",
    onFinished: () -> Unit,
) {
    val haptics = rememberFolioHaptics()
    val isDark = FolioTheme.colors.isDark
    val canvasBg = if (isDark) Color(0xFF07080A) else Color(0xFFFAFAFC)
    val inkPrimary = if (isDark) Color(0xFFF5F6F8) else Color(0xFF111318)
    val inkMuted = if (isDark) Color(0xFF8E93A0) else Color(0xFF6B7280)
    val accentColor = FolioTheme.colors.accent

    val strokeProgress = remember { Animatable(0f) }
    val dropFall = remember { Animatable(0f) }
    val dropScaleX = remember { Animatable(0.84f) }
    val dropScaleY = remember { Animatable(1.26f) }
    val ripple1 = remember { Animatable(0f) }
    val ripple2 = remember { Animatable(0f) }
    val footerAlpha = remember { Animatable(0f) }
    var dropVisible by remember { mutableStateOf(false) }
    var skippedOrDone by remember { mutableStateOf(false) }

    val firstName = remember(userName) {
        userName.trim().substringBefore(' ').takeIf { it.isNotBlank() }
    }

    fun finishOnce() {
        if (!skippedOrDone) {
            skippedOrDone = true
            onFinished()
        }
    }

    LaunchedEffect(Unit) {
        delay(90)
        strokeProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 1080,
                easing = CubicBezierEasing(0.28f, 0.08f, 0.22f, 1.0f),
            ),
        )

        dropVisible = true
        dropFall.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 165,
                easing = CubicBezierEasing(0.55f, 0.02f, 0.85f, 0.25f),
            ),
        )

        if (!skippedOrDone) haptics.selection()
        dropScaleX.snapTo(1.42f)
        dropScaleY.snapTo(0.62f)
        launch {
            dropScaleX.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
            )
        }
        launch {
            dropScaleY.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
            )
        }
        launch {
            ripple1.animateTo(1f, tween(560, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)))
        }
        launch {
            delay(95)
            ripple2.animateTo(1f, tween(520, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)))
        }

        delay(120)
        launch { footerAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }

        delay(560)
        finishOnce()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { finishOnce() },
            ),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FolioKineticWordmarkCanvas(
                strokeProgress = strokeProgress.value,
                dropVisible = dropVisible,
                dropFall = dropFall.value,
                dropScaleX = dropScaleX.value,
                dropScaleY = dropScaleY.value,
                ripple1 = ripple1.value,
                ripple2 = ripple2.value,
                inkColor = inkPrimary,
                accentColor = accentColor,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth(0.76f)
                    .height(112.dp),
            )

            if (firstName != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Ready, $firstName",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = 0.2.sp,
                    ),
                    color = inkMuted.copy(alpha = 0.78f * footerAlpha.value),
                    textAlign = TextAlign.Center,
                )
            }
        }

        Text(
            text = "by Creatrix Technologies",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 1.6.sp,
            ),
            color = inkMuted.copy(alpha = 0.68f * footerAlpha.value),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
        )
    }
}

/**
 * Bespoke Calligraphic Vector Wordmark ("Folio.") rendered via PathMeasure stroke-trim +
 * custom Water-Drop Full Stop physics with liquid squash-and-stretch and dual glass ripples.
 */
@Composable
internal fun FolioKineticWordmarkCanvas(
    strokeProgress: Float,
    dropVisible: Boolean,
    dropFall: Float,
    dropScaleX: Float,
    dropScaleY: Float,
    ripple1: Float,
    ripple2: Float,
    inkColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val glyphPaths = remember {
        val fTop = Path().apply {
            moveTo(36f, 36f)
            cubicTo(46f, 23f, 70f, 20f, 108f, 22f)
        }
        val fStem = Path().apply {
            moveTo(64f, 24f)
            cubicTo(59f, 52f, 53f, 78f, 48f, 99f)
            cubicTo(46f, 104f, 40f, 106f, 35f, 102f)
        }
        val fMid = Path().apply {
            moveTo(47f, 61f)
            cubicTo(61f, 60f, 75f, 59f, 89f, 58f)
        }
        val oliRibbon = Path().apply {
            moveTo(140f, 64f)
            cubicTo(130f, 52f, 104f, 55f, 101f, 77f)
            cubicTo(98f, 99f, 125f, 104f, 139f, 89f)
            cubicTo(147f, 80f, 146f, 68f, 140f, 64f)
            cubicTo(148f, 69f, 162f, 66f, 174f, 51f)
            cubicTo(186f, 36f, 194f, 23f, 189f, 18f)
            cubicTo(184f, 14f, 175f, 19f, 171f, 34f)
            cubicTo(165f, 55f, 160f, 80f, 163f, 93f)
            cubicTo(165f, 101f, 180f, 101f, 193f, 86f)
            cubicTo(201f, 76f, 208f, 65f, 211f, 58f)
            cubicTo(208f, 72f, 204f, 86f, 207f, 94f)
            cubicTo(210f, 101f, 224f, 100f, 236f, 86f)
        }
        val finalO = Path().apply {
            moveTo(288f, 64f)
            cubicTo(278f, 52f, 252f, 55f, 249f, 77f)
            cubicTo(246f, 99f, 273f, 104f, 287f, 89f)
            cubicTo(295f, 80f, 295f, 67f, 288f, 64f)
            cubicTo(292f, 69f, 297f, 71f, 302f, 68f)
        }

        val paths = listOf(fTop, fStem, fMid, oliRibbon, finalO)
        val measures = paths.map { p -> PathMeasure().apply { setPath(p, false) } }
        val lengths = measures.map { it.length }
        val total = lengths.sum().coerceAtLeast(1f)
        Triple(measures, lengths, total)
    }

    val drawSegment = remember { Path() }

    Canvas(modifier = modifier) {
        val artW = 360f
        val artH = 140f
        val scale = minOf(size.width / artW, size.height / artH)
        val dx = (size.width - artW * scale) / 2f
        val dy = (size.height - artH * scale) / 2f

        val (measures, lengths, totalLen) = glyphPaths
        val strokeStyle = Stroke(
            width = 6.9f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )

        withTransform({
            translate(left = dx, top = dy)
            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
        }) {
            var remaining = totalLen * strokeProgress.coerceIn(0f, 1f)
            for (i in measures.indices) {
                if (remaining <= 0.1f) break
                val segLen = lengths[i]
                val targetLen = remaining.coerceAtMost(segLen)
                drawSegment.reset()
                measures[i].getSegment(0f, targetLen, drawSegment, true)
                drawPath(path = drawSegment, color = inkColor, style = strokeStyle)
                remaining -= segLen
            }

            val iDotT = ((strokeProgress - 0.68f) / 0.10f).coerceIn(0f, 1f)
            if (iDotT > 0f) {
                val easeDot = 1f - (1f - iDotT).pow(3)
                drawCircle(
                    color = inkColor.copy(alpha = easeDot),
                    radius = 4.3f * (0.4f + 0.6f * easeDot),
                    center = Offset(215.5f, 38.5f - (1f - easeDot) * 4f),
                )
            }

            if (dropVisible) {
                val restX = 317.5f
                val restY = 93.2f
                val baseRadius = 6.1f
                val baselineBottomY = restY + baseRadius

                if (ripple1 > 0f && ripple1 < 1f) {
                    val r1 = baseRadius * (1.15f + 5.2f * ripple1)
                    val a1 = ((1f - ripple1).pow(1.6f) * 0.36f).coerceIn(0f, 0.36f)
                    val sw1 = (1.8f * (1f - ripple1 * 0.72f)).coerceAtLeast(0.4f)
                    drawCircle(
                        color = accentColor.copy(alpha = a1),
                        radius = r1,
                        center = Offset(restX, restY),
                        style = Stroke(width = sw1),
                    )
                }
                if (ripple2 > 0f && ripple2 < 1f) {
                    val r2 = baseRadius * (1.15f + 3.6f * ripple2)
                    val a2 = ((1f - ripple2).pow(1.5f) * 0.24f).coerceIn(0f, 0.24f)
                    val sw2 = (1.3f * (1f - ripple2 * 0.7f)).coerceAtLeast(0.35f)
                    drawCircle(
                        color = accentColor.copy(alpha = a2),
                        radius = r2,
                        center = Offset(restX, restY),
                        style = Stroke(width = sw2),
                    )
                }

                val fallAlpha = (dropFall / 0.32f).coerceIn(0f, 1f)
                val currentCenterY = restY - (1f - dropFall) * 38f
                val pivotY = if (dropFall >= 0.99f) baselineBottomY else currentCenterY

                withTransform({
                    scale(
                        scaleX = dropScaleX,
                        scaleY = dropScaleY,
                        pivot = Offset(restX, pivotY),
                    )
                }) {
                    drawCircle(
                        color = accentColor.copy(alpha = fallAlpha),
                        radius = baseRadius,
                        center = Offset(restX, currentCenterY),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.32f * fallAlpha),
                        radius = baseRadius * 0.26f,
                        center = Offset(restX - baseRadius * 0.28f, currentCenterY - baseRadius * 0.28f),
                    )
                }
            }
        }
    }
}

// =========================================================================
// NEW FLAGSHIP ONBOARDING FLOW:
// Step 1: Personalize Folio (Live Light/Dark Theme Picker + Strict Name Validation)
// Step 2: Glossy Calligraphic Animated Welcome ("Welcome, [Name]") in Chosen Theme
// =========================================================================

private enum class OnboardingStage {
    PERSONALIZE,
    GLOSSY_WELCOME,
}

@Composable
fun FolioIntroScreen(
    initialProfile: OnboardingProfileData = OnboardingProfileData(),
    selectedThemeMode: String = "SYSTEM",
    onSelectThemeMode: (String) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") customGreetingHour: Int = -1,
    onFinish: (OnboardingProfileData) -> Unit,
) {
    var stage by remember { mutableStateOf(OnboardingStage.PERSONALIZE) }
    var completedProfile by remember { mutableStateOf(initialProfile) }

    AnimatedContent(
        targetState = stage,
        transitionSpec = {
            fadeIn(tween(360, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(tween(240, easing = FastOutSlowInEasing))
        },
        label = "flagship_onboarding_stage",
    ) { currentStage ->
        when (currentStage) {
            OnboardingStage.PERSONALIZE -> {
                PersonalizeFolioStep(
                    initialName = completedProfile.fullName,
                    selectedThemeMode = selectedThemeMode,
                    onSelectThemeMode = onSelectThemeMode,
                    onContinue = { validatedName ->
                        completedProfile = completedProfile.copy(fullName = validatedName)
                        stage = OnboardingStage.GLOSSY_WELCOME
                    },
                )
            }

            OnboardingStage.GLOSSY_WELCOME -> {
                GlossyCalligraphicWelcomeScreen(
                    userName = completedProfile.fullName,
                    onFinished = { onFinish(completedProfile) },
                )
            }
        }
    }
}

/**
 * Step 1: Serene, Apple/Anthropic-Craft Setup Screen:
 * 1) Live Light & Dark visual appearance preview cards that immediately crossfade & persist globally
 * 2) Strict letter-only name input (blocks digits, emojis, symbols with subtle shake + calm hint)
 * 3) High-contrast Continue pill that smoothly activates once a valid name is entered
 */
@Composable
private fun PersonalizeFolioStep(
    initialName: String,
    selectedThemeMode: String,
    onSelectThemeMode: (String) -> Unit,
    onContinue: (String) -> Unit,
) {
    val haptics = rememberFolioHaptics()
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val isDark = FolioTheme.colors.isDark

    // Ensure concrete Light/Dark persistence when user taps Continue even if previously SYSTEM
    val isLightSelected = when (selectedThemeMode) {
        "LIGHT" -> true
        "DARK", "AMOLED" -> false
        else -> !isDark
    }

    var nameInput by remember { mutableStateOf(FolioNameValidator.filterLiveInput(initialName).cleaned) }
    var invalidHint by remember { mutableStateOf<String?>(null) }
    var showTermsDialog by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }

    val isNameValid = remember(nameInput) { FolioNameValidator.isValid(nameInput) }

    val canvasBg = if (isDark) Color(0xFF07080A) else Color(0xFFFAFAFC)
    val surfaceBg = if (isDark) Color(0xFF14161B) else Color(0xFFFFFFFF)
    val inkPrimary = if (isDark) Color(0xFFF5F6F8) else Color(0xFF111318)
    val inkSecondary = if (isDark) Color(0xFF8E93A0) else Color(0xFF6B7280)
    val inkTertiary = if (isDark) Color(0xFF5D6270) else Color(0xFF9CA3AF)
    val accent = FolioTheme.colors.accent

    fun triggerGentleShake(message: String) {
        invalidHint = message
        haptics.reorder()
        scope.launch {
            shakeOffset.snapTo(0f)
            listOf(-12f, 12f, -8f, 8f, -4f, 0f).forEach { target ->
                shakeOffset.animateTo(target, tween(42, easing = LinearEasing))
            }
        }
    }

    fun submitIfValid() {
        val normalized = FolioNameValidator.normalizeForSubmission(nameInput)
        if (normalized.isEmpty()) {
            triggerGentleShake("Please enter your name")
            return
        }
        keyboard?.hide()
        // Explicitly lock in the chosen Light or Dark mode globally across Welcome & the entire app
        onSelectThemeMode(if (isLightSelected) "LIGHT" else "DARK")
        haptics.confirm()
        onContinue(normalized)
    }

    val ctaBg by animateColorAsState(
        targetValue = when {
            isNameValid && isDark -> Color(0xFFFFFFFF)
            isNameValid && !isDark -> Color(0xFF111216)
            isDark -> Color(0xFF1B1E26)
            else -> Color(0xFFE7E9EF)
        },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "onb_cta_bg",
    )
    val ctaFg by animateColorAsState(
        targetValue = when {
            isNameValid && isDark -> Color(0xFF0B0C0E)
            isNameValid && !isDark -> Color(0xFFFFFFFF)
            else -> inkTertiary
        },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "onb_cta_fg",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                // Restrained Editorial Header
                Column(
                    modifier = Modifier.padding(top = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "FOLIO",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 2.4.sp,
                        ),
                        color = inkTertiary,
                    )
                    Text(
                        text = "Make it yours",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 30.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.7).sp,
                        ),
                        color = inkPrimary,
                    )
                }

                // 1. Live Appearance Picker (Light vs. Dark miniature app chrome previews)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = inkSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ThemePreviewChoiceCard(
                            label = "Light",
                            isDarkPreview = false,
                            selected = isLightSelected,
                            accentColor = accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.selection()
                                onSelectThemeMode("LIGHT")
                            },
                        )
                        ThemePreviewChoiceCard(
                            label = "Dark",
                            isDarkPreview = true,
                            selected = !isLightSelected,
                            accentColor = accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.selection()
                                onSelectThemeMode("DARK")
                            },
                        )
                    }
                }

                // 2. Strict Letter-Only Name Input ("What should we call you?")
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "What should we call you?",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = inkSecondary,
                    )
                    val borderCol by animateColorAsState(
                        targetValue = when {
                            invalidHint != null -> FolioTheme.colors.destructive
                            isNameValid -> accent.copy(alpha = 0.72f)
                            else -> FolioTheme.colors.hairline
                        },
                        animationSpec = tween(180),
                        label = "name_border",
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .graphicsLayer { translationX = shakeOffset.value }
                            .clip(RoundedCornerShape(16.dp))
                            .background(surfaceBg)
                            .border(1.25.dp, borderCol, RoundedCornerShape(16.dp))
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (nameInput.isEmpty()) {
                            Text(
                                text = "Your first name",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                                color = inkTertiary,
                            )
                        }
                        BasicTextField(
                            value = nameInput,
                            onValueChange = { raw ->
                                val res = FolioNameValidator.filterLiveInput(raw)
                                nameInput = res.cleaned
                                if (res.rejectedInvalidChars) {
                                    triggerGentleShake(FolioNameValidator.INVALID_HINT)
                                } else {
                                    invalidHint = null
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
                                color = inkPrimary,
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitIfValid() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Calm inline hint when invalid characters are attempted
                    Box(modifier = Modifier.height(20.dp)) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = invalidHint != null,
                            enter = fadeIn(tween(160)) + slideInVertically { -it / 2 },
                            exit = fadeOut(tween(140)),
                        ) {
                            Text(
                                text = invalidHint.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = FolioTheme.colors.destructive,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                }
            }

            // 3. Sleek High-Contrast Continue Pill + Subtle Terms Link
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(ctaBg)
                        .then(
                            if (isNameValid) {
                                Modifier.folioBouncyClick(pressedScale = 0.97f) { submitIfValid() }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Continue",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = ctaFg,
                    )
                }

                Text(
                    text = "By continuing, you agree to Folio's Terms & Privacy",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        textDecoration = TextDecoration.Underline,
                    ),
                    color = inkTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showTermsDialog = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }

    if (showTermsDialog) {
        FolioTermsDialog(onDismiss = { showTermsDialog = false })
    }
}

@Composable
private fun ThemePreviewChoiceCard(
    label: String,
    isDarkPreview: Boolean,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val frameBg = if (isDarkPreview) Color(0xFF0B0C0E) else Color(0xFFF3F4F7)
    val cardBg = if (isDarkPreview) Color(0xFF171920) else Color(0xFFFFFFFF)
    val linePrimary = if (isDarkPreview) Color(0xFFE5E8F0) else Color(0xFF14161A)
    val lineMuted = if (isDarkPreview) Color(0xFF3E4454) else Color(0xFFD4D8E2)
    val dotAccent = if (isDarkPreview) Color(0xFF4F8CFF) else Color(0xFF1A56DB)

    val borderCol by animateColorAsState(
        targetValue = if (selected) accentColor else FolioTheme.colors.hairline,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "theme_card_border",
    )

    Column(
        modifier = modifier
            .shadow(
                elevation = if (selected && !FolioTheme.colors.isDark) 6.dp else 0.dp,
                shape = RoundedCornerShape(18.dp),
                ambientColor = Color.Black.copy(alpha = 0.06f),
                spotColor = Color.Black.copy(alpha = 0.06f),
            )
            .clip(RoundedCornerShape(18.dp))
            .background(FolioTheme.colors.surface)
            .border(if (selected) 2.dp else 1.dp, borderCol, RoundedCornerShape(18.dp))
            .folioBouncyClick(pressedScale = 0.96f, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Miniature App Chrome Preview
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(frameBg)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.width(42.dp).height(6.dp).clip(CircleShape).background(linePrimary))
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotAccent))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(cardBg)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(modifier = Modifier.fillMaxWidth(0.68f).height(4.dp).clip(CircleShape).background(lineMuted))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(cardBg)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(modifier = Modifier.fillMaxWidth(0.50f).height(4.dp).clip(CircleShape).background(lineMuted))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = FolioTheme.colors.inkPrimary,
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) accentColor else Color.Transparent)
                    .border(
                        width = if (selected) 0.dp else 1.25.dp,
                        color = if (selected) Color.Transparent else FolioTheme.colors.inkTertiary.copy(alpha = 0.5f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

/**
 * Step 2: Glossy Liquid-Sheen Calligraphic Welcome Screen ("Welcome, [Name]"):
 * - Strictly honors the exact Light or Dark theme just selected by the user
 * - Distinct original editorial calligraphic stroke wordmark for "Welcome," (~1.2s)
 * - Followed after a poetic 200ms beat by silky left-to-right calligraphic reveal of "[User's Name]" (~1.1s)
 * - Refined liquid-glass metallic specular sheen sweep across both lines
 * - Graceful ~3.1s total duration (tap-to-skip unlocked after 1.5s), whisper-light haptic flourish
 */
@Composable
private fun GlossyCalligraphicWelcomeScreen(
    userName: String,
    onFinished: () -> Unit,
) {
    val haptics = rememberFolioHaptics()
    val isDark = FolioTheme.colors.isDark
    val canvasBg = if (isDark) Color(0xFF07080A) else Color(0xFFFAFAFC)
    val inkMuted = if (isDark) Color(0xFF8E93A0) else Color(0xFF6B7280)

    val cleanName = remember(userName) { FolioNameValidator.normalizeForSubmission(userName).ifBlank { "Friend" } }

    val welcomeStroke = remember { Animatable(0f) }
    val nameReveal = remember { Animatable(0f) }
    val nameScale = remember { Animatable(0.95f) }
    val sheenPhase = remember { Animatable(-0.6f) }
    val footerAlpha = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    var canTapSkip by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }

    fun finishOnce() {
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    LaunchedEffect(Unit) {
        delay(120)
        // 1. Write "Welcome," stroke-by-stroke with fluid variable velocity (~1.2s)
        welcomeStroke.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 1200,
                easing = CubicBezierEasing(0.30f, 0.05f, 0.22f, 1.0f),
            ),
        )
        // Poetic beat (~200ms)
        delay(200)
        canTapSkip = true

        // 2. Gracefully write/reveal "[User's Name]" + glide glossy liquid-glass sheen across both!
        launch {
            nameReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 1050,
                    easing = CubicBezierEasing(0.24f, 0.06f, 0.20f, 1.0f),
                ),
            )
        }
        launch {
            nameScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
            )
        }
        launch {
            delay(180)
            sheenPhase.animateTo(
                targetValue = 1.65f,
                animationSpec = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            )
        }
        launch {
            delay(420)
            footerAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }

        delay(980)
        if (!finished) haptics.selection()
        delay(620)
        exitAlpha.animateTo(0f, tween(340, easing = FastOutSlowInEasing))
        finishOnce()
    }

    // Refined liquid-glass / chrome metallic sheen brush synchronized across Welcome + Name
    val sheenProgress = sheenPhase.value
    val nameTextBrush = remember(sheenProgress, isDark) {
        val center = sheenProgress * 620f
        if (isDark) {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFA7B0C4),
                    Color(0xFFE6ECFA),
                    Color(0xFFFFFFFF),
                    Color(0xFFD4DDF2),
                    Color(0xFFA7B0C4),
                ),
                start = Offset(center - 240f, 0f),
                end = Offset(center + 240f, 120f),
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF111318),
                    Color(0xFF28489C),
                    Color(0xFF6B94F7),
                    Color(0xFF1E2942),
                    Color(0xFF111318),
                ),
                start = Offset(center - 240f, 0f),
                end = Offset(center + 240f, 120f),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .graphicsLayer { alpha = exitAlpha.value }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (canTapSkip) finishOnce() },
            ),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Line 1: Original Flowing Editorial Script "Welcome," drawn stroke-by-stroke with glossy sheen
            GlossyWelcomeScriptCanvas(
                progress = welcomeStroke.value,
                sheenPhase = sheenProgress,
                isDark = isDark,
                modifier = Modifier
                    .widthIn(max = 350.dp)
                    .fillMaxWidth(0.84f)
                    .height(102.dp),
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Line 2: Silky left-to-right calligraphic reveal of "[User's Name]" with matching liquid sheen
            val revealFrac = nameReveal.value
            val dynamicFontSp = when {
                cleanName.length <= 10 -> 44.sp
                cleanName.length <= 16 -> 36.sp
                else -> 30.sp
            }
            Text(
                text = cleanName,
                style = TextStyle(
                    brush = nameTextBrush,
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Medium,
                    fontSize = dynamicFontSp,
                    lineHeight = (dynamicFontSp.value + 8f).sp,
                    letterSpacing = (-0.5).sp,
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier
                    .graphicsLayer {
                        alpha = (revealFrac / 0.18f).coerceIn(0f, 1f)
                        scaleX = nameScale.value
                        scaleY = nameScale.value
                    }
                    .drawWithContent {
                        val clipRight = size.width * revealFrac.coerceIn(0f, 1f)
                        if (clipRight > 0.5f) {
                            clipRect(right = clipRight) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    },
            )
        }

        Text(
            text = "by Creatrix Technologies",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 1.6.sp,
            ),
            color = inkMuted.copy(alpha = 0.65f * footerAlpha.value),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
        )
    }
}

/**
 * Bespoke Editorial Script Stroke Path for "Welcome," — distinct airy rhythm and geometry
 * from Apple's "hello", rendered with an animated liquid-glass metallic sheen gradient.
 */
@Composable
private fun GlossyWelcomeScriptCanvas(
    progress: Float,
    sheenPhase: Float,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val pathsData = remember {
        // 480x130 artboard: flowing modern editorial script "Welcome,"
        val capitalW = Path().apply {
            moveTo(26f, 28f)
            cubicTo(34f, 54f, 44f, 88f, 52f, 96f)
            cubicTo(60f, 82f, 70f, 48f, 78f, 38f)
            cubicTo(84f, 54f, 92f, 88f, 102f, 96f)
            cubicTo(114f, 80f, 126f, 42f, 134f, 22f)
            cubicTo(137f, 15f, 145f, 15f, 146f, 22f)
        }

        val elRibbon = Path().apply {
            // 'e' open loop
            moveTo(132f, 80f)
            cubicTo(148f, 76f, 166f, 66f, 164f, 58f)
            cubicTo(162f, 51f, 146f, 54f, 142f, 70f)
            cubicTo(138f, 88f, 156f, 98f, 174f, 84f)
            // High slender 'l' loop
            cubicTo(190f, 70f, 206f, 34f, 203f, 20f)
            cubicTo(200f, 12f, 190f, 18f, 186f, 34f)
            cubicTo(181f, 56f, 178f, 82f, 184f, 92f)
            cubicTo(189f, 98f, 202f, 96f, 214f, 84f)
        }

        val cGlyph = Path().apply {
            moveTo(248f, 62f)
            cubicTo(240f, 52f, 218f, 56f, 216f, 76f)
            cubicTo(214f, 96f, 236f, 100f, 252f, 86f)
        }

        val oGlyph = Path().apply {
            moveTo(294f, 64f)
            cubicTo(284f, 52f, 260f, 56f, 258f, 76f)
            cubicTo(256f, 96f, 282f, 100f, 294f, 86f)
            cubicTo(302f, 76f, 300f, 66f, 294f, 64f)
            cubicTo(302f, 68f, 310f, 68f, 318f, 62f)
        }

        val meRibbon = Path().apply {
            // Flowing three-arch 'm'
            moveTo(318f, 62f)
            cubicTo(316f, 76f, 314f, 88f, 314f, 94f)
            cubicTo(318f, 76f, 326f, 56f, 336f, 56f)
            cubicTo(344f, 56f, 344f, 76f, 342f, 94f)
            cubicTo(348f, 76f, 356f, 56f, 366f, 56f)
            cubicTo(374f, 56f, 372f, 80f, 376f, 92f)
            cubicTo(380f, 98f, 392f, 94f, 404f, 82f)
            // Final 'e' with graceful trailing lift
            cubicTo(416f, 76f, 430f, 66f, 428f, 58f)
            cubicTo(426f, 51f, 410f, 55f, 406f, 72f)
            cubicTo(402f, 90f, 422f, 98f, 442f, 84f)
        }

        val commaFlick = Path().apply {
            moveTo(454f, 90f)
            cubicTo(456f, 96f, 452f, 104f, 446f, 108f)
        }

        val all = listOf(capitalW, elRibbon, cGlyph, oGlyph, meRibbon, commaFlick)
        val measures = all.map { PathMeasure().apply { setPath(it, false) } }
        val lengths = measures.map { it.length }
        Triple(measures, lengths, lengths.sum().coerceAtLeast(1f))
    }

    val segPath = remember { Path() }

    Canvas(modifier = modifier) {
        val artW = 480f
        val artH = 130f
        val scale = minOf(size.width / artW, size.height / artH)
        val dx = (size.width - artW * scale) / 2f
        val dy = (size.height - artH * scale) / 2f

        val (measures, lengths, totalLen) = pathsData
        val sheenCenterX = sheenPhase * artW
        val glossyBrush = if (isDark) {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFA7B0C4),
                    Color(0xFFE6ECFA),
                    Color(0xFFFFFFFF),
                    Color(0xFFD4DDF2),
                    Color(0xFFA7B0C4),
                ),
                start = Offset(sheenCenterX - 140f, 0f),
                end = Offset(sheenCenterX + 140f, artH),
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF111318),
                    Color(0xFF28489C),
                    Color(0xFF6B94F7),
                    Color(0xFF1E2942),
                    Color(0xFF111318),
                ),
                start = Offset(sheenCenterX - 140f, 0f),
                end = Offset(sheenCenterX + 140f, artH),
            )
        }

        val strokeStyle = Stroke(
            width = 5.4f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )

        withTransform({
            translate(left = dx, top = dy)
            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
        }) {
            var remaining = totalLen * progress.coerceIn(0f, 1f)
            for (i in measures.indices) {
                if (remaining <= 0.1f) break
                val segLen = lengths[i]
                val targetLen = remaining.coerceAtMost(segLen)
                segPath.reset()
                measures[i].getSegment(0f, targetLen, segPath, true)
                drawPath(path = segPath, brush = glossyBrush, style = strokeStyle)
                remaining -= segLen
            }
        }
    }
}

fun extractInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> ""
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts.first().first()}${parts.last().first()}".uppercase()
    }
}
