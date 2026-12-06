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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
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
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.RadioSignalInfo
import com.huawei.routerinspector.ui.components.CircularSignalGauge
import com.huawei.routerinspector.ui.components.GlassMetricColumnCell
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.ProvenanceBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.computeSignalColor
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.wifi.WifiConfigurationDetailsCard
import com.huawei.routerinspector.ui.wifi.WifiConnectedClientsCard
import com.huawei.routerinspector.ui.wifi.WifiSummaryHighlightsCard

@Composable
fun NetworkScreen(
    snapshot: DiagnosticSnapshot,
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val mobile = snapshot.mobileNetwork
    val signal = snapshot.radioSignal
    val monitoring = snapshot.monitoringStatus
    var lteExpanded by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("network_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Sub-tabs
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (selectedSubTab == 0) "Мобильная сеть" else "Wi-Fi и клиенты",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = if (selectedSubTab == 0) {
                                "Оператор, радиосигнал LTE/5G и WAN"
                            } else {
                                "Беспроводная сеть и активные устройства"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    NextGenIconBadge(
                        icon = if (selectedSubTab == 0) Icons.Filled.CellTower else Icons.Filled.Wifi,
                        accentColor = CyanAccent,
                        size = 42.dp,
                        iconSize = 22.dp
                    )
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
                            containerColor = palette.secondarySurface.copy(alpha = 0.72f),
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
                            containerColor = palette.secondarySurface.copy(alpha = 0.72f),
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
            // 1. Signal Gauge inside glass ring backdrop
            item {
                val gaugeInfo = computeGaugeDisplay(mobile, signal, isAuthenticated)
                InspectorCard(highlighted = gaugeInfo.hasData) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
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
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val unavailable = if (isAuthenticated) "Недоступно" else "Требуется вход"
                        GlassMetricColumnCell(
                            label = "RSRP",
                            value = signal.rsrpRaw ?: signal.rsrpDbm?.let { "$it dBm" } ?: unavailable,
                            monospace = signal.rsrpDbm != null,
                            valueColor = if (signal.rsrpDbm != null) CyanAccent else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassMetricColumnCell(
                            label = "RSRQ",
                            value = signal.rsrqRaw ?: signal.rsrqDb?.let { "$it dB" } ?: unavailable,
                            monospace = signal.rsrqDb != null,
                            valueColor = if (signal.rsrqDb != null) TextPrimary else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassMetricColumnCell(
                            label = "SINR",
                            value = signal.sinrRaw ?: signal.sinrDb?.let { "$it dB" } ?: unavailable,
                            monospace = signal.sinrDb != null,
                            valueColor = if (signal.sinrDb != null) PurpleAccent else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Operator, Network Type, SIM, SIM-lock, Roaming, MCC/MNC
            item {
                InspectorCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NextGenIconBadge(
                                icon = Icons.Filled.CellTower,
                                accentColor = CyanAccent,
                                size = 38.dp,
                                iconSize = 20.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Оператор",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = mobile.operatorName ?: if (isAuthenticated) "Нет данных" else "Требуется вход",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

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
                                    text = mobile.networkType ?: "Нет данных",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = palette.borderSubtle)
                    Spacer(modifier = Modifier.height(10.dp))

                    NetworkIconDetailRow(
                        icon = Icons.Filled.CheckCircle,
                        iconAccent = when (mobile.internetConnected) {
                            true -> StatusSuccess
                            false -> StatusError
                            null -> TextSecondary
                        },
                        label = "Состояние подключения",
                        value = mobile.connectionStatus ?: mobile.registrationState ?: "Нет данных",
                        valueColor = when (mobile.internetConnected) {
                            true -> StatusSuccess
                            false -> StatusError
                            null -> TextSecondary
                        }
                    )
                    NetworkIconDetailRow(
                        icon = Icons.Filled.SimCard,
                        iconAccent = if (mobile.simStatus == "Готова") StatusSuccess else TextSecondary,
                        label = "Состояние SIM",
                        value = mobile.simStatus ?: "Нет данных",
                        valueColor = if (mobile.simStatus == "Готова") StatusSuccess else TextSecondary
                    )
                    NetworkIconDetailRow(
                        icon = Icons.Filled.Lock,
                        iconAccent = CyanAccent,
                        label = "SIM-Lock / PIN",
                        value = listOfNotNull(mobile.simLockStatus, mobile.pinStatus)
                            .joinToString(" • ").ifBlank { "Нет данных" },
                        valueColor = TextPrimary
                    )
                    NetworkIconDetailRow(
                        icon = Icons.Filled.GridView,
                        iconAccent = PurpleAccent,
                        label = "MCC / MNC",
                        value = if (mobile.mcc != null && mobile.mnc != null) {
                            "${mobile.mcc} / ${mobile.mnc}"
                        } else {
                            "Нет данных"
                        },
                        valueColor = if (mobile.mcc != null) TextPrimary else TextSecondary,
                        monospace = mobile.mcc != null
                    )

                    mobile.networkMode?.let { KeyValueRow("Режим сети", it) }
                    mobile.roamingStatus?.let { KeyValueRow("Роуминг", it) }
                    mobile.serviceDomain?.let { KeyValueRow("Service Domain", it) }
                    mobile.sysMode?.let { KeyValueRow("SysMode", it) }
                    mobile.flyMode?.let { KeyValueRow("Авиарежим", if (it) "Включён" else "Выключен") }
                }
            }

            // 3. WAN IP, IPv6, Gateway, DNS Card (from DEX /api/monitoring/status)
            item {
                val unavailableText = if (isAuthenticated) "Не поддерживается" else "Требуется вход"
                InspectorCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            title = "WAN, IPv6 и DNS",
                            subtitle = "Параметры шлюза из /api/monitoring/status",
                            icon = Icons.Filled.Public,
                            accentColor = BlueAccent,
                            modifier = Modifier.weight(1f)
                        )
                        ProvenanceBadge(provenance = ProvenanceTag.CONFIRMED_IN_DEX)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = palette.borderSubtle)
                    Spacer(modifier = Modifier.height(6.dp))

                    val wanIp = mobile.wanIpAddress ?: monitoring.wanIpAddress
                    val wanIp6 = mobile.wanIpv6Address ?: monitoring.wanIpv6Address
                    val gw = mobile.defaultGateway ?: monitoring.defaultGateway
                    val pDns = mobile.primaryDns ?: monitoring.primaryDns
                    val sDns = mobile.secondaryDns ?: monitoring.secondaryDns
                    val dnsAll = mobile.dnsServers ?: monitoring.dnsServers
                    val accessType = mobile.wanAccessType ?: monitoring.wanAccessType

                    KeyValueRow("WAN IPv4", wanIp ?: unavailableText, monospaceValue = wanIp != null)
                    KeyValueRow("WAN IPv6", wanIp6 ?: unavailableText, monospaceValue = wanIp6 != null)
                    KeyValueRow("Шлюз по умолчанию", gw ?: unavailableText, monospaceValue = gw != null)
                    KeyValueRow(
                        "Primary DNS",
                        pDns ?: dnsAll ?: unavailableText,
                        monospaceValue = pDns != null || dnsAll != null
                    )
                    if (sDns != null) {
                        KeyValueRow("Secondary DNS", sDns, monospaceValue = true)
                    } else if (pDns != null && dnsAll != null && dnsAll != pDns) {
                        KeyValueRow("DNS-серверы", dnsAll, monospaceValue = true)
                    }
                    accessType?.let { KeyValueRow("Тип WAN-доступа", it) }
                }
            }

            // 4. Expandable LTE Signal Parameters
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
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Параметры LTE",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            ProvenanceBadge(
                                provenance = if (signal.available) {
                                    ProvenanceTag.CONFIRMED_ON_ROUTER
                                } else {
                                    ProvenanceTag.NOT_ESTABLISHED
                                }
                            )
                        }
                        Icon(
                            imageVector = if (lteExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (lteExpanded) "Свернуть" else "Развернуть",
                            tint = TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = lteExpanded) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            HorizontalDivider(color = palette.borderSubtle)
                            Spacer(modifier = Modifier.height(6.dp))

                            val unavailableText = if (isAuthenticated) "Не поддерживается" else "Требуется вход"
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
                                "TAC",
                                signal.tac ?: unavailableText,
                                monospaceValue = signal.tac != null
                            )
                            KeyValueRow(
                                "LAC",
                                signal.lac ?: unavailableText,
                                monospaceValue = signal.lac != null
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
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = signal.notConfirmedInDexNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // 5. Advisory Banner
            item {
                val infoMsg = buildNetworkAdvisoryMessage(mobile, signal, isAuthenticated)
                InspectorCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NextGenIconBadge(
                            icon = Icons.Filled.Info,
                            accentColor = CyanAccent,
                            size = 32.dp,
                            iconSize = 18.dp
                        )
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
            // Wi-Fi & Clients Sub-tab reusing shared Read-Only Next-Gen Wi-Fi cards
            item {
                WifiConfigurationDetailsCard(
                    wifi = snapshot.wifiInfo,
                    clientsCountFallback = monitoring.currentWifiUser,
                    isAuthenticated = isAuthenticated
                )
            }
            item {
                WifiSummaryHighlightsCard(
                    wifi = snapshot.wifiInfo,
                    clientsCountFallback = monitoring.currentWifiUser,
                    isAuthenticated = isAuthenticated
                )
            }
            item {
                WifiConnectedClientsCard(wifi = snapshot.wifiInfo)
            }
            item {
                InspectorCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NextGenIconBadge(
                            icon = Icons.Filled.Info,
                            accentColor = CyanAccent,
                            size = 32.dp,
                            iconSize = 18.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Только диагностика (Read-Only): изменение пароля, SSID и параметров Wi-Fi отключено.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkIconDetailRow(
    icon: ImageVector,
    iconAccent: Color,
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
        NextGenIconBadge(
            icon = icon,
            accentColor = iconAccent,
            size = 34.dp,
            iconSize = 18.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Text(
                text = value,
                style = if (monospace) MonoTextStyle.copy(fontWeight = FontWeight.SemiBold)
                else MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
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
        return "Выполните вход администратора, чтобы получить сведения об операторе, WAN IP и LTE-сигнале."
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
