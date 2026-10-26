package dev.chopchop.search.overlay

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import java.util.function.Consumer

/**
 * Translucent, chrome-free overlay activity housing the ChopChop Spotlight search experience.
 *
 * FE Analogy: Similar to a high-priority Modal / Portal dialog rendering outside the primary view
 * hierarchy, with a backdrop blur filter and backdrop-click dismissal.
 */
class OverlayActivity : ComponentActivity() {
    private var blurListener: Consumer<Boolean>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        suppressEnterTransitions()
        super.onCreate(savedInstanceState)

        setupWindowAppearance()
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
                    removeBlurEffects()
                    setupDimFallback()
                }
            }
        blurListener = listener

        try {
            windowManager.addCrossWindowBlurEnabledListener(listener)
        } catch (_: Exception) {
            // In headless/unsupported environments, fall back to dim
            setupDimFallback()
        }

        if (windowManager.isCrossWindowBlurEnabled) {
            applyBlurEffects()
        } else {
            setupDimFallback()
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyBlurEffects() {
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        val params = window.attributes
        params.blurBehindRadius = 32
        window.attributes = params
        try {
            window.setBackgroundBlurRadius(40)
        } catch (_: Exception) {
            // Ignore if graphics driver rejects background blur radius
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun removeBlurEffects() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        val params = window.attributes
        params.blurBehindRadius = 0
        window.attributes = params
    }

    private fun setupDimFallback() {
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

    override fun finish() {
        super.finish()
        suppressExitTransitions()
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurListener?.let { listener ->
                try {
                    windowManager.removeCrossWindowBlurEnabledListener(listener)
                } catch (_: Exception) {
                    // Ignore cleanup exceptions
                }
            }
        }
        super.onDestroy()
    }
}
