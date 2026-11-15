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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.search.AppItem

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
    var showHideAppsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().testTag("search_index_bento"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Search index",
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
            text = "Search privacy",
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
                text = "100% on-device, no internet permission",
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
    val dotColor = if (isChecked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val titleColor = if (isChecked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val subColor = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        modifier = modifier.testTag("search_category_switch_${category.name.lowercase()}").semantics { role = Role.Switch },
        shape = MaterialTheme.shapes.large,
        color = surfaceColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Column {
                Text(
                    text = category.label,
                    fontSize = 15.sp,
                    fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Medium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isChecked) "Active" else "Off",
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
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "App Switcher (Recent Apps)",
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
                            "Usage access active · Showing open apps"
                        } else {
                            "Tap to grant optional Usage Access for open apps"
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
                    text = "Hide apps from search",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hiddenCount == 0) "None" else "$hiddenCount hidden",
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
                    text = "Clear usage history",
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
                        text = "Usage history cleared",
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

@Composable
private fun HideAppsDialog(
    availableApps: List<AppItem>,
    hiddenApps: Set<String>,
    onToggleAppHidden: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredApps =
        remember(availableApps, searchQuery) {
            val sorted = availableApps.sortedBy { it.lowercaseLabel }
            if (searchQuery.isBlank()) sorted else sorted.filter { it.label.contains(searchQuery.trim(), ignoreCase = true) }
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hide apps from search") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search apps...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hide_apps_search_field"),
                )
                if (filteredApps.isEmpty()) {
                    Text(
                        text = "No matching apps",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isHidden = app.packageName in hiddenApps
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggleAppHidden(app.packageName, !isHidden) }
                                        .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = app.label,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Checkbox(
                                    checked = isHidden,
                                    onCheckedChange = { checked -> onToggleAppHidden(app.packageName, checked) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}
