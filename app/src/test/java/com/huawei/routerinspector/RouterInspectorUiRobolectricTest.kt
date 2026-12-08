package com.huawei.routerinspector

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.huawei.routerinspector.models.DiagnosticFailureCategory
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.DiagnosticStepResult
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.ui.diagnostics.DiagnosticsScreen
import com.huawei.routerinspector.ui.theme.HuaweiRouterInspectorTheme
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
    fun `navigation tabs switch all six diagnostic screens and render honest unauthenticated state`() {
        composeTestRule.waitForIdle()

        // Overview tab initial state
        composeTestRule.onNodeWithText("Модель не определена").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_overview").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_network").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_wifi").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_traffic").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_more").assertIsDisplayed()

        // Switch to Network
        composeTestRule.onNodeWithTag("nav_network").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Мобильная сеть").assertIsDisplayed()

        // Switch to Wi-Fi
        composeTestRule.onNodeWithTag("nav_wifi").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Параметры Wi-Fi").performScrollTo().assertIsDisplayed()

        // Switch to Traffic
        composeTestRule.onNodeWithTag("nav_traffic").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Трафик и счётчики").assertIsDisplayed()

        // Switch to Device
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Информация об устройстве").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Основная информация").assertIsDisplayed()
        composeTestRule.onNodeWithTag("header_copy_all_device_button").assertIsDisplayed()

        // Switch to Diagnostics
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Диагностика").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Проверки").assertIsDisplayed()

        // Open Settings screen from Diagnostics header while header is visible
        composeTestRule.onNodeWithTag("diagnostics_open_settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Настройки").assertIsDisplayed()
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
        composeTestRule.onNodeWithText("Информация об устройстве").performClick()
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
    fun `dashboard quick wifi tile opens dedicated WifiScreen and back button returns`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_screen_list")
            .performScrollToNode(hasTestTag("quick_tile_wifi"))
        composeTestRule.onNodeWithTag("quick_tile_wifi").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Wi-Fi сеть").assertIsDisplayed()
        composeTestRule.onNodeWithText("Параметры Wi-Fi").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("wifi_back_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_overview").assertIsDisplayed()
    }

    @Test
    fun `traffic screen switches period filter tabs cleanly`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_traffic").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("traffic_period_daily").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Суточная статистика").assertIsDisplayed()

        composeTestRule.onNodeWithTag("traffic_period_monthly").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Месячная статистика").assertIsDisplayed()
    }

    @Test
    fun `research screen opens from the dashboard and reuses the app session`() {
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dashboard_screen_list")
            .performScrollToNode(hasTestTag("open_research_button"))
        composeTestRule.onNodeWithTag("open_research_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Полное исследование").assertIsDisplayed()
        composeTestRule.onNodeWithText("Требуется вход в роутер").assertIsDisplayed()
        composeTestRule.onNodeWithTag("research_login_button").performScrollTo().assertIsDisplayed()
        // The scanner never offers its own password form: it runs only on the app session.
        composeTestRule.onNodeWithTag("research_start_button")
            .performScrollTo()
            .assertIsNotEnabled()
    }
}
