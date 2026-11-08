package dev.chopchop.search.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.search.AppItem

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
    recentSwitcherApps: List<AppItem> = emptyList(),
    isCurrentPage: () -> Boolean = { true },
) {
    val isCurrent by remember(isCurrentPage) { derivedStateOf(isCurrentPage) }
    if (query.isBlank()) {
        if (isAppsCategoryEnabled && (zeroStateApps.isNotEmpty() || recentSwitcherApps.isNotEmpty())) {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (zeroStateApps.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SectionHeader(title = "Frequent")
                        AppGridRow(
                            apps = zeroStateApps.take(4),
                            onAppClick = onAppClick,
                            modifier = Modifier.testTag("zero_state_row"),
                        )
                    }
                }

                if (recentSwitcherApps.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SectionHeader(title = "Recent Apps")
                        recentSwitcherApps.take(8).chunked(4).forEach { rowApps ->
                            AppGridRow(
                                apps = rowApps,
                                onAppClick = onAppClick,
                            )
                        }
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
internal fun TopAppHeroCard(
    app: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.testTag("top_hit_card").fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(
                icon = app.icon,
                contentDescription = app.label,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TOP APP",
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
                    text = app.label,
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
internal fun ZeroStateAppItem(
    app: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .widthIn(min = 64.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(),
                    onClick = onClick,
                ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.size(54.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Box(
                modifier = Modifier.fillMaxSize().padding(9.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = app.icon,
                    contentDescription = app.label,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = app.label,
            style =
                TextStyle(
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun CompactAppPill(
    app: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(
                icon = app.icon,
                contentDescription = app.label,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = app.label,
                style =
                    TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.SansSerif,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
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

@Composable
private fun AppGridRow(
    apps: List<AppItem>,
    onAppClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        apps.forEach { app ->
            ZeroStateAppItem(
                app = app,
                onClick = { onAppClick(app) },
                modifier = Modifier.weight(1f),
            )
        }
        for (i in 0 until (4 - apps.size)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
