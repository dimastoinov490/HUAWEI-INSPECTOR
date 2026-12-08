package com.huawei.routerinspector.ui.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.SignalBarsIndicator
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.DataRow
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.HeroReadout
import com.huawei.routerinspector.ui.design.MetricTile
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.SegmentedTabs
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary

@Composable
fun NetworkScreen(
    snapshot: DiagnosticSnapshot,
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    actionInProgress: Boolean = false,
    onSetMobileDataEnabled: (Boolean) -> Unit = {},
    onSetNetworkMode: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val mobile = snapshot.mobileNetwork
    val signal = snapshot.radioSignal
    val monitoring = snapshot.monitoringStatus
    val wifi = snapshot.wifiInfo
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(
                eyebrow = "Сеть",
                title = mobile.operatorName ?: "Мобильная сеть",
                subtitle = listOfNotNull(mobile.networkType, mobile.connectionStatus).joinToString(" · ")
                    .ifBlank { "Данные мобильной сети ещё не получены" }
            )
        }

        item {
            SegmentedTabs(
                items = listOf("Мобильная сеть", "Wi-Fi"),
                selectedIndex = selectedSubTab,
                onSelect = onSelectSubTab,
                tags = listOf("network_tab_mobile", "network_tab_wifi")
            )
        }

        if (selectedSubTab == 0) {
            item {
                Panel(tone = if (signal.available && (mobile.signalBars ?: 0) > 0) Tone.SUCCESS else if (signal.available) Tone.WARNING else Tone.MUTED) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            HeroReadout(
                                value = signal.signalLevelText?.substringBefore(" /")
                                    ?: mobile.signalBars?.toString()
                                    ?: "—",
                                unit = (mobile.maxSignalBars ?: 5).let { "/ $it" }
                                    .takeIf { signal.signalLevelText != null || mobile.signalBars != null },
                                caption = when {
                                    signal.rsrpRaw != null -> "RSRP ${signal.rsrpRaw} · качество ${signal.mode ?: "—"}"
                                    signal.available -> "Уровень из /api/monitoring/status"
                                    else -> signal.unavailableReason ?: "Уровень сигнала недоступен"
                                },
                                tone = if (signal.available) Tone.SUCCESS else Tone.MUTED
                            )
                        }
                        val bars = mobile.signalBars ?: signal.signalLevelText?.substringBefore(" ")?.toIntOrNull()
                        val max = mobile.maxSignalBars ?: 5
                        if (bars != null) {
                            SignalBarsIndicator(
                                activeBars = bars.coerceIn(0, max),
                                totalBars = max,
                                activeColor = if (bars >= 3) StatusSuccess else com.huawei.routerinspector.ui.theme.StatusWarning,
                                barWidth = 7.dp,
                                maxHeight = 40.dp,
                                spacing = 5.dp
                            )
                        }
                    }
                    if (!signal.available && !isAuthenticated) {
                        Spacer(Modifier.height(8.dp))
                        Chip(text = "Войдите для расширенных параметров", tone = Tone.INFO)
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile(
                        label = "Тип сети",
                        value = mobile.networkType ?: "—",
                        hint = mobile.sysMode,
                        available = mobile.networkType != null,
                        accent = CyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Оператор",
                        value = mobile.operatorName ?: "—",
                        hint = listOfNotNull(mobile.mcc, mobile.mnc).joinToString("/").ifBlank { null },
                        available = mobile.operatorName != null,
                        accent = CyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                SectionTitle(text = "Радиопараметры", index = "01")
                Panel(tone = Tone.INFO) {
                    DataRow("RSRP", signal.rsrpRaw ?: signal.rsrpDbm?.let { "$it dBm" })
                    DottedDivider()
                    DataRow("RSRQ", signal.rsrqRaw ?: signal.rsrqDb?.let { "$it dB" })
                    DottedDivider()
                    DataRow("SINR", signal.sinrRaw ?: signal.sinrDb?.let { "$it dB" })
                    DottedDivider()
                    DataRow("RSSI", signal.rssiRaw ?: signal.rssiDbm?.let { "$it dBm" })
                    DottedDivider()
                    DataRow("Диапазон / канал", listOfNotNull(signal.lteBand, signal.channelNumber, signal.bandwidth).joinToString(" · ").ifBlank { null })
                    DottedDivider()
                    DataRow("Cell ID / PCI", listOfNotNull(signal.cellId, signal.pci).joinToString(" · ").ifBlank { null })
                    DottedDivider()
                    DataRow("TAC / LAC", listOfNotNull(signal.tac, signal.lac).joinToString(" · ").ifBlank { null })
                    DottedDivider()
                    DataRow("EARFCN", signal.earfcn)
                    if (!signal.available) {
                        Spacer(Modifier.height(10.dp))
                        Notice(
                            title = "Чего нет — того нет",
                            message = signal.unavailableReason
                                ?: "Прошивка не вернула RSRP/RSRQ/SINR. Эти поля не рассчитываются приложением.",
                            tone = Tone.WARNING
                        )
                    }
                }
            }

            item {
                SectionTitle(text = "Регистрация и SIM", index = "02")
                Panel(tone = Tone.NEUTRAL) {
                    DataRow("Состояние", mobile.connectionStatus)
                    DottedDivider()
                    DataRow("Регистрация", mobile.registrationState)
                    DottedDivider()
                    DataRow("Домен сервиса", mobile.serviceDomain)
                    DottedDivider()
                    DataRow("Режим сети", mobile.networkMode)
                    DottedDivider()
                    DataRow("SIM", mobile.simStatus)
                    DottedDivider()
                    DataRow("SIM-lock / PIN", listOfNotNull(mobile.simLockStatus, mobile.pinStatus).joinToString(" · ").ifBlank { null })
                    DottedDivider()
                    DataRow("Роуминг", mobile.roamingStatus)
                }
            }

            item {
                SectionTitle(text = "Управление мобильной сетью", index = "03")
                Panel(tone = Tone.INFO) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Мобильные данные", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Switch(
                            checked = mobile.mobileDataSwitch == true,
                            onCheckedChange = onSetMobileDataEnabled,
                            enabled = !actionInProgress && isAuthenticated,
                            colors = SwitchDefaults.colors(checkedTrackColor = CyanAccent)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Режим сети", color = TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    val allowedModes = mobile.accessList
                    val modeOptions = listOf(
                        "00" to "Авто (00)",
                        "03" to "Только 4G (03)",
                        "02" to "Только 3G (02)",
                        "01" to "Только 2G (01)"
                    ).filter { allowedModes.isEmpty() || allowedModes.contains(it.first) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        modeOptions.forEach { (code, label) ->
                            FilterChip(
                                selected = false,
                                onClick = { onSetNetworkMode(code) },
                                label = { Text(label, fontSize = 11.sp) },
                                enabled = !actionInProgress && isAuthenticated
                            )
                        }
                    }
                }
            }

            item {
                SectionTitle(text = "Профили APN", index = "04")
                Panel(tone = Tone.NEUTRAL) {
                    if (mobile.apnProfiles.isEmpty()) {
                        Text("Профили не получены", color = TextTertiary, fontSize = 12.sp)
                    } else {
                        mobile.apnProfiles.forEachIndexed { index, profile ->
                            Text(profile, color = TextPrimary, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace)
                            if (index != mobile.apnProfiles.lastIndex) Spacer(Modifier.height(4.dp))
                        }
                    }
                }
            }

            item {
                SectionTitle(text = "WAN и DNS", index = "05")
                Panel(tone = Tone.INFO) {
                    DataRow("WAN IPv4", mobile.wanIpAddress, mono = true)
                    DottedDivider()
                    DataRow("WAN IPv6", mobile.wanIpv6Address, mono = true)
                    DottedDivider()
                    DataRow("Шлюз", mobile.defaultGateway, mono = true)
                    DottedDivider()
                    DataRow(
                        "DNS",
                        mobile.dnsServers ?: listOfNotNull(mobile.primaryDns, mobile.secondaryDns)
                            .joinToString(", ").ifBlank { null },
                        mono = true
                    )
                    DottedDivider()
                    DataRow("Тип доступа", mobile.wanAccessType)
                }
            }

            item {
                Panel(tone = Tone.MUTED) {
                    Text(
                        text = "Источники: " + mobile.sourceNotes.joinToString(", ").ifBlank { "—" },
                        color = TextTertiary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 15.sp
                    )
                    if (monitoring.available) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "monitoring/status: signalIcon=${monitoring.signalIcon ?: "—"}, " +
                                "signalStrength=${monitoring.signalStrength ?: "—"}",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        } else {
            item {
                SectionTitle(text = "Параметры Wi-Fi", index = "01")
                Panel(tone = if (wifi.available) Tone.SUCCESS else Tone.MUTED) {
                    DataRow("SSID", wifi.ssid)
                    DottedDivider()
                    DataRow("Состояние", when (wifi.wifiEnabled) {
                        true -> "Включён"
                        false -> "Выключен"
                        null -> null
                    })
                    DottedDivider()
                    DataRow("Диапазон / канал", listOfNotNull(wifi.frequencyBand, wifi.channel, wifi.channelWidth).joinToString(" · ").ifBlank { null })
                    DottedDivider()
                    DataRow("Безопасность", wifi.securityMode)
                    DottedDivider()
                    DataRow(
                        "Клиенты",
                        wifi.connectedClientsCount?.let { count ->
                            wifi.totalWifiUserCapacity?.let { "из $it ($count)" } ?: count.toString()
                        }
                    )
                    if (!wifi.available) {
                        Spacer(Modifier.height(10.dp))
                        Notice(
                            title = "Wi-Fi данные недоступны",
                            message = wifi.unavailableReason ?: "Роутер не вернул параметры Wi-Fi.",
                            tone = if (isAuthenticated) Tone.WARNING else Tone.INFO
                        )
                    }
                }
            }

            if (wifi.clients.isNotEmpty()) {
                item {
                    SectionTitle(text = "Клиенты", index = "02")
                    Panel(tone = Tone.NEUTRAL) {
                        wifi.clients.forEachIndexed { index, client ->
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text(
                                    text = client.hostName ?: client.ipAddress ?: "Клиент ${index + 1}",
                                    color = com.huawei.routerinspector.ui.theme.TextPrimary,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = listOfNotNull(
                                        client.ipAddress,
                                        client.macAddress,
                                        client.connectionType,
                                        client.status
                                    ).joinToString(" · "),
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            if (index != wifi.clients.lastIndex) DottedDivider()
                        }
                    }
                }
            }

            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Chip(
                        text = when (wifi.clientsApiStatus.labelRu) {
                            "Доступен" -> "Список клиентов доступен"
                            "Не поддерживается" -> "Список клиентов не поддерживается"
                            "Требуется вход" -> "Нужен вход для списка клиентов"
                            else -> "Статус списка: ${wifi.clientsApiStatus.labelRu}"
                        },
                        tone = Tone.MUTED
                    )
                }
            }
        }
    }
}
