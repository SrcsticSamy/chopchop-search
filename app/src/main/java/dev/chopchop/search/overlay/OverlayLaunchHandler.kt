package dev.chopchop.search.overlay

import androidx.annotation.StringRes
import dev.chopchop.search.R
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.SearchCatalog
import dev.chopchop.search.search.SettingItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Dispatches item launches against [SearchCatalog], records usage telemetry asynchronously,
 * and signals dismissal when a launch succeeds.
 */
internal class OverlayLaunchHandler(
    private val searchCatalog: SearchCatalog,
    private val settingsRepository: SettingsRepository,
    private val telemetryScope: CoroutineScope,
    private val searchDispatcher: CoroutineDispatcher,
    private val onDismiss: () -> Unit,
    private val onShowToast: (Int) -> Unit = {},
) {
    private inline fun recordAndDismiss(
        launched: Boolean,
        @StringRes errorToastRes: Int,
        crossinline recordUsage: suspend () -> Unit = {},
    ) {
        if (!launched) {
            onShowToast(errorToastRes)
            return
        }
        telemetryScope.launch(searchDispatcher) { recordUsage() }
        onDismiss()
    }

    fun launchApp(appItem: AppItem) {
        recordAndDismiss(
            searchCatalog.launchApp(appItem),
            R.string.overlay_error_launch_app,
        ) { settingsRepository.recordAppLaunch(appItem.packageName) }
    }

    fun dialContact(contact: ContactItem) {
        recordAndDismiss(
            searchCatalog.dialContact(contact),
            R.string.overlay_error_launch_app,
        ) { settingsRepository.recordContactUse(contact.id) }
    }

    fun messageContact(contact: ContactItem) {
        recordAndDismiss(
            searchCatalog.messageContact(contact),
            R.string.overlay_error_launch_app,
        ) { settingsRepository.recordContactUse(contact.id) }
    }

    fun openFile(fileItem: FileItem) {
        if (searchCatalog.openFile(fileItem)) {
            onDismiss()
        } else {
            onShowToast(R.string.overlay_error_open_file)
        }
    }

    fun launchSetting(settingItem: SettingItem) {
        recordAndDismiss(
            searchCatalog.launchSetting(settingItem),
            R.string.overlay_error_open_setting,
        ) { settingsRepository.recordSettingLaunch(settingItem.id) }
    }

    fun handleImeGo(
        currentState: OverlayUiState,
        selection: CategorySelectionState,
        visibleCategory: SearchCategory?,
    ) {
        val target =
            OverlayAutoJumpReducer.resolveImeGoCategory(
                currentState = currentState,
                selection = selection,
                visibleCategory = visibleCategory,
            )
        when (target) {
            SearchCategory.APPS -> {
                val app = if (currentState.query.isBlank()) currentState.zeroStateApps.firstOrNull() else currentState.topApp
                if (app != null) launchApp(app)
            }
            SearchCategory.SETTINGS -> {
                val setting = currentState.topSetting ?: return
                launchSetting(setting)
            }
            SearchCategory.CONTACTS -> {
                if (currentState.query.isBlank()) return
                val contact = currentState.topContact ?: return
                dialContact(contact)
            }
            SearchCategory.FILES -> {
                val file = currentState.topFile ?: return
                openFile(file)
            }
        }
    }
}
