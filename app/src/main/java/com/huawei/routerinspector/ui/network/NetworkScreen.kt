package com.huawei.routerinspector.ui.network

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.data.repository.LteBandMask
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.RadioSignalInfo
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.CircularSignalGauge
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.ProvenanceBadge
import com.huawei.routerinspector.ui.components.SettingsRow
import com.huawei.routerinspector.ui.components.computeSignalColor
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkScreen(
    snapshot: DiagnosticSnapshot,
    controlState: RouterControlState = RouterControlState(),
    onToggleMobileData: (Boolean) -> Unit = {},
    onSetNetworkMode: (String) -> Unit = {},
    onSetLteBandLock: (networkMode: String, networkBand: String?, bands: List<String>) -> Unit = { _, _, _ -> },
    onSetConnectMode: (autoConnect: Boolean, idleTimeoutMinutes: Int?) -> Unit = { _, _ -> },
    onLoadApnProfiles: () -> Unit = {},
    onSelectApnProfile: (String) -> Unit = {},
    onSearchPlmn: () -> Unit = {},
    onRegisterPlmn: (manual: Boolean, numeric: String?, rat: String?) -> Unit = { _, _, _ -> },
    onLoadPinStatus: () -> Unit = {},
    onOperatePin: (operateType: Int, pin: String?, newPin: String?, puk: String?) -> Unit = { _, _, _, _ -> },
    onLoadApnRetry: () -> Unit = {},
    onLoadHiddenNetwork: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val mobile = snapshot.mobileNetwork
    val signal = snapshot.radioSignal
    val monitoring = snapshot.monitoringStatus
    val unavailableText = if (isAuthenticated) "Недоступно" else "Требуется вход"
    var lteExpanded by remember { mutableStateOf(false) }
    var selectedLteBands by remember(controlState.lteBandHex) {
        val decoded = LteBandMask.decodeSelectedBands(controlState.lteBandHex)
        mutableStateOf((decoded.ifEmpty { listOf("ALL") }).toSet())
    }
    var autoConnectDraft by remember(controlState.connectModeAuto) {
        mutableStateOf(controlState.connectModeAuto ?: true)
    }
    var idleMinutesDraft by remember(controlState.connectModeIdleMinutes) {
        mutableStateOf(controlState.connectModeIdleMinutes ?: 0)
    }
    var pendingNetworkMode by remember { mutableStateOf<String?>(null) }
    var showBandLockConfirm by remember { mutableStateOf(false) }
    var showConnectModeConfirm by remember { mutableStateOf(false) }
    var showApnDialog by remember { mutableStateOf(false) }
    var showPlmnDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }

    pendingNetworkMode?.let { requestedMode ->
        AlertDialog(
            onDismissRequest = { pendingNetworkMode = null },
            title = { Text("Подтвердить смену режима сети") },
            text = { Text("Роутер изменит режим мобильной сети на $requestedMode. Соединение может временно прерваться.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingNetworkMode = null
                    onSetNetworkMode(requestedMode)
                }) { Text("Подтвердить") }
            },
            dismissButton = { TextButton(onClick = { pendingNetworkMode = null }) { Text("Отмена") } }
        )
    }

    if (showBandLockConfirm) {
        AlertDialog(
            onDismissRequest = { showBandLockConfirm = false },
            title = { Text("Подтвердить LTE Band Lock") },
            text = {
                Text(
                    "Будет отправлена маска LTE: ${LteBandMask.calculate(selectedLteBands.toList())}. " +
                        "Неверный выбор диапазонов может ухудшить или прервать связь."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBandLockConfirm = false
                    onSetLteBandLock(
                        controlState.networkModeCode ?: "03",
                        controlState.networkBandHex,
                        selectedLteBands.toList()
                    )
                }) { Text("Применить") }
            },
            dismissButton = { TextButton(onClick = { showBandLockConfirm = false }) { Text("Отмена") } }
        )
    }

    if (showConnectModeConfirm) {
        AlertDialog(
            onDismissRequest = { showConnectModeConfirm = false },
            title = { Text("Подтвердить режим подключения") },
            text = {
                Text(
                    "Автоподключение: ${if (autoConnectDraft) "включено" else "выключено"}. " +
                        "Таймаут простоя: $idleMinutesDraft мин."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConnectModeConfirm = false
                    onSetConnectMode(autoConnectDraft, idleMinutesDraft)
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { showConnectModeConfirm = false }) { Text("Отмена") } }
        )
    }

    if (showPinDialog) {
        SimPinDialog(
            isAuthenticated = isAuthenticated,
            controlState = controlState,
            onOperatePin = onOperatePin,
            onDismiss = { showPinDialog = false }
        )
    }

    if (showApnDialog) {
        ApnProfilesDialog(
            isAuthenticated = isAuthenticated,
            controlState = controlState,
            onSelectProfile = onSelectApnProfile,
            onDismiss = { showApnDialog = false }
        )
    }

    if (showPlmnDialog) {
        PlmnOperatorDialog(
            isAuthenticated = isAuthenticated,
            controlState = controlState,
            onSearchPlmn = onSearchPlmn,
            onSelectOperator = { manual, numeric, rat ->
                onRegisterPlmn(manual, numeric, rat)
            },
            onDismiss = { showPlmnDialog = false }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("network_screen_list"),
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
                Column {
                    Text(
                        text = "Мобильная сеть",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Сигнал LTE/3G, оператор и параметры WAN",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                NextGenIconBadge(
                    icon = Icons.Filled.CellTower,
                    accentColor = CyanAccent,
                    size = 42.dp,
                    iconSize = 22.dp
                )
            }
        }

        // 2. Circular Signal Gauge + Operator & Service Status
        item {
            val gaugeInfo = computeGaugeDisplay(mobile, signal, isAuthenticated)
            InspectorCard(highlighted = gaugeInfo.hasData) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularSignalGauge(
                        primarySignalText = gaugeInfo.primaryText,
                        qualityText = gaugeInfo.qualityLabel,
                        progressFraction = gaugeInfo.progress,
                        activeBars = gaugeInfo.bars,
                        accentColor = gaugeInfo.accentColor,
                        hasData = gaugeInfo.hasData,
                        networkTypeBadge = shortNetBadge(mobile.networkType)
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = mobile.networkType ?: unavailableText,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (mobile.networkType != null) TextPrimary else TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = mobile.operatorName ?: unavailableText,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (mobile.operatorName != null) CyanAccent else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val dotColor = when (mobile.internetConnected) {
                                true -> StatusSuccess
                                false -> StatusError
                                null -> TextSecondary
                            }
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = mobile.connectionStatus ?: gaugeInfo.qualityLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = dotColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 3. Fixed-height Network & Radio Parameters List
        item {
            val radioSummary = listOfNotNull(
                signal.rsrpDbm?.let { "RSRP $it" },
                signal.rsrqDb?.let { "RSRQ $it" },
                signal.sinrDb?.let { "SINR $it" }
            ).joinToString(" / ").ifBlank { unavailableText }

            val cellSummary = listOfNotNull(
                signal.cellId,
                signal.pci?.let { "PCI $it" },
                signal.lteBand
            ).joinToString(" / ").ifBlank { unavailableText }

            InspectorCard(contentPadding = 0.dp) {
                SettingsRow(
                    icon = Icons.Filled.CheckCircle,
                    title = "Регистрация",
                    value = mobile.registrationState ?: unavailableText,
                    iconTint = if (mobile.internetConnected == true) StatusSuccess else CyanAccent,
                    valueColor = if (mobile.internetConnected == true) StatusSuccess else TextPrimary
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.SwapHoriz,
                    title = "Роуминг",
                    value = mobile.roamingStatus ?: unavailableText,
                    iconTint = BlueAccent
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.SimCard,
                    title = "Состояние SIM",
                    value = mobile.simStatus ?: unavailableText,
                    iconTint = if (mobile.simStatus == "SIM-карта установлена") StatusSuccess else TextSecondary
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.Sensors,
                    title = "RSRP / RSRQ / SINR",
                    value = radioSummary,
                    iconTint = CyanAccent,
                    monospaceValue = signal.available,
                    valueColor = if (signal.available) CyanAccent else TextSecondary
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.GridView,
                    title = "Cell ID / PCI / Band",
                    value = cellSummary,
                    iconTint = PurpleAccent,
                    monospaceValue = signal.cellId != null || signal.pci != null
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.Tune,
                    title = "Профили APN",
                    value = when {
                        controlState.apnProfiles.isNotEmpty() -> "${controlState.apnProfiles.size} пров."
                        isAuthenticated -> "Выбрать"
                        else -> "Требуется вход"
                    },
                    iconTint = CyanAccent,
                    valueColor = if (isAuthenticated) CyanAccent else TextSecondary,
                    onClick = {
                        if (isAuthenticated) onLoadApnProfiles()
                        showApnDialog = true
                    },
                    testTag = "network_apn_profiles_row"
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.NetworkCheck,
                    title = "Список PLMN",
                    value = when {
                        controlState.plmnList.isNotEmpty() -> "${controlState.plmnList.size} опер."
                        isAuthenticated -> "Поиск"
                        else -> "Требуется вход"
                    },
                    iconTint = PurpleAccent,
                    valueColor = if (isAuthenticated) CyanAccent else TextSecondary,
                    onClick = { showPlmnDialog = true },
                    testTag = "network_plmn_row"
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.Lock,
                    title = "PIN-код SIM",
                    value = when {
                        !isAuthenticated -> "Требуется вход"
                        controlState.pinStatus?.pinEnabled == true -> "Запрос включён"
                        controlState.pinStatus?.pinEnabled == false -> "Запрос выключен"
                        controlState.pinStatus?.message != null -> controlState.pinStatus.message
                        else -> "Настроить"
                    },
                    iconTint = PurpleAccent,
                    valueColor = if (isAuthenticated) CyanAccent else TextSecondary,
                    onClick = {
                        if (isAuthenticated) onLoadPinStatus()
                        showPinDialog = true
                    },
                    testTag = "network_pin_row"
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.Sync,
                    title = "APN retry",
                    value = controlState.apnRetry ?: if (isAuthenticated) "Загрузить" else "Требуется вход",
                    iconTint = BlueAccent,
                    valueColor = if (isAuthenticated) TextPrimary else TextSecondary,
                    onClick = if (isAuthenticated) onLoadApnRetry else null,
                    testTag = "network_apn_retry_row"
                )
                mobile.networkMode?.let { mode ->
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.CellTower,
                        title = "Режим сети",
                        value = mode,
                        iconTint = BlueAccent
                    )
                }
            }
        }

        // 3b. Mobile Data & Network Mode Controls (Authenticated)
        if (isAuthenticated) {
            item {
                val mobileDataChecked = controlState.mobileDataEnabled ?: (mobile.internetConnected == true)
                val activeMode = controlState.networkModeCode
                val modeOptions = listOf(
                    "Авто" to "00",
                    "4G" to "03",
                    "3G" to "02",
                    "2G" to "01"
                )

                InspectorCard {
                    SettingsRow(
                        icon = Icons.Filled.CellTower,
                        title = "Мобильные данные",
                        value = when (controlState.mobileDataEnabled) {
                            true -> "Вкл"
                            false -> "Выкл"
                            null -> null
                        },
                        iconTint = CyanAccent,
                        trailing = {
                            Switch(
                                checked = mobileDataChecked,
                                onCheckedChange = onToggleMobileData,
                                enabled = !controlState.isBusy,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = TextPrimary,
                                    checkedTrackColor = CyanAccent,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = palette.secondarySurface
                                ),
                                modifier = Modifier.testTag("network_mobile_data_switch")
                            )
                        },
                        modifier = Modifier.padding(horizontal = 0.dp)
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = palette.borderSubtle.copy(alpha = 0.65f)
                    )
                    Text(
                        text = "Режим сети",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        modeOptions.forEach { (label, code) ->
                            val isSelected = when (code) {
                                "00" -> activeMode == "00" || activeMode == "030201" ||
                                    (activeMode == null && mobile.networkMode?.contains("Авто", ignoreCase = true) == true)
                                else -> activeMode == code
                            }
                            FilterChip(
                                selected = isSelected,
                                enabled = !controlState.isBusy,
                                onClick = { pendingNetworkMode = code },
                                label = {
                                    Text(
                                        text = label,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BlueMuted,
                                    selectedLabelColor = CyanAccent,
                                    containerColor = palette.secondarySurface.copy(alpha = 0.72f),
                                    labelColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("network_mode_chip_$code")
                            )
                        }
                    }
                }
            }
        }

        // 3c. LTE Band Lock and dial-up connection settings (ported from web NetworkScreen)
        if (isAuthenticated) {
            item {
                InspectorCard {
                    Text(
                        text = "LTE Band Lock",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                    KeyValueRow(
                        "Активные диапазоны",
                        LteBandMask.formatBandMaskSummary(controlState.lteBandHex),
                        monospaceValue = true
                    )
                    KeyValueRow(
                        "NetworkBand",
                        controlState.networkBandHex ?: "—",
                        monospaceValue = true
                    )
                    Text(
                        text = "Выберите диапазоны LTE. Неподтверждённые роутером диапазоны не считаются поддерживаемыми.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedLteBands.contains("ALL"),
                            onClick = { selectedLteBands = setOf("ALL") },
                            label = { Text("Все") },
                            modifier = Modifier.testTag("network_lte_band_all")
                        )
                        LteBandMask.supportedBands.forEach { band ->
                            val selected = selectedLteBands.contains("ALL") || selectedLteBands.contains(band.id)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedLteBands = if (selectedLteBands.contains("ALL")) {
                                        setOf(band.id)
                                    } else if (selected) {
                                        (selectedLteBands - band.id).ifEmpty { setOf("ALL") }
                                    } else {
                                        selectedLteBands + band.id
                                    }
                                },
                                label = { Text(band.id) },
                                modifier = Modifier.testTag("network_lte_band_${band.id}")
                            )
                        }
                    }
                    if (controlState.networkModeList.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Поддерживаемые режимы сети",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            controlState.networkModeList.take(8).forEach { (key, value) ->
                                KeyValueRow(key, value, monospaceValue = true)
                            }
                        }
                    }
                    Button(
                        onClick = { showBandLockConfirm = true },
                        enabled = !controlState.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent),
                        modifier = Modifier.fillMaxWidth().testTag("network_apply_lte_band_lock")
                    ) {
                        Text("Применить LTE Band Lock", color = Color.White)
                    }
                }
            }
            item {
                InspectorCard {
                    Text(
                        text = "Режим подключения (Dial-Up)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Автоматическое подключение", color = TextPrimary)
                            Text(
                                "Подключать мобильную сеть автоматически",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = autoConnectDraft,
                            onCheckedChange = { autoConnectDraft = it },
                            enabled = !controlState.isBusy
                        )
                    }
                    Text("Таймаут отключения при простое", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "Не отключать (0 мин)", 5 to "5 мин", 10 to "10 мин", 15 to "15 мин", 30 to "30 мин", 60 to "60 мин")
                            .forEach { (minutes, label) ->
                                FilterChip(
                                    selected = idleMinutesDraft == minutes,
                                    onClick = { idleMinutesDraft = minutes },
                                    label = { Text(label) }
                                )
                            }
                    }
                    Button(
                        onClick = { showConnectModeConfirm = true },
                        enabled = !controlState.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = BlueAccent),
                        modifier = Modifier.fillMaxWidth().testTag("network_save_connect_mode")
                    ) {
                        Text("Сохранить режим подключения", color = Color.White)
                    }
                }
            }
        }

        // 4. WAN, IPv6, Gateway & DNS
        item {
            val wanIp = mobile.wanIpAddress ?: monitoring.wanIpAddress
            val wanIp6 = mobile.wanIpv6Address ?: monitoring.wanIpv6Address
            val gw = mobile.defaultGateway ?: monitoring.defaultGateway
            val dns = mobile.primaryDns ?: monitoring.primaryDns ?: mobile.dnsServers ?: monitoring.dnsServers

            InspectorCard(contentPadding = 0.dp) {
                SettingsRow(
                    icon = Icons.Filled.Public,
                    title = "WAN IPv4",
                    value = wanIp ?: unavailableText,
                    iconTint = BlueAccent,
                    monospaceValue = wanIp != null,
                    valueColor = if (wanIp != null) TextPrimary else TextSecondary
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.SettingsEthernet,
                    title = "WAN IPv6",
                    value = wanIp6 ?: unavailableText,
                    iconTint = PurpleAccent,
                    monospaceValue = wanIp6 != null
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.Router,
                    title = "Шлюз",
                    value = gw ?: unavailableText,
                    iconTint = CyanAccent,
                    monospaceValue = gw != null
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.Dns,
                    title = "DNS",
                    value = dns ?: unavailableText,
                    iconTint = BlueAccent,
                    monospaceValue = dns != null
                )
            }
        }

        // 5. Expandable LTE Signal Parameters
        item {
            InspectorCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { lteExpanded = !lteExpanded }
                        .testTag("toggle_lte_params_button"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Подробные радиопараметры",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        ProvenanceBadge(
                            provenance = if (signal.available) {
                                ProvenanceTag.CONFIRMED_ON_ROUTER
                            } else {
                                ProvenanceTag.NOT_ESTABLISHED
                            }
                        )
                    }
                    Icon(
                        imageVector = if (lteExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (lteExpanded) "Свернуть" else "Развернуть",
                        tint = TextSecondary
                    )
                }

                AnimatedVisibility(visible = lteExpanded) {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        HorizontalDivider(color = palette.borderSubtle)
                        Spacer(modifier = Modifier.height(6.dp))

                        KeyValueRow(
                            "RSSI",
                            signal.rssiRaw ?: signal.rssiDbm?.let { "$it дБм" } ?: unavailableText,
                            monospaceValue = signal.rssiRaw != null || signal.rssiDbm != null
                        )
                        KeyValueRow(
                            "RSRP",
                            signal.rsrpRaw ?: signal.rsrpDbm?.let { "$it дБм" } ?: unavailableText,
                            monospaceValue = signal.rsrpRaw != null || signal.rsrpDbm != null
                        )
                        KeyValueRow(
                            "RSRQ",
                            signal.rsrqRaw ?: signal.rsrqDb?.let { "$it дБ" } ?: unavailableText,
                            monospaceValue = signal.rsrqRaw != null || signal.rsrqDb != null
                        )
                        KeyValueRow(
                            "SINR",
                            signal.sinrRaw ?: signal.sinrDb?.let { "$it дБ" } ?: unavailableText,
                            monospaceValue = signal.sinrRaw != null || signal.sinrDb != null
                        )
                        KeyValueRow("Cell ID", signal.cellId ?: unavailableText, monospaceValue = signal.cellId != null)
                        KeyValueRow("PCI", signal.pci ?: unavailableText, monospaceValue = signal.pci != null)
                        KeyValueRow("TAC", signal.tac ?: unavailableText, monospaceValue = signal.tac != null)
                        KeyValueRow("LAC", signal.lac ?: unavailableText, monospaceValue = signal.lac != null)
                        KeyValueRow("EARFCN", signal.earfcn ?: unavailableText, monospaceValue = signal.earfcn != null)
                        KeyValueRow(
                            "MCC / MNC",
                            if (mobile.mcc != null && mobile.mnc != null) "${mobile.mcc} / ${mobile.mnc}" else unavailableText,
                            monospaceValue = mobile.mcc != null
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = signal.notConfirmedInDexNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // 5b. Hidden radio and modem settings
        item {
            InspectorCard(contentPadding = 0.dp) {
                SettingsRow(
                    icon = Icons.Filled.CellTower,
                    title = "Соседние соты / CS/PS",
                    value = if (controlState.cellInfo.isNotEmpty()) "${controlState.cellInfo.size} полей" else if (isAuthenticated) "Загрузить" else "Требуется вход",
                    iconTint = CyanAccent,
                    onClick = if (isAuthenticated) onLoadHiddenNetwork else null,
                    testTag = "network_hidden_cell_info_row"
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.Info,
                    title = "Режим автоподключения",
                    value = controlState.connectMode ?: if (isAuthenticated) "Загрузить" else "Требуется вход",
                    iconTint = BlueAccent,
                    onClick = if (isAuthenticated) onLoadHiddenNetwork else null,
                    testTag = "network_hidden_connect_mode_row"
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.SimCard,
                    title = "SIM-Lock",
                    value = when {
                        !isAuthenticated -> "Требуется вход"
                        controlState.simLockStatus != null -> "${controlState.simLockStatus}${controlState.simLockAttempts?.let { " • $it попыток" } ?: ""}"
                        else -> "Загрузить"
                    },
                    iconTint = PurpleAccent,
                    onClick = if (isAuthenticated) onLoadHiddenNetwork else null,
                    testTag = "network_hidden_simlock_row"
                )
                controlState.cspsState?.let { csps ->
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    SettingsRow(
                        icon = Icons.Filled.NetworkCheck,
                        title = "CS/PS статус",
                        value = csps,
                        iconTint = CyanAccent
                    )
                }
            }
        }

        // 6. Advisory Banner
        item {
            val infoMsg = buildNetworkAdvisoryMessage(mobile, signal, isAuthenticated)
            InspectorCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NextGenIconBadge(
                        icon = Icons.Filled.Info,
                        accentColor = CyanAccent,
                        size = 32.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = infoMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

private data class GaugeDisplay(
    val primaryText: String,
    val qualityLabel: String,
    val progress: Float,
    val bars: Int,
    val accentColor: Color,
    val hasData: Boolean
)

private fun computeGaugeDisplay(
    mobile: MobileNetworkInfo,
    signal: RadioSignalInfo,
    isAuthenticated: Boolean
): GaugeDisplay {
    val rsrp = signal.rsrpDbm
    val rssi = signal.rssiDbm
    val bars = mobile.signalBars

    return when {
        rsrp != null -> {
            val quality = when {
                rsrp >= -80 -> "Отличный сигнал"
                rsrp >= -95 -> "Хороший сигнал"
                rsrp >= -108 -> "Средний сигнал"
                else -> "Слабый сигнал"
            }
            val barCount = bars ?: when {
                rsrp >= -80 -> 5
                rsrp >= -90 -> 4
                rsrp >= -100 -> 3
                rsrp >= -110 -> 2
                else -> 1
            }
            val maxBars = (mobile.maxSignalBars ?: 5).coerceAtLeast(1)
            val progress = (barCount.coerceIn(0, maxBars).toFloat() / maxBars.toFloat()).coerceIn(0f, 1f)
            GaugeDisplay(
                primaryText = "$rsrp дБм",
                qualityLabel = quality,
                progress = progress,
                bars = barCount,
                accentColor = computeSignalColor(rsrp, null, barCount),
                hasData = true
            )
        }
        rssi != null -> {
            val quality = when {
                rssi >= -70 -> "Отличный сигнал"
                rssi >= -85 -> "Хороший сигнал"
                rssi >= -95 -> "Средний сигнал"
                else -> "Слабый сигнал"
            }
            val barCount = bars ?: when {
                rssi >= -65 -> 5
                rssi >= -75 -> 4
                rssi >= -85 -> 3
                rssi >= -95 -> 2
                else -> 1
            }
            val maxBars = (mobile.maxSignalBars ?: 5).coerceAtLeast(1)
            val progress = (barCount.coerceIn(0, maxBars).toFloat() / maxBars.toFloat()).coerceIn(0f, 1f)
            GaugeDisplay(
                primaryText = "$rssi дБм",
                qualityLabel = quality,
                progress = progress,
                bars = barCount,
                accentColor = computeSignalColor(null, rssi, barCount),
                hasData = true
            )
        }
        bars != null -> {
            val maxBars = (mobile.maxSignalBars ?: 5).coerceAtLeast(1)
            val progress = (bars.coerceIn(0, maxBars).toFloat() / maxBars.toFloat()).coerceIn(0f, 1f)
            val quality = when {
                bars >= 4 -> "Хороший сигнал"
                bars == 3 -> "Средний сигнал"
                bars >= 1 -> "Слабый сигнал"
                else -> "Нет сигнала"
            }
            GaugeDisplay(
                primaryText = "$bars / $maxBars",
                qualityLabel = quality,
                progress = progress,
                bars = bars,
                accentColor = computeSignalColor(null, null, bars),
                hasData = true
            )
        }
        else -> GaugeDisplay(
            primaryText = "—",
            qualityLabel = if (isAuthenticated) "Сигнал недоступен" else "Требуется вход",
            progress = 0f,
            bars = 0,
            accentColor = BlueAccent,
            hasData = false
        )
    }
}

private fun shortNetBadge(networkType: String?): String? {
    if (networkType.isNullOrBlank()) return null
    return when {
        networkType.contains("5G", ignoreCase = true) -> "5G"
        networkType.contains("4G+", ignoreCase = true) || networkType.contains("LTE-A", ignoreCase = true) -> "4G+"
        networkType.contains("4G", ignoreCase = true) || networkType.contains("LTE", ignoreCase = true) -> "4G"
        networkType.contains("3G", ignoreCase = true) || networkType.contains("HSPA", ignoreCase = true) || networkType.contains("UMTS", ignoreCase = true) -> "3G"
        networkType.contains("2G", ignoreCase = true) || networkType.contains("GSM", ignoreCase = true) -> "2G"
        else -> networkType.take(5)
    }
}

private fun buildNetworkAdvisoryMessage(
    mobile: MobileNetworkInfo,
    signal: RadioSignalInfo,
    isAuthenticated: Boolean
): String {
    if (!isAuthenticated) {
        return "Выполните вход администратора, чтобы получить сведения об операторе, WAN IP и LTE-сигнале."
    }
    if (!mobile.available && !signal.available) {
        return mobile.unavailableReason ?: "Данные мобильной сети и радиосигнала не предоставляются этой прошивкой."
    }
    val rsrp = signal.rsrpDbm
    return when {
        rsrp != null && rsrp >= -90 -> "Соединение стабильно и работает в норме"
        rsrp != null && rsrp >= -105 -> "Сигнал удовлетворительный, возможны колебания скорости"
        rsrp != null -> "Слабый сигнал LTE ($rsrp дБм) — рекомендуется переместить роутер ближе к окну"
        mobile.internetConnected == true -> "Мобильное подключение активно"
        else -> "Данные мобильной сети обновлены"
    }
}
