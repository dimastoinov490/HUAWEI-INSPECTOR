package com.huawei.routerinspector.ui.wifi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.WifiInfo
import com.huawei.routerinspector.ui.components.GlassMetricColumnCell
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun WifiScreen(
    snapshot: DiagnosticSnapshot,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val wifi = snapshot.wifiInfo
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val fallbackText = if (isAuthenticated) "Недоступно" else "Требуется вход"

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("wifi_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("wifi_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Назад",
                                tint = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Column {
                        Text(
                            text = "Wi-Fi сеть",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = wifi.ssid ?: fallbackText,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                NextGenIconBadge(
                    icon = Icons.Filled.Wifi,
                    accentColor = if (wifi.wifiEnabled == true) StatusSuccess else CyanAccent,
                    size = 42.dp,
                    iconSize = 22.dp
                )
            }
        }

        item {
            WifiSummaryHighlightsCard(
                wifi = wifi,
                clientsCountFallback = snapshot.monitoringStatus.currentWifiUser,
                isAuthenticated = isAuthenticated
            )
        }

        item {
            WifiConfigurationDetailsCard(
                wifi = wifi,
                clientsCountFallback = snapshot.monitoringStatus.currentWifiUser,
                isAuthenticated = isAuthenticated
            )
        }

        item {
            WifiConnectedClientsCard(wifi = wifi)
        }

        item {
            InspectorCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NextGenIconBadge(
                        icon = Icons.Filled.Info,
                        accentColor = CyanAccent,
                        size = 32.dp,
                        iconSize = 16.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Режим Read-Only: приложение только считывает параметры Wi-Fi и список клиентов без изменения конфигурации роутера.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun WifiSummaryHighlightsCard(
    wifi: WifiInfo,
    clientsCountFallback: Int?,
    isAuthenticated: Boolean
) {
    val palette = LocalInspectorPalette.current
    val fallback = if (isAuthenticated) "Недоступно" else "Требуется вход"
    val clientsCount = wifi.connectedClientsCount ?: clientsCountFallback

    InspectorCard(highlighted = wifi.wifiEnabled == true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                NextGenIconBadge(
                    icon = Icons.Filled.Router,
                    accentColor = CyanAccent,
                    size = 40.dp,
                    iconSize = 20.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = wifi.ssid ?: fallback,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when (wifi.wifiEnabled) {
                                        true -> StatusSuccess
                                        false -> StatusError
                                        null -> StatusWarning
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when (wifi.wifiEnabled) {
                                true -> "Точка доступа активна"
                                false -> "Wi-Fi выключен"
                                null -> fallback
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.borderSubtle)
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassMetricColumnCell(
                label = "Диапазон",
                value = wifi.frequencyBand ?: "Недоступно",
                valueColor = CyanAccent,
                modifier = Modifier.weight(1f)
            )
            GlassMetricColumnCell(
                label = "Канал",
                value = wifi.channel ?: "—",
                monospace = true,
                modifier = Modifier.weight(0.75f)
            )
            GlassMetricColumnCell(
                label = "Клиенты",
                value = clientsCount?.toString() ?: "—",
                valueColor = if (clientsCount != null) StatusSuccess else TextSecondary,
                monospace = true,
                modifier = Modifier.weight(0.75f)
            )
        }
    }
}

@Composable
fun WifiConfigurationDetailsCard(
    wifi: WifiInfo,
    clientsCountFallback: Int?,
    isAuthenticated: Boolean
) {
    val palette = LocalInspectorPalette.current
    val fallback = if (isAuthenticated) "Недоступно" else "Требуется вход"
    val clientsCount = wifi.connectedClientsCount ?: clientsCountFallback

    InspectorCard {
        SectionHeader(
            title = "Параметры Wi-Fi",
            subtitle = "Текущая конфигурация беспроводной точки доступа",
            icon = Icons.Filled.Security,
            accentColor = PurpleAccent
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = palette.borderSubtle)
        Spacer(modifier = Modifier.height(8.dp))

        if (!wifi.available) {
            Text(
                text = wifi.unavailableReason ?: "Параметры Wi-Fi недоступны ($fallback)",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        } else {
            KeyValueRow(
                label = "Состояние Wi-Fi",
                value = when (wifi.wifiEnabled) {
                    true -> "Включён"
                    false -> "Выключен"
                    null -> "Нет данных"
                },
                valueColor = when (wifi.wifiEnabled) {
                    true -> StatusSuccess
                    false -> StatusError
                    null -> TextSecondary
                }
            )
            KeyValueRow("SSID", wifi.ssid ?: "Нет данных", monospaceValue = wifi.ssid != null)
            KeyValueRow("Канал", wifi.channel ?: "Нет данных", monospaceValue = wifi.channel != null)
            KeyValueRow("Частота", wifi.frequencyBand ?: "Нет данных")
            KeyValueRow("Ширина канала", wifi.channelWidth ?: "Нет данных")
            KeyValueRow("Безопасность", wifi.securityMode ?: "Нет данных")
            val countDisplay = when {
                clientsCount != null && wifi.totalWifiUserCapacity != null ->
                    "$clientsCount / ${wifi.totalWifiUserCapacity}"
                clientsCount != null -> clientsCount.toString()
                else -> "Нет данных"
            }
            KeyValueRow("Активные клиенты", countDisplay, monospaceValue = clientsCount != null)
        }
    }
}

@Composable
fun WifiConnectedClientsCard(
    wifi: WifiInfo
) {
    val palette = LocalInspectorPalette.current
    InspectorCard {
        SectionHeader(
            title = "Подключённые устройства",
            subtitle = wifi.connectedClientsCount?.let { "Активных клиентов: $it" }
                ?: "Список клиентов локальной сети и Wi-Fi",
            icon = Icons.Filled.Devices,
            accentColor = CyanAccent
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = palette.borderSubtle)
        Spacer(modifier = Modifier.height(8.dp))

        when {
            wifi.clients.isNotEmpty() -> {
                wifi.clients.forEachIndexed { idx, client ->
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = palette.borderSubtle
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.secondarySurface.copy(alpha = 0.50f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = client.hostName ?: "Устройство без имени",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = client.status ?: client.connectionType ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusSuccess
                            )
                        }
                        KeyValueRow("IP-адрес", client.ipAddress ?: "—", monospaceValue = true)
                        KeyValueRow("MAC-адрес", client.macAddress ?: "—", monospaceValue = true)
                        KeyValueRow("Интерфейс", client.connectionType ?: "—")
                        client.associatedTimeSeconds?.let { sec ->
                            KeyValueRow("Время подключения", NetworkUtils.formatDurationSeconds(sec))
                        }
                    }
                }
            }
            wifi.clientsApiStatus == ApiAvailabilityStatus.NOT_FOUND -> {
                Text(
                    text = "API списка подключённых устройств не поддерживается прошивкой.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            wifi.clientsApiStatus == ApiAvailabilityStatus.NOT_CHECKED ||
                wifi.clientsApiStatus == ApiAvailabilityStatus.AUTH_REQUIRED -> {
                Text(
                    text = "Выполните вход администратора для просмотра подключённых устройств.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            else -> {
                Text(
                    text = "Подключённые устройства не обнаружены или список пуст.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
    }
}
