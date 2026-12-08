package com.huawei.routerinspector.navigation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.huawei.routerinspector.R
import com.huawei.routerinspector.ui.RouterInspectorViewModel
import com.huawei.routerinspector.ui.components.NextGenBackdropBox
import com.huawei.routerinspector.ui.components.RouterLoginDialog
import com.huawei.routerinspector.ui.dashboard.DashboardScreen
import com.huawei.routerinspector.ui.device.DeviceScreen
import com.huawei.routerinspector.ui.eventlog.EventLogScreen
import com.huawei.routerinspector.ui.more.MoreScreen
import com.huawei.routerinspector.ui.diagnostics.DiagnosticsScreen
import com.huawei.routerinspector.ui.network.NetworkScreen
import com.huawei.routerinspector.ui.research.ResearchScreen
import com.huawei.routerinspector.ui.settings.SettingsScreen
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.traffic.TrafficScreen
import com.huawei.routerinspector.ui.wifi.WifiScreen
import kotlinx.coroutines.launch

const val ROUTE_OVERVIEW = "overview"
const val ROUTE_NETWORK = "network"
const val ROUTE_TRAFFIC = "traffic"
const val ROUTE_DEVICE = "device"
const val ROUTE_DIAGNOSTICS = "diagnostics"
const val ROUTE_RESEARCH = "research"
const val ROUTE_WIFI = "wifi"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_MORE = "more"
const val ROUTE_EVENT_LOG = "event_log"

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navDestinations = listOf(
    NavDestinationItem(
        route = ROUTE_OVERVIEW,
        labelRes = R.string.nav_overview,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_overview"
    ),
    NavDestinationItem(
        route = ROUTE_NETWORK,
        labelRes = R.string.nav_network,
        selectedIcon = Icons.Filled.Public,
        unselectedIcon = Icons.Outlined.Public,
        testTag = "nav_network"
    ),
    NavDestinationItem(
        route = ROUTE_WIFI,
        labelRes = R.string.nav_wifi,
        selectedIcon = Icons.Filled.Apps,
        unselectedIcon = Icons.Outlined.Apps,
        testTag = "nav_wifi"
    ),
    NavDestinationItem(
        route = ROUTE_TRAFFIC,
        labelRes = R.string.nav_traffic,
        selectedIcon = Icons.Filled.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
        testTag = "nav_traffic"
    ),
    NavDestinationItem(
        route = ROUTE_MORE,
        labelRes = R.string.nav_more,
        selectedIcon = Icons.Filled.MoreHoriz,
        unselectedIcon = Icons.Outlined.MoreHoriz,
        testTag = "nav_more"
    )
)

