package com.huawei.routerinspector.ui.device

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.VerifiedField
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.DataRow
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.MetricTile
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

/**
 * Device screen: grouped hardware identity + SIM identifiers.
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader(
            eyebrow = "Устройство · ${info.model.value ?: "модель не определена"}",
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

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = "Прошивка",
                value = info.firmwareVersion.value ?: "—",
                available = info.firmwareVersion.value != null,
                accent = CyanAccent,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Аптайм",
                value = mon.uptimeSeconds?.let { NetworkUtils.formatDurationSeconds(it) } ?: "—",
                available = mon.uptimeSeconds != null,
                accent = CyanAccent,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(
                text = if (isAuthenticated) "Данные авторизованы" else "Только открытые данные",
                tone = if (isAuthenticated) Tone.SUCCESS else Tone.MUTED,
                solid = true
            )
            mon.batteryPercent?.let { Chip(text = "Батарея $it%", tone = Tone.INFO) }
            info.hardwareVersion.value?.let { Chip(text = it, tone = Tone.NEUTRAL) }
        }

        SectionTitle(text = "Идентификация", index = "01")
        Panel(tone = Tone.INFO) {
            DataRow("Модель роутера", info.model.value, onCopy = { copy("Модель", info.model) })
            DottedDivider()
            DataRow("Производитель", info.manufacturer.value, onCopy = { copy("Производитель", info.manufacturer) })
            DottedDivider()
            DataRow("Аппаратная ревизия", info.hardwareVersion.value, onCopy = { copy("Ревизия", info.hardwareVersion) })
            DottedDivider()
            DataRow("Версия прошивки", info.firmwareVersion.value, mono = true, onCopy = { copy("Прошивка", info.firmwareVersion) })
            DottedDivider()
            DataRow("Версия WebUI", info.webUiVersion.value, mono = true, onCopy = { copy("WebUI", info.webUiVersion) })
            DottedDivider()
            DataRow("Серийный номер", info.serialNumber.value, mono = true, onCopy = { copy("Серийный номер", info.serialNumber) })
        }

        SectionTitle(text = "SIM и идентификаторы", index = "02")
        Panel(tone = Tone.WARNING) {
            DataRow("IMEI", info.imei.value, mono = true, onCopy = { copy("IMEI", info.imei) })
            DottedDivider()
            DataRow("IMSI", info.imsi.value, mono = true, onCopy = { copy("IMSI", info.imsi) })
            DottedDivider()
            DataRow("ICCID", info.iccid.value, mono = true, onCopy = { copy("ICCID", info.iccid) })
            DottedDivider()
            DataRow("Идентификаторы", info.deviceIdentifiers.value)
            if (!isAuthenticated) {
                Spacer(Modifier.height(10.dp))
                Notice(
                    title = "IMEI/IMSI/ICCID отдаются только авторизованной сессии",
                    message = "Войдите в WebUI, чтобы прочитать эти поля. Пустые значения не подменяются.",
                    tone = Tone.INFO
                )
            }
        }

        SectionTitle(text = "Эксплуатация", index = "03")
        Panel(tone = Tone.NEUTRAL) {
            DataRow("Температура", info.temperature.value, onCopy = { copy("Температура", info.temperature) })
            DottedDivider()
            DataRow("Платформа", info.platformInfo.value)
            DottedDivider()
            DataRow("Время работы", mon.uptimeSeconds?.let { NetworkUtils.formatDurationSeconds(it) })
            DottedDivider()
            DataRow("Батарея", mon.batteryPercent?.let { "$it% (${mon.batteryStatusText ?: "—"})" })
            if (mon.simStatus != null || mon.simlockStatus != null) {
                DottedDivider()
                DataRow("SIM / SIM-lock", listOfNotNull(mon.simStatus, mon.simlockStatus).joinToString(" · "))
            }
        }

        SectionTitle(text = "Подключённые устройства", index = "05")
        if (snapshot.wifiInfo.clients.isEmpty()) {
            Panel(tone = Tone.MUTED) {
                Text("Список устройств не получен", color = TextTertiary, fontSize = 12.sp)
            }
        } else {
            snapshot.wifiInfo.clients.forEachIndexed { index, client ->
                Panel(tone = Tone.NEUTRAL, contentPadding = 14) {
                    Text(
                        text = client.hostName ?: client.ipAddress ?: "Устройство ${index + 1}",
                        color = com.huawei.routerinspector.ui.theme.TextPrimary,
                        fontSize = 13.5.sp,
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
                }
            }
        }

        SectionTitle(text = "Питание", index = "06")
        Panel(tone = Tone.NEUTRAL) {
            var showRebootDialog by remember { mutableStateOf(false) }
            DataRow("Автоперезагрузка", info.extraAttributes["Автоперезагрузка"])
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.Button(
                onClick = { showRebootDialog = true },
                enabled = !actionInProgress && isAuthenticated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (actionInProgress) "Выполняется…" else "Перезагрузить роутер")
            }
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
            SectionTitle(text = "Атрибуты прошивки", index = "04")
            Panel(tone = Tone.MUTED) {
                info.extraAttributes.entries.toList().forEachIndexed { index, entry ->
                    DataRow(entry.key, entry.value, mono = true)
                    if (index != info.extraAttributes.size - 1) DottedDivider()
                }
            }
        }

        Panel(tone = Tone.MUTED) {
            Text(
                text = "Все значения получены из ответов роутера. Поле без ответа показывается как «—», " +
                    "а не заполняется расчётным или вымышленным значением.",
                color = TextTertiary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )
            if (!info.featureSummary.value.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Возможности: ${info.featureSummary.value}",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Цель: ${snapshot.targetHost} · источник: ${snapshot.activeProtocolUsed ?: "—"}",
                color = TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
