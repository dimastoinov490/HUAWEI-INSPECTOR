package com.huawei.routerinspector

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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
        composeTestRule.onNodeWithTag("nav_traffic").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_device").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_diagnostics").assertIsDisplayed()

        // Switch to Network
        composeTestRule.onNodeWithTag("nav_network").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("network_tab_mobile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("network_tab_wifi").assertIsDisplayed()

        // Switch to Wi-Fi sub-tab
        composeTestRule.onNodeWithTag("network_tab_wifi").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Параметры Wi-Fi").assertIsDisplayed()

        // Switch to Traffic
        composeTestRule.onNodeWithTag("nav_traffic").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Трафик и счётчики").assertIsDisplayed()

        // Switch to Device
        composeTestRule.onNodeWithTag("nav_device").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Основная информация").assertIsDisplayed()
        composeTestRule.onNodeWithTag("header_copy_all_device_button").assertIsDisplayed()

        // Switch to Diagnostics
        composeTestRule.onNodeWithTag("nav_diagnostics").performClick()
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
}
