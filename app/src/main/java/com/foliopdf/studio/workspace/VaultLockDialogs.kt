package com.foliopdf.studio.workspace

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.data.repository.DocumentVaultLockRecord
import com.foliopdf.core.data.repository.VaultLockRepository
import com.foliopdf.core.data.repository.VaultVerifyResult
import com.foliopdf.core.designsystem.components.FolioHairlineDivider
import com.foliopdf.core.designsystem.components.FolioPrimaryButton
import com.foliopdf.core.designsystem.components.FolioSecondaryButton
import com.foliopdf.core.designsystem.components.FolioSegmentedControl
import com.foliopdf.core.designsystem.components.FolioSheetHeader
import com.foliopdf.core.designsystem.components.FolioSurfaceCard
import com.foliopdf.core.designsystem.components.FolioTextButton
import com.foliopdf.core.designsystem.components.folioBouncyClick
import com.foliopdf.core.designsystem.theme.FolioMotion
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dynamically enables FLAG_SECURE while any sensitive Vault PIN/Password/Recovery UI is visible,
 * and cleanly releases it when the screen closes.
 */
@Composable
fun SecureScreenPrivacyEffect(enabled: Boolean = true) {
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity, enabled) {
        val window = activity?.window
        if (enabled && window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (enabled && window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}

/**
 * Copies sensitive secrets (such as an offline Recovery Key) with Android 13+ EXTRA_IS_SENSITIVE
 * so the system clipboard overlay masks the text and hides it from clipboard history previews.
 */
fun copySensitiveTextToClipboard(context: Context, label: String, secret: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(label, secret)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    cm.setPrimaryClip(clip)
}

fun isBiometricAvailable(context: Context): Boolean {
    val mgr = BiometricManager.from(context)
    return mgr.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
}

fun launchBiometricPrompt(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    onAuthenticated: () -> Unit,
    onError: (String) -> Unit,
) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onAuthenticated()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                ) {
                    onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                onError("Biometric not recognized. Try again.")
            }
        },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButtonText("Use Password")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .build()
    prompt.authenticate(info)
}

/**
 * Sheet to encrypt & lock a Document inside Folio's hardware-backed Vault with purely offline recovery:
 * - Strong password (PBKDF2WithHmacSHA256, 210k iterations)
 * - Automatic 16-character offline Recovery Key shown once after locking
 * - Optional Biometric Unlock fallback (hardware BiometricPrompt)
 * - Optional Personal Security Question
 */
