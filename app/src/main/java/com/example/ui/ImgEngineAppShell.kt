package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.domain.model.StudioToolId
import com.example.domain.model.ToolCategory
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.AboutPrivacyScreen
import com.example.ui.screens.BatchQueueScreen
import com.example.ui.screens.CameraCaptureScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolWorkspaceScreen
import com.example.ui.viewmodel.HomeAndLibraryViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ImgEngineAppShell(
    mainViewModel: MainViewModel,
    widthSizeClass: WindowWidthSizeClass
) {
    val settings by mainViewModel.userSettings.collectAsStateWithLifecycle()
    val isSettingsLoaded by mainViewModel.isSettingsLoaded.collectAsStateWithLifecycle()
    val pendingSharedUris by mainViewModel.pendingSharedUris.collectAsStateWithLifecycle()
    val homeViewModel: HomeAndLibraryViewModel = hiltViewModel()
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    var pendingEditorTab by remember { mutableIntStateOf(0) }
    val editToolPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val persisted = homeViewModel.persistImportedUri(uri) ?: uri
                navController.navigate(AppRoute.Editor(persisted.toString(), -1L, pendingEditorTab))
            }
        }
    }

    LaunchedEffect(pendingSharedUris) {
        if (pendingSharedUris.isNotEmpty()) {
            val uris = pendingSharedUris
            mainViewModel.consumeSharedUris()
            if (uris.size == 1) {
                val persisted = homeViewModel.persistImportedUri(uris.first()) ?: uris.first()
                navController.navigate(AppRoute.Editor(persisted.toString(), -1L, 0))
            } else {
                val joined = uris.joinToString("|") { it.toString() }
                navController.navigate(AppRoute.ToolWorkspace(StudioToolId.FORMAT_CONVERTER.name, joined))
            }
        }
    }

    if (!isSettingsLoaded) return

    val startDestination: AppRoute = remember {
        if (settings.onboardingCompleted) AppRoute.Home else AppRoute.Onboarding
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val isTopLevel = currentDest?.let { dest ->
        dest.hasRoute<AppRoute.Home>() ||
            dest.hasRoute<AppRoute.Projects>() ||
            dest.hasRoute<AppRoute.Batch>() ||
            dest.hasRoute<AppRoute.Settings>()
    } ?: false

    val content: @Composable () -> Unit = {
        SharedTransitionLayout {
            NavHost(
                navController = navController,
                startDestination = startDestination
            ) {
                composable<AppRoute.Onboarding> {
                    OnboardingScreen(
                        onFinish = {
                            mainViewModel.completeOnboarding()
                            navController.navigate(AppRoute.Home) {
                                popUpTo(AppRoute.Onboarding) { inclusive = true }
                            }
                        }
                    )
                }

                composable<AppRoute.Home> {
                    HomeScreen(
                        viewModel = homeViewModel,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this@composable,
                        onOpenEditor = { uri, projectId, tab ->
                            navController.navigate(AppRoute.Editor(uri.toString(), projectId, tab))
                        },
                        onOpenCamera = {
                            navController.navigate(AppRoute.Camera(scanQrMode = false))
                        },
                        onOpenTool = { tool ->
                            if (tool.category == ToolCategory.EDIT) {
                                pendingEditorTab = when (tool.id) {
                                    StudioToolId.CROP_TRANSFORM, StudioToolId.SOCIAL_RESIZE -> 0
                                    StudioToolId.COLOR_CURVES -> 1
                                    StudioToolId.FILTERS_LUT -> 2
                                    StudioToolId.BLUR_REDACT -> 3
                                    StudioToolId.DRAW_SHAPES -> 4
                                    StudioToolId.TEXT_STICKERS -> 5
                                    StudioToolId.WATERMARK_STUDIO -> 6
                                    else -> 1
                                }
                                editToolPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } else {
                                navController.navigate(AppRoute.ToolWorkspace(tool.id.name, null))
                            }
                        },
                        onOpenBatchTool = { uris, toolId ->
                            val joined = uris.joinToString("|") { it.toString() }
                            navController.navigate(AppRoute.ToolWorkspace(toolId.name, joined))
                        },
                        onSeeAllProjects = {
                            navController.navigate(AppRoute.Projects) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable<AppRoute.Projects> {
                    ProjectsScreen(
                        viewModel = homeViewModel,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this@composable,
                        onOpenProject = { uri, id ->
                            navController.navigate(AppRoute.Editor(uri.toString(), id, 0))
                        }
                    )
                }

                composable<AppRoute.Batch> {
                    BatchQueueScreen(viewModel = homeViewModel)
                }

                composable<AppRoute.Settings> {
                    SettingsScreen(
                        mainViewModel = mainViewModel,
                        onOpenAbout = { navController.navigate(AppRoute.About) }
                    )
                }

                composable<AppRoute.About> {
                    AboutPrivacyScreen(onBack = { navController.popBackStack() })
                }

                composable<AppRoute.Camera> { entry ->
                    val args = entry.toRoute<AppRoute.Camera>()
                    CameraCaptureScreen(
                        scanQrMode = args.scanQrMode,
                        onPhotoCaptured = { uri ->
                            scope.launch {
                                val persisted = homeViewModel.persistImportedUri(uri) ?: uri
                                navController.popBackStack()
                                navController.navigate(AppRoute.Editor(persisted.toString(), -1L, 0))
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Editor> { entry ->
                    val args = entry.toRoute<AppRoute.Editor>()
                    EditorScreen(
                        uriString = args.uriString,
                        projectId = args.projectId,
                        initialTab = args.initialTab,
                        widthSizeClass = widthSizeClass,
                        hapticsEnabled = settings.hapticsEnabled,
                        onBack = { navController.popBackStack() },
                        onExport = { navController.navigate(AppRoute.Export) }
                    )
                }

                composable<AppRoute.Export> {
                    ExportScreen(onBack = { navController.popBackStack() })
                }

                composable<AppRoute.ToolWorkspace> { entry ->
                    val args = entry.toRoute<AppRoute.ToolWorkspace>()
                    ToolWorkspaceScreen(
                        toolIdName = args.toolId,
                        initialUriString = args.initialUri,
                        onBack = { navController.popBackStack() },
                        onLaunchQrCamera = { navController.navigate(AppRoute.Camera(scanQrMode = true)) }
                    )
                }
            }
        }
    }

    if (isTopLevel) {
        NavigationSuiteScaffold(
            navigationSuiteItems = {
                val navItems = listOf(
                    Triple(AppRoute.Home, R.string.nav_home, Icons.Rounded.Home to Icons.Outlined.Home),
                    Triple(AppRoute.Projects, R.string.nav_projects, Icons.Rounded.PhotoLibrary to Icons.Outlined.PhotoLibrary),
                    Triple(AppRoute.Batch, R.string.nav_batch, Icons.Rounded.AutoMode to Icons.Outlined.AutoMode),
                    Triple(AppRoute.Settings, R.string.nav_settings, Icons.Rounded.Settings to Icons.Outlined.Settings)
                )
                navItems.forEach { (route, labelRes, iconPair) ->
                    val selected = when (route) {
                        AppRoute.Home -> currentDest?.hasRoute<AppRoute.Home>() == true
                        AppRoute.Projects -> currentDest?.hasRoute<AppRoute.Projects>() == true
                        AppRoute.Batch -> currentDest?.hasRoute<AppRoute.Batch>() == true
                        AppRoute.Settings -> currentDest?.hasRoute<AppRoute.Settings>() == true
                        else -> false
                    }
                    item(
                        selected = selected,
                        onClick = {
                            navController.navigate(route) {
                                popUpTo(AppRoute.Home) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (selected) iconPair.first else iconPair.second,
                                contentDescription = stringResource(labelRes)
                            )
                        },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }
        ) {
            content()
        }
    } else {
        content()
    }
}
