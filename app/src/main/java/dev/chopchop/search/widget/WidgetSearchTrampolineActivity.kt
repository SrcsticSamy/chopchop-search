package dev.chopchop.search.widget

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.os.Build
import android.os.Bundle
import dev.chopchop.search.overlay.OverlayActivity

/**
 * Invisible no-display trampoline that forwards widget taps to [OverlayActivity]
 * with zero-animation flags so the launcher does not apply an app-open zoom transition.
 */
class WidgetSearchTrampolineActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val overlayIntent =
            Intent(this, OverlayActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                )
            }
        val options = ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
        startActivity(overlayIntent, options)
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
