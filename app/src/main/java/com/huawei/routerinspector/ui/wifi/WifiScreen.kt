package com.huawei.routerinspector.ui.wifi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkWifi
import androidx.compose.material.icons.filled.PeopleOutline
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.data.repository.WifiSecurity
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.WifiInfo
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.MetricTile
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.SettingsRow
import com.huawei.routerinspector.ui.components.StatusPill
import com.huawei.routerinspector.ui.components.WifiDisableWarningDialog
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusErrorContainer
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusSuccessContainer
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.StatusWarningContainer
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun WifiScreen(
    snapshot: DiagnosticSnapshot,
    controlState: RouterControlState = RouterControlState(),
    onToggleWifi: (Boolean) -> Unit = {},
    onUpdateWifiSettings: (ssid: String, password: String?, hidden: Boolean, authMode: String, encryption: String) -> Unit =
        { _, _, _, _, _ -> },
    onSetWifiChannelMode: (channel: String, wifiMode: String) -> Unit = { _, _ -> },
    onSetWpsEnabled: (Boolean) -> Unit = {},
    onToggleGuestWifi: (Boolean) -> Unit = {},
    onSetGuestWifiDuration: (Int) -> Unit = {},
    onTriggerWpsPbc: () -> Unit = {},
    onLoadMacFilter: () -> Unit = {},
    onUpdateMacFilter: (modeCode: String, macList: List<String>) -> Unit = { _, _ -> },
    onOpenRepeater: (() -> Unit)? = null,
    onLoadHiddenWifi: () -> Unit = {},
    onSetWpsApPin: (String) -> Unit = {},
    onSetHandover: (Boolean) -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val wifi = snapshot.wifiInfo
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val fallbackText = if (isAuthenticated) "Недоступно" else "Требуется вход"
    val clientsCount = wifi.connectedClientsCount ?: snapshot.monitoringStatus.currentWifiUser

    var showWifiDisableWarning by remember { mutableStateOf(false) }
    var showMacFilterDialog by remember { mutableStateOf(false) }
    var showEditWifiDialog by remember { mutableStateOf(false) }
    var showGuestTimerDialog by remember { mutableStateOf(false) }
    var showChannelDialog by remember { mutableStateOf(false) }
    var showWpsPinDialog by remember { mutableStateOf(false) }

    if (showWifiDisableWarning) {
        WifiDisableWarningDialog(
            onConfirm = {
                showWifiDisableWarning = false
                onToggleWifi(false)
            },
            onDismiss = { showWifiDisableWarning = false }
        )
    }

    if (showMacFilterDialog) {
        MacFilterManageDialog(
            isAuthenticated = isAuthenticated,
            controlState = controlState,
            onSaveMacFilter = onUpdateMacFilter,
            onDismiss = { showMacFilterDialog = false }
        )
    }

    if (showEditWifiDialog) {
        WifiEditSettingsDialog(
            initialSsid = wifi.ssid.orEmpty(),
            initialHidden = controlState.wifiPrimaryHidden == true,
            initialAuthMode = controlState.wifiConfig?.authMode ?: wifi.securityMode,
            initialEncryption = controlState.wifiConfig?.encryption,
            isBusy = controlState.isBusy,
            onSave = { ssid, password, hidden, authMode, encryption ->
                onUpdateWifiSettings(ssid, password, hidden, authMode, encryption)
                showEditWifiDialog = false
            },
            onDismiss = { showEditWifiDialog = false }
        )
    }

    if (showWpsPinDialog) {
        WpsPinDialog(
            currentPin = controlState.wpsApPin,
            isBusy = controlState.isBusy,
            onSave = { pin ->
                onSetWpsApPin(pin)
                showWpsPinDialog = false
            },
            onDismiss = { showWpsPinDialog = false }
        )
    }

    if (showChannelDialog) {
        WifiChannelModeDialog(
            currentChannel = controlState.wifiConfig?.channel ?: wifi.channel,
            currentMode = controlState.wifiConfig?.wifiMode,
            isBusy = controlState.isBusy,
            onSave = { channel, mode ->
                onSetWifiChannelMode(channel, mode)
                showChannelDialog = false
            },
            onDismiss = { showChannelDialog = false }
        )
    }

    if (showGuestTimerDialog) {
        GuestWifiDurationDialog(
            currentHours = controlState.guestWifiDurationHours,
            isBusy = controlState.isBusy,
            onSelectDuration = { hours ->
                onSetGuestWifiDuration(hours)
                showGuestTimerDialog = false
            },
            onDismiss = { showGuestTimerDialog = false }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("wifi_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        // 1. Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("wifi_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Назад",
                                tint = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Column {
                        Text(
                            text = "Wi-Fi сеть",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = wifi.ssid ?: fallbackText,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                NextGenIconBadge(
                    icon = Icons.Filled.Wifi,
                    accentColor = if (wifi.wifiEnabled == true) StatusSuccess else CyanAccent,
                    size = 42.dp,
                    iconSize = 22.dp
                )
            }
        }

        // 2. Hero Wi-Fi Icon + Status Row
        item {
            val glowColor = when (wifi.wifiEnabled) {
                true -> CyanAccent
                false -> StatusError
                null -> BlueAccent
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(
                                        Color(0xFF22D3EE).copy(alpha = 0.30f),
                                        Color(0xFF3B82F6).copy(alpha = 0.18f),
                                        Color(0xFFA855F7).copy(alpha = 0.12f),
                                        Color.Transparent
                                    )
                                ),
                                radius = size.minDimension * 0.68f
                            )
                            drawCircle(
                                brush = Brush.sweepGradient(
                                    listOf(
                                        Color(0xFF22D3EE).copy(alpha = 0.55f),
                                        Color(0xFF3B82F6).copy(alpha = 0.45f),
                                        Color(0xFFA855F7).copy(alpha = 0.50f),
                                        Color(0xFF22D3EE).copy(alpha = 0.55f)
                                    )
                                ),
                                radius = size.minDimension * 0.44f,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Wifi,
                        contentDescription = "Wi-Fi",
                        tint = glowColor,
                        modifier = Modifier.size(64.dp)
                    )
                }

                val (statusText, statusFg, statusBg) = when (wifi.wifiEnabled) {
                    true -> Triple("Включено", StatusSuccess, StatusSuccessContainer)
                    false -> Triple("Выключено", StatusError, StatusErrorContainer)
                    null -> Triple(fallbackText, StatusWarning, StatusWarningContainer)
                }
                Text(
                    text = "Точка доступа роутера (раздача Wi-Fi)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = "Включает и выключает раздачу Wi-Fi самим роутером (не путать с репитером)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatusPill(
                        text = statusText,
                        color = statusFg,
                        containerColor = statusBg,
                        leadingCheck = wifi.wifiEnabled == true
                    )
                    if (isAuthenticated) {
                        Switch(
                            checked = wifi.wifiEnabled == true,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    onToggleWifi(true)
                                } else {
                                    showWifiDisableWarning = true
                                }
                            },
                            enabled = !controlState.isBusy,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TextPrimary,
                                checkedTrackColor = CyanAccent,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = palette.secondarySurface
                            ),
                            modifier = Modifier.testTag("wifi_main_switch")
                        )
                    }
                }
            }
        }

        // 3. Equal MetricTiles: SSID + Connected Devices Count
        item {
            val countDisplay = when {
                clientsCount != null && wifi.totalWifiUserCapacity != null ->
                    "$clientsCount / ${wifi.totalWifiUserCapacity}"
                clientsCount != null -> "$clientsCount устр."
                else -> "—"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(CardSpacing)
            ) {
                MetricTile(
                    label = "Имя сети (SSID)",
                    value = wifi.ssid ?: fallbackText,
                    subtitle = if (isAuthenticated) "Нажмите для изменения" else null,
                    icon = Icons.Filled.Router,
                    accentColor = CyanAccent,
                    valueColor = if (wifi.ssid != null) TextPrimary else TextSecondary,
                    onClick = if (isAuthenticated) ({ showEditWifiDialog = true }) else null,
                    trailing = if (isAuthenticated) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Редактировать Wi-Fi",
                                tint = CyanAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wifi_ssid_edit_tile")
                )
                MetricTile(
                    label = "Подключённые устройства",
                    value = countDisplay,
                    icon = Icons.Filled.Devices,
                    accentColor = BlueAccent,
                    valueColor = if (clientsCount != null) StatusSuccess else TextSecondary,
                    monospaceValue = clientsCount != null,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Wi-Fi Parameters List (SettingsRow 52.dp)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Основные настройки",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                InspectorCard(contentPadding = 0.dp) {
                    SettingsRow(
                        icon = Icons.Filled.Lock,
                        title = "Режим защиты",
                        value = controlState.wifiConfig?.authMode
                            ?: wifi.securityMode?.takeIf { WifiSecurity.isKnownAuth(it) }
                            ?: wifi.securityMode
                            ?: fallbackText,
                        iconTint = PurpleAccent,
                        valueColor = if (wifi.securityMode != null) TextPrimary else TextSecondary
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Lock,
                        title = "Шифрование",
                        value = when {
                            controlState.wifiConfig?.authMode == WifiSecurity.WEP -> "Не применяется (WEP)"
                            controlState.wifiConfig?.encryption != null -> controlState.wifiConfig?.encryption
                            else -> fallbackText
                        },
                        iconTint = PurpleAccent,
                        valueColor = if (controlState.wifiConfig?.encryption != null) TextPrimary else TextSecondary
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Radio,
                        title = "Канал",
                        value = wifi.channel ?: "—",
                        iconTint = CyanAccent,
                        monospaceValue = wifi.channel != null
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.NetworkWifi,
                        title = "Режим Wi-Fi",
                        value = controlState.wifiConfig?.wifiMode ?: fallbackText,
                        iconTint = BlueAccent,
                        valueColor = if (controlState.wifiConfig?.wifiMode != null) CyanAccent else TextSecondary
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.VisibilityOff,
                        title = "SSID видимость",
                        value = when (controlState.wifiPrimaryHidden) {
                            true -> "Скрыт"
                            false -> "Виден"
                            null -> fallbackText
                        },
                        iconTint = CyanAccent
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.NetworkWifi,
                        title = "Диапазон",
                        value = wifi.frequencyBand ?: fallbackText,
                        iconTint = BlueAccent,
                        valueColor = if (wifi.frequencyBand != null) CyanAccent else TextSecondary
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Speed,
                        title = "Ширина канала",
                        value = wifi.channelWidth ?: fallbackText,
                        iconTint = CyanAccent
                    )
                }
            }
        }

        // 4b. Wi-Fi Management Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Дополнительные функции",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                InspectorCard(contentPadding = 0.dp) {
                    SettingsRow(
                        icon = Icons.Filled.PeopleOutline,
                        title = "Гостевой Wi-Fi",
                        value = when (controlState.guestWifiEnabled) {
                            true -> "Вкл"
                            false -> "Выкл"
                            null -> if (isAuthenticated) "—" else "Требуется вход"
                        },
                        iconTint = CyanAccent,
                        trailing = if (isAuthenticated) {
                            {
                                Switch(
                                    checked = controlState.guestWifiEnabled == true,
                                    onCheckedChange = onToggleGuestWifi,
                                    enabled = !controlState.isBusy,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = TextPrimary,
                                        checkedTrackColor = CyanAccent,
                                        uncheckedThumbColor = TextSecondary,
                                        uncheckedTrackColor = palette.secondarySurface
                                    ),
                                    modifier = Modifier.testTag("wifi_guest_switch")
                                )
                            }
                        } else null
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Schedule,
                        title = "Таймер гостевого Wi-Fi",
                        value = when {
                            !isAuthenticated -> "Требуется вход"
                            controlState.guestWifiDurationHours == null -> "Настроить"
                            controlState.guestWifiDurationHours <= 0 -> "Без огр."
                            else -> "${controlState.guestWifiDurationHours} ч."
                        },
                        iconTint = BlueAccent,
                        valueColor = if (isAuthenticated) CyanAccent else TextSecondary,
                        onClick = if (isAuthenticated) ({ showGuestTimerDialog = true }) else null,
                        testTag = "wifi_guest_timer_row"
                    )
                    if (onOpenRepeater != null) {
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        SettingsRow(
                            icon = Icons.Filled.SettingsEthernet,
                            title = "Wi-Fi репитер / расширитель",
                            value = when {
                                !isAuthenticated -> "Требуется вход"
                                controlState.repeaterStatus?.connected == true -> controlState.repeaterStatus.ssid ?: "Активен"
                                else -> "Открыть"
                            },
                            iconTint = CyanAccent,
                            valueColor = if (isAuthenticated) CyanAccent else TextSecondary,
                            onClick = onOpenRepeater,
                            testTag = "wifi_repeater_row"
                        )
                    }
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Radio,
                        title = "Канал и режим",
                        value = when {
                            !isAuthenticated -> "Требуется вход"
                            controlState.wifiConfig?.channel == null && controlState.wifiConfig?.wifiMode == null -> "Настроить"
                            else -> listOfNotNull(
                                controlState.wifiConfig?.channel?.let { if (it == "0") "Авто" else it },
                                controlState.wifiConfig?.wifiMode
                            ).joinToString(" • ")
                        },
                        iconTint = CyanAccent,
                        valueColor = if (isAuthenticated) CyanAccent else TextSecondary,
                        onClick = if (isAuthenticated) ({ showChannelDialog = true }) else null,
                        testTag = "wifi_channel_mode_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Sync,
                        title = "WPS",
                        value = when (controlState.wpsEnabled) {
                            true -> "Вкл"
                            false -> "Выкл"
                            null -> if (isAuthenticated) "—" else "Требуется вход"
                        },
                        iconTint = PurpleAccent,
                        valueColor = if (isAuthenticated) TextPrimary else TextSecondary,
                        trailing = if (isAuthenticated) {
                            {
                                Switch(
                                    checked = controlState.wpsEnabled == true,
                                    onCheckedChange = onSetWpsEnabled,
                                    enabled = !controlState.isBusy,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = TextPrimary,
                                        checkedTrackColor = CyanAccent,
                                        uncheckedThumbColor = TextSecondary,
                                        uncheckedTrackColor = palette.secondarySurface
                                    ),
                                    modifier = Modifier.testTag("wifi_wps_switch")
                                )
                            }
                        } else null
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Sync,
                        title = "WPS PBC",
                        value = if (isAuthenticated) "Подключить" else "Требуется вход",
                        iconTint = BlueAccent,
                        valueColor = if (isAuthenticated) CyanAccent else TextSecondary,
                        onClick = if (isAuthenticated && !controlState.isBusy) onTriggerWpsPbc else null,
                        testTag = "wifi_wps_pbc_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Sync,
                        title = "Wi-Fi handover / offload",
                        value = controlState.handoverEnabled?.let { if (it) "Вкл" else "Выкл" } ?: if (isAuthenticated) "Загрузить" else "Требуется вход",
                        iconTint = CyanAccent,
                        onClick = if (isAuthenticated) onLoadHiddenWifi else null,
                        trailing = if (isAuthenticated) {
                            {
                                Switch(
                                    checked = controlState.handoverEnabled == true,
                                    onCheckedChange = onSetHandover,
                                    enabled = !controlState.isBusy && controlState.handoverEnabled != null,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = TextPrimary,
                                        checkedTrackColor = CyanAccent,
                                        uncheckedThumbColor = TextSecondary,
                                        uncheckedTrackColor = palette.secondarySurface
                                    ),
                                    modifier = Modifier.testTag("wifi_handover_switch")
                                )
                            }
                        } else null,
                        testTag = "wifi_handover_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Lock,
                        title = "WPS AP-PIN",
                        value = controlState.wpsApPin ?: if (isAuthenticated) "Задать" else "Требуется вход",
                        iconTint = PurpleAccent,
                        valueColor = if (isAuthenticated) CyanAccent else TextSecondary,
                        onClick = if (isAuthenticated) ({ showWpsPinDialog = true }) else null,
                        testTag = "wifi_wps_appin_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.FilterAlt,
                        title = "MAC-фильтр",
                        value = controlState.macFilterMode ?: if (isAuthenticated) "Настроить" else "Требуется вход",
                        iconTint = PurpleAccent,
                        valueColor = if (isAuthenticated) CyanAccent else TextSecondary,
                        onClick = {
                            if (isAuthenticated) onLoadMacFilter()
                            showMacFilterDialog = true
                        },
                        testTag = "wifi_mac_filter_row"
                    )
                }
            }
        }

        // 5. Connected Clients Card
        item {
            WifiConnectedClientsCard(wifi = wifi)
        }

        // 6. Control notice
        item {
            InspectorCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NextGenIconBadge(
                        icon = Icons.Filled.Info,
                        accentColor = CyanAccent,
                        size = 32.dp,
                        iconSize = 16.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isAuthenticated) {
                            "Управление Wi-Fi активно. Перед отключением модуля Wi-Fi убедитесь, что есть доступ по USB или RESET."
                        } else {
                            "Выполните вход администратора для переключения Wi-Fi, гостевой сети, WPS и просмотра MAC-фильтра."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun WifiConnectedClientsCard(
    wifi: WifiInfo
) {
    val palette = LocalInspectorPalette.current
    InspectorCard {
        SectionHeader(
            title = "Подключённые устройства",
            subtitle = wifi.connectedClientsCount?.let { "Активных клиентов: $it" }
                ?: "Список клиентов локальной сети и Wi-Fi",
            icon = Icons.Filled.Devices,
            accentColor = CyanAccent
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = palette.borderSubtle)
        Spacer(modifier = Modifier.height(8.dp))

        when {
            wifi.clients.isNotEmpty() -> {
                wifi.clients.forEachIndexed { idx, client ->
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = palette.borderSubtle
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.secondarySurface.copy(alpha = 0.50f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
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
                        KeyValueRow("Интерфейс", client.connectionType ?: "—")
                        client.associatedTimeSeconds?.let { sec ->
                            KeyValueRow("Время подключения", NetworkUtils.formatDurationSeconds(sec))
                        }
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
