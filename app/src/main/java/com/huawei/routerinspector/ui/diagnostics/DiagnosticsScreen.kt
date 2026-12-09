package com.huawei.routerinspector.ui.diagnostics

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.DiagnosticStepResult
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.ui.components.StatusCheckCircle
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.MetricTile
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.PrimaryCta
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun DiagnosticsScreen(
    snapshot: DiagnosticSnapshot,
    hostInput: String,
    hostError: String?,
    selectedProtocol: ProtocolScheme,
    usernameInput: String,
    passwordInput: String,
    rememberCredentials: Boolean,
    lockoutRemainingSeconds: Long,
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
    onOpenSettings: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    val session = snapshot.sessionInfo
    val isAuthenticated = session.state == AuthSessionState.AUTHENTICATED
    val probing = snapshot.connectionState == ConnectionState.PROBING
    val steps = snapshot.diagnosticSteps
    val failed = steps.count { it.status == DiagnosticStepStatus.FAIL }
    val warnings = steps.count { it.status == DiagnosticStepStatus.WARN }
    val unsupported = snapshot.discoveredApis.count { it.status == ApiAvailabilityStatus.NOT_FOUND }
    val availableApis = snapshot.discoveredApis.count { it.status == ApiAvailabilityStatus.AVAILABLE }
    val overallTone = when {
        !isAuthenticated -> Tone.INFO
        failed > 0 -> Tone.ERROR
        unsupported > 0 || warnings > 0 -> Tone.WARNING
        else -> Tone.SUCCESS
    }
    val passed = failed == 0 && snapshot.connectionState == ConnectionState.CONNECTED

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("diagnostics_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(
                eyebrow = "Диагностика",
                title = "Проверки",
                subtitle = "Подключение, вход, CSRF и доступность API роутера",
                trailing = {
                    TextButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("diagnostics_open_settings_button")
                    ) {
                        Text("Настройки", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }

        // Big status circle + retry CTA.
        item {
            Panel(tone = overallTone) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    StatusCheckCircle(passed = passed, size = 124.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (passed) "Система работает в штатном режиме" else snapshot.connectionState.labelRu,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${snapshot.targetHost} · ${snapshot.protocolMode.labelRu}",
                        color = TextTertiary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.height(14.dp))
                    PrimaryCta(
                        label = if (probing) "Выполняется диагностика…" else "Проверить снова",
                        onClick = onRunDiagnostics,
                        enabled = !probing,
                        modifier = Modifier.testTag("run_diagnostics_button")
                    )
                }
            }
        }

        // Component checks with green icons.
        item {
            Panel(tone = Tone.NEUTRAL) {
                SectionTitle(text = "Проверка компонентов")
                ComponentRow(
                    label = "Подключение к роутеру",
                    ok = snapshot.connectionState == ConnectionState.CONNECTED,
                    detail = snapshot.connectionState.labelRu
                )
                ComponentRow(
                    label = "Авторизация",
                    ok = isAuthenticated,
                    detail = if (isAuthenticated) "Сессия: ${session.username ?: "admin"}" else "Вход не выполнен"
                )
                ComponentRow(
                    label = "Доступ к API",
                    ok = availableApis > 0,
                    detail = "Доступно: $availableApis · не поддержано: $unsupported"
                )
                ComponentRow(
                    label = "Сеть и интернет",
                    ok = snapshot.wifiConnected == true || snapshot.connectionState == ConnectionState.CONNECTED,
                    detail = if (snapshot.wifiConnected == true) "Wi-Fi подключён" else "Wi-Fi не подключён",
                    showDivider = false
                )
            }
        }

        item {
            Panel(tone = Tone.MUTED, contentPadding = 14) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Последняя проверка",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = NetworkUtils.formatTimestamp(snapshot.timestampMillis),
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile(
                        label = "Шаги",
                        value = if (steps.isEmpty()) "—" else "${steps.size - failed}/${steps.size}",
                        hint = if (failed > 0) "ошибок: $failed" else "ошибок нет",
                        available = steps.isNotEmpty(),
                        accent = if (failed > 0) StatusError else StatusSuccess,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "API доступно",
                        value = if (snapshot.discoveredApis.isEmpty()) "—" else "$availableApis",
                        hint = "не поддержано: $unsupported",
                        available = snapshot.discoveredApis.isNotEmpty(),
                        accent = CyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Panel(tone = Tone.NEUTRAL) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Подключение и вход",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Chip(
                        text = if (isAuthenticated) "Администратор" else "Гость",
                        tone = if (isAuthenticated) Tone.SUCCESS else Tone.MUTED,
                        solid = true
                    )
                }
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = onHostInputChanged,
                    label = { Text("Адрес роутера") },
                    isError = hostError != null,
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        if (hostError != null) Text(hostError, color = StatusError, fontSize = 11.sp)
                    }
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("192.168.8.1", "192.168.1.1").forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.secondarySurface)
                                .clickable { onApplyPreset(preset) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(preset, color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.secondarySurface)
                            .clickable { onRefreshGateway() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Определить шлюз", color = CyanAccent, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProtocolScheme.entries.forEach { scheme ->
                        val selected = scheme == selectedProtocol
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) CyanAccent.copy(alpha = 0.16f) else palette.secondarySurface
                                )
                                .clickable { onProtocolSelected(scheme) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = scheme.labelRu,
                                color = if (selected) CyanAccent else TextSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                DottedDivider()
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAuthenticated) "Сессия: ${session.username}" else "Вход не выполнен",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = session.statusMessage,
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp
                        )
                    }
                    if (isAuthenticated) {
                        TextButton(onClick = onLogoutClick) {
                            Text("Выйти", color = StatusWarning, fontSize = 12.sp)
                        }
                    } else {
                        TextButton(
                            onClick = onLoginClick,
                            enabled = !isLoggingIn && lockoutRemainingSeconds <= 0L
                        ) {
                            Text(
                                text = if (lockoutRemainingSeconds > 0L) "${lockoutRemainingSeconds}s" else "Войти",
                                color = CyanAccent,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                if (session.errorDetail != null) {
                    Spacer(Modifier.height(8.dp))
                    Notice(title = session.statusMessage, message = session.errorDetail, tone = Tone.ERROR)
                }
            }
        }

        if (steps.isNotEmpty()) {
            item {
                SectionTitle(
                    text = "Пошаговая диагностика (${steps.size} шагов)",
                    index = "02",
                    trailing = {
                        TextButton(onClick = onCopyReport) {
                            Text("Отчёт", color = CyanAccent, fontSize = 11.sp)
                        }
                    }
                )
                Panel(tone = when {
                    failed > 0 -> Tone.ERROR
                    warnings > 0 -> Tone.WARNING
                    else -> Tone.SUCCESS
                }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diagnostic_steps_list")
                    ) {
                        steps.forEachIndexed { index, step ->
                            StepRow(step)
                            if (index != steps.lastIndex) DottedDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }

        if (snapshot.diagnosticErrors.isNotEmpty()) {
            item {
                SectionTitle(text = "Ошибки и предупреждения", index = "03")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.diagnosticErrors.forEach { error ->
                        Notice(title = error.title, message = error.explanation, tone = Tone.ERROR)
                    }
                }
            }
        }

        if (snapshot.capabilityMatrix.isNotEmpty()) {
            item {
                SectionTitle(text = "Возможности API", index = "04")
                Panel(tone = Tone.INFO) {
                    snapshot.capabilityMatrix.forEachIndexed { index, entry ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.groupName, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                Text(entry.detail, color = TextTertiary, fontSize = 11.sp, lineHeight = 14.sp)
                            }
                            Spacer(Modifier.width(8.dp))
                            Chip(
                                text = entry.status.labelRu,
                                tone = when (entry.status) {
                                    ApiAvailabilityStatus.AVAILABLE -> Tone.SUCCESS
                                    ApiAvailabilityStatus.NOT_FOUND -> Tone.MUTED
                                    ApiAvailabilityStatus.AUTH_REQUIRED, ApiAvailabilityStatus.NOT_CHECKED -> Tone.INFO
                                    else -> Tone.WARNING
                                }
                            )
                        }
                        if (index != snapshot.capabilityMatrix.lastIndex) DottedDivider()
                    }
                }
            }
        }

        if (snapshot.discoveredApis.isNotEmpty()) {
            item {
                SectionTitle(
                    text = "Эндпоинты (${snapshot.discoveredApis.size})",
                    index = "05",
                    trailing = {
                        TextButton(onClick = onCopyHeaders) {
                            Text("Заголовки", color = CyanAccent, fontSize = 11.sp)
                        }
                    }
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.discoveredApis.forEach { endpoint ->
                        EndpointRow(endpoint)
                    }
                }
            }
        }

        item {
            Text(
                text = "100003 при активной сессии означает, что прошивка не публикует этот путь, " +
                    "а не что вы разлогинены. Такие API помечены как «Не поддерживается».",
                color = TextTertiary,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun ComponentRow(
    label: String,
    ok: Boolean,
    detail: String,
    showDivider: Boolean = true
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Error,
                contentDescription = null,
                tint = if (ok) StatusSuccess else StatusError,
                modifier = Modifier.width(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                Text(detail, color = TextTertiary, fontSize = 10.5.sp, maxLines = 2)
            }
        }
        if (showDivider) DottedDivider()
    }
}

@Composable
private fun StepRow(step: DiagnosticStepResult) {
    val (tone, badge) = when (step.status) {
        DiagnosticStepStatus.PASS -> Tone.SUCCESS to "OK"
        DiagnosticStepStatus.WARN -> Tone.WARNING to "WARN"
        DiagnosticStepStatus.FAIL -> Tone.ERROR to "FAIL"
        DiagnosticStepStatus.SKIPPED -> Tone.MUTED to "SKIP"
        DiagnosticStepStatus.PENDING -> Tone.INFO to "…"
    }
    val color = com.huawei.routerinspector.ui.design.toneColor(tone)
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = step.stepNumber.toString(),
                    color = color,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = step.title,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = badge,
                color = color,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = step.detail,
            color = TextSecondary,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(start = 34.dp)
        )
        if (step.redirectLocation != null) {
            Text(
                text = "Location: ${step.redirectLocation}",
                color = StatusWarning,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(start = 34.dp, top = 2.dp)
            )
        }
        if (step.category != com.huawei.routerinspector.models.DiagnosticFailureCategory.NONE) {
            Text(
                text = step.category.labelRu + (step.httpCode?.let { " · HTTP $it" } ?: ""),
                color = TextTertiary,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(start = 34.dp, top = 2.dp)
            )
        }
    }
}

@Composable
private fun EndpointRow(endpoint: com.huawei.routerinspector.models.DiscoveredApiEndpoint) {
    val palette = LocalInspectorPalette.current
    val tone = when (endpoint.status) {
        ApiAvailabilityStatus.AVAILABLE -> Tone.SUCCESS
        ApiAvailabilityStatus.NOT_FOUND -> Tone.MUTED
        ApiAvailabilityStatus.REDIRECT_307 -> Tone.WARNING
        ApiAvailabilityStatus.AUTH_REQUIRED, ApiAvailabilityStatus.NOT_CHECKED -> Tone.INFO
        else -> Tone.ERROR
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.cardSurface.copy(alpha = 0.6f))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = endpoint.path,
                color = TextPrimary,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
            Chip(text = endpoint.status.labelRu, tone = tone)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = listOfNotNull(
                endpoint.format.takeIf { it != "—" },
                endpoint.httpCode?.let { "HTTP $it" },
                endpoint.apiErrorCode?.let { "код $it" },
                endpoint.latencyMs?.let { "${it} мс" }
            ).joinToString(" · "),
            color = TextTertiary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace
        )
        if (endpoint.note.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(text = endpoint.note, color = TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
        }
    }
}
