package dev.chopchop.search.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chopchop.search.appContainer
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.theme.ChopChopTheme
import java.util.function.Consumer

/**
 * Translucent, chrome-free overlay activity housing the ChopChop Spotlight search experience,
 * rendering with a system backdrop blur filter and touch-outside scrim dismissal.
 */
class OverlayActivity : ComponentActivity() {
    private var blurListener: Consumer<Boolean>? = null
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private var audioModeListener: AudioManager.OnModeChangedListener? = null
    private var isDismissing by mutableStateOf(false)
    private var isCrossWindowBlurActive by mutableStateOf(false)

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
        suppressEnterTransitions()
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

        setupWindowAppearance()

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
                    beginDismissUiCleanup()
                    clearWindowBlur()
                    finish()
                }
            }

            ChopChopTheme(
                themeMode = userSettings.themeMode,
                dynamicColor = userSettings.dynamicColor,
            ) {
                OverlayScreen(
                    uiState = uiState,
                    onAction = viewModel::onAction,
                    isBlurEnabled = isCrossWindowBlurActive,
                    isDismissing = isDismissing,
                    onBeginDismiss = ::beginDismissUiCleanup,
                    onExitFadeComplete = ::clearWindowBlur,
                )
            }
        }
    }

    /**
     * Configures real-time window blur on Android 12+ (API 31+) while clearing static window dim
     * so Compose animates the backdrop scrim smoothly without a dim-to-blur flash.
     */
    private fun setupWindowAppearance() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setupWindowBlur()
        } else {
            isCrossWindowBlurActive = false
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun setupWindowBlur() {
        val listener =
            Consumer<Boolean> { enabled ->
                if (isDismissing || isFinishing || isDestroyed) return@Consumer
                if (enabled) {
                    applyBlurEffects()
                } else {
                    removeBlurEffects()
                }
            }
        blurListener = listener

        try {
            windowManager.addCrossWindowBlurEnabledListener(listener)
        } catch (_: Exception) {
            isCrossWindowBlurActive = false
            return
        }

        if (windowManager.isCrossWindowBlurEnabled) {
            applyBlurEffects()
        } else {
            removeBlurEffects()
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyBlurEffects() {
        val params = window.attributes
        val needsFlag = (params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) == 0
        if (needsFlag || params.blurBehindRadius != BLUR_BEHIND_RADIUS_PX) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes =
                window.attributes.apply {
                    blurBehindRadius = BLUR_BEHIND_RADIUS_PX
                }
        }
        isCrossWindowBlurActive = true
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun removeBlurEffects() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        val params = window.attributes
        if (params.blurBehindRadius != 0) {
            params.blurBehindRadius = 0
            window.attributes = params
        }
        if (!isDismissing) {
            isCrossWindowBlurActive = false
        }
    }

    private fun clearWindowBlur() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            removeBlurEffects()
        }
    }

    private fun beginDismissUiCleanup() {
        isDismissing = true
        window.decorView.clearFocus()
        hideIme()
    }

    private fun showImeIfActive() {
        if (!isFinishing && !isDestroyed && !isDismissing) {
            WindowCompat
                .getInsetsController(window, window.decorView)
                .show(WindowInsetsCompat.Type.ime())
        }
    }

    private fun hideIme() {
        WindowCompat
            .getInsetsController(window, window.decorView)
            .hide(WindowInsetsCompat.Type.ime())
    }

    /**
     * Suppresses default system activity enter animations for zero-latency presentation.
     */
    private fun suppressEnterTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    /**
     * Suppresses default system activity exit animations for zero-latency dismissal.
     */
    private fun suppressExitTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!isFinishing && !isDestroyed && !isDismissing) {
            viewModel.onAction(OverlayAction.ClearQuery)
            if (hasWindowFocus()) {
                showImeIfActive()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            showImeIfActive()
        }
    }

    override fun onResume() {
        super.onResume()
        if (isCallActiveOrRinging()) {
            finish()
            return
        }
        if (hasWindowFocus()) {
            showImeIfActive()
        }
        container.motionSession.setOverlayVisible(true)
        searchCatalog.refreshIfNeeded()
    }

    override fun onPause() {
        container.motionSession.setOverlayVisible(false)
        super.onPause()
    }

    override fun onStop() {
        viewModel.onAction(OverlayAction.ClearQuery)
        super.onStop()
    }

    override fun finish() {
        isDismissing = true
        if (!isDestroyed) {
            runCatching {
                window.decorView.clearFocus()
                hideIme()
            }
        }
        super.finish()
        suppressExitTransitions()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioModeListener?.let { listener ->
                audioManager?.removeOnModeChangedListener(listener)
            }
            audioModeListener = null
            blurListener?.let { listener ->
                try {
                    windowManager.removeCrossWindowBlurEnabledListener(listener)
                } catch (_: Exception) {
                    // Ignore cleanup exceptions
                }
            }
            blurListener = null
        }
        super.onDestroy()
    }

    private companion object {
        const val BLUR_BEHIND_RADIUS_PX = 32
    }
}
