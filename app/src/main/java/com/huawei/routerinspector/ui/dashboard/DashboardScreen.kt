package com.huawei.routerinspector.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.R
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.AuthStatusBadge
import com.huawei.routerinspector.ui.components.CompactMetricPairRow
import com.huawei.routerinspector.ui.components.ConnectionStatusBadge
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.BorderSubtle
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.PrimaryBackground
import com.huawei.routerinspector.ui.theme.SecondarySurface
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun DashboardScreen(
    snapshot: DiagnosticSnapshot,
    onRefresh: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isProbing = snapshot.connectionState == ConnectionState.PROBING
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val modelDisplay = snapshot.deviceInfo.model.value ?: "Модель не определена"

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header: App name, model, connection & auth state, refresh button
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$modelDisplay • ${snapshot.targetHost}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isProbing,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("overview_refresh_button")
                    ) {
                        if (isProbing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = CyanAccent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Обновить данные роутера",
                                tint = CyanAccent
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ConnectionStatusBadge(state = snapshot.connectionState)
                    AuthStatusBadge(state = snapshot.sessionInfo.state)
                }
            }
        }

        // Prominent Login Prompt when unauthenticated or expired
        if (!isAuthenticated) {
            item {
                InspectorCard(highlighted = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (snapshot.sessionInfo.state == AuthSessionState.EXPIRED) {
                                "Сессия роутера истекла"
                            } else {
                                "Требуется вход администратора"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Войдите с паролем WebUI, чтобы получить реальные данные о мобильной сети, RSRP/SINR, Wi-Fi, клиентах и трафике.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenLogin,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("overview_login_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanAccent,
                                contentColor = PrimaryBackground
                            )
                        ) {
                            Text("Войти в роутер", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("overview_open_diagnostics_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Адрес IP")
                        }
                    }
                }
            }
        }

        // Main Router Card
        item {
            InspectorCard {
                SectionHeader(
                    title = "Роутер",
                    subtitle = "Основные идентификаторы и состояние доступа",
                    icon = Icons.Filled.Router
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(8.dp))

                KeyValueRow(
                    label = "Модель",
                    value = snapshot.deviceInfo.model.value ?: "Не определена",
                    monospaceValue = snapshot.deviceInfo.model.value != null
                )
                KeyValueRow(
                    label = "Версия прошивки",
                    value = snapshot.deviceInfo.firmwareVersion.value ?: "Недоступно",
                    monospaceValue = snapshot.deviceInfo.firmwareVersion.value != null
                )
                KeyValueRow(
                    label = "Версия WebUI",
                    value = snapshot.deviceInfo.webUiVersion.value ?: "Недоступно",
                    monospaceValue = snapshot.deviceInfo.webUiVersion.value != null
                )
                KeyValueRow(
                    label = "IP роутера",
                    value = snapshot.targetHost,
                    monospaceValue = true,
                    valueColor = CyanAccent
                )
                val internetText = when (snapshot.mobileNetwork.internetConnected) {
                    true -> "Подключён"
                    false -> "Отключён"
                    null -> if (isAuthenticated) "Недоступно" else "Требуется вход"
                }
                val internetColor = when (snapshot.mobileNetwork.internetConnected) {
                    true -> StatusSuccess
                    false -> StatusError
                    null -> TextSecondary
                }
                KeyValueRow(
                    label = "Интернет",
                    value = internetText,
                    valueColor = internetColor
                )
            }
        }

        // Mobile Network & Signal Card
        item {
            val mobile = snapshot.mobileNetwork
            val sig = snapshot.radioSignal
            InspectorCard {
                SectionHeader(
                    title = "Мобильная сеть",
                    subtitle = mobile.operatorName ?: if (isAuthenticated) "Данные оператора" else "Требуется вход",
                    icon = Icons.Filled.CellTower
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(8.dp))

                if (!mobile.available && !sig.available) {
                    Text(
                        text = mobile.unavailableReason ?: "Данные мобильной сети недоступны",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    KeyValueRow(
                        label = "Оператор",
                        value = mobile.operatorName ?: "Недоступно"
                    )
                    KeyValueRow(
                        label = "Тип сети",
                        value = mobile.networkType ?: "Недоступно",
                        valueColor = if (mobile.networkType != null) CyanAccent else TextSecondary
                    )
                    KeyValueRow(
                        label = "Состояние SIM",
                        value = mobile.simStatus ?: "Недоступно",
                        valueColor = if (mobile.simStatus == "Готова") StatusSuccess else TextPrimary
                    )
                    KeyValueRow(
                        label = "Уровень сигнала",
                        value = sig.signalLevelText
                            ?: mobile.signalBars?.let { "$it / ${mobile.maxSignalBars ?: 5}" }
                            ?: "Недоступно"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    CompactMetricPairRow(
                        leftLabel = "RSRP",
                        leftValue = sig.rsrpRaw ?: sig.rsrpDbm?.let { "$it дБм" } ?: "—",
                        rightLabel = "RSRQ",
                        rightValue = sig.rsrqRaw ?: sig.rsrqDb?.let { "$it дБ" } ?: "—",
                        leftColor = CyanAccent,
                        rightColor = CyanAccent
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    CompactMetricPairRow(
                        leftLabel = "SINR",
                        leftValue = sig.sinrRaw ?: sig.sinrDb?.let { "$it дБ" } ?: "—",
                        rightLabel = "Диапазон LTE",
                        rightValue = sig.lteBand ?: "—"
                    )
                }
            }
        }

        // Wi-Fi Card
        item {
            val wifi = snapshot.wifiInfo
            InspectorCard {
                SectionHeader(
                    title = "Wi-Fi",
                    subtitle = wifi.ssid ?: if (isAuthenticated) "Беспроводная сеть" else "Требуется вход",
                    icon = Icons.Filled.Wifi
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(8.dp))

                if (!wifi.available) {
                    Text(
                        text = wifi.unavailableReason ?: "Данные Wi-Fi недоступны",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    KeyValueRow(
                        label = "SSID",
                        value = wifi.ssid ?: "Недоступно",
                        monospaceValue = wifi.ssid != null
                    )
                    KeyValueRow(
                        label = "Канал",
                        value = wifi.channel ?: "Недоступно",
                        monospaceValue = true
                    )
                    KeyValueRow(
                        label = "Частота",
                        value = wifi.frequencyBand ?: "Недоступно"
                    )
                    KeyValueRow(
                        label = "Подключённые устройства",
                        value = wifi.connectedClientsCount?.toString() ?: "Недоступно",
                        monospaceValue = wifi.connectedClientsCount != null,
                        valueColor = if (wifi.connectedClientsCount != null) CyanAccent else TextSecondary
                    )
                }
            }
        }

        // Traffic Card
        item {
            val traffic = snapshot.trafficStats
            InspectorCard(containerColor = SecondarySurface) {
                SectionHeader(
                    title = "Трафик",
                    subtitle = if (traffic.available) {
                        "Сессия: ${NetworkUtils.formatDurationSeconds(traffic.currentConnectSeconds)}"
                    } else {
                        "Скорость и объём переданных данных"
                    },
                    icon = Icons.Filled.DataUsage
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (!traffic.available) {
                    Text(
                        text = traffic.unavailableReason ?: "Статистика трафика недоступна",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    CompactMetricPairRow(
                        leftLabel = "Скорость загрузки",
                        leftValue = NetworkUtils.formatSpeedBytesPerSec(traffic.currentDownloadRateBytesPerSec),
                        rightLabel = "Скорость отдачи",
                        rightValue = NetworkUtils.formatSpeedBytesPerSec(traffic.currentUploadRateBytesPerSec),
                        leftColor = StatusSuccess,
                        rightColor = CyanAccent
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    CompactMetricPairRow(
                        leftLabel = "Принято всего",
                        leftValue = NetworkUtils.formatBytes(traffic.totalDownloadBytes ?: traffic.currentDownloadBytes),
                        rightLabel = "Отправлено всего",
                        rightValue = NetworkUtils.formatBytes(traffic.totalUploadBytes ?: traffic.currentUploadBytes)
                    )
                }
            }
        }
    }
}
