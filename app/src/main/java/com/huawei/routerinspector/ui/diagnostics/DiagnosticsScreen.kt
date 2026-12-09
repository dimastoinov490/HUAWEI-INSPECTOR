package com.huawei.routerinspector.ui.diagnostics

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.R
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.ui.components.ApiStatusBadge
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.CheckIndicatorState
import com.huawei.routerinspector.ui.components.DiagnosticCheckRow
import com.huawei.routerinspector.ui.components.DiagnosticStepRow
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.ProvenanceBadge
import com.huawei.routerinspector.ui.components.RouterLoginFormContent
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.SettingsRow
import com.huawei.routerinspector.ui.components.TileShape
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.CyanMuted
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusErrorContainer
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusSuccessContainer
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.StatusWarningContainer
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
    onOpenSettings: () -> Unit,
    onOpenResearch: (() -> Unit)? = null,
    onOpenTools: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val isProbing = snapshot.connectionState == ConnectionState.PROBING
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    var showTechnicalDetails by remember { mutableStateOf(false) }

    BackHandler(enabled = onBack != null) {
        onBack?.invoke()
    }

    val primaryLatency = snapshot.httpProbe?.takeIf { it.reachable }?.latencyMs
        ?: snapshot.httpsProbe?.takeIf { it.reachable }?.latencyMs
    val httpOk = snapshot.httpProbe?.reachable == true || snapshot.httpsProbe?.reachable == true
    val webUiOk = snapshot.httpProbe?.webUiAccessible == true ||
        snapshot.httpsProbe?.webUiAccessible == true ||
        snapshot.htmlInspection?.isHuaweiWebUi == true
    val availableApisCount = snapshot.discoveredApis.count { it.status == ApiAvailabilityStatus.AVAILABLE }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("diagnostics_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        // 1. Header with Settings button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("diagnostics_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Назад",
                                tint = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Column {
                        Text(
                            text = "Диагностика",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "13-шаговая проверка протокола HiLink",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("diagnostics_open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Открыть настройки",
                            tint = CyanAccent
                        )
                    }
                    NextGenIconBadge(
                        icon = Icons.Filled.MonitorHeart,
                        accentColor = CyanAccent,
                        size = 42.dp,
                        iconSize = 22.dp
                    )
                }
            }
        }

        // 2. Hero Status Card
        item {
            val (badgeColor, badgeBg, iconVec, headline, subline) = when {
                isProbing -> StatusHeroData(
                    CyanAccent, CyanMuted, Icons.Filled.Refresh,
                    "Выполняется проверка…",
                    "Опрашиваем ${snapshot.targetHost}"
                )
                snapshot.connectionState == ConnectionState.UNREACHABLE -> StatusHeroData(
                    StatusError, StatusErrorContainer, Icons.Filled.Close,
                    "Роутер недоступен",
                    snapshot.diagnosticErrors.firstOrNull()?.explanation
                        ?: "Проверьте подключение к Wi-Fi роутера и IP-адрес"
                )
                snapshot.timestampMillis == null -> StatusHeroData(
                    CyanAccent, BlueMuted, Icons.Filled.PriorityHigh,
                    "Диагностика не запускалась",
                    "Нажмите «Обновить» для проверки ${snapshot.targetHost}"
                )
                !isAuthenticated -> StatusHeroData(
                    StatusWarning, StatusWarningContainer, Icons.Filled.PriorityHigh,
                    "Требуется авторизация",
                    "Роутер доступен, но для полного опроса API нужен вход"
                )
                snapshot.connectionState == ConnectionState.PARTIAL -> StatusHeroData(
                    StatusWarning, StatusWarningContainer, Icons.Filled.PriorityHigh,
                    "Частичный отклик",
                    snapshot.summaryMessage
                )
                else -> StatusHeroData(
                    StatusSuccess, StatusSuccessContainer, Icons.Filled.Check,
                    "Всё в порядке!",
                    "Роутер отвечает стабильно (${snapshot.sessionInfo.authProfile.family.labelRu})"
                )
            }

            InspectorCard(highlighted = isProbing || snapshot.connectionState == ConnectionState.CONNECTED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        listOf(
                                            Color(0xFF22D3EE).copy(alpha = 0.28f),
                                            Color(0xFF3B82F6).copy(alpha = 0.16f),
                                            Color(0xFFA855F7).copy(alpha = 0.10f),
                                            Color.Transparent
                                        )
                                    ),
                                    radius = size.minDimension * 1.25f
                                )
                            }
                            .clip(CircleShape)
                            .background(badgeBg)
                            .border(
                                1.5.dp,
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF22D3EE),
                                        Color(0xFF3B82F6),
                                        Color(0xFFA855F7)
                                    )
                                ),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isProbing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = CyanAccent
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = iconVec,
                                    contentDescription = null,
                                    tint = Color(0xFF06131C),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = badgeColor
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subline,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // 3. Checks Card
        item {
            InspectorCard {
                Text(
                    text = "Проверки",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))

                DiagnosticCheckRow(
                    label = "Доступность роутера",
                    resultText = when {
                        snapshot.timestampMillis == null -> "Не проверено"
                        snapshot.connectionState == ConnectionState.UNREACHABLE -> "Недоступен"
                        primaryLatency != null -> "$primaryLatency мс"
                        else -> "OK"
                    },
                    state = when {
                        snapshot.timestampMillis == null -> CheckIndicatorState.NEUTRAL
                        snapshot.connectionState == ConnectionState.UNREACHABLE -> CheckIndicatorState.FAIL
                        else -> CheckIndicatorState.PASS
                    }
                )
                DiagnosticCheckRow(
                    label = "HTTP / HTTPS",
                    resultText = when {
                        snapshot.timestampMillis == null -> "Не проверено"
                        httpOk -> "OK"
                        else -> "Ошибка"
                    },
                    state = when {
                        snapshot.timestampMillis == null -> CheckIndicatorState.NEUTRAL
                        httpOk -> CheckIndicatorState.PASS
                        else -> CheckIndicatorState.FAIL
                    }
                )
                DiagnosticCheckRow(
                    label = "WebUI доступен",
                    resultText = when {
                        snapshot.timestampMillis == null -> "Не проверено"
                        webUiOk -> "OK"
                        httpOk -> "Ограничен"
                        else -> "Недоступен"
                    },
                    state = when {
                        snapshot.timestampMillis == null -> CheckIndicatorState.NEUTRAL
                        webUiOk -> CheckIndicatorState.PASS
                        httpOk -> CheckIndicatorState.WARN
                        else -> CheckIndicatorState.FAIL
                    }
                )
                DiagnosticCheckRow(
                    label = "Авторизация",
                    resultText = when (snapshot.sessionInfo.state) {
                        AuthSessionState.AUTHENTICATED -> "OK"
                        AuthSessionState.AUTHENTICATING -> "Вход…"
                        AuthSessionState.EXPIRED -> "Истекла"
                        AuthSessionState.ERROR -> "Ошибка"
                        AuthSessionState.LOGGED_OUT -> "Не выполнена"
                    },
                    state = when (snapshot.sessionInfo.state) {
                        AuthSessionState.AUTHENTICATED -> CheckIndicatorState.PASS
                        AuthSessionState.AUTHENTICATING -> CheckIndicatorState.NEUTRAL
                        AuthSessionState.EXPIRED -> CheckIndicatorState.WARN
                        AuthSessionState.ERROR -> CheckIndicatorState.FAIL
                        AuthSessionState.LOGGED_OUT -> CheckIndicatorState.WARN
                    }
                )
                DiagnosticCheckRow(
                    label = "API обнаружены",
                    resultText = if (snapshot.discoveredApis.isEmpty()) "0" else "$availableApisCount / ${snapshot.discoveredApis.size}",
                    state = when {
                        snapshot.timestampMillis == null -> CheckIndicatorState.NEUTRAL
                        availableApisCount > 0 -> CheckIndicatorState.PASS
                        httpOk -> CheckIndicatorState.WARN
                        else -> CheckIndicatorState.FAIL
                    }
                )
            }
        }

        // 4. Refresh Card
        item {
            InspectorCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NextGenIconBadge(
                        icon = Icons.Filled.Schedule,
                        accentColor = CyanAccent,
                        size = 36.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Сведения о системе",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Последнее обновление: ${NetworkUtils.formatTimestamp(snapshot.timestampMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onRunDiagnostics,
                    enabled = !isProbing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("run_diagnostics_button"),
                    shape = TileShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = TextPrimary,
                        disabledContainerColor = palette.secondarySurface,
                        disabledContentColor = TextSecondary
                    ),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clip(TileShape)
                            .background(
                                if (isProbing) {
                                    Brush.horizontalGradient(listOf(palette.secondarySurface, palette.secondarySurface))
                                } else {
                                    Brush.horizontalGradient(listOf(BlueAccent, CyanAccent.copy(alpha = 0.85f)))
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isProbing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = CyanAccent
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Обновление…", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Обновить", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // 4b. Passive WebUI Scanner & Network Tools entry
        if (onOpenResearch != null || onOpenTools != null) {
            item {
                InspectorCard(contentPadding = 0.dp) {
                    if (onOpenResearch != null) {
                        SettingsRow(
                            icon = Icons.Filled.Radar,
                            title = "WebUI-сканер",
                            value = "Маршруты API",
                            iconTint = PurpleAccent,
                            valueColor = CyanAccent,
                            onClick = onOpenResearch,
                            testTag = "diagnostics_open_research_button"
                        )
                    }
                    if (onOpenResearch != null && onOpenTools != null) {
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                    }
                    if (onOpenTools != null) {
                        SettingsRow(
                            icon = Icons.Filled.Build,
                            title = "Сетевые инструменты и защита",
                            value = "Ping • Traceroute • DMZ",
                            iconTint = CyanAccent,
                            valueColor = CyanAccent,
                            onClick = onOpenTools,
                            testTag = "diagnostics_open_tools_button"
                        )
                    }
                }
            }
        }

        // 5. Useful info / Errors
        item {
            val hasErrors = snapshot.diagnosticErrors.isNotEmpty()
            InspectorCard(
                containerColor = if (hasErrors) StatusErrorContainer.copy(alpha = 0.55f) else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NextGenIconBadge(
                        icon = Icons.Filled.Lightbulb,
                        accentColor = if (hasErrors) StatusError else StatusWarning,
                        size = 36.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasErrors) "Обнаружены проблемы" else "Полезная информация",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val tip = when {
                            hasErrors -> snapshot.diagnosticErrors.joinToString("\n") { "• ${it.title}: ${it.explanation}" }
                            isAuthenticated && availableApisCount > 0 -> "Основные сервисы доступны. Приложение получает актуальные данные с роутера."
                            !isAuthenticated && httpOk -> "Роутер отвечает, но для получения IMEI, сети и трафика выполните вход ниже."
                            else -> "Подключитесь к Wi-Fi роутера Huawei (например, 192.168.8.1 или определённый шлюз) и запустите проверку."
                        }
                        Text(
                            text = tip,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    if (!hasErrors && isAuthenticated) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = StatusSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 6. Router Address & Login Card
        item {
            InspectorCard(highlighted = !isAuthenticated) {
                SectionHeader(
                    title = "Подключение и авторизация",
                    subtitle = "Адрес WebUI, режим протокола и сессия администратора",
                    icon = Icons.Filled.Key,
                    accentColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(12.dp))

                RouterLoginFormContent(
                    hostInput = hostInput,
                    hostError = hostError,
                    usernameInput = usernameInput,
                    passwordInput = passwordInput,
                    rememberCredentials = rememberCredentials,
                    sessionInfo = snapshot.sessionInfo,
                    lockoutRemainingSeconds = lockoutRemainingSeconds,
                    isLoggingIn = isLoggingIn,
                    onHostChanged = onHostInputChanged,
                    onUsernameChanged = onUsernameChanged,
                    onPasswordChanged = onPasswordChanged,
                    onRememberChanged = onRememberChanged,
                    onLoginClick = onLoginClick,
                    onLogoutClick = onLogoutClick,
                    onClearSavedClick = onClearSavedClick
                )

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SuggestionChip(
                        onClick = { onApplyPreset("192.168.8.1") },
                        label = { Text(stringResource(R.string.label_default_ip_chip)) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = palette.secondarySurface,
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

                Spacer(modifier = Modifier.height(4.dp))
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
                                selectedContainerColor = BlueMuted,
                                selectedLabelColor = CyanAccent,
                                containerColor = palette.secondarySurface,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }

        // 7. Capability Matrix
        if (snapshot.capabilityMatrix.isNotEmpty()) {
            item {
                InspectorCard {
                    SectionHeader(
                        title = "Возможности устройства",
                        subtitle = "Статус групп API для обнаруженной прошивки",
                        icon = Icons.AutoMirrored.Filled.FactCheck,
                        accentColor = PurpleAccent
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = palette.borderSubtle)
                    Spacer(modifier = Modifier.height(6.dp))

                    snapshot.capabilityMatrix.forEachIndexed { idx, cap ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = palette.borderSubtle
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

        // 7b. 13-Step Sequential Diagnostics
        if (snapshot.diagnosticSteps.isNotEmpty()) {
            item {
                InspectorCard {
                    SectionHeader(
                        title = "Пошаговая диагностика (13 шагов)",
                        subtitle = "Последовательность Wi-Fi -> WebUI -> SessionID -> CSRF -> Авторизация -> API",
                        icon = Icons.AutoMirrored.Filled.FactCheck,
                        accentColor = CyanAccent
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow(
                        label = "Wi-Fi и шлюз",
                        value = buildString {
                            append(
                                when (snapshot.wifiConnected) {
                                    true -> "Wi-Fi активен"
                                    false -> "Wi-Fi отключён"
                                    null -> "Статус не проверялся"
                                }
                            )
                            snapshot.detectedGatewayIp?.let { append(" • шлюз $it") }
                        },
                        monospaceValue = snapshot.detectedGatewayIp != null
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier.testTag("diagnostic_steps_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        snapshot.diagnosticSteps.forEach { step ->
                            DiagnosticStepRow(step = step)
                        }
                    }
                }
            }
        }

        // 8. Expandable Technical Details
        if (snapshot.discoveredApis.isNotEmpty() || snapshot.httpProbe != null || snapshot.httpsProbe != null) {
            item {
                InspectorCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showTechnicalDetails = !showTechnicalDetails }
                            .testTag("toggle_details_button"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NextGenIconBadge(
                                icon = Icons.Filled.Build,
                                accentColor = CyanAccent,
                                size = 32.dp,
                                iconSize = 17.dp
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
                            if (profile.notes.isNotEmpty() || profile.sesTokInfoStatusCode != null || profile.lowercaseSesTokInfoResult != null) {
                                Text(
                                    text = "Профиль авторизации WebUI:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanAccent
                                )
                                profile.sesTokInfoStatusCode?.let { code ->
                                    Text(
                                        text = "• /api/webserver/SesTokInfo: HTTP $code" +
                                            (profile.sesTokInfoRedirectLocation?.let { " -> $it" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                profile.lowercaseSesTokInfoResult?.let { lower ->
                                    Text(
                                        text = "• Проверка регистра /api/webserver/sestokinfo: $lower",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                profile.notes.forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                HorizontalDivider(color = palette.borderSubtle)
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
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(palette.secondarySurface.copy(alpha = 0.65f))
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                        ProvenanceBadge(provenance = api.provenance)
                                        Text(
                                            text = buildString {
                                                append(api.format)
                                                api.httpCode?.let { append(" • HTTP $it") }
                                                api.apiErrorCode?.let { append(" • ERR $it") }
                                                api.latencyMs?.let { append(" • ${it} мс") }
                                                api.redirectLocation?.let { append(" • Location: $it") }
                                                api.cookiesPreserved?.let { append(" • Cookies: ${if (it) "сохранены" else "потеряны"}") }
                                                api.csrfPreserved?.let { append(" • CSRF: ${if (it) "есть" else "нет"}") }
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
                                HorizontalDivider(color = palette.borderSubtle)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "HTTP-заголовки (очищены)",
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

        // 9. Export Report
        if (snapshot.timestampMillis != null) {
            item {
                OutlinedButton(
                    onClick = onCopyReport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("export_report_button"),
                    shape = TileShape,
                    border = BorderStroke(1.dp, palette.glassBorderStart)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Копировать диагностический отчёт", color = TextPrimary)
                }
            }
        }
    }
}

private data class StatusHeroData(
    val color: Color,
    val containerColor: Color,
    val icon: ImageVector,
    val title: String,
    val subtitle: String
)
