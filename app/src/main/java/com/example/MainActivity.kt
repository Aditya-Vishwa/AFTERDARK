package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.AuthResult
import com.example.di.AppContainer
import com.example.ui.navigation.AuthenticatedAppNav
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.screens.onboarding.OnboardingScreen
import com.example.ui.screens.splash.SplashScreen
import com.example.ui.theme.AfterdarkTheme
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val appContainer by lazy { AppContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        setContent {
            AfterdarkTheme {
                AfterdarkRoot(appContainer = appContainer)
            }
        }
    }
}

private enum class RootStage {
    SPLASH,
    ONBOARDING,
    AUTH,
    AUTHENTICATED
}

@Composable
private fun AfterdarkRoot(appContainer: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authRepository = appContainer.authRepository

    var currentUser by remember { mutableStateOf(authRepository.currentUser) }
    var startupCheckDone by remember { mutableStateOf(false) }
    val onboardingCompleted by appContainer.preferencesManager.onboardingCompleted
        .collectAsStateWithLifecycle(initialValue = null)

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        authRepository.addAuthStateListener(listener)
        onDispose {
            authRepository.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(Unit) {
        if (authRepository.currentUser == null) {
            val result = authRepository.attemptSilentSignIn(context)
            if (result is AuthResult.Success) {
                currentUser = result.user
            }
        }
        delay(650L)
        startupCheckDone = true
    }

    val stage = when {
        !startupCheckDone || onboardingCompleted == null -> RootStage.SPLASH
        currentUser != null -> RootStage.AUTHENTICATED
        onboardingCompleted == false -> RootStage.ONBOARDING
        else -> RootStage.AUTH
    }

    Crossfade(targetState = stage, label = "root_stage") { target ->
        when (target) {
            RootStage.SPLASH -> SplashScreen()
            RootStage.ONBOARDING -> OnboardingScreen(
                onFinished = {
                    scope.launch {
                        appContainer.preferencesManager.setOnboardingCompleted(true)
                    }
                }
            )
            RootStage.AUTH -> AuthScreen(
                authRepository = authRepository,
                onAuthSuccess = { user ->
                    currentUser = user
                }
            )
            RootStage.AUTHENTICATED -> {
                val user = currentUser
                if (user != null) {
                    key(user.uid) {
                        AuthenticatedAppNav(
                            user = user,
                            appContainer = appContainer
                        )
                    }
                } else {
                    SplashScreen()
                }
            }
        }
    }
}
