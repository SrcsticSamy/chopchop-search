package dev.chopchop.search.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import dev.chopchop.search.theme.NothingRed

@Composable
internal fun SearchIndexBentoRow(
    enabledCategories: Set<SearchCategory>,
    onCategoryToggled: (SearchCategory, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hasUsageAccessPermission: Boolean = false,
    onRequestUsageAccess: () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxWidth().testTag("search_index_bento"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "SEARCH INDEX",
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )

        val categories =
            listOf(
                SearchCategory.APPS to "Apps",
                SearchCategory.SETTINGS to "Settings",
                SearchCategory.CONTACTS to "Contacts",
                SearchCategory.FILES to "Files",
            )

        val chunked = categories.chunked(2)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            chunked.forEach { rowCategories ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowCategories.forEach { (cat, title) ->
                        val isChecked = enabledCategories.contains(cat)
                        Surface(
                            onClick = { onCategoryToggled(cat, !isChecked) },
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .testTag("search_category_switch_${cat.name.lowercase()}")
                                    .semantics { role = Role.Switch },
                            shape = RoundedCornerShape(24.dp),
                            color =
                                if (isChecked) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                },
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isChecked) {
                                                    NothingRed
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                },
                                            ),
                                )
                                Column {
                                    Text(
                                        text = title,
                                        fontSize = 15.sp,
                                        fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                                        color =
                                            if (isChecked) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                            },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isChecked) "Active" else "Off",
                                        fontSize = 12.sp,
                                        color =
                                            if (isChecked) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (enabledCategories.contains(SearchCategory.APPS)) {
            Surface(
                onClick = onRequestUsageAccess,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag("app_switcher_usage_access_card"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (hasUsageAccessPermission) {
                                        NothingRed
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                    )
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
                                    "Usage access active • Showing open apps"
                                } else {
                                    "Tap to grant optional Usage Access for open apps"
                                },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
