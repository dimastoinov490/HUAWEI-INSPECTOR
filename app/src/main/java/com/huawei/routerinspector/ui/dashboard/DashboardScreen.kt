package com.huawei.routerinspector.ui.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.R
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.AuthStatusBadge
import com.huawei.routerinspector.ui.components.ConnectionStatusBadge
import com.huawei.routerinspector.ui.components.HuaweiFanEmblem
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.SignalBarsIndicator
import com.huawei.routerinspector.ui.components.TrafficAreaWave
import com.huawei.routerinspector.ui.components.computeSignalColor
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.BorderSubtle
import com.huawei.routerinspector.ui.theme.CardSurface
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PrimaryBackground
import com.huawei.routerinspector.ui.theme.SecondarySurface
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun DashboardScreen(
    snapshot: DiagnosticSnapshot,
    onRefresh: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenNetworkMobile: () -> Unit,
    onOpenNetworkWifi: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isProbing = snapshot.connectionState == ConnectionState.PROBING
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val mobile = snapshot.mobileNetwork
    val signal = snapshot.radioSignal
    val wifi = snapshot.wifiInfo
    val traffic = snapshot.trafficStats

    val modelTitle = snapshot.deviceInfo.model.value ?: "Модель не определена"
    val bars = mobile.signalBars ?: deriveBarsFromSignal(signal.rsrpDbm, signal.rssiDbm)
    val signalColor = computeSignalColor(signal.rsrpDbm, signal.rssiDbm, bars)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Top Header with Huawei-style emblem, Title, Refresh & Settings/Auth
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
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Huawei Router\nInspector",
                        style = MaterialTheme.typography.titleLarge.copy(
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = TextPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isProbing,
                        modifier = Modifier
                            .size(48.dp)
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
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Обновить данные",
                                tint = TextSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenLogin,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("overview_settings_auth_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Настройки входа и роутера",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }

        // 2. Hero Router Banner + Status + Model + IP
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(166.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(PrimaryBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_router_hero_1796480812113),
                        contentDescription = "Мобильный роутер Huawei",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Seamless edge blending into PrimaryBackground
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        PrimaryBackground.copy(alpha = 0.35f),
                                        Color.Transparent,
                                        PrimaryBackground.copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ConnectionStatusBadge(state = snapshot.connectionState)
                        if (isAuthenticated) {
                            AuthStatusBadge(state = snapshot.sessionInfo.state)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = modelTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "IP: ${snapshot.targetHost}",
                    style = MonoTextStyle,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Compact Login Prompt if unauthenticated or expired
        if (!isAuthenticated) {
            item {
                InspectorCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BlueMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (snapshot.sessionInfo.state == AuthSessionState.EXPIRED) {
                                        "Сессия истекла"
                                    } else {
                                        "Требуется авторизация"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Войдите для просмотра LTE, Wi-Fi и трафика",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = onOpenLogin,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BlueAccent,
                                contentColor = TextPrimary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("overview_login_button")
                        ) {
                            Text("Войти")
                        }
                    }
                }
            }
        }

        // 3. 2x2 Quick Metric Grid (Network / Internet / Download Speed / Upload Speed)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OverviewQuickTile(
                        modifier = Modifier.weight(1f),
                        iconContent = {
                            SignalBarsIndicator(
                                activeBars = bars ?: 0,
                                totalBars = 4,
                                activeColor = if (bars != null) StatusSuccess else TextTertiary,
                                barWidth = 4.dp,
                                maxHeight = 20.dp
                            )
                        },
                        title = mobile.networkType ?: "Мобильная сеть",
                        value = when {
                            mobile.networkType != null -> mobile.networkType
                            isAuthenticated -> "Недоступно"
                            else -> "Требуется вход"
                        },
                        valueColor = if (mobile.networkType != null) CyanAccent else TextSecondary,
                        onClick = onOpenNetworkMobile
                    )

                    val internetLabel = when (mobile.internetConnected) {
                        true -> "Доступен"
                        false -> "Отключён"
                        null -> if (isAuthenticated) "Недоступно" else "Требуется вход"
                    }
                    val internetColor = when (mobile.internetConnected) {
                        true -> StatusSuccess
                        false -> StatusError
                        null -> TextSecondary
                    }
                    OverviewQuickTile(
                        modifier = Modifier.weight(1f),
                        iconContent = {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(BlueMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        title = "Интернет",
                        value = internetLabel,
                        valueColor = internetColor,
                        onClick = onOpenDiagnostics
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OverviewQuickTile(
                        modifier = Modifier.weight(1f),
                        iconContent = {
                            Icon(
                                imageVector = Icons.Filled.ArrowDownward,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        title = "Загрузка",
                        value = if (traffic.available) {
                            NetworkUtils.formatSpeedBytesPerSec(traffic.currentDownloadRateBytesPerSec)
                        } else {
                            "Недоступно"
                        },
                        valueColor = if (traffic.available) TextPrimary else TextSecondary
                    )

                    OverviewQuickTile(
                        modifier = Modifier.weight(1f),
                        iconContent = {
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                tint = BlueAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        title = "Отдача",
                        value = if (traffic.available) {
                            NetworkUtils.formatSpeedBytesPerSec(traffic.currentUploadRateBytesPerSec)
                        } else {
                            "Недоступно"
                        },
                        valueColor = if (traffic.available) TextPrimary else TextSecondary
                    )
                }
            }
        }

        // 4. Mobile Network Summary Card (clickable -> Network tab)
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
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BlueMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CellTower,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Мобильная сеть",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = when {
                                    mobile.available -> listOfNotNull(
                                        mobile.operatorName,
                                        mobile.networkType
                                    ).joinToString(" • ").ifBlank { "Данные получены" }
                                    isAuthenticated -> mobile.unavailableReason ?: "Недоступно"
                                    else -> "Требуется вход администратора"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Открыть раздел Сеть",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SignalBarsIndicator(
                                activeBars = bars ?: 0,
                                totalBars = 5,
                                activeColor = signalColor,
                                barWidth = 3.dp,
                                maxHeight = 14.dp,
                                spacing = 2.dp
                            )
                            val dbmText = signal.rsrpRaw ?: signal.rssiRaw
                            if (dbmText != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = dbmText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Wi-Fi Summary Card (clickable -> Network Wi-Fi tab)
        item {
            InspectorCard(onClick = onOpenNetworkWifi) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BlueMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Wifi,
                                contentDescription = null,
                                tint = BlueAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Wi-Fi",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            val wifiLine = when {
                                wifi.available -> listOfNotNull(
                                    wifi.ssid,
                                    wifi.channel?.let { "Канал: $it" },
                                    wifi.frequencyBand
                                ).joinToString(" • ").ifBlank { "Активен" }
                                isAuthenticated -> wifi.unavailableReason ?: "Недоступно"
                                else -> "Требуется вход администратора"
                            }
                            Text(
                                text = wifiLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Group,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = wifi.connectedClientsCount?.toString() ?: "—",
                            style = MonoTextStyle.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "клиентов",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // 6. Session Traffic Card with subtle bottom wave
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CardSurface,
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    TrafficAreaWave(
                        hasData = traffic.available,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .align(Alignment.BottomCenter)
                    )
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.BarChart,
                                    contentDescription = null,
                                    tint = BlueAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Трафик за сессию",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }
                            if (traffic.available && traffic.currentConnectSeconds != null) {
                                Text(
                                    text = NetworkUtils.formatDurationSeconds(traffic.currentConnectSeconds),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAccent
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (traffic.available) {
                            val dlBytes = traffic.currentDownloadBytes ?: traffic.totalDownloadBytes
                            val ulBytes = traffic.currentUploadBytes ?: traffic.totalUploadBytes
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Text(
                                    text = "↓ ${NetworkUtils.formatBytes(dlBytes)}",
                                    style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = "↑ ${NetworkUtils.formatBytes(ulBytes)}",
                                    style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                                    color = CyanAccent
                                )
                            }
                        } else {
                            Text(
                                text = traffic.unavailableReason ?: "Статистика трафика недоступна",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }

        // Last update timestamp footer
        item {
            Text(
                text = "Последнее обновление: ${NetworkUtils.formatTimestamp(snapshot.timestampMillis)}",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun OverviewQuickTile(
    title: String,
    value: String,
    valueColor: Color,
    iconContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            iconContent()
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.heightIn(min = 64.dp),
            color = SecondarySurface,
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)
        ) {
            content()
        }
    } else {
        Surface(
            modifier = modifier.heightIn(min = 64.dp),
            color = SecondarySurface,
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)
        ) {
            content()
        }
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
