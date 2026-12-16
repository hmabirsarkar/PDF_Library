package com.example.presentation.navigation

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.domain.model.UpdateState
import com.example.presentation.components.AppBottomNavDestinations
import com.example.presentation.components.AppBottomNavigationBar
import com.example.presentation.components.DuplicatePdfDialog
import com.example.presentation.screens.AccountDetailsScreen
import com.example.presentation.screens.ActivityLogScreen
import com.example.presentation.screens.CloudScreen
import com.example.presentation.screens.ForceUpdateDialog
import com.example.presentation.screens.HomeScreen
import com.example.presentation.screens.LibraryScreen
import com.example.presentation.screens.LockGateScreen
import com.example.presentation.screens.NotesBookmarksScreen
import com.example.presentation.screens.OnboardingScreen
import com.example.presentation.screens.ReaderScreen
import com.example.presentation.screens.SecureFolderScreen
import com.example.presentation.screens.SettingsScreen
import com.example.presentation.screens.ToolsScreen
import com.example.presentation.screens.TrashScreen
import com.example.presentation.viewmodel.CloudEvent
import com.example.presentation.viewmodel.CloudViewModel
import com.example.presentation.viewmodel.HomeEvent
import com.example.presentation.viewmodel.HomeViewModel
import com.example.presentation.viewmodel.LibraryEvent
import com.example.presentation.viewmodel.LibraryViewModel
import com.example.presentation.viewmodel.LockGateEvent
import com.example.presentation.viewmodel.LockGatePurpose
import com.example.presentation.viewmodel.LockGateViewModel
import com.example.presentation.viewmodel.MainEvent
import com.example.presentation.viewmodel.MainUiState
import com.example.presentation.viewmodel.MainViewModel
import com.example.presentation.viewmodel.NotesBookmarksViewModel
import com.example.presentation.viewmodel.OnboardingEvent
import com.example.presentation.viewmodel.OnboardingViewModel
import com.example.presentation.viewmodel.ReaderEvent
import com.example.presentation.viewmodel.ReaderViewModel
import com.example.presentation.viewmodel.SecureFolderEvent
import com.example.presentation.viewmodel.SecureFolderViewModel
import com.example.presentation.viewmodel.SettingsEvent
import com.example.presentation.viewmodel.SettingsViewModel
import com.example.presentation.viewmodel.TrashEvent
import com.example.presentation.viewmodel.TrashViewModel
import kotlinx.coroutines.launch

/**
 * Root navigation shell hosting adaptive NavigationBar / NavigationRail, SAF import launchers,
 * Drive OAuth consent launcher, and App Lock gate.
 */