@Composable
fun LockDocumentSheetContent(
    doc: DocumentItem,
    onLockConfirmed: (
        password: String,
        hint: String,
        question: String,
        answer: String,
        biometricEnabled: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    SecureScreenPrivacyEffect(enabled = true)

    val context = LocalContext.current
    val biometricSupported = remember(context) { isBiometricAvailable(context) }

    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    var biometricEnabled by remember { mutableStateOf(biometricSupported) }
    var selectedQuestion by remember { mutableStateOf(VaultLockRepository.PRESET_SECURITY_QUESTIONS.first()) }
    var securityAnswer by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberFolioHaptics()

    fun fail(msg: String) {
        errorMsg = msg
        haptics.reorder()
        scope.launch {
            shake.snapTo(0f)
            listOf(-14f, 14f, -8f, 8f, 0f).forEach { shake.animateTo(it, tween(45, easing = LinearEasing)) }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        FolioSheetHeader(
            title = "Lock in Vault",
            subtitle = doc.title,
            onDismiss = onDismiss,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FolioSurfaceCard(containerColor = FolioTheme.colors.accentSubtle) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Shield, null, tint = FolioTheme.colors.accent, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Encrypted on-device with AES-256. A private Recovery Key is generated offline after locking.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FolioTheme.colors.inkPrimary,
                    )
                }
            }

            Text("Vault Password", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; errorMsg = null },
                label = { Text("Create password (min 4 chars)") },
                visualTransformation = PasswordVisualTransformation(),
                isError = errorMsg != null && password.length < 4,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = shake.value },
            )
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it; errorMsg = null },
                label = { Text("Confirm password") },
                visualTransformation = PasswordVisualTransformation(),
                isError = errorMsg != null && password != confirmPassword,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = shake.value },
            )
            OutlinedTextField(
                value = hint,
                onValueChange = { hint = it },
                label = { Text("Password hint (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (biometricSupported) {
                FolioHairlineDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Biometric Unlock", style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary)
                        Text("Allow fingerprint or face unlock", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                    }
                    Switch(checked = biometricEnabled, onCheckedChange = { biometricEnabled = it })
                }
            }

            FolioHairlineDivider()
            Text("Personal Security Question (Optional)", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VaultLockRepository.PRESET_SECURITY_QUESTIONS.take(3).forEach { q ->
                    val active = selectedQuestion == q
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary)
                            .border(1.dp, if (active) FolioTheme.colors.accent else FolioTheme.colors.hairline, RoundedCornerShape(10.dp))
                            .folioBouncyClick { selectedQuestion = q }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(q, style = MaterialTheme.typography.bodySmall, color = if (active) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary)
                    }
                }
            }
            OutlinedTextField(
                value = securityAnswer,
                onValueChange = { securityAnswer = it },
                label = { Text("Your secret answer") },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.HelpOutline, null, tint = FolioTheme.colors.accent) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (errorMsg != null) {
                Text(errorMsg.orEmpty(), style = MaterialTheme.typography.labelMedium, color = FolioTheme.colors.destructive)
            }

            FolioPrimaryButton(
                text = "Encrypt & Lock File",
                icon = Icons.Outlined.Lock,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    when {
                        password.length < 4 -> fail("Password must be at least 4 characters")
                        password != confirmPassword -> fail("Passwords do not match")
                        else -> onLockConfirmed(password, hint, selectedQuestion, securityAnswer, biometricEnabled && biometricSupported)
                    }
                },
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Displays the newly generated 16-character offline Recovery Key once after locking a document.
 * Protected with FLAG_SECURE and Android 13+ EXTRA_IS_SENSITIVE clipboard masking.
 */
@Composable
fun RecoveryKeyCreatedDialog(
    documentTitle: String,
    recoveryKey: String,
    onDismiss: () -> Unit,
) {
    SecureScreenPrivacyEffect(enabled = true)
    val context = LocalContext.current
    val haptics = rememberFolioHaptics()
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FolioTheme.colors.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Key, null, tint = FolioTheme.colors.accent, modifier = Modifier.size(20.dp))
                Column {
                    Text("Save Your Recovery Key", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary)
                    Text(documentTitle, style = MaterialTheme.typography.labelSmall, color = FolioTheme.colors.inkSecondary, maxLines = 1)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Store this key somewhere safe offline. Folio never uploads your keys or passwords, so this key cannot be shown again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FolioTheme.colors.inkSecondary,
                )
                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = recoveryKey,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.4.sp,
                            ),
                            color = FolioTheme.colors.inkPrimary,
                        )
                    }
                }
                FolioSecondaryButton(
                    text = if (copied) "Copied Securely" else "Copy Recovery Key",
                    icon = Icons.Outlined.ContentCopy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        copySensitiveTextToClipboard(context, "Folio Recovery Key", recoveryKey)
                        haptics.confirm()
                        copied = true
                    },
                )
            }
        },
        confirmButton = {
            FolioPrimaryButton(
                text = "I've Saved It",
                height = 42.dp,
                onClick = onDismiss,
            )
        },
    )
}

/**
 * Unlock Dialog with purely offline, honest Forgot Password recovery:
 * 1) Password (+ optional hardware Biometric Unlock)
 * 2) Recovery Key verification
 * 3) Personal Security Question (if configured)
 * 4) Reset Vault (clear destructive warning)
 * ZERO email verification code UI or stubs.
 */
