package dev.chopchop.search.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chopchop.search.appContainer
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.theme.ChopChopTheme

/**
 * Translucent, chrome-free overlay activity housing the ChopChop Spotlight search experience,
 * rendering with a system backdrop blur filter and touch-outside scrim dismissal.
 */
class OverlayActivity : ComponentActivity() {
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private var audioModeListener: AudioManager.OnModeChangedListener? = null
    private var isDismissing by mutableStateOf(false)
    private val windowEffects by lazy { OverlayWindowEffects(this) { isDismissing } }

    private fun isCallActiveOrRinging(mode: Int? = audioManager?.mode): Boolean =
        mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE

    private val screenOffReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?,
            ) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    finish()
                }
            }
        }

    private val container by lazy { appContainer() }
    private val settingsRepository by lazy { container.settingsRepository }
    private val searchCatalog by lazy { container.searchCatalog }

    private val viewModel: OverlayViewModel by viewModels {
        OverlayViewModel.provideFactory(
            searchCatalog = searchCatalog,
            settingsRepository = settingsRepository,
            telemetryScope = container.applicationScope,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        windowEffects.suppressEnterTransitions()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (isCallActiveOrRinging()) {
            finish()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener =
                AudioManager.OnModeChangedListener { mode ->
                    if (isCallActiveOrRinging(mode)) {
                        finish()
                    }
                }
            audioModeListener = listener
            audioManager?.addOnModeChangedListener(mainExecutor, listener)
        }

        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_EXPORTED,
        )

        windowEffects.setupWindowAppearance()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val userSettings by settingsRepository.userSettings.collectAsStateWithLifecycle(
                initialValue = settingsRepository.currentSettings,
            )

            val darkTheme =
                when (userSettings.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }

            val insetsController =
                remember(window, window.decorView) {
                    WindowCompat.getInsetsController(window, window.decorView)
                }

            DisposableEffect(darkTheme, insetsController) {
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
                onDispose {}
            }

            LaunchedEffect(Unit) {
                viewModel.dismissEvent.collect {
                    if (!isDismissing) {
                        beginDismissUiCleanup()
                    }
                    windowEffects.clearWindowBlur()
                    finish()
                }
            }

            LaunchedEffect(Unit) {
                viewModel.toastMessageRes.collect { resId ->
                    Toast.makeText(this@OverlayActivity, resId, Toast.LENGTH_SHORT).show()
                }
            }

            ChopChopTheme(
                themeMode = userSettings.themeMode,
                dynamicColor = userSettings.dynamicColor,
            ) {
                OverlayScreen(
                    uiState = uiState,
                    onAction = viewModel::onAction,
                    isBlurEnabled = windowEffects.isCrossWindowBlurActive,
                    isDismissing = isDismissing,
                    imeAnimatedBottomPx = windowEffects.imeAnimatedBottomPx,
                    isImeAnimating = windowEffects.isImeAnimating,
                    onBlurProgressChanged = windowEffects::setWindowBlurProgress,
                    onBeginDismiss = ::beginDismissUiCleanup,
                    onExitFadeComplete = windowEffects::clearWindowBlur,
                )
            }
        }
    }

    private fun beginDismissUiCleanup() {
        if (isDismissing) return
        isDismissing = true
        windowEffects.hideIme()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!isFinishing && !isDestroyed && !isDismissing) {
            windowEffects.setWindowTouchable(true)
            viewModel.onAction(OverlayAction.ClearQuery)
            if (hasWindowFocus()) {
                windowEffects.showImeIfActive()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            windowEffects.showImeIfActive()
        }
    }

    override fun onResume() {
        super.onResume()
        if (isCallActiveOrRinging()) {
            finish()
            return
        }
        if (!isDismissing) {
            windowEffects.setWindowTouchable(true)
        }
        if (hasWindowFocus()) {
            windowEffects.showImeIfActive()
        }
        container.motionSession.setOverlayVisible(true)
        searchCatalog.refreshIfNeeded()
    }

    override fun onPause() {
        container.motionSession.setOverlayVisible(false)
        super.onPause()
    }

    override fun finish() {
        isDismissing = true
        super.finish()
        windowEffects.suppressExitTransitions()
    }

    override fun onDestroy() {
        windowEffects.release()
        runCatching { unregisterReceiver(screenOffReceiver) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioModeListener?.let { audioManager?.removeOnModeChangedListener(it) }
            audioModeListener = null
        }
        super.onDestroy()
    }
}