@Composable
fun PdfLibraryRoot(
    mainViewModel: MainViewModel,
    mainUiState: MainUiState
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val driveConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (activity != null) {
            mainViewModel.onDriveConsentResult(activity, result.data)
        }
    }

    val updateState by mainViewModel.updateState.collectAsStateWithLifecycle()
    val rootStage = when {
        !mainUiState.isStartupReady -> 0
        updateState is UpdateState.UpdateAvailable -> 1
        else -> 2
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(
            targetState = rootStage,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            label = "app_launch_crossfade"
        ) { stage ->
            when (stage) {
                0 -> LaunchSplashOverlay()
                1 -> {
                    val updateAvailable = updateState as? UpdateState.UpdateAvailable
                    BackHandler(enabled = true) {}
                    LaunchSplashOverlay()
                    if (updateAvailable != null) {
                        ForceUpdateDialog(
                            state = updateAvailable,
                            language = mainUiState.settings.language,
                            onStartDownloadAndInstall = mainViewModel::startUpdateDownloadAndInstall,
                            onGrantInstallPermission = {
                                if (activity != null) mainViewModel.grantInstallPermission(activity)
                            },
                            onLaunchInstaller = mainViewModel::launchInstaller,
                            onOpenBrowserFallback = { url ->
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        )
                    }
                }
                else -> {
                    val navController = rememberNavController()
                val startDestination = remember {
                    if (mainUiState.settings.onboardingCompleted) {
                        NavRoute.Home
                    } else {
                        NavRoute.Onboarding
                    }
                }

                LaunchedEffect(Unit) {
                    mainViewModel.events.collect { event ->
                        when (event) {
                            is MainEvent.RequestDriveConsent -> driveConsentLauncher.launch(event.intentSenderRequest)
                            is MainEvent.OpenImportedPdf -> navController.navigate(NavRoute.Reader(event.fileId))
                            is MainEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                        }
                    }
                }

                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDest = navBackStackEntry?.destination
                val currentTopRoute = AppBottomNavDestinations.firstOrNull { dest ->
                    currentDest?.hasRoute(dest.route::class) == true
                }?.route
                val showBottomChrome = currentTopRoute != null

                LaunchedEffect(mainUiState.settings.onboardingCompleted, currentDest) {
                    if (mainUiState.settings.onboardingCompleted &&
                        currentDest?.hasRoute(NavRoute.Onboarding::class) == true
                    ) {
                        navController.navigate(NavRoute.Home) {
                            popUpTo(NavRoute.Onboarding) { inclusive = true }
                        }
                    }
                }

                val navigateToTopDestination: (NavRoute) -> Unit = { destRoute ->
                    if (destRoute == NavRoute.Home) {
                        navController.navigate(NavRoute.Home) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                inclusive = false
                            }
                            launchSingleTop = true
                        }
                    } else {
                        navController.navigate(destRoute) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    Scaffold(
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (showBottomChrome && !useNavRail) {
                                AppBottomNavigationBar(
                                    currentRoute = currentTopRoute,
                                    onNavigate = navigateToTopDestination
                                )
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        ) {
                            if (showBottomChrome && useNavRail) {
                                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                                    AppBottomNavDestinations.forEach { dest ->
                                        val selected = currentDest?.hasRoute(dest.route::class) == true
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateToTopDestination(dest.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = dest.icon,
                                                    contentDescription = stringResource(dest.labelRes),
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(dest.labelRes),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = NavigationRailItemDefaults.colors(
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            modifier = Modifier.testTag(dest.testTag)
                                        )
                                    }
                                }
                            }

                            NavHost(
                                navController = navController,
                                startDestination = startDestination,
                                modifier = Modifier.weight(1f),
                                enterTransition = {
                                    fadeIn(animationSpec = tween(220)) + slideInHorizontally(
                                        initialOffsetX = { it / 16 },
                                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                                    )
                                },
                                exitTransition = {
                                    fadeOut(animationSpec = tween(180)) + slideOutHorizontally(
                                        targetOffsetX = { -it / 16 },
                                        animationSpec = tween(180, easing = FastOutSlowInEasing)
                                    )
                                },
                                popEnterTransition = {
                                    fadeIn(animationSpec = tween(220)) + slideInHorizontally(
                                        initialOffsetX = { -it / 16 },
                                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                                    )
                                },
                                popExitTransition = {
                                    fadeOut(animationSpec = tween(180)) + slideOutHorizontally(
                                        targetOffsetX = { it / 16 },
                                        animationSpec = tween(180, easing = FastOutSlowInEasing)
                                    )
                                }
                            ) {
                    composable<NavRoute.Onboarding> {
                        val onboardingVm: OnboardingViewModel = hiltViewModel()
                        val state by onboardingVm.uiState.collectAsStateWithLifecycle()

                        val onboardingConsentLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.StartIntentSenderForResult()
                        ) { result ->
                            if (activity != null) {
                                onboardingVm.onDriveConsentResult(activity, result.data)
                            }
                        }

                        LaunchedEffect(Unit) {
                            onboardingVm.events.collect { ev ->
                                when (ev) {
                                    is OnboardingEvent.NavigateToHome -> {
                                        navController.navigate(NavRoute.Home) {
                                            popUpTo(NavRoute.Onboarding) { inclusive = true }
                                        }
                                    }
                                    is OnboardingEvent.RequestDriveConsent -> {
                                        onboardingConsentLauncher.launch(ev.intentSenderRequest)
                                    }
                                    is OnboardingEvent.ShowMessage -> {
                                        snackbarHostState.showSnackbar(ev.message)
                                    }
                                }
                            }
                        }

                        OnboardingScreen(
                            uiState = state,
                            onSelectLanguage = onboardingVm::setLanguage,
                            onSignInClick = {
                                if (activity != null) {
                                    onboardingVm.startGoogleSignIn(activity)
                                }
                            },
                            onSkipClick = onboardingVm::skipOnboarding,
                            onDoneClick = onboardingVm::completeOnboarding
                        )
                    }

                    composable<NavRoute.Home> {
                        val vm: HomeViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        val importLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.OpenMultipleDocuments()
                        ) { uris ->
                            if (uris.isNotEmpty()) {
                                vm.importPdfs(uris.map { it.toString() })
                            }
                        }

                        LaunchedEffect(Unit) {
                            vm.events.collect { ev ->
                                when (ev) {
                                    is HomeEvent.OpenPdf -> navController.navigate(NavRoute.Reader(ev.fileId))
                                    is HomeEvent.ShowMessage -> snackbarHostState.showSnackbar(ev.message)
                                    is HomeEvent.SharePdfUri -> {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, ev.uri)
                                            putExtra(Intent.EXTRA_SUBJECT, ev.title)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, ev.title))
                                    }
                                }
                            }
                        }

                        HomeScreen(
                            uiState = state,
                            loadThumbnail = vm::loadThumbnail,
                            onSearchQueryChange = vm::onSearchQueryChange,
                            onToggleGridList = vm::toggleGridList,
                            onSetSortOrder = vm::setSortOrder,
                            onLocalImportClick = { importLauncher.launch(arrayOf("application/pdf")) },
                            onGoogleDriveClick = { navigateToTopDestination(NavRoute.Cloud) },
                            onSyncNowClick = vm::triggerSyncNow,
                            onRetrySyncClick = vm::retryFailedSync,
                            onOpenPdf = { fileId -> navController.navigate(NavRoute.Reader(fileId)) },
                            onToggleFavorite = vm::toggleFavorite,
                            onSetKeepOffline = vm::setKeepOffline,
                            onRenamePdf = vm::renamePdf,
                            onMoveToFolder = vm::moveFileToFolder,
                            onMoveToTrash = vm::moveToTrash,
                            onSharePdf = vm::sharePdf,
                            onConfirmDuplicateImport = vm::confirmDuplicateImport,
                            onDismissDuplicateImport = vm::dismissDuplicateImport
                        )
                    }

                    composable<NavRoute.Library> {
                        val vm: LibraryViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        val importLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.OpenMultipleDocuments()
                        ) { uris ->
                            if (uris.isNotEmpty()) {
                                vm.importPdfs(uris.map { it.toString() })
                            }
                        }

                        BackHandler(enabled = !state.isSelectionMode && state.currentFolderId != null) {
                            vm.navigateUpFolder()
                        }

                        LaunchedEffect(Unit) {
                            vm.events.collect { ev ->
                                when (ev) {
                                    is LibraryEvent.ShowMessage -> snackbarHostState.showSnackbar(ev.message)
                                    is LibraryEvent.SharePdfUris -> {
                                        val shareIntent = if (ev.uris.size == 1) {
                                            Intent(Intent.ACTION_SEND).apply {
                                                type = "application/pdf"
                                                putExtra(Intent.EXTRA_STREAM, ev.uris.first())
                                                putExtra(Intent.EXTRA_SUBJECT, ev.title)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                        } else {
                                            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                                type = "application/pdf"
                                                putParcelableArrayListExtra(
                                                    Intent.EXTRA_STREAM,
                                                    ArrayList(ev.uris)
                                                )
                                                putExtra(Intent.EXTRA_SUBJECT, ev.title)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, ev.title))
                                    }
                                }
                            }
                        }

                        LibraryScreen(
                            uiState = state,
                            loadThumbnail = vm::loadThumbnail,
                            onSelectTab = vm::selectTab,
                            onSearchQueryChange = vm::onSearchQueryChange,
                            onToggleGridList = vm::toggleGridList,
                            onSetSortOrder = vm::setSortOrder,
                            onToggleFavoritesFilter = vm::toggleFavoritesFilter,
                            onOpenFolder = vm::openFolder,
                            onOpenSecureFolder = { navController.navigate(NavRoute.SecureFolder) },
                            onCreateFolder = vm::createFolder,
                            onRenameFolder = vm::renameFolder,
                            onDeleteFolder = vm::deleteFolder,
                            onOpenPdf = { fileId -> navController.navigate(NavRoute.Reader(fileId)) },
                            onRenamePdf = vm::renamePdf,
                            onToggleFavorite = vm::toggleFavorite,
                            onSetKeepOffline = vm::setKeepOffline,
                            onMoveToFolder = vm::moveFileToFolder,
                            onMoveToTrash = vm::moveToTrash,
                            onSharePdf = vm::sharePdf,
                            onEnterSelection = vm::enterSelection,
                            onToggleFileSelection = vm::toggleFileSelection,
                            onSelectAllVisible = vm::selectAllVisible,
                            onClearSelection = vm::clearSelection,
                            onMoveSelectedToTrash = vm::moveSelectedToTrash,
                            onMoveSelectedToFolder = vm::moveSelectedToFolder,
                            onSetSelectedKeepOffline = vm::setSelectedKeepOffline,
                            onShareSelectedPdfs = vm::shareSelectedPdfs,
                            onConfirmDuplicateImport = vm::confirmDuplicateImport,
                            onDismissDuplicateImport = vm::dismissDuplicateImport,
                            onQuickImportClick = { importLauncher.launch(arrayOf("application/pdf")) }
                        )
                    }

                    composable<NavRoute.Cloud> {
                        val vm: CloudViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()

                        LaunchedEffect(Unit) {
                            vm.events.collect { ev ->
                                when (ev) {
                                    is CloudEvent.ShowMessage -> snackbarHostState.showSnackbar(ev.message)
                                    is CloudEvent.OpenAccountDetails -> navController.navigate(NavRoute.AccountDetails)
                                    is CloudEvent.OpenActivityLog -> navController.navigate(NavRoute.ActivityLog)
                                }
                            }
                        }

                        CloudScreen(
                            uiState = state,
                            onConnectDrive = {
                                if (activity != null) mainViewModel.startGoogleSignIn(activity)
                            },
                            onSwitchAccount = {
                                if (activity != null) mainViewModel.startGoogleSignIn(activity)
                            },
                            onDisconnectDrive = vm::confirmDisconnectDrive,
                            onSignOut = vm::confirmSignOut,
                            onSetAutoSync = vm::setAutoSync,
                            onSetWifiOnly = vm::setWifiOnly,
                            onPrimaryStatusAction = vm::onPrimaryStatusAction,
                            onSelectQueueFilter = vm::selectQueueFilter,
                            onRetryItem = vm::retryItem,
                            onRetryAllFailed = vm::retryAllFailed,
                            onQueueItemClick = vm::onQueueItemClicked,
                            onOpenAccountDetails = { navController.navigate(NavRoute.AccountDetails) },
                            onOpenActivityLog = { navController.navigate(NavRoute.ActivityLog) },
                            onOpenStorageDetails = { navigateToTopDestination(NavRoute.Settings) },
                            onRefreshAll = vm::refreshAll,
                            onRequestSignOut = vm::requestSignOut,
                            onDismissSignOut = vm::dismissSignOutDialog,
                            onRequestDisconnectDrive = vm::requestDisconnectDrive,
                            onDismissDisconnectDrive = vm::dismissDisconnectDriveDialog,
                            onAllowMobileDataOnce = vm::allowMobileDataOnceAndSync,
                            onDismissAllowMobileData = vm::dismissAllowMobileDataDialog,
                            onDismissFileDetails = vm::dismissFileDetails,
                            onDismissQueueItemDetails = vm::dismissQueueItemDetails,
                            onBackToHome = { navigateToTopDestination(NavRoute.Home) }
                        )
                    }

                    composable<NavRoute.AccountDetails> {
                        val vm: CloudViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        AccountDetailsScreen(
                            account = state.account,
                            language = state.settings.language,
                            driveQuota = state.driveQuota,
                            folderFileCount = state.driveFolderFileCount,
                            folderSizeBytes = state.driveFolderSizeBytes,
                            onBack = { navController.popBackStack() },
                            onSwitchAccount = {
                                if (activity != null) mainViewModel.startGoogleSignIn(activity)
                            },
                            onDisconnectDrive = vm::confirmDisconnectDrive,
                            onSignOut = vm::confirmSignOut
                        )
                    }

                    composable<NavRoute.ActivityLog> {
                        val vm: CloudViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        ActivityLogScreen(
                            logs = state.recentActivityLogs,
                            language = state.settings.language,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<NavRoute.Tools> {
                        val settingsVm: SettingsViewModel = hiltViewModel()
                        val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()

                        LaunchedEffect(Unit) {
                            settingsVm.events.collect { ev ->
                                if (ev is SettingsEvent.ShowMessage) {
                                    snackbarHostState.showSnackbar(ev.message)
                                }
                            }
                        }

                        ToolsScreen(
                            isBengaliModelReady = settingsState.isBengaliModelReady,
                            isDownloadingModel = settingsState.isDownloadingModel,
                            englishModelStatus = settingsState.englishModelStatus,
                            bengaliModelStatus = settingsState.bengaliModelStatus,
                            secureFileCount = settingsState.secureFileCount,
                            onOpenNotesAndBookmarks = { navController.navigate(NavRoute.NotesAndBookmarks) },
                            onOpenSecureFolder = { navController.navigate(NavRoute.SecureFolder) },
                            onOpenTrash = { navController.navigate(NavRoute.Trash) },
                            onDownloadBengaliModel = settingsVm::downloadBengaliModel,
                            onDownloadModel = settingsVm::downloadModel,
                            onDeleteModel = settingsVm::deleteModel
                        )
                    }

                    composable<NavRoute.Settings> {
                        val vm: SettingsViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()

                        LaunchedEffect(Unit) {
                            vm.refreshInfo()
                            vm.events.collect { ev ->
                                if (ev is SettingsEvent.ShowMessage) {
                                    snackbarHostState.showSnackbar(ev.message)
                                }
                            }
                        }

                        SettingsScreen(
                            uiState = state,
                            onSetThemeMode = vm::setThemeMode,
                            onSetLanguage = vm::setLanguage,
                            onSetNotifications = vm::setNotificationsEnabled,
                            onSubmitCustomCacheLimit = vm::submitCustomCacheLimit,
                            onClearCustomCacheError = vm::clearCustomCacheValidationError,
                            onConfirmLowerCacheLimit = vm::confirmLowerCacheLimit,
                            onDismissLowerCacheLimit = vm::dismissLowerCacheLimitConfirmation,
                            onClearCache = vm::clearCache,
                            onSetWifiOnly = vm::setWifiOnlySync,
                            onSetAppLockEnabled = vm::setAppLockEnabled,
                            onSetBiometricEnabled = vm::setBiometricEnabled,
                            onSetAutoLockTimeout = vm::setAutoLockTimeout,
                            onIsDisablingLastMethod = vm::isDisablingLastUnlockMethod,
                            onEnablePin = vm::enablePin,
                            onDisablePinWithVerification = vm::disablePinWithVerification,
                            onVerifyCurrentPin = vm::verifyCurrentPin,
                            onRefreshStorage = vm::refreshInfo,
                            onSignOut = vm::confirmSignOut,
                            onCheckForUpdates = { mainViewModel.checkForUpdates(manual = true) }
                        )
                    }

                    composable<NavRoute.Reader> {
                        val vm: ReaderViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        var showTranslationSheet by remember { mutableStateOf(false) }

                        LaunchedEffect(Unit) {
                            vm.events.collect { ev ->
                                when (ev) {
                                    is ReaderEvent.ShowMessage -> coroutineScope.launch {
                                        snackbarHostState.showSnackbar(ev.message)
                                    }
                                    is ReaderEvent.OpenTranslationSheet -> showTranslationSheet = true
                                    is ReaderEvent.SharePdfUri -> {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, ev.uri)
                                            putExtra(Intent.EXTRA_SUBJECT, ev.title)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, ev.title))
                                    }
                                    is ReaderEvent.OpenNoteEditor -> Unit
                                }
                            }
                        }

                        ReaderScreen(
                            uiState = state,
                            renderPageBitmap = vm::renderPageBitmap,
                            renderThumbnailBitmap = vm::renderThumbnailBitmap,
                            onBack = { navController.popBackStack() },
                            onGoToPage = vm::goToPage,
                            onSetActiveTool = vm::setActiveTool,
                            onSetSelectedColor = vm::setSelectedColor,
                            onTapPageNormalized = { x, y -> vm.selectBlockAtPoint(x, y) },
                            onHighlightSelection = vm::applySelectionHighlight,
                            onUnderlineSelection = vm::applySelectionUnderline,
                            onCopySelection = vm::copySelectedText,
                            onTranslateSelection = { vm.translateSelectedText() },
                            onSwapTranslationLanguages = vm::swapTranslationLanguages,
                            onSaveNote = vm::updateNoteText,
                            onDeleteAnnotation = vm::deleteAnnotation,
                            onToggleBookmark = vm::toggleBookmarkCurrentPage,
                            onSaveNewCopy = vm::saveAnnotatedCopy,
                            onSharePdf = vm::shareCurrentPdf,
                            onSubmitPassword = vm::submitPassword,
                            showTranslationSheet = showTranslationSheet,
                            onDismissTranslationSheet = { showTranslationSheet = false }
                        )
                    }

                    composable<NavRoute.NotesAndBookmarks> {
                        val vm: NotesBookmarksViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        NotesBookmarksScreen(
                            uiState = state,
                            onBack = { navController.popBackStack() },
                            onOpenAtPage = { fileId, page ->
                                navController.navigate(NavRoute.Reader(fileId, page))
                            },
                            onDeleteAnnotation = vm::deleteAnnotation,
                            onDeleteBookmark = vm::deleteBookmark,
                            onSearchQueryChanged = vm::setSearchQuery,
                            onSelectFileFilter = vm::setSelectedFileFilter
                        )
                    }

                    composable<NavRoute.Trash> {
                        val vm: TrashViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(Unit) {
                            vm.events.collect { ev ->
                                if (ev is TrashEvent.ShowMessage) snackbarHostState.showSnackbar(ev.message)
                            }
                        }
                        TrashScreen(
                            uiState = state,
                            onBack = { navController.popBackStack() },
                            onRestore = vm::restore,
                            onDeleteForever = vm::deletePermanently
                        )
                    }

                    composable<NavRoute.SecureFolder> {
                        val vm: SecureFolderViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        val gateVm: LockGateViewModel = hiltViewModel()
                        val gateState by gateVm.uiState.collectAsStateWithLifecycle()
                        var showVaultResetTrigger by remember { mutableStateOf(false) }

                        val secureImportLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.OpenDocument()
                        ) { uri ->
                            uri?.let { vm.importEncryptedPdf(it.toString()) }
                        }

                        LaunchedEffect(Unit) {
                            vm.events.collect { ev ->
                                when (ev) {
                                    is SecureFolderEvent.ShowMessage -> snackbarHostState.showSnackbar(ev.message)
                                    is SecureFolderEvent.OpenPdf -> navController.navigate(NavRoute.Reader(ev.fileId))
                                }
                            }
                        }

                        LaunchedEffect(Unit) {
                            gateVm.events.collect { ev ->
                                when (ev) {
                                    is LockGateEvent.Unlocked,
                                    is LockGateEvent.VaultResetAndUnlocked -> vm.unlock()
                                    is LockGateEvent.GoogleVerifiedForReset -> showVaultResetTrigger = true
                                }
                            }
                        }

                        if (state.requiresGate) {
                            LockGateScreen(
                                purpose = LockGatePurpose.SECURE_FOLDER,
                                uiState = gateState,
                                onDigitPressed = gateVm::onDigitPressed,
                                onBackspace = gateVm::onBackspace,
                                onVerifyPin = gateVm::verifyPin,
                                onBiometricSuccess = gateVm::onBiometricSuccess,
                                onResetPinAfterBiometric = gateVm::resetPinAfterBiometric,
                                onPrepareGoogleResetVerification = gateVm::prepareGoogleVerification,
                                onVerifyGoogleForReset = gateVm::verifyGoogleAccountForReset,
                                onResetVaultWithWord = gateVm::resetVaultWithConfirmation,
                                onClearError = gateVm::clearError,
                                showVaultResetTrigger = showVaultResetTrigger,
                                onConsumeVaultResetTrigger = { showVaultResetTrigger = false },
                                onBack = { navController.popBackStack() }
                            )
                        } else {
                            SecureFolderScreen(
                                uiState = state,
                                onBack = { navController.popBackStack() },
                                onImportEncrypted = {
                                    vm.suppressLockForExternalPicker()
                                    secureImportLauncher.launch(arrayOf("application/pdf"))
                                },
                                onOpenEncryptedPdf = { fileId -> navController.navigate(NavRoute.Reader(fileId)) },
                                onMoveOutOfSecureFolder = vm::moveOutOfSecureFolder,
                                onDeleteEncryptedPdf = vm::deleteEncryptedPdf
                            )
                        }
                    }
                }
            }
        }
    }

                    if (mainUiState.isLocked) {
                        BackHandler(enabled = true) {}
                        val lockVm: LockGateViewModel = hiltViewModel(key = "app_lock_gate")
                        val lockState by lockVm.uiState.collectAsStateWithLifecycle()
                        var showVaultResetTrigger by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) {
                            lockVm.events.collect { ev ->
                                when (ev) {
                                    is LockGateEvent.Unlocked,
                                    is LockGateEvent.VaultResetAndUnlocked -> mainViewModel.unlockApp()
                                    is LockGateEvent.GoogleVerifiedForReset -> showVaultResetTrigger = true
                                }
                            }
                        }
                        LockGateScreen(
                            purpose = LockGatePurpose.APP_LOCK,
                            uiState = lockState,
                            onDigitPressed = lockVm::onDigitPressed,
                            onBackspace = lockVm::onBackspace,
                            onVerifyPin = lockVm::verifyPin,
                            onBiometricSuccess = lockVm::onBiometricSuccess,
                            onResetPinAfterBiometric = lockVm::resetPinAfterBiometric,
                            onPrepareGoogleResetVerification = lockVm::prepareGoogleVerification,
                            onVerifyGoogleForReset = lockVm::verifyGoogleAccountForReset,
                            onResetVaultWithWord = lockVm::resetVaultWithConfirmation,
                            onClearError = lockVm::clearError,
                            showVaultResetTrigger = showVaultResetTrigger,
                            onConsumeVaultResetTrigger = { showVaultResetTrigger = false }
                        )
                    }

                    mainUiState.pendingDuplicate?.let { dup ->
                        DuplicatePdfDialog(
                            existingTitle = dup.existingTitle,
                            onImportAnyway = mainViewModel::confirmIncomingDuplicateImport,
                            onCancel = mainViewModel::dismissIncomingDuplicateImport
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LaunchSplashOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "splash_pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splash_icon_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .size(88.dp)
                    .scale(scale)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = stringResource(R.string.app_name),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}
