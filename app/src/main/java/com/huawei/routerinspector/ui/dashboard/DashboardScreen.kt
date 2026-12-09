package com.huawei.routerinspector.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.HeroStatusPill
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.MetricTile
import com.huawei.routerinspector.ui.components.QuickTile
import com.huawei.routerinspector.ui.components.RouterHeroVisual
import com.huawei.routerinspector.ui.components.SettingsRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.SignalBarsIndicator
import com.huawei.routerinspector.ui.components.StatusPill
import com.huawei.routerinspector.ui.components.WifiDisableWarningDialog
import com.huawei.routerinspector.ui.components.computeSignalColor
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
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

private data class HeroPill(
    val title: String,
    val subtitle: String,
    val color: androidx.compose.ui.graphics.Color,
    val container: androidx.compose.ui.graphics.Color
)

@Composable
fun DashboardScreen(
    snapshot: DiagnosticSnapshot,
    controlState: RouterControlState = RouterControlState(),
    onRefresh: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNetworkMobile: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenTraffic: () -> Unit,
    onOpenDevice: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onToggleMobileData: (Boolean) -> Unit = {},
    onToggleWifi: (Boolean) -> Unit = {},
    onRebootRouter: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val isProbing = snapshot.connectionState == ConnectionState.PROBING
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val mobile = snapshot.mobileNetwork
    val signal = snapshot.radioSignal
    val traffic = snapshot.trafficStats
    val device = snapshot.deviceInfo
    val wifi = snapshot.wifiInfo

    var showWifiDisableWarning by remember { mutableStateOf(false) }
    var showRebootConfirm by remember { mutableStateOf(false) }

    if (showWifiDisableWarning) {
        WifiDisableWarningDialog(
            onConfirm = {
                showWifiDisableWarning = false
                onToggleWifi(false)
            },
            onDismiss = { showWifiDisableWarning = false }
        )
    }

    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
            containerColor = palette.cardSurface,
            title = {
                Text(
                    text = "Перезагрузить роутер?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Соединение по Wi-Fi и мобильный интернет будут временно прерваны на 1–2 минуты до завершения перезагрузки.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRebootConfirm = false
                        onRebootRouter()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusWarning,
                        contentColor = palette.background
                    ),
                    modifier = Modifier.testTag("reboot_confirm_button")
                ) {
                    Text("Перезагрузить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRebootConfirm = false }) {
                    Text("Отмена", color = CyanAccent)
                }
            },
            modifier = Modifier.testTag("reboot_confirm_dialog")
        )
    }

    val modelText = device.model.value ?: "Модель не определена"
    val missingShort = if (isAuthenticated) "Недоступно" else "Требуется вход"
    val bars = mobile.signalBars ?: deriveBarsFromSignal(signal.rsrpDbm, signal.rssiDbm)
    val signalColor = computeSignalColor(signal.rsrpDbm, signal.rssiDbm, bars)

    // Entering the Overview tab always starts from the top of the page.
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        listState.scrollToItem(0)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        // 1. Top header: refresh on the left, app name in the centre, account on the right
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onRefresh,
                    enabled = !isProbing,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("overview_refresh_button")
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CyanAccent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Обновить данные",
                            tint = CyanAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Huawei Router Inspector",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = snapshot.targetHost,
                        style = MonoTextStyle.copy(fontSize = 10.sp),
                        color = TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onOpenLogin,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("overview_login_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = if (isAuthenticated) "Сессия администратора" else "Войти",
                        tint = if (isAuthenticated) StatusSuccess else CyanAccent,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // 2. Hero Block: Router image or vector/canvas + Status Pill
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RouterHeroVisual(
                    connectionState = snapshot.connectionState,
                    isAuthenticated = isAuthenticated,
                    modifier = Modifier
                        .fillMaxWidth(0.80f)
                        .height(135.dp)
                )

                val pill = when {
                    isProbing -> HeroPill("Опрос роутера…", "Проверяем соединение", CyanAccent, CyanMuted)
                    snapshot.connectionState == ConnectionState.UNREACHABLE ->
                        HeroPill("Нет сети", "Роутер недоступен", StatusError, StatusErrorContainer)
                    snapshot.timestampMillis == null ->
                        HeroPill("Ожидание проверки", "Нажмите обновить", TextSecondary, BlueMuted)
                    !isAuthenticated ->
                        HeroPill("Гостевой режим", "Нужен вход для полных данных", StatusWarning, StatusWarningContainer)
                    snapshot.connectionState == ConnectionState.PARTIAL ->
                        HeroPill("Частичный отклик", "Часть данных недоступна", StatusWarning, StatusWarningContainer)
                    else ->
                        HeroPill("Подключено", "Работает стабильно", StatusSuccess, StatusSuccessContainer)
                }

                HeroStatusPill(
                    title = pill.title,
                    subtitle = pill.subtitle,
                    color = pill.color,
                    containerColor = pill.container,
                    leadingCheck = snapshot.connectionState == ConnectionState.CONNECTED && isAuthenticated
                )
            }
        }

        // 3. Model / Firmware card: icon left, stacked label + value right
        item {
            InspectorCard(contentPadding = 0.dp, premiumSheen = true, onClick = onOpenDevice) {
                DashboardInfoRow(
                    icon = Icons.Filled.Router,
                    label = "Модель",
                    value = modelText,
                    iconTint = CyanAccent,
                    valueColor = TextPrimary
                )
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                DashboardInfoRow(
                    icon = Icons.Filled.SystemUpdateAlt,
                    label = "Прошивка",
                    value = device.firmwareVersion.value ?: missingShort,
                    iconTint = PurpleAccent,
                    valueColor = if (device.firmwareVersion.value != null) TextPrimary else TextSecondary,
                    monospace = device.firmwareVersion.value != null
                )
            }
        }

        // 4. 2x2 Equal MetricTile Grid: Mobile Network, Operator, Download, Upload
        item {
            val netLabel = shortNetBadge(mobile.networkType) ?: mobile.networkType ?: missingShort
            val dlBytes = traffic.currentDownloadBytes ?: traffic.totalDownloadBytes
            val ulBytes = traffic.currentUploadBytes ?: traffic.totalUploadBytes

            Column(verticalArrangement = Arrangement.spacedBy(CardSpacing)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(CardSpacing)
                ) {
                    MetricTile(
                        label = "Мобильная сеть",
                        value = netLabel,
                        icon = Icons.Filled.CellTower,
                        accentColor = CyanAccent,
                        valueColor = if (mobile.networkType != null) TextPrimary else TextSecondary,
                        valueTrailing = {
                            SignalBarsIndicator(
                                activeBars = bars ?: 0,
                                totalBars = 5,
                                activeColor = signalColor,
                                barWidth = 3.dp,
                                maxHeight = 13.dp,
                                spacing = 1.5.dp
                            )
                        },
                        onClick = onOpenNetworkMobile,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Оператор",
                        value = mobile.operatorName ?: missingShort,
                        icon = Icons.Filled.Public,
                        accentColor = BlueAccent,
                        valueColor = if (mobile.operatorName != null) TextPrimary else TextSecondary,
                        onClick = onOpenNetworkMobile,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(CardSpacing)
                ) {
                    MetricTile(
                        label = "Загрузка",
                        value = if (traffic.available) {
                            NetworkUtils.formatSpeedBytesPerSec(traffic.currentDownloadRateBytesPerSec)
                        } else missingShort,
                        subtitle = dlBytes?.let { "Всего: ${NetworkUtils.formatBytes(it)}" },
                        icon = Icons.Filled.ArrowDownward,
                        accentColor = CyanAccent,
                        valueColor = if (traffic.available) TextPrimary else TextSecondary,
                        monospaceValue = traffic.available,
                        onClick = onOpenTraffic,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Отдача",
                        value = if (traffic.available) {
                            NetworkUtils.formatSpeedBytesPerSec(traffic.currentUploadRateBytesPerSec)
                        } else missingShort,
                        subtitle = ulBytes?.let { "Всего: ${NetworkUtils.formatBytes(it)}" },
                        icon = Icons.Filled.ArrowUpward,
                        accentColor = PurpleAccent,
                        valueColor = if (traffic.available) TextPrimary else TextSecondary,
                        monospaceValue = traffic.available,
                        onClick = onOpenTraffic,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 5. 4 Equal Quick Navigation Tiles: Wi-Fi, Статистика, Диагностика, Настройки
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickTile(
                    title = "Wi-Fi",
                    icon = Icons.Filled.Wifi,
                    accentColor = BlueAccent,
                    onClick = onOpenWifi,
                    testTag = "quick_tile_wifi",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Статистика",
                    icon = Icons.Filled.BarChart,
                    accentColor = CyanAccent,
                    onClick = onOpenTraffic,
                    testTag = "quick_tile_traffic",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Диагностика",
                    icon = Icons.Filled.MonitorHeart,
                    accentColor = StatusSuccess,
                    onClick = onOpenDiagnostics,
                    testTag = "quick_tile_diagnostics",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Настройки",
                    icon = Icons.Filled.Settings,
                    accentColor = PurpleAccent,
                    onClick = onOpenSettings,
                    testTag = "quick_tile_settings",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 6. Quick Control Card (Authenticated)
        if (isAuthenticated) {
            item {
                val mobileDataChecked = controlState.mobileDataEnabled ?: (mobile.internetConnected == true)
                val wifiChecked = wifi.wifiEnabled == true

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Быстрое управление",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    InspectorCard(contentPadding = 0.dp) {
                        SettingsRow(
                            icon = Icons.Filled.CellTower,
                            title = "Мобильные данные",
                            value = when (controlState.mobileDataEnabled) {
                                true -> "Вкл"
                                false -> "Выкл"
                                null -> null
                            },
                            iconTint = CyanAccent,
                            trailing = {
                                Switch(
                                    checked = mobileDataChecked,
                                    onCheckedChange = onToggleMobileData,
                                    enabled = !controlState.isBusy,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = TextPrimary,
                                        checkedTrackColor = CyanAccent,
                                        uncheckedThumbColor = TextSecondary,
                                        uncheckedTrackColor = palette.secondarySurface
                                    ),
                                    modifier = Modifier.testTag("dashboard_mobile_data_switch")
                                )
                            }
                        )
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        SettingsRow(
                            icon = Icons.Filled.Wifi,
                            title = "Wi-Fi роутера",
                            value = when (wifi.wifiEnabled) {
                                true -> "Вкл"
                                false -> "Выкл"
                                null -> null
                            },
                            iconTint = BlueAccent,
                            trailing = {
                                Switch(
                                    checked = wifiChecked,
                                    onCheckedChange = { enable ->
                                        if (enable) {
                                            onToggleWifi(true)
                                        } else {
                                            showWifiDisableWarning = true
                                        }
                                    },
                                    enabled = !controlState.isBusy,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = TextPrimary,
                                        checkedTrackColor = BlueAccent,
                                        uncheckedThumbColor = TextSecondary,
                                        uncheckedTrackColor = palette.secondarySurface
                                    ),
                                    modifier = Modifier.testTag("dashboard_wifi_switch")
                                )
                            }
                        )
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
                        SettingsRow(
                            icon = Icons.Filled.PowerSettingsNew,
                            title = "Перезагрузить",
                            value = "Роутер",
                            iconTint = StatusWarning,
                            valueColor = StatusWarning,
                            onClick = { if (!controlState.isBusy) showRebootConfirm = true },
                            testTag = "dashboard_reboot_button"
                        )
                    }
                }
            }
        }

        // 7. Timestamp Footer
        item {
            Text(
                text = "Последнее обновление: ${NetworkUtils.formatTimestamp(snapshot.timestampMillis)}",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            )
        }
    }
}

