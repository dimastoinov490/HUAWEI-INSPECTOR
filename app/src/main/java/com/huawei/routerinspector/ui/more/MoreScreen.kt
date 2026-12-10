package com.huawei.routerinspector.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.SettingsRow
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@Composable
fun MoreScreen(
    snapshot: DiagnosticSnapshot,
    onOpenDevice: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenEventLog: () -> Unit,
    onOpenSettings: () -> Unit,
    onCopyReport: () -> Unit,
    unreadSmsCount: Int = 0,
    onOpenSms: (() -> Unit)? = null,
    onOpenRouterTools: (() -> Unit)? = null,
    onOpenResearch: (() -> Unit)? = null,
    onOpenFirmware: (() -> Unit)? = null,
    onOpenWifi: () -> Unit = {},
    onOpenRepeater: () -> Unit = {},
    onOpenNetwork: () -> Unit = {},
    onOpenLteMonitor: (() -> Unit)? = null,
    onOpenDevices: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val passedSteps = snapshot.diagnosticSteps.count { it.status == DiagnosticStepStatus.PASS }
    val diagSummary = if (snapshot.diagnosticSteps.isNotEmpty()) {
        "$passedSteps/${snapshot.diagnosticSteps.size}"
    } else null

    var searchQuery by remember { mutableStateOf("") }

    val quickLinks = listOf(
        QuickLink("Wi-Fi: SSID, пароль, защита", "ssid имя сети пароль wpa wep шифрование aes tkip скрыть", "Основные настройки", Icons.Filled.Wifi, onOpenWifi),
        QuickLink("Канал и режим Wi-Fi", "канал режим 802.11 частота", "Радиопараметры", Icons.Filled.Wifi, onOpenWifi),
        QuickLink("WPS и WPS PIN", "wps pin pbc подключение", "Дополнительно", Icons.Filled.Wifi, onOpenWifi),
        QuickLink("Гостевая сеть и MAC-фильтр", "гостевая guest mac фильтр", "Wi-Fi", Icons.Filled.Wifi, onOpenWifi),
        QuickLink("Wi-Fi репитер", "репитер repeater расширитель сканирование профили", "Подключение", Icons.Filled.Radar, onOpenRepeater),
        QuickLink("SIM, сеть и оператор", "sim сим оператор plmn lte режим сети band", "Мобильная сеть", Icons.Filled.SimCard, onOpenNetwork),
        QuickLink("LTE-монитор и история сигнала", "lte сигнал rsrp rsrq sinr история график монитор", "Открыть", Icons.Filled.MonitorHeart, onOpenLteMonitor ?: {}),
        QuickLink("Подключённые устройства", "клиенты устройства wifi host mac dhcp список", "Открыть", Icons.Filled.Wifi, onOpenDevices ?: {}),
        QuickLink("LED-индикатор и автоперезагрузка", "led индикатор светодиод перезагрузка reboot", "Настройки устройства", Icons.Filled.DeveloperBoard, onOpenDevice),
        QuickLink("SMS-сообщения", "sms сообщения смс", "Открыть", Icons.Filled.Email, onOpenSms ?: {}),
        QuickLink("NAT, SIP ALG, HTTPS Remote", "nat sip alg https удалённый порты dhcp dmz upnp", "Инструменты", Icons.Filled.Build, onOpenRouterTools ?: {}),
        QuickLink("WebUI-сканер прошивки", "webui сканер исследование api маршруты", "Запустить", Icons.Filled.Radar, onOpenResearch ?: {}),
        QuickLink("Менеджер прошивок", "прошивка firmware bin обновление upgrade файл", "Анализ файла", Icons.Filled.Memory, onOpenFirmware ?: {}),
        QuickLink("Журнал событий", "журнал события лог история входов", "Открыть", Icons.Filled.History, onOpenEventLog),
        QuickLink("Настройки приложения", "настройки тема интервал", "Открыть", Icons.Filled.Settings, onOpenSettings)
    )
    val normalizedQuery = searchQuery.trim()
    val searchResults = if (normalizedQuery.isEmpty()) emptyList() else quickLinks.filter { link ->
        link.title.contains(normalizedQuery, ignoreCase = true) ||
            link.keywords.contains(normalizedQuery, ignoreCase = true)
    }

    val eventCount = snapshot.diagnosticErrors.size +
        snapshot.sessionInfo.authTraceLogs.size +
        snapshot.discoveredApis.count {
            it.status == ApiAvailabilityStatus.AVAILABLE ||
                it.status == ApiAvailabilityStatus.ERROR ||
                it.status == ApiAvailabilityStatus.REDIRECT_307
        }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("more_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Ещё",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Инструменты, отчёты и настройки",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                NextGenIconBadge(
                    icon = Icons.Filled.MoreHoriz,
                    accentColor = CyanAccent,
                    size = 42.dp,
                    iconSize = 22.dp
                )
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Поиск: Wi-Fi, WPS, LED, SIM, NAT…") },
                leadingIcon = { androidx.compose.material3.Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("more_search_input")
            )
        }

        if (searchQuery.isNotBlank()) {
            item {
                InspectorCard(contentPadding = 0.dp) {
                    if (searchResults.isEmpty()) {
                        Text(
                            text = "Ничего не найдено. Попробуйте «Wi-Fi», «WPS», «SIM» или «NAT».",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        searchResults.forEachIndexed { idx, link ->
                            if (idx > 0) HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                            SettingsRow(
                                icon = link.icon,
                                title = link.title,
                                value = link.value,
                                iconTint = CyanAccent,
                                valueColor = CyanAccent,
                                onClick = {
                                    searchQuery = ""
                                    link.onOpen()
                                },
                                testTag = "more_search_result_$idx"
                            )
                        }
                    }
                }
            }
        }

        if (searchQuery.isBlank()) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Роутер",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                InspectorCard(contentPadding = 0.dp) {
                    SettingsRow(
                        icon = Icons.Filled.DeveloperBoard,
                        title = "Информация об устройстве",
                        value = snapshot.deviceInfo.model.value,
                        iconTint = CyanAccent,
                        onClick = onOpenDevice,
                        testTag = "more_device_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.MonitorHeart,
                        title = "Диагностика",
                        value = diagSummary,
                        iconTint = StatusSuccess,
                        valueColor = if (diagSummary != null) CyanAccent else TextSecondary,
                        onClick = onOpenDiagnostics,
                        testTag = "more_diagnostics_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.History,
                        title = "Журнал событий",
                        value = if (eventCount > 0) eventCount.toString() else null,
                        iconTint = if (snapshot.diagnosticErrors.isNotEmpty()) StatusError else PurpleAccent,
                        valueColor = if (snapshot.diagnosticErrors.isNotEmpty()) StatusError else TextSecondary,
                        onClick = onOpenEventLog,
                        testTag = "more_event_log_row"
                    )
                    if (onOpenSms != null) {
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        SettingsRow(
                            icon = Icons.Filled.Email,
                            title = "SMS-сообщения",
                            value = if (unreadSmsCount > 0) "$unreadSmsCount нов." else "Открыть",
                            iconTint = CyanAccent,
                            valueColor = if (unreadSmsCount > 0) StatusSuccess else CyanAccent,
                            onClick = onOpenSms,
                            testTag = "more_sms_row"
                        )
                    }
                    if (onOpenRouterTools != null) {
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        SettingsRow(
                            icon = Icons.Filled.Build,
                            title = "Сетевые инструменты и защита",
                            value = "Ping • DHCP • DMZ",
                            iconTint = BlueAccent,
                            valueColor = CyanAccent,
                            onClick = onOpenRouterTools,
                            testTag = "more_tools_row"
                        )
                    }
                    if (onOpenResearch != null) {
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        SettingsRow(
                            icon = Icons.Filled.Radar,
                            title = "WebUI-сканер (исследование прошивки)",
                            value = "Маршруты API",
                            iconTint = PurpleAccent,
                            valueColor = CyanAccent,
                            onClick = onOpenResearch,
                            testTag = "more_research_row"
                        )
                    }
                    if (onOpenLteMonitor != null) {
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        SettingsRow(
                            icon = Icons.Filled.MonitorHeart,
                            title = "LTE-монитор и история сигнала",
                            value = "RSRP • RSRQ • SINR • графики",
                            iconTint = CyanAccent,
                            valueColor = CyanAccent,
                            onClick = onOpenLteMonitor,
                            testTag = "more_lte_monitor_row"
                        )
                    }
                    if (onOpenDevices != null) {
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        SettingsRow(
                            icon = Icons.Filled.Wifi,
                            title = "Подключённые устройства",
                            value = "Клиенты • история появлений",
                            iconTint = PurpleAccent,
                            valueColor = CyanAccent,
                            onClick = onOpenDevices,
                            testTag = "more_devices_row"
                        )
                    }
                    if (onOpenFirmware != null) {
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        SettingsRow(
                            icon = Icons.Filled.Memory,
                            title = "Менеджер прошивок",
                            value = "BIN • SHA-256 • отчёт",
                            iconTint = PurpleAccent,
                            valueColor = CyanAccent,
                            onClick = onOpenFirmware,
                            testTag = "more_firmware_row"
                        )
                    }
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Wifi,
                        title = "Wi-Fi сеть и репитер",
                        value = "SSID • пароль • WPS • репитер",
                        iconTint = CyanAccent,
                        valueColor = CyanAccent,
                        onClick = onOpenWifi,
                        testTag = "more_wifi_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Radar,
                        title = "Wi-Fi репитер",
                        value = "Сканирование и профили",
                        iconTint = PurpleAccent,
                        valueColor = CyanAccent,
                        onClick = onOpenRepeater,
                        testTag = "more_repeater_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.SimCard,
                        title = "Мобильная сеть и SIM",
                        value = "Оператор • LTE • PIN",
                        iconTint = BlueAccent,
                        valueColor = CyanAccent,
                        onClick = onOpenNetwork,
                        testTag = "more_network_row"
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(2.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Приложение",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                InspectorCard(contentPadding = 0.dp) {
                    SettingsRow(
                        icon = Icons.Filled.Settings,
                        title = "Настройки",
                        iconTint = BlueAccent,
                        onClick = onOpenSettings,
                        testTag = "more_settings_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.ContentCopy,
                        title = "Экспорт отчёта",
                        value = if (snapshot.timestampMillis != null) "Копировать" else "Нет данных",
                        iconTint = PurpleAccent,
                        valueColor = if (snapshot.timestampMillis != null) CyanAccent else TextSecondary,
                        onClick = onCopyReport,
                        testTag = "more_export_report_row"
                    )
                }
            }
        }
        }
    }
}

private data class QuickLink(
    val title: String,
    val keywords: String,
    val value: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val onOpen: () -> Unit
)
