package com.huawei.routerinspector.navigation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.huawei.routerinspector.R
import com.huawei.routerinspector.ui.RouterInspectorViewModel
import com.huawei.routerinspector.ui.components.RouterLoginDialog
import com.huawei.routerinspector.ui.dashboard.DashboardScreen
import com.huawei.routerinspector.ui.device.DeviceScreen
import com.huawei.routerinspector.ui.diagnostics.DiagnosticsScreen
import com.huawei.routerinspector.ui.network.NetworkScreen
import com.huawei.routerinspector.ui.settings.SettingsScreen
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.traffic.TrafficScreen
import kotlinx.coroutines.launch

const val ROUTE_OVERVIEW = "overview"
const val ROUTE_NETWORK = "network"
const val ROUTE_TRAFFIC = "traffic"
const val ROUTE_DEVICE = "device"
const val ROUTE_DIAGNOSTICS = "diagnostics"
const val ROUTE_SETTINGS = "settings"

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
        selectedIcon = Icons.Filled.Wifi,
        unselectedIcon = Icons.Outlined.Wifi,
        testTag = "nav_network"
    ),
    NavDestinationItem(
        route = ROUTE_TRAFFIC,
        labelRes = R.string.nav_traffic,
        selectedIcon = Icons.Filled.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
        testTag = "nav_traffic"
    ),
    NavDestinationItem(
        route = ROUTE_DEVICE,
        labelRes = R.string.nav_device,
        selectedIcon = Icons.Filled.DeveloperBoard,
        unselectedIcon = Icons.Outlined.DeveloperBoard,
        testTag = "nav_device"
    ),
    NavDestinationItem(
        route = ROUTE_DIAGNOSTICS,
        labelRes = R.string.nav_diagnostics,
        selectedIcon = Icons.Filled.MonitorHeart,
        unselectedIcon = Icons.Outlined.MonitorHeart,
        testTag = "nav_diagnostics"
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

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        val useRail = maxWidth >= 600.dp
        val showPrimaryNav = currentRoute != ROUTE_SETTINGS

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = palette.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.statusBars,
            bottomBar = {
                if (!useRail && showPrimaryNav) {
                    Column {
                        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
                        NavigationBar(
                            containerColor = palette.navSurface,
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
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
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
                        containerColor = palette.navSurface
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
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 780.dp)
                    ) {
                        composable(ROUTE_OVERVIEW) {
                            DashboardScreen(
                                snapshot = snapshot,
                                onRefresh = viewModel::runDiagnostics,
                                onOpenLogin = viewModel::openLoginDialog,
                                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                onOpenNetworkMobile = {
                                    networkSubTab = 0
                                    navigateToTopLevel(ROUTE_NETWORK)
                                },
                                onOpenNetworkWifi = {
                                    networkSubTab = 1
                                    navigateToTopLevel(ROUTE_NETWORK)
                                },
                                onOpenTraffic = { navigateToTopLevel(ROUTE_TRAFFIC) },
                                onOpenDiagnostics = { navigateToTopLevel(ROUTE_DIAGNOSTICS) }
                            )
                        }
                        composable(ROUTE_NETWORK) {
                            NetworkScreen(
                                snapshot = snapshot,
                                selectedSubTab = networkSubTab,
                                onSelectSubTab = { networkSubTab = it }
                            )
                        }
                        composable(ROUTE_TRAFFIC) {
                            TrafficScreen(snapshot = snapshot)
                        }
                        composable(ROUTE_DEVICE) {
                            DeviceScreen(
                                snapshot = snapshot,
                                onCopyField = { label, value -> copyToClipboard(label, value) },
                                onCopyAllDeviceInfo = {
                                    copyToClipboard("Device Info", viewModel.buildDeviceInfoText())
                                }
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
