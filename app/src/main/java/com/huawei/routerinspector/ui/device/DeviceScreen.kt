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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.VerifiedFieldCard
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
    modifier: Modifier = Modifier
) {
    val info = snapshot.deviceInfo
    val html = snapshot.htmlInspection
    var showRawHtml by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Информация об устройстве",
                subtitle = "Фактические данные из HTTP, HTML, JS и публичных XML WebUI",
                icon = Icons.Filled.DeveloperBoard
            )
        }

        item {
            InspectorCard(accentGlow = true) {
                Text(
                    text = "Общий статус обнаружения",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = info.overallDetectionStatus,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
        }

        item { VerifiedFieldCard(field = info.model) }
        item { VerifiedFieldCard(field = info.hardwareVersion) }
        item { VerifiedFieldCard(field = info.firmwareVersion) }
        item { VerifiedFieldCard(field = info.webUiVersion) }
        item { VerifiedFieldCard(field = info.manufacturer) }
        item { VerifiedFieldCard(field = info.deviceIdentifiers) }
        item { VerifiedFieldCard(field = info.platformInfo) }

        if (html != null) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader(
                    title = "Анализ HTML и WebUI",
                    subtitle = "Метаданные главной страницы и обнаруженные сигнатуры",
                    icon = Icons.Filled.Code
                )
            }

            item {
                InspectorCard {
                    KeyValueRow(
                        label = "Заголовок (<title>)",
                        value = html.pageTitle ?: "Не найден",
                        monospaceValue = html.pageTitle != null
                    )
                    KeyValueRow(
                        label = "Признаки Huawei WebUI",
                        value = if (html.isHuaweiWebUi) "Обнаружены" else "Не подтверждены",
                        valueColor = if (html.isHuaweiWebUi) CyanAccent else TextSecondary
                    )

                    if (html.detectedIndicators.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = BorderSubtle)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Обнаруженные индикаторы",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        html.detectedIndicators.forEach { indicator ->
                            Text(
                                text = "• $indicator",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }

                    if (html.metaTags.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = BorderSubtle)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Meta-теги",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        html.metaTags.entries.take(8).forEach { (k, v) ->
                            KeyValueRow(label = k, value = v, monospaceValue = true)
                        }
                    }

                    if (html.scriptSources.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = BorderSubtle)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Подключённые скрипты (<script src>)",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        html.scriptSources.forEach { src ->
                            Text(
                                text = src,
                                style = MonoTextStyle,
                                color = CyanAccent,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (!html.rawHtmlPreview.isNullOrBlank()) {
                item {
                    InspectorCard(containerColor = SecondarySurface) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showRawHtml = !showRawHtml }
                                .padding(vertical = 4.dp)
                                .testTag("toggle_raw_html_button"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Memory,
                                    contentDescription = null,
                                    tint = CyanAccent
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Фрагмент исходного HTML",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }
                            Icon(
                                imageVector = if (showRawHtml) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showRawHtml) "Свернуть" else "Развернуть",
                                tint = TextSecondary
                            )
                        }

                        AnimatedVisibility(visible = showRawHtml) {
                            Column {
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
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
}
