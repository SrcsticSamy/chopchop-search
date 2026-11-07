package dev.chopchop.search.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.SettingItem

@Composable
internal fun AppsCategoryPage(
    query: String,
    searchResults: List<AppItem>,
    topApp: AppItem?,
    remainingApps: List<AppItem>,
    zeroStateApps: List<AppItem>,
    isAppsCategoryEnabled: Boolean,
    isNarrowScreen: Boolean,
    onAppClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier,
    isCurrentPage: () -> Boolean = { true },
) {
    val isCurrent by remember(isCurrentPage) { derivedStateOf(isCurrentPage) }
    if (query.isBlank()) {
        if (isAppsCategoryEnabled && zeroStateApps.isNotEmpty()) {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Recent & Frequent",
                    style =
                        TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.SansSerif,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    modifier = Modifier.padding(start = 4.dp),
                )

                Row(
                    modifier =
                        Modifier
                            .testTag("zero_state_row")
                            .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    zeroStateApps.take(4).forEach { app ->
                        ZeroStateAppItem(
                            app = app,
                            onClick = { onAppClick(app) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        } else {
            EmptyCategoryState(
                message = "No recent apps",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_apps",
                modifier = modifier,
            )
        }
    } else {
        if (searchResults.isEmpty()) {
            EmptyCategoryState(
                message = "No matches for \"$query\"",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_apps",
                modifier = modifier,
            )
        } else {
            val chunkedApps =
                remember(remainingApps, isNarrowScreen) {
                    remainingApps.chunked(if (isNarrowScreen) 1 else 2)
                }
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .testTag(if (isCurrent) "results_list" else "results_list_apps")
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                if (topApp != null) {
                    item(key = "top_app_hero", contentType = "top_app_hero") {
                        TopAppHeroCard(
                            app = topApp,
                            onClick = { onAppClick(topApp) },
                        )
                    }
                }
                items(
                    items = chunkedApps,
                    key = { pair ->
                        if (pair.size == 1) {
                            "${pair[0].packageName}/${pair[0].className}"
                        } else {
                            "${pair[0].packageName}/${pair[0].className}, ${pair[1].packageName}/${pair[1].className}"
                        }
                    },
                    contentType = { "app_row" },
                ) { pair ->
                    if (pair.size == 1) {
                        CompactAppPill(
                            app = pair[0],
                            onClick = { onAppClick(pair[0]) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CompactAppPill(
                                app = pair[0],
                                onClick = { onAppClick(pair[0]) },
                                modifier = Modifier.weight(1f),
                            )
                            CompactAppPill(
                                app = pair[1],
                                onClick = { onAppClick(pair[1]) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsCategoryPage(
    query: String,
    settingResults: List<SettingItem>,
    topSetting: SettingItem?,
    remainingSettings: List<SettingItem>,
    zeroStateSettings: List<SettingItem>,
    isSettingsCategoryEnabled: Boolean,
    onSettingClick: (SettingItem) -> Unit,
    modifier: Modifier = Modifier,
    isCurrentPage: () -> Boolean = { true },
) {
    val isCurrent by remember(isCurrentPage) { derivedStateOf(isCurrentPage) }
    if (query.isBlank()) {
        if (isSettingsCategoryEnabled && zeroStateSettings.isNotEmpty()) {
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .testTag(if (isCurrent) "results_list" else "results_list_settings")
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                item(key = "zero_settings_header", contentType = "header") {
                    Text(
                        text = "Quick Settings",
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                items(
                    items = zeroStateSettings.take(4),
                    key = { "zero_setting_${it.id}" },
                    contentType = { "setting_row" },
                ) { setting ->
                    SettingRow(
                        setting = setting,
                        onClick = { onSettingClick(setting) },
                    )
                }
            }
        } else {
            EmptyCategoryState(
                message = "Search system settings",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_settings",
                modifier = modifier,
            )
        }
    } else {
        if (settingResults.isEmpty()) {
            EmptyCategoryState(
                message = "No matches for \"$query\"",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_settings",
                modifier = modifier,
            )
        } else {
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .testTag(if (isCurrent) "results_list" else "results_list_settings")
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                if (topSetting != null) {
                    item(key = "top_setting_hero", contentType = "top_setting_hero") {
                        TopSettingHeroCard(
                            setting = topSetting,
                            onClick = { onSettingClick(topSetting) },
                        )
                    }
                }
                items(
                    items = remainingSettings,
                    key = { "setting_${it.id}" },
                    contentType = { "setting_row" },
                ) { setting ->
                    SettingRow(
                        setting = setting,
                        onClick = { onSettingClick(setting) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ContactsCategoryPage(
    query: String,
    contactResults: List<ContactItem>,
    topContact: ContactItem?,
    remainingContacts: List<ContactItem>,
    zeroStateContacts: List<ContactItem>,
    isContactsCategoryEnabled: Boolean,
    onContactCall: (ContactItem) -> Unit,
    onContactSms: (ContactItem) -> Unit,
    modifier: Modifier = Modifier,
    isCurrentPage: () -> Boolean = { true },
) {
    val isCurrent by remember(isCurrentPage) { derivedStateOf(isCurrentPage) }
    if (query.isBlank()) {
        if (isContactsCategoryEnabled && zeroStateContacts.isNotEmpty()) {
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .testTag(if (isCurrent) "results_list" else "results_list_contacts")
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                item(key = "zero_contacts_header", contentType = "header") {
                    Text(
                        text = "Quick Contacts",
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                items(
                    items = zeroStateContacts.take(4),
                    key = { "zero_contact_${it.id}_${it.phoneNumber}" },
                    contentType = { "contact_row" },
                ) { contact ->
                    ContactRow(
                        contact = contact,
                        onClick = { onContactCall(contact) },
                        onCallClick = { onContactCall(contact) },
                        onSmsClick = { onContactSms(contact) },
                    )
                }
            }
        } else {
            EmptyCategoryState(
                message = "Search contacts",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_contacts",
                modifier = modifier,
            )
        }
    } else {
        if (contactResults.isEmpty()) {
            EmptyCategoryState(
                message = "No matches for \"$query\"",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_contacts",
                modifier = modifier,
            )
        } else {
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .testTag(if (isCurrent) "results_list" else "results_list_contacts")
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                if (topContact != null) {
                    item(key = "top_contact_hero", contentType = "top_contact_hero") {
                        TopContactHeroCard(
                            contact = topContact,
                            onClick = { onContactCall(topContact) },
                            onCallClick = { onContactCall(topContact) },
                            onSmsClick = { onContactSms(topContact) },
                        )
                    }
                }
                items(
                    items = remainingContacts,
                    key = { "contact_${it.id}_${it.phoneNumber}" },
                    contentType = { "contact_row" },
                ) { contact ->
                    ContactRow(
                        contact = contact,
                        onClick = { onContactCall(contact) },
                        onCallClick = { onContactCall(contact) },
                        onSmsClick = { onContactSms(contact) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun FilesCategoryPage(
    query: String,
    fileResults: List<FileItem>,
    topFile: FileItem?,
    remainingFiles: List<FileItem>,
    zeroStateFiles: List<FileItem>,
    isFilesCategoryEnabled: Boolean,
    hasSearchedMoreFiles: Boolean,
    isSearchingMoreFiles: Boolean,
    onFileClick: (FileItem) -> Unit,
    onLoadMoreFilesClicked: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrentPage: () -> Boolean = { true },
) {
    val isCurrent by remember(isCurrentPage) { derivedStateOf(isCurrentPage) }
    if (query.isBlank()) {
        if (isFilesCategoryEnabled && zeroStateFiles.isNotEmpty()) {
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .testTag(if (isCurrent) "results_list" else "results_list_files")
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                item(key = "zero_files_header", contentType = "header") {
                    Text(
                        text = "Recent Files",
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                items(
                    items = zeroStateFiles.take(4),
                    key = { "zero_file_${it.id}_${it.path}" },
                    contentType = { "file_row" },
                ) { file ->
                    FileRow(
                        file = file,
                        onClick = { onFileClick(file) },
                    )
                }
            }
        } else {
            EmptyCategoryState(
                message = "Search files",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_files",
                modifier = modifier,
            )
        }
    } else {
        if (fileResults.isEmpty()) {
            EmptyCategoryState(
                message = "No matches for \"$query\"",
                showDeepSearch = isFilesCategoryEnabled && !hasSearchedMoreFiles && query.isNotBlank(),
                isSearchingMoreFiles = isSearchingMoreFiles,
                onDeepSearchClick = onLoadMoreFilesClicked,
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_files",
                modifier = modifier,
            )
        } else {
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .testTag(if (isCurrent) "results_list" else "results_list_files")
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                if (topFile != null) {
                    item(key = "top_file_hero", contentType = "top_file_hero") {
                        TopFileHeroCard(
                            file = topFile,
                            onClick = { onFileClick(topFile) },
                        )
                    }
                }
                items(
                    items = remainingFiles,
                    key = { "file_${it.id}_${it.path}" },
                    contentType = { "file_row" },
                ) { file ->
                    FileRow(
                        file = file,
                        onClick = { onFileClick(file) },
                    )
                }
                if (isFilesCategoryEnabled && !hasSearchedMoreFiles) {
                    item(key = "deep_file_search", contentType = "deep_file_search") {
                        DeepFileSearchButton(
                            isSearching = isSearchingMoreFiles,
                            onClick = onLoadMoreFilesClicked,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmptyCategoryState(
    message: String,
    modifier: Modifier = Modifier,
    showDeepSearch: Boolean = false,
    isSearchingMoreFiles: Boolean = false,
    onDeepSearchClick: () -> Unit = {},
    emptyTag: String = "empty_state_text",
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DotMatrixGlyph(
            modifier = Modifier.size(24.dp),
            accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
        )
        Text(
            text = message,
            style =
                TextStyle(
                    fontSize = 14.sp,
                    fontFamily = FontFamily.SansSerif,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                ),
            modifier = Modifier.testTag(emptyTag),
        )
        if (showDeepSearch) {
            DeepFileSearchButton(
                isSearching = isSearchingMoreFiles,
                onClick = onDeepSearchClick,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
