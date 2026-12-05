package com.huawei.routerinspector.ui.network

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.RadioSignalInfo
import com.huawei.routerinspector.ui.components.CircularSignalGauge
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.computeSignalColor
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.BorderSubtle
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.CyanMuted
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.SecondarySurface
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusSuccessContainer
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@Composable
fun NetworkScreen(
    snapshot: DiagnosticSnapshot,
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val mobile = snapshot.mobileNetwork
    val signal = snapshot.radioSignal
    var lteExpanded by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header matching reference
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedSubTab == 0) "Мобильная сеть" else "Wi-Fi и клиенты",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BlueMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selectedSubTab == 0) Icons.Filled.CellTower else Icons.Filled.Wifi,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = selectedSubTab == 0,
                        onClick = { onSelectSubTab(0) },
                        label = { Text("Мобильная сеть") },
                        leadingIcon = {
                            Icon(Icons.Filled.CellTower, contentDescription = null, modifier = Modifier.size(17.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BlueMuted,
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
                        selected = selectedSubTab == 1,
                        onClick = { onSelectSubTab(1) },
                        label = { Text("Wi-Fi") },
                        leadingIcon = {
                            Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(17.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BlueMuted,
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
        }

        if (selectedSubTab == 0) {
            // 1. Large Circular / Arc Signal Gauge
            item {
                val gaugeInfo = computeGaugeDisplay(mobile, signal, isAuthenticated)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularSignalGauge(
                        primarySignalText = gaugeInfo.primaryText,
                        qualityText = gaugeInfo.qualityLabel,
                        progressFraction = gaugeInfo.progress,
                        activeBars = gaugeInfo.bars,
                        accentColor = gaugeInfo.accentColor,
                        hasData = gaugeInfo.hasData
                    )
                }
            }

            // 2. Operator & Network Type Card + Connection / SIM / MCC-MNC rows
            item {
                InspectorCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Operator Block
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SecondarySurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CellTower,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Оператор",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = mobile.operatorName ?: if (isAuthenticated) "Недоступно" else "Требуется вход",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Network Type Block
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BlueMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = shortNetBadge(mobile.networkType),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = CyanAccent
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Тип сети",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = mobile.networkType ?: "Недоступно",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(modifier = Modifier.height(10.dp))

                    NetworkIconDetailRow(
                        icon = Icons.Filled.CheckCircle,
                        iconTint = when (mobile.internetConnected) {
                            true -> StatusSuccess
                            false -> StatusError
                            null -> TextSecondary
                        },
                        iconBg = when (mobile.internetConnected) {
                            true -> StatusSuccessContainer
                            else -> SecondarySurface
                        },
                        label = "Состояние сети",
                        value = mobile.connectionStatus ?: mobile.registrationState ?: "Недоступно",
                        valueColor = when (mobile.internetConnected) {
                            true -> StatusSuccess
                            false -> StatusError
                            null -> TextSecondary
                        }
                    )
                    NetworkIconDetailRow(
                        icon = Icons.Filled.SimCard,
                        iconTint = if (mobile.simStatus == "Готова") StatusSuccess else TextSecondary,
                        iconBg = if (mobile.simStatus == "Готова") StatusSuccessContainer else SecondarySurface,
                        label = "Состояние SIM",
                        value = mobile.simStatus ?: "Недоступно",
                        valueColor = if (mobile.simStatus == "Готова") StatusSuccess else TextSecondary
                    )
                    NetworkIconDetailRow(
                        icon = Icons.Filled.GridView,
                        iconTint = CyanAccent,
                        iconBg = CyanMuted.copy(alpha = 0.6f),
                        label = "MCC / MNC",
                        value = if (mobile.mcc != null && mobile.mnc != null) {
                            "${mobile.mcc} / ${mobile.mnc}"
                        } else {
                            "Недоступно"
                        },
                        valueColor = if (mobile.mcc != null) TextPrimary else TextSecondary,
                        monospace = mobile.mcc != null
                    )

                    if (mobile.networkMode != null || mobile.roamingStatus != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        mobile.networkMode?.let {
                            KeyValueRow("Режим сети", it)
                        }
                        mobile.roamingStatus?.let {
                            KeyValueRow("Роуминг", it)
                        }
                    }
                }
            }

            // 3. Expandable "Параметры LTE" Card
            item {
                InspectorCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { lteExpanded = !lteExpanded }
                            .testTag("toggle_lte_params_button"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Параметры LTE",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Icon(
                            imageVector = if (lteExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (lteExpanded) "Свернуть" else "Развернуть",
                            tint = TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = lteExpanded) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            HorizontalDivider(color = BorderSubtle)
                            Spacer(modifier = Modifier.height(6.dp))

                            val unavailableText = if (isAuthenticated) "Недоступно" else "Требуется вход"
                            KeyValueRow(
                                "RSSI",
                                signal.rssiRaw ?: signal.rssiDbm?.let { "$it дБм" } ?: unavailableText,
                                monospaceValue = signal.rssiRaw != null || signal.rssiDbm != null
                            )
                            KeyValueRow(
                                "RSRP",
                                signal.rsrpRaw ?: signal.rsrpDbm?.let { "$it дБм" } ?: unavailableText,
                                monospaceValue = signal.rsrpRaw != null || signal.rsrpDbm != null
                            )
                            KeyValueRow(
                                "RSRQ",
                                signal.rsrqRaw ?: signal.rsrqDb?.let { "$it дБ" } ?: unavailableText,
                                monospaceValue = signal.rsrqRaw != null || signal.rsrqDb != null
                            )
                            KeyValueRow(
                                "SINR",
                                signal.sinrRaw ?: signal.sinrDb?.let { "$it дБ" } ?: unavailableText,
                                monospaceValue = signal.sinrRaw != null || signal.sinrDb != null
                            )
                            KeyValueRow(
                                "Cell ID",
                                signal.cellId ?: unavailableText,
                                monospaceValue = signal.cellId != null
                            )
                            KeyValueRow(
                                "PCI",
                                signal.pci ?: unavailableText,
                                monospaceValue = signal.pci != null
                            )
                            KeyValueRow(
                                "EARFCN",
                                signal.earfcn ?: unavailableText,
                                monospaceValue = signal.earfcn != null
                            )
                            val bandDisplay = listOfNotNull(
                                signal.lteBand,
                                signal.bandwidth?.let { "($it)" }
                            ).joinToString(" ").ifBlank { null }
                            KeyValueRow(
                                "Диапазон",
                                bandDisplay ?: unavailableText,
                                monospaceValue = bandDisplay != null
                            )
                            signal.frequencyInfo?.let {
                                KeyValueRow("Частоты", it, monospaceValue = true)
                            }
                        }
                    }
                }
            }

            // 4. Bottom Info Banner
            item {
                val infoMsg = buildNetworkAdvisoryMessage(mobile, signal, isAuthenticated)
                InspectorCard(containerColor = SecondarySurface) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(BlueMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = infoMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            // Wi-Fi Read-Only Tab
            item {
                InspectorCard(containerColor = SecondarySurface) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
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
                        KeyValueRow("Канал", wifi.channel ?: "Недоступно", monospaceValue = wifi.channel != null)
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
        }
    }
}

@Composable
private fun NetworkIconDetailRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    label: String,
    value: String,
    valueColor: Color,
    monospace: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Text(
                text = value,
                style = if (monospace) MonoTextStyle.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = valueColor
            )
        }
    }
}

