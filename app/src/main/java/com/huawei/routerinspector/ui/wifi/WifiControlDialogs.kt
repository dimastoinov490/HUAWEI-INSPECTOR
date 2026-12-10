package com.huawei.routerinspector.ui.wifi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.data.repository.WifiSecurity
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiEditSettingsDialog(
    initialSsid: String,
    initialHidden: Boolean,
    initialAuthMode: String? = null,
    initialEncryption: String? = null,
    isBusy: Boolean,
    onSave: (ssid: String, password: String?, hidden: Boolean, authMode: String, encryption: String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    var ssid by remember(initialSsid) { mutableStateOf(initialSsid) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var hidden by remember(initialHidden) { mutableStateOf(initialHidden) }
    // Known router values get the confirmed spelling; an unknown value is kept and shown as-is.
    var authMode by remember(initialAuthMode) {
        mutableStateOf(
            WifiSecurity.canonicalAuth(initialAuthMode)
                ?: initialAuthMode?.trim()?.takeIf { it.isNotEmpty() }
                ?: WifiSecurity.WPA2_PSK
        )
    }
    var encryption by remember(initialEncryption) {
        mutableStateOf(
            WifiSecurity.canonicalEncryption(initialEncryption)
                ?: initialEncryption?.trim()?.takeIf { it.isNotEmpty() }
                ?: WifiSecurity.AES
        )
    }
    val authOptions = WifiSecurity.authChoices(authMode)
    val encOptions = WifiSecurity.encryptionChoices(encryption)
    val passwordError = WifiSecurity.passwordError(authMode, password)

    val valid = ssid.isNotBlank() && passwordError == null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        title = {
            Text(
                text = "Настройки сети Wi-Fi",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = ssid,
                    onValueChange = { ssid = it },
                    label = { Text("Имя сети (SSID)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wifi_edit_ssid_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Новый пароль (пусто — не менять)") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Показать или скрыть пароль"
                            )
                        }
                    },
                    supportingText = {
                        when {
                            passwordError != null -> Text(passwordError, color = StatusError)
                            authMode == WifiSecurity.WEP -> Text("WEP: 5/13 символов или 10/26 hex")
                            else -> Text("Пустое поле сохранит текущий пароль")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wifi_edit_password_input")
                )
                Text(
                    text = "Режим безопасности",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    authOptions.forEach { option ->
                        FilterChip(
                            selected = authMode == option,
                            enabled = !isBusy,
                            onClick = { authMode = option },
                            label = { Text(option) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BlueMuted,
                                selectedLabelColor = CyanAccent
                            ),
                            modifier = Modifier.testTag("wifi_edit_auth_chip_$option")
                        )
                    }
                }
                if (WifiSecurity.supportsCipher(authMode)) {
                    Text(
                        text = "Шифрование",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        encOptions.forEach { option ->
                            FilterChip(
                                selected = encryption == option,
                                enabled = !isBusy,
                                onClick = { encryption = option },
                                label = { Text(option) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BlueMuted,
                                    selectedLabelColor = CyanAccent
                                ),
                                modifier = Modifier.testTag("wifi_edit_enc_chip_$option")
                            )
                        }
                    }
                }
                Text(
                    text = "После сохранения роутер перезапустит Wi-Fi. Телефон потеряет связь и подключится заново.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusWarning
                )
                Text(
                    text = "Метод записи: ${com.huawei.routerinspector.hilink.ApiEvidenceBook.multiBasicSettingsWrite.display}. " +
                        com.huawei.routerinspector.hilink.ApiEvidenceBook.multiBasicSettingsWrite.detail + "\n" +
                        com.huawei.routerinspector.hilink.ApiEvidenceBook.wifiSettingsSummary(),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.testTag("wifi_edit_evidence_text")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Скрыть SSID",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Switch(
                        checked = hidden,
                        onCheckedChange = { hidden = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextPrimary,
                            checkedTrackColor = CyanAccent
                        ),
                        modifier = Modifier.testTag("wifi_edit_hidden_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cipher = if (WifiSecurity.supportsCipher(authMode)) encryption else null
                    onSave(ssid.trim(), password.takeIf { it.isNotBlank() }, hidden, authMode, cipher.orEmpty())
                },
                enabled = valid && !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                modifier = Modifier.testTag("wifi_edit_save_button")
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = CyanAccent)
            }
        },
        modifier = Modifier.testTag("wifi_edit_dialog")
    )
}

