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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import com.reframe.player.data.ThemeMode
import com.reframe.player.data.model.VideoItem
import com.reframe.player.player.PlayerViewModel
import com.reframe.player.ui.home.HomeScreen
import com.reframe.player.ui.i18n.AppLocale
import com.reframe.player.ui.i18n.LocalChinese
import com.reframe.player.ui.i18n.tr
import com.reframe.player.ui.library.LibraryViewModel
import com.reframe.player.ui.player.PlayerScreen
import com.reframe.player.ui.settings.LibraryVisibilityScreen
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
            val settings = app.container.settingsRepository
            val themeId by settings.themeId.collectAsStateWithLifecycle()
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val language by settings.language.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val chinese = remember(language) { AppLocale.apply(language) }
            CompositionLocalProvider(LocalChinese provides chinese) {
                ReframeTheme(themeId = themeId, darkTheme = darkTheme) {
                    ReframeRoot()
                }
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
    // The bottom bar slot always reserves the same height (even on full-screen routes where the
    // bar is hidden) so Scaffold's inner padding never changes while a route transition runs.
    // Screens apply that stable padding themselves; changing the NavHost padding mid-transition
    // is what made pages jump / shift when going between a full-screen page and a tab page.
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val bottomBarHeight = 80.dp + navBarBottom

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // Ignoring-visibility insets keep the page height fixed when the player hides or restores
        // the system bars, so the library never jumps while switching to / from playback.
        contentWindowInsets = WindowInsets.systemBarsIgnoringVisibility,
        bottomBar = {
            Box(modifier = Modifier.fillMaxWidth().height(bottomBarHeight)) {
                AnimatedVisibility(
                    visible = showBars,
                    enter = slideInVertically(tween(220)) { it } + fadeIn(tween(180)),
                    exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160)),
                ) {
                    ReframeBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = { route -> navigateTab(navController, route) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(320)) { it / 10 } },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(280)) { it / 10 } },
        ) {
            composable(ROUTE_HOME) {
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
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
            }
            composable(ROUTE_VIDEOS) {
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    VideosScreen(
                        state = state,
                        loader = loader,
                        accessRequested = accessRequested,
                        onOpenVideo = openVideo,
                        onPlayRandom = openLucky,
                        onImport = importVideo,
                        onAllowAccess = requestAccess,
                        onAnalyzeAll = libraryViewModel::analyzeAll,
                        onCancelScan = libraryViewModel::cancelScan,
                        onQueryChange = libraryViewModel::setQuery,
                        onFilterSelected = libraryViewModel::setFilter,
                        onSortSelected = libraryViewModel::setSort,
                        onFolderSelected = libraryViewModel::setFolder,
                        onViewModeSelected = libraryViewModel::setViewMode,
                        onResetFilters = libraryViewModel::resetFilters,
                    )
                }
            }
            composable(ROUTE_SETTINGS) {
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    SettingsScreen(
                        state = state,
                        loader = loader,
                        accessRequested = accessRequested,
                        onOpenVideo = openVideo,
                        onAllowAccess = requestAccess,
                        onImport = importVideo,
                        onAnalyzeAll = libraryViewModel::analyzeAll,
                        onCancelScan = libraryViewModel::cancelScan,
                        onClearAnalyses = libraryViewModel::clearAnalyses,
                        onOpenHidden = { navController.navigate(ROUTE_SETTINGS_HIDDEN) },
                        onAutoScanNewChange = libraryViewModel::setAutoScanNew,
                        onDefaultLayoutSelected = libraryViewModel::setDefaultLayoutMode,
                        onShowWelcomeTip = libraryViewModel::resetWelcomeTip,
                        onThemeSelected = libraryViewModel::setThemeId,
                        onThemeModeSelected = libraryViewModel::setThemeMode,
                        onLanguageSelected = libraryViewModel::setLanguage,
                        onDoubleTapChange = libraryViewModel::setDoubleTapGestures,
                        onSwipeChange = libraryViewModel::setSwipeGestures,
                        onLocalModelsEnabledChange = libraryViewModel::setLocalModelsEnabled,
                        onEnhanceEnabledChange = libraryViewModel::setEnhanceEnabled,
                        onEnhanceLevelChange = libraryViewModel::setEnhanceLevel,
                        onFollowEnabledChange = libraryViewModel::setFollowEnabled,
                        onScanEnhance = libraryViewModel::scanEnhanceAll,
                        onCancelEnhanceScan = libraryViewModel::cancelEnhanceScan,
                        onScanTrack = libraryViewModel::scanTrackAll,
                        onCancelTrackScan = libraryViewModel::cancelTrackScan,
                        onClearLocalModels = libraryViewModel::clearLocalModels,
                    )
                }
            }
            composable(ROUTE_SETTINGS_HIDDEN) {
                LibraryVisibilityScreen(
                    state = state,
                    onFolderExcludedChange = libraryViewModel::setFolderExcluded,
                    onVideoExcludedChange = libraryViewModel::setVideoExcluded,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(ROUTE_STATS) {
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    StatsScreen(
                        state = stats,
                        loader = loader,
                        onRangeSelected = statsViewModel::setRange,
                        onOpenVideo = openVideo,
                        onPlayRandom = openLucky,
                        onClearHistory = statsViewModel::clearHistory,
                    )
                }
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
                label = { Text(tr(destination.labelEn, destination.labelZh)) },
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

private enum class TopLevelDestination(val route: String, val labelEn: String, val labelZh: String, val icon: ImageVector) {
    HOME(ROUTE_HOME, "Home", "首页", Icons.Rounded.Home),
    VIDEOS(ROUTE_VIDEOS, "Videos", "视频", Icons.Rounded.VideoLibrary),
    STATS(ROUTE_STATS, "Stats", "统计", Icons.Rounded.Insights),
    SETTINGS(ROUTE_SETTINGS, "Settings", "设置", Icons.Rounded.Settings),
}

private const val ROUTE_HOME = "home"
private const val ROUTE_VIDEOS = "videos"
private const val ROUTE_STATS = "stats"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_SETTINGS_HIDDEN = "settings/hidden"
private const val ROUTE_PLAYER = "player/{${PlayerViewModel.ARG_VIDEO_KEY}}"
