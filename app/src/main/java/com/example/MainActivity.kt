package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.RuleEvaluationResult
import com.example.ui.FocusGuardViewModel
import com.example.ui.components.DistractionBlockedScreen
import com.example.ui.screens.BlockerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.StudyBrowserScreen
import com.example.ui.theme.FocusGuardTheme

private enum class TopDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    BLOCKER("blocker", "Blocker", Icons.Filled.Shield, Icons.Outlined.Shield),
    STATISTICS("statistics", "Statistics", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FocusGuardAppRoot()
        }
    }
}

@Composable
fun FocusGuardAppRoot(
    viewModel: FocusGuardViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val timerSnapshot by viewModel.timerSnapshot.collectAsStateWithLifecycle()
    val isProtectionActive by viewModel.isProtectionActive.collectAsStateWithLifecycle()
    val manualProtectionPaused by viewModel.manualProtectionPaused.collectAsStateWithLifecycle()
    val lastCompletedSession by viewModel.lastCompletedSession.collectAsStateWithLifecycle()
    val websiteRules by viewModel.websiteRules.collectAsStateWithLifecycle()
    val channelRules by viewModel.youtubeChannelRules.collectAsStateWithLifecycle()
    val videoRules by viewModel.youtubeVideoRules.collectAsStateWithLifecycle()
    val keywordRules by viewModel.keywordRules.collectAsStateWithLifecycle()
    val ruleConflicts by viewModel.ruleConflicts.collectAsStateWithLifecycle()
    val recentSessions by viewModel.focusSessions.collectAsStateWithLifecycle()
    val statistics by viewModel.statistics.collectAsStateWithLifecycle()
    val canModifyRules by viewModel.canModifyRules.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showStudyBrowser by rememberSaveable { mutableStateOf(false) }
    var previewBlockedTarget by remember { mutableStateOf<Pair<String, RuleEvaluationResult>?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission state handled gracefully when starting timer */ }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusBanner()
        }
    }

    FocusGuardTheme(themeMode = settings.themeMode) {
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route ?: TopDestination.HOME.route

        if (previewBlockedTarget != null) {
            BackHandler { previewBlockedTarget = null }
            val (target, evaluation) = previewBlockedTarget!!
            Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { innerPadding ->
                DistractionBlockedScreen(
                    blockedTarget = target,
                    evaluation = evaluation,
                    remainingSeconds = timerSnapshot.remainingSeconds,
                    onReturnToStudy = { previewBlockedTarget = null },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            return@FocusGuardTheme
        }

        if (showStudyBrowser) {
            Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { innerPadding ->
                StudyBrowserScreen(
                    isProtectionActive = isProtectionActive,
                    remainingSeconds = timerSnapshot.remainingSeconds,
                    evaluateUrl = { url, title, channel ->
                        viewModel.evaluateContent(url, title, channel)
                    },
                    onClose = { showStudyBrowser = false },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            return@FocusGuardTheme
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar {
                            TopDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail {
                            TopDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = TopDestination.HOME.route,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(TopDestination.HOME.route) {
                            HomeScreen(
                                snapshot = timerSnapshot,
                                settings = settings,
                                statistics = statistics,
                                isProtectionActive = isProtectionActive,
                                manualProtectionPaused = manualProtectionPaused,
                                lastCompletedSession = lastCompletedSession,
                                onStartOrResume = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    viewModel.startOrResumeTimer()
                                },
                                onPause = { viewModel.pauseTimer() },
                                onStop = { viewModel.stopTimer() },
                                onSelectSessionType = { viewModel.selectSessionType(it) },
                                onDismissCompletion = { viewModel.dismissCompletionBanner() },
                                onTogglePauseProtection = { viewModel.setManualProtectionPaused(it) },
                                onOpenStudyBrowser = { showStudyBrowser = true }
                            )
                        }

                        composable(TopDestination.BLOCKER.route) {
                            BlockerScreen(
                                settings = settings,
                                isProtectionActive = isProtectionActive,
                                canModifyBlockRules = canModifyRules,
                                websiteRules = websiteRules,
                                channelRules = channelRules,
                                videoRules = videoRules,
                                keywordRules = keywordRules,
                                conflicts = ruleConflicts,
                                onToggleBlockAdultSites = { viewModel.setBlockAdultSites(it) },
                                onToggleBlockKeywordsOnWebsites = { viewModel.setBlockKeywordsOnWebsites(it) },
                                onAddWebsitePack = { label, entries -> viewModel.addWebsiteRulePack(label, entries) },
                                onAddWebsiteRule = { pattern, isAllowed, subs, note ->
                                    viewModel.addWebsiteRule(pattern, isAllowed, subs, note)
                                },
                                onUpdateWebsiteRule = { viewModel.updateWebsiteRule(it) },
                                onDeleteWebsiteRule = { viewModel.deleteWebsiteRule(it) },
                                onAddChannel = { input, name -> viewModel.addYouTubeChannel(input, name) },
                                onToggleChannel = { viewModel.toggleYouTubeChannel(it) },
                                onDeleteChannel = { viewModel.deleteYouTubeChannel(it) },
                                onAddVideos = { urls, title -> viewModel.addYouTubeVideos(urls, title) },
                                onDeleteVideo = { viewModel.deleteYouTubeVideo(it) },
                                onAddKeyword = { kw, isEdu -> viewModel.addKeyword(kw, isEdu) },
                                onToggleKeyword = { viewModel.toggleKeyword(it) },
                                onDeleteKeyword = { viewModel.deleteKeyword(it) },
                                buildSyncJson = { viewModel.buildCurrentSyncJson() },
                                onRegenerateToken = { viewModel.regenerateSyncToken() },
                                onEvaluateTarget = { url, title, channel ->
                                    viewModel.evaluateContent(url, title, channel)
                                },
                                onPreviewBlockingScreen = { target, result ->
                                    previewBlockedTarget = target to result
                                },
                                onOpenStudyBrowser = { showStudyBrowser = true }
                            )
                        }

                        composable(TopDestination.STATISTICS.route) {
                            StatisticsScreen(
                                statistics = statistics,
                                recentSessions = recentSessions
                            )
                        }

                        composable(TopDestination.SETTINGS.route) {
                            SettingsScreen(
                                settings = settings,
                                canModifyProtection = canModifyRules,
                                onUpdateDurations = { f, sb, lb, sbl ->
                                    viewModel.updatePomodoroDurations(f, sb, lb, sbl)
                                },
                                onSetAutoStartBreaks = { viewModel.setAutoStartBreaks(it) },
                                onSetAutoStartFocus = { viewModel.setAutoStartFocus(it) },
                                onSetProtectionMode = { viewModel.setProtectionMode(it) },
                                onSetPausePolicy = { viewModel.setPausePolicy(it) },
                                onSetCustomToggles = { w, y, k -> viewModel.setCustomToggles(w, y, k) },
                                onSetBlockAdultSites = { viewModel.setBlockAdultSites(it) },
                                onSetBlockKeywordsOnWebsites = { viewModel.setBlockKeywordsOnWebsites(it) },
                                onSetThemeMode = { viewModel.setThemeMode(it) },
                                onSetNotificationSound = { viewModel.setNotificationSound(it) },
                                onSetLocalSyncEnabled = { viewModel.setLocalSyncEnabled(it) }
                            )
                        }
                    }
                }
            }
        }
    }
}