@Composable
fun UnlockDocumentDialog(
    doc: DocumentItem,
    lockRecord: DocumentVaultLockRecord,
    viewModel: WorkspaceViewModel,
    onUnlocked: (removeLock: Boolean) -> Unit,
    onResetVaultDocument: () -> Unit,
    onDismiss: () -> Unit,
) {
    SecureScreenPrivacyEffect(enabled = true)

    val context = LocalContext.current
    val fragmentActivity = context as? FragmentActivity
    val biometricReady = remember(context, lockRecord.biometricEnabled) {
        lockRecord.biometricEnabled && isBiometricAvailable(context) && fragmentActivity != null
    }
    val scope = rememberCoroutineScope()
    val haptics = rememberFolioHaptics()

    var showRecovery by remember { mutableStateOf(false) }
    val hasQuestion = lockRecord.securityQuestion.isNotBlank() && lockRecord.securityAnswerHashHex.isNotBlank()
    // Recovery tabs: 0 = Recovery Key, 1 = Question (if configured), 2 = Reset Vault
    var recoveryTab by remember { mutableIntStateOf(0) }

    var pwdInput by remember { mutableStateOf("") }
    var keyInput by remember { mutableStateOf("") }
    var answerInput by remember { mutableStateOf("") }
    var confirmResetChecked by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var lockoutRemainingMs by remember(lockRecord.lockoutUntilEpochMs) {
        mutableLongStateOf((lockRecord.lockoutUntilEpochMs - System.currentTimeMillis()).coerceAtLeast(0L))
    }

    LaunchedEffect(lockoutRemainingMs) {
        if (lockoutRemainingMs > 0L) {
            delay(1000L)
            lockoutRemainingMs = (lockoutRemainingMs - 1000L).coerceAtLeast(0L)
        }
    }

    val shake = remember { Animatable(0f) }

    fun fail(msg: String) {
        errorMsg = msg
        haptics.reorder()
        scope.launch {
            shake.snapTo(0f)
            listOf(-14f, 14f, -8f, 8f, 0f).forEach { shake.animateTo(it, tween(45, easing = LinearEasing)) }
        }
    }

    fun triggerBiometric(removeLockOnSuccess: Boolean) {
        val act = fragmentActivity ?: return
        launchBiometricPrompt(
            activity = act,
            title = "Unlock ${doc.title}",
            subtitle = "Confirm your identity to open this Vault document",
            onAuthenticated = {
                scope.launch {
                    viewModel.recordBiometricUnlockSuccess(doc.id)
                    haptics.confirm()
                    onUnlocked(removeLockOnSuccess)
                }
            },
            onError = { err -> fail(err) },
        )
    }

    val isLockedOut = lockoutRemainingMs > 0L
    val lockoutSecs = ((lockoutRemainingMs + 999L) / 1000L).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FolioTheme.colors.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Lock, null, tint = FolioTheme.colors.accent, modifier = Modifier.size(20.dp))
                Column {
                    Text(
                        if (showRecovery) "Recover Vault Access" else "Locked Document",
                        style = MaterialTheme.typography.titleMedium,
                        color = FolioTheme.colors.inkPrimary,
                    )
                    Text(doc.title, style = MaterialTheme.typography.labelSmall, color = FolioTheme.colors.inkSecondary, maxLines = 1)
                }
            }
        },
        text = {
            AnimatedContent(
                targetState = showRecovery,
                transitionSpec = { fadeIn(FolioMotion.chromeFade()) togetherWith fadeOut(FolioMotion.chromeFade()) },
                label = "unlock_mode",
            ) { recovering ->
                if (!recovering) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = pwdInput,
                            onValueChange = { pwdInput = it; errorMsg = null },
                            label = { Text("Enter password") },
                            visualTransformation = PasswordVisualTransformation(),
                            enabled = !isLockedOut && !isVerifying,
                            isError = errorMsg != null,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = shake.value },
                        )
                        if (lockRecord.passwordHint.isNotBlank()) {
                            Text("Hint: ${lockRecord.passwordHint}", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                        }
                        if (isLockedOut) {
                            Text(
                                "Too many attempts. Try again in ${lockoutSecs}s.",
                                style = MaterialTheme.typography.labelMedium,
                                color = FolioTheme.colors.destructive,
                            )
                        } else if (errorMsg != null) {
                            Text(errorMsg.orEmpty(), style = MaterialTheme.typography.labelMedium, color = FolioTheme.colors.destructive)
                        }

                        FolioPrimaryButton(
                            text = if (isVerifying) "Verifying..." else "Unlock",
                            icon = Icons.Outlined.LockOpen,
                            enabled = !isLockedOut && !isVerifying && pwdInput.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val chars = pwdInput.toCharArray()
                                isVerifying = true
                                scope.launch {
                                    val res = viewModel.verifyDocumentPassword(doc.id, chars)
                                    isVerifying = false
                                    when (res) {
                                        is VaultVerifyResult.Success -> {
                                            pwdInput = ""
                                            haptics.confirm()
                                            onUnlocked(false)
                                        }
                                        is VaultVerifyResult.LockedOut -> {
                                            lockoutRemainingMs = res.remainingMs
                                            fail("Locked temporarily. Wait ${(res.remainingMs + 999L) / 1000L}s.")
                                        }
                                        is VaultVerifyResult.Invalid -> {
                                            if (res.lockoutMs > 0L) lockoutRemainingMs = res.lockoutMs
                                            fail(
                                                if (res.lockoutMs > 0L) "Incorrect password. Wait ${res.lockoutMs / 1000L}s."
                                                else "Incorrect password"
                                            )
                                        }
                                    }
                                }
                            },
                        )

                        if (biometricReady && !isLockedOut) {
                            FolioSecondaryButton(
                                text = "Unlock with Biometrics",
                                icon = Icons.Outlined.Fingerprint,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { triggerBiometric(removeLockOnSuccess = false) },
                            )
                        }

                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            FolioTextButton(
                                text = "Forgot password?",
                                color = FolioTheme.colors.accent,
                                onClick = { errorMsg = null; showRecovery = true },
                            )
                        }
                    }
                } else {
                    val tabOptions = buildList {
                        add(0 to "Recovery Key")
                        if (hasQuestion) add(1 to "Question")
                        add(2 to "Reset")
                    }
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FolioSegmentedControl(
                            options = tabOptions,
                            selected = recoveryTab,
                            onSelect = { recoveryTab = it; errorMsg = null; confirmResetChecked = false },
                        )

                        when (recoveryTab) {
                            0 -> {
                                Text(
                                    text = "Enter the 16-character offline Recovery Key generated when you locked this document.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FolioTheme.colors.inkSecondary,
                                )
                                OutlinedTextField(
                                    value = keyInput,
                                    onValueChange = { keyInput = it.uppercase(); errorMsg = null },
                                    label = { Text("XXXX-XXXX-XXXX-XXXX") },
                                    enabled = !isLockedOut && !isVerifying,
                                    isError = errorMsg != null,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = shake.value },
                                )
                                FolioPrimaryButton(
                                    text = if (isVerifying) "Verifying..." else "Verify Key & Unlock",
                                    icon = Icons.Outlined.Key,
                                    enabled = !isLockedOut && !isVerifying && keyInput.trim().length >= 8,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        val chars = keyInput.toCharArray()
                                        isVerifying = true
                                        scope.launch {
                                            val res = viewModel.verifyRecoveryKey(doc.id, chars)
                                            isVerifying = false
                                            when (res) {
                                                is VaultVerifyResult.Success -> {
                                                    keyInput = ""
                                                    haptics.confirm()
                                                    onUnlocked(true)
                                                }
                                                is VaultVerifyResult.LockedOut -> {
                                                    lockoutRemainingMs = res.remainingMs
                                                    fail("Wait ${(res.remainingMs + 999L) / 1000L}s before retrying.")
                                                }
                                                is VaultVerifyResult.Invalid -> {
                                                    if (res.lockoutMs > 0L) lockoutRemainingMs = res.lockoutMs
                                                    fail("Recovery key did not match")
                                                }
                                            }
                                        }
                                    },
                                )
                                if (biometricReady && !isLockedOut) {
                                    FolioSecondaryButton(
                                        text = "Use Biometric Unlock",
                                        icon = Icons.Outlined.Fingerprint,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { triggerBiometric(removeLockOnSuccess = false) },
                                    )
                                }
                            }

                            1 -> {
                                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                    Text(
                                        text = lockRecord.securityQuestion,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = FolioTheme.colors.inkPrimary,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                                OutlinedTextField(
                                    value = answerInput,
                                    onValueChange = { answerInput = it; errorMsg = null },
                                    label = { Text("Your answer") },
                                    enabled = !isLockedOut && !isVerifying,
                                    isError = errorMsg != null,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = shake.value },
                                )
                                FolioPrimaryButton(
                                    text = if (isVerifying) "Verifying..." else "Verify & Unlock",
                                    enabled = !isLockedOut && !isVerifying && answerInput.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        val chars = answerInput.toCharArray()
                                        isVerifying = true
                                        scope.launch {
                                            val res = viewModel.verifySecurityAnswer(doc.id, chars)
                                            isVerifying = false
                                            when (res) {
                                                is VaultVerifyResult.Success -> {
                                                    answerInput = ""
                                                    haptics.confirm()
                                                    onUnlocked(true)
                                                }
                                                is VaultVerifyResult.LockedOut -> {
                                                    lockoutRemainingMs = res.remainingMs
                                                    fail("Wait ${(res.remainingMs + 999L) / 1000L}s before retrying.")
                                                }
                                                is VaultVerifyResult.Invalid -> {
                                                    if (res.lockoutMs > 0L) lockoutRemainingMs = res.lockoutMs
                                                    fail("Answer did not match")
                                                }
                                            }
                                        }
                                    },
                                )
                            }

                            else -> {
                                FolioSurfaceCard(containerColor = FolioTheme.colors.destructiveSubtle) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Resetting Permanently Deletes This File",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = FolioTheme.colors.destructive,
                                        )
                                        Text(
                                            text = "Because Vault files are encrypted offline on this device, Folio cannot recover your password without your Recovery Key, Biometrics, or Security Answer.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FolioTheme.colors.inkPrimary,
                                        )
                                    }
                                }
                                if (biometricReady && !isLockedOut) {
                                    FolioSecondaryButton(
                                        text = "Try Biometric Unlock Instead",
                                        icon = Icons.Outlined.Fingerprint,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { triggerBiometric(removeLockOnSuccess = false) },
                                    )
                                }
                                if (!confirmResetChecked) {
                                    FolioSecondaryButton(
                                        text = "Reset & Delete Locked File",
                                        icon = Icons.Outlined.DeleteForever,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { confirmResetChecked = true },
                                    )
                                } else {
                                    FolioPrimaryButton(
                                        text = "Confirm Permanent Delete",
                                        icon = Icons.Outlined.DeleteForever,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            haptics.reorder()
                                            onResetVaultDocument()
                                        },
                                    )
                                }
                            }
                        }

                        if (isLockedOut) {
                            Text(
                                "Too many attempts. Try again in ${lockoutSecs}s.",
                                style = MaterialTheme.typography.labelMedium,
                                color = FolioTheme.colors.destructive,
                            )
                        } else if (errorMsg != null) {
                            Text(errorMsg.orEmpty(), style = MaterialTheme.typography.labelMedium, color = FolioTheme.colors.destructive)
                        }

                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            FolioTextButton(text = "Back to password", onClick = { errorMsg = null; showRecovery = false })
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { FolioTextButton(text = "Cancel", onClick = onDismiss) },
    )
}
