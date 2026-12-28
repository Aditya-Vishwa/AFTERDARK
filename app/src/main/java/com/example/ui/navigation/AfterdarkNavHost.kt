package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.model.GeminiConnectionStatus
import com.example.data.model.UiState
import com.example.data.model.UserAiSettings
import com.example.di.AppContainer
import com.example.ui.screens.gemini.GeminiKeyScreen
import com.example.ui.screens.gemini.GeminiKeyViewModel
import com.example.ui.screens.home.HomeShellScreen
import com.example.ui.screens.settings.GeminiSettingsScreen
import com.example.ui.screens.splash.SplashScreen
import com.example.ui.viewmodel.SessionViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

object AfterdarkRoutes {
    const val GEMINI_SETUP = "gemini_setup"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val REPLACE_KEY = "replace_key"
}

/**
 * Navigation graph rendered strictly inside an authenticated key(uid) scope.
 * Checks Firestore Gemini connection metadata and routes either to the mandatory
 * Gemini connection screen or straight to Home for returning connected users.
 */
@Composable
fun AuthenticatedAppNav(
    user: FirebaseUser,
    appContainer: AppContainer
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()

    val sessionViewModel: SessionViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                SessionViewModel(
                    user = user,
                    userSettingsRepository = appContainer.userSettingsRepository,
                    geminiConnectionRepository = appContainer.geminiConnectionRepository,
                    preferencesManager = appContainer.preferencesManager
                )
            }
        }
    )

    val aiSettingsUiState by sessionViewModel.aiSettingsState.collectAsStateWithLifecycle()
    val localPreferredModel by sessionViewModel.preferredModelLocal.collectAsStateWithLifecycle()
    val browseWithoutKey by sessionViewModel.browseWithoutKey.collectAsStateWithLifecycle()
    val actionState by sessionViewModel.actionState.collectAsStateWithLifecycle()

    var initialRouteResolved by remember(user.uid) { mutableStateOf<String?>(null) }

    val resolvedSettings = when (val state = aiSettingsUiState) {
        is UiState.Success -> state.data
        is UiState.Error -> UserAiSettings(id = user.uid, userId = user.uid)
        UiState.Loading -> null
    }

    // Decide initial destination strictly once metadata resolves.
    LaunchedEffect(aiSettingsUiState, browseWithoutKey) {
        if (initialRouteResolved == null && resolvedSettings != null) {
            val isConnected = resolvedSettings.connected &&
                resolvedSettings.connectionStatus == GeminiConnectionStatus.CONNECTED
            val needsReplacement = resolvedSettings.connectionStatus == GeminiConnectionStatus.INVALID_OR_REVOKED
            initialRouteResolved = when {
                isConnected -> AfterdarkRoutes.HOME
                needsReplacement -> AfterdarkRoutes.GEMINI_SETUP
                browseWithoutKey -> AfterdarkRoutes.HOME
                else -> AfterdarkRoutes.GEMINI_SETUP
            }
        }
    }

    val startDestination = initialRouteResolved
    if (startDestination == null || resolvedSettings == null) {
        SplashScreen(statusMessage = "Checking your Gemini connection…")
        return
    }

    val effectiveModelId = resolvedSettings.selectedModel.ifBlank { localPreferredModel }
    val needsReplacementWarning = resolvedSettings.connectionStatus == GeminiConnectionStatus.INVALID_OR_REVOKED

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(AfterdarkRoutes.GEMINI_SETUP) {
            val keyViewModel: GeminiKeyViewModel = viewModel(
                key = "${user.uid}_setup_key",
                factory = viewModelFactory {
                    initializer {
                        GeminiKeyViewModel(
                            geminiConnectionRepository = appContainer.geminiConnectionRepository,
                            preferencesManager = appContainer.preferencesManager
                        )
                    }
                }
            )
            GeminiKeyScreen(
                viewModel = keyViewModel,
                preferredModel = effectiveModelId,
                isReplacementMode = false,
                showReauthWarning = needsReplacementWarning,
                onConnectedContinue = {
                    navController.navigate(AfterdarkRoutes.HOME) {
                        popUpTo(AfterdarkRoutes.GEMINI_SETUP) { inclusive = true }
                    }
                },
                onBrowseWithoutKey = {
                    sessionViewModel.allowBrowseWithoutKey()
                    navController.navigate(AfterdarkRoutes.HOME) {
                        popUpTo(AfterdarkRoutes.GEMINI_SETUP) { inclusive = true }
                    }
                }
            )
        }

        composable(AfterdarkRoutes.HOME) {
            HomeShellScreen(
                user = user,
                aiSettings = resolvedSettings,
                selectedModelId = effectiveModelId,
                isBackendConfigured = sessionViewModel.isBackendConfigured,
                onOpenSettings = {
                    sessionViewModel.clearFeedback()
                    navController.navigate(AfterdarkRoutes.SETTINGS)
                },
                onConnectKey = {
                    navController.navigate(AfterdarkRoutes.REPLACE_KEY)
                }
            )
        }

        composable(AfterdarkRoutes.SETTINGS) {
            GeminiSettingsScreen(
                user = user,
                aiSettings = resolvedSettings,
                selectedModelId = effectiveModelId,
                actionState = actionState,
                onBack = { navController.popBackStack() },
                onReplaceKey = {
                    sessionViewModel.clearFeedback()
                    navController.navigate(AfterdarkRoutes.REPLACE_KEY)
                },
                onTestConnection = {
                    sessionViewModel.testConnection(effectiveModelId)
                },
                onDisconnectGemini = {
                    sessionViewModel.disconnectGemini()
                },
                onSelectModel = { modelId ->
                    sessionViewModel.selectModel(modelId)
                },
                onSignOut = {
                    scope.launch {
                        appContainer.authRepository.signOut(context)
                    }
                }
            )
        }

        composable(AfterdarkRoutes.REPLACE_KEY) {
            val replaceKeyViewModel: GeminiKeyViewModel = viewModel(
                key = "${user.uid}_replace_key",
                factory = viewModelFactory {
                    initializer {
                        GeminiKeyViewModel(
                            geminiConnectionRepository = appContainer.geminiConnectionRepository,
                            preferencesManager = appContainer.preferencesManager
                        )
                    }
                }
            )
            GeminiKeyScreen(
                viewModel = replaceKeyViewModel,
                preferredModel = effectiveModelId,
                isReplacementMode = true,
                showReauthWarning = needsReplacementWarning,
                onConnectedContinue = {
                    navController.popBackStack()
                },
                onBrowseWithoutKey = {
                    navController.popBackStack()
                },
                onBack = {
                    replaceKeyViewModel.clearTransientState()
                    navController.popBackStack()
                }
            )
        }
    }
}
