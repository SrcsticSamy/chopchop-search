package dev.chopchop.search.overlay

import android.content.res.Configuration
import android.graphics.drawable.Drawable
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.FileType
import dev.chopchop.search.search.formatFileSize
import dev.chopchop.search.theme.ChopChopTheme

/**
 * Root Spotlight overlay composable rendering the search pill and progressive results.
 *
 * FE Analogy: Modal Portal with backdrop click detection (scrim), autoFocus controlled input,
 * and accordion-style progressive disclosure container.
 */
@Composable
fun OverlayScreen(
    uiState: OverlayUiState,
    onQueryChanged: (String) -> Unit,
    onClearQuery: () -> Unit,
    onAppClicked: (AppItem) -> Unit,
    onImeGoTriggered: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onContactDialClicked: (ContactItem) -> Unit = {},
    onContactMessageClicked: (ContactItem) -> Unit = {},
    onFileClicked: (FileItem) -> Unit = {},
    onLoadMoreFilesClicked: () -> Unit = {},
) {
    val scrimInteractionSource = remember { MutableInteractionSource() }
    val cardInteractionSource = remember { MutableInteractionSource() }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var localQuery by rememberSaveable { mutableStateOf(uiState.query) }
    LaunchedEffect(uiState.query) {
        if (uiState.query.isEmpty() && localQuery.isNotEmpty()) {
            localQuery = ""
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    // Fullscreen scrim: tapping backdrop dismisses the overlay
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = scrimInteractionSource,
                    indication = null,
                    onClick = onDismiss,
                ),
    ) {
        // Floating pill search bar positioned in upper-middle third
        Surface(
            modifier =
                Modifier
                    .padding(top = 96.dp, start = 16.dp, end = 16.dp)
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .clickable(
                        interactionSource = cardInteractionSource,
                        indication = null,
                        onClick = { /* Consume click to prevent scrim dismissal */ },
                    ).animateContentSize(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Search Input Pill
                TextField(
                    value = localQuery,
                    onValueChange = { newText ->
                        localQuery = newText
                        onQueryChanged(newText)
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    placeholder = {
                        Text(
                            text = "Search apps, contacts, files...",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    trailingIcon = {
                        if (localQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                localQuery = ""
                                onClearQuery()
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onImeGoTriggered() }),
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                )

                // Progressive disclosure section
                if (localQuery.isBlank()) {
                    // Zero-State: 4 quick-launch app icons
                    if (uiState.isAppsCategoryEnabled && uiState.zeroStateApps.isNotEmpty()) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        )
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            uiState.zeroStateApps.forEach { app ->
                                ZeroStateAppItem(
                                    app = app,
                                    onClick = { onAppClicked(app) },
                                )
                            }
                        }
                    }
                } else {
                    // Expanded State: Top hit + Apps + Contacts + Files
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )

                    val allCategoriesDisabled =
                        !uiState.isAppsCategoryEnabled &&
                            !uiState.isContactsCategoryEnabled &&
                            !uiState.isFilesCategoryEnabled

                    if (allCategoriesDisabled) {
                        EmptyStateNotice(message = "All search categories are disabled in settings.")
                    } else if (
                        uiState.searchResults.isEmpty() &&
                        uiState.contactResults.isEmpty() &&
                        uiState.fileResults.isEmpty()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            EmptyStateNotice(message = "No matching results found for \"${uiState.query}\".")
                            if (uiState.isFilesCategoryEnabled && !uiState.hasSearchedMoreFiles) {
                                TextButton(
                                    onClick = onLoadMoreFilesClicked,
                                    modifier = Modifier.padding(bottom = 12.dp),
                                ) {
                                    Text(
                                        text =
                                            if (uiState.isSearchingMoreFiles) {
                                                "Searching all device files..."
                                            } else {
                                                "Search all device files"
                                            },
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 420.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 8.dp),
                        ) {
                            // 1. Top Hit Card (SPEC §4.2)
                            uiState.topHit?.let { topHit ->
                                TopHitCard(
                                    app = topHit,
                                    onClick = { onAppClicked(topHit) },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }

                            // 2. Apps Section (SPEC §4.2)
                            if (uiState.isAppsCategoryEnabled && uiState.searchResults.isNotEmpty()) {
                                SectionHeader(
                                    icon = Icons.Default.Apps,
                                    title = "APPS (${uiState.searchResults.size})",
                                )
                                uiState.searchResults.forEach { app ->
                                    SearchResultRow(
                                        app = app,
                                        onClick = { onAppClicked(app) },
                                    )
                                }
                            }

                            // 3. Contacts Section (SPEC §4.2)
                            if (uiState.isContactsCategoryEnabled && uiState.contactResults.isNotEmpty()) {
                                SectionHeader(
                                    icon = Icons.Default.Person,
                                    title = "CONTACTS (${uiState.contactResults.size})",
                                )
                                uiState.contactResults.forEach { contact ->
                                    ContactResultRow(
                                        contact = contact,
                                        onClick = { onContactDialClicked(contact) },
                                        onDialClick = { onContactDialClicked(contact) },
                                        onMessageClick = { onContactMessageClicked(contact) },
                                    )
                                }
                            }

                            // 4. Files Section (SPEC §4.2)
                            if (uiState.isFilesCategoryEnabled && uiState.fileResults.isNotEmpty()) {
                                SectionHeader(
                                    icon = Icons.Default.Description,
                                    title = "FILES (${uiState.fileResults.size})",
                                )
                                uiState.fileResults.forEach { file ->
                                    FileResultRow(
                                        file = file,
                                        onClick = { onFileClicked(file) },
                                    )
                                }
                            }

                            if (uiState.isFilesCategoryEnabled && !uiState.hasSearchedMoreFiles) {
                                TextButton(
                                    onClick = onLoadMoreFilesClicked,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text =
                                            if (uiState.isSearchingMoreFiles) {
                                                "Searching all device files..."
                                            } else {
                                                "Load more files (search entire storage)"
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * App Icon renderer converting Android [Drawable] to Compose [ImageBitmap] with fallback.
 */
@Composable
fun AppIcon(
    drawable: Drawable?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val bitmap =
        remember(drawable) {
            drawable?.let {
                try {
                    it.toBitmap(width = 96, height = 96).asImageBitmap()
                } catch (_: Exception) {
                    null
                }
            }
        }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier.clip(RoundedCornerShape(12.dp)),
        )
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun ZeroStateAppItem(
    app: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .width(68.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(
            drawable = app.icon,
            contentDescription = app.label,
            modifier = Modifier.size(46.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = app.label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TopHitCard(
    app: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            ),
        onClick = onClick,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(
                drawable = app.icon,
                contentDescription = app.label,
                modifier = Modifier.size(44.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "TOP HIT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Press Enter or tap to launch",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                contentDescription = "Launch",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SearchResultRow(
    app: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            drawable = app.icon,
            contentDescription = app.label,
            modifier = Modifier.size(38.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ContactResultRow(
    contact: ContactItem,
    onClick: () -> Unit,
    onDialClick: () -> Unit,
    onMessageClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(38.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = contact.monogram,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = contact.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = contact.phoneNumber,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDialClick) {
            Icon(
                imageVector = Icons.Default.Call,
                contentDescription = "Call ${contact.displayName}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onMessageClick) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Message,
                contentDescription = "Message ${contact.displayName}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun FileResultRow(
    file: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fileIcon =
        when (file.fileType) {
            FileType.PDF -> Icons.Default.PictureAsPdf
            FileType.IMAGE -> Icons.Default.Image
            FileType.AUDIO -> Icons.Default.AudioFile
            FileType.VIDEO -> Icons.Default.VideoFile
            FileType.CODE -> Icons.Default.Code
            FileType.ARCHIVE -> Icons.Default.FolderZip
            FileType.DOCUMENT, FileType.OTHER -> Icons.Default.Description
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(38.dp),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = fileIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${formatFileSize(file.sizeBytes)} • ${file.parentDirectory}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyStateNotice(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(name = "Zero-State Light", showBackground = true)
@Composable
private fun OverlayScreenZeroStatePreviewLight() {
    val sampleApps =
        listOf(
            AppItem(label = "Camera", packageName = "com.android.camera", className = "CameraActivity"),
            AppItem(label = "Chrome", packageName = "com.android.chrome", className = "Main"),
            AppItem(label = "Maps", packageName = "com.google.android.apps.maps", className = "MapsActivity"),
            AppItem(label = "Spotify", packageName = "com.spotify.music", className = "MainActivity"),
        )
    ChopChopTheme {
        OverlayScreen(
            uiState = OverlayUiState(query = "", zeroStateApps = sampleApps),
            onQueryChanged = {},
            onClearQuery = {},
            onAppClicked = {},
            onImeGoTriggered = {},
            onDismiss = {},
        )
    }
}

@Preview(
    name = "Expanded State Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun OverlayScreenExpandedPreviewDark() {
    val sampleTopHit =
        AppItem(label = "Chrome", packageName = "com.android.chrome", className = "Main")
    val sampleApps =
        listOf(
            sampleTopHit,
            AppItem(label = "Chromium", packageName = "org.chromium.chrome", className = "Main"),
        )
    ChopChopTheme {
        OverlayScreen(
            uiState =
                OverlayUiState(
                    query = "chr",
                    searchResults = sampleApps,
                    topHit = sampleTopHit,
                ),
            onQueryChanged = {},
            onClearQuery = {},
            onAppClicked = {},
            onImeGoTriggered = {},
            onDismiss = {},
        )
    }
}
