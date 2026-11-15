package dev.chopchop.search.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.theme.SignalRed

@Composable
internal fun BentoCategoryTabBar(
    categories: List<SearchCategory>,
    currentPage: () -> Int,
    matchCounts: Map<SearchCategory, Int>,
    query: String,
    isScrollInProgress: () -> Boolean = { false },
    onCategorySelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val current = currentPage()
    val scrolling = isScrollInProgress()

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
            val pillBackground =
                if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            val contentColor =
                if (isSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

            Surface(
                onClick = { onCategorySelected(index) },
                enabled = isTabEnabled,
                modifier =
                    Modifier
                        .wrapContentWidth()
                        .height(34.dp)
                        .alpha(pillAlpha)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }.testTag("category_pill_${category.name.lowercase()}"),
                shape = RoundedCornerShape(17.dp),
                color = pillBackground,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = category.label,
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.SansSerif,
                                color = contentColor,
                            ),
                        maxLines = 1,
                    )
                    if (showLedDot) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Box(
                            modifier =
                                Modifier
                                    .size(5.dp)
                                    .background(color = SignalRed, shape = CircleShape)
                                    .then(
                                        if (hasQueryMatches) {
                                            Modifier.semantics {
                                                contentDescription = "${category.label} has results"
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                        )
                    }
                }
            }
        }
    }
}
