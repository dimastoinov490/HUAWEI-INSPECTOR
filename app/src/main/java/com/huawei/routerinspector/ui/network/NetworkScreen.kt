package com.huawei.routerinspector.ui.network

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.RadioSignalInfo
import com.huawei.routerinspector.ui.components.CompactMetricPairRow
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.SignalQualityBar
import com.huawei.routerinspector.ui.theme.BorderSubtle
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.CyanMuted
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.SecondarySurface
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@Composable
fun NetworkScreen(
    snapshot: DiagnosticSnapshot,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Мобильная сеть") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.CellTower,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanMuted,
                        selectedLabelColor = CyanAccent,
                        selectedLeadingIconColor = CyanAccent,
                        containerColor = SecondarySurface,
                        labelColor = TextSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("network_tab_mobile")
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("Wi-Fi и клиенты") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Wifi,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanMuted,
                        selectedLabelColor = CyanAccent,
                        selectedLeadingIconColor = CyanAccent,
                        containerColor = SecondarySurface,
                        labelColor = TextSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("network_tab_wifi")
                )
            }
        }

        if (selectedTab == 0) {
            // Mobile Network Section
            item {
                val mobile = snapshot.mobileNetwork
                InspectorCard {
                    SectionHeader(
                        title = "Мобильная сеть",
                        subtitle = "Оператор, регистрация и состояние SIM",
                        icon = Icons.Filled.CellTower
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(modifier = Modifier.height(8.dp))

                    if (!mobile.available) {
                        Text(
                            text = mobile.unavailableReason ?: "Данные мобильной сети недоступны",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else {
                        KeyValueRow("Оператор", mobile.operatorName ?: "Недоступно")
                        KeyValueRow(
                            "MCC / MNC",
                            if (mobile.mcc != null && mobile.mnc != null) "${mobile.mcc} / ${mobile.mnc}" else "Недоступно",
                            monospaceValue = mobile.mcc != null
                        )
                        KeyValueRow(
                            "Тип сети",
                            mobile.networkType ?: "Недоступно",
                            valueColor = if (mobile.networkType != null) CyanAccent else TextSecondary
                        )
                        KeyValueRow("Регистрация", mobile.registrationState ?: "Недоступно")
                        KeyValueRow(
                            "Состояние SIM",
                            mobile.simStatus ?: "Недоступно",
                            valueColor = if (mobile.simStatus == "Готова") StatusSuccess else TextPrimary
                        )
                        KeyValueRow("Режим сети", mobile.networkMode ?: "Недоступно")
                        KeyValueRow("Роуминг", mobile.roamingStatus ?: "Недоступно")
                        KeyValueRow(
                            "Подключение",
                            mobile.connectionStatus ?: "Недоступно",
                            valueColor = when (mobile.internetConnected) {
                                true -> StatusSuccess
                                false -> StatusError
                                null -> TextPrimary
                            }
                        )
                    }
                }
            }

            // Radio / LTE Parameters
            item {
                val sig = snapshot.radioSignal
                InspectorCard {
                    SectionHeader(
                        title = "Параметры радиосигнала",
                        subtitle = "Фактические показатели LTE / 3G / 2G из API",
                        icon = Icons.Filled.SignalCellularAlt
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(modifier = Modifier.height(8.dp))

                    if (!sig.available) {
                        Text(
                            text = sig.unavailableReason ?: "Параметры радиосигнала не поддерживаются или недоступны",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else {
                        CompactMetricPairRow(
                            leftLabel = "RSRP",
                            leftValue = sig.rsrpRaw ?: sig.rsrpDbm?.let { "$it дБм" } ?: "Не поддерживается",
                            rightLabel = "RSRQ",
                            rightValue = sig.rsrqRaw ?: sig.rsrqDb?.let { "$it дБ" } ?: "Не поддерживается",
                            leftColor = CyanAccent,
                            rightColor = CyanAccent
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        CompactMetricPairRow(
                            leftLabel = "RSSI",
                            leftValue = sig.rssiRaw ?: sig.rssiDbm?.let { "$it дБм" } ?: "Не поддерживается",
                            rightLabel = "SINR",
                            rightValue = sig.sinrRaw ?: sig.sinrDb?.let { "$it дБ" } ?: "Не поддерживается"
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        KeyValueRow("Cell ID", sig.cellId ?: "Недоступно", monospaceValue = sig.cellId != null)
                        KeyValueRow("PCI", sig.pci ?: "Недоступно", monospaceValue = sig.pci != null)
                        KeyValueRow("EARFCN", sig.earfcn ?: "Недоступно", monospaceValue = sig.earfcn != null)
                        KeyValueRow("Диапазон LTE", sig.lteBand ?: "Недоступно", monospaceValue = sig.lteBand != null)
                        if (sig.bandwidth != null) {
                            KeyValueRow("Полоса", sig.bandwidth, monospaceValue = true)
                        }
                        if (sig.frequencyInfo != null) {
                            KeyValueRow("Частоты", sig.frequencyInfo, monospaceValue = true)
                        }
                    }
                }
            }

            // Signal Quality Visualization (ONLY when real numeric metrics exist!)
            val sig = snapshot.radioSignal
            if (hasNumericSignalMetrics(sig)) {
                item {
                    InspectorCard(containerColor = SecondarySurface) {
                        SectionHeader(
                            title = "Визуализация качества сигнала",
                            subtitle = "Оценка по реальным числовым замерам роутера",
                            icon = Icons.Filled.SignalCellularAlt
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            sig.rsrpDbm?.let { rsrp ->
                                val (prog, label, color) = evaluateRsrp(rsrp)
                                SignalQualityBar(
                                    label = "RSRP (мощность сигнала)",
                                    displayValue = "$rsrp дБм",
                                    progress = prog,
                                    qualityLabel = label,
                                    accentColor = color
                                )
                            }
                            sig.rsrqDb?.let { rsrq ->
                                val (prog, label, color) = evaluateRsrq(rsrq)
                                SignalQualityBar(
                                    label = "RSRQ (качество сигнала)",
                                    displayValue = "$rsrq дБ",
                                    progress = prog,
                                    qualityLabel = label,
                                    accentColor = color
                                )
                            }
                            sig.sinrDb?.let { sinr ->
                                val (prog, label, color) = evaluateSinr(sinr)
                                SignalQualityBar(
                                    label = "SINR (сигнал/шум)",
                                    displayValue = "$sinr дБ",
                                    progress = prog,
                                    qualityLabel = label,
                                    accentColor = color
                                )
                            }
                            sig.rssiDbm?.let { rssi ->
                                val (prog, label, color) = evaluateRssi(rssi)
                                SignalQualityBar(
                                    label = "RSSI (общий уровень)",
                                    displayValue = "$rssi дБм",
                                    progress = prog,
                                    qualityLabel = label,
                                    accentColor = color
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Wi-Fi Read-Only Section
            item {
                InspectorCard(containerColor = SecondarySurface) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Только просмотр: изменение настроек Wi-Fi отключено.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            item {
                val wifi = snapshot.wifiInfo
                InspectorCard {
                    SectionHeader(
                        title = "Параметры Wi-Fi",
                        subtitle = "Текущая конфигурация беспроводной точки доступа",
                        icon = Icons.Filled.Wifi
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(modifier = Modifier.height(8.dp))

                    if (!wifi.available) {
                        Text(
                            text = wifi.unavailableReason ?: "Параметры Wi-Fi недоступны",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else {
                        KeyValueRow(
                            label = "Состояние Wi-Fi",
                            value = when (wifi.wifiEnabled) {
                                true -> "Включён"
                                false -> "Выключен"
                                null -> "Недоступно"
                            },
                            valueColor = when (wifi.wifiEnabled) {
                                true -> StatusSuccess
                                false -> StatusError
                                null -> TextSecondary
                            }
                        )
                        KeyValueRow("SSID", wifi.ssid ?: "Недоступно", monospaceValue = wifi.ssid != null)
                        KeyValueRow("Канал", wifi.channel ?: "Недоступно", monospaceValue = true)
                        KeyValueRow("Частота", wifi.frequencyBand ?: "Недоступно")
                        KeyValueRow("Ширина канала", wifi.channelWidth ?: "Недоступно")
                        KeyValueRow("Безопасность", wifi.securityMode ?: "Недоступно")
                    }
                }
            }

            item {
                val wifi = snapshot.wifiInfo
                InspectorCard {
                    SectionHeader(
                        title = "Подключённые устройства",
                        subtitle = wifi.connectedClientsCount?.let { "Активных клиентов: $it" }
                            ?: "Список клиентов локальной сети и Wi-Fi",
                        icon = Icons.Filled.Devices
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(modifier = Modifier.height(8.dp))

                    when {
                        wifi.clients.isNotEmpty() -> {
                            wifi.clients.forEachIndexed { idx, client ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        color = BorderSubtle
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                                    KeyValueRow("Тип подключения", client.connectionType ?: "—")
                                }
                            }
                        }
                        wifi.clientsApiStatus == ApiAvailabilityStatus.NOT_FOUND -> {
                            Text(
                                text = "API списка подключённых устройств не поддерживается данной прошивкой.",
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
        }
    }
}

private fun hasNumericSignalMetrics(sig: RadioSignalInfo): Boolean {
    return sig.rsrpDbm != null || sig.rsrqDb != null || sig.sinrDb != null || sig.rssiDbm != null
}

private fun evaluateRsrp(rsrp: Int): Triple<Float, String, Color> {
    val norm = ((rsrp + 125f) / 55f).coerceIn(0.05f, 1f)
    return when {
        rsrp >= -80 -> Triple(norm, "Отличный", StatusSuccess)
        rsrp >= -95 -> Triple(norm, "Хороший", CyanAccent)
        rsrp >= -108 -> Triple(norm, "Средний", StatusWarning)
        else -> Triple(norm, "Слабый", StatusError)
    }
}

private fun evaluateRsrq(rsrq: Double): Triple<Float, String, Color> {
    val norm = (((rsrq + 20.0) / 17.0).toFloat()).coerceIn(0.05f, 1f)
    return when {
        rsrq >= -10.0 -> Triple(norm, "Отлично", StatusSuccess)
        rsrq >= -15.0 -> Triple(norm, "Норма", CyanAccent)
        rsrq >= -18.0 -> Triple(norm, "Средне", StatusWarning)
        else -> Triple(norm, "Плохо", StatusError)
    }
}

private fun evaluateSinr(sinr: Double): Triple<Float, String, Color> {
    val norm = (((sinr + 5.0) / 30.0).toFloat()).coerceIn(0.05f, 1f)
    return when {
        sinr >= 15.0 -> Triple(norm, "Отлично", StatusSuccess)
        sinr >= 5.0 -> Triple(norm, "Хорошо", CyanAccent)
        sinr >= 0.0 -> Triple(norm, "Средне", StatusWarning)
        else -> Triple(norm, "Шумно", StatusError)
    }
}

private fun evaluateRssi(rssi: Int): Triple<Float, String, Color> {
    val norm = ((rssi + 115f) / 60f).coerceIn(0.05f, 1f)
    return when {
        rssi >= -70 -> Triple(norm, "Сильный", StatusSuccess)
        rssi >= -85 -> Triple(norm, "Хороший", CyanAccent)
        rssi >= -95 -> Triple(norm, "Средний", StatusWarning)
        else -> Triple(norm, "Слабый", StatusError)
    }
}
