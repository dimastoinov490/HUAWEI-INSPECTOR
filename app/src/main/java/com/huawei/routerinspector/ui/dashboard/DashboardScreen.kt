package com.huawei.routerinspector.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.DualTrafficWaveChart
import com.huawei.routerinspector.ui.components.GlassMetricColumnCell
import com.huawei.routerinspector.ui.components.HuaweiFanEmblem
import com.huawei.routerinspector.ui.components.HuaweiRouterHeroCanvas
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.NextGenGlassTile
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.SignalBarsIndicator
import com.huawei.routerinspector.ui.components.computeSignalColor
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun DashboardScreen(
    snapshot: DiagnosticSnapshot,
    onRefresh: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNetworkMobile: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenTraffic: () -> Unit,
    onOpenDevice: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val isProbing = snapshot.connectionState == ConnectionState.PROBING
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val mobile = snapshot.mobileNetwork
    val signal = snapshot.radioSignal
    val wifi = snapshot.wifiInfo
    val traffic = snapshot.trafficStats
    val monitoring = snapshot.monitoringStatus
    val device = snapshot.deviceInfo

    val modelText = device.model.value ?: "Модель не определена"
    val missingShort = if (isAuthenticated) "Недоступно" else "Требуется вход"
    val bars = mobile.signalBars ?: deriveBarsFromSignal(signal.rsrpDbm, signal.rssiDbm)
    val signalColor = computeSignalColor(signal.rsrpDbm, signal.rssiDbm, bars)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Top Header: Huawei emblem + Title + Live status + IP + Refresh + Settings
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    HuaweiFanEmblem(size = 34.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Huawei\nRouter Inspector",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TextPrimary,
                            maxLines = 2
                        )
                        Text(
                            text = "Умная диагностика и мониторинг",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val (dotColor, statusText) = when (snapshot.connectionState) {
                        ConnectionState.CONNECTED -> StatusSuccess to "Подключено"
                        ConnectionState.PROBING -> CyanAccent to "Опрос…"
                        ConnectionState.PARTIAL -> StatusWarning to "Частично"
                        ConnectionState.UNREACHABLE -> StatusError to "Офлайн"
                        ConnectionState.IDLE -> TextTertiary to "Ожидание"
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = dotColor,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = snapshot.targetHost,
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }

                    IconButton(
                        onClick = onRefresh,
                        enabled = !isProbing,
                        modifier = Modifier
                            .size(48.dp)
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

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("overview_settings_auth_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Настройки роутера и приложения",
                            tint = TextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }

        // 2. Hero Section: Pure-Compose Dual-Antenna Router Visual (left) + Glass Status Card (right)
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val sideBySide = maxWidth >= 280.dp
                if (sideBySide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HuaweiRouterHeroCanvas(
                            connectionState = snapshot.connectionState,
                            isAuthenticated = isAuthenticated,
                            modifier = Modifier
                                .weight(0.86f)
                                .height(148.dp)
                        )
                        HeroStatusGlassCard(
                            snapshot = snapshot,
                            modelText = modelText,
                            firmwareText = device.firmwareVersion.value ?: missingShort,
                            webUiText = device.webUiVersion.value ?: missingShort,
                            isAuthenticated = isAuthenticated,
                            onClick = onOpenDevice,
                            modifier = Modifier.weight(1.18f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HuaweiRouterHeroCanvas(
                            connectionState = snapshot.connectionState,
                            isAuthenticated = isAuthenticated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(145.dp)
                        )
                        HeroStatusGlassCard(
                            snapshot = snapshot,
                            modelText = modelText,
                            firmwareText = device.firmwareVersion.value ?: missingShort,
                            webUiText = device.webUiVersion.value ?: missingShort,
                            isAuthenticated = isAuthenticated,
                            onClick = onOpenDevice,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // 2b. Compact Auth / Reconnect Action Strip when unauthenticated or unreachable
        if (!isAuthenticated || snapshot.connectionState == ConnectionState.UNREACHABLE) {
            item {
                val isUnreachable = snapshot.connectionState == ConnectionState.UNREACHABLE
                InspectorCard(highlighted = true, contentPadding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            NextGenIconBadge(
                                icon = if (isUnreachable) Icons.Filled.Refresh else Icons.Filled.Lock,
                                accentColor = if (isUnreachable) StatusError else CyanAccent,
                                size = 36.dp,
                                iconSize = 18.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = when {
                                        isUnreachable -> "Роутер недоступен"
                                        snapshot.sessionInfo.state == AuthSessionState.EXPIRED -> "Сессия истекла"
                                        else -> "Требуется авторизация"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = when {
                                        isUnreachable -> snapshot.diagnosticErrors.firstOrNull()?.title ?: "Проверьте Wi-Fi подключение"
                                        else -> "Войдите по паролю WebUI для полного опроса API"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = if (isUnreachable) onRefresh else onOpenLogin,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isUnreachable) BlueMuted else BlueAccent,
                                contentColor = TextPrimary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("overview_login_button")
                        ) {
                            Text(if (isUnreachable) "Повтор" else "Войти")
                        }
                    }
                }
            }
        }

        // 3. Mobile Network Card
        item {
            InspectorCard(onClick = onOpenNetworkMobile) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        NextGenIconBadge(
                            icon = Icons.Filled.CellTower,
                            accentColor = CyanAccent,
                            size = 44.dp,
                            iconSize = 24.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Мобильная сеть",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = mobile.operatorName ?: if (isAuthenticated) "Нет данных" else "Требуется вход",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = if (mobile.operatorName != null) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val netBadge = shortNetBadge(mobile.networkType)
                                if (netBadge != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(BlueMuted)
                                            .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                            .padding(horizontal = 9.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = netBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = CyanAccent
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SignalBarsIndicator(
                            activeBars = bars ?: 0,
                            totalBars = 5,
                            activeColor = signalColor,
                            barWidth = 4.dp,
                            maxHeight = 24.dp,
                            spacing = 2.5.dp
                        )
                        val dbmNumber = signal.rsrpDbm ?: signal.rssiDbm
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = dbmNumber?.toString() ?: "—",
                                style = MonoTextStyle.copy(
                                    fontSize = 21.sp,
                                    lineHeight = 23.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (dbmNumber != null) TextPrimary else TextSecondary
                            )
                            Text(
                                text = if (dbmNumber != null) "dBm" else (bars?.let { "$it/${mobile.maxSignalBars ?: 5}" } ?: "—"),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassMetricColumnCell(
                        label = "Технология",
                        value = mobile.networkType ?: missingShort,
                        valueColor = if (mobile.networkType != null) TextPrimary else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    GlassMetricColumnCell(
                        label = "Частота",
                        value = signal.frequencyInfo ?: signal.lteBand ?: signal.earfcn?.let { "EARFCN $it" } ?: "Недоступно",
                        monospace = signal.frequencyInfo != null || signal.earfcn != null,
                        valueColor = if (signal.frequencyInfo != null || signal.lteBand != null) TextPrimary else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    GlassMetricColumnCell(
                        label = "Cell ID",
                        value = signal.cellId ?: "Недоступно",
                        monospace = signal.cellId != null,
                        valueColor = if (signal.cellId != null) CyanAccent else TextSecondary,
                        modifier = Modifier.weight(0.95f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadioChipMini(
                        label = "RSRP",
                        value = signal.rsrpRaw ?: signal.rsrpDbm?.let { "$it dBm" } ?: "Недоступно",
                        modifier = Modifier.weight(1f)
                    )
                    RadioChipMini(
                        label = "RSRQ",
                        value = signal.rsrqRaw ?: signal.rsrqDb?.let { "$it dB" } ?: "Недоступно",
                        modifier = Modifier.weight(1f)
                    )
                    RadioChipMini(
                        label = "SINR",
                        value = signal.sinrRaw ?: signal.sinrDb?.let { "$it dB" } ?: "Недоступно",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 4. Traffic Card with Speed + Volume + Real Dual-Wave Chart
        item {
            InspectorCard(onClick = onOpenTraffic) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NextGenIconBadge(
                            icon = Icons.Filled.BarChart,
                            accentColor = BlueAccent,
                            size = 34.dp,
                            iconSize = 18.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Трафик",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                    }
                    Surface(
                        onClick = onOpenTraffic,
                        shape = RoundedCornerShape(50),
                        color = BlueMuted.copy(alpha = 0.72f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            CyanAccent.copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = "Детали →",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = CyanAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val dlBytes = traffic.currentDownloadBytes ?: traffic.totalDownloadBytes
                val ulBytes = traffic.currentUploadBytes ?: traffic.totalUploadBytes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NextGenIconBadge(
                            icon = Icons.Filled.ArrowDownward,
                            accentColor = CyanAccent,
                            size = 32.dp,
                            iconSize = 17.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Загрузка",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Text(
                                text = if (traffic.available) {
                                    NetworkUtils.formatSpeedBytesPerSec(traffic.currentDownloadRateBytesPerSec)
                                } else missingShort,
                                style = MonoTextStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                color = if (traffic.available) TextPrimary else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (dlBytes != null) "Получено: ${NetworkUtils.formatBytes(dlBytes)}" else "Получено: —",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(42.dp)
                            .background(palette.borderSubtle)
                    )

                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NextGenIconBadge(
                            icon = Icons.Filled.ArrowUpward,
                            accentColor = PurpleAccent,
                            size = 32.dp,
                            iconSize = 17.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Отдача",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Text(
                                text = if (traffic.available) {
                                    NetworkUtils.formatSpeedBytesPerSec(traffic.currentUploadRateBytesPerSec)
                                } else missingShort,
                                style = MonoTextStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                color = if (traffic.available) TextPrimary else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (ulBytes != null) "Отправлено: ${NetworkUtils.formatBytes(ulBytes)}" else "Отправлено: —",
                                style = MaterialTheme.typography.labelSmall,
                                color = PurpleAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                DualTrafficWaveChart(
                    samples = snapshot.speedHistory,
                    hasData = traffic.available,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                )
            }
        }

        // 5. Wi-Fi Card
        item {
            InspectorCard(onClick = onOpenWifi) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        NextGenIconBadge(
                            icon = Icons.Filled.Wifi,
                            accentColor = BlueAccent,
                            size = 40.dp,
                            iconSize = 21.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = wifi.ssid ?: "Wi-Fi сеть",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val wifiDot = when (wifi.wifiEnabled) {
                                    true -> StatusSuccess
                                    false -> StatusError
                                    null -> TextTertiary
                                }
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(wifiDot)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = when (wifi.wifiEnabled) {
                                        true -> "Включено"
                                        false -> "Выключен"
                                        null -> missingShort
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when (wifi.wifiEnabled) {
                                        true -> StatusSuccess
                                        false -> StatusError
                                        null -> TextSecondary
                                    }
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = wifi.frequencyBand ?: "Параметры",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Открыть Wi-Fi",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(10.dp))

                val clientsCount = wifi.connectedClientsCount ?: monitoring.currentWifiUser
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassMetricColumnCell(
                        label = "Подключено",
                        value = clientsCount?.let { "$it устр." } ?: "Недоступно",
                        valueColor = if (clientsCount != null) CyanAccent else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    GlassMetricColumnCell(
                        label = "Защита",
                        value = wifi.securityMode ?: "Недоступно",
                        valueColor = if (wifi.securityMode != null) TextPrimary else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    GlassMetricColumnCell(
                        label = "Канал",
                        value = wifi.channel ?: "—",
                        monospace = wifi.channel != null,
                        valueColor = if (wifi.channel != null) TextPrimary else TextSecondary,
                        modifier = Modifier.weight(0.75f)
                    )
                }
            }
        }

        // 6. Quick Action Glass Tiles (4-up dock matching reference)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NextGenGlassTile(
                    title = "Диагностика",
                    icon = Icons.Filled.MonitorHeart,
                    accentColor = CyanAccent,
                    onClick = onOpenDiagnostics,
                    testTag = "quick_tile_diagnostics",
                    modifier = Modifier.weight(1f)
                )
                NextGenGlassTile(
                    title = "Устройство",
                    icon = Icons.Filled.DeveloperBoard,
                    accentColor = PurpleAccent,
                    onClick = onOpenDevice,
                    testTag = "quick_tile_device",
                    modifier = Modifier.weight(1f)
                )
                NextGenGlassTile(
                    title = "Wi-Fi",
                    icon = Icons.Filled.Wifi,
                    accentColor = StatusSuccess,
                    onClick = onOpenWifi,
                    testTag = "quick_tile_wifi",
                    modifier = Modifier.weight(1f)
                )
                NextGenGlassTile(
                    title = "Сеть",
                    icon = Icons.Filled.Public,
                    accentColor = StatusWarning,
                    onClick = onOpenNetworkMobile,
                    testTag = "quick_tile_network",
                    modifier = Modifier.weight(1f)
                )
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

@Composable
private fun HeroStatusGlassCard(
    snapshot: DiagnosticSnapshot,
    modelText: String,
    firmwareText: String,
    webUiText: String,
    isAuthenticated: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val (accent, headline, subline, badgeIcon) = when {
        snapshot.connectionState == ConnectionState.PROBING ->
            HeroCardVisual(CyanAccent, "Опрос роутера…", "Проверка ${snapshot.targetHost}", Icons.Filled.Refresh)
        snapshot.connectionState == ConnectionState.UNREACHABLE ->
            HeroCardVisual(StatusError, "Роутер отключён", "Узел не отвечает", Icons.Filled.Close)
        snapshot.timestampMillis == null ->
            HeroCardVisual(BlueAccent, "Ожидание проверки", "Нажмите Обновить", Icons.Filled.PriorityHigh)
        !isAuthenticated ->
            HeroCardVisual(StatusWarning, "Гостевой режим", "Требуется вход WebUI", Icons.Filled.Lock)
        snapshot.connectionState == ConnectionState.PARTIAL ->
            HeroCardVisual(StatusWarning, "Частичный отклик", "Работает с ограничениями", Icons.Filled.PriorityHigh)
        else ->
            HeroCardVisual(StatusSuccess, "Роутер онлайн", "Работает стабильно", Icons.Filled.Check)
    }

    InspectorCard(
        modifier = modifier,
        contentPadding = 13.dp,
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.5.dp, accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(9.dp))
            Column {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subline,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.65f))
        Spacer(modifier = Modifier.height(8.dp))

        HeroSpecLine(Icons.Filled.Router, "Модель", modelText, CyanAccent)
        Spacer(modifier = Modifier.height(5.dp))
        HeroSpecLine(Icons.Filled.SystemUpdateAlt, "Прошивка", firmwareText, BlueAccent)
        Spacer(modifier = Modifier.height(5.dp))
        HeroSpecLine(Icons.Filled.Dns, "WebUI", webUiText, PurpleAccent)
    }
}

@Composable
private fun HeroSpecLine(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = value,
            style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RadioChipMini(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.secondarySurface.copy(alpha = 0.55f))
            .border(1.dp, palette.borderSubtle.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextTertiary
        )
        Text(
            text = value,
            style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = if (value == "Недоступно") TextSecondary else TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class HeroCardVisual(
    val accent: Color,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

private fun shortNetBadge(networkType: String?): String? {
    if (networkType.isNullOrBlank()) return null
    return when {
        networkType.contains("5G", ignoreCase = true) -> "5G"
        networkType.contains("4G+", ignoreCase = true) || networkType.contains("LTE-A", ignoreCase = true) -> "4G+"
        networkType.contains("4G", ignoreCase = true) || networkType.contains("LTE", ignoreCase = true) -> "4G"
        networkType.contains("3G", ignoreCase = true) || networkType.contains("HSPA", ignoreCase = true) -> "3G"
        networkType.contains("2G", ignoreCase = true) || networkType.contains("GSM", ignoreCase = true) -> "2G"
        else -> networkType.take(5)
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