private data class GaugeDisplay(
    val primaryText: String,
    val qualityLabel: String,
    val progress: Float,
    val bars: Int,
    val accentColor: Color,
    val hasData: Boolean
)

private fun computeGaugeDisplay(
    mobile: MobileNetworkInfo,
    signal: RadioSignalInfo,
    isAuthenticated: Boolean
): GaugeDisplay {
    val rsrp = signal.rsrpDbm
    val rssi = signal.rssiDbm
    val bars = mobile.signalBars

    return when {
        rsrp != null -> {
            val progress = ((rsrp + 125f) / 60f).coerceIn(0.08f, 1f)
            val quality = when {
                rsrp >= -80 -> "Отличный сигнал"
                rsrp >= -95 -> "Хороший сигнал"
                rsrp >= -108 -> "Средний сигнал"
                else -> "Слабый сигнал"
            }
            val barCount = bars ?: when {
                rsrp >= -80 -> 5
                rsrp >= -90 -> 4
                rsrp >= -100 -> 3
                rsrp >= -110 -> 2
                else -> 1
            }
            GaugeDisplay(
                primaryText = "$rsrp дБм",
                qualityLabel = quality,
                progress = progress,
                bars = barCount,
                accentColor = computeSignalColor(rsrp, null, barCount),
                hasData = true
            )
        }
        rssi != null -> {
            val progress = ((rssi + 115f) / 60f).coerceIn(0.08f, 1f)
            val quality = when {
                rssi >= -70 -> "Отличный сигнал"
                rssi >= -85 -> "Хороший сигнал"
                rssi >= -95 -> "Средний сигнал"
                else -> "Слабый сигнал"
            }
            val barCount = bars ?: when {
                rssi >= -65 -> 5
                rssi >= -75 -> 4
                rssi >= -85 -> 3
                rssi >= -95 -> 2
                else -> 1
            }
            GaugeDisplay(
                primaryText = "$rssi дБм",
                qualityLabel = quality,
                progress = progress,
                bars = barCount,
                accentColor = computeSignalColor(null, rssi, barCount),
                hasData = true
            )
        }
        bars != null -> {
            val maxBars = (mobile.maxSignalBars ?: 5).coerceAtLeast(1)
            val progress = (bars.toFloat() / maxBars.toFloat()).coerceIn(0.1f, 1f)
            val quality = when {
                bars >= 4 -> "Хороший сигнал"
                bars == 3 -> "Средний сигнал"
                bars >= 1 -> "Слабый сигнал"
                else -> "Нет сигнала"
            }
            GaugeDisplay(
                primaryText = "$bars / $maxBars",
                qualityLabel = quality,
                progress = progress,
                bars = bars,
                accentColor = computeSignalColor(null, null, bars),
                hasData = true
            )
        }
        else -> GaugeDisplay(
            primaryText = "—",
            qualityLabel = if (isAuthenticated) "Сигнал недоступен" else "Требуется вход",
            progress = 0f,
            bars = 0,
            accentColor = BlueAccent,
            hasData = false
        )
    }
}