private fun shortNetBadge(networkType: String?): String? {
    if (networkType.isNullOrBlank()) return null
    return when {
        networkType.contains("5G", ignoreCase = true) -> "5G"
        networkType.contains("4G+", ignoreCase = true) || networkType.contains("LTE-A", ignoreCase = true) -> "4G+"
        networkType.contains("4G", ignoreCase = true) || networkType.contains("LTE", ignoreCase = true) -> "4G"
        networkType.contains("3G", ignoreCase = true) || networkType.contains("HSPA", ignoreCase = true) || networkType.contains("UMTS", ignoreCase = true) -> "3G"
        networkType.contains("2G", ignoreCase = true) || networkType.contains("GSM", ignoreCase = true) -> "2G"
        else -> networkType.take(6)
    }
}

private fun deriveBarsFromSignal(rsrpDbm: Int?, rssiDbm: Int?): Int? {
    return when {
        rsrpDbm != null -> when {
            rsrpDbm >= -80 -> 5
            rsrpDbm >= -90 -> 4
            rsrpDbm >= -100 -> 3
            rsrpDbm >= -110 -> 2
            else -> 1
        }
        rssiDbm != null -> when {
            rssiDbm >= -65 -> 5
            rssiDbm >= -75 -> 4
            rssiDbm >= -85 -> 3
            rssiDbm >= -95 -> 2
            else -> 1
        }
        else -> null
    }
}

@Composable
private fun DashboardInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    iconTint: androidx.compose.ui.graphics.Color,
    valueColor: androidx.compose.ui.graphics.Color = TextPrimary,
    monospace: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NextGenIconBadge(
            icon = icon,
            accentColor = iconTint,
            size = 32.dp,
            iconSize = 17.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = TextSecondary,
                maxLines = 1
            )
            Text(
                text = value,
                style = if (monospace) {
                    MonoTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold)
                },
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
