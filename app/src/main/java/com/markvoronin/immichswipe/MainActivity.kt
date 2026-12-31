package com.markvoronin.immichswipe

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.AppTheme
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.domain.model.ServerVersion
import com.markvoronin.immichswipe.feature.auth.AuthScreen
import com.markvoronin.immichswipe.feature.auth.UnsupportedServerScreen
import com.markvoronin.immichswipe.feature.common.LoadingScreen
import com.markvoronin.immichswipe.feature.home.HomeScreen
import com.markvoronin.immichswipe.ui.theme.AppPage
import com.markvoronin.immichswipe.ui.theme.ImmichSwipeTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Phones stay in portrait; tablets and unfolded foldables (smallest width 600dp+) follow the system. */
fun Activity.applyDefaultOrientation() {
    requestedOrientation = if (resources.configuration.smallestScreenWidthDp < 600) {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}

private sealed class AppScreen(val key: String) {
    data object Loading : AppScreen("loading")
    data object Login : AppScreen("login")
    data class UnsupportedServer(val version: ServerVersion) : AppScreen("unsupported_server")
    data class Home(val sessionKey: String) : AppScreen("home")
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var sessionManager: SessionManager

    private var smallestWidthDp = 0

    /**
     * The deep link not handled yet. Cleared once Home has navigated to it, so a recreated Home (after an
     * account switch, for example) doesn't open the old album again.
     */
    private var pendingDeepLink by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.i("MainActivity", "Application started")
        applyDefaultOrientation()
        smallestWidthDp = resources.configuration.smallestScreenWidthDp
        // A recreated activity gets its original intent again, which was already handled.
        if (savedInstanceState == null) pendingDeepLink = intent

        setContent {
            val appViewModel: AppViewModel = hiltViewModel()
            val state by appViewModel.uiState.collectAsStateWithLifecycle()


            LaunchedEffect(appViewModel) {
                repeatOnLifecycle(Lifecycle.State.STARTED) { appViewModel.watchServerVersion() }
            }

            val useDarkTheme = when (state.themeMode) {
                AppTheme.LIGHT -> false
                AppTheme.DARK -> true
                AppTheme.SYSTEM -> isSystemInDarkTheme()
            }

            // Follow the in-app theme (not the phone's) for status/navigation bar icon colors.
            DisposableEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    ) { useDarkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    ) { useDarkTheme },
                )
                onDispose {}
            }

            ImmichSwipeTheme(
                darkTheme = useDarkTheme,
                palette = state.palette,
                customSeed = state.customPaletteSeed,
                customStyle = state.customPaletteStyle,
                appStyle = state.appStyle,
                glassBackground = state.glassBackground,
                glassPhoto = state.glassPhoto
            ) {
                val motionScheme = MaterialTheme.motionScheme
                AppPage {
                    AnimatedContent(
                        targetState = currentScreen(state),
                        transitionSpec = {
                            val fade = motionScheme.slowEffectsSpec<Float>()
                            fadeIn(fade) togetherWith fadeOut(fade) using null
                        },
                        // Another account is still the home screen, which has an entrance of its own.
                        contentKey = { it.key },
                        label = "AppScreen"
                    ) { screen ->
                        when (screen) {
                            AppScreen.Loading -> LoadingScreen()

                            // The session comes with the screen, as it is already gone while home fades out on a logout.
                            is AppScreen.Home -> key(screen.sessionKey) {
                                HomeScreen(
                                    viewModel = hiltViewModel(key = screen.sessionKey),
                                    sessionKey = screen.sessionKey,
                                    deepLinkIntent = pendingDeepLink,
                                    onDeepLinkConsumed = { pendingDeepLink = null }
                                )
                            }

                            // In home's place, so that an album opened before the answer came doesn't stay up.
                            is AppScreen.UnsupportedServer ->
                                UnsupportedServerScreen(version = screen.version, viewModel = hiltViewModel())

                            AppScreen.Login -> AuthScreen(viewModel = hiltViewModel())
                        }
                    }
                }
            }
        }
    }

    private fun currentScreen(state: AppUiState): AppScreen {
        if (state.isLoading) return AppScreen.Loading
        if (!state.isLoggedIn) return AppScreen.Login
        state.unsupportedServer?.let { return AppScreen.UnsupportedServer(it) }
        if (sessionManager.api == null) return AppScreen.Loading
        val activeUserId = state.activeUserId
        val baseUrl = sessionManager.getBaseUrl()
        // One-way fingerprint of user, server and key: same change semantics as using the
        // key itself, without putting the API key into UI state.
        val fingerprint = sessionManager.sessionFingerprint()
        if (baseUrl == null || fingerprint == null || activeUserId == null) return AppScreen.Loading
        return AppScreen.Home("$activeUserId-$baseUrl-$fingerprint")
    }

    // The manifest handles configChanges, so a fold or unfold arrives here instead of recreating the activity.
    // Rotations arrive too, and must not reset the lock the fullscreen viewer lifts.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.smallestScreenWidthDp != smallestWidthDp) {
            smallestWidthDp = newConfig.smallestScreenWidthDp
            applyDefaultOrientation()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink = intent
    }
}
