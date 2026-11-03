package dev.chopchop.search.overlay

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.SettingItem
import dev.chopchop.search.search.formatFileSize
import dev.chopchop.search.theme.ChopChopTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val NothingSignalRed = Color(0xFFD71921)

val OverlayUiState.appResults: List<AppItem>
    get() = searchResults

val OverlayUiState.hasResults: Boolean
    get() =
        (isAppsCategoryEnabled && searchResults.isNotEmpty()) ||
            (isContactsCategoryEnabled && contactResults.isNotEmpty()) ||
            (isFilesCategoryEnabled && fileResults.isNotEmpty()) ||
            (isSettingsCategoryEnabled && settingResults.isNotEmpty())

/**
 * Root Spotlight overlay composable styled as an authentic Nothing OS 5.0 Essential Search Sheet:
 * - Floating squircle Bento command sheet (28.dp corner geometry)
 * - Signature Nothing Signal Red (0xFFD71921) focal indicators
 * - Integrated 20.dp pill search bar with clean geometric typography
 * - 4-up squircle launcher dock and 2-column bento app pill grid
 */
@Composable
fun OverlayScreen(
    uiState: OverlayUiState,
    onQueryChanged: (String) -> Unit = {},
    onClearQuery: () -> Unit = {},
    onAppClicked: (AppItem) -> Unit = {},
    onImeGoTriggered: (SearchCategory) -> Unit = {},
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
    onContactDialClicked: (ContactItem) -> Unit = {},
    onContactMessageClicked: (ContactItem) -> Unit = {},
    onFileClicked: (FileItem) -> Unit = {},
    onLoadMoreFilesClicked: () -> Unit = {},
    onSettingClicked: (SettingItem) -> Unit = {},
    onCategorySelected: (SearchCategory) -> Unit = {},
    onQueryChange: ((String) -> Unit)? = null,
    onAppClick: ((AppItem) -> Unit)? = null,
    onContactClick: ((ContactItem) -> Unit)? = null,
    onContactCall: ((ContactItem) -> Unit)? = null,
    onContactSms: ((ContactItem) -> Unit)? = null,
    onFileClick: ((FileItem) -> Unit)? = null,
    onSettingClick: ((SettingItem) -> Unit)? = null,
) {
    val coroutineScope = rememberCoroutineScope()
    val scrimInteractionSource = remember { MutableInteractionSource() }
    val cardInteractionSource = remember { MutableInteractionSource() }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val categories = uiState.enabledCategories
    val pagerState =
        rememberPagerState(
            initialPage = uiState.selectedPageIndex.coerceIn(0, (categories.size - 1).coerceAtLeast(0)),
            pageCount = { categories.size },
        )
    val currentUiState by rememberUpdatedState(uiState)

    LaunchedEffect(categories) {
        val maxPage = (categories.size - 1).coerceAtLeast(0)
        val targetPage = currentUiState.selectedPageIndex.coerceIn(0, maxPage)
        if (pagerState.currentPage > maxPage) {
            pagerState.scrollToPage(maxPage)
        } else if (!pagerState.isScrollInProgress && pagerState.currentPage != targetPage) {
            pagerState.scrollToPage(targetPage)
        }
    }

    val handleQueryChange: (String) -> Unit =
        remember(onQueryChanged, onQueryChange) {
            { query ->
                onQueryChanged(query)
                onQueryChange?.invoke(query)
            }
        }
    val handleAppClick: (AppItem) -> Unit =
        remember(onAppClicked, onAppClick) {
            { app ->
                onAppClicked(app)
                onAppClick?.invoke(app)
            }
        }
    val handleContactCall: (ContactItem) -> Unit =
        remember(onContactDialClicked, onContactCall, onContactClick) {
            { contact ->
                onContactDialClicked(contact)
                onContactCall?.invoke(contact)
                onContactClick?.invoke(contact)
            }
        }
    val handleContactSms: (ContactItem) -> Unit =
        remember(onContactMessageClicked, onContactSms) {
            { contact ->
                onContactMessageClicked(contact)
                onContactSms?.invoke(contact)
            }
        }
    val handleFileClick: (FileItem) -> Unit =
        remember(onFileClicked, onFileClick) {
            { file ->
                onFileClicked(file)
                onFileClick?.invoke(file)
            }
        }
    val handleSettingClick: (SettingItem) -> Unit =
        remember(onSettingClicked, onSettingClick) {
            { setting ->
                onSettingClicked(setting)
                onSettingClick?.invoke(setting)
            }
        }
    val handleCategorySelected: (SearchCategory) -> Unit =
        remember(onCategorySelected) {
            { category ->
                onCategorySelected(category)
            }
        }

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

    var userManuallySelected by remember { mutableStateOf(false) }

    // Query & Pager Synchronization:
    // 1. When query is cleared, reset to default enabled category and clear manual override flag
    // 2. When query is typed, debounce 150ms and auto-switch to ViewModel's selectedPageIndex
    LaunchedEffect(localQuery) {
        if (localQuery.isBlank()) {
            userManuallySelected = false
            val activeState = currentUiState
            val maxPage = (activeState.enabledCategories.size - 1).coerceAtLeast(0)
            val targetPage = activeState.selectedPageIndex.coerceIn(0, maxPage)
            if (!pagerState.isScrollInProgress && pagerState.currentPage != targetPage) {
                pagerState.animateScrollToPage(targetPage)
            }
        } else {
            delay(150)
            val activeState = currentUiState
            val enabled = activeState.enabledCategories
            val maxPage = (enabled.size - 1).coerceAtLeast(0)
            val currentCategory =
                enabled.getOrNull(pagerState.currentPage)
                    ?: enabled.firstOrNull()
                    ?: SearchCategory.APPS
            val currentCount = activeState.matchCountFor(currentCategory)
            val targetPage = activeState.selectedPageIndex.coerceIn(0, maxPage)
            val shouldAutoJump = currentCount == 0 || currentCategory == SearchCategory.APPS
            if (!pagerState.isScrollInProgress &&
                !userManuallySelected &&
                shouldAutoJump &&
                targetPage != pagerState.currentPage
            ) {
                pagerState.animateScrollToPage(targetPage)
            }
        }
    }

    var userDragInitiatedScroll by remember { mutableStateOf(false) }
    var dragStartPage by remember { mutableStateOf(pagerState.settledPage) }
    LaunchedEffect(pagerState.interactionSource) {
        pagerState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    userDragInitiatedScroll = true
                    dragStartPage = pagerState.settledPage
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    if (!pagerState.isScrollInProgress && pagerState.settledPage == dragStartPage) {
                        userDragInitiatedScroll = false
                    }
                }
            }
        }
    }

    // Sync settled swipe to ViewModel only when user drag scrolls to a different page
    LaunchedEffect(pagerState.settledPage, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && userDragInitiatedScroll) {
            userDragInitiatedScroll = false
            if (pagerState.settledPage != dragStartPage) {
                val settledCategory = categories.getOrNull(pagerState.settledPage)
                if (settledCategory != null) {
                    userManuallySelected = true
                    handleCategorySelected(settledCategory)
                }
            }
        }
    }

    val isNarrowScreen = LocalConfiguration.current.screenWidthDp < 380
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val outerTopPadding = if (isLandscape) 8.dp else 24.dp
    val outerBottomPadding = if (isLandscape) 8.dp else 16.dp
    val cardPadding = if (isLandscape) 10.dp else 16.dp
    val cardSpacing = if (isLandscape) 6.dp else 12.dp
    val searchBarMinHeight = if (isLandscape) 44.dp else 56.dp

    var isDismissing by remember { mutableStateOf(false) }
    val dismissAlpha by animateFloatAsState(
        targetValue = if (isDismissing) 0f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "dismissAlpha",
    )

    LaunchedEffect(isDismissing) {
        if (isDismissing) {
            delay(100)
            onDismiss()
        }
    }

    val triggerDismiss: () -> Unit =
        remember(keyboardController) {
            {
                if (!isDismissing) {
                    isDismissing = true
                    keyboardController?.hide()
                }
            }
        }

    BackHandler(enabled = !isDismissing) {
        triggerDismiss()
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .graphicsLayer { alpha = dismissAlpha }
                .testTag("overlay_scrim")
                .clickable(
                    interactionSource = scrimInteractionSource,
                    indication = null,
                    onClick = triggerDismiss,
                ),
    ) {
        Surface(
            modifier =
                Modifier
                    .testTag("overlay_card")
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                        ),
                    ).padding(top = outerTopPadding, bottom = outerBottomPadding, start = 16.dp, end = 16.dp)
                    .imePadding()
                    .heightIn(max = 500.dp)
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter)
                    .clickable(
                        interactionSource = cardInteractionSource,
                        indication = null,
                        onClick = { /* Consume click to prevent scrim dismissal */ },
                    ),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(cardPadding),
                verticalArrangement = Arrangement.spacedBy(cardSpacing),
            ) {
                // Integrated Pill Search Bar
                Surface(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = searchBarMinHeight),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Signature Nothing Red Focal Indicator
                        Box(
                            modifier =
                                Modifier
                                    .size(10.dp)
                                    .background(NothingSignalRed, CircleShape),
                        )

                        // Input Field with Placeholder
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (localQuery.isEmpty()) {
                                Text(
                                    text = "Search apps, settings, contacts, files...",
                                    style =
                                        TextStyle(
                                            fontSize = 17.sp,
                                            fontFamily = FontFamily.SansSerif,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = localQuery,
                                onValueChange = { newText ->
                                    localQuery = newText
                                    handleQueryChange(newText)
                                },
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .testTag("search_input")
                                        .focusRequester(focusRequester),
                                textStyle =
                                    TextStyle(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = FontFamily.SansSerif,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                cursorBrush = SolidColor(NothingSignalRed),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions =
                                    KeyboardActions(
                                        onGo = {
                                            val visibleCategory =
                                                categories.getOrNull(pagerState.currentPage) ?: SearchCategory.APPS
                                            onImeGoTriggered(visibleCategory)
                                        },
                                    ),
                            )
                        }

                        // Circular Pill Clear Button
                        if (localQuery.isNotEmpty()) {
                            Box(
                                modifier =
                                    Modifier
                                        .testTag("clear_query_button")
                                        .minimumInteractiveComponentSize()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            role = Role.Button,
                                            onClick = {
                                                localQuery = ""
                                                userManuallySelected = false
                                                onClearQuery()
                                            },
                                        ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Center: Paged Category Content via HorizontalPager
                HorizontalPager(
                    state = pagerState,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    verticalAlignment = Alignment.Top,
                    beyondViewportPageCount = 0,
                    key = { categories.getOrNull(it) ?: it },
                ) { pageIndex ->
                    when (categories.getOrNull(pageIndex)) {
                        SearchCategory.APPS ->
                            AppsCategoryPage(
                                query = localQuery,
                                searchResults = uiState.searchResults,
                                topApp = uiState.topApp,
                                remainingApps = uiState.remainingApps,
                                zeroStateApps = uiState.zeroStateApps,
                                isAppsCategoryEnabled = uiState.isAppsCategoryEnabled,
                                isNarrowScreen = isNarrowScreen,
                                onAppClick = handleAppClick,
                                isCurrentPage = { pagerState.currentPage == pageIndex },
                            )
                        SearchCategory.SETTINGS ->
                            SettingsCategoryPage(
                                query = localQuery,
                                settingResults = uiState.settingResults,
                                topSetting = uiState.topSetting,
                                remainingSettings = uiState.remainingSettings,
                                zeroStateSettings = uiState.zeroStateSettings,
                                isSettingsCategoryEnabled = uiState.isSettingsCategoryEnabled,
                                onSettingClick = handleSettingClick,
                                isCurrentPage = { pagerState.currentPage == pageIndex },
                            )
                        SearchCategory.CONTACTS ->
                            ContactsCategoryPage(
                                query = localQuery,
                                contactResults = uiState.contactResults,
                                topContact = uiState.topContact,
                                remainingContacts = uiState.remainingContacts,
                                zeroStateContacts = uiState.zeroStateContacts,
                                isContactsCategoryEnabled = uiState.isContactsCategoryEnabled,
                                onContactCall = handleContactCall,
                                onContactSms = handleContactSms,
                                isCurrentPage = { pagerState.currentPage == pageIndex },
                            )
                        SearchCategory.FILES ->
                            FilesCategoryPage(
                                query = localQuery,
                                fileResults = uiState.fileResults,
                                topFile = uiState.topFile,
                                remainingFiles = uiState.remainingFiles,
                                zeroStateFiles = uiState.zeroStateFiles,
                                isFilesCategoryEnabled = uiState.isFilesCategoryEnabled,
                                hasSearchedMoreFiles = uiState.hasSearchedMoreFiles,
                                isSearchingMoreFiles = uiState.isSearchingMoreFiles,
                                onFileClick = handleFileClick,
                                onLoadMoreFilesClicked = onLoadMoreFilesClicked,
                                isCurrentPage = { pagerState.currentPage == pageIndex },
                            )
                        null -> Unit
                    }
                }

                // Bottom: Nothing OS Bento Category Pill Tab Bar
                BentoCategoryTabBar(
                    categories = categories,
                    currentPage = { pagerState.currentPage },
                    matchCounts = uiState.categoryCounts,
                    isQueryEmpty = localQuery.isBlank(),
                    isScrollInProgress = { pagerState.isScrollInProgress },
                    onCategorySelected = { index ->
                        userManuallySelected = true
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(index)
                        }
                        categories.getOrNull(index)?.let { handleCategorySelected(it) }
                    },
                )
            }
        }
    }
}

