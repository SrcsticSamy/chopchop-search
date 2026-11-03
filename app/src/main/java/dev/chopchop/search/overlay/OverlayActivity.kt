package dev.chopchop.search.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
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
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chopchop.search.data.DataStoreSettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.data.settingsDataStore
import dev.chopchop.search.search.DeviceContactsRepository
import dev.chopchop.search.search.DeviceFileRepository
import dev.chopchop.search.search.DeviceSystemSettingsRepository
import dev.chopchop.search.search.LauncherAppsRepository
import dev.chopchop.search.theme.ChopChopTheme
import java.util.function.Consumer

/**
 * Translucent, chrome-free overlay activity housing the ChopChop Spotlight search experience,
 * rendering with a system backdrop blur filter and touch-outside scrim dismissal.
 */
class OverlayActivity : ComponentActivity() {
    private var blurListener: Consumer<Boolean>? = null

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

    private val settingsRepository by lazy {
        DataStoreSettingsRepository(applicationContext.settingsDataStore)
    }

    private val appRepository by lazy {
        LauncherAppsRepository.getInstance(applicationContext)
    }

    private val contactRepository by lazy {
        DeviceContactsRepository.getInstance(applicationContext)
    }

    private val fileRepository by lazy {
        DeviceFileRepository.getInstance(applicationContext)
    }

    private val systemSettingsRepository by lazy {
        DeviceSystemSettingsRepository.getInstance(applicationContext)
    }

    private val viewModel: OverlayViewModel by viewModels {
        OverlayViewModel.provideFactory(
            appRepository = appRepository,
            settingsRepository = settingsRepository,
            contactRepository = contactRepository,
            fileRepository = fileRepository,
            systemSettingsRepository = systemSettingsRepository,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        suppressEnterTransitions()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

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
                initialValue = UserSettings(),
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
                    finish()
                }
            }

            ChopChopTheme(
                themeMode = userSettings.themeMode,
                dynamicColor = userSettings.dynamicColor,
            ) {
                OverlayScreen(
                    uiState = uiState,
                    onQueryChanged = viewModel::onQueryChanged,
                    onClearQuery = viewModel::onClearQuery,
                    onAppClicked = viewModel::onAppClicked,
                    onImeGoTriggered = viewModel::onImeGoTriggered,
                    onDismiss = { finish() },
                    onContactDialClicked = viewModel::onContactDialClicked,
                    onContactMessageClicked = viewModel::onContactMessageClicked,
                    onFileClicked = viewModel::onFileClicked,
                    onLoadMoreFilesClicked = viewModel::onLoadMoreFilesClicked,
                    onSettingClicked = viewModel::onSettingClicked,
                    onCategorySelected = viewModel::onCategorySelected,
                )
            }
        }
    }

    /**
     * Configures real-time window blur on Android 12+ (API 31+) with graceful fallback
     * to a dimmed scrim on Android 10-11 or when cross-window blur is disabled.
     */
    private fun setupWindowAppearance() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setupWindowBlur()
        } else {
            setupDimFallback()
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun setupWindowBlur() {
        val listener =
            Consumer<Boolean> { enabled ->
                if (enabled) {
                    applyBlurEffects()
                } else {
                    setupDimFallback()
                }
            }
        blurListener = listener

        try {
            windowManager.addCrossWindowBlurEnabledListener(listener)
        } catch (_: Exception) {
            setupDimFallback()
            return
        }

        if (windowManager.isCrossWindowBlurEnabled) {
            applyBlurEffects()
        } else {
            setupDimFallback()
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyBlurEffects() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        val params = window.attributes
        params.blurBehindRadius = 32
        window.attributes = params
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun removeBlurEffects() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        val params = window.attributes
        params.blurBehindRadius = 0
        window.attributes = params
    }

    private fun setupDimFallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            removeBlurEffects()
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.45f)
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            WindowCompat
                .getInsetsController(window, window.decorView)
                .show(WindowInsetsCompat.Type.ime())
        }
    }

    private fun refreshSourcesCheap() {
        val now = SystemClock.elapsedRealtime()
        val isStale = (now - lastFullRefreshMs) > REFRESH_TIMEOUT_MS
        val contactsDirty = contactRepository.isDirty()
        val filesDirty = fileRepository.isDirty()

        if (isStale) {
            lastFullRefreshMs = now
            viewModel.refreshSources()
        } else {
            if (contactsDirty) {
                contactRepository.refreshContacts()
            }
            if (filesDirty) {
                fileRepository.refreshFiles()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
        refreshSourcesCheap()
    }

    override fun onPause() {
        isVisible = false
        super.onPause()
    }

    override fun finish() {
        super.finish()
        suppressExitTransitions()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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

    companion object {
        @Volatile
        var isVisible: Boolean = false

        private const val REFRESH_TIMEOUT_MS = 30_000L

        @Volatile
        var lastFullRefreshMs: Long = 0L

        fun markFullRefresh(timestamp: Long = SystemClock.elapsedRealtime()) {
            lastFullRefreshMs = timestamp
        }
    }
}