@Composable
fun WpsPinDialog(
    currentPin: String?,
    isBusy: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    var pin by remember(currentPin) { mutableStateOf(currentPin.orEmpty()) }
    val valid = pin.length == 8 && pin.all(Char::isDigit)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        title = {
            Text(
                text = "WPS PIN",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "PIN из 8 цифр для подключения по WPS. Текущий PIN: ${currentPin ?: "не загружен"}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value -> pin = value.filter(Char::isDigit).take(8) },
                    label = { Text("PIN (8 цифр)") },
                    singleLine = true,
                    supportingText = {
                        if (pin.isNotEmpty() && !valid) Text("Нужно ровно 8 цифр", color = StatusError)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wps_pin_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(pin) },
                enabled = valid && !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                modifier = Modifier.testTag("wps_pin_save_button")
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = CyanAccent)
            }
        },
        modifier = Modifier.testTag("wps_pin_dialog")
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiChannelModeDialog(
    currentChannel: String?,
    currentMode: String?,
    isBusy: Boolean,
    onSave: (channel: String, wifiMode: String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    var selectedChannel by remember(currentChannel) {
        mutableStateOf(currentChannel?.trim()?.takeIf { it.isNotEmpty() } ?: "0")
    }
    var selectedMode by remember(currentMode) {
        mutableStateOf(currentMode?.trim()?.takeIf { it.isNotEmpty() } ?: "802.11b/g/n")
    }
    // A channel or mode that the router reported but the confirmed list does not hold stays
    // selectable, so a save never replaces it with a default.
    val channels = WifiSecurity.channelChoices(selectedChannel)
    val modes = WifiSecurity.wifiModeChoices(selectedMode)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        title = {
            Text(
                text = "Канал и режим Wi-Fi",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Канал",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    channels.forEach { (code, label) ->
                        FilterChip(
                            selected = selectedChannel == code,
                            enabled = !isBusy,
                            onClick = { selectedChannel = code },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BlueMuted,
                                selectedLabelColor = CyanAccent
                            ),
                            modifier = Modifier.testTag("wifi_channel_chip_$code")
                        )
                    }
                }
                Text(
                    text = "Режим (802.11)",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    modes.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            enabled = !isBusy,
                            onClick = { selectedMode = mode },
                            label = { Text(mode) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BlueMuted,
                                selectedLabelColor = CyanAccent
                            ),
                            modifier = Modifier.testTag("wifi_mode_chip_${mode.replace('.', '_').replace('/', '_')}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedChannel, selectedMode) },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                modifier = Modifier.testTag("wifi_channel_save_button")
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = CyanAccent)
            }
        },
        modifier = Modifier.testTag("wifi_channel_dialog")
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuestWifiDurationDialog(
    currentHours: Int?,
    isBusy: Boolean,
    onSelectDuration: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    val options = listOf(
        0 to "Без ограничения",
        4 to "4 часа",
        8 to "8 часов",
        24 to "24 часа"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        title = {
            Text(
                text = "Время работы гостевого Wi-Fi",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (hours, label) ->
                    FilterChip(
                        selected = currentHours == hours,
                        enabled = !isBusy,
                        onClick = { onSelectDuration(hours) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BlueMuted,
                            selectedLabelColor = CyanAccent
                        ),
                        modifier = Modifier.testTag("guest_duration_chip_$hours")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = CyanAccent)
            }
        },
        modifier = Modifier.testTag("wifi_guest_duration_dialog")
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MacFilterManageDialog(
    isAuthenticated: Boolean,
    controlState: RouterControlState,
    onSaveMacFilter: (modeCode: String, macList: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    var selectedMode by remember(controlState.macFilterModeCode) {
        mutableStateOf(controlState.macFilterModeCode ?: "0")
    }
    val macEntries = remember(controlState.macFilterEntries) {
        mutableStateListOf<String>().apply { addAll(controlState.macFilterEntries) }
    }
    var newMacInput by remember { mutableStateOf("") }
    var macError by remember { mutableStateOf<String?>(null) }
    val macRegex = remember { Regex("^([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}$") }

    val modes = listOf(
        "0" to "Выкл",
        "1" to "Белый список",
        "2" to "Чёрный список"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        title = {
            Text(
                text = "Управление MAC-фильтром",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    !isAuthenticated -> {
                        Text(
                            text = "Выполните вход администратора для управления MAC-фильтром.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    controlState.isBusy && controlState.macFilterMode == null -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = CyanAccent)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Загрузка правил…", color = TextSecondary)
                        }
                    }
                    else -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            modes.forEach { (code, label) ->
                                FilterChip(
                                    selected = selectedMode == code,
                                    onClick = { selectedMode = code },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BlueMuted,
                                        selectedLabelColor = CyanAccent
                                    ),
                                    modifier = Modifier.testTag("mac_filter_mode_chip_$code")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newMacInput,
                                onValueChange = {
                                    newMacInput = it
                                    macError = null
                                },
                                label = { Text("AA:BB:CC:DD:EE:FF") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mac_filter_new_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val candidate = newMacInput.trim().uppercase().replace('-', ':')
                                    if (!macRegex.matches(candidate)) {
                                        macError = "Неверный формат MAC"
                                    } else if (!macEntries.contains(candidate)) {
                                        macEntries.add(candidate)
                                        newMacInput = ""
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("mac_filter_add_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Добавить", tint = CyanAccent)
                            }
                        }
                        macError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = StatusError)
                        }

                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        if (macEntries.isEmpty()) {
                            Text(
                                text = controlState.macFilterFetchMessage ?: "Список MAC-адресов пуст.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        } else {
                            macEntries.forEach { mac ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = mac, style = MonoTextStyle, color = CyanAccent)
                                    IconButton(
                                        onClick = { macEntries.remove(mac) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Удалить $mac",
                                            tint = StatusError
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isAuthenticated) {
                Button(
                    onClick = {
                        onSaveMacFilter(selectedMode, macEntries.toList())
                        onDismiss()
                    },
                    enabled = !controlState.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                    modifier = Modifier.testTag("mac_filter_save_button")
                ) {
                    Text("Сохранить")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = CyanAccent)
            }
        },
        modifier = Modifier.testTag("wifi_mac_filter_dialog")
    )
}
