package com.huawei.routerinspector.ui.device

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.VerifiedField
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.BorderSubtle
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PrimaryBackground
import com.huawei.routerinspector.ui.theme.SecondarySurface
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@Composable
fun DeviceScreen(
    snapshot: DiagnosticSnapshot,
    onCopyField: (label: String, value: String) -> Unit,
    onCopyAllDeviceInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val info = snapshot.deviceInfo
    val html = snapshot.htmlInspection
    var showRawHtml by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Устройство",
                    subtitle = info.overallDetectionStatus,
                    icon = Icons.Filled.DeveloperBoard,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onCopyAllDeviceInfo,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("copy_all_device_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Копировать всё")
                }
            }
        }

        // Core Hardware & Firmware Card
        item {
            InspectorCard {
                SectionHeader(
                    title = "Модель и прошивка",
                    subtitle = "Основные сведения об аппаратной и программной части",
                    icon = Icons.Filled.Memory
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(6.dp))

                CopyableDeviceFieldRow(info.model, onCopyField)
                CopyableDeviceFieldRow(info.manufacturer, onCopyField)
                CopyableDeviceFieldRow(info.hardwareVersion, onCopyField)
                CopyableDeviceFieldRow(info.firmwareVersion, onCopyField)
                CopyableDeviceFieldRow(info.webUiVersion, onCopyField)
            }
        }

        // Identifiers & Platform Card
        item {
            InspectorCard {
                SectionHeader(
                    title = "Идентификаторы и платформа",
                    subtitle = "IMEI, серийный номер и дополнительные атрибуты",
                    icon = Icons.Filled.Fingerprint
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(6.dp))

                CopyableDeviceFieldRow(info.imei, onCopyField)
                CopyableDeviceFieldRow(info.serialNumber, onCopyField)
                CopyableDeviceFieldRow(info.deviceIdentifiers, onCopyField)
                CopyableDeviceFieldRow(info.platformInfo, onCopyField)
                CopyableDeviceFieldRow(info.featureSummary, onCopyField)

                if (info.extraAttributes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(modifier = Modifier.height(6.dp))
                    info.extraAttributes.forEach { (key, value) ->
                        KeyValueRow(
                            label = key,
                            value = value,
                            monospaceValue = true,
                            onCopy = { onCopyField(key, value) }
                        )
                    }
                }
            }
        }

        // WebUI HTML / JS Signature Inspection
        if (html != null) {
            item {
                InspectorCard {
                    SectionHeader(
                        title = "Анализ WebUI",
                        subtitle = "Метаданные и подключённые скрипты интерфейса роутера",
                        icon = Icons.Filled.Code
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(modifier = Modifier.height(6.dp))

                    KeyValueRow(
                        label = "Заголовок (<title>)",
                        value = html.pageTitle ?: "Не найден",
                        monospaceValue = html.pageTitle != null
                    )
                    KeyValueRow(
                        label = "Huawei WebUI",
                        value = if (html.isHuaweiWebUi) "Подтверждено" else "Не подтверждено",
                        valueColor = if (html.isHuaweiWebUi) CyanAccent else TextSecondary
                    )

                    if (html.detectedIndicators.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Индикаторы WebUI:",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        html.detectedIndicators.forEach { indicator ->
                            Text(
                                text = "• $indicator",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }

                    if (!html.rawHtmlPreview.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SecondarySurface)
                                .clickable { showRawHtml = !showRawHtml }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("toggle_raw_html_button"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Фрагмент HTML (очищенный)",
                                style = MaterialTheme.typography.labelLarge,
                                color = CyanAccent
                            )
                            Icon(
                                imageVector = if (showRawHtml) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showRawHtml) "Свернуть" else "Развернуть",
                                tint = TextSecondary
                            )
                        }

                        AnimatedVisibility(visible = showRawHtml) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PrimaryBackground)
                                    .padding(12.dp)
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
}

@Composable
private fun CopyableDeviceFieldRow(
    field: VerifiedField,
    onCopyField: (String, String) -> Unit
) {
    val display = field.value ?: field.source ?: "Недоступно"
    KeyValueRow(
        label = field.label,
        value = display,
        monospaceValue = field.value != null,
        valueColor = if (field.value != null) TextPrimary else TextSecondary,
        onCopy = field.value?.let { valStr -> { onCopyField(field.label, valStr) } }
    )
}
