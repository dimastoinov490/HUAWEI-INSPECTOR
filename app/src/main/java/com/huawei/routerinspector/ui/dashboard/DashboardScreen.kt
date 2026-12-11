package com.huawei.routerinspector.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.QuickTile
import com.huawei.routerinspector.ui.components.RouterHeroVisual
import com.huawei.routerinspector.ui.components.SettingsRow
import com.huawei.routerinspector.ui.components.SignalBarsIndicator
import com.huawei.routerinspector.ui.components.WifiDisableWarningDialog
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
    val color: Color,
    val container: Color
)

/** Glass tile look of the mockup: #1A2654 -> #0B112B with a blue-to-violet hairline border. */
private val TileShapeMockup = RoundedCornerShape(18.dp)
private val TileBorderBrush = Brush.linearGradient(
    listOf(
        Color(0x8C60A5FA),
        Color(0x407C3AED),
        Color(0x261E293B)
    )
)
private val TileFillBrush = Brush.linearGradient(
    listOf(Color(0xB81A2654), Color(0xD10B112B))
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
    onOpenLteMonitor: () -> Unit = {},
    onOpenClients: () -> Unit = {},
    onOpenSms: () -> Unit = {},
    onOpenResearch: () -> Unit = {},
    onOpenTools: () -> Unit = {},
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        // 1. Header: menu/refresh on the left, two-line title in the centre, account on the right
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onRefresh,
                    enabled = !isProbing,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("overview_refresh_button")
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = CyanAccent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Menu,
                            contentDescription = "Обновить данные",
                            tint = Color(0xFFB8A6FF),
                            modifier = Modifier
                                .size(26.dp)
                                .drawBehind {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(
                                                Color(0xFF7C3AED).copy(alpha = 0.32f),
                                                Color.Transparent
                                            ),
                                            center = center,
                                            radius = size.minDimension * 1.15f
                                        ),
                                        radius = size.minDimension * 1.15f
                                    )
                                }
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Huawei",
                        fontSize = 22.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(
                        text = "Router Inspector",
                        fontSize = 20.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    // Data age is visible: an old probe is never shown as a fresh one.
                    Text(
                        text = "Обновлено: " + com.huawei.routerinspector.utils.NetworkUtils
                            .formatTimestamp(snapshot.timestampMillis),
                        fontSize = 11.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.testTag("overview_last_updated")
                    )
                }

                IconButton(
                    onClick = onOpenLogin,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("overview_login_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = if (isAuthenticated) "Сессия администратора" else "Войти",
                        tint = if (isAuthenticated) StatusSuccess else Color(0xFFB8A6FF),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // 2. Hero: router drawing on a soft blue-violet halo + status pill
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(135.dp)
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFF3B82F6).copy(alpha = 0.34f),
                                        Color(0xFF7C3AED).copy(alpha = 0.18f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.5f, size.height * 0.66f),
                                    radius = size.width * 0.60f
                                ),
                                radius = size.width * 0.60f,
                                center = Offset(size.width * 0.5f, size.height * 0.66f)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    RouterHeroVisual(
                        connectionState = snapshot.connectionState,
                        isAuthenticated = isAuthenticated,
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .height(135.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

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

        // 3. Model / Firmware card: sheen gradient, two square badges, stacked label + value
        item {
            InspectorCard(contentPadding = 4.dp, premiumSheen = true, onClick = onOpenDevice) {
                DashboardInfoRow(
                    icon = Icons.Filled.Devices,
                    label = "Модель",
                    value = modelText,
                    iconTint = Color(0xFF3B82F6),
                    valueColor = TextPrimary
                )
                DashboardInfoRow(
                    icon = Icons.Filled.Memory,
                    label = "Прошивка",
                    value = device.firmwareVersion.value ?: missingShort,
                    iconTint = Color(0xFF6D5BF5),
                    valueColor = if (device.firmwareVersion.value != null) TextPrimary else TextSecondary,
                    monospace = device.firmwareVersion.value != null
                )
            }
        }

        // 4. 2x2 equal glass tiles
        item {
            val netLabel = mobile.networkType ?: missingShort
            Column(verticalArrangement = Arrangement.spacedBy(CardSpacing)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(CardSpacing)
                ) {
                    DashboardTile(
                        onClick = onOpenNetworkMobile,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        accent = CyanAccent,
                        minHeight = 92.dp
                    ) {
                        Text(
                            text = "Мобильная сеть",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = netLabel,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (mobile.networkType != null) TextPrimary else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            SignalBarsIndicator(
                                activeBars = bars ?: 0,
                                totalBars = 5,
                                activeColor = StatusSuccess,
                                barWidth = 4.dp,
                                maxHeight = 18.dp,
                                spacing = 2.5.dp,
                                gradientColors = listOf(Color(0xFF34D399), Color(0xFF0EA5E9))
                            )
                        }
                    }

                    DashboardTile(
                        onClick = onOpenNetworkMobile,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        accent = BlueAccent,
                        minHeight = 92.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlowGlyph(icon = Icons.Filled.CellTower, color = BlueAccent, size = 28.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Оператор",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = mobile.operatorName ?: missingShort,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (mobile.operatorName != null) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(CardSpacing)
                ) {
                    DashboardTile(
                        onClick = onOpenTraffic,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        accent = CyanAccent,
                        minHeight = 92.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlowGlyph(icon = Icons.Filled.ArrowDownward, color = CyanAccent, size = 28.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Загрузка",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (traffic.available) {
                                        NetworkUtils.formatSpeedBytesPerSec(traffic.currentDownloadRateBytesPerSec)
                                    } else missingShort,
                                    style = MonoTextStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                                    color = if (traffic.available) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    DashboardTile(
                        onClick = onOpenTraffic,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        accent = PurpleAccent,
                        minHeight = 92.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlowGlyph(icon = Icons.Filled.ArrowUpward, color = Color(0xFFA855F7), size = 28.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Отдача",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (traffic.available) {
                                        NetworkUtils.formatSpeedBytesPerSec(traffic.currentUploadRateBytesPerSec)
                                    } else missingShort,
                                    style = MonoTextStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                                    color = if (traffic.available) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Four equal square shortcuts
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickTile(
                    title = "Wi-Fi",
                    icon = Icons.Filled.Wifi,
                    accentColor = CyanAccent,
                    onClick = onOpenWifi,
                    testTag = "quick_tile_wifi",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Статистика",
                    icon = Icons.Filled.BarChart,
                    accentColor = BlueAccent,
                    onClick = onOpenTraffic,
                    testTag = "quick_tile_traffic",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Диагностика",
                    icon = Icons.Filled.MonitorHeart,
                    accentColor = Color(0xFF7C6BF5),
                    onClick = onOpenDiagnostics,
                    testTag = "quick_tile_diagnostics",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Настройки",
                    icon = Icons.Filled.Settings,
                    accentColor = BlueAccent,
                    onClick = onOpenSettings,
                    testTag = "quick_tile_settings",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            val unreadSmsCount = controlState.smsMessages.count { it.unread }
            Row(
                modifier = Modifier.fillMaxWidth().height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickTile(
                    title = "LTE-Монитор",
                    icon = Icons.Filled.CellTower,
                    accentColor = CyanAccent,
                    onClick = onOpenLteMonitor,
                    testTag = "quick_tile_lte_monitor",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Клиенты",
                    icon = Icons.Filled.Devices,
                    accentColor = BlueAccent,
                    onClick = onOpenClients,
                    testTag = "quick_tile_clients",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = if (unreadSmsCount > 0) "SMS ($unreadSmsCount)" else "SMS",
                    icon = Icons.Filled.Message,
                    accentColor = StatusSuccess,
                    onClick = onOpenSms,
                    testTag = "quick_tile_sms",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Сканер WebUI",
                    icon = Icons.Filled.Search,
                    accentColor = PurpleAccent,
                    onClick = onOpenResearch,
                    testTag = "quick_tile_research",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickTile(
                    title = "Сеть",
                    icon = Icons.Filled.CellTower,
                    accentColor = CyanAccent,
                    onClick = onOpenNetworkMobile,
                    testTag = "quick_tile_network",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Инструменты",
                    icon = Icons.Filled.Build,
                    accentColor = StatusWarning,
                    onClick = onOpenTools,
                    testTag = "quick_tile_tools",
                    modifier = Modifier.weight(1f)
                )
                QuickTile(
                    title = "Устройство",
                    icon = Icons.Filled.Devices,
                    accentColor = PurpleAccent,
                    onClick = onOpenDevice,
                    testTag = "quick_tile_device",
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.weight(1f))
            }
        }

        // 6. Quick control card (authenticated only)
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

        // 7. Timestamp footer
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

/** Equal glass tile of the mockup: translucent navy fill and a blue-to-violet hairline border. */
@Composable
private fun DashboardTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = CyanAccent,
    minHeight: androidx.compose.ui.unit.Dp = 88.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = minHeight),
        color = Color.Transparent,
        shape = TileShapeMockup,
        border = BorderStroke(1.dp, TileBorderBrush)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .background(TileFillBrush)
                .background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(0f, 0f),
                        radius = 520f
                    )
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
            content = content
        )
    }
}

/** Large standalone vector glyph with a soft neon halo, as on the "Загрузка" / "Оператор" tiles. */
@Composable
private fun GlowGlyph(
    icon: ImageVector,
    color: Color,
    size: androidx.compose.ui.unit.Dp
) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = color,
        modifier = Modifier
            .size(size)
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(8.dp),
                clip = false,
                ambientColor = color.copy(alpha = 0.85f),
                spotColor = color.copy(alpha = 0.85f)
            )
    )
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
    icon: ImageVector,
    label: String,
    value: String,
    iconTint: Color,
    valueColor: Color = TextPrimary,
    monospace: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NextGenIconBadge(
            icon = icon,
            accentColor = iconTint,
            size = 44.dp,
            iconSize = 22.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                color = TextSecondary,
                maxLines = 1
            )
            Text(
                text = value,
                style = if (monospace) {
                    MonoTextStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold)
                },
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
