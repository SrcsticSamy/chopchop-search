package dev.chopchop.search.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
internal fun TopSettingHeroCard(
    setting: SettingItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.testTag("top_setting_card").fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = resolveSettingIcon(setting),
                        contentDescription = setting.title,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TOP SETTING",
                    style =
                        TextStyle(
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = setting.title,
                    style =
                        TextStyle(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.SansSerif,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!setting.summary.isNullOrBlank()) {
                    Text(
                        text = setting.summary,
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontFamily = FontFamily.SansSerif,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "↵",
                    style =
                        TextStyle(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                )
            }
        }
    }
}

@Composable
internal fun SettingRow(
    setting: SettingItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = resolveSettingIcon(setting),
                        contentDescription = setting.title,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = setting.title,
                    style =
                        TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.SansSerif,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!setting.summary.isNullOrBlank()) {
                    Text(
                        text = setting.summary,
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontFamily = FontFamily.SansSerif,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier =
                    Modifier
                        .size(6.dp)
                        .background(NothingSignalRed.copy(alpha = 0.8f), CircleShape),
            )
        }
    }
}
