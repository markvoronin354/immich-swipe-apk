package com.markvoronin.immichswipe.feature.home

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.SyncLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.feature.auth.AuthScreen
import com.markvoronin.immichswipe.feature.auth.AuthViewModel
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppIconButton
import com.markvoronin.immichswipe.feature.common.AppTopBar
import com.markvoronin.immichswipe.feature.common.AppTopBarTitle
import com.markvoronin.immichswipe.feature.common.CascadeClock
import com.markvoronin.immichswipe.feature.common.ResetActionButton
import com.markvoronin.immichswipe.feature.common.cascadeIn
import com.markvoronin.immichswipe.feature.duplicates.DuplicatesScreen
import com.markvoronin.immichswipe.feature.duplicates.DuplicatesViewModel
import com.markvoronin.immichswipe.feature.home.components.AlbumGrid
import com.markvoronin.immichswipe.feature.home.components.AlbumLayoutSwitcher
import com.markvoronin.immichswipe.feature.home.components.AlbumList
import com.markvoronin.immichswipe.feature.home.components.AlbumSelection
import com.markvoronin.immichswipe.feature.home.components.DeleteAlbumsBar
import com.markvoronin.immichswipe.feature.home.components.DeleteAlbumsDialog
import com.markvoronin.immichswipe.feature.home.components.ErrorView
import com.markvoronin.immichswipe.feature.home.components.HomeLogo
import com.markvoronin.immichswipe.feature.home.components.PopupToSettings
import com.markvoronin.immichswipe.feature.home.components.ProfileButton
import com.markvoronin.immichswipe.feature.home.components.ProfilePopup
import com.markvoronin.immichswipe.feature.home.components.SearchBarField
import com.markvoronin.immichswipe.feature.home.components.SharedTransitionHost
import com.markvoronin.immichswipe.feature.home.components.SyncAllBar
import com.markvoronin.immichswipe.feature.home.components.albumSectionSizes
import com.markvoronin.immichswipe.feature.home.components.alignHiddenAlbumLayout
import com.markvoronin.immichswipe.feature.home.components.sharedAlbumName
import com.markvoronin.immichswipe.feature.home.components.StatsPopup
import com.markvoronin.immichswipe.feature.home.components.WhatsNewPopup
import com.markvoronin.immichswipe.feature.settings.SettingsScreen
import com.markvoronin.immichswipe.feature.settings.SettingsViewModel
import com.markvoronin.immichswipe.feature.swipe.SwipeScreen
import com.markvoronin.immichswipe.feature.tutorial.LocalTutorialController
import com.markvoronin.immichswipe.feature.tutorial.ProvideTutorialController
import com.markvoronin.immichswipe.feature.tutorial.TutorialOverlay
import com.markvoronin.immichswipe.feature.tutorial.rememberTutorialController
import com.markvoronin.immichswipe.navigation.DeepLinkHandler
import com.markvoronin.immichswipe.navigation.NavKey
import com.markvoronin.immichswipe.ui.theme.AppPage
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.pageBackground
import com.markvoronin.immichswipe.ui.theme.raisedBackground
import kotlinx.coroutines.launch

