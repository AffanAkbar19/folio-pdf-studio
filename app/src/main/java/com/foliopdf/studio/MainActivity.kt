package com.foliopdf.studio

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.foliopdf.core.designsystem.components.FolioSaveSealHost
import com.foliopdf.core.designsystem.components.LocalSaveFeedbackController
import com.foliopdf.core.designsystem.components.SaveFeedbackController
import com.foliopdf.core.designsystem.components.SaveFeedbackEvent
import com.foliopdf.core.designsystem.components.SaveSealKind
import com.foliopdf.core.designsystem.theme.FolioMotion
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.FolioThemeMode
import com.foliopdf.feature.organizer.MergeDocumentsScreen
import com.foliopdf.feature.organizer.PageOrganizerScreen
import com.foliopdf.feature.reader.DocumentReaderScreen
import com.foliopdf.feature.scanner.ScannerAndCreateScreen
import com.foliopdf.feature.scanner.StudioModeTab
import com.foliopdf.studio.onboarding.FolioIntroScreen
import com.foliopdf.studio.onboarding.FolioOpeningSplash
import com.foliopdf.studio.onboarding.OnboardingProfileData
import com.foliopdf.studio.workspace.WorkspaceRootScreen
import com.foliopdf.studio.workspace.WorkspaceViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val incomingDocUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractIncomingUri(intent)?.let { incomingDocUri.value = it }

        setContent {
            val workspaceVm: WorkspaceViewModel = hiltViewModel()
            val prefs by workspaceVm.preferences.collectAsStateWithLifecycle()
            val uiState by workspaceVm.state.collectAsStateWithLifecycle()
            val themeMode = runCatching { FolioThemeMode.valueOf(prefs.appThemeMode) }.getOrDefault(FolioThemeMode.SYSTEM)
            val systemDark = isSystemInDarkTheme()
            val isDarkEffective = when (themeMode) {
                FolioThemeMode.LIGHT -> false
                FolioThemeMode.DARK, FolioThemeMode.AMOLED -> true
                FolioThemeMode.SYSTEM -> systemDark
            }

            val saveFeedbackController = remember { SaveFeedbackController() }

            FolioTheme(themeMode = themeMode, hapticsEnabled = prefs.hapticsEnabled) {
                CompositionLocalProvider(LocalSaveFeedbackController provides saveFeedbackController) {
                var splashFinished by rememberSaveable { mutableStateOf(savedInstanceState != null) }
                var forceShowIntro by rememberSaveable { mutableStateOf(false) }
                val pendingUri by incomingDocUri

                val showSplash = !splashFinished && pendingUri == null
                val showIntro = !showSplash && (forceShowIntro || (uiState.prefsLoaded && !prefs.hasCompletedIntro && pendingUri == null))

                // Subtle 0.98 -> 1.0 scale settle on Home as the Launch Splash dissolves away
                val contentSettleScale by animateFloatAsState(
                    targetValue = if (showSplash) 0.98f else 1f,
                    animationSpec = tween(durationMillis = 420),
                    label = "home_splash_settle",
                )

                // Match window background & status/nav bar icon contrast cleanly during splash AND main app
                LaunchedEffect(isDarkEffective, themeMode, showSplash) {
                    val bgColor = when {
                        themeMode == FolioThemeMode.AMOLED -> Color.BLACK
                        showSplash && isDarkEffective -> Color.parseColor("#07080A")
                        showSplash && !isDarkEffective -> Color.parseColor("#FAFAFC")
                        isDarkEffective -> Color.parseColor("#0B0C0E")
                        else -> Color.parseColor("#F5F6F8")
                    }
                    window.decorView.setBackgroundColor(bgColor)
                    val style = if (isDarkEffective) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Always keep NavHost & ActivityResultLaunchers mounted once past Intro so external File Pickers / Camera NEVER drop results!
                    if (!showIntro) {
                        val navController = rememberNavController()

                        LaunchedEffect(pendingUri, splashFinished) {
                            if (!splashFinished && pendingUri == null) return@LaunchedEffect
                            val uri = pendingUri ?: return@LaunchedEffect
                            incomingDocUri.value = null
                            splashFinished = true
                            workspaceVm.importAnyDocumentUri(uri) { doc ->
                                navController.navigate("reader/${doc.id}") {
                                    launchSingleTop = true
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = "workspace",
                            modifier = Modifier.graphicsLayer {
                                scaleX = contentSettleScale
                                scaleY = contentSettleScale
                            },
                            enterTransition = {
                                fadeIn(FolioMotion.chromeFade()) + scaleIn(
                                    animationSpec = FolioMotion.standardSpring(),
                                    initialScale = 0.96f,
                                )
                            },
                            exitTransition = {
                                fadeOut(FolioMotion.chromeFade()) + scaleOut(
                                    animationSpec = FolioMotion.standardSpring(),
                                    targetScale = 0.985f,
                                )
                            },
                            popEnterTransition = {
                                fadeIn(FolioMotion.chromeFade()) + scaleIn(
                                    animationSpec = FolioMotion.standardSpring(),
                                    initialScale = 0.985f,
                                )
                            },
                            popExitTransition = {
                                fadeOut(FolioMotion.chromeFade()) + scaleOut(
                                    animationSpec = FolioMotion.standardSpring(),
                                    targetScale = 0.96f,
                                )
                            },
                        ) {
                            composable("workspace") {
                                WorkspaceRootScreen(
                                    viewModel = workspaceVm,
                                    onOpenDocument = { docId, action ->
                                        val suffix = if (!action.isNullOrBlank()) "?action=$action" else ""
                                        navController.navigate("reader/$docId$suffix") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenOrganizer = { docId -> navController.navigate("organizer/$docId") },
                                    onOpenScannerStudio = { tab -> navController.navigate("studio/${tab.name}") },
                                    onOpenMerge = { navController.navigate("merge") },
                                    onReplayIntro = {
                                        forceShowIntro = true
                                        workspaceVm.replayIntro()
                                    },
                                )
                            }

                            composable(
                                route = "reader/{documentId}?action={action}",
                                arguments = listOf(
                                    navArgument("documentId") { type = NavType.StringType },
                                    navArgument("action") { type = NavType.StringType; defaultValue = "" },
                                ),
                            ) { backStack ->
                                val docId = backStack.arguments?.getString("documentId").orEmpty()
                                val action = backStack.arguments?.getString("action")?.takeIf { it.isNotBlank() }
                                DocumentReaderScreen(
                                    documentId = docId,
                                    initialAction = action,
                                    onNavigateBack = { navController.popBackStack() },
                                    onOpenOrganizer = { id, pwd ->
                                        val encodedPwd = Uri.encode(pwd.orEmpty())
                                        navController.navigate("organizer/$id?pwd=$encodedPwd")
                                    },
                                )
                            }

                            composable(
                                route = "organizer/{documentId}?pwd={pwd}",
                                arguments = listOf(
                                    navArgument("documentId") { type = NavType.StringType },
                                    navArgument("pwd") { type = NavType.StringType; defaultValue = "" },
                                ),
                            ) { backStack ->
                                val docId = backStack.arguments?.getString("documentId").orEmpty()
                                val pwd = backStack.arguments?.getString("pwd")?.takeIf { it.isNotEmpty() }
                                PageOrganizerScreen(
                                    documentId = docId,
                                    password = pwd,
                                    onNavigateBack = { navController.popBackStack() },
                                    onOpenDocument = { doc -> navController.navigate("reader/${doc.id}") },
                                )
                            }

                            composable("merge") {
                                MergeDocumentsScreen(
                                    onNavigateBack = { navController.popBackStack() },
                                    onMergedDocumentReady = { doc ->
                                        saveFeedbackController.trigger(
                                            SaveFeedbackEvent(
                                                kind = SaveSealKind.PDF_CREATED,
                                                subtitle = doc.title,
                                                documentKey = doc.id,
                                            )
                                        )
                                        navController.popBackStack()
                                        navController.navigate("reader/${doc.id}")
                                    },
                                )
                            }

                            composable(
                                route = "studio/{tab}",
                                arguments = listOf(navArgument("tab") { type = NavType.StringType }),
                            ) { backStack ->
                                val tabName = backStack.arguments?.getString("tab") ?: StudioModeTab.SCAN.name
                                val tab = runCatching { StudioModeTab.valueOf(tabName) }.getOrDefault(StudioModeTab.SCAN)
                                ScannerAndCreateScreen(
                                    initialTab = tab,
                                    onNavigateBack = { navController.popBackStack() },
                                    onDocumentCreated = { doc ->
                                        saveFeedbackController.trigger(
                                            SaveFeedbackEvent(
                                                kind = SaveSealKind.PDF_CREATED,
                                                subtitle = doc.title,
                                                documentKey = doc.id,
                                            )
                                        )
                                        navController.popBackStack()
                                        navController.navigate("reader/${doc.id}")
                                    },
                                )
                            }
                        }
                    }

                    if (showIntro) {
                        FolioIntroScreen(
                            initialProfile = OnboardingProfileData(
                                fullName = prefs.userFullName,
                                email = prefs.userEmail,
                                phone = prefs.userPhone,
                                role = prefs.userRole,
                                organization = prefs.userOrganization,
                            ),
                            selectedThemeMode = prefs.appThemeMode,
                            onSelectThemeMode = workspaceVm::setAppThemeMode,
                            customGreetingHour = prefs.customGreetingHour,
                            onFinish = { profile ->
                                forceShowIntro = false
                                workspaceVm.completeOnboarding(
                                    fullName = profile.fullName,
                                    email = profile.email,
                                    phone = profile.phone,
                                    role = profile.role,
                                    organization = profile.organization,
                                )
                            },
                        )
                    }

                    AnimatedVisibility(
                        visible = showSplash,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(340)),
                    ) {
                        FolioOpeningSplash(
                            userName = prefs.userFullName,
                            onFinished = { splashFinished = true },
                        )
                    }

                    // Global Signature Save Animation ("The Folio Seal") + "Already saved" pill host
                    FolioSaveSealHost(controller = saveFeedbackController)
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractIncomingUri(intent)?.let { incomingDocUri.value = it }
    }

    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            Intent.ACTION_SEND_MULTIPLE -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)?.firstOrNull()
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.firstOrNull()
            }
            else -> null
        }
    }
}
