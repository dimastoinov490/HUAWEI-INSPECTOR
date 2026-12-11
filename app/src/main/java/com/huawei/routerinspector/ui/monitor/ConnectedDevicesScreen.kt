package com.huawei.routerinspector.ui.monitor

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.monitor.ClientEntry
import com.huawei.routerinspector.monitor.ClientEvent
import com.huawei.routerinspector.monitor.ClientUpdate
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Connected devices.
 *
 * The list is the router answer, not a scan of the phone. An active Wi-Fi association is not a
 * DHCP lease: the screen names the source and shows the `Active`/`Status` value as it came.
 */
@Composable
fun ConnectedDevicesScreen(
    snapshot: DiagnosticSnapshot,
    update: ClientUpdate,
    events: List<ClientEvent>,
    onRefresh: () -> Unit,
    onClearEvents: () -> Unit,
    onBack: () -> Unit,
    onCopyMac: (String) -> Unit = {},
    onOpenWifi: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val wifi = snapshot.wifiInfo
    val activeClients = update.activeClients
    val knownClients = update.knownClients
    val unknownClients = update.unknownClients
    val lastUpdateMillis = update.lastUpdateMillis
    val invalidRows = update.invalidRows
    val sourceNote = update.sourceNote

    BackHandler { onBack() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("devices_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("devices_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = CyanAccent)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Подключённые устройства",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Список от роутера, история появления и исчезновения",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("devices_refresh_button")) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Обновить", tint = CyanAccent)
                }
                TextButton(onClick = onOpenWifi, modifier = Modifier.testTag("devices_open_wifi_button")) {
                    Text("Wi-Fi")
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeader(
                        title = "Источник данных",
                        icon = Icons.Filled.Devices,
                        subtitle = sourceNote
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    KeyValueRow("API клиентов", wifi.clientsApiStatus.labelRu)
                    KeyValueRow(
                        "Обновлено",
                        lastUpdateMillis?.let { formatDateTime(it) } ?: "нет данных"
                    )
                    KeyValueRow("Клиентов Wi-Fi", wifi.connectedClientsCount?.toString() ?: "Не подтверждено")
                    KeyValueRow("Активных (подтверждено)", activeClients.size.toString())
                    KeyValueRow("Состояние неизвестно", unknownClients.size.toString())
                    KeyValueRow("Известных устройств", knownClients.size.toString())
                    if (update.absentFromAnswer > 0) {
                        KeyValueRow("Нет в последнем ответе", update.absentFromAnswer.toString())
                    }
                    if (invalidRows > 0) {
                        KeyValueRow("Строк с ошибкой MAC", invalidRows.toString())
                    }
                    Text(
                        text = update.stateNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (update.answerUsable) TextSecondary else StatusWarning
                    )
                    Text(
                        text = "DHCP-аренда и активное Wi-Fi-подключение — разные вещи. " +
                            "Активным считается только устройство, чьё подключение подтверждено полем " +
                            "статуса или полным списком роутера.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "Активные клиенты",
                        icon = Icons.Filled.Devices,
                        subtitle = if (activeClients.isEmpty()) "Нет подтверждённых подключений" else null
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (activeClients.isEmpty()) {
                        Text(
                            text = when {
                                !update.answerUsable ->
                                    "Список клиентов не пришёл. Это не значит, что устройств нет."
                                wifi.clientsApiStatus.labelRu == "Подключено" || wifi.available ->
                                    "В ответе роутера нет ни одного подтверждённого подключения. " +
                                        "Пустой список и неизвестный статус выглядят одинаково, поэтому " +
                                        "приложение не пишет «0 устройств»."
                                else ->
                                    "Нужен вход в WebUI: список клиентов закрыт до авторизации."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        activeClients.forEachIndexed { index, client ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = palette.borderSubtle.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            ClientRow(client, active = true, onCopyMac = onCopyMac)
                        }
                    }
                }
            }
        }

        if (unknownClients.isNotEmpty()) {
            item {
                InspectorCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader(
                            title = "Состояние неизвестно",
                            icon = Icons.Filled.Devices,
                            subtitle = "Роутер не дал читаемого статуса",
                            accentColor = StatusWarning
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Эти устройства есть в ответе роутера, но их подключение не " +
                                "подтверждено. Приложение не считает их активными и не создаёт события.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        unknownClients.forEachIndexed { index, client ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = palette.borderSubtle.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            ClientRow(client, active = false, onCopyMac = onCopyMac)
                        }
                    }
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "Все известные устройства",
                        icon = Icons.Filled.Devices,
                        subtitle = "Включая те, что пропали из последнего ответа",
                        accentColor = PurpleAccent
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val inactive = knownClients.filter { it.active == false }
                    if (inactive.isEmpty()) {
                        Text(
                            text = "Отключённых устройств в локальной истории нет.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        inactive.forEachIndexed { index, client ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = palette.borderSubtle.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            ClientRow(client, active = false, onCopyMac = onCopyMac)
                        }
                    }
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            title = "История появлений",
                            icon = Icons.Filled.History,
                            subtitle = "Локально, до 200 событий",
                            accentColor = StatusWarning
                        )
                        if (events.isNotEmpty()) {
                            TextButton(
                                onClick = onClearEvents,
                                modifier = Modifier.testTag("devices_clear_events_button")
                            ) {
                                Text("Очистить", color = TextSecondary)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    if (events.isEmpty()) {
                        Text(
                            text = "Событий нет. Устройство без подтверждённого появления в список не попадает.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        events.takeLast(50).reversed().forEachIndexed { index, event ->
                            if (index > 0) {
                                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.5f))
                            }
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    text = "${formatDateTime(event.timestampMillis)} • ${event.type.labelRu}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${event.label} (${event.mac})",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            InspectorCard {
                Text(
                    text = "Приложение не сканирует сеть и не делает ARP-запросов. Все данные — " +
                        "это ответы роутера на уже выполняемый опрос.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ClientRow(
    client: ClientEntry,
    active: Boolean,
    onCopyMac: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = client.label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (client.connectionType != null) {
                Text(
                    text = client.connectionType,
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = client.mac,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = TextSecondary,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { onCopyMac(client.mac) },
                modifier = Modifier.testTag("devices_copy_mac_${client.mac}")
            ) {
                Text("Копировать MAC")
            }
        }
        Text(
            text = "IP: ${client.ipAddress ?: "неизвестен"} • Статус: ${client.statusText ?: "не указан"}",
            style = MaterialTheme.typography.bodySmall,
            color = if (active) TextSecondary else StatusWarning
        )
        Text(
            text = "Состояние: ${client.stateLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = when (client.state) {
                com.huawei.routerinspector.monitor.ClientState.ACTIVE -> StatusSuccess
                com.huawei.routerinspector.monitor.ClientState.INACTIVE -> StatusWarning
                else -> TextSecondary
            }
        )
        Text(
            text = "Первое появление: ${formatDateTime(client.firstSeenMillis)} • " +
                "Последнее: ${formatDateTime(client.lastSeenMillis)}",
            style = MaterialTheme.typography.labelSmall,
            color = if (active) StatusSuccess else TextSecondary
        )
    }
}

private fun formatDateTime(millis: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(millis))
