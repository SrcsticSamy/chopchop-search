package dev.chopchop.search.overlay

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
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
import kotlin.math.roundToInt

/**
 * Manages translucent overlay window appearance: Android 12+ cross-window blur,
 * IME animation tracking & persistence, touchability, and zero-latency activity transitions.
 */
internal class OverlayWindowEffects(
    private val activity: Activity,
    private val isDismissing: () -> Boolean,
) {
    private var blurListener: Consumer<Boolean>? = null
    private var lastAppliedBlurRadiusPx: Int = -1
    private var lastRequestedBlurProgress: Float = 0f

    var isCrossWindowBlurActive by mutableStateOf(false)
        private set

    var imeAnimatedBottomPx by mutableIntStateOf(0)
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
        setWindowTouchable(true)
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
                    }
                    return super.onStart(animation, bounds)
                }

                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>,
                ): WindowInsetsCompat {
                    val hasImeAnimation =
                        runningAnimations.any { (it.typeMask and WindowInsetsCompat.Type.ime()) != 0 }
                    if (hasImeAnimation && !isDismissing()) {
                        imeAnimatedBottomPx = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                    }
                    return insets
                }

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    if ((animation.typeMask and WindowInsetsCompat.Type.ime()) != 0) {
                        isImeAnimating = false
                        if (!isDismissing()) {
                            val rootInsets = ViewCompat.getRootWindowInsets(window.decorView)
                            val settledIme = rootInsets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
                            val navBar = rootInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
                            imeAnimatedBottomPx = settledIme
                            val isLandscape =
                                activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                            persistImeHeightPxIfValid(activity, isLandscape, settledIme, navBar)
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
                isCrossWindowBlurActive = enabled
                if (enabled) {
                    applyBlurRadius(quantizeBlurRadius(lastRequestedBlurProgress))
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

        val enabled = windowManager.isCrossWindowBlurEnabled
        isCrossWindowBlurActive = enabled
        if (enabled) {
            applyBlurRadius(quantizeBlurRadius(lastRequestedBlurProgress))
        } else {
            removeBlurEffects()
        }
    }

    fun setWindowBlurProgress(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        lastRequestedBlurProgress = clamped
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (!isCrossWindowBlurActive) {
            if (lastAppliedBlurRadiusPx > 0) {
                removeBlurEffects()
            }
            return
        }
        applyBlurRadius(quantizeBlurRadius(clamped))
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyBlurRadius(targetRadiusPx: Int) {
        val clampedRadius = targetRadiusPx.coerceIn(0, BLUR_BEHIND_RADIUS_PX)
        if (lastAppliedBlurRadiusPx == clampedRadius) return
        lastAppliedBlurRadiusPx = clampedRadius

        if (clampedRadius <= 0) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val params = window.attributes
            if (params.blurBehindRadius != 0) {
                params.blurBehindRadius = 0
                window.attributes = params
            }
        } else {
            val params = window.attributes
            val needsFlag = (params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) == 0
            if (needsFlag) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            }
            if (needsFlag || params.blurBehindRadius != clampedRadius) {
                window.attributes = window.attributes.apply { blurBehindRadius = clampedRadius }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun removeBlurEffects() {
        applyBlurRadius(0)
        if (!isDismissing()) {
            isCrossWindowBlurActive = false
        }
    }

    fun clearWindowBlur() {
        lastRequestedBlurProgress = 0f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyBlurRadius(0)
        }
    }

    fun setWindowTouchable(touchable: Boolean) {
        if (touchable) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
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

    internal companion object {
        const val BLUR_BEHIND_RADIUS_PX = 32
        const val IME_PREFS_NAME = "chopchop_overlay_ime"
        const val KEY_IME_PORTRAIT_PX = "ime_portrait_px"
        const val KEY_IME_LANDSCAPE_PX = "ime_landscape_px"

        internal fun quantizeBlurRadius(progress: Float): Int {
            val clamped = progress.coerceIn(0f, 1f)
            return (((clamped * BLUR_BEHIND_RADIUS_PX).roundToInt() / 2) * 2).coerceIn(0, BLUR_BEHIND_RADIUS_PX)
        }

        internal fun imePrefKey(isLandscape: Boolean): String =
            if (isLandscape) KEY_IME_LANDSCAPE_PX else KEY_IME_PORTRAIT_PX

        internal fun readPersistedImeHeightPx(
            context: Context,
            isLandscape: Boolean,
        ): Int =
            context
                .getSharedPreferences(IME_PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(imePrefKey(isLandscape), 0)

        internal fun persistImeHeightPxIfValid(
            context: Context,
            isLandscape: Boolean,
            imeBottomPx: Int,
            navBarBottomPx: Int,
        ) {
            if (imeBottomPx <= navBarBottomPx) return
            val prefs = context.getSharedPreferences(IME_PREFS_NAME, Context.MODE_PRIVATE)
            val key = imePrefKey(isLandscape)
            if (prefs.getInt(key, 0) != imeBottomPx) {
                prefs.edit().putInt(key, imeBottomPx).apply()
            }
        }
    }
}
