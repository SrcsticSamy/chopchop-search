package dev.chopchop.search.overlay

import android.app.Activity
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import java.util.function.Consumer

/**
 * Manages translucent overlay window appearance: Android 12+ cross-window blur,
 * IME animation tracking, IME show/hide, and zero-latency activity transitions.
 */
internal class OverlayWindowEffects(
    private val activity: Activity,
    private val isDismissing: () -> Boolean,
) {
    private var blurListener: Consumer<Boolean>? = null

    var isCrossWindowBlurActive by mutableStateOf(false)
        private set

    var imeTargetBottomPx by mutableIntStateOf(0)
        private set

    var isImeAnimating by mutableStateOf(false)
        private set

    private val window: Window
        get() = activity.window

    private val windowManager: WindowManager
        get() = activity.windowManager

    /**
     * Configures real-time window blur on Android 12+ (API 31+) while clearing static window dim
     * so Compose animates the backdrop scrim smoothly without a dim-to-blur flash.
     */
    fun setupWindowAppearance() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0f)
        ViewCompat.setWindowInsetsAnimationCallback(
            window.decorView,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onStart(
                    animation: WindowInsetsAnimationCompat,
                    bounds: WindowInsetsAnimationCompat.BoundsCompat,
                ): WindowInsetsAnimationCompat.BoundsCompat {
                    if ((animation.typeMask and WindowInsetsCompat.Type.ime()) != 0) {
                        isImeAnimating = true
                        if (!isDismissing() && bounds.upperBound.bottom > 0) {
                            imeTargetBottomPx = bounds.upperBound.bottom
                        }
                    }
                    return super.onStart(animation, bounds)
                }

                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>,
                ): WindowInsetsCompat = insets

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    if ((animation.typeMask and WindowInsetsCompat.Type.ime()) != 0) {
                        isImeAnimating = false
                        if (!isDismissing()) {
                            val settled =
                                ViewCompat
                                    .getRootWindowInsets(window.decorView)
                                    ?.getInsets(WindowInsetsCompat.Type.ime())
                                    ?.bottom ?: 0
                            if (settled > 0) imeTargetBottomPx = settled
                        }
                    }
                }
            },
        )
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
                if (isDismissing() || activity.isFinishing || activity.isDestroyed) return@Consumer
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
            window.attributes = window.attributes.apply { blurBehindRadius = BLUR_BEHIND_RADIUS_PX }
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
        if (!isDismissing()) {
            isCrossWindowBlurActive = false
        }
    }

    fun clearWindowBlur() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            removeBlurEffects()
        }
    }

    fun showImeIfActive() {
        if (!activity.isFinishing && !activity.isDestroyed && !isDismissing()) {
            WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.ime())
        }
    }

    fun hideIme() {
        WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.ime())
    }

    /**
     * Suppresses default system activity enter animations for zero-latency presentation.
     */
    fun suppressEnterTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)
        }
    }

    /**
     * Suppresses default system activity exit animations for zero-latency dismissal.
     */
    fun suppressExitTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)
        }
    }

    fun release() {
        ViewCompat.setWindowInsetsAnimationCallback(window.decorView, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurListener?.let { runCatching { windowManager.removeCrossWindowBlurEnabledListener(it) } }
            blurListener = null
        }
    }

    private companion object {
        const val BLUR_BEHIND_RADIUS_PX = 32
    }
}