private val navKeySaver = Saver<SnapshotStateList<NavKey>, List<String>>(
    save = { list -> list.map { it.route } },
    restore = { savedRoutes ->
        val restoredList = mutableStateListOf<NavKey>()
        savedRoutes.forEach { route ->
            val key = when {
                route == "auth" -> NavKey.Auth
                route == "home" -> NavKey.Home
                route.startsWith("swipe/") -> NavKey.Swipe(route.removePrefix("swipe/"))
                route == "duplicates" -> NavKey.Duplicates
                route == "settings" -> NavKey.Settings
                else -> NavKey.Home
            }
            restoredList.add(key)
        }
        if (restoredList.isEmpty()) restoredList.add(NavKey.Home)
        restoredList
    }
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    sessionKey: String,
    modifier: Modifier = Modifier,
    deepLinkIntent: Intent? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val uiState: HomeUiState by viewModel.uiState.collectAsStateWithLifecycle()

    val backStack = rememberSaveable(inputs = arrayOf(sessionKey), saver = navKeySaver) {
        mutableStateListOf(NavKey.Home)
    }

    LaunchedEffect(deepLinkIntent) {
        if (deepLinkIntent == null) return@LaunchedEffect
        val parsedKey = DeepLinkHandler.parseIntent(deepLinkIntent)
        if (parsedKey != null && backStack.lastOrNull() != parsedKey) {
            if (parsedKey is NavKey.Swipe) {
                if (backStack.firstOrNull() != NavKey.Home) {
                    backStack.clear()
                    backStack.add(NavKey.Home)
                }
                backStack.add(parsedKey)
            } else {
                backStack.add(parsedKey)
            }
        }
        onDeepLinkConsumed()
    }

    val virtualAllName = stringResource(R.string.home_virtual_all_assets)
    val albumFallbackName = stringResource(R.string.home_album_fallback)
    val virtualOrphansName = stringResource(R.string.home_virtual_orphans)
    val virtualDuplicatesName = stringResource(R.string.home_virtual_duplicates)

    val currentTopKey = backStack.lastOrNull() ?: NavKey.Home
    val isHome = currentTopKey is NavKey.Home

    // The home screen rises into place once per session, not every time you come back to it. The albums have a clock of
    // their own, as they can take a while to load.
    var hasCascaded by rememberSaveable(sessionKey) { mutableStateOf(!isHome) }
    val headerCascade = remember(sessionKey) { CascadeClock(finished = hasCascaded) }
    val albumCascade = remember(sessionKey) { CascadeClock(finished = hasCascaded) }

    LaunchedEffect(isHome) {
        if (isHome) viewModel.refreshAlbumsOnReturn()
    }

    LaunchedEffect(virtualAllName, virtualOrphansName, virtualDuplicatesName) {
        viewModel.updateVirtualName(Album.VIRTUAL_ALL_ID, virtualAllName)
        viewModel.updateVirtualName(Album.VIRTUAL_ORPHANS_ID, virtualOrphansName)
        viewModel.updateVirtualName(Album.VIRTUAL_DUPLICATES_ID, virtualDuplicatesName)
    }

    BackHandler(enabled = backStack.size > 1) {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    val settingsViewModel: SettingsViewModel = hiltViewModel(
        key = "settings-$sessionKey"
    )

    val navigateBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    val profileButton: @Composable () -> Unit = {
        ProfileButton(
            user = uiState.user,
            baseUrl = uiState.baseUrl,
            connectionStatus = uiState.connectionStatus,
            onClick = { viewModel.toggleProfilePopup(visible = true) }
        )
    }

    // Page transitions on the default springs: both pages drift a quarter of the width while crossfading.
    // The swipe and duplicates screens override them with the slow springs: the page on top slides the full width and
    // the page underneath shifts a third of it.
    val motionScheme = MaterialTheme.motionScheme
    val pageSlideSpec = motionScheme.defaultSpatialSpec<IntOffset>()
    val pageFadeSpec = motionScheme.defaultEffectsSpec<Float>()
    val slowSlideSpec = motionScheme.slowSpatialSpec<IntOffset>()
    val slowFadeSpec = motionScheme.slowEffectsSpec<Float>()
    val slowPageTransition = NavDisplay.transitionSpec {
        (slideInHorizontally(slowSlideSpec) { it } + fadeIn(slowFadeSpec)) togetherWith
            (slideOutHorizontally(slowSlideSpec) { -it / 3 } + fadeOut(slowFadeSpec))
    } + NavDisplay.popTransitionSpec {
        (slideInHorizontally(slowSlideSpec) { -it / 3 } + fadeIn(slowFadeSpec)) togetherWith
            (slideOutHorizontally(slowSlideSpec) { it } + fadeOut(slowFadeSpec))
    } + NavDisplay.predictivePopTransitionSpec {
        (slideInHorizontally(slowSlideSpec) { -it / 3 } + fadeIn(slowFadeSpec)) togetherWith
            (slideOutHorizontally(slowSlideSpec) { it } + fadeOut(slowFadeSpec))
    }

    val scope = rememberCoroutineScope()
    val isGlass = isGlass()
    val popupToSettings = remember(uiState.showProfilePopup) { PopupToSettings() }

    val tutorialController = LocalTutorialController.current
        ?: rememberTutorialController()

    ProvideTutorialController(tutorialController) {
        SharedTransitionHost(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .pageBackground()
            ) {
                NavDisplay(
                    backStack = backStack,
                    onBack = navigateBack,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (popupToSettings.isCovering) EnterTransition.None togetherWith ExitTransition.None
                        else if (popupToSettings.isRunning) fadeIn(pageFadeSpec) togetherWith fadeOut(pageFadeSpec)
                        else (slideInHorizontally(pageSlideSpec) { it / 4 } + fadeIn(pageFadeSpec)) togetherWith
                            (slideOutHorizontally(pageSlideSpec) { -it / 4 } + fadeOut(pageFadeSpec))
                    },
                    popTransitionSpec = {
                        (slideInHorizontally(pageSlideSpec) { -it / 4 } + fadeIn(pageFadeSpec)) togetherWith
                            (slideOutHorizontally(pageSlideSpec) { it / 4 } + fadeOut(pageFadeSpec))
                    },
                    predictivePopTransitionSpec = {
                        (slideInHorizontally(pageSlideSpec) { -it / 4 } + fadeIn(pageFadeSpec)) togetherWith
                            (slideOutHorizontally(pageSlideSpec) { it / 4 } + fadeOut(pageFadeSpec))
                    },
                    entryProvider = entryProvider {
                        entry<NavKey.Home> {
                            val listState = rememberLazyListState()
                            val gridState = rememberLazyGridState()
                            val layoutTransition = updateTransition(uiState.isGridView, label = "LayoutSwitch")
                            val selectedAlbums = uiState.selectedAlbums
                            val isSelecting = selectedAlbums.isNotEmpty()
                            val notOwnerMessage = stringResource(R.string.home_select_not_owner)
                            val context = LocalContext.current
                            val albumSelection = AlbumSelection(
                                selectedIds = selectedAlbums.mapTo(HashSet()) { it.id },
                                canSelect = uiState::canDelete,
                                onToggle = { album ->
                                    if (uiState.canDelete(album)) viewModel.toggleAlbumSelection(album)
                                    else Toast.makeText(context, notOwnerMessage, Toast.LENGTH_SHORT).show()
                                }
                            )
                            BackHandler(enabled = isSelecting) { viewModel.clearAlbumSelection() }

                            LaunchedEffect(headerCascade) { headerCascade.play() }
                            val isLoadingAlbums = uiState.isLoading && uiState.albums.isEmpty()
                            // On screen, that is, not behind the loader or an error: the cascade only plays once.
                            val hasAlbums = !isLoadingAlbums && uiState.error == null && uiState.groupedAlbums.isNotEmpty()
                            LaunchedEffect(albumCascade, hasAlbums) {
                                if (hasAlbums) {
                                    hasCascaded = true
                                    albumCascade.play()
                                }
                            }

                            // In the middle of the screen rather than of the list, where the LoadingScreen has its own: at the
                            // start of the app they fade into each other.
                            if (isLoadingAlbums) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                            }
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (isSelecting) AppTopBar(
                                    title = {
                                        AppTopBarTitle(
                                            pluralStringResource(R.plurals.home_selected_count, selectedAlbums.size, selectedAlbums.size)
                                        )
                                    },
                                    onBack = { viewModel.clearAlbumSelection() },
                                    backIcon = Icons.Default.Close,
                                    backDescription = stringResource(R.string.common_cancel)
                                ) else AppTopBar(
                                    title = { HomeLogo() },
                                    modifier = Modifier.cascadeIn(headerCascade, 0),
                                    actions = {
                                        AppIconButton(onClick = { viewModel.toggleStatsPopup(visible = true) }) {
                                            Icon(
                                                imageVector = Icons.Default.BarChart,
                                                contentDescription = stringResource(R.string.stats_popup_title)
                                            )
                                        }
                                        AppIconButton(
                                            onClick = {
                                                // Halfway through a switch both layouts are on screen and already lined up.
                                                if (!layoutTransition.isRunning) {
                                                    alignHiddenAlbumLayout(
                                                        isGridVisible = uiState.isGridView,
                                                        listState = listState,
                                                        gridState = gridState,
                                                        sectionSizes = albumSectionSizes(uiState.groupedAlbums, uiState.collapsedCategories)
                                                    )
                                                }
                                                // The covers fly from where they belong.
                                                albumCascade.finish()
                                                viewModel.toggleLayoutMode()
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (uiState.isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                                contentDescription = stringResource(
                                                    if (uiState.isGridView) R.string.settings_layout_list else R.string.settings_layout_grid
                                                )
                                            )
                                        }
                                        profileButton()
                                    }
                                )

                                SearchBarField(
                                    searchQuery = uiState.searchQuery,
                                    onSearchQueryChange = { viewModel.onSearchQueryChanged(it) },
                                    modifier = Modifier.cascadeIn(headerCascade, 1)
                                )

                                // With a button below ("Sync all" or "Delete"), the list no longer reaches the navigation bar,
                                // so nothing inside it (the scroll-to-top button) has to make room for that bar.
                                val hasUnsynced = (uiState.albumUnsyncedChanges[Album.VIRTUAL_ALL_ID] ?: 0) > 0
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (hasUnsynced || isSelecting) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier
                                        )
                                ) {
                                    if (isLoadingAlbums) {
                                        // The loader above has the whole screen.
                                    } else if (uiState.error != null) {
                                        val missing = uiState.missingPermissions
                                        ErrorView(
                                            error = if (missing.isEmpty()) {
                                                uiState.error!!
                                            } else {
                                                stringResource(R.string.home_error_missing_permissions, missing.joinToString(", "))
                                            }
                                        ) { viewModel.loadUser() }
                                    } else if (uiState.filteredAlbums.isEmpty() && uiState.searchQuery.isNotEmpty()) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(Icons.Default.SearchOff, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                                                Spacer(Modifier.height(8.dp))
                                                Text(stringResource(R.string.home_no_results), color = MaterialTheme.colorScheme.outline)
                                            }
                                        }
                                    } else {
                                        AlbumLayoutSwitcher(
                                            layoutTransition = layoutTransition,
                                            listState = listState,
                                            gridState = gridState,
                                            modifier = Modifier.fillMaxSize()
                                        ) { isGrid ->
                                            if (isGrid) {
                                                AlbumGrid(
                                                    state = gridState,
                                                    groupedAlbums = uiState.groupedAlbums,
                                                    treatedCounts = uiState.albumTreatedCounts,
                                                    unsyncedChanges = uiState.albumUnsyncedChanges,
                                                    nothingToSortAlbumIds = uiState.nothingToSortAlbumIds,
                                                    collapsedCategories = uiState.collapsedCategories,
                                                    isRefreshing = uiState.isRefreshing,
                                                    baseUrl = uiState.baseUrl,
                                                    onRefresh = { viewModel.refreshAlbums() },
                                                    onAlbumClick = { album ->
                                                        viewModel.onAlbumSelected(album)
                                                        if (album.id == Album.VIRTUAL_DUPLICATES_ID) {
                                                            backStack.add(NavKey.Duplicates)
                                                        } else {
                                                            backStack.add(NavKey.Swipe(album.id))
                                                        }
                                                    },
                                                    onToggleCategory = viewModel::toggleCategory,
                                                    selection = albumSelection,
                                                    cascade = albumCascade
                                                )
                                            } else {
                                                AlbumList(
                                                    state = listState,
                                                    groupedAlbums = uiState.groupedAlbums,
                                                    treatedCounts = uiState.albumTreatedCounts,
                                                    unsyncedChanges = uiState.albumUnsyncedChanges,
                                                    nothingToSortAlbumIds = uiState.nothingToSortAlbumIds,
                                                    collapsedCategories = uiState.collapsedCategories,
                                                    isRefreshing = uiState.isRefreshing,
                                                    baseUrl = uiState.baseUrl,
                                                    onRefresh = { viewModel.refreshAlbums() },
                                                    onAlbumClick = { album ->
                                                        viewModel.onAlbumSelected(album)
                                                        if (album.id == Album.VIRTUAL_DUPLICATES_ID) {
                                                            backStack.add(NavKey.Duplicates)
                                                        } else {
                                                            backStack.add(NavKey.Swipe(album.id))
                                                        }
                                                    },
                                                    onToggleCategory = viewModel::toggleCategory,
                                                    selection = albumSelection,
                                                    cascade = albumCascade
                                                )
                                            }
                                        }
                                    }
                                }

                                if (isSelecting) {
                                    DeleteAlbumsBar(count = selectedAlbums.size, onClick = { viewModel.requestAlbumDeletion() })
                                } else {
                                    SyncAllBar(sessionKey = sessionKey, onSynced = { viewModel.refreshAlbums() })
                                }
                            }
                        }
                        entry<NavKey.Swipe>(metadata = slowPageTransition) { key ->
                            val selectedAlbum = uiState.filteredAlbums.firstOrNull { it.id == key.albumId }
                                ?: uiState.selectedAlbum?.takeIf { it.id == key.albumId }
                                ?: Album(
                                    id = key.albumId,
                                    albumName = if (key.albumId == Album.VIRTUAL_ALL_ID) virtualAllName else (uiState.virtualNames[key.albumId] ?: albumFallbackName),
                                    assetCount = 0,
                                    albumThumbnailAssetId = null
                                )

                            SwipeScreen(
                                album = selectedAlbum,
                                sessionKey = sessionKey,
                                profileButton = profileButton,
                                userQuotaBytes = uiState.user?.quotaUsageInBytes,
                                isPaused = uiState.isLoggingInToAnotherAccount,
                                onBack = navigateBack
                            )
                        }
                        entry<NavKey.Duplicates>(metadata = slowPageTransition) {
                            val duplicatesViewModel: DuplicatesViewModel = hiltViewModel(
                                key = "duplicates-$sessionKey"
                            )
                            Column(modifier = Modifier.fillMaxSize()) {
                                AppTopBar(
                                    title = {
                                        AppTopBarTitle(
                                            text = stringResource(R.string.home_virtual_duplicates),
                                            modifier = Modifier.sharedAlbumName(Album.VIRTUAL_DUPLICATES_ID)
                                        )
                                    },
                                    onBack = navigateBack,
                                    actions = {
                                        ResetActionButton(onClick = { duplicatesViewModel.toggleResetConfirmation(true) })
                                        profileButton()
                                    }
                                )
                                DuplicatesScreen(
                                    viewModel = duplicatesViewModel,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        entry<NavKey.Settings> {
                            Box(modifier = with(popupToSettings) { Modifier.risingSettings() }) {
                                SettingsScreen(viewModel = settingsViewModel, onBack = navigateBack)
                            }
                        }
                    }
                )
            }

    if (uiState.showBackupWarning) {
        AppAlertDialog(
            onDismissRequest = { viewModel.dismissBackupWarning() },
            icon = {
                // Same 6-sided cookie and colors as the non-destructive settings dialogs.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .raisedBackground(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie6Sided.toShape()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SyncLock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.backup_warning_title),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = { Text(stringResource(R.string.backup_warning_msg)) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissBackupWarning() }) {
                    Text(stringResource(R.string.common_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (currentTopKey !is NavKey.Settings) {
                        backStack.add(NavKey.Settings)
                    }
                    viewModel.dismissBackupWarning()
                }) {
                    Text(stringResource(R.string.backup_warning_settings))
                }
            }
        )
    }

    if (uiState.showWhatsNew && !uiState.showBackupWarning) {
        WhatsNewPopup(
            withPastNews = uiState.withPastNews,
            onChooseStyle = {
                if (currentTopKey !is NavKey.Settings) {
                    backStack.add(NavKey.Settings)
                }
                viewModel.closeWhatsNew()
            },
            onClose = { viewModel.closeWhatsNew() }
        )
    }

    uiState.albumDeletion?.let { deletion ->
        DeleteAlbumsDialog(
            albums = uiState.selectedAlbums,
            userId = uiState.user?.id,
            deletion = deletion,
            onConfirm = { viewModel.deleteSelectedAlbums() },
            onDismiss = { viewModel.dismissAlbumDeletion() }
        )
    }

    if (uiState.showProfilePopup) {
        ProfilePopup(
            user = uiState.user,
            savedAccounts = uiState.savedAccounts,
            connectionStatus = uiState.connectionStatus,
            baseUrl = uiState.baseUrl,
            onClose = { viewModel.toggleProfilePopup(visible = false) },
            onSettingsClick = {
                // A second tap would close the popup halfway through.
                if (!popupToSettings.isRunning) scope.launch {
                    if (currentTopKey !is NavKey.Settings) {
                        popupToSettings.run(isGlass) { backStack.add(NavKey.Settings) }
                    }
                    viewModel.toggleProfilePopup(visible = false)
                }
            },
            toSettings = popupToSettings,
            onSwitchAccount = { viewModel.switchAccount(it) },
            onRemoveAccount = { viewModel.removeAccount(it) },
            onAddAccount = { viewModel.startAddAccount() },
            onLogout = { viewModel.logout() },
            onWhatsNewClick = { viewModel.openWhatsNew() }
        )
    }

    if (uiState.isLoggingInToAnotherAccount) {
        val currentBaseUrl = uiState.baseUrl

        val authViewModel: AuthViewModel = hiltViewModel(
            key = "add_account_auth_viewmodel"
        )

        LaunchedEffect(Unit) {
            authViewModel.prepareForAddAccount(currentBaseUrl)
        }

        Dialog(
            onDismissRequest = { viewModel.cancelAddAccount() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                // The glass page also goes behind the system bars. Before Android 11 the keyboard would then cover the fields.
                decorFitsSystemWindows = !isGlass || Build.VERSION.SDK_INT < Build.VERSION_CODES.R
            )
        ) {
            AppPage {
                AuthScreen(
                    viewModel = authViewModel,
                    onCancel = { viewModel.cancelAddAccount() }
                )
            }
        }
        
        val activeUserId by viewModel.getSessionRepository().sessionConfig.collectAsState(initial = null)
        LaunchedEffect(activeUserId) {
            if ((activeUserId != null) && (activeUserId?.userId != uiState.user?.id)) {
                viewModel.cancelAddAccount()
            }
        }
    }

    if (uiState.showStatsPopup) {
        StatsPopup(
            stats = uiState.stats,
            onClose = { viewModel.toggleStatsPopup(visible = false) }
        )
    }

            TutorialOverlay(controller = tutorialController)
        }
    }
}
