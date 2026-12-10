package com.huawei.routerinspector.ui.device

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConfidenceStatus
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.VerifiedField
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.HuaweiFanEmblem
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.ProvenanceBadge
import com.huawei.routerinspector.ui.components.RouterHeroVisual
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.SettingsRow
import com.huawei.routerinspector.ui.components.TileShape
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceScreen(
    snapshot: DiagnosticSnapshot,
    onCopyField: (label: String, value: String) -> Unit,
    onCopyAllDeviceInfo: () -> Unit,
    controlState: RouterControlState = RouterControlState(),
    onToggleClientBlock: (mac: String, block: Boolean) -> Unit = { _, _ -> },
    onRebootRouter: () -> Unit = {},
    onShutdownRouter: () -> Unit = {},
    onSetTimeReboot: (enabled: Boolean, time: String) -> Unit = { _, _ -> },
    onFactoryReset: () -> Unit = {},
    onChangeAdminPassword: (currentPassword: String, newPassword: String) -> Unit = { _, _ -> },
    onLoadHiddenDevice: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val info = snapshot.deviceInfo
    val mon = snapshot.monitoringStatus
    val html = snapshot.htmlInspection
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    var specsExpanded by remember { mutableStateOf(true) }
    var htmlExpanded by remember { mutableStateOf(false) }
    var showRebootConfirm by remember { mutableStateOf(false) }
    var showShutdownConfirm by remember { mutableStateOf(false) }
    var showFactoryResetConfirm by remember { mutableStateOf(false) }
    var showFactoryResetFinal by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }

    if (showFactoryResetConfirm) {
        AlertDialog(
            onDismissRequest = { showFactoryResetConfirm = false },
            containerColor = palette.cardSurface,
            title = { Text("Сбросить до заводских настроек?", color = StatusError, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Будут удалены имя Wi-Fi, пароли, профили APN и все настройки роутера.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFactoryResetConfirm = false
                        showFactoryResetFinal = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError, contentColor = TextPrimary),
                    modifier = Modifier.testTag("device_factory_reset_continue_button")
                ) { Text("Продолжить") }
            },
            dismissButton = {
                TextButton(onClick = { showFactoryResetConfirm = false }) { Text("Отмена", color = CyanAccent) }
            },
            modifier = Modifier.testTag("device_factory_reset_confirm_dialog")
        )
    }

    if (showFactoryResetFinal) {
        AlertDialog(
            onDismissRequest = { showFactoryResetFinal = false },
            containerColor = palette.cardSurface,
            title = { Text("Последнее подтверждение", color = StatusError, fontWeight = FontWeight.Bold) },
            text = { Text("Отменить сброс после запуска будет невозможно.", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        showFactoryResetFinal = false
                        onFactoryReset()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError, contentColor = TextPrimary),
                    modifier = Modifier.testTag("device_factory_reset_final_button")
                ) { Text("Сбросить") }
            },
            dismissButton = {
                TextButton(onClick = { showFactoryResetFinal = false }) { Text("Отмена", color = CyanAccent) }
            },
            modifier = Modifier.testTag("device_factory_reset_final_dialog")
        )
    }

    if (showPasswordDialog) {
        AdminPasswordDialog(
            isBusy = controlState.isBusy,
            onSave = { current, new ->
                onChangeAdminPassword(current, new)
                showPasswordDialog = false
            },
            onDismiss = { showPasswordDialog = false }
        )
    }

    BackHandler(enabled = onBack != null) {
        onBack?.invoke()
    }

    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
            containerColor = palette.cardSurface,
            title = { Text("Перезагрузить роутер?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Соединение с Wi-Fi и интернетом будет временно прервано на 1–2 минуты.", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        showRebootConfirm = false
                        onRebootRouter()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusWarning, contentColor = TextPrimary),
                    modifier = Modifier.testTag("device_reboot_confirm_button")
                ) { Text("Перезагрузить") }
            },
            dismissButton = {
                TextButton(onClick = { showRebootConfirm = false }) { Text("Отмена", color = CyanAccent) }
            },
            modifier = Modifier.testTag("device_reboot_confirm_dialog")
        )
    }

    if (showShutdownConfirm) {
        AlertDialog(
            onDismissRequest = { showShutdownConfirm = false },
            containerColor = palette.cardSurface,
            title = { Text("Выключить роутер?", color = StatusError, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Роутер полностью выключится! Включить его обратно можно будет только физической кнопкой питания на корпусе.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showShutdownConfirm = false
                        onShutdownRouter()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError, contentColor = TextPrimary),
                    modifier = Modifier.testTag("device_shutdown_confirm_button")
                ) { Text("Выключить") }
            },
            dismissButton = {
                TextButton(onClick = { showShutdownConfirm = false }) { Text("Отмена", color = CyanAccent) }
            },
            modifier = Modifier.testTag("device_shutdown_confirm_dialog")
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("device_screen_list"),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("device_back_button")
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
                            text = "Устройство",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Аппаратные идентификаторы и WebUI",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onCopyAllDeviceInfo,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("header_copy_all_device_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Копировать всю информацию об устройстве",
                        tint = CyanAccent
                    )
                }
            }
        }

        // 2. Hero Device Visual Card
        item {
            InspectorCard(highlighted = info.model.value != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RouterHeroVisual(
                        connectionState = snapshot.connectionState,
                        isAuthenticated = isAuthenticated,
                        modifier = Modifier.size(width = 104.dp, height = 88.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HuaweiFanEmblem(size = 22.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = info.manufacturer.value ?: "HUAWEI",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanAccent
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = info.model.value ?: "Модель не определена",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = info.deviceIdentifiers.value ?: "Мобильный Wi-Fi роутер",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // 3. Primary Device Information
        item {
            InspectorCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Основная информация",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    ProvenanceBadge(
                        provenance = info.model.provenance ?: ProvenanceTag.CONFIRMED_IN_DEX
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(6.dp))

                DeviceFieldRow(info.manufacturer, isAuthenticated, onCopyField)
                DeviceFieldRow(info.model, isAuthenticated, onCopyField)
                DeviceFieldRow(info.hardwareVersion, isAuthenticated, onCopyField)
                DeviceFieldRow(info.firmwareVersion, isAuthenticated, onCopyField)
                DeviceFieldRow(info.webUiVersion, isAuthenticated, onCopyField)
                DeviceFieldRow(info.imei, isAuthenticated, onCopyField)
                DeviceFieldRow(info.imsi, isAuthenticated, onCopyField)
                DeviceFieldRow(info.iccid, isAuthenticated, onCopyField)
                DeviceFieldRow(info.temperature, isAuthenticated, onCopyField)
                DeviceFieldRow(info.serialNumber, isAuthenticated, onCopyField)

                mon.uptimeSeconds?.let { uptime ->
                    KeyValueRow("Время работы", NetworkUtils.formatDurationSeconds(uptime), monospaceValue = true)
                }
                mon.batteryPercent?.let { pct ->
                    KeyValueRow(
                        "Батарея",
                        buildString {
                            append("$pct%")
                            mon.batteryStatusText?.let { append(" ($it)") }
                        },
                        monospaceValue = true
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Аппаратная платформа",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = info.platformInfo.value ?: "Не получено",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = if (info.platformInfo.value != null) TextPrimary else TextSecondary
                )
            }
        }

        // 3b. Connected Clients & Internet Block/Unblock + Power & Auto-Reboot
        if (snapshot.wifiInfo.clients.isNotEmpty() || isAuthenticated) {
            item {
                val clients = snapshot.wifiInfo.clients
                val blockedSet = if (controlState.macFilterModeCode == "2") {
                    controlState.macFilterEntries.map { it.trim().uppercase() }.toSet()
                } else emptySet()

                InspectorCard {
                    SectionHeader(
                        title = "Подключённые клиенты (${clients.size})",
                        subtitle = "Блокировка доступа через чёрный список MAC",
                        icon = Icons.Filled.Devices,
                        accentColor = CyanAccent
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (clients.isEmpty()) {
                        Text(
                            text = "Нет активных клиентов или список ещё не загружен.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        clients.forEachIndexed { idx, client ->
                            if (idx > 0) Spacer(modifier = Modifier.height(8.dp))
                            val mac = client.macAddress?.trim()?.uppercase()
                            val isBlocked = mac != null && blockedSet.contains(mac)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.secondarySurface.copy(alpha = 0.55f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = client.hostName ?: "Устройство",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                                KeyValueRow("IP / MAC", listOfNotNull(client.ipAddress, mac).joinToString(" • ").ifEmpty { "—" }, monospaceValue = true)
                                if (isAuthenticated && !mac.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = { onToggleClientBlock(mac, !isBlocked) },
                                        enabled = !controlState.isBusy,
                                        border = BorderStroke(1.dp, if (isBlocked) StatusSuccess else StatusError),
                                        shape = TileShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 42.dp)
                                            .testTag("device_client_block_button_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Block,
                                            contentDescription = null,
                                            tint = if (isBlocked) StatusSuccess else StatusError,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isBlocked) "Разблокировать" else "Заблокировать интернет",
                                            color = if (isBlocked) StatusSuccess else StatusError
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isAuthenticated) {
            item {
                val autoReboot = controlState.autoReboot
                val currentEnabled = autoReboot?.enabled == true
                val currentTime = autoReboot?.time ?: "03:00"
                val timePresets = listOf("02:00", "03:00", "04:00", "05:00")

                InspectorCard(modifier = Modifier.testTag("device_power_card")) {
                    SectionHeader(
                        title = "Питание и автоперезагрузка",
                        subtitle = "Управление питанием и расписанием (/api/diagnosis/time_reboot)",
                        icon = Icons.Filled.PowerSettingsNew,
                        accentColor = StatusWarning
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showRebootConfirm = true },
                            enabled = !controlState.isBusy,
                            shape = TileShape,
                            border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("device_reboot_button")
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Перезагрузить", color = StatusWarning)
                        }
                        OutlinedButton(
                            onClick = { showShutdownConfirm = true },
                            enabled = !controlState.isBusy,
                            shape = TileShape,
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("device_shutdown_button")
                        ) {
                            Icon(Icons.Filled.PowerSettingsNew, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Выключить", color = StatusError)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Schedule, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Автоперезагрузка ($currentTime)", color = TextPrimary)
                        }
                        Switch(
                            checked = currentEnabled,
                            onCheckedChange = { enable -> onSetTimeReboot(enable, currentTime) },
                            enabled = !controlState.isBusy,
                            colors = SwitchDefaults.colors(checkedThumbColor = TextPrimary, checkedTrackColor = CyanAccent),
                            modifier = Modifier.testTag("device_auto_reboot_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        timePresets.forEach { time ->
                            FilterChip(
                                selected = currentTime == time,
                                enabled = !controlState.isBusy,
                                onClick = { onSetTimeReboot(currentEnabled, time) },
                                label = { Text(time) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BlueMuted,
                                    selectedLabelColor = CyanAccent
                                )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showPasswordDialog = true },
                        enabled = !controlState.isBusy,
                        shape = TileShape,
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("device_change_password_button")
                    ) {
                        Text("Сменить пароль администратора", color = CyanAccent)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showFactoryResetConfirm = true },
                        enabled = !controlState.isBusy,
                        shape = TileShape,
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("device_factory_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = null,
                            tint = StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Сброс до заводских настроек", color = StatusError)
                    }
                }
            }
        }

        // 3c. Hidden engineering info
        if (isAuthenticated) {
            item {
                InspectorCard(contentPadding = 0.dp) {
                    SettingsRow(
                        icon = Icons.Filled.Info,
                        title = "Заводской MAC",
                        value = controlState.factoryMac ?: if (isAuthenticated) "Загрузить" else "Требуется вход",
                        iconTint = CyanAccent,
                        onClick = if (isAuthenticated) onLoadHiddenDevice else null,
                        testTag = "device_hidden_factory_mac_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Info,
                        title = "Лимиты устройства",
                        value = controlState.deviceCapacity ?: if (isAuthenticated) "Загрузить" else "Требуется вход",
                        iconTint = BlueAccent,
                        onClick = if (isAuthenticated) onLoadHiddenDevice else null,
                        testTag = "device_hidden_capacity_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Info,
                        title = "LED-индикаторы",
                        value = controlState.ledEnabled?.let { if (it) "Вкл" else "Выкл" } ?: if (isAuthenticated) "Загрузить" else "Требуется вход",
                        iconTint = PurpleAccent,
                        onClick = if (isAuthenticated) onLoadHiddenDevice else null,
                        testTag = "device_hidden_led_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Info,
                        title = "Журнал входов",
                        value = if (controlState.adminLoginHistory.isNotEmpty()) "${controlState.adminLoginHistory.size} записей" else if (isAuthenticated) "Загрузить" else "Требуется вход",
                        iconTint = CyanAccent,
                        onClick = if (isAuthenticated) onLoadHiddenDevice else null,
                        testTag = "device_hidden_login_history_row"
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.Info,
                        title = "Системный лог",
                        value = controlState.systemLog?.take(40) ?: if (isAuthenticated) "Загрузить" else "Требуется вход",
                        iconTint = BlueAccent,
                        onClick = if (isAuthenticated) onLoadHiddenDevice else null,
                        testTag = "device_hidden_system_log_row"
                    )
                }
            }
        }

        // 4. Expandable Technical Attributes
        item {
            InspectorCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { specsExpanded = !specsExpanded }
                        .testTag("toggle_device_specs_button"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NextGenIconBadge(
                            icon = Icons.Filled.DeveloperBoard,
                            accentColor = PurpleAccent,
                            size = 32.dp,
                            iconSize = 17.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Технические характеристики",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Icon(
                        imageVector = if (specsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (specsExpanded) "Свернуть" else "Развернуть",
                        tint = TextSecondary
                    )
                }

                AnimatedVisibility(visible = specsExpanded) {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        HorizontalDivider(color = palette.borderSubtle)
                        Spacer(modifier = Modifier.height(6.dp))

                        KeyValueRow(
                            label = "Поддерживаемые возможности",
                            value = info.featureSummary.value ?: info.featureSummary.source ?: "Недоступно",
                            valueColor = if (info.featureSummary.value != null) TextPrimary else TextSecondary
                        )

                        if (info.extraAttributes.isNotEmpty()) {
                            info.extraAttributes.forEach { (k, v) ->
                                KeyValueRow(
                                    label = k,
                                    value = v,
                                    monospaceValue = true,
                                    onCopy = { onCopyField(k, v) }
                                )
                            }
                        } else if (!isAuthenticated) {
                            Text(
                                text = "Войдите в роутер для получения IMSI, ICCID, MAC-адресов и расширенных параметров прошивки.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. Provenance Legend
        item {
            InspectorCard {
                SectionHeader(
                    title = "Источники сведений",
                    subtitle = "Строгое разделение подтверждённых фактов и гипотез",
                    icon = Icons.Filled.VerifiedUser,
                    accentColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProvenanceLegendRow(
                        ProvenanceTag.CONFIRMED_IN_DEX,
                        "Механизм/эндпоинт найден в DEX Huawei HiLink 9.0.1.323"
                    )
                    ProvenanceLegendRow(
                        ProvenanceTag.CONFIRMED_ON_ROUTER,
                        "Проверено реальным ответом подключённого роутера"
                    )
                    ProvenanceLegendRow(
                        ProvenanceTag.HYPOTHESIS,
                        "Обоснованное предположение для E5576, требующее проверки на устройстве"
                    )
                    ProvenanceLegendRow(
                        ProvenanceTag.NOT_ESTABLISHED,
                        "Не обнаружено в отчёте DEX (например, /api/device/signal, LTE-метрики)"
                    )
                }
            }
        }

        // 6. Optional HTML Inspection
        if (html != null) {
            item {
                InspectorCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { htmlExpanded = !htmlExpanded }
                            .testTag("toggle_raw_html_button"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NextGenIconBadge(
                                icon = Icons.Filled.Code,
                                accentColor = CyanAccent,
                                size = 32.dp,
                                iconSize = 17.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Анализ HTML / WebUI",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Icon(
                            imageVector = if (htmlExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (htmlExpanded) "Свернуть" else "Развернуть",
                            tint = TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = htmlExpanded) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            HorizontalDivider(color = palette.borderSubtle)
                            Spacer(modifier = Modifier.height(6.dp))
                            KeyValueRow("Заголовок (<title>)", html.pageTitle ?: "Не найден", monospaceValue = html.pageTitle != null)
                            KeyValueRow(
                                "Huawei WebUI",
                                if (html.isHuaweiWebUi) "Подтверждено" else "Не подтверждено",
                                valueColor = if (html.isHuaweiWebUi) CyanAccent else TextSecondary
                            )
                            html.detectedIndicators.forEach { indicator ->
                                Text(
                                    text = "• $indicator",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                            if (!html.rawHtmlPreview.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.background)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = html.rawHtmlPreview,
                                        style = MonoTextStyle,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Full-Width Copy All Button
        item {
            OutlinedButton(
                onClick = onCopyAllDeviceInfo,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("copy_all_device_button"),
                shape = TileShape,
                border = BorderStroke(1.dp, palette.glassBorderStart)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Копировать всё", color = TextPrimary)
            }
        }
    }
}

@Composable
private fun AdminPasswordDialog(
    isBusy: Boolean,
    onSave: (currentPassword: String, newPassword: String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        title = {
            Text(
                text = "Пароль администратора",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    label = { Text("Текущий пароль") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_password_current_input")
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("Новый пароль (мин. 8 символов)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_password_new_input")
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = StatusError)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        currentPassword.isBlank() -> error = "Введите текущий пароль"
                        newPassword.length < 8 -> error = "Новый пароль короче 8 символов"
                        else -> onSave(currentPassword, newPassword)
                    }
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                modifier = Modifier.testTag("device_password_save_button")
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = CyanAccent)
            }
        },
        modifier = Modifier.testTag("device_password_dialog")
    )
}

@Composable
private fun ProvenanceLegendRow(
    tag: ProvenanceTag,
    description: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        ProvenanceBadge(provenance = tag)
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun DeviceFieldRow(
    field: VerifiedField,
    isAuthenticated: Boolean,
    onCopyField: (String, String) -> Unit
) {
    val display = field.value ?: when {
        !isAuthenticated && field.source?.contains("вход", ignoreCase = true) == true -> "Требуется вход"
        field.confidence == ConfidenceStatus.UNAVAILABLE && field.source?.contains("прошивк", ignoreCase = true) == true ->
            "Не предоставляется прошивкой"
        field.confidence == ConfidenceStatus.UNAVAILABLE -> "Недоступно"
        else -> "Нет данных"
    }
    KeyValueRow(
        label = field.label,
        value = display,
        monospaceValue = field.value != null,
        valueColor = if (field.value != null) TextPrimary else TextSecondary,
        onCopy = field.value?.let { v -> { onCopyField(field.label, v) } }
    )
}
