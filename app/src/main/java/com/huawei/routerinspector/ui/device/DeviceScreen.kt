package com.huawei.routerinspector.ui.device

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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.VerifiedField
import com.huawei.routerinspector.ui.components.HuaweiFanEmblem
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.theme.BlueMuted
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
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    var specsExpanded by remember { mutableStateOf(true) }
    var htmlExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Header matching mockup
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Устройство",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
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

        // 2. Device Hero Card with Huawei Emblem + Model
        item {
            InspectorCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SecondarySurface),
                        contentAlignment = Alignment.Center
                    ) {
                        HuaweiFanEmblem(size = 44.dp)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = info.model.value ?: "Модель не определена",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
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

        // 3. Primary Device Information (Manufacturer, Model, HW, FW, WebUI, IMEI, Serial, Platform)
        item {
            InspectorCard {
                Text(
                    text = "Основная информация",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(6.dp))

                DeviceFieldRow(info.manufacturer, isAuthenticated, onCopyField)
                DeviceFieldRow(info.model, isAuthenticated, onCopyField)
                DeviceFieldRow(info.hardwareVersion, isAuthenticated, onCopyField)
                DeviceFieldRow(info.firmwareVersion, isAuthenticated, onCopyField)
                DeviceFieldRow(info.webUiVersion, isAuthenticated, onCopyField)
                DeviceFieldRow(info.imei, isAuthenticated, onCopyField)
                DeviceFieldRow(info.serialNumber, isAuthenticated, onCopyField)

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = BorderSubtle)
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

        // 4. Expandable "Технические характеристики" Card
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
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(BlueMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeveloperBoard,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(17.dp)
                            )
                        }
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
                        HorizontalDivider(color = BorderSubtle)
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
                                text = "Войдите в роутер для получения расширенных атрибутов и возможностей прошивки.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. Optional Expandable WebUI HTML Inspection (preserves existing capability cleanly)
        if (html != null) {
            item {
                InspectorCard(containerColor = SecondarySurface) {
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
                            Icon(
                                imageVector = Icons.Filled.Code,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(18.dp)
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
                            HorizontalDivider(color = BorderSubtle)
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
                                        .background(PrimaryBackground)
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

        // 6. Full-Width "Копировать всё" Action Button matching mockup
        item {
            OutlinedButton(
                onClick = onCopyAllDeviceInfo,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("copy_all_device_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BorderSubtle)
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
private fun DeviceFieldRow(
    field: VerifiedField,
    isAuthenticated: Boolean,
    onCopyField: (String, String) -> Unit
) {
    val display = field.value ?: if (!isAuthenticated && field.source?.contains("вход", ignoreCase = true) == true) {
        "Требуется вход"
    } else {
        "Недоступно"
    }
    KeyValueRow(
        label = field.label,
        value = display,
        monospaceValue = field.value != null,
        valueColor = if (field.value != null) TextPrimary else TextSecondary,
        onCopy = field.value?.let { v -> { onCopyField(field.label, v) } }
    )
}
