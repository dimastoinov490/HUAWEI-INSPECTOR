package com.huawei.routerinspector.ui.device

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.VerifiedField
import com.huawei.routerinspector.ui.components.HuaweiRouterHeroCanvas
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.DataRow
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.PrimaryCta
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.SettingsRow
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

/**
 * Device screen: router hero, identity table and expandable detail groups.
 * A Column inside verticalScroll keeps every value composed, so "missing" fields stay visible and
 * copyable instead of being dropped by lazy item recycling.
 */
@Composable
fun DeviceScreen(
    snapshot: DiagnosticSnapshot,
    actionInProgress: Boolean = false,
    onCopyField: (label: String, value: String) -> Unit,
    onCopyAllDeviceInfo: () -> Unit,
    onRebootRouter: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val info = snapshot.deviceInfo
    val mon = snapshot.monitoringStatus
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val copy = { label: String, field: VerifiedField ->
        field.value?.takeIf { it.isNotBlank() }?.let { onCopyField(label, it) }
    }
    val macWifi = info.extraAttributes.entries
        .firstOrNull { it.key.contains("MAC", ignoreCase = true) && it.value.isNotBlank() }
        ?.value
    val ipAddress = mon.wanIpAddress ?: snapshot.mobileNetwork.wanIpAddress ?: mon.defaultGateway
    var systemExpanded by rememberSaveable { mutableStateOf(true) }
    var webUiExpanded by rememberSaveable { mutableStateOf(false) }
    var clientsExpanded by rememberSaveable { mutableStateOf(false) }
    var powerExpanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader(
            eyebrow = "Информация об устройстве",
            title = "Основная информация",
            subtitle = info.overallDetectionStatus,
            trailing = {
                TextButton(
                    onClick = onCopyAllDeviceInfo,
                    modifier = Modifier.testTag("header_copy_all_device_button")
                ) {
                    Text("Копировать всё", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        )

        // Hero: mini router image + online pill.
        Panel(tone = if (snapshot.connectionState == ConnectionState.CONNECTED) Tone.SUCCESS else Tone.MUTED) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HuaweiRouterHeroCanvas(
                    connectionState = snapshot.connectionState,
                    isAuthenticated = isAuthenticated,
                    modifier = Modifier
                        .width(132.dp)
                        .height(100.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (snapshot.connectionState == ConnectionState.CONNECTED) {
                                    StatusSuccess.copy(alpha = 0.14f)
                                } else {
                                    BlueMuted
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Devices,
                            contentDescription = null,
                            tint = if (snapshot.connectionState == ConnectionState.CONNECTED) {
                                StatusSuccess
                            } else {
                                TextSecondary
                            },
                            modifier = Modifier.width(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (snapshot.connectionState == ConnectionState.CONNECTED) "Онлайн" else snapshot.connectionState.labelRu,
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = info.model.value ?: "Модель не определена",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = snapshot.targetHost,
                        color = TextTertiary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Identity table.
        Panel(contentPadding = 12) {
            SettingsRow(
                icon = Icons.Filled.Info,
                title = "Модель",
                value = info.model.value ?: "—",
                onClick = { copy("Модель", info.model) },
                tone = Tone.INFO
            )
            SettingsRow(
                icon = Icons.Filled.Info,
                title = "Прошивка",
                value = info.firmwareVersion.value ?: "—",
                onClick = { copy("Прошивка", info.firmwareVersion) },
                tone = Tone.NEUTRAL
            )
            SettingsRow(
                icon = Icons.Filled.Info,
                title = "IMEI",
                value = info.imei.value ?: "—",
                onClick = { copy("IMEI", info.imei) },
                tone = Tone.SUCCESS
            )
            SettingsRow(
                icon = Icons.Filled.Info,
                title = "MAC Wi-Fi",
                value = macWifi ?: "—",
                onClick = { macWifi?.let { onCopyField("MAC Wi-Fi", it) } },
                tone = Tone.WARNING
            )
            SettingsRow(
                icon = Icons.Filled.Info,
                title = "IP-адрес",
                value = ipAddress ?: "—",
                onClick = { ipAddress?.let { onCopyField("IP-адрес", it) } },
                tone = Tone.MUTED,
                showDivider = false
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(
                text = if (isAuthenticated) "Данные авторизованы" else "Только открытые данные",
                tone = if (isAuthenticated) Tone.SUCCESS else Tone.MUTED,
                solid = true
            )
            mon.batteryPercent?.let { Chip(text = "Батарея $it%", tone = Tone.INFO) }
        }

        if (!isAuthenticated) {
            Notice(
                title = "IMEI/IMSI/ICCID отдаются только авторизованной сессии",
                message = "Войдите в WebUI, чтобы прочитать эти поля. Пустые значения не подменяются.",
                tone = Tone.INFO
            )
        }

        AccordionSection(
            icon = Icons.Filled.Info,
            title = "Системная информация",
            expanded = systemExpanded,
            onToggle = { systemExpanded = !systemExpanded }
        ) {
            DataRow("Производитель", info.manufacturer.value, onCopy = { copy("Производитель", info.manufacturer) })
            DottedDivider()
            DataRow("Аппаратная ревизия", info.hardwareVersion.value, onCopy = { copy("Ревизия", info.hardwareVersion) })
            DottedDivider()
            DataRow("Серийный номер", info.serialNumber.value, mono = true, onCopy = { copy("Серийный номер", info.serialNumber) })
            DottedDivider()
            DataRow("IMSI", info.imsi.value, mono = true, onCopy = { copy("IMSI", info.imsi) })
            DottedDivider()
            DataRow("ICCID", info.iccid.value, mono = true, onCopy = { copy("ICCID", info.iccid) })
            DottedDivider()
            DataRow("Идентификаторы", info.deviceIdentifiers.value)
            DottedDivider()
            DataRow("Температура", info.temperature.value, onCopy = { copy("Температура", info.temperature) })
            DottedDivider()
            DataRow("Платформа", info.platformInfo.value)
        }

        AccordionSection(
            icon = Icons.Filled.Web,
            title = "Версия WebUI",
            expanded = webUiExpanded,
            onToggle = { webUiExpanded = !webUiExpanded }
        ) {
            DataRow("Версия WebUI", info.webUiVersion.value, mono = true, onCopy = { copy("WebUI", info.webUiVersion) })
            DottedDivider()
            DataRow("Версия прошивки", info.firmwareVersion.value, mono = true)
            DottedDivider()
            DataRow("Аппаратная платформа", info.platformInfo.value)
            if (!info.featureSummary.value.isNullOrBlank()) {
                DottedDivider()
                DataRow("Возможности", info.featureSummary.value)
            }
        }

        AccordionSection(
            icon = Icons.Filled.Devices,
            title = "Подключённые устройства",
            subtitle = snapshot.wifiInfo.connectedClientsCount?.let { "$it устройства" },
            expanded = clientsExpanded,
            onToggle = { clientsExpanded = !clientsExpanded }
        ) {
            if (snapshot.wifiInfo.clients.isEmpty()) {
                Text("Список устройств не получен", color = TextTertiary, fontSize = 12.sp)
            } else {
                snapshot.wifiInfo.clients.forEachIndexed { index, client ->
                    Text(
                        text = client.hostName ?: client.ipAddress ?: "Устройство ${index + 1}",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = listOfNotNull(
                            client.ipAddress,
                            client.macAddress,
                            client.connectionType,
                            client.status
                        ).joinToString(" · "),
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    if (index != snapshot.wifiInfo.clients.lastIndex) {
                        Spacer(Modifier.height(8.dp))
                        DottedDivider()
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }

        AccordionSection(
            icon = Icons.Filled.PowerSettingsNew,
            title = "Питание и доступ",
            expanded = powerExpanded,
            onToggle = { powerExpanded = !powerExpanded }
        ) {
            var showRebootDialog by remember { mutableStateOf(false) }
            DataRow("Время работы", mon.uptimeSeconds?.let { NetworkUtils.formatDurationSeconds(it) })
            DottedDivider()
            DataRow("Батарея", mon.batteryPercent?.let { "$it% (${mon.batteryStatusText ?: "—"})" })
            DottedDivider()
            DataRow("SIM / SIM-lock", listOfNotNull(mon.simStatus, mon.simlockStatus).joinToString(" · ").ifBlank { null })
            DottedDivider()
            DataRow("Автоперезагрузка", info.extraAttributes["Автоперезагрузка"])
            Spacer(Modifier.height(12.dp))
            PrimaryCta(
                label = if (actionInProgress) "Выполняется…" else "Перезагрузить роутер",
                onClick = { showRebootDialog = true },
                enabled = !actionInProgress && isAuthenticated
            )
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

        if (info.extraAttributes.isNotEmpty()) {
            SectionTitle(text = "Атрибуты прошивки", index = "01")
            Panel(tone = Tone.MUTED) {
                info.extraAttributes.entries.toList().forEachIndexed { index, entry ->
                    DataRow(entry.key, entry.value, mono = true)
                    if (index != info.extraAttributes.size - 1) DottedDivider()
                }
            }
        }

        Panel(tone = Tone.MUTED, contentPadding = 14) {
            Text(
                text = "Все значения получены из ответов роутера. Поле без ответа показывается как «—», " +
                    "а не заполняется расчётным или вымышленным значением.",
                color = TextTertiary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Цель: ${snapshot.targetHost} · источник: ${snapshot.activeProtocolUsed ?: "—"}",
                color = TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun AccordionSection(
    icon: ImageVector,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Column {
        Panel(contentPadding = 14, tone = if (expanded) Tone.INFO else Tone.MUTED) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = CyanAccent, modifier = Modifier.width(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    if (subtitle != null) {
                        Text(subtitle, color = TextTertiary, fontSize = 10.5.sp)
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextSecondary
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                DottedDivider()
                Spacer(Modifier.height(4.dp))
                content()
            }
        }
    }
}
