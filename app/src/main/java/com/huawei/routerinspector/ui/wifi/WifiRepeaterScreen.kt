package com.huawei.routerinspector.ui.wifi

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.data.repository.WifiRepeaterNetwork
import com.huawei.routerinspector.hilink.ApiEvidenceBook
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.TileShape
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@Composable
fun WifiRepeaterScreen(
    snapshot: DiagnosticSnapshot,
    controlState: RouterControlState,
    onLoadStatus: () -> Unit,
    onScanNetworks: () -> Unit,
    onConnectNetwork: (ssid: String, mac: String?, securityMode: String?, password: String?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    var selectedNetwork by remember { mutableStateOf<WifiRepeaterNetwork?>(null) }
    var selectedIsSaved by remember { mutableStateOf(false) }
    var passwordInput by remember { mutableStateOf("") }
    var deleteInfoNetwork by remember { mutableStateOf<WifiRepeaterNetwork?>(null) }

    BackHandler { onBack() }

    LaunchedEffect(isAuthenticated) {
        if (isAuthenticated) onLoadStatus()
    }

    deleteInfoNetwork?.let { net ->
        AlertDialog(
            onDismissRequest = { deleteInfoNetwork = null },
            containerColor = palette.cardSurface,
            title = {
                Text(
                    text = "Удаление профиля ${net.ssid}",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Команда удаления профиля для E5576-322 не подтверждена. Приложение не отправляет " +
                        "неподтверждённый запрос. Удалите профиль в WebUI роутера.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { deleteInfoNetwork = null }) {
                    Text("Понятно", color = CyanAccent)
                }
            },
            modifier = Modifier.testTag("repeater_delete_info_dialog")
        )
    }

    selectedNetwork?.let { net ->
        AlertDialog(
            onDismissRequest = { selectedNetwork = null },
            containerColor = palette.cardSurface,
            title = {
                Text(
                    text = "Подключиться к ${net.ssid}",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Безопасность: ${net.securityMode ?: "не определена"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (selectedIsSaved) {
                        Text(
                            text = "Сохранённый профиль. Пустое поле оставит текущий пароль.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "Статус: ${ApiEvidenceBook.wifiAddProfile.display} и ${ApiEvidenceBook.wifiDial.display}. " +
                            "Метод и тело запроса не подтверждены исходниками или WebUI. Запрос уйдёт на роутер " +
                            "только после нажатия кнопки ниже.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusWarning,
                        modifier = Modifier.testTag("repeater_connect_evidence_text")
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Пароль Wi-Fi (пусто, если открытая)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repeater_connect_password_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConnectNetwork(net.ssid, net.mac, net.securityMode, passwordInput.takeIf { it.isNotBlank() })
                        selectedNetwork = null
                        selectedIsSaved = false
                        passwordInput = ""
                    },
                    enabled = !controlState.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                    modifier = Modifier.testTag("repeater_connect_confirm_button")
                ) {
                    Text("Отправить неподтверждённую команду")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    selectedNetwork = null
                    selectedIsSaved = false
                }) {
                    Text("Отмена", color = CyanAccent)
                }
            },
            modifier = Modifier.testTag("repeater_connect_dialog")
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("wifi_repeater_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("repeater_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = TextPrimary)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "Wi-Fi репитер",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Подключение к внешней сети Wi-Fi",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                NextGenIconBadge(icon = Icons.Filled.Router, accentColor = CyanAccent, size = 42.dp, iconSize = 22.dp)
            }
        }

        // Evidence: what is proven and what is only a hypothesis.
        item {
            InspectorCard {
                SectionHeader(
                    title = "Достоверность команд",
                    subtitle = "Исходники, WebUI и ответы роутера",
                    icon = Icons.Filled.Radar,
                    accentColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = ApiEvidenceBook.repeaterSummary(),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.testTag("repeater_evidence_text")
                )
            }
        }

        // Repeater Status
        item {
            val status = controlState.repeaterStatus
            InspectorCard(highlighted = status?.connected == true) {
                SectionHeader(
                    title = "Статус расширителя",
                    subtitle = "Данные /api/wlan/station-information",
                    icon = Icons.Filled.Wifi,
                    accentColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(8.dp))
                if (!isAuthenticated) {
                    Text("Выполните вход администратора для управления Wi-Fi репитером.", color = TextSecondary)
                } else if (status == null) {
                    Text(
                        text = controlState.repeaterMessage ?: "Статус репитера не получен или не поддерживается.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    KeyValueRow(
                        label = "Состояние",
                        value = if (status.connected) "Подключён" else "Отключён",
                        valueColor = if (status.connected) StatusSuccess else TextSecondary
                    )
                    status.ssid?.let { KeyValueRow("Внешняя сеть (SSID)", it) }
                    status.bssid?.let { KeyValueRow("BSSID", it, monospaceValue = true) }
                    status.signalQuality?.let { KeyValueRow("Сигнал", it, monospaceValue = true) }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onScanNetworks,
                    enabled = isAuthenticated && !controlState.isScanningRepeater && !controlState.isBusy,
                    shape = TileShape,
                    colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("scan_repeater_button")
                ) {
                    if (controlState.isScanningRepeater) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = TextPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Поиск сетей Wi-Fi…")
                    } else {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Сканировать сети Wi-Fi")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onLoadStatus,
                    enabled = isAuthenticated && !controlState.isBusy && !controlState.isScanningRepeater,
                    shape = TileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("repeater_refresh_button")
                ) {
                    Text("Обновить статус и профили", color = CyanAccent)
                }
                controlState.repeaterMessage?.let { message ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Scan Results
        if (isAuthenticated && !controlState.isScanningRepeater && controlState.repeaterScanResults.isEmpty()) {
            item {
                InspectorCard {
                    Text(
                        text = controlState.repeaterMessage
                            ?: "Нажмите «Сканировать сети Wi-Fi». Приложение запустит wlan/wifiscan и прочитает wlan/wifiscanresult.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.testTag("repeater_scan_empty_text")
                    )
                }
            }
        }
        if (controlState.repeaterScanResults.isNotEmpty()) {
            item {
                InspectorCard {
                    SectionHeader(
                        title = "Найденные сети (${controlState.repeaterScanResults.size})",
                        subtitle = "Нажмите на сеть для подключения",
                        icon = Icons.Filled.Radar,
                        accentColor = PurpleAccent
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    controlState.repeaterScanResults.forEachIndexed { idx, net ->
                        if (idx > 0) Spacer(modifier = Modifier.height(8.dp))
                        RepeaterNetworkRow(
                            network = net,
                            onClick = {
                                passwordInput = ""
                                selectedIsSaved = false
                                selectedNetwork = net
                            }
                        )
                    }
                }
            }
        }

        // Saved Profiles
        if (controlState.repeaterSavedProfiles.isNotEmpty()) {
            item {
                InspectorCard {
                    SectionHeader(
                        title = "Сохранённые профили",
                        subtitle = "Список /api/wlan/wifiprofile · ${ApiEvidenceBook.wifiProfile.level.code}",
                        icon = Icons.Filled.Lock,
                        accentColor = CyanAccent
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    controlState.repeaterSavedProfiles.forEachIndexed { idx, net ->
                        if (idx > 0) Spacer(modifier = Modifier.height(8.dp))
                        RepeaterNetworkRow(
                            network = net,
                            savedProfile = true,
                            onClick = {
                                passwordInput = ""
                                selectedIsSaved = true
                                selectedNetwork = net
                            },
                            onDelete = { deleteInfoNetwork = net }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Нажмите профиль, чтобы переключиться на него. Удаление профиля не подтверждено прошивкой.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun RepeaterNetworkRow(
    network: WifiRepeaterNetwork,
    onClick: () -> Unit,
    savedProfile: Boolean = false,
    onDelete: (() -> Unit)? = null
) {
    val palette = LocalInspectorPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.secondarySurface.copy(alpha = 0.6f))
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag("repeater_network_${network.ssid}"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = network.ssid,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (savedProfile) {
                    Text(
                        text = if (network.isConnected) "Активен • " else "Профиль • ",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (network.isConnected) StatusSuccess else TextSecondary
                    )
                }
                Text(
                    text = network.securityMode ?: "Защита не определена",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent
                )
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("repeater_delete_${network.ssid}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Удалить профиль",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }
        val meta = listOfNotNull(
            network.mac,
            network.signalStrength?.let { "Сигнал: $it" },
            network.channel?.let { "Кан. $it" }
        ).joinToString(" • ")
        if (meta.isNotEmpty()) {
            Text(text = meta, style = MonoTextStyle, color = TextSecondary)
        }
    }
}