@Composable
private fun DotMatrixGlyph(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
) {
    Canvas(modifier = modifier) {
        val dotRadius = 1.5.dp.toPx()
        val stepX = size.width / 4f
        val stepY = size.height / 4f
        for (row in 0..4) {
            for (col in 0..4) {
                val isAccent = (row == col || row + col == 4)
                drawCircle(
                    color = if (isAccent) accentColor else inactiveColor,
                    radius = dotRadius,
                    center = Offset(col * stepX, row * stepY),
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style =
            TextStyle(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.SansSerif,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
    )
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
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(9.dp),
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
private fun TopAppHeroCard(
    app: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier =
            modifier
                .testTag("top_hit_card")
                .fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
private fun TopSettingHeroCard(
    setting: SettingItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier =
            modifier
                .testTag("top_setting_card")
                .fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
private fun TopContactHeroCard(
    contact: ContactItem,
    onClick: () -> Unit,
    onCallClick: () -> Unit,
    onSmsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier =
            modifier
                .testTag("top_contact_card")
                .fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(44.dp)
                            .background(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                                CircleShape,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = contact.monogram,
                        style =
                            TextStyle(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.SansSerif,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TOP CONTACT",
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
                        text = contact.displayName,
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
                    Text(
                        text = contact.phoneNumber,
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        modifier =
                            Modifier.semantics {
                                contentDescription = "Press Enter to open"
                            },
                        style =
                            TextStyle(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                    )
                }
            }

            // Dedicated prominent inline quick-action Bento pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = onCallClick,
                    modifier =
                        Modifier
                            .testTag("call_action_button")
                            .weight(1f)
                            .height(38.dp)
                            .minimumInteractiveComponentSize(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = "Call ${contact.displayName}",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Call",
                            style =
                                TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = FontFamily.SansSerif,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                        )
                    }
                }

                Surface(
                    onClick = onSmsClick,
                    modifier =
                        Modifier
                            .testTag("sms_action_button")
                            .weight(1f)
                            .height(38.dp)
                            .minimumInteractiveComponentSize(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = "SMS ${contact.displayName}",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Message",
                            style =
                                TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = FontFamily.SansSerif,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopFileHeroCard(
    file: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extension =
        file.displayName
            .substringAfterLast('.', "FILE")
            .take(4)
            .uppercase()

    Surface(
        onClick = onClick,
        modifier =
            modifier
                .testTag("top_file_card")
                .fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = extension,
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TOP FILE",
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
                    text = file.displayName,
                    style =
                        TextStyle(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.SansSerif,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatFileSize(file.sizeBytes)} • ${file.parentDirectory}",
                    style =
                        TextStyle(
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun AppsCategoryPage(
    query: String,
    searchResults: List<AppItem>,
    topApp: AppItem?,
    remainingApps: List<AppItem>,
    zeroStateApps: List<AppItem>,
    isAppsCategoryEnabled: Boolean,
    isNarrowScreen: Boolean,
    onAppClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier,
    isCurrentPage: () -> Boolean = { true },
) {
    val isCurrent by remember(isCurrentPage) { derivedStateOf(isCurrentPage) }
    if (query.isBlank()) {
        if (isAppsCategoryEnabled && zeroStateApps.isNotEmpty()) {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Recent & Frequent",
                    style =
                        TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.SansSerif,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    modifier = Modifier.padding(start = 4.dp),
                )

                Row(
                    modifier =
                        Modifier
                            .testTag("zero_state_row")
                            .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    zeroStateApps.take(4).forEach { app ->
                        ZeroStateAppItem(
                            app = app,
                            onClick = { onAppClick(app) },
                            modifier = Modifier.weight(1f),
                        )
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
private fun SettingsCategoryPage(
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
private fun ContactsCategoryPage(
    query: String,
    contactResults: List<ContactItem>,
    topContact: ContactItem?,
    remainingContacts: List<ContactItem>,
    zeroStateContacts: List<ContactItem>,
    isContactsCategoryEnabled: Boolean,
    onContactCall: (ContactItem) -> Unit,
    onContactSms: (ContactItem) -> Unit,
    modifier: Modifier = Modifier,
    isCurrentPage: () -> Boolean = { true },
) {
    val isCurrent by remember(isCurrentPage) { derivedStateOf(isCurrentPage) }
    if (query.isBlank()) {
        if (isContactsCategoryEnabled && zeroStateContacts.isNotEmpty()) {
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .testTag(if (isCurrent) "results_list" else "results_list_contacts")
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                item(key = "zero_contacts_header", contentType = "header") {
                    Text(
                        text = "Quick Contacts",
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
                    items = zeroStateContacts.take(4),
                    key = { "zero_contact_${it.id}_${it.phoneNumber}" },
                    contentType = { "contact_row" },
                ) { contact ->
                    ContactRow(
                        contact = contact,
                        onClick = { onContactCall(contact) },
                        onCallClick = { onContactCall(contact) },
                        onSmsClick = { onContactSms(contact) },
                    )
                }
            }
        } else {
            EmptyCategoryState(
                message = "Search contacts",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_contacts",
                modifier = modifier,
            )
        }
    } else {
        if (contactResults.isEmpty()) {
            EmptyCategoryState(
                message = "No matches for \"$query\"",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_contacts",
                modifier = modifier,
            )
        } else {
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .testTag(if (isCurrent) "results_list" else "results_list_contacts")
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                if (topContact != null) {
                    item(key = "top_contact_hero", contentType = "top_contact_hero") {
                        TopContactHeroCard(
                            contact = topContact,
                            onClick = { onContactCall(topContact) },
                            onCallClick = { onContactCall(topContact) },
                            onSmsClick = { onContactSms(topContact) },
                        )
                    }
                }
                items(
                    items = remainingContacts,
                    key = { "contact_${it.id}_${it.phoneNumber}" },
                    contentType = { "contact_row" },
                ) { contact ->
                    ContactRow(
                        contact = contact,
                        onClick = { onContactCall(contact) },
                        onCallClick = { onContactCall(contact) },
                        onSmsClick = { onContactSms(contact) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilesCategoryPage(
    query: String,
    fileResults: List<FileItem>,
    topFile: FileItem?,
    remainingFiles: List<FileItem>,
    zeroStateFiles: List<FileItem>,
    isFilesCategoryEnabled: Boolean,
    hasSearchedMoreFiles: Boolean,
    isSearchingMoreFiles: Boolean,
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
                        text = "Recent Files",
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
                    items = zeroStateFiles.take(4),
                    key = { "zero_file_${it.id}_${it.path}" },
                    contentType = { "file_row" },
                ) { file ->
                    FileRow(
                        file = file,
                        onClick = { onFileClick(file) },
                    )
                }
            }
        } else {
            EmptyCategoryState(
                message = "Search files",
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_files",
                modifier = modifier,
            )
        }
    } else {
        if (fileResults.isEmpty()) {
            EmptyCategoryState(
                message = "No matches for \"$query\"",
                showDeepSearch = isFilesCategoryEnabled && !hasSearchedMoreFiles && query.isNotBlank(),
                isSearchingMoreFiles = isSearchingMoreFiles,
                onDeepSearchClick = onLoadMoreFilesClicked,
                emptyTag = if (isCurrent) "empty_state_text" else "empty_state_text_files",
                modifier = modifier,
            )
        } else {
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
                if (topFile != null) {
                    item(key = "top_file_hero", contentType = "top_file_hero") {
                        TopFileHeroCard(
                            file = topFile,
                            onClick = { onFileClick(topFile) },
                        )
                    }
                }
                items(
                    items = remainingFiles,
                    key = { "file_${it.id}_${it.path}" },
                    contentType = { "file_row" },
                ) { file ->
                    FileRow(
                        file = file,
                        onClick = { onFileClick(file) },
                    )
                }
                if (isFilesCategoryEnabled && !hasSearchedMoreFiles) {
                    item(key = "deep_file_search", contentType = "deep_file_search") {
                        DeepFileSearchButton(
                            isSearching = isSearchingMoreFiles,
                            onClick = onLoadMoreFilesClicked,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCategoryState(
    message: String,
    modifier: Modifier = Modifier,
    showDeepSearch: Boolean = false,
    isSearchingMoreFiles: Boolean = false,
    onDeepSearchClick: () -> Unit = {},
    emptyTag: String = "empty_state_text",
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DotMatrixGlyph(
            modifier = Modifier.size(24.dp),
            accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
        )
        Text(
            text = message,
            style =
                TextStyle(
                    fontSize = 14.sp,
                    fontFamily = FontFamily.SansSerif,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                ),
            modifier = Modifier.testTag(emptyTag),
        )
        if (showDeepSearch) {
            DeepFileSearchButton(
                isSearching = isSearchingMoreFiles,
                onClick = onDeepSearchClick,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun BentoCategoryTabBar(
    categories: List<SearchCategory>,
    currentPage: () -> Int,
    matchCounts: Map<SearchCategory, Int>,
    isQueryEmpty: Boolean,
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        categories.forEachIndexed { index, category ->
            val isSelected = index == current
            val count = matchCounts[category] ?: 0
            val hasResults = count > 0

            val pillAlpha =
                if (!isQueryEmpty && !hasResults && !isSelected) {
                    0.38f
                } else {
                    1f
                }

            val pillBackground =
                if (isSelected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                }
            val contentColor =
                if (isSelected) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

            Surface(
                onClick = { onCategorySelected(index) },
                modifier =
                    Modifier
                        .wrapContentWidth()
                        .height(38.dp)
                        .alpha(pillAlpha)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }.testTag("category_pill_${category.name.lowercase()}"),
                shape = RoundedCornerShape(19.dp),
                color = pillBackground,
            ) {
                Row(
                    modifier =
                        Modifier
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Constant-width Nothing red dot with alpha transition (eliminates mid-swipe pill resize jank)
                    Box(
                        modifier =
                            Modifier
                                .size(5.dp)
                                .alpha(if (isSelected) 1f else 0f)
                                .background(NothingSignalRed, CircleShape),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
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
                    // Visual indicator for whether category has results when searching
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier =
                            Modifier
                                .size(4.dp)
                                .alpha(if (!isQueryEmpty && hasResults) 1f else 0f)
                                .background(
                                    color = if (isSelected) contentColor.copy(alpha = 0.85f) else NothingSignalRed,
                                    shape = CircleShape,
                                ).semantics {
                                    contentDescription =
                                        if (hasResults) "${category.label} has results" else "${category.label} no results"
                                },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactAppPill(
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
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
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
private fun ContactRow(
    contact: ContactItem,
    onClick: () -> Unit,
    onCallClick: () -> Unit,
    onSmsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .background(
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                            CircleShape,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = contact.displayName.take(1).uppercase(),
                    style =
                        TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.SansSerif,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.displayName,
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
                Text(
                    text = contact.phoneNumber,
                    style =
                        TextStyle(
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = false, radius = 24.dp),
                                role = Role.Button,
                                onClick = onCallClick,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "Call ${contact.displayName}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Box(
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = false, radius = 24.dp),
                                role = Role.Button,
                                onClick = onSmsClick,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = "SMS ${contact.displayName}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileRow(
    file: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extension =
        file.displayName
            .substringAfterLast('.', "FILE")
            .take(4)
            .uppercase()

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Text(
                    text = extension,
                    style =
                        TextStyle(
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = file.displayName,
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
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = formatFileSize(file.sizeBytes),
                style =
                    TextStyle(
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            )
        }
    }
}

@Composable
private fun SettingRow(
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
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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

private fun resolveSettingIcon(setting: SettingItem): ImageVector {
    val lower = setting.title.lowercase()
    val action = setting.intentAction.orEmpty().lowercase()
    return when {
        lower.contains("wi-fi") || lower.contains("wifi") || action.contains("wifi") -> Icons.Default.Wifi
        lower.contains("bluetooth") || action.contains("bluetooth") -> Icons.Default.Bluetooth
        lower.contains("battery") || action.contains("battery") || action.contains("power") -> Icons.Default.BatteryChargingFull
        lower.contains(
            "display",
        ) ||
            lower.contains("screen") ||
            lower.contains("brightness") ||
            action.contains("display") -> Icons.Default.Brightness6
        lower.contains(
            "sound",
        ) ||
            lower.contains("volume") ||
            lower.contains("audio") ||
            action.contains("sound") -> Icons.AutoMirrored.Filled.VolumeUp
        lower.contains("storage") || action.contains("storage") -> Icons.Default.Storage
        lower.contains("nfc") || action.contains("nfc") -> Icons.Default.Nfc
        lower.contains("vpn") || action.contains("vpn") -> Icons.Default.VpnKey
        lower.contains("security") || lower.contains("lock") || action.contains("security") -> Icons.Default.Security
        lower.contains("developer") || action.contains("development") -> Icons.Default.Code
        lower.contains("accessibility") || action.contains("accessibility") -> Icons.Default.Accessibility
        lower.contains("location") || action.contains("location") -> Icons.Default.LocationOn
        lower.contains("dark") || lower.contains("night") -> Icons.Default.DarkMode
        lower.contains("wallpaper") || lower.contains("style") || lower.contains("glyph") -> Icons.Default.Palette
        lower.contains("notification") -> Icons.Default.Notifications
        lower.contains("airplane") -> Icons.Default.AirplanemodeActive
        else -> Icons.Default.Settings
    }
}

@Composable
private fun DeepFileSearchButton(
    isSearching: Boolean,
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
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    if (isSearching) {
                        "Searching storage..."
                    } else {
                        "Deep file search"
                    },
                style =
                    TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.SansSerif,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
            )
        }
    }
}

/**
 * App Icon renderer for Compose [androidx.compose.ui.graphics.ImageBitmap] with fallback.
 */
@Composable
fun AppIcon(
    icon: androidx.compose.ui.graphics.ImageBitmap?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = contentDescription,
            modifier = modifier.clip(shape),
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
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
