package com.huawei.routerinspector.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.SignalBarsIndicator
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.HeroReadout
import com.huawei.routerinspector.ui.design.MetricTile
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.QuickTile
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.design.toneColor
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

/**
 * Overview screen ("Signal Deck").
 * Shows only telemetry that the repository actually received; missing values stay explicit.
 */
@Composable
fun DashboardScreen(
    snapshot: DiagnosticSnapshot,
    actionInProgress: Boolean = false,
    onRefresh: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNetworkMobile: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenTraffic: () -> Unit,
    onOpenDevice: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenResearch: () -> Unit,
    onSetMobileDataEnabled: (Boolean) -> Unit = {},
    onSetWifiRadioEnabled: (Boolean) -> Unit = {},
    onRebootRouter: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val device = snapshot.deviceInfo
    val mobile = snapshot.mobileNetwork
    val signal = snapshot.radioSignal
    val wifi = snapshot.wifiInfo
    val traffic = snapshot.trafficStats
    val session = snapshot.sessionInfo

    val isAuthenticated = session.state == AuthSessionState.AUTHENTICATED
    val probing = snapshot.connectionState == ConnectionState.PROBING
    val connectionTone = when (snapshot.connectionState) {
        ConnectionState.CONNECTED -> Tone.SUCCESS
        ConnectionState.PARTIAL -> Tone.WARNING
        ConnectionState.UNREACHABLE -> Tone.ERROR
        ConnectionState.PROBING -> Tone.INFO
        ConnectionState.IDLE -> Tone.MUTED
    }

    val modelName = device.model.value?.takeIf { it.isNotBlank() } ?: "Модель не определена"
    val signalBars = signal.signalLevelText
        ?: mobile.signalBars?.let { bars -> "$bars / ${mobile.maxSignalBars ?: 5}" }
    val barsValue = mobile.signalBars ?: signal.signalLevelText?.substringBefore(" ")?.toIntOrNull()
    val maxBars = mobile.maxSignalBars ?: 5

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen_list"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(
                eyebrow = "Huawei Router Inspector",
                title = modelName,
                subtitle = "${snapshot.targetHost} · ${snapshot.protocolMode.labelRu} · ${snapshot.connectionState.labelRu}",
                trailing = {
                    TextButton(
                        onClick = onOpenLogin,
                        modifier = Modifier.testTag("overview_login_button")
                    ) {
                        Text(
                            text = if (isAuthenticated) "Профиль" else "Войти",
                            color = CyanAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            )
        }

        item {
            Panel(tone = connectionTone) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = snapshot.summaryMessage,
                            color = TextPrimary,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip(
                                text = if (isAuthenticated) "Сессия активна" else "Гостевой режим",
                                tone = if (isAuthenticated) Tone.SUCCESS else Tone.MUTED,
                                solid = true
                            )
                            if (snapshot.connectionState != ConnectionState.IDLE) {
                                Chip(text = snapshot.connectionState.labelRu, tone = connectionTone)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryAction(
                        label = if (probing) "Опрос…" else "Обновить",
                        enabled = !probing,
                        onClick = onRefresh,
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryAction(
                        label = "Настройки",
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Обновлено: ${NetworkUtils.formatTimestamp(snapshot.timestampMillis)}",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        item {
            Panel(tone = if (signal.available) Tone.SUCCESS else Tone.MUTED) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        HeroReadout(
                            value = signalBars?.substringBefore(" /") ?: "—",
                            unit = if (signalBars != null) "/ ${maxBars}" else null,
                            caption = when {
                                signal.available && signal.rsrpRaw != null -> "RSRP ${signal.rsrpRaw}"
                                signal.available -> "Уровень сигнала из /api/monitoring/status"
                                else -> signal.unavailableReason ?: "Данные сигнала недоступны"
                            },
                            tone = if (signal.available) Tone.SUCCESS else Tone.MUTED
                        )
                    }
                    if (barsValue != null) {
                        SignalBarsIndicator(
                            activeBars = barsValue.coerceIn(0, maxBars),
                            totalBars = maxBars,
                            activeColor = if (barsValue >= 3) StatusSuccess else StatusWarning,
                            barWidth = 6.dp,
                            maxHeight = 34.dp,
                            spacing = 5.dp
                        )
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Сеть",
                    value = mobile.networkType ?: "—",
                    hint = mobile.operatorName,
                    available = mobile.networkType != null,
                    accent = CyanAccent,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Оператор",
                    value = mobile.operatorName ?: "—",
                    hint = mobile.registrationState,
                    available = mobile.operatorName != null,
                    accent = toneColor(Tone.INFO),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Wi-Fi клиенты",
                    value = wifi.connectedClientsCount?.toString() ?: "—",
                    hint = wifi.totalWifiUserCapacity?.let { "из $it" } ?: wifi.ssid,
                    available = wifi.connectedClientsCount != null,
                    accent = toneColor(Tone.SUCCESS),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Трафик сессии",
                    value = NetworkUtils.formatBytes(traffic.totalDownloadBytes),
                    hint = "↑ ${NetworkUtils.formatBytes(traffic.totalUploadBytes)}",
                    available = traffic.totalDownloadBytes != null,
                    accent = toneColor(Tone.WARNING),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (isAuthenticated) {
            item {
                var showRebootDialog by remember { mutableStateOf(false) }
                SectionTitle(text = "Быстрое управление", index = "01")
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
                            enabled = !actionInProgress,
                            colors = SwitchDefaults.colors(checkedTrackColor = CyanAccent)
                        )
                    }
                    DottedDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Wi-Fi", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Switch(
                            checked = wifi.wifiEnabled == true,
                            onCheckedChange = onSetWifiRadioEnabled,
                            enabled = !actionInProgress,
                            colors = SwitchDefaults.colors(checkedTrackColor = CyanAccent)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    SecondaryAction(
                        label = if (actionInProgress) "Выполняется…" else "Перезагрузить роутер",
                        onClick = { showRebootDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (showRebootDialog) {
                    AlertDialog(
                        onDismissRequest = { showRebootDialog = false },
                        title = { Text("Перезагрузить роутер?") },
                        text = { Text("Роутер будет перезагружен. Соединение временно прервётся.") },
                        confirmButton = {
                            TextButton(onClick = {
                                showRebootDialog = false
                                onRebootRouter()
                            }) { Text("Перезагрузить") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showRebootDialog = false }) { Text("Отмена") }
                        }
                    )
                }
            }
        }

        item {
            SectionTitle(text = "Быстрый доступ", index = "01")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile(
                    label = "Wi-Fi",
                    caption = wifi.ssid ?: "Параметры сети",
                    onClick = onOpenWifi,
                    modifier = Modifier.weight(1f).testTag("quick_tile_wifi"),
                    tone = Tone.SUCCESS
                )
                QuickTile(
                    label = "LTE",
                    caption = mobile.networkType ?: "Мобильная сеть",
                    onClick = onOpenNetworkMobile,
                    modifier = Modifier.weight(1f),
                    tone = Tone.INFO
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile(
                    label = "Трафик",
                    caption = "Счётчики и дни",
                    onClick = onOpenTraffic,
                    modifier = Modifier.weight(1f),
                    tone = Tone.WARNING
                )
                QuickTile(
                    label = "Устройство",
                    caption = device.firmwareVersion.value ?: "Сведения",
                    onClick = onOpenDevice,
                    modifier = Modifier.weight(1f),
                    tone = Tone.NEUTRAL
                )
            }
        }

        val smsText = snapshot.deviceInfo.extraAttributes["SMS"]
        val wifiConnStatus = mobile.wifiConnectionStatus ?: snapshot.monitoringStatus.wifiConnectionStatus
        if (smsText != null || (wifiConnStatus != null && wifiConnStatus.isNotBlank())) {
            item {
                Panel(tone = Tone.NEUTRAL) {
                    SectionTitle(text = "Дополнительно")
                    if (smsText != null) {
                        Text(text = "SMS: $smsText", color = TextSecondary, fontSize = 12.5.sp)
                    }
                    if (wifiConnStatus != null && wifiConnStatus.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(text = "Wi-Fi репитер: $wifiConnStatus", color = TextSecondary, fontSize = 12.5.sp)
                    }
                }
            }
        }

        if (snapshot.diagnosticErrors.isNotEmpty()) {
            item {
                SectionTitle(text = "Требует внимания", index = "02")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.diagnosticErrors.take(3).forEach { error ->
                        Notice(
                            title = error.title,
                            message = error.explanation,
                            tone = Tone.WARNING
                        )
                    }
                }
            }
        }

        item {
            Panel(tone = Tone.NEUTRAL) {
                SectionTitle(text = "Диагностика подключения")
                Text(
                    text = if (snapshot.diagnosticSteps.isEmpty()) {
                        "Запустите диагностику, чтобы проверить 13 шагов подключения, авторизации и API."
                    } else {
                        "Выполнено шагов: ${snapshot.diagnosticSteps.count { it.status.labelRu == "OK" }} из ${snapshot.diagnosticSteps.size}. " +
                            "Ошибки: ${snapshot.diagnosticSteps.count { it.status.labelRu == "Ошибка" }}."
                    },
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(12.dp))
                SecondaryAction(
                    label = "Открыть диагностику",
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            Panel(tone = if (isAuthenticated) Tone.INFO else Tone.MUTED) {
                SectionTitle(text = "Полное исследование роутера")
                Text(
                    text = if (isAuthenticated) {
                        "Авторизованный обход WebUI: страницы, подменю, HTML, JavaScript и API. " +
                            "Только чтение, с отчётами JSON и TXT."
                    } else {
                        "Сканирование использует вашу сессию в приложении. Сначала войдите в роутер — " +
                            "отдельный пароль сканер не запрашивает."
                    },
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(12.dp))
                SecondaryAction(
                    label = if (isAuthenticated) "Открыть исследование" else "Войти и исследовать",
                    onClick = onOpenResearch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_research_button")
                )
            }
        }

        item {
            Panel(tone = Tone.MUTED) {
                SectionTitle(text = "Возможности прошивки")
                if (snapshot.capabilityMatrix.isEmpty()) {
                    Text(
                        text = "Матрица возможностей появится после первого опроса роутера.",
                        color = TextTertiary,
                        fontSize = 12.sp
                    )
                } else {
                    snapshot.capabilityMatrix.forEachIndexed { index, entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.groupName,
                                color = TextSecondary,
                                fontSize = 12.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Chip(
                                text = entry.status.labelRu,
                                tone = when (entry.status.labelRu) {
                                    "Доступен" -> Tone.SUCCESS
                                    "Не поддерживается" -> Tone.MUTED
                                    "Требуется вход" -> Tone.INFO
                                    else -> Tone.WARNING
                                }
                            )
                        }
                        if (index != snapshot.capabilityMatrix.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(palette.borderSubtle.copy(alpha = 0.35f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryAction(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .background(
                if (enabled) {
                    Brush.horizontalGradient(listOf(StatusSuccess.copy(alpha = 0.9f), CyanAccent.copy(alpha = 0.7f)))
                } else {
                    Brush.horizontalGradient(listOf(TextTertiary.copy(alpha = 0.25f), TextTertiary.copy(alpha = 0.15f)))
                }
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) com.huawei.routerinspector.ui.theme.PrimaryBackground else TextTertiary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SecondaryAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    Box(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .background(palette.secondarySurface.copy(alpha = 0.7f))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
