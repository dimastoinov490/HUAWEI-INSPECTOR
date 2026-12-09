package com.huawei.routerinspector.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.huawei.routerinspector.ui.components.HuaweiRouterHeroCanvas
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.MetricTile
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.PrimaryCta
import com.huawei.routerinspector.ui.design.QuickTile
import com.huawei.routerinspector.ui.design.SecondaryCta
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.SettingsRow
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.design.toneColor
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.StatusSuccess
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
    val statusTitle = when (snapshot.connectionState) {
        ConnectionState.CONNECTED -> "Подключено"
        ConnectionState.PARTIAL -> "Частичное подключение"
        ConnectionState.UNREACHABLE -> "Нет связи"
        ConnectionState.PROBING -> "Проверка…"
        ConnectionState.IDLE -> "Ожидание"
    }
    val statusCaption = when (snapshot.connectionState) {
        ConnectionState.CONNECTED -> "Работает стабильно"
        ConnectionState.PARTIAL -> "Часть API недоступна"
        ConnectionState.UNREACHABLE -> "Проверьте адрес роутера"
        ConnectionState.PROBING -> "Идёт опрос роутера"
        ConnectionState.IDLE -> "Запустите диагностику"
    }

    val modelName = device.model.value?.takeIf { it.isNotBlank() } ?: "Модель не определена"
    val barsValue = mobile.signalBars ?: signal.signalLevelText?.substringBefore(" ")?.toIntOrNull()
    val maxBars = mobile.maxSignalBars ?: 5

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Huawei Router Inspector",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${snapshot.targetHost} · ${snapshot.protocolMode.labelRu}",
                        color = TextTertiary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CyanAccent.copy(alpha = 0.10f))
                        .border(1.dp, CyanAccent.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenLogin)
                        .testTag("overview_login_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = if (isAuthenticated) "Профиль" else "Войти",
                        tint = if (isAuthenticated) StatusSuccess else CyanAccent,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HuaweiRouterHeroCanvas(
                    connectionState = snapshot.connectionState,
                    isAuthenticated = isAuthenticated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(118.dp)
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(toneColor(connectionTone).copy(alpha = 0.12f))
                        .border(1.dp, toneColor(connectionTone).copy(alpha = 0.35f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = toneColor(connectionTone),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(statusTitle, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        Text(statusCaption, color = TextSecondary, fontSize = 10.sp)
                    }
                }
                if (barsValue != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Сигнал: $barsValue / $maxBars",
                        color = TextTertiary,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        item {
            Panel(contentPadding = 12) {
                SettingsRow(
                    icon = Icons.Filled.DeveloperBoard,
                    title = "Модель",
                    value = modelName,
                    tone = Tone.INFO
                )
                SettingsRow(
                    icon = Icons.Filled.SimCard,
                    title = "Прошивка",
                    value = device.firmwareVersion.value ?: "—",
                    tone = Tone.NEUTRAL,
                    showDivider = false
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Мобильная сеть",
                    value = mobile.networkType ?: "—",
                    hint = mobile.connectionStatus,
                    available = mobile.networkType != null,
                    accent = CyanAccent,
                    icon = Icons.Filled.SignalCellularAlt,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Оператор",
                    value = mobile.operatorName ?: "—",
                    hint = listOfNotNull(mobile.mcc, mobile.mnc).joinToString("/").ifBlank { null },
                    available = mobile.operatorName != null,
                    accent = toneColor(Tone.INFO),
                    icon = Icons.Filled.SimCard,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Загрузка",
                    value = NetworkUtils.formatBytes(traffic.totalDownloadBytes),
                    hint = "Входящий трафик",
                    available = traffic.totalDownloadBytes != null,
                    accent = BlueAccent,
                    icon = Icons.Filled.ArrowDownward,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Отдача",
                    value = NetworkUtils.formatBytes(traffic.totalUploadBytes),
                    hint = "Исходящий трафик",
                    available = traffic.totalUploadBytes != null,
                    accent = toneColor(Tone.WARNING),
                    icon = Icons.Filled.ArrowUpward,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickTile(
                    label = "Wi-Fi",
                    onClick = onOpenWifi,
                    icon = Icons.Filled.Wifi,
                    tone = Tone.SUCCESS,
                    modifier = Modifier.weight(1f).testTag("quick_tile_wifi")
                )
                QuickTile(
                    label = "Статистика",
                    onClick = onOpenTraffic,
                    icon = Icons.Filled.BarChart,
                    tone = Tone.WARNING,
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    label = "Диагностика",
                    onClick = onOpenDiagnostics,
                    icon = Icons.Filled.MonitorHeart,
                    tone = Tone.NEUTRAL,
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    label = "Настройки",
                    onClick = onOpenSettings,
                    icon = Icons.Filled.Settings,
                    tone = Tone.INFO,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            var showRebootDialog by remember { mutableStateOf(false) }
            SectionTitle(text = "Быстрое управление", index = "01")
            Panel(contentPadding = 14) {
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
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = BlueAccent,
                            checkedThumbColor = TextPrimary
                        )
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
                        enabled = !actionInProgress && isAuthenticated,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = BlueAccent,
                            checkedThumbColor = TextPrimary
                        )
                    )
                }
                Spacer(Modifier.height(12.dp))
                PrimaryCta(
                    label = if (probing) "Опрос…" else "Управление сетью",
                    onClick = onOpenNetworkMobile,
                    enabled = !probing,
                    modifier = Modifier.testTag("dashboard_open_network_button")
                )
                Spacer(Modifier.height(10.dp))
                SecondaryCta(
                    label = if (actionInProgress) "Выполняется…" else "Перезагрузить роутер",
                    onClick = { showRebootDialog = true },
                    enabled = !actionInProgress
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

        item {
            Panel(contentPadding = 14, tone = connectionTone) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Проверка подключения",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = snapshot.summaryMessage,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Chip(
                        text = if (isAuthenticated) "Сессия активна" else "Гостевой режим",
                        tone = if (isAuthenticated) Tone.SUCCESS else Tone.MUTED,
                        solid = true
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Обновлено: ${NetworkUtils.formatTimestamp(snapshot.timestampMillis)}",
                    color = TextTertiary,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.height(12.dp))
                PrimaryCta(
                    label = if (probing) "Проверка…" else "Проверить снова",
                    onClick = onRefresh,
                    enabled = !probing,
                    modifier = Modifier.testTag("dashboard_refresh_button")
                )
            }
        }

        if (isAuthenticated) {
            item {
                Chip(
                    text = "Данные авторизованы · ${session.username ?: "admin"}",
                    tone = Tone.SUCCESS,
                    solid = true
                )
            }
        }

        val smsText = snapshot.deviceInfo.extraAttributes["SMS"]
        val wifiConnStatus = mobile.wifiConnectionStatus ?: snapshot.monitoringStatus.wifiConnectionStatus
        if (smsText != null || (wifiConnStatus != null && wifiConnStatus.isNotBlank())) {
            item {
                Panel(tone = Tone.NEUTRAL, contentPadding = 14) {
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
                SecondaryCta(label = "Открыть диагностику", onClick = onOpenDiagnostics)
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
                PrimaryCta(
                    label = if (isAuthenticated) "Открыть исследование" else "Войти и исследовать",
                    onClick = onOpenResearch,
                    modifier = Modifier.testTag("open_research_button")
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

        item {
            Panel(tone = Tone.MUTED, contentPadding = 14) {
                Text(
                    text = "Все значения получены из ответов роутера. Поле без ответа показано как «—».",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Модель: $modelName · ${snapshot.connectionState.labelRu}",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
