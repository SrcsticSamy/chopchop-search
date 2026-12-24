package dev.chopchop.search.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.chopchop.search.R
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.theme.SignalRed
import kotlin.math.abs

@Composable
internal fun BentoCategoryTabBar(
    categories: List<SearchCategory>,
    currentPage: () -> Int,
    matchCounts: Map<SearchCategory, Int>,
    query: String,
    isScrollInProgress: () -> Boolean = { false },
    currentPageOffsetFraction: () -> Float = { 0f },
    onCategorySelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val current = currentPage()
    val currentPosition = current + currentPageOffsetFraction()
    val scrolling = isScrollInProgress()
    val hasResultsStateDesc = stringResource(R.string.overlay_tab_has_results)

    LaunchedEffect(current, scrolling) {
        if (!scrolling && categories.isNotEmpty() && scrollState.maxValue > 0) {
            val progress = current.toFloat() / (categories.size - 1).coerceAtLeast(1)
            val targetScroll = (scrollState.maxValue * progress).toInt()
            scrollState.animateScrollTo(targetScroll)
        }
    }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag("bento_category_tab_bar")
                .horizontalScroll(scrollState)
                .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        categories.forEachIndexed { index, category ->
            val isSelected = index == current
            val count = matchCounts[category] ?: 0
            val hasMatches = count > 0
            val isTabEnabled = query.isBlank() || hasMatches || isSelected
            val hasQueryMatches = query.isNotBlank() && hasMatches
            val showLedDot = isSelected || hasQueryMatches

            val pillAlpha = if (!isTabEnabled) 0.38f else 1f
            val selectionFraction = (1f - abs(currentPosition - index)).coerceIn(0f, 1f)
            val pillBackground =
                lerp(
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    MaterialTheme.colorScheme.primary,
                    selectionFraction,
                )
            val contentColor =
                lerp(
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    MaterialTheme.colorScheme.onPrimary,
                    selectionFraction,
                )
            val borderAlpha = lerp(0.55f, 0f, selectionFraction)
            val borderStroke =
                if (borderAlpha > 0.01f) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = borderAlpha))
                } else {
                    null
                }

            Surface(
                onClick = { onCategorySelected(index) },
                enabled = isTabEnabled,
                modifier =
                    Modifier
                        .minimumInteractiveComponentSize()
                        .wrapContentWidth()
                        .heightIn(min = 34.dp)
                        .alpha(pillAlpha)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                            if (hasQueryMatches) {
                                stateDescription = hasResultsStateDesc
                            }
                        }.testTag("category_pill_${category.name.lowercase()}"),
                shape = RoundedCornerShape(17.dp),
                color = pillBackground,
                border = borderStroke,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(category.labelRes),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = contentColor,
                        maxLines = 1,
                    )
                    if (showLedDot) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Box(
                            modifier =
                                Modifier
                                    .size(5.dp)
                                    .background(color = SignalRed, shape = CircleShape),
                        )
                    }
                }
            }
        }
    }
}
