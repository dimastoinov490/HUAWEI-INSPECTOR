package com.huawei.routerinspector.ui.wifi

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.DataRow
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.MetricTile
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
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
    val wifi = snapshot.wifiInfo
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED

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

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = "Состояние",
                value = when (wifi.wifiEnabled) {
                    true -> "Вкл"
                    false -> "Выкл"
                    null -> "—"
                },
                hint = wifi.frequencyBand,
                available = wifi.wifiEnabled != null,
                accent = CyanAccent,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Клиенты",
                value = wifi.connectedClientsCount?.toString() ?: "—",
                hint = wifi.totalWifiUserCapacity?.let { "из $it" },
                available = wifi.connectedClientsCount != null,
                accent = CyanAccent,
                modifier = Modifier.weight(1f)
            )
        }

        if (!wifi.available) {
            Notice(
                title = if (isAuthenticated) "Wi-Fi интерфейсы не ответили" else "Требуется вход",
                message = wifi.unavailableReason ?: "Роутер не вернул параметры Wi-Fi.",
                tone = if (isAuthenticated) Tone.WARNING else Tone.INFO
            )
        }

        SectionTitle(text = "Параметры Wi-Fi", index = "01")
        Panel(tone = Tone.INFO) {
            DataRow("SSID", wifi.ssid)
            DottedDivider()
            DataRow("Диапазон", wifi.frequencyBand)
            DottedDivider()
            DataRow("Канал", wifi.channel)
            DottedDivider()
            DataRow("Ширина канала", wifi.channelWidth)
            DottedDivider()
            DataRow("Безопасность", wifi.securityMode)
            DottedDivider()
            DataRow("Состояние", when (wifi.wifiEnabled) {
                true -> "Включён"
                false -> "Выключен"
                null -> null
            })
        }

        SectionTitle(text = "Управление Wi-Fi", index = "02")
        Panel(tone = Tone.INFO) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Wi-Fi радио", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Switch(
                    checked = wifi.wifiEnabled == true,
                    onCheckedChange = onSetWifiRadioEnabled,
                    enabled = !actionInProgress && isAuthenticated,
                    colors = SwitchDefaults.colors(checkedTrackColor = CyanAccent)
                )
            }
        }

        SectionTitle(text = "Гостевой Wi-Fi", index = "03")
        Panel(tone = Tone.NEUTRAL) {
            DataRow("SSID", wifi.guestWifiSsid)
            DottedDivider()
            DataRow("Состояние", when (wifi.guestWifiEnabled) {
                true -> "Включён"
                false -> "Выключен"
                null -> null
            })
            DottedDivider()
            DataRow("Время действия", wifi.guestWifiDurationMinutes?.let { "$it мин" })
        }

        SectionTitle(text = "WPS", index = "04")
        Panel(tone = Tone.NEUTRAL) {
            DataRow("Статус WPS", when (wifi.wpsEnabled) {
                true -> "Включён"
                false -> "Выключен"
                null -> null
            })
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.Button(
                onClick = onTriggerWpsPbc,
                enabled = !actionInProgress && isAuthenticated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (actionInProgress) "Выполняется…" else "Запустить WPS PBC")
            }
        }

        SectionTitle(text = "MAC-фильтр", index = "05")
        Panel(tone = Tone.NEUTRAL) {
            DataRow("Режим", wifi.macFilterMode)
            if (wifi.macFilterList.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                wifi.macFilterList.forEach { mac ->
                    Text(mac, color = TextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            } else {
                Spacer(Modifier.height(6.dp))
                Text("Список пуст", color = TextTertiary, fontSize = 12.sp)
            }
        }

        if (wifi.clients.isEmpty()) {
            Panel(tone = Tone.MUTED) {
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
            SectionTitle(text = "Подключённые клиенты (${wifi.clients.size})", index = "02")
            wifi.clients.forEachIndexed { index, client ->
                Panel(tone = Tone.NEUTRAL, contentPadding = 14) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height(26.dp)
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
    }
}
