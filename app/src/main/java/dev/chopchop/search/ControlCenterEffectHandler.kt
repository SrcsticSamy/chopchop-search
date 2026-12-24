package dev.chopchop.search

import android.Manifest
import android.app.ActivityOptions
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.core.content.FileProvider
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.overlay.OverlayActivity
import dev.chopchop.search.service.ChopChopMotionService
import dev.chopchop.search.settings.ControlCenterEffect
import java.io.File

internal class ControlCenterEffectHandler(
    private val activity: ComponentActivity,
    private val permissionLauncher: ActivityResultLauncher<String>,
) {
    private var requestedNotificationsOnce = false
    private var requestedContactsOnce = false
    private var pendingPermission: String? = null
    private var pendingPermissionHadRationale = false
    private var pendingPermissionLaunchElapsedMs = 0L

    fun onPermissionResult(granted: Boolean) {
        val perm = pendingPermission
        val hadRationale = pendingPermissionHadRationale
        val elapsedMs = SystemClock.elapsedRealtime() - pendingPermissionLaunchElapsedMs
        pendingPermission = null
        if (!granted &&
            perm != null &&
            !hadRationale &&
            !activity.shouldShowRequestPermissionRationale(perm) &&
            elapsedMs < AUTO_DENY_THRESHOLD_MS
        ) {
            if (perm == Manifest.permission.POST_NOTIFICATIONS) {
                openAppNotificationSettings()
            } else {
                openAppDetailsSettings()
            }
        }
    }

    fun handle(effect: ControlCenterEffect) {
        when (effect) {
            is ControlCenterEffect.SetMotionServiceEnabled -> {
                if (effect.enabled) {
                    ChopChopMotionService.start(activity)
                } else {
                    ChopChopMotionService.stop(activity)
                }
            }
            ControlCenterEffect.OpenOverlay -> {
                val intent =
                    Intent(activity, OverlayActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION,
                        )
                    }
                val options = ActivityOptions.makeCustomAnimation(activity, 0, 0).toBundle()
                activity.startActivity(intent, options)
            }
            ControlCenterEffect.ScheduleBackgroundOverlayTest -> {
                ChopChopMotionService.scheduleBackgroundOverlayTest(activity, BACKGROUND_TEST_DELAY_SECONDS)
            }
            is ControlCenterEffect.ShareCsvFile -> {
                shareFile(
                    file = effect.file,
                    mimeType = MIME_TYPE_CSV,
                    chooserTitle = activity.getString(R.string.share_sensor_csv_title),
                )
            }
            is ControlCenterEffect.ShareDiagnosticsLogFile -> {
                shareFile(
                    file = effect.file,
                    mimeType = MIME_TYPE_TEXT,
                    chooserTitle = activity.getString(R.string.share_diagnostics_log_title),
                    subject = activity.getString(R.string.share_diagnostics_log_subject),
                )
            }
            ControlCenterEffect.RequestOverlayPermission -> {
                activity.startActivity(
                    packageScopedIntent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                )
            }
            ControlCenterEffect.RequestNotificationPermission -> {
                requestNotificationPermission()
            }
            ControlCenterEffect.RequestBatteryExemption -> {
                startIntentWithFallback(
                    primary = packageScopedIntent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS),
                    fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    errorLabel = "battery optimization settings",
                )
            }
            ControlCenterEffect.OpenAppBatterySettings -> {
                openAppDetailsSettings()
            }
            ControlCenterEffect.RequestContactsPermission -> {
                requestContactsPermission()
            }
            ControlCenterEffect.RequestAllFilesPermission -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    startIntentWithFallback(
                        primary = packageScopedIntent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION),
                        fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                        errorLabel = "all files access settings",
                    )
                }
            }
            ControlCenterEffect.RequestUsageAccessPermission -> {
                startIntentWithFallback(
                    primary = packageScopedIntent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                    fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                    errorLabel = "usage access settings",
                )
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (requestedNotificationsOnce && !activity.shouldShowRequestPermissionRationale(permission)) {
            openAppNotificationSettings()
        } else {
            requestedNotificationsOnce = true
            launchPermissionRequest(permission)
        }
    }

    private fun requestContactsPermission() {
        val permission = Manifest.permission.READ_CONTACTS
        if (requestedContactsOnce && !activity.shouldShowRequestPermissionRationale(permission)) {
            openAppDetailsSettings()
        } else {
            requestedContactsOnce = true
            launchPermissionRequest(permission)
        }
    }

    private fun launchPermissionRequest(permission: String) {
        pendingPermission = permission
        pendingPermissionHadRationale = activity.shouldShowRequestPermissionRationale(permission)
        pendingPermissionLaunchElapsedMs = SystemClock.elapsedRealtime()
        permissionLauncher.launch(permission)
    }

    private fun packageScopedIntent(action: String): Intent = Intent(action, Uri.parse("package:${activity.packageName}"))

    private fun startIntentWithFallback(
        primary: Intent,
        fallback: Intent,
        errorLabel: String,
    ) {
        runCatching {
            activity.startActivity(primary)
        }.onFailure {
            runCatching {
                activity.startActivity(fallback)
            }.onFailure { e ->
                DiagnosticsLogger.warn(TAG, "Failed to open $errorLabel: ${e.message}")
            }
        }
    }

    private fun openAppDetailsSettings() {
        runCatching {
            activity.startActivity(packageScopedIntent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS))
        }.onFailure { e ->
            DiagnosticsLogger.warn(TAG, "Failed to open app details settings: ${e.message}")
        }
    }

    private fun openAppNotificationSettings() {
        runCatching {
            activity.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
                },
            )
        }.onFailure { e ->
            DiagnosticsLogger.warn(TAG, "Failed to open notification settings: ${e.message}")
            openAppDetailsSettings()
        }
    }

    private fun shareFile(
        file: File,
        mimeType: String,
        chooserTitle: String,
        subject: String? = null,
    ) {
        if (!file.exists()) return
        val uri =
            FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                file,
            )
        val shareIntent =
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (subject != null) {
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        activity.startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val AUTO_DENY_THRESHOLD_MS = 250L
        private const val BACKGROUND_TEST_DELAY_SECONDS = 3
        private const val MIME_TYPE_CSV = "text/csv"
        private const val MIME_TYPE_TEXT = "text/plain"
    }
}
