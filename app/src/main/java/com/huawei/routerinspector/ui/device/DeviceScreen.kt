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
import androidx.compose.material.icons.filled.VerifiedUser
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
import com.huawei.routerinspector.models.ConfidenceStatus
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.VerifiedField
import com.huawei.routerinspector.ui.components.HuaweiFanEmblem
import com.huawei.routerinspector.ui.components.HuaweiRouterHeroCanvas
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.ProvenanceBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun DeviceScreen(
    snapshot: DiagnosticSnapshot,
    onCopyField: (label: String, value: String) -> Unit,
    onCopyAllDeviceInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val info = snapshot.deviceInfo
    val mon = snapshot.monitoringStatus
    val html = snapshot.htmlInspection
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    var specsExpanded by remember { mutableStateOf(true) }
    var htmlExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("device_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    HuaweiRouterHeroCanvas(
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
                shape = RoundedCornerShape(14.dp),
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
