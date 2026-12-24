package dev.chopchop.search.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.chopchop.search.R
import dev.chopchop.search.search.SettingItem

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
                    SectionHeader(title = stringResource(R.string.overlay_settings_quick))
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
                message = stringResource(R.string.overlay_settings_empty),
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_settings",
                modifier = modifier,
            )
        }
    } else {
        if (settingResults.isEmpty()) {
            EmptyCategoryState(
                message = stringResource(R.string.overlay_no_matches, query),
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_settings",
                modifier = modifier,
            )
        } else {
            val listState = rememberLazyListState()
            LaunchedEffect(query) { listState.scrollToItem(0) }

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
internal fun TopSettingHeroCard(
    setting: SettingItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopHeroCardSurface(onClick = onClick, testTag = "top_setting_card", modifier = modifier) {
        OverlayHeroRow(
            leading = {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = resolveSettingIcon(setting),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            },
            title = setting.title,
            subtitle = setting.summary,
            subtitleStyle = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
internal fun SettingRow(
    setting: SettingItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OverlayResultRow(
        onClick = onClick,
        leading = {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = resolveSettingIcon(setting),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
        title = setting.title,
        subtitle = setting.summary,
        modifier = modifier,
    )
}
