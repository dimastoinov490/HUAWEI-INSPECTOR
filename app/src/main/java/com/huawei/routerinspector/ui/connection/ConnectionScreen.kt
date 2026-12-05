package com.huawei.routerinspector.ui.connection

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TravelExplore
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.R
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProtocolProbeResult
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.BorderSubtle
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.CyanMuted
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PrimaryBackground
import com.huawei.routerinspector.ui.theme.SecondarySurface
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusErrorContainer
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectionScreen(
    snapshot: DiagnosticSnapshot,
    hostInput: String,
    hostError: String?,
    selectedProtocol: ProtocolScheme,
    onHostInputChanged: (String) -> Unit,
    onApplyPreset: (String) -> Unit,
    onProtocolSelected: (ProtocolScheme) -> Unit,
    onRefreshGateway: () -> Unit,
    onCheckConnection: () -> Unit,
    onCopyHeaders: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isProbing = snapshot.connectionState == ConnectionState.PROBING

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Параметры подключения",
                subtitle = "Проверка HTTP/HTTPS, редиректов, заголовков и доступности WebUI",
                icon = Icons.Filled.Lan
            )
        }

        item {
            InspectorCard(accentGlow = true) {
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = onHostInputChanged,
                    label = { Text(stringResource(R.string.label_ip_address)) },
                    placeholder = { Text("192.168.8.1") },
                    singleLine = true,
                    isError = hostError != null,
                    supportingText = hostError?.let { err ->
                        { Text(text = err, color = StatusError) }
                    },
                    textStyle = MonoTextStyle.copy(color = TextPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onCheckConnection() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = BorderSubtle,
                        errorBorderColor = StatusError,
                        focusedLabelColor = CyanAccent,
                        unfocusedLabelColor = TextSecondary,
                        cursorColor = CyanAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("host_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SuggestionChip(
                        onClick = { onApplyPreset("192.168.8.1") },
                        label = {
                            Text(
                                text = stringResource(R.string.label_default_ip_chip),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = SecondarySurface,
                            labelColor = CyanAccent
                        )
                    )
                    if (!snapshot.detectedGatewayIp.isNullOrBlank()) {
                        SuggestionChip(
                            onClick = { onApplyPreset(snapshot.detectedGatewayIp) },
                            label = {
                                Text(
                                    text = stringResource(R.string.label_gateway_chip, snapshot.detectedGatewayIp),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = BlueMuted,
                                labelColor = TextPrimary
                            )
                        )
                    }
                    IconButton(
                        onClick = onRefreshGateway,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("refresh_gateway_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Обновить шлюз Wi-Fi",
                            tint = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Режим протокола",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProtocolScheme.entries.forEach { scheme ->
                        FilterChip(
                            selected = selectedProtocol == scheme,
                            onClick = { onProtocolSelected(scheme) },
                            label = { Text(scheme.labelRu) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanMuted,
                                selectedLabelColor = CyanAccent,
                                containerColor = SecondarySurface,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onCheckConnection,
                    enabled = !isProbing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("check_connection_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlueAccent,
                        contentColor = TextPrimary,
                        disabledContainerColor = SecondarySurface,
                        disabledContentColor = TextSecondary
                    )
                ) {
                    Text(
                        text = if (isProbing) {
                            stringResource(R.string.btn_running_diagnostics)
                        } else {
                            stringResource(R.string.btn_check_connection)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // HTTP Probe Card
        snapshot.httpProbe?.let { http ->
            item {
                ProtocolProbeCard(title = "Результаты HTTP", probe = http)
            }
        }

        // HTTPS Probe Card
        snapshot.httpsProbe?.let { https ->
            item {
                ProtocolProbeCard(title = "Результаты HTTPS", probe = https)
            }
        }

        // WebUI Endpoint checks
        if (snapshot.webUiEndpoints.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Доступность страниц WebUI",
                    subtitle = "Результаты read-only HTTP GET запросов",
                    icon = Icons.Filled.TravelExplore
                )
            }
            item {
                InspectorCard {
                    snapshot.webUiEndpoints.forEachIndexed { index, endpoint ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = BorderSubtle
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (endpoint.accessible) {
                                        Icons.Filled.CheckCircle
                                    } else {
                                        Icons.Filled.ErrorOutline
                                    },
                                    contentDescription = null,
                                    tint = if (endpoint.accessible) StatusSuccess else TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = endpoint.path,
                                    style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                            }
                            Text(
                                text = endpoint.statusCode?.let { "HTTP $it" } ?: "Нет ответа",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (endpoint.accessible) StatusSuccess else TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = endpoint.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // HTTP Headers
        val headersToShow = snapshot.httpProbe?.headers?.takeIf { it.isNotEmpty() }
            ?: snapshot.httpsProbe?.headers.orEmpty()
        if (headersToShow.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(
                        title = "HTTP-заголовки ответа",
                        icon = Icons.Filled.Http,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onCopyHeaders,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("copy_headers_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Копировать")
                    }
                }
            }

            item {
                InspectorCard {
                    headersToShow.forEachIndexed { idx, header ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = BorderSubtle
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = header.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = header.value,
                                style = MonoTextStyle,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtocolProbeCard(
    title: String,
    probe: ProtocolProbeResult
) {
    InspectorCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = if (probe.reachable) "Доступен" else "Недоступен",
                style = MaterialTheme.typography.labelMedium,
                color = if (probe.reachable) StatusSuccess else StatusError,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = BorderSubtle)
        Spacer(modifier = Modifier.height(8.dp))

        KeyValueRow("Запрос", probe.requestUrl, monospaceValue = true)
        KeyValueRow(
            "Код ответа",
            probe.statusCode?.let { "$it ${probe.statusMessage.orEmpty()}".trim() } ?: "—",
            monospaceValue = true,
            valueColor = if (probe.statusCode in 200..399) StatusSuccess else TextPrimary
        )
        KeyValueRow(
            "Конечный URL",
            probe.finalUrl ?: "—",
            monospaceValue = probe.finalUrl != null,
            valueColor = if (probe.finalUrl != null) CyanAccent else TextSecondary
        )
        KeyValueRow(
            "Content-Type",
            probe.contentType ?: "Не указан",
            monospaceValue = probe.contentType != null
        )
        KeyValueRow(
            "Задержка",
            probe.latencyMs?.let { "$it мс" } ?: "—",
            monospaceValue = true
        )
        KeyValueRow(
            "Главная WebUI",
            if (probe.webUiAccessible) "Доступна" else "Не подтверждена",
            valueColor = if (probe.webUiAccessible) StatusSuccess else TextSecondary
        )

        if (probe.redirectChain.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Цепочка перенаправлений:",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            probe.redirectChain.forEachIndexed { index, url ->
                Text(
                    text = "${index + 1}. $url",
                    style = MonoTextStyle,
                    color = CyanAccent
                )
            }
        }

        if (!probe.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StatusErrorContainer)
                    .padding(10.dp)
            ) {
                Column {
                    Text(
                        text = probe.errorType ?: "Ошибка подключения",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusError
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = probe.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}
