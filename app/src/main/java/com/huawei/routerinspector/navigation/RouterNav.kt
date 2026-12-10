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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Wifi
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.size
import com.huawei.routerinspector.ui.theme.PurpleAccent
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
import com.huawei.routerinspector.ui.diagnostics.DiagnosticsScreen
import com.huawei.routerinspector.ui.research.ResearchScreen
import com.huawei.routerinspector.ui.diagnostics.RouterToolsScreen
import com.huawei.routerinspector.ui.backup.BackupScreen
import com.huawei.routerinspector.ui.firmware.FirmwareManagerScreen
import com.huawei.routerinspector.ui.more.EventLogScreen
import com.huawei.routerinspector.ui.more.MoreScreen
import com.huawei.routerinspector.ui.monitor.ConnectedDevicesScreen
import com.huawei.routerinspector.ui.monitor.LteMonitorScreen
import com.huawei.routerinspector.ui.more.SmsScreen
import com.huawei.routerinspector.ui.network.NetworkScreen
import com.huawei.routerinspector.ui.settings.SettingsScreen
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.traffic.TrafficScreen
import com.huawei.routerinspector.ui.wifi.WifiRepeaterScreen
import com.huawei.routerinspector.ui.wifi.WifiScreen
import kotlinx.coroutines.launch

const val ROUTE_OVERVIEW = "overview"
const val ROUTE_NETWORK = "network"
const val ROUTE_WIFI = "wifi"
const val ROUTE_WIFI_REPEATER = "wifi_repeater"
const val ROUTE_TRAFFIC = "traffic"
const val ROUTE_MORE = "more"

const val ROUTE_DEVICE = "device"
const val ROUTE_DIAGNOSTICS = "diagnostics"
const val ROUTE_RESEARCH = "research"
const val ROUTE_FIRMWARE = "firmware"
const val ROUTE_BACKUP = "backup"
const val ROUTE_ROUTER_TOOLS = "router_tools"
const val ROUTE_SMS = "sms"
const val ROUTE_EVENT_LOG = "event_log"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_LTE_MONITOR = "lte_monitor"
const val ROUTE_DEVICES = "devices"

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
        selectedIcon = Icons.Filled.Wifi,
        unselectedIcon = Icons.Outlined.Wifi,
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

private val moreSectionRoutes = setOf(
    ROUTE_MORE,
    ROUTE_DEVICE,
    ROUTE_DIAGNOSTICS,
    ROUTE_RESEARCH,
    ROUTE_FIRMWARE,
    ROUTE_ROUTER_TOOLS,
    ROUTE_SMS,
    ROUTE_EVENT_LOG,
    ROUTE_SETTINGS,
    ROUTE_LTE_MONITOR,
    ROUTE_DEVICES
)

