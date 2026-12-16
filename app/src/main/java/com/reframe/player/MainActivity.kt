@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.reframe.player

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.reframe.player.data.model.VideoItem
import com.reframe.player.player.PlayerViewModel
import com.reframe.player.ui.home.HomeScreen
import com.reframe.player.ui.library.LibraryViewModel
import com.reframe.player.ui.player.PlayerScreen
import com.reframe.player.ui.settings.SettingsScreen
import com.reframe.player.ui.stats.StatsScreen
import com.reframe.player.ui.stats.StatsViewModel
import com.reframe.player.ui.theme.ReframeTheme
import com.reframe.player.ui.videos.VideosScreen
import com.reframe.player.util.MediaAccess
import com.reframe.player.util.MediaPermissions

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val app = applicationContext as ReframeApp
            val themeId by app.container.settingsRepository.themeId.collectAsStateWithLifecycle()
            ReframeTheme(themeId = themeId) {
                ReframeRoot()
            }
        }
    }
}

@Composable
private fun ReframeRoot() {
    val navController = rememberNavController()
    val context = LocalContext.current
    val app = context.applicationContext as ReframeApp

    // One library view model shared by Home, Videos and Settings.
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = viewModelFactory {
            initializer { LibraryViewModel(app, app.container) }
        },
    )
    val state by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val statsViewModel: StatsViewModel = viewModel(
        factory = viewModelFactory {
            initializer { StatsViewModel(app, app.container) }
        },
    )
    val stats by statsViewModel.uiState.collectAsStateWithLifecycle()
    val loader = remember(app) { app.container.thumbnailLoader }
    val snackbarHostState = remember { SnackbarHostState() }
    var accessRequested by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        accessRequested = true
        libraryViewModel.refresh()
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) libraryViewModel.importVideo(uri)
    }

    val requestAccess: () -> Unit = {
        if (accessRequested && state.access == MediaAccess.NONE) {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        } else {
            permissionLauncher.launch(MediaPermissions.requestPermissions())
        }
    }
    val importVideo: () -> Unit = { importLauncher.launch(arrayOf("video/*")) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        libraryViewModel.onResume()
        statsViewModel.onResume()
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        libraryViewModel.consumeMessage()
    }

    val openVideo: (VideoItem) -> Unit = { video ->
        navController.navigate("player/${Uri.encode(video.key)}")
    }
    val openLucky: () -> Unit = {
        libraryViewModel.randomVideo()?.let(openVideo)
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBars = TopLevelDestination.entries.any { it.route == currentRoute }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // Ignoring-visibility insets keep the page height fixed when the player hides or restores
        // the system bars, so the library never jumps while switching to / from playback.
        contentWindowInsets = WindowInsets.systemBarsIgnoringVisibility,
        bottomBar = {
            if (showBars) {
                ReframeBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = { route -> navigateTab(navController, route) },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
            modifier = Modifier
                .fillMaxSize()
                .then(if (showBars) Modifier.padding(innerPadding) else Modifier),
            enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(320)) { it / 10 } },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(280)) { it / 10 } },
        ) {
            composable(ROUTE_HOME) {
                HomeScreen(
                    state = state,
                    stats = stats,
                    loader = loader,
                    accessRequested = accessRequested,
                    onOpenVideo = openVideo,
                    onOpenSettings = { navigateTab(navController, ROUTE_SETTINGS) },
                    onOpenStats = { navigateTab(navController, ROUTE_STATS) },
                    onLucky = openLucky,
                    onAllowAccess = requestAccess,
                    onImport = importVideo,
                    onAnalyzeAll = libraryViewModel::analyzeAll,
                    onCancelScan = libraryViewModel::cancelScan,
                    onDismissTip = libraryViewModel::dismissWelcomeTip,
                )
            }
            composable(ROUTE_VIDEOS) {
                VideosScreen(
                    state = state,
                    loader = loader,
                    accessRequested = accessRequested,
                    onOpenVideo = openVideo,
                    onImport = importVideo,
                    onAllowAccess = requestAccess,
                    onAnalyzeAll = libraryViewModel::analyzeAll,
                    onCancelScan = libraryViewModel::cancelScan,
                    onQueryChange = libraryViewModel::setQuery,
                    onFilterSelected = libraryViewModel::setFilter,
                    onSortSelected = libraryViewModel::setSort,
                    onFolderSelected = libraryViewModel::setFolder,
                    onResetFilters = libraryViewModel::resetFilters,
                )
            }
            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    state = state,
                    accessRequested = accessRequested,
                    onAllowAccess = requestAccess,
                    onImport = importVideo,
                    onAnalyzeAll = libraryViewModel::analyzeAll,
                    onCancelScan = libraryViewModel::cancelScan,
                    onClearAnalyses = libraryViewModel::clearAnalyses,
                    onAutoScanNewChange = libraryViewModel::setAutoScanNew,
                    onDefaultLayoutSelected = libraryViewModel::setDefaultLayoutMode,
                    onShowWelcomeTip = libraryViewModel::resetWelcomeTip,
                    onThemeSelected = libraryViewModel::setThemeId,
                    onDoubleTapChange = libraryViewModel::setDoubleTapGestures,
                    onSwipeChange = libraryViewModel::setSwipeGestures,
                )
            }
            composable(ROUTE_STATS) {
                StatsScreen(
                    state = stats,
                    loader = loader,
                    onRangeSelected = statsViewModel::setRange,
                    onOpenVideo = openVideo,
                    onPlayRandom = openLucky,
                    onClearHistory = statsViewModel::clearHistory,
                )
            }
            composable(
                route = ROUTE_PLAYER,
                arguments = listOf(navArgument(PlayerViewModel.ARG_VIDEO_KEY) { type = NavType.StringType }),
            ) {
                val viewModel: PlayerViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            PlayerViewModel(
                                container = app.container,
                                savedStateHandle = createSavedStateHandle(),
                                application = app,
                            )
                        }
                    },
                )
                PlayerScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

@Composable
private fun ReframeBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(
        containerColor = colors.surfaceContainer,
        windowInsets = WindowInsets.navigationBarsIgnoringVisibility.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
        ),
    ) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentRoute == destination.route
            NavigationBarItem(
                selected = selected,
                onClick = { if (!selected) onNavigate(destination.route) },
                icon = { Icon(destination.icon, contentDescription = null) },
                label = { Text(destination.label) },
            )
        }
    }
}

private fun navigateTab(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private enum class TopLevelDestination(val route: String, val label: String, val icon: ImageVector) {
    HOME(ROUTE_HOME, "Home", Icons.Rounded.Home),
    VIDEOS(ROUTE_VIDEOS, "Videos", Icons.Rounded.VideoLibrary),
    STATS(ROUTE_STATS, "Stats", Icons.Rounded.Insights),
    SETTINGS(ROUTE_SETTINGS, "Settings", Icons.Rounded.Settings),
}

private const val ROUTE_HOME = "home"
private const val ROUTE_VIDEOS = "videos"
private const val ROUTE_STATS = "stats"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_PLAYER = "player/{${PlayerViewModel.ARG_VIDEO_KEY}}"
