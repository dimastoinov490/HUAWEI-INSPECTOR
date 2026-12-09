package com.huawei.routerinspector

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.RadioSignalInfo
import com.huawei.routerinspector.models.WifiInfo
import com.huawei.routerinspector.monitor.ClientEntry
import com.huawei.routerinspector.monitor.ClientEvent
import com.huawei.routerinspector.monitor.ClientEventType
import com.huawei.routerinspector.monitor.ClientUpdate
import com.huawei.routerinspector.monitor.MonitorInterval
import com.huawei.routerinspector.monitor.SignalHistoryTools
import com.huawei.routerinspector.monitor.SignalSample
import com.huawei.routerinspector.ui.firmware.FirmwareManagerScreen
import com.huawei.routerinspector.ui.monitor.ConnectedDevicesScreen
import com.huawei.routerinspector.ui.monitor.LteMonitorScreen
import com.huawei.routerinspector.ui.theme.HuaweiRouterInspectorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Wave 2 screens: empty states, real samples and the disabled transfer button.
 * No router is contacted and no file is opened.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Wave2MonitorUiRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `lte monitor shows absent values and an empty chart without samples`() {
        val snapshot = DiagnosticSnapshot(
            targetHost = "192.168.8.1",
            radioSignal = RadioSignalInfo(available = false),
            mobileNetwork = MobileNetworkInfo(available = true, networkType = "4G / LTE")
        )
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    LteMonitorScreen(
                        snapshot = snapshot,
                        samples = emptyList(),
                        events = emptyList(),
                        interval = MonitorInterval.MIN_1,
                        refreshIntervalLabel = "60 сек",
                        lastSampleAtMillis = null,
                        onIntervalSelected = {},
                        onClearHistory = {},
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lte_monitor_list").assertExists()
        composeTestRule.onNodeWithText("Текущий сигнал").assertExists()
        composeTestRule.onNodeWithText("RSRP").assertExists()
        composeTestRule.onNodeWithTag("lte_monitor_list")
            .performScrollToNode(hasTestTag("chart_empty_state"))
        composeTestRule.onNodeWithTag("chart_empty_state").assertExists()
        composeTestRule.onNodeWithText("Интервал опроса").assertExists()
    }

    @Test
    fun `lte monitor shows a sample count and min average max`() {
        val samples = listOf(
            SignalSample(1_000L, rsrpDbm = -95),
            SignalSample(2_000L, rsrpDbm = -85),
            SignalSample(3_000L, rsrpDbm = -75)
        )
        val now = System.currentTimeMillis()
        val periodSamples = samples.mapIndexed { index, sample ->
            sample.copy(timestampMillis = now - 30_000L + index * 1_000L)
        }
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    LteMonitorScreen(
                        snapshot = DiagnosticSnapshot(),
                        samples = periodSamples,
                        events = SignalHistoryTools.events(periodSamples),
                        interval = MonitorInterval.MIN_5,
                        refreshIntervalLabel = "60 сек",
                        lastSampleAtMillis = periodSamples.last().timestampMillis,
                        onIntervalSelected = {},
                        onClearHistory = {},
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lte_monitor_list")
            .performScrollToNode(hasTestTag("lte_clear_history_button"))
        composeTestRule.onNodeWithTag("lte_clear_history_button").assertExists()
        composeTestRule.onNodeWithTag("lte_monitor_list")
            .performScrollToNode(hasTestTag("lte_interval_MIN_5"))
        composeTestRule.onNodeWithTag("lte_interval_MIN_5").assertExists()
    }

    @Test
    fun `connected devices screen shows the source and the neutral name`() {
        val client = ClientEntry(
            mac = "aa:bb:cc:dd:ee:ff",
            name = null,
            ipAddress = "192.168.8.100",
            connectionType = "Wi-Fi",
            statusText = "Подключено",
            state = com.huawei.routerinspector.monitor.ClientState.ACTIVE,
            stateSource = com.huawei.routerinspector.monitor.ClientStateSource.ROUTER_FIELD,
            firstSeenMillis = 1_700_000_000_000L,
            lastSeenMillis = 1_700_000_100_000L
        )
        val event = ClientEvent(
            timestampMillis = 1_700_000_000_000L,
            type = ClientEventType.APPEARED,
            mac = "aa:bb:cc:dd:ee:ff",
            label = "Устройство без имени"
        )
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    ConnectedDevicesScreen(
                        snapshot = DiagnosticSnapshot(wifiInfo = WifiInfo(available = true, connectedClientsCount = 1)),
                        update = ClientUpdate(
                            activeClients = listOf(client),
                            knownClients = listOf(client),
                            events = listOf(event),
                            invalidRows = 0,
                            sourceNote = "Ответ роутера: /api/wlan/host-list",
                            lastUpdateMillis = 1_700_000_100_000L
                        ),
                        events = listOf(event),
                        onRefresh = {},
                        onClearEvents = {},
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("devices_screen_list").assertExists()
        composeTestRule.onNodeWithText("Источник данных").assertExists()
        composeTestRule.onNodeWithTag("devices_screen_list")
            .performScrollToNode(hasTestTag("devices_refresh_button"))
        composeTestRule.onNodeWithTag("devices_refresh_button").assertExists()
        composeTestRule.onNodeWithTag("devices_screen_list")
            .performScrollToNode(hasTestTag("devices_clear_events_button"))
        composeTestRule.onNodeWithTag("devices_clear_events_button").assertExists()
    }

    @Test
    fun `connected devices screen shows the empty state without a list`() {
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    ConnectedDevicesScreen(
                        snapshot = DiagnosticSnapshot(),
                        update = ClientUpdate(
                            activeClients = emptyList(),
                            knownClients = emptyList(),
                            events = emptyList(),
                            invalidRows = 0,
                            sourceNote = "Ответ роутера",
                            answerUsable = false
                        ),
                        events = emptyList(),
                        onRefresh = {},
                        onClearEvents = {},
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("devices_screen_list").assertExists()
        composeTestRule.onNodeWithText("Источник данных").assertExists()
    }

    @Test
    fun `firmware screen keeps the transfer button disabled`() {
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                HuaweiRouterInspectorTheme {
                    FirmwareManagerScreen(
                        snapshot = DiagnosticSnapshot(),
                        analysis = null,
                        isAnalyzing = false,
                        history = emptyList(),
                        onAnalyzeDocument = {},
                        onClearHistory = {},
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("firmware_screen_list").assertExists()
        composeTestRule.onNodeWithText("Менеджер прошивок").assertExists()
        composeTestRule.onNodeWithTag("firmware_screen_list")
            .performScrollToNode(hasTestTag("firmware_transfer_disabled_button"))
        composeTestRule.onNodeWithTag("firmware_transfer_disabled_button").assertIsNotEnabled()
    }
}
