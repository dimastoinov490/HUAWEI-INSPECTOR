package com.huawei.routerinspector.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.R
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.ConnectionStatusBadge
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BorderSubtle
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PrimaryBackground
import com.huawei.routerinspector.ui.theme.SecondarySurface
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun DashboardScreen(
    snapshot: DiagnosticSnapshot,
    onRunDiagnostics: () -> Unit,
    onOpenConnection: () -> Unit,
    onOpenDevice: () -> Unit,
    onCopySummary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isProbing = snapshot.connectionState == ConnectionState.PROBING
    val infiniteTransition = rememberInfiniteTransition(label = "probePulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header banner
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.app_version_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanAccent
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(listOf(CyanAccent.copy(alpha = 0.2f), BlueAccent.copy(alpha = 0.2f)))
                        )
                        .border(1.dp, CyanAccent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Router,
                        contentDescription = "Иконка роутера",
                        tint = CyanAccent,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Main Hero Diagnostic Card
        item {
            InspectorCard(accentGlow = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ConnectionStatusBadge(
                        state = snapshot.connectionState,
                        modifier = if (isProbing) Modifier.alpha(pulseAlpha) else Modifier
                    )
                    Text(
                        text = snapshot.targetHost,
                        style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = CyanAccent
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(10.dp))

                KeyValueRow(
                    label = "Модель роутера",
                    value = snapshot.deviceInfo.model.value ?: snapshot.deviceInfo.model.confidence.labelRu,
                    monospaceValue = snapshot.deviceInfo.model.value != null,
                    valueColor = if (snapshot.deviceInfo.model.value != null) TextPrimary else TextSecondary
                )
                KeyValueRow(
                    label = "Версия прошивки",
                    value = snapshot.deviceInfo.firmwareVersion.value
                        ?: snapshot.deviceInfo.firmwareVersion.confidence.labelRu,
                    monospaceValue = snapshot.deviceInfo.firmwareVersion.value != null,
                    valueColor = if (snapshot.deviceInfo.firmwareVersion.value != null) TextPrimary else TextSecondary
                )
                KeyValueRow(
                    label = "Версия WebUI",
                    value = snapshot.deviceInfo.webUiVersion.value
                        ?: snapshot.deviceInfo.webUiVersion.confidence.labelRu,
                    monospaceValue = snapshot.deviceInfo.webUiVersion.value != null,
                    valueColor = if (snapshot.deviceInfo.webUiVersion.value != null) TextPrimary else TextSecondary
                )
                KeyValueRow(
                    label = "Шлюз Wi-Fi",
                    value = snapshot.detectedGatewayIp ?: "Не обнаружен",
                    monospaceValue = snapshot.detectedGatewayIp != null,
                    valueColor = if (snapshot.detectedGatewayIp != null) CyanAccent else TextSecondary
                )
                KeyValueRow(
                    label = "Последняя проверка",
                    value = NetworkUtils.formatTimestamp(snapshot.timestampMillis),
                    monospaceValue = snapshot.timestampMillis != null
                )

                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SecondarySurface)
                        .padding(12.dp)
                ) {
                    Text(
                        text = snapshot.deviceInfo.overallDetectionStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onRunDiagnostics,
                    enabled = !isProbing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("run_diagnostics_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanAccent,
                        contentColor = PrimaryBackground,
                        disabledContainerColor = SecondarySurface,
                        disabledContentColor = TextSecondary
                    )
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CyanAccent
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.btn_running_diagnostics),
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_run_diagnostics),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Summary grid
        item {
            SectionHeader(
                title = "Краткая сводка",
                subtitle = snapshot.summaryMessage,
                icon = Icons.Filled.Speed
            )
        }

        item {
            val httpProbe = snapshot.httpProbe
            val httpsProbe = snapshot.httpsProbe
            val primaryProbe = httpProbe?.takeIf { it.reachable } ?: httpsProbe?.takeIf { it.reachable }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryMetricTile(
                        title = "HTTP (порт 80)",
                        value = when {
                            httpProbe == null -> "Не проверялся"
                            httpProbe.reachable -> "Код ${httpProbe.statusCode ?: "—"} • ${httpProbe.latencyMs ?: 0} мс"
                            else -> "Недоступен"
                        },
                        statusColor = when {
                            httpProbe == null -> TextSecondary
                            httpProbe.reachable -> StatusSuccess
                            else -> StatusError
                        },
                        icon = Icons.Filled.Http,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricTile(
                        title = "HTTPS (порт 443)",
                        value = when {
                            httpsProbe == null -> "Не проверялся"
                            httpsProbe.reachable -> "Код ${httpsProbe.statusCode ?: "—"} • ${httpsProbe.latencyMs ?: 0} мс"
                            else -> httpsProbe.errorType ?: "Недоступен"
                        },
                        statusColor = when {
                            httpsProbe == null -> TextSecondary
                            httpsProbe.reachable -> StatusSuccess
                            else -> StatusError
                        },
                        icon = Icons.Filled.Lock,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val webUiOk = primaryProbe?.webUiAccessible == true ||
                        snapshot.webUiEndpoints.any { it.accessible && it.path.contains("home") }
                    SummaryMetricTile(
                        title = "WebUI страница",
                        value = when {
                            snapshot.timestampMillis == null -> "Нет данных"
                            webUiOk -> "Доступна"
                            primaryProbe?.reachable == true -> "Ограниченный ответ"
                            else -> "Недоступна"
                        },
                        statusColor = when {
                            snapshot.timestampMillis == null -> TextSecondary
                            webUiOk -> StatusSuccess
                            primaryProbe?.reachable == true -> BlueAccent
                            else -> StatusError
                        },
                        icon = Icons.Filled.Web,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricTile(
                        title = "Финальный URL",
                        value = primaryProbe?.finalUrl ?: "—",
                        statusColor = if (primaryProbe?.finalUrl != null) CyanAccent else TextSecondary,
                        icon = Icons.Filled.Lan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick actions & Read-only notice
        item {
            AnimatedVisibility(visible = snapshot.timestampMillis != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenConnection,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("open_connection_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Заголовки HTTP")
                    }
                    OutlinedButton(
                        onClick = onOpenDevice,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("open_device_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Анализ WebUI")
                    }
                }
            }
        }

        if (snapshot.timestampMillis != null) {
            item {
                OutlinedButton(
                    onClick = onCopySummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("copy_summary_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_copy_report))
                }
            }
        }

        item {
            InspectorCard(containerColor = SecondarySurface) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = BlueAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Режим безопасности: READ-ONLY (Этап 0.1.0)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Выполняются только безопасные HTTP/HTTPS GET-запросы к WebUI роутера без записи в память, изменения настроек или обхода авторизации.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricTile(
    title: String,
    value: String,
    statusColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    InspectorCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
            color = statusColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
