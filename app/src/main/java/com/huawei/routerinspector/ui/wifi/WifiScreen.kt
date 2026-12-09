package com.huawei.routerinspector.ui.wifi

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.SignalWifi4Bar
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.NeonWifiGlyph
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.PrimaryCta
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.SettingsRow
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary

@Composable
fun WifiScreen(
    snapshot: DiagnosticSnapshot,
    onBack: (() -> Unit)? = null,
    actionInProgress: Boolean = false,
    onSetWifiRadioEnabled: (Boolean) -> Unit = {},
    onTriggerWpsPbc: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val wifi = snapshot.wifiInfo
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    var showWpsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("wifi_screen_list")
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader(
            eyebrow = "Wi-Fi сеть",
            title = wifi.ssid ?: "Точка доступа",
            subtitle = "Точка доступа роутера, диапазон и подключённые клиенты",
            trailing = {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("wifi_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = CyanAccent)
                    }
                }
            }
        )

        // Neon hero icon.
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NeonWifiGlyph(size = 88.dp, enabled = wifi.wifiEnabled != false)
        }

        // Status row with switch.
        Panel(tone = if (wifi.wifiEnabled == true) Tone.SUCCESS else Tone.MUTED, contentPadding = 14) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (wifi.wifiEnabled) {
                            true -> "Включено"
                            false -> "Выключено"
                            null -> "Состояние не получено"
                        },
                        color = when (wifi.wifiEnabled) {
                            true -> StatusSuccess
                            false -> TextSecondary
                            null -> TextTertiary
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = wifi.frequencyBand ?: "Диапазон не определён",
                        color = TextTertiary,
                        fontSize = 11.sp
                    )
                }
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
        }

        if (!wifi.available) {
            Notice(
                title = if (isAuthenticated) "Wi-Fi интерфейсы не ответили" else "Требуется вход",
                message = wifi.unavailableReason ?: "Роутер не вернул параметры Wi-Fi.",
                tone = if (isAuthenticated) Tone.WARNING else Tone.INFO
            )
        }

        // Network name card.
        Panel(contentPadding = 14) {
            SettingsRow(
                icon = Icons.Filled.Wifi,
                title = "Имя сети",
                value = wifi.ssid ?: "—",
                onClick = null,
                tone = Tone.SUCCESS,
                showDivider = false
            )
        }

        // Connected devices tile.
        SectionTitle(text = "Подключённые устройства")
        Panel(contentPadding = 14, tone = Tone.INFO) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = wifi.connectedClientsCount?.toString() ?: "—",
                        color = TextPrimary,
                        fontSize = 30.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "устройства" +
                            (wifi.totalWifiUserCapacity?.let { " из $it" } ?: ""),
                        color = TextTertiary,
                        fontSize = 11.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Devices,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (wifi.clients.isEmpty()) {
            Panel(tone = Tone.MUTED, contentPadding = 14) {
                Text(
                    text = if (wifi.available) {
                        "Роутер не вернул список клиентов (статус API: ${wifi.clientsApiStatus.labelRu})."
                    } else {
                        "Список клиентов недоступен, пока не получены параметры Wi-Fi."
                    },
                    color = TextTertiary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        } else {
            wifi.clients.forEachIndexed { index, client ->
                Panel(tone = Tone.NEUTRAL, contentPadding = 14) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(BlueMuted, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (index + 1).toString(),
                                color = CyanAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = client.hostName ?: client.ipAddress ?: "Клиент ${index + 1}",
                                color = TextPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = client.macAddress ?: "MAC не указан",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (!client.status.isNullOrBlank()) {
                            Chip(
                                text = client.status,
                                tone = if (client.status.equals("online", true)) Tone.SUCCESS else Tone.MUTED
                            )
                        }
                    }
                    if (!client.ipAddress.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = listOfNotNull(
                                client.ipAddress,
                                client.connectionType,
                                client.associatedTimeSeconds?.let { "подключён ${it} с" }
                            ).joinToString(" · "),
                            color = TextTertiary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Wi-Fi settings accordion-style card.
        SectionTitle(text = "Параметры Wi-Fi", index = "01")
        Panel(contentPadding = 12) {
            SettingsRow(
                icon = Icons.Filled.Lock,
                title = "Безопасность",
                value = wifi.securityMode ?: "—",
                tone = Tone.INFO
            )
            SettingsRow(
                icon = Icons.Filled.SignalWifi4Bar,
                title = "Канал",
                value = listOfNotNull(wifi.channel, wifi.channelWidth).joinToString(" · ").ifBlank { "—" },
                tone = Tone.NEUTRAL
            )
            SettingsRow(
                icon = Icons.Filled.Podcasts,
                title = "Диапазон",
                value = wifi.frequencyBand ?: "—",
                tone = Tone.SUCCESS
            )
            SettingsRow(
                icon = Icons.Filled.WifiTethering,
                title = "Гостевой Wi-Fi",
                value = when (wifi.guestWifiEnabled) {
                    true -> "Включён"
                    false -> "Выключен"
                    null -> "—"
                },
                tone = Tone.WARNING
            )
            SettingsRow(
                icon = Icons.Filled.Router,
                title = "WPS",
                value = when (wifi.wpsEnabled) {
                    true -> "Включён"
                    false -> "Выключен"
                    null -> "—"
                },
                tone = Tone.INFO
            )
            SettingsRow(
                icon = Icons.Filled.SettingsInputAntenna,
                title = "MAC-фильтр",
                value = wifi.macFilterMode ?: "—",
                tone = Tone.MUTED,
                showDivider = false
            )
        }

        SectionTitle(text = "Гостевой Wi-Fi и MAC-фильтр", index = "02")
        Panel(tone = Tone.NEUTRAL) {
            Text("Гостевая сеть", color = TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                text = listOfNotNull(
                    wifi.guestWifiSsid,
                    wifi.guestWifiDurationMinutes?.let { "$it мин" }
                ).joinToString(" · ").ifBlank { "Данные не получены" },
                color = TextPrimary,
                fontSize = 12.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.height(12.dp))
            Text("MAC-фильтр", color = TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            if (wifi.macFilterList.isEmpty()) {
                Text("Список пуст", color = TextTertiary, fontSize = 12.sp)
            } else {
                wifi.macFilterList.forEach { mac ->
                    Text(mac, color = TextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        PrimaryCta(
            label = if (actionInProgress) "Выполняется…" else "Запустить WPS PBC",
            onClick = { showWpsDialog = true },
            enabled = !actionInProgress && isAuthenticated
        )

        Panel(tone = Tone.MUTED, contentPadding = 14) {
            Text(
                text = "Все значения получены из ответов роутера. Поле без ответа показано как «—».",
                color = TextTertiary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    }

    if (showWpsDialog) {
        AlertDialog(
            onDismissRequest = { showWpsDialog = false },
            title = { Text("Запустить WPS PBC?") },
            text = { Text("Роутер перейдёт в режим поиска устройства по кнопке WPS на 2 минуты.") },
            confirmButton = {
                TextButton(onClick = {
                    showWpsDialog = false
                    onTriggerWpsPbc()
                }) { Text("Запустить") }
            },
            dismissButton = {
                TextButton(onClick = { showWpsDialog = false }) { Text("Отмена") }
            }
        )
    }
}
