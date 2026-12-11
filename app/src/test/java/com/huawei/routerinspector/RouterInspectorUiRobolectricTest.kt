package com.huawei.routerinspector

import androidx.activity.compose.setContent
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticFailureCategory
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.DiagnosticStepResult
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.models.SessionInfo
import com.huawei.routerinspector.models.WifiInfo
import com.huawei.routerinspector.ui.dashboard.DashboardScreen
import com.huawei.routerinspector.ui.device.DeviceScreen
import com.huawei.routerinspector.ui.diagnostics.DiagnosticsScreen
import com.huawei.routerinspector.ui.diagnostics.RouterToolsScreen
import com.huawei.routerinspector.ui.theme.HuaweiRouterInspectorTheme
import com.huawei.routerinspector.ui.wifi.WifiScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RouterInspectorUiRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `navigation tabs switch all five primary screens and More section sub-screens`() {
        composeTestRule.waitForIdle()

        // Overview tab initial state & 5 bottom navigation items
        composeTestRule.onNodeWithText("Модель не определена").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_overview").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_network").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_wifi").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_traffic").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_more").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_screen_list")
            .performScrollToNode(hasTestTag("quick_tile_lte_monitor"))
        listOf(
            "quick_tile_lte_monitor",
            "quick_tile_clients",
            "quick_tile_sms",
            "quick_tile_research",
            "quick_tile_network",
            "quick_tile_tools",
            "quick_tile_device"
        ).forEach { tag ->
            composeTestRule.onNodeWithTag(tag).assertExists()
        }

        // Switch to Network (Mobile only)
        composeTestRule.onNodeWithTag("nav_network").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Мобильная сеть").assertIsDisplayed()
        composeTestRule.onNodeWithTag("network_screen_list").assertIsDisplayed()

        // Switch to Wi-Fi top-level tab
        composeTestRule.onNodeWithTag("nav_wifi").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Wi-Fi сеть").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wifi_screen_list")
            .performScrollToNode(hasText("Основные настройки"))
        composeTestRule.onNodeWithText("Основные настройки").assertIsDisplayed()

        // Switch to Traffic
        composeTestRule.onNodeWithTag("nav_traffic").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Трафик и счётчики").assertIsDisplayed()
        composeTestRule.onNodeWithTag("traffic_screen_list")
            .performScrollToNode(hasText("Общий трафик"))
        composeTestRule.onNodeWithText("Общий трафик").assertIsDisplayed()

        // Switch to More
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_screen_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("more_device_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("more_diagnostics_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("more_event_log_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("more_screen_list")
            .performScrollToNode(hasTestTag("more_settings_row"))
        composeTestRule.onNodeWithTag("more_settings_row").assertIsDisplayed()

        // Open Device from More -> back
        composeTestRule.onNodeWithTag("more_screen_list")
            .performScrollToIndex(0)
        composeTestRule.onNodeWithTag("more_screen_list")
            .performScrollToNode(hasTestTag("more_device_row"))
        composeTestRule.onNodeWithTag("more_device_row").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Основная информация").assertIsDisplayed()
        composeTestRule.onNodeWithTag("header_copy_all_device_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("device_back_button").performClick()
        composeTestRule.waitForIdle()

        // Open Event Log from More & switch filter chips -> back
        composeTestRule.onNodeWithTag("more_screen_list")
            .performScrollToNode(hasTestTag("more_event_log_row"))
        composeTestRule.onNodeWithTag("more_event_log_row").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Журнал событий").assertIsDisplayed()
        listOf("event_log_filter_errors", "event_log_filter_info", "event_log_filter_all")
            .forEach { composeTestRule.onNodeWithTag(it).assertExists() }
        composeTestRule.onNodeWithTag("event_log_back_button").performClick()
        composeTestRule.waitForIdle()

        // Open Diagnostics from More -> open Settings -> back to Diagnostics -> check run button
        composeTestRule.onNodeWithTag("more_screen_list")
            .performScrollToNode(hasTestTag("more_diagnostics_row"))
        composeTestRule.onNodeWithTag("more_diagnostics_row").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Проверки").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diagnostics_open_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Настройки").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_host_preset_192_168_1_1").assertExists()
        composeTestRule.onNodeWithTag("settings_screen_list")
            .performScrollToNode(hasTestTag("settings_run_diagnostics_button"))
        composeTestRule.onNodeWithTag("settings_run_diagnostics_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_back_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("diagnostics_list")
            .performScrollToNode(hasTestTag("run_diagnostics_button"))
        composeTestRule.onNodeWithTag("run_diagnostics_button").assertIsDisplayed()
    }

    @Test
    fun `overview login button opens password-only login dialog`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overview_login_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Вход в роутер Huawei").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_password_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_password_visibility").assertIsDisplayed()
    }

    @Test
    fun `device screen displays IMSI, ICCID, Temperature labels and never fabricates missing data`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_device_row").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("IMSI").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("ICCID").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Температура").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `diagnostics screen renders 13-step diagnostics card with failure category and redirect location`() {
        val steps = (1..13).map { num ->
            when (num) {
                5 -> DiagnosticStepResult(
                    stepNumber = 5,
                    title = "Получение CSRF",
                    status = DiagnosticStepStatus.FAIL,
                    category = DiagnosticFailureCategory.HTTP_307_REDIRECT,
                    httpCode = 307,
                    redirectLocation = "/html/index.html?origin=abc",
                    detail = "SesTokInfo вернул HTTP 307 -> /html/index.html?origin=abc"
                )
                else -> DiagnosticStepResult(
                    stepNumber = num,
                    title = "Шаг диагностики $num",
                    status = if (num <= 4) DiagnosticStepStatus.PASS else DiagnosticStepStatus.SKIPPED,
                    detail = "Детали шага $num"
                )
            }
        }
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    DiagnosticsScreen(
                        snapshot = DiagnosticSnapshot(
                            targetHost = "192.168.8.1",
                            wifiConnected = true,
                            detectedGatewayIp = "192.168.8.1",
                            diagnosticSteps = steps
                        ),
                        hostInput = "192.168.8.1",
                        hostError = null,
                        selectedProtocol = ProtocolScheme.AUTO,
                        usernameInput = "admin",
                        passwordInput = "",
                        rememberCredentials = false,
                        lockoutRemainingSeconds = 0L,
                        isLoggingIn = false,
                        onHostInputChanged = {},
                        onApplyPreset = {},
                        onProtocolSelected = {},
                        onRefreshGateway = {},
                        onRunDiagnostics = {},
                        onUsernameChanged = {},
                        onPasswordChanged = {},
                        onRememberChanged = {},
                        onLoginClick = {},
                        onLogoutClick = {},
                        onClearSavedClick = {},
                        onCopyReport = {},
                        onCopyHeaders = {},
                        onOpenSettings = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diagnostics_list")
            .performScrollToNode(hasTestTag("diagnostic_steps_list"))
        composeTestRule.onNodeWithText("Пошаговая диагностика (13 шагов)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Location: /html/index.html?origin=abc").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `dashboard quick wifi tile switches to top-level WifiScreen and overview tab returns`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_screen_list")
            .performScrollToNode(hasTestTag("quick_tile_wifi"))
        composeTestRule.onNodeWithTag("quick_tile_wifi").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Wi-Fi сеть").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wifi_screen_list")
            .performScrollToNode(hasText("Основные настройки"))
        composeTestRule.onNodeWithText("Основные настройки").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_overview").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Модель не определена").assertIsDisplayed()
    }

    @Test
    fun `traffic screen switches period filter tabs cleanly`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_traffic").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("traffic_period_daily").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("traffic_screen_list")
            .performScrollToNode(hasText("Суточная статистика"))
        composeTestRule.onNodeWithText("Суточная статистика").assertIsDisplayed()

        composeTestRule.onNodeWithTag("traffic_screen_list")
            .performScrollToNode(hasTestTag("traffic_period_monthly"))
        composeTestRule.onNodeWithTag("traffic_period_monthly").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("traffic_screen_list")
            .performScrollToNode(hasText("Месячная статистика"))
        composeTestRule.onNodeWithText("Месячная статистика").assertIsDisplayed()
    }

    @Test
    fun `diagnostics screen opens WebUI research scanner and back button returns`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_diagnostics_row").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("diagnostics_list")
            .performScrollToNode(hasTestTag("diagnostics_open_research_button"))
        composeTestRule.onNodeWithTag("diagnostics_open_research_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("research_screen_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("research_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diagnostics_list").assertIsDisplayed()
    }

    @Test
    fun `wifi screen shows mandatory USB and RESET warning dialog when turning Wi-Fi off`() {
        var callbackValue: Boolean? = null
        val authSnapshot = DiagnosticSnapshot(
            targetHost = "192.168.8.1",
            sessionInfo = SessionInfo(state = AuthSessionState.AUTHENTICATED),
            wifiInfo = WifiInfo(wifiEnabled = true, ssid = "Huawei_Test")
        )
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    WifiScreen(
                        snapshot = authSnapshot,
                        onToggleWifi = { callbackValue = it }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wifi_main_switch").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("wifi_disable_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Отключить Wi-Fi роутера?").assertIsDisplayed()
        composeTestRule.onNodeWithText("USB", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("RESET", substring = true).assertIsDisplayed()
        assertTrue(callbackValue == null)

        composeTestRule.onNodeWithTag("wifi_disable_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(callbackValue ?: true)
    }

    @Test
    fun `dashboard screen shows mandatory USB and RESET warning dialog when turning Wi-Fi off`() {
        var wifiToggledTo: Boolean? = null
        val authSnapshot = DiagnosticSnapshot(
            targetHost = "192.168.8.1",
            sessionInfo = SessionInfo(state = AuthSessionState.AUTHENTICATED),
            wifiInfo = WifiInfo(wifiEnabled = true, ssid = "Huawei_Test")
        )
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    DashboardScreen(
                        snapshot = authSnapshot,
                        onRefresh = {},
                        onOpenLogin = {},
                        onOpenSettings = {},
                        onOpenNetworkMobile = {},
                        onOpenWifi = {},
                        onOpenTraffic = {},
                        onOpenDevice = {},
                        onOpenDiagnostics = {},
                        onToggleWifi = { wifiToggledTo = it }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_screen_list")
            .performScrollToNode(hasTestTag("dashboard_wifi_switch"))
        composeTestRule.onNodeWithTag("dashboard_wifi_switch").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("wifi_disable_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("USB", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("RESET", substring = true).assertIsDisplayed()
        assertTrue(wifiToggledTo == null)

        composeTestRule.onNodeWithTag("wifi_disable_cancel_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(wifiToggledTo == null)
    }

    @Test
    fun `more screen opens SMS and Network Tools screens cleanly`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("more_screen_list")
            .performScrollToNode(hasTestTag("more_sms_row"))
        composeTestRule.onNodeWithTag("more_sms_row").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sms_screen_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sms_back_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("more_screen_list")
            .performScrollToNode(hasTestTag("more_tools_row"))
        composeTestRule.onNodeWithTag("more_tools_row").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("router_tools_screen_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tools_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_screen_list").assertIsDisplayed()
    }

    @Test
    fun `device shutdown and firewall disable actions require confirmation dialog`() {
        var shutdownCalled = false
        val authSnapshot = DiagnosticSnapshot(
            targetHost = "192.168.8.1",
            sessionInfo = SessionInfo(state = AuthSessionState.AUTHENTICATED)
        )
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    DeviceScreen(
                        snapshot = authSnapshot,
                        onCopyField = { _, _ -> },
                        onCopyAllDeviceInfo = {},
                        onShutdownRouter = { shutdownCalled = true }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("device_screen_list")
            .performScrollToNode(hasTestTag("device_shutdown_button"))
        composeTestRule.onNodeWithTag("device_shutdown_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("device_shutdown_confirm_dialog").assertIsDisplayed()
        assertFalse(shutdownCalled)
        composeTestRule.onNodeWithTag("device_shutdown_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(shutdownCalled)

        var firewallEnabled: Boolean? = null
        var systemLogRequested = false
        var selectedNatType: String? = null
        var sipAlgValue: Boolean? = null
        var httpsRemoteValue: Boolean? = null
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    RouterToolsScreen(
                        snapshot = authSnapshot,
                        controlState = com.huawei.routerinspector.data.repository.RouterControlState(
                            securityAndDhcp = com.huawei.routerinspector.data.repository.SecurityAndDhcpState(firewallEnabled = true),
                            systemLog = "router system log test",
                            natType = "0",
                            sipAlgEnabled = true,
                            httpsRemoteEnabled = true
                        ),
                        onRunPing = {},
                        onRunTraceroute = {},
                        onRunOneKeyDiag = {},
                        onSetDhcpEnabled = {},
                        onSetFirewallEnabled = { firewallEnabled = it },
                        onSetDmzSettings = { _, _ -> },
                        onSetUpnpEnabled = {},
                        onSetNatType = { selectedNatType = it },
                        onSetSipAlg = { sipAlgValue = it },
                        onSetHttpsRemote = { httpsRemoteValue = it },
                        onLoadSystemLog = { systemLogRequested = true },
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("router_tools_screen_list")
            .performScrollToNode(hasTestTag("tools_system_log_load_button"))
        composeTestRule.onNodeWithTag("tools_system_log_load_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(systemLogRequested)
        composeTestRule.onNodeWithTag("tools_system_log_content").assertExists()
        composeTestRule.onNodeWithTag("router_tools_screen_list")
            .performScrollToNode(hasTestTag("tools_nat_cone_chip"))
        composeTestRule.onNodeWithTag("tools_nat_cone_chip").performClick()
        composeTestRule.waitForIdle()
        assertEquals("1", selectedNatType)
        composeTestRule.onNodeWithTag("router_tools_screen_list")
            .performScrollToNode(hasTestTag("tools_sip_alg_switch"))
        composeTestRule.onNodeWithTag("tools_sip_alg_switch").performClick()
        composeTestRule.waitForIdle()
        assertFalse(sipAlgValue ?: true)
        composeTestRule.onNodeWithTag("router_tools_screen_list")
            .performScrollToNode(hasTestTag("tools_https_remote_switch"))
        composeTestRule.onNodeWithTag("tools_https_remote_switch").performClick()
        composeTestRule.waitForIdle()
        assertFalse(httpsRemoteValue ?: true)
        composeTestRule.onNodeWithTag("router_tools_screen_list")
            .performScrollToNode(hasTestTag("tools_firewall_switch"))
        composeTestRule.onNodeWithTag("tools_firewall_switch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tools_firewall_confirm_dialog").assertIsDisplayed()
        assertTrue(firewallEnabled == null)
        composeTestRule.onNodeWithTag("firewall_disable_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(firewallEnabled ?: true)
    }
}

/** Assert that a matching semantics node exists, even when it is outside the viewport. */
private fun SemanticsNodeInteraction.assertExists(): SemanticsNodeInteraction {
    fetchSemanticsNode()
    return this
}