@Composable
fun RouterInspectorApp(
    viewModel: RouterInspectorViewModel = viewModel()
) {
    val palette = LocalInspectorPalette.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_OVERVIEW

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
    val controlState by viewModel.controlState.collectAsStateWithLifecycle()
    val actionFeedback by viewModel.actionFeedback.collectAsStateWithLifecycle()
    val researchRunState by viewModel.researchRunState.collectAsStateWithLifecycle()
    val firmwareAnalysis by viewModel.firmwareAnalysis.collectAsStateWithLifecycle()
    val firmwareHistory by viewModel.firmwareHistory.collectAsStateWithLifecycle()
    val isAnalyzingFirmware by viewModel.isAnalyzingFirmware.collectAsStateWithLifecycle()
    val firmwareComparison by viewModel.firmwareComparison.collectAsStateWithLifecycle()
    val signalSamples by viewModel.signalSamples.collectAsStateWithLifecycle()
    val signalEvents by viewModel.signalEvents.collectAsStateWithLifecycle()
    val signalLastSampleAt by viewModel.signalLastSampleAt.collectAsStateWithLifecycle()
    val monitorInterval by viewModel.monitorInterval.collectAsStateWithLifecycle()
    val trafficHistory by viewModel.trafficHistory.collectAsStateWithLifecycle()
    val clientUpdate by viewModel.clientUpdate.collectAsStateWithLifecycle()
    val clientEvents by viewModel.clientEvents.collectAsStateWithLifecycle()
    val backupEntries by viewModel.backupEntries.collectAsStateWithLifecycle()
    val nvramAnalysis by viewModel.nvramAnalysis.collectAsStateWithLifecycle()
    val backupComparison by viewModel.backupComparison.collectAsStateWithLifecycle()
    val isAnalyzingBackup by viewModel.isAnalyzingBackup.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.msg_copied)

    LaunchedEffect(actionFeedback) {
        val message = actionFeedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeActionFeedback()
    }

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

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets.statusBars,
                bottomBar = {
                    if (!useRail) {
                        Column(
                            modifier = Modifier.background(
                                Brush.verticalGradient(
                                    listOf(
                                        palette.navSurface.copy(alpha = 0.92f),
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
                                    val selected = currentRoute == item.route ||
                                        (item.route == ROUTE_WIFI && currentRoute == ROUTE_WIFI_REPEATER) ||
                                        (item.route == ROUTE_MORE && currentRoute in moreSectionRoutes)
                                    val label = stringResource(item.labelRes)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTopLevel(item.route) },
                                        icon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 46.dp, height = 32.dp)
                                                    .then(
                                                        if (selected) {
                                                            Modifier
                                                                .shadow(
                                                                    elevation = 10.dp,
                                                                    shape = RoundedCornerShape(14.dp),
                                                                    clip = false,
                                                                    ambientColor = BlueAccent,
                                                                    spotColor = BlueAccent
                                                                )
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .background(CyanAccent.copy(alpha = 0.14f))
                                                        } else Modifier
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = label,
                                                    tint = if (selected) CyanAccent else TextSecondary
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
                                            indicatorColor = Color.Transparent,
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
                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars),
                            containerColor = palette.navSurface.copy(alpha = 0.94f)
                        ) {
                            navDestinations.forEach { item ->
                                val selected = currentRoute == item.route ||
                                    (item.route == ROUTE_WIFI && currentRoute == ROUTE_WIFI_REPEATER) ||
                                    (item.route == ROUTE_MORE && currentRoute in moreSectionRoutes)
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
                                    controlState = controlState,
                                    onRefresh = viewModel::runDiagnostics,
                                    onOpenLogin = viewModel::openLoginDialog,
                                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                    onOpenNetworkMobile = { navigateToTopLevel(ROUTE_NETWORK) },
                                    onOpenWifi = { navigateToTopLevel(ROUTE_WIFI) },
                                    onOpenTraffic = { navigateToTopLevel(ROUTE_TRAFFIC) },
                                    onOpenDevice = { navController.navigate(ROUTE_DEVICE) },
                                    onOpenDiagnostics = { navController.navigate(ROUTE_DIAGNOSTICS) },
                                    onOpenLteMonitor = { navController.navigate(ROUTE_LTE_MONITOR) },
                                    onOpenClients = { navController.navigate(ROUTE_DEVICES) },
                                    onOpenSms = { navController.navigate(ROUTE_SMS) },
                                    onOpenResearch = { navController.navigate(ROUTE_RESEARCH) },
                                    onOpenTools = { navController.navigate(ROUTE_ROUTER_TOOLS) },
                                    onToggleMobileData = viewModel::toggleMobileData,
                                    onToggleWifi = viewModel::toggleWifi,
                                    onRebootRouter = viewModel::rebootRouter
                                )
                            }
                            composable(ROUTE_NETWORK) {
                                NetworkScreen(
                                    snapshot = snapshot,
                                    controlState = controlState,
                                    onToggleMobileData = viewModel::toggleMobileData,
                                    onSetNetworkMode = viewModel::setNetworkMode,
                                    onSetLteBandLock = viewModel::setLteBandLock,
                                    onSetConnectMode = viewModel::setConnectMode,
                                    onLoadApnProfiles = viewModel::loadApnProfiles,
                                    onSelectApnProfile = viewModel::setActiveApnProfile,
                                    onSearchPlmn = viewModel::searchPlmnList,
                                    onRegisterPlmn = viewModel::registerPlmnOperator,
                                    onLoadPinStatus = viewModel::loadPinStatus,
                                    onOperatePin = viewModel::operatePin,
                                    onLoadApnRetry = viewModel::loadApnRetry,
                                    onLoadHiddenNetwork = {
                                        viewModel.loadCellInfo()
                                        viewModel.loadConnectMode()
                                        viewModel.loadSimLockStatus()
                                    }
                                )
                            }
                            composable(ROUTE_WIFI) {
                                WifiScreen(
                                    snapshot = snapshot,
                                    controlState = controlState,
                                    onToggleWifi = viewModel::toggleWifi,
                                    onUpdateWifiSettings = viewModel::updatePrimaryWifiSettings,
                                    onSetWifiChannelMode = viewModel::setWifiChannelAndMode,
                                    onSetWpsEnabled = viewModel::setWpsEnabled,
                                    onToggleGuestWifi = viewModel::toggleGuestWifi,
                                    onSetGuestWifiDuration = viewModel::setGuestWifiDuration,
                                    onTriggerWpsPbc = viewModel::triggerWpsPbc,
                                    onLoadMacFilter = viewModel::loadMacFilter,
                                    onUpdateMacFilter = viewModel::updateMacFilter,
                                    onOpenRepeater = { navController.navigate(ROUTE_WIFI_REPEATER) },
                                    onLoadHiddenWifi = {
                                        viewModel.loadHandoverSetting()
                                        viewModel.loadWpsApPin()
                                    },
                                    onSetWpsApPin = viewModel::setWpsApPin,
                                    onSetHandover = { enabled -> viewModel.setHandoverSetting(enabled) }
                                )
                            }
                            composable(ROUTE_WIFI_REPEATER) {
                                WifiRepeaterScreen(
                                    snapshot = snapshot,
                                    controlState = controlState,
                                    onLoadStatus = viewModel::loadRepeaterStatus,
                                    onScanNetworks = viewModel::scanRepeaterNetworks,
                                    onConnectNetwork = viewModel::connectRepeaterNetwork,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_TRAFFIC) {
                                TrafficScreen(
                                    snapshot = snapshot,
                                    isControlBusy = controlState.isBusy,
                                    trafficSettings = controlState.trafficSettings,
                                    onUpdateTrafficSettings = viewModel::updateTrafficSettings,
                                    onClearTrafficStats = viewModel::clearTrafficStats,
                                    localHistory = trafficHistory,
                                    onResetLocalHistory = viewModel::resetLocalTrafficHistory
                                )
                            }
                            composable(ROUTE_MORE) {
                                MoreScreen(
                                    snapshot = snapshot,
                                    onOpenDevice = { navController.navigate(ROUTE_DEVICE) },
                                    onOpenDiagnostics = { navController.navigate(ROUTE_DIAGNOSTICS) },
                                    onOpenEventLog = { navController.navigate(ROUTE_EVENT_LOG) },
                                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                    onCopyReport = {
                                        copyToClipboard("Diagnostic Report", viewModel.buildSummaryText())
                                    },
                                    unreadSmsCount = controlState.smsMessages.count { it.unread },
                                    onOpenSms = { navController.navigate(ROUTE_SMS) },
                                    onOpenRouterTools = { navController.navigate(ROUTE_ROUTER_TOOLS) },
                                    onOpenResearch = { navController.navigate(ROUTE_RESEARCH) },
                                    onOpenFirmware = { navController.navigate(ROUTE_FIRMWARE) },
                                    onOpenWifi = { navigateToTopLevel(ROUTE_WIFI) },
                                    onOpenRepeater = { navController.navigate(ROUTE_WIFI_REPEATER) },
                                    onOpenNetwork = { navigateToTopLevel(ROUTE_NETWORK) },
                                    onOpenLteMonitor = { navController.navigate(ROUTE_LTE_MONITOR) },
                                    onOpenDevices = { navController.navigate(ROUTE_DEVICES) }
                                )
                            }
                            composable(ROUTE_DEVICE) {
                                DeviceScreen(
                                    snapshot = snapshot,
                                    onCopyField = { label, value -> copyToClipboard(label, value) },
                                    onCopyAllDeviceInfo = {
                                        copyToClipboard("Device Info", viewModel.buildDeviceInfoText())
                                    },
                                    controlState = controlState,
                                    onToggleClientBlock = viewModel::toggleClientInternetBlock,
                                    onRebootRouter = viewModel::rebootRouter,
                                    onShutdownRouter = viewModel::shutdownRouter,
                                    onSetTimeReboot = viewModel::setTimeReboot,
                                    onFactoryReset = viewModel::factoryResetRouter,
                                    onChangeAdminPassword = viewModel::changeAdminPassword,
                                    onLoadHiddenDevice = {
                                        viewModel.loadFactoryInfo()
                                        viewModel.loadLedStatus()
                                        viewModel.loadAdminLoginHistory()
                                        viewModel.loadSystemLog()
                                    },
                                    onBack = { navController.popBackStack() }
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
                                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                    onOpenResearch = { navController.navigate(ROUTE_RESEARCH) },
                                    onOpenTools = { navController.navigate(ROUTE_ROUTER_TOOLS) },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_RESEARCH) {
                                ResearchScreen(
                                    snapshot = snapshot,
                                    state = researchRunState,
                                    onStart = viewModel::startResearch,
                                    onStop = viewModel::stopResearch,
                                    onResume = viewModel::resumeResearch,
                                    onSaveReport = viewModel::saveResearchReport,
                                    onExportPackage = viewModel::exportResearchPackage,
                                    onCopyJson = {
                                        copyToClipboard("Huawei WebUI research JSON", viewModel.researchReportJson())
                                    },
                                    onCopyText = {
                                        copyToClipboard("Huawei WebUI research TXT", viewModel.researchReportText())
                                    },
                                    onCopyPath = { path ->
                                        copyToClipboard("Huawei API path", path)
                                    },
                                    onOpenLogin = viewModel::openLoginDialog,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_FIRMWARE) {
                                FirmwareManagerScreen(
                                    snapshot = snapshot,
                                    analysis = firmwareAnalysis,
                                    isAnalyzing = isAnalyzingFirmware,
                                    history = firmwareHistory,
                                    comparison = firmwareComparison,
                                    onAnalyzeDocument = viewModel::analyzeFirmwareDocument,
                                    onCompareDocument = viewModel::compareFirmwareDocument,
                                    onClearComparison = viewModel::clearFirmwareComparison,
                                    onCancelAnalysis = viewModel::cancelFirmwareAnalysis,
                                    onClearHistory = viewModel::clearFirmwareHistory,
                                    onOpenBackup = { navController.navigate(ROUTE_BACKUP) },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_BACKUP) {
                                BackupScreen(
                                    snapshot = snapshot,
                                    entries = backupEntries,
                                    analysis = nvramAnalysis,
                                    comparison = backupComparison,
                                    isAnalyzing = isAnalyzingBackup,
                                    onImport = viewModel::importBackup,
                                    onAnalyzeStored = viewModel::analyzeStoredBackup,
                                    onCompareStored = viewModel::compareStoredBackup,
                                    onDeleteStored = viewModel::deleteBackupEntry,
                                    onClearComparison = viewModel::clearBackupComparison,
                                    onExportReport = viewModel::backupReportText,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_LTE_MONITOR) {
                                LteMonitorScreen(
                                    snapshot = snapshot,
                                    samples = signalSamples,
                                    events = signalEvents,
                                    interval = monitorInterval,
                                    refreshIntervalLabel = refreshInterval.labelRu,
                                    lastSampleAtMillis = signalLastSampleAt,
                                    onIntervalSelected = viewModel::setMonitorInterval,
                                    onClearHistory = viewModel::clearSignalHistory,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_DEVICES) {
                                ConnectedDevicesScreen(
                                    snapshot = snapshot,
                                    update = clientUpdate,
                                    events = clientEvents,
                                    onRefresh = viewModel::runDiagnostics,
                                    onClearEvents = viewModel::clearClientMonitor,
                                    onBack = { navController.popBackStack() },
                                    onCopyMac = { mac -> copyToClipboard("MAC-адрес", mac) },
                                    onOpenWifi = { navigateToTopLevel(ROUTE_WIFI) }
                                )
                            }
                            composable(ROUTE_ROUTER_TOOLS) {
                                RouterToolsScreen(
                                    snapshot = snapshot,
                                    controlState = controlState,
                                    onRunPing = viewModel::runPing,
                                    onRunTraceroute = viewModel::runTraceroute,
                                    onRunOneKeyDiag = viewModel::runOneKeyDiag,
                                    onSetDhcpEnabled = viewModel::setDhcpEnabled,
                                    onSetFirewallEnabled = viewModel::setFirewallEnabled,
                                    onSetDmzSettings = viewModel::setDmzSettings,
                                    onSetUpnpEnabled = viewModel::setUpnpEnabled,
                                    onSetNatType = viewModel::setNatType,
                                    onSetSipAlg = viewModel::setSipAlg,
                                    onSetHttpsRemote = viewModel::setHttpsRemote,
                                    onCheckUpdates = viewModel::checkForUpdates,
                                    onLoadAdvancedNetwork = viewModel::loadAdvancedNetwork,
                                    onLoadSystemLog = viewModel::loadSystemLog,
                                    onLoadHiddenTools = {
                                        viewModel.loadNatType()
                                        viewModel.loadSipAlg()
                                        viewModel.loadHttpsRemote()
                                        viewModel.loadDeveloperMode()
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_SMS) {
                                SmsScreen(
                                    snapshot = snapshot,
                                    controlState = controlState,
                                    onLoadSms = viewModel::loadSmsList,
                                    onMarkRead = viewModel::markSmsRead,
                                    onSendSms = viewModel::sendSms,
                                    onDeleteSms = viewModel::deleteSms,
                                    onBack = { navController.popBackStack() }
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
                                    onRunDiagnostics = viewModel::runDiagnostics,
                                    onOpenApiDiagnostics = {
                                        navController.popBackStack()
                                        navController.navigate(ROUTE_DIAGNOSTICS)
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
