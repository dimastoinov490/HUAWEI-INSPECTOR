package com.huawei.routerinspector.ui.diagnostics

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.R
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.ui.components.ApiStatusBadge
import com.huawei.routerinspector.ui.components.AuthStatusBadge
import com.huawei.routerinspector.ui.components.ConnectionStatusBadge
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.RouterLoginFormContent
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.BorderSubtle
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.CyanMuted
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.SecondarySurface
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusErrorContainer
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    snapshot: DiagnosticSnapshot,
    hostInput: String,
    hostError: String?,
    selectedProtocol: ProtocolScheme,
    usernameInput: String,
    passwordInput: String,
    rememberCredentials: Boolean,
    isLoggingIn: Boolean,
    onHostInputChanged: (String) -> Unit,
    onApplyPreset: (String) -> Unit,
    onProtocolSelected: (ProtocolScheme) -> Unit,
    onRefreshGateway: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onRememberChanged: (Boolean) -> Unit,
    onLoginClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onClearSavedClick: () -> Unit,
    onCopyReport: () -> Unit,
    onCopyHeaders: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isProbing = snapshot.connectionState == ConnectionState.PROBING
    var showTechnicalDetails by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Authorization & Connection Settings Card
        item {
            InspectorCard(highlighted = snapshot.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
                SectionHeader(
                    title = "Авторизация и подключение",
                    subtitle = "Адрес роутера, протокол и вход в WebUI",
                    icon = Icons.Filled.Key
                )
                Spacer(modifier = Modifier.height(12.dp))

                RouterLoginFormContent(
                    hostInput = hostInput,
                    hostError = hostError,
                    usernameInput = usernameInput,
                    passwordInput = passwordInput,
                    rememberCredentials = rememberCredentials,
                    sessionInfo = snapshot.sessionInfo,
                    isLoggingIn = isLoggingIn,
                    onHostChanged = onHostInputChanged,
                    onUsernameChanged = onUsernameChanged,
                    onPasswordChanged = onPasswordChanged,
                    onRememberChanged = onRememberChanged,
                    onLoginClick = onLoginClick,
                    onLogoutClick = onLogoutClick,
                    onClearSavedClick = onClearSavedClick
                )

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SuggestionChip(
                        onClick = { onApplyPreset("192.168.8.1") },
                        label = { Text(stringResource(R.string.label_default_ip_chip)) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = SecondarySurface,
                            labelColor = CyanAccent
                        )
                    )
                    if (!snapshot.detectedGatewayIp.isNullOrBlank()) {
                        SuggestionChip(
                            onClick = { onApplyPreset(snapshot.detectedGatewayIp) },
                            label = {
                                Text(stringResource(R.string.label_gateway_chip, snapshot.detectedGatewayIp))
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

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRunDiagnostics,
                    enabled = !isProbing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("run_diagnostics_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlueAccent,
                        contentColor = TextPrimary,
                        disabledContainerColor = SecondarySurface,
                        disabledContentColor = TextSecondary
                    )
                ) {
                    Text(
                        text = if (isProbing) "Выполняется диагностика…" else "Проверить подключение и обновить",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // 2. Diagnostic Summary Card
        item {
            InspectorCard {
                SectionHeader(
                    title = "Сводка подключения",
                    subtitle = "Доступность HTTP/HTTPS, WebUI и сессии",
                    icon = Icons.Filled.Lan
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConnectionStatusBadge(state = snapshot.connectionState)
                    AuthStatusBadge(state = snapshot.sessionInfo.state)
                }
                Spacer(modifier = Modifier.height(10.dp))

                val http = snapshot.httpProbe
                val https = snapshot.httpsProbe
                KeyValueRow(
                    label = "HTTP (порт 80)",
                    value = when {
                        http == null -> "Не проверялся"
                        http.reachable -> "HTTP ${http.statusCode ?: "—"} • ${http.latencyMs ?: 0} мс"
                        else -> http.errorMessage ?: "Недоступен"
                    },
                    monospaceValue = http?.reachable == true,
                    valueColor = when {
                        http == null -> TextSecondary
                        http.reachable -> StatusSuccess
                        else -> StatusError
                    }
                )
                KeyValueRow(
                    label = "HTTPS (порт 443)",
                    value = when {
                        https == null -> "Не проверялся"
                        https.reachable -> "HTTP ${https.statusCode ?: "—"} • ${https.latencyMs ?: 0} мс"
                        else -> https.errorMessage ?: "Недоступен"
                    },
                    monospaceValue = https?.reachable == true,
                    valueColor = when {
                        https == null -> TextSecondary
                        https.reachable -> StatusSuccess
                        else -> StatusError
                    }
                )
                val webUiOk = http?.webUiAccessible == true || https?.webUiAccessible == true ||
                    snapshot.htmlInspection?.isHuaweiWebUi == true
                KeyValueRow(
                    label = "Доступность WebUI",
                    value = if (snapshot.timestampMillis == null) "Не проверено" else if (webUiOk) "Доступен" else "Не подтверждён",
                    valueColor = if (webUiOk) StatusSuccess else TextSecondary
                )
                KeyValueRow(
                    label = "Обнаруженный протокол",
                    value = snapshot.sessionInfo.authProfile.protocolKind.labelRu
                )
                KeyValueRow(
                    label = "Последнее обновление",
                    value = NetworkUtils.formatTimestamp(snapshot.timestampMillis),
                    monospaceValue = snapshot.timestampMillis != null
                )
            }
        }

        // 3. Capability Matrix Table
        if (snapshot.capabilityMatrix.isNotEmpty()) {
            item {
                InspectorCard {
                    SectionHeader(
                        title = "Возможности устройства",
                        subtitle = "Фактические результаты проверки групп API",
                        icon = Icons.Filled.FactCheck
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(modifier = Modifier.height(8.dp))

                    snapshot.capabilityMatrix.forEachIndexed { idx, cap ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = BorderSubtle
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cap.groupName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = cap.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            ApiStatusBadge(status = cap.status)
                        }
                    }
                }
            }
        }

        // 4. Errors Card (Human-readable)
        if (snapshot.diagnosticErrors.isNotEmpty()) {
            item {
                InspectorCard(containerColor = StatusErrorContainer.copy(alpha = 0.65f)) {
                    SectionHeader(
                        title = "Ошибки запросов",
                        subtitle = "Пояснение проблем при опросе роутера",
                        icon = Icons.Filled.ErrorOutline
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    snapshot.diagnosticErrors.forEachIndexed { idx, err ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = BorderSubtle
                            )
                        }
                        Text(
                            text = err.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusError
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = err.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // 5. Expandable Technical Details ("Подробности")
        if (snapshot.discoveredApis.isNotEmpty() || snapshot.httpProbe != null || snapshot.httpsProbe != null) {
            item {
                InspectorCard(containerColor = SecondarySurface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showTechnicalDetails = !showTechnicalDetails }
                            .padding(vertical = 4.dp)
                            .testTag("toggle_details_button"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = null,
                                tint = CyanAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Подробности (API и заголовки)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Icon(
                            imageVector = if (showTechnicalDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (showTechnicalDetails) "Свернуть" else "Развернуть",
                            tint = TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = showTechnicalDetails) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val profile = snapshot.sessionInfo.authProfile
                            if (profile.notes.isNotEmpty()) {
                                Text(
                                    text = "Профиль авторизации WebUI:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanAccent
                                )
                                profile.notes.forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                HorizontalDivider(color = BorderSubtle)
                            }

                            if (snapshot.discoveredApis.isNotEmpty()) {
                                Text(
                                    text = "Обнаруженные API:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanAccent
                                )
                                snapshot.discoveredApis.forEach { api ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = api.path,
                                                style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                                                color = TextPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            ApiStatusBadge(status = api.status)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = buildString {
                                                append(api.format)
                                                api.httpCode?.let { append(" • HTTP $it") }
                                                api.latencyMs?.let { append(" • ${it} мс") }
                                                append(" — ${api.note}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }

                            val headers = snapshot.httpProbe?.headers?.takeIf { it.isNotEmpty() }
                                ?: snapshot.httpsProbe?.headers.orEmpty()
                            if (headers.isNotEmpty()) {
                                HorizontalDivider(color = BorderSubtle)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "HTTP-заголовки (без cookie/токенов)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CyanAccent
                                    )
                                    OutlinedButton(
                                        onClick = onCopyHeaders,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Копировать")
                                    }
                                }
                                headers.forEach { h ->
                                    Text(
                                        text = "${h.name}: ${h.value}",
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

        // 6. Export Report Button
        if (snapshot.timestampMillis != null) {
            item {
                OutlinedButton(
                    onClick = onCopyReport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("export_report_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Копировать диагностический отчёт")
                }
            }
        }
    }
}
