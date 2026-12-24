package dev.chopchop.search.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.R
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.theme.SignalRed

@Composable
internal fun SearchIndexBentoRow(
    enabledCategories: Set<SearchCategory>,
    onCategoryToggled: (SearchCategory, Boolean) -> Unit,
    hasUsageAccessPermission: Boolean,
    onRequestUsageAccess: () -> Unit,
    availableApps: List<AppItem>,
    hiddenApps: Set<String>,
    usageHistoryCleared: Boolean,
    onClearUsageHistory: () -> Unit,
    onToggleAppHidden: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showHideAppsDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().testTag("search_index_bento"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_search_index_section),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )

        SearchCategory.entries.chunked(2).forEach { rowCategories ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowCategories.forEach { category ->
                    SearchCategoryTile(
                        category = category,
                        isChecked = enabledCategories.contains(category),
                        onClick = { onCategoryToggled(category, !enabledCategories.contains(category)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (enabledCategories.contains(SearchCategory.APPS)) {
            UsageAccessCard(hasUsageAccessPermission = hasUsageAccessPermission, onClick = onRequestUsageAccess)
        }

        Text(
            text = stringResource(R.string.settings_search_privacy_section),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )

        SearchPrivacyControlsCard(
            hiddenCount = hiddenApps.size,
            usageHistoryCleared = usageHistoryCleared,
            onHideAppsClick = { showHideAppsDialog = true },
            onClearUsageHistory = onClearUsageHistory,
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface))
            Text(
                text = stringResource(R.string.privacy_guarantee),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("privacy_guarantee_text"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (showHideAppsDialog) {
        HideAppsDialog(
            availableApps = availableApps,
            hiddenApps = hiddenApps,
            onToggleAppHidden = onToggleAppHidden,
            onDismiss = { showHideAppsDialog = false },
        )
    }
}

@Composable
private fun SearchCategoryTile(
    category: SearchCategory,
    isChecked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val surfaceColor = if (isChecked) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.background
    val dotColor = if (isChecked) SignalRed else MaterialTheme.colorScheme.onSurfaceVariant
    val titleColor = if (isChecked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val subColor = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.large)
                .toggleable(
                    value = isChecked,
                    role = Role.Switch,
                    onValueChange = { onClick() },
                ).testTag("search_category_switch_${category.name.lowercase()}"),
        shape = MaterialTheme.shapes.large,
        color = surfaceColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Column {
                Text(
                    text = stringResource(category.labelRes),
                    fontSize = 15.sp,
                    fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Medium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text =
                        if (isChecked) {
                            stringResource(R.string.settings_category_active)
                        } else {
                            stringResource(R.string.settings_category_off)
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun UsageAccessCard(
    hasUsageAccessPermission: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("app_switcher_usage_access_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val dotColor =
                if (hasUsageAccessPermission) {
                    SignalRed
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_usage_access_title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text =
                        if (hasUsageAccessPermission) {
                            stringResource(R.string.settings_usage_access_active)
                        } else {
                            stringResource(R.string.settings_usage_access_inactive)
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SearchPrivacyControlsCard(
    hiddenCount: Int,
    usageHistoryCleared: Boolean,
    onHideAppsClick: () -> Unit,
    onClearUsageHistory: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("search_privacy_controls_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag("hide_apps_row")
                        .clickable(onClick = onHideAppsClick)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_hide_apps_title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text =
                        if (hiddenCount == 0) {
                            stringResource(R.string.settings_hide_apps_none)
                        } else {
                            stringResource(R.string.settings_hide_apps_count, hiddenCount)
                        },
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag("clear_usage_history_row")
                        .clickable(onClick = onClearUsageHistory)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_clear_usage_history),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (usageHistoryCleared) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_usage_history_cleared),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("usage_history_cleared_label"),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