private fun shortNetBadge(networkType: String?): String {
    if (networkType.isNullOrBlank()) return "NET"
    return when {
        networkType.contains("5G", ignoreCase = true) -> "5G"
        networkType.contains("4G+", ignoreCase = true) || networkType.contains("LTE-A", ignoreCase = true) -> "4G+"
        networkType.contains("4G", ignoreCase = true) || networkType.contains("LTE", ignoreCase = true) -> "4G"
        networkType.contains("3G", ignoreCase = true) || networkType.contains("HSPA", ignoreCase = true) -> "3G"
        networkType.contains("2G", ignoreCase = true) || networkType.contains("GSM", ignoreCase = true) -> "2G"
        else -> "NET"
    }
}

private fun buildNetworkAdvisoryMessage(
    mobile: MobileNetworkInfo,
    signal: RadioSignalInfo,
    isAuthenticated: Boolean
): String {
    if (!isAuthenticated) {
        return "Выполните вход администратора, чтобы получить параметры LTE (RSRP, RSRQ, SINR, Cell ID) и сведения об операторе."
    }
    if (!mobile.available && !signal.available) {
        return mobile.unavailableReason ?: "Данные мобильной сети и радиосигнала не предоставляются этой прошивкой."
    }
    val rsrp = signal.rsrpDbm
    return when {
        rsrp != null && rsrp >= -90 -> "Соединение стабильно и работает в норме"
        rsrp != null && rsrp >= -105 -> "Сигнал удовлетворительный, возможны колебания скорости"
        rsrp != null -> "Слабый сигнал LTE ($rsrp дБм) — рекомендуется переместить роутер ближе к окну"
        mobile.internetConnected == true -> "Мобильное подключение активно"
        else -> "Данные мобильной сети обновлены"
    }
}