@Composable
fun RouterInspectorApp(
    viewModel: RouterInspectorViewModel = viewModel()
) {
    val palette = LocalInspectorPalette.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_OVERVIEW
    var networkSubTab by rememberSaveable { mutableIntStateOf(0) }

    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val hostInput by viewModel.hostInput.collectAsStateWithLifecycle()
    val hostError by viewModel.hostError.collectAsStateWithLifecycle()
    val selectedProtocol by viewModel.selectedProtocol.collectAsStateWithLifecycle()
    val usernameInput by viewModel.usernameInput.collectAsStateWithLifecycle()
    val passwordInput by viewModel.passwordInput.collectAsStateWithLifecycle()
    val rememberCredentials by viewModel.rememberCredentials.collectAsStateWithLifecycle()
    val lockoutRemainingSeconds by viewModel.lockoutRemainingSeconds.collectAsStateWithLifecycle()
    val isLoggingIn by viewModel.isLoggingIn.collectAsStateWithLifecycle()
    val showLoginDialog by viewModel.showLoginDialog.collectAsStateWithLifecycle()
    val refreshInterval by viewModel.refreshInterval.collectAsStateWithLifecycle()
    val themeStyle by viewModel.themeStyle.collectAsStateWithLifecycle()
    val researchState by viewModel.researchState.collectAsStateWithLifecycle()
    val actionInProgress by viewModel.actionInProgress.collectAsStateWithLifecycle()
    val actionFeedback by viewModel.actionFeedback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    androidx.compose.runtime.LaunchedEffect(actionFeedback) {
        actionFeedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionFeedback()
        }
    }
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.msg_copied)

    fun copyToClipboard(label: String, text: String) {
        if (text.isBlank()) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        coroutineScope.launch {
            snackbarHostState.showSnackbar(copiedMessage)
        }
    }

    fun navigateToTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (showLoginDialog) {
        RouterLoginDialog(
            hostInput = hostInput,
            hostError = hostError,
            usernameInput = usernameInput,
            passwordInput = passwordInput,
            rememberCredentials = rememberCredentials,
            sessionInfo = snapshot.sessionInfo,
            lockoutRemainingSeconds = lockoutRemainingSeconds,
            isLoggingIn = isLoggingIn,
            onHostChanged = viewModel::onHostInputChanged,
            onUsernameChanged = viewModel::onUsernameChanged,
            onPasswordChanged = viewModel::onPasswordChanged,
            onRememberChanged = viewModel::onRememberCredentialsChanged,
            onLoginClick = viewModel::login,
            onLogoutClick = viewModel::logout,
            onClearSavedClick = viewModel::clearSavedCredentials,
            onDismiss = viewModel::dismissLoginDialog
        )
    }

    NextGenBackdropBox {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            val showPrimaryNav = currentRoute != ROUTE_SETTINGS && currentRoute != ROUTE_RESEARCH && currentRoute != ROUTE_EVENT_LOG

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets.statusBars,
                bottomBar = {
                    if (!useRail && showPrimaryNav) {
                        Column(
                            modifier = Modifier.background(
                                Brush.verticalGradient(
                                    listOf(
                                        palette.navSurface.copy(alpha = 0.90f),
                                        palette.navSurface.copy(alpha = 0.98f)
                                    )
                                )
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                palette.borderSubtle,
                                                CyanAccent.copy(alpha = 0.45f),
                                                palette.borderSubtle
                                            )
                                        )
                                    )
                            )
                            NavigationBar(
                                containerColor = Color.Transparent,
                                contentColor = TextPrimary,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                navDestinations.forEach { item ->
                                    val selected = currentRoute == item.route
                                    val label = stringResource(item.labelRes)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTopLevel(item.route) },
                                        icon = {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                if (selected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .padding(bottom = 4.dp)
                                                            .width(24.dp)
                                                            .height(2.5.dp)
                                                            .clip(RoundedCornerShape(50))
                                                            .background(
                                                                Brush.horizontalGradient(
                                                                    listOf(BlueAccent, CyanAccent)
                                                                )
                                                            )
                                                    )
                                                }
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = label
                                                )
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = label,
                                                fontSize = 10.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = CyanAccent,
                                            selectedTextColor = CyanAccent,
                                            indicatorColor = BlueMuted.copy(alpha = 0.72f),
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary
                                        ),
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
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
                    if (useRail && showPrimaryNav) {
                        NavigationRail(
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars),
                            containerColor = palette.navSurface.copy(alpha = 0.94f)
                        ) {
                            navDestinations.forEach { item ->
                                val selected = currentRoute == item.route
                                val label = stringResource(item.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTopLevel(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            label,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = CyanAccent,
                                        selectedTextColor = CyanAccent,
                                        indicatorColor = BlueMuted,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_OVERVIEW,
                            enterTransition = { fadeIn(animationSpec = tween(200)) },
                            exitTransition = { fadeOut(animationSpec = tween(160)) },
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 780.dp)
                        ) {
                            composable(ROUTE_OVERVIEW) {
                                DashboardScreen(
                                    snapshot = snapshot,
                                    actionInProgress = actionInProgress,
                                    onRefresh = viewModel::runDiagnostics,
                                    onOpenLogin = viewModel::openLoginDialog,
                                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                    onOpenNetworkMobile = {
                                        networkSubTab = 0
                                        navigateToTopLevel(ROUTE_NETWORK)
                                    },
                                    onOpenWifi = { navController.navigate(ROUTE_WIFI) },
                                    onOpenTraffic = { navigateToTopLevel(ROUTE_TRAFFIC) },
                                    onOpenDevice = { navigateToTopLevel(ROUTE_DEVICE) },
                                    onOpenDiagnostics = { navigateToTopLevel(ROUTE_DIAGNOSTICS) },
                                    onOpenResearch = { navController.navigate(ROUTE_RESEARCH) },
                                    onSetMobileDataEnabled = viewModel::setMobileDataEnabled,
                                    onSetWifiRadioEnabled = viewModel::setWifiRadioEnabled,
                                    onRebootRouter = viewModel::rebootRouter
                                )
                            }
                            composable(ROUTE_NETWORK) {
                                NetworkScreen(
                                    snapshot = snapshot,
                                    selectedSubTab = networkSubTab,
                                    onSelectSubTab = { networkSubTab = it },
                                    actionInProgress = actionInProgress,
                                    onSetMobileDataEnabled = viewModel::setMobileDataEnabled,
                                    onSetNetworkMode = viewModel::setNetworkMode
                                )
                            }
                            composable(ROUTE_WIFI) {
                                WifiScreen(
                                    snapshot = snapshot,
                                    onBack = { navController.popBackStack() },
                                    actionInProgress = actionInProgress,
                                    onSetWifiRadioEnabled = viewModel::setWifiRadioEnabled,
                                    onTriggerWpsPbc = viewModel::triggerWpsPbc
                                )
                            }
                            composable(ROUTE_TRAFFIC) {
                                TrafficScreen(
                                    snapshot = snapshot,
                                    actionInProgress = actionInProgress,
                                    onClearTrafficStats = viewModel::clearTrafficStats
                                )
                            }
                            composable(ROUTE_DEVICE) {
                                DeviceScreen(
                                    snapshot = snapshot,
                                    actionInProgress = actionInProgress,
                                    onCopyField = { label, value -> copyToClipboard(label, value) },
                                    onCopyAllDeviceInfo = {
                                        copyToClipboard("Device Info", viewModel.buildDeviceInfoText())
                                    },
                                    onRebootRouter = viewModel::rebootRouter
                                )
                            }
                            composable(ROUTE_DIAGNOSTICS) {
                                DiagnosticsScreen(
                                    snapshot = snapshot,
                                    hostInput = hostInput,
                                    hostError = hostError,
                                    selectedProtocol = selectedProtocol,
                                    usernameInput = usernameInput,
                                    passwordInput = passwordInput,
                                    rememberCredentials = rememberCredentials,
                                    lockoutRemainingSeconds = lockoutRemainingSeconds,
                                    isLoggingIn = isLoggingIn,
                                    onHostInputChanged = viewModel::onHostInputChanged,
                                    onApplyPreset = viewModel::applyHostPreset,
                                    onProtocolSelected = viewModel::onProtocolSelected,
                                    onRefreshGateway = viewModel::refreshGateway,
                                    onRunDiagnostics = viewModel::runDiagnostics,
                                    onUsernameChanged = viewModel::onUsernameChanged,
                                    onPasswordChanged = viewModel::onPasswordChanged,
                                    onRememberChanged = viewModel::onRememberCredentialsChanged,
                                    onLoginClick = viewModel::login,
                                    onLogoutClick = viewModel::logout,
                                    onClearSavedClick = viewModel::clearSavedCredentials,
                                    onCopyReport = {
                                        copyToClipboard("Diagnostic Report", viewModel.buildSummaryText())
                                    },
                                    onCopyHeaders = {
                                        copyToClipboard("HTTP Headers", viewModel.buildHeadersText())
                                    },
                                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                                )
                            }
                            composable(ROUTE_RESEARCH) {
                                ResearchScreen(
                                    snapshot = snapshot,
                                    state = researchState,
                                    onStart = viewModel::startResearch,
                                    onResume = viewModel::resumeResearch,
                                    onSaveReport = viewModel::saveResearchReport,
                                    onExportPackage = viewModel::exportResearchPackage,
                                    onCopyJson = {
                                        copyToClipboard("Research JSON", viewModel.researchJsonText())
                                    },
                                    onCopyText = {
                                        copyToClipboard("Research TXT", viewModel.researchText())
                                    },
                                    onOpenLogin = viewModel::openLoginDialog,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_MORE) {
                                MoreScreen(
                                    snapshot = snapshot,
                                    onOpenDevice = { navigateToTopLevel(ROUTE_DEVICE) },
                                    onOpenDiagnostics = { navigateToTopLevel(ROUTE_DIAGNOSTICS) },
                                    onOpenEventLog = { navController.navigate(ROUTE_EVENT_LOG) },
                                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                    onOpenResearch = { navController.navigate(ROUTE_RESEARCH) }
                                )
                            }
                            composable(ROUTE_EVENT_LOG) {
                                EventLogScreen(
                                    snapshot = snapshot,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    snapshot = snapshot,
                                    hostInput = hostInput,
                                    hostError = hostError,
                                    selectedProtocol = selectedProtocol,
                                    usernameInput = usernameInput,
                                    passwordInput = passwordInput,
                                    rememberCredentials = rememberCredentials,
                                    lockoutRemainingSeconds = lockoutRemainingSeconds,
                                    isLoggingIn = isLoggingIn,
                                    refreshInterval = refreshInterval,
                                    themeStyle = themeStyle,
                                    onHostInputChanged = viewModel::onHostInputChanged,
                                    onApplyPreset = viewModel::applyHostPreset,
                                    onProtocolSelected = viewModel::onProtocolSelected,
                                    onRefreshGateway = viewModel::refreshGateway,
                                    onUsernameChanged = viewModel::onUsernameChanged,
                                    onPasswordChanged = viewModel::onPasswordChanged,
                                    onRememberChanged = viewModel::onRememberCredentialsChanged,
                                    onLoginClick = viewModel::login,
                                    onLogoutClick = viewModel::logout,
                                    onClearSavedClick = viewModel::clearSavedCredentials,
                                    onRefreshIntervalSelected = viewModel::setRefreshInterval,
                                    onThemeStyleSelected = viewModel::setThemeStyle,
                                    onOpenApiDiagnostics = {
                                        navController.popBackStack()
                                        navigateToTopLevel(ROUTE_DIAGNOSTICS)
                                    },
                                    onCopyReport = {
                                        copyToClipboard("Diagnostic Report", viewModel.buildSummaryText())
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
