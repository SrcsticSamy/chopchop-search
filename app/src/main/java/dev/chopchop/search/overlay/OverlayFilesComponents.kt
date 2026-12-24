package dev.chopchop.search.overlay

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.R
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.formatFileSize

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
    deepFileMatchCount: Int = 0,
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
                        text = stringResource(R.string.overlay_files_recent),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                items(
                    items = zeroStateFiles.take(4),
                    key = { "zero_file_${it.id}_${it.path}" },
                    contentType = { "file_row" },
                ) { file ->
                    FileRow(file = file, onClick = { onFileClick(file) })
                }
            }
        } else {
            EmptyCategoryState(
                message = stringResource(R.string.overlay_files_empty),
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_files",
                modifier = modifier,
            )
        }
    } else {
        if (fileResults.isEmpty()) {
            EmptyCategoryState(
                message = stringResource(R.string.overlay_no_matches, query),
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_files",
                modifier = modifier,
            ) {
                if (isFilesCategoryEnabled && (!hasSearchedMoreFiles || isSearchingMoreFiles) && query.isNotBlank()) {
                    DeepFileSearchButton(
                        isSearching = isSearchingMoreFiles,
                        onClick = onLoadMoreFilesClicked,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                } else if (isFilesCategoryEnabled && hasSearchedMoreFiles && !isSearchingMoreFiles && deepFileMatchCount == 0) {
                    Text(
                        text = stringResource(R.string.overlay_files_no_additional),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        } else {
            val listState = rememberLazyListState()
            LaunchedEffect(query) { listState.scrollToItem(0) }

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
                        TopFileHeroCard(file = topFile, onClick = { onFileClick(topFile) })
                    }
                }
                items(
                    items = remainingFiles,
                    key = { "file_${it.id}_${it.path}" },
                    contentType = { "file_row" },
                ) { file ->
                    FileRow(file = file, onClick = { onFileClick(file) })
                }
                if (isFilesCategoryEnabled && (!hasSearchedMoreFiles || isSearchingMoreFiles)) {
                    item(key = "deep_file_search", contentType = "deep_file_search") {
                        DeepFileSearchButton(
                            isSearching = isSearchingMoreFiles,
                            onClick = onLoadMoreFilesClicked,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                } else if (isFilesCategoryEnabled && hasSearchedMoreFiles && !isSearchingMoreFiles && deepFileMatchCount == 0) {
                    item(key = "no_additional_files", contentType = "feedback") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.overlay_files_no_additional),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TopFileHeroCard(
    file: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val defaultExt = stringResource(R.string.overlay_file_default_ext)
    val extension =
        remember(file.displayName, defaultExt) {
            file.displayName
                .substringAfterLast('.', defaultExt)
                .take(4)
                .uppercase()
        }

    Surface(
        onClick = onClick,
        modifier = modifier.testTag("top_file_card").fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(modifier = Modifier.size(48.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = extension,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, letterSpacing = 0.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                TopMatchLabel()
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.overlay_file_meta, formatFileSize(file.sizeBytes), file.parentDirectory),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 0.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            HeroEnterBadge()
        }
    }
}

@Composable
internal fun FileRow(
    file: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val defaultExt = stringResource(R.string.overlay_file_default_ext)
    val extension =
        remember(file.displayName, defaultExt) {
            file.displayName
                .substringAfterLast('.', defaultExt)
                .take(4)
                .uppercase()
        }

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
                Text(
                    text = extension,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = file.displayName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = formatFileSize(file.sizeBytes),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 0.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun DeepFileSearchButton(
    isSearching: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = !isSearching,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text =
                    if (isSearching) {
                        stringResource(R.string.overlay_files_searching_more)
                    } else {
                        stringResource(R.string.overlay_files_search_more)
                    },
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
