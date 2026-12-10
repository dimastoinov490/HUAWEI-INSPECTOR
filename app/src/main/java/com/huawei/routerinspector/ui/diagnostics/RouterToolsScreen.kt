package com.huawei.routerinspector.ui.diagnostics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.data.repository.NetworkToolResult
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.SettingsRow
import com.huawei.routerinspector.ui.components.TileShape
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@Composable
fun RouterToolsScreen(
    snapshot: DiagnosticSnapshot,
    controlState: RouterControlState,
    onRunPing: (String) -> Unit,
    onRunTraceroute: (String) -> Unit,
    onRunOneKeyDiag: () -> Unit,
    onSetDhcpEnabled: (Boolean) -> Unit,
    onSetFirewallEnabled: (Boolean) -> Unit,
    onSetDmzSettings: (Boolean, String) -> Unit,
    onSetUpnpEnabled: (Boolean) -> Unit,
    onSetNatType: (String) -> Unit = {},
    onSetSipAlg: (Boolean) -> Unit = {},
    onSetHttpsRemote: (Boolean) -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    onLoadAdvancedNetwork: () -> Unit = {},
    onLoadSystemLog: () -> Unit = {},
    onLoadHiddenTools: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val sec = controlState.securityAndDhcp

    var hostInput by remember { mutableStateOf("8.8.8.8") }
    var dmzIpInput by remember(sec.dmzIpAddress) { mutableStateOf(sec.dmzIpAddress ?: "192.168.8.100") }
    var showFirewallOffConfirm by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    if (showFirewallOffConfirm) {
        AlertDialog(
            onDismissRequest = { showFirewallOffConfirm = false },
            containerColor = palette.cardSurface,
            title = {
                Text(
                    text = "Отключить Firewall роутера?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Отключение межсетевого экрана снижает защиту подключённых устройств от входящих сетевых угроз.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFirewallOffConfirm = false
                        onSetFirewallEnabled(false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError, contentColor = TextPrimary),
                    modifier = Modifier.testTag("firewall_disable_confirm_button")
                ) {
                    Text("Отключить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFirewallOffConfirm = false }) {
                    Text("Отмена", color = CyanAccent)
                }
            },
            modifier = Modifier.testTag("tools_firewall_confirm_dialog")
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("router_tools_screen_list"),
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
                            .testTag("tools_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = TextPrimary)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "Сетевые инструменты",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Ping, Traceroute, DHCP и безопасность",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                NextGenIconBadge(icon = Icons.Filled.Build, accentColor = CyanAccent, size = 42.dp, iconSize = 22.dp)
            }
        }

        // Network Diagnostics Tools
        item {
            InspectorCard {
                SectionHeader(
                    title = "Диагностика сети роутера",
                    subtitle = "Выполнение команд на самом роутере Huawei",
                    icon = Icons.Filled.MonitorHeart,
                    accentColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    label = { Text("Целевой хост / IP") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tools_host_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onRunPing(hostInput.trim().ifEmpty { "8.8.8.8" }) },
                        enabled = isAuthenticated && !controlState.isRunningTool && !controlState.isBusy,
                        shape = TileShape,
                        colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("tools_ping_button")
                    ) {
                        Text("Ping")
                    }
                    OutlinedButton(
                        onClick = { onRunTraceroute(hostInput.trim().ifEmpty { "8.8.8.8" }) },
                        enabled = isAuthenticated && !controlState.isRunningTool && !controlState.isBusy,
                        shape = TileShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("tools_traceroute_button")
                    ) {
                        Text("Traceroute", color = CyanAccent)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRunOneKeyDiag,
                    enabled = isAuthenticated && !controlState.isRunningTool && !controlState.isBusy,
                    shape = TileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tools_onekey_button")
                ) {
                    Text("Диагностика в 1 клик (onekey_diag)", color = CyanAccent)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onCheckUpdates,
                    enabled = isAuthenticated && !controlState.isRunningTool && !controlState.isBusy,
                    shape = TileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tools_check_updates_button")
                ) {
                    Text("Проверить обновления прошивки", color = CyanAccent)
                }
                controlState.updateCheckMessage?.let { message ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                if (controlState.isRunningTool) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = CyanAccent)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Выполняется запрос на роутере…", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }

        listOfNotNull(controlState.pingResult, controlState.tracerouteResult, controlState.oneKeyDiagResult).forEach { result ->
            item {
                ToolResultCard(result)
            }
        }

        // Security & LAN Toggles
        item {
            InspectorCard(contentPadding = 0.dp) {
                SettingsRow(
                    icon = Icons.Filled.Router,
                    title = "DHCP-сервер",
                    value = sec.dhcpStartIp?.let { "$it – ${sec.dhcpEndIp ?: ""}" },
                    iconTint = CyanAccent,
                    trailing = {
                        Switch(
                            checked = sec.dhcpEnabled == true,
                            onCheckedChange = onSetDhcpEnabled,
                            enabled = isAuthenticated && !controlState.isBusy,
                            colors = SwitchDefaults.colors(checkedThumbColor = TextPrimary, checkedTrackColor = CyanAccent),
                            modifier = Modifier.testTag("tools_dhcp_switch")
                        )
                    }
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.Shield,
                    title = "Межсетевой экран (Firewall)",
                    iconTint = PurpleAccent,
                    trailing = {
                        Switch(
                            checked = sec.firewallEnabled == true,
                            onCheckedChange = { enable ->
                                if (enable) onSetFirewallEnabled(true) else showFirewallOffConfirm = true
                            },
                            enabled = isAuthenticated && !controlState.isBusy,
                            colors = SwitchDefaults.colors(checkedThumbColor = TextPrimary, checkedTrackColor = CyanAccent),
                            modifier = Modifier.testTag("tools_firewall_switch")
                        )
                    }
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.SettingsEthernet,
                    title = "UPnP",
                    iconTint = BlueAccent,
                    trailing = {
                        Switch(
                            checked = sec.upnpEnabled == true,
                            onCheckedChange = onSetUpnpEnabled,
                            enabled = isAuthenticated && !controlState.isBusy,
                            colors = SwitchDefaults.colors(checkedThumbColor = TextPrimary, checkedTrackColor = CyanAccent),
                            modifier = Modifier.testTag("tools_upnp_switch")
                        )
                    }
                )
            }
        }

        // NAT, SIP ALG and remote HTTPS controls
        item {
            InspectorCard {
                SectionHeader(
                    title = "NAT, SIP ALG и удалённый доступ",
                    subtitle = "Параметры маршрутизации и защиты",
                    icon = Icons.Filled.Shield,
                    accentColor = PurpleAccent
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Тип NAT (/api/security/nat)", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = when (controlState.natType) {
                            "0" -> "Symmetric (0)"
                            "1" -> "Cone (1)"
                            else -> controlState.natType ?: "Не получено"
                        },
                        color = CyanAccent,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = controlState.natType == "0",
                        onClick = { onSetNatType("0") },
                        enabled = isAuthenticated && !controlState.isBusy,
                        label = { Text("Symmetric NAT (0)") },
                        modifier = Modifier.testTag("tools_nat_symmetric_chip")
                    )
                    FilterChip(
                        selected = controlState.natType == "1",
                        onClick = { onSetNatType("1") },
                        enabled = isAuthenticated && !controlState.isBusy,
                        label = { Text("Cone NAT (1)") },
                        modifier = Modifier.testTag("tools_nat_cone_chip")
                    )
                }
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SIP ALG (/api/security/sip)", color = TextPrimary)
                        Text("Шлюз VoIP/SIP-трафика", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = controlState.sipAlgEnabled == true,
                        onCheckedChange = onSetSipAlg,
                        enabled = isAuthenticated && !controlState.isBusy && controlState.sipAlgEnabled != null,
                        modifier = Modifier.testTag("tools_sip_alg_switch")
                    )
                }
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Удалённый HTTPS (/api/security/https-remote)", color = TextPrimary)
                        Text("Доступ к панели управления со стороны WAN", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = controlState.httpsRemoteEnabled == true,
                        onCheckedChange = onSetHttpsRemote,
                        enabled = isAuthenticated && !controlState.isBusy && controlState.httpsRemoteEnabled != null,
                        modifier = Modifier.testTag("tools_https_remote_switch")
                    )
                }
                OutlinedButton(
                    onClick = onLoadHiddenTools,
                    enabled = isAuthenticated && !controlState.isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("tools_load_hidden_settings_button")
                ) {
                    Text("Обновить параметры")
                }
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                SettingsRow(
                    icon = Icons.Filled.Info,
                    title = "Режим разработчика",
                    value = controlState.developerModeStatus ?: if (isAuthenticated) "Проверить" else "Требуется вход",
                    iconTint = CyanAccent,
                    onClick = if (isAuthenticated) onLoadHiddenTools else null,
                    testTag = "tools_hidden_developer_row"
                )
            }
        }

        // Advanced network pages
        item {
            InspectorCard {
                SectionHeader(
                    title = "Расширенная сеть",
                    subtitle = "Страницы прошивки; часть может быть не поддержана",
                    icon = Icons.Filled.Dns,
                    accentColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onLoadAdvancedNetwork,
                    enabled = isAuthenticated && !controlState.isBusy,
                    shape = TileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tools_advanced_network_load_button")
                ) {
                    Text("Прочитать разделы сети", color = CyanAccent)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onLoadSystemLog,
                    enabled = isAuthenticated && !controlState.isBusy,
                    shape = TileShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tools_system_log_load_button")
                ) {
                    Text("Загрузить системный лог", color = TextPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (controlState.advancedNetwork.isEmpty()) {
                    Text(
                        text = "Нажмите кнопку, чтобы прочитать DHCP, Firewall, DMZ, UPnP, DDNS и другие страницы.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    controlState.advancedNetwork.forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (entry.supported) "Доступно" else "Не поддерживается",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.supported) StatusSuccess else StatusError
                                )
                            }
                            if (entry.supported) {
                                if (entry.values.isEmpty()) {
                                    Text(
                                        text = "Пустой ответ",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                } else {
                                    entry.values.forEach { (k, v) ->
                                        KeyValueRow(label = k, value = v, monospaceValue = true)
                                    }
                                }
                            } else {
                                Text(
                                    text = entry.message ?: "Не поддерживается",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = palette.borderSubtle.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }
        }

                controlState.systemLog?.takeIf { it.isNotBlank() }?.let { log ->
                    item {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = log,
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 120,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tools_system_log_content")
                        )
                    }
                }
        // DMZ Settings Card
        item {
            InspectorCard {
                SectionHeader(
                    title = "DMZ (Демилитаризованная зона)",
                    subtitle = "Проброс входящего трафика на указанный локальный IP",
                    icon = Icons.Filled.Security,
                    accentColor = PurpleAccent
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Статус DMZ", color = TextPrimary)
                    Switch(
                        checked = sec.dmzEnabled == true,
                        onCheckedChange = { enable -> onSetDmzSettings(enable, dmzIpInput.trim()) },
                        enabled = isAuthenticated && !controlState.isBusy,
                        colors = SwitchDefaults.colors(checkedThumbColor = TextPrimary, checkedTrackColor = CyanAccent),
                        modifier = Modifier.testTag("tools_dmz_switch")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = dmzIpInput,
                        onValueChange = { dmzIpInput = it },
                        label = { Text("IP-адрес DMZ") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_dmz_ip_input")
                    )
                    Button(
                        onClick = { onSetDmzSettings(sec.dmzEnabled == true, dmzIpInput.trim()) },
                        enabled = isAuthenticated && !controlState.isBusy && dmzIpInput.isNotBlank(),
                        shape = TileShape,
                        colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tools_dmz_save_button")
                    ) {
                        Text("OK")
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolResultCard(result: NetworkToolResult) {
    InspectorCard(highlighted = result.success) {
        SectionHeader(
            title = result.toolName,
            subtitle = result.summary,
            icon = if (result.success) Icons.Filled.Public else Icons.Filled.Dns,
            accentColor = if (result.success) StatusSuccess else StatusError
        )
        if (result.details.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            result.details.forEach { (k, v) ->
                KeyValueRow(label = k, value = v, monospaceValue = true)
            }
        }
    }
}
