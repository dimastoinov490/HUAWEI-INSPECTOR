package com.huawei.routerinspector.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.R
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.models.RefreshIntervalOption
import com.huawei.routerinspector.models.ThemeStyleOption
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.ConnectionStatusBadge
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.RouterLoginFormContent
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.TileShape
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    snapshot: DiagnosticSnapshot,
    hostInput: String,
    hostError: String?,
    selectedProtocol: ProtocolScheme,
    usernameInput: String,
    passwordInput: String,
    rememberCredentials: Boolean,
    lockoutRemainingSeconds: Long,
    isLoggingIn: Boolean,
    refreshInterval: RefreshIntervalOption,
    themeStyle: ThemeStyleOption,
    onHostInputChanged: (String) -> Unit,
    onApplyPreset: (String) -> Unit,
    onProtocolSelected: (ProtocolScheme) -> Unit,
    onRefreshGateway: () -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onRememberChanged: (Boolean) -> Unit,
    onLoginClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onClearSavedClick: () -> Unit,
    onRefreshIntervalSelected: (RefreshIntervalOption) -> Unit,
    onThemeStyleSelected: (ThemeStyleOption) -> Unit,
    onRunDiagnostics: () -> Unit,
    onOpenApiDiagnostics: () -> Unit,
    onCopyReport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        // 1. Header with Back button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Настройки",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
                ConnectionStatusBadge(state = snapshot.connectionState)
            }
        }

        // 2. Auth & Router IP Card
        item {
            InspectorCard {
                SectionHeader(
                    title = "Роутер и авторизация",
                    subtitle = "Адрес EMUI WebUI, протокол и пароль администратора",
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

                Text(
                    text = "Быстрый выбор адреса и протокола",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SuggestionChip(
                        onClick = { onApplyPreset("192.168.1.1") },
                        label = { Text("192.168.1.1") },
                        modifier = Modifier.testTag("settings_host_preset_192_168_1_1"),
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = palette.secondarySurface,
                            labelColor = CyanAccent
                        )
                    )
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
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Обновить шлюз Wi-Fi",
                            tint = TextSecondary
                        )
                    }
                }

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

        // 3. Auto-Refresh Interval
        item {
            InspectorCard {
                SectionHeader(
                    title = "Интервал автообновления",
                    subtitle = "Периодический опрос телеметрии без повторного входа",
                    icon = Icons.Filled.Autorenew,
                    accentColor = BlueAccent
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RefreshIntervalOption.entries.forEach { option ->
                        FilterChip(
                            selected = refreshInterval == option,
                            onClick = { onRefreshIntervalSelected(option) },
                            label = { Text(option.labelRu) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BlueMuted,
                                selectedLabelColor = CyanAccent,
                                containerColor = palette.secondarySurface,
                                labelColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("refresh_interval_${option.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // 4. Dark Theme Selection
        item {
            InspectorCard {
                SectionHeader(
                    title = "Тема оформления",
                    subtitle = "Цветовая палитра интерфейса",
                    icon = Icons.Filled.ColorLens,
                    accentColor = PurpleAccent
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemeStyleOption.entries.forEach { style ->
                        FilterChip(
                            selected = themeStyle == style,
                            onClick = { onThemeStyleSelected(style) },
                            label = { Text(style.labelRu) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BlueMuted,
                                selectedLabelColor = CyanAccent,
                                containerColor = palette.secondarySurface,
                                labelColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("theme_style_${style.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // 5. Connection Metadata & API Diagnostics
        item {
            InspectorCard {
                SectionHeader(
                    title = "Диагностика API и отчёт",
                    subtitle = "Детальная матрица эндпоинтов, заголовков и протокола",
                    icon = Icons.Filled.BugReport,
                    accentColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(6.dp))

                KeyValueRow("Текущий хост", snapshot.targetHost, monospaceValue = true)
                KeyValueRow("Шлюз Wi-Fi", snapshot.detectedGatewayIp ?: "Не определён", monospaceValue = snapshot.detectedGatewayIp != null)
                KeyValueRow("Семья авторизации", snapshot.sessionInfo.authProfile.family.labelRu)
                KeyValueRow("Режим Read-Only", "Активен (без записи настроек)")

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onRunDiagnostics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_run_diagnostics_button"),
                    shape = TileShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanAccent,
                        contentColor = TextPrimary
                    )
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Повторить диагностику")
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onOpenApiDiagnostics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_open_diagnostics_button"),
                    shape = TileShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlueAccent,
                        contentColor = TextPrimary
                    )
                ) {
                    Icon(Icons.Filled.Router, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Открыть диагностику API")
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onCopyReport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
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
                    Text("Копировать отчёт", color = TextPrimary)
                }
            }
        }
    }
}
