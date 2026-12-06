package com.huawei.routerinspector.ui.traffic

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.ui.components.CompactMetricPairRow
import com.huawei.routerinspector.ui.components.DailyTrafficBarChart
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.ProvenanceBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun TrafficScreen(
    snapshot: DiagnosticSnapshot,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val traffic = snapshot.trafficStats
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val missingLabel = if (isAuthenticated) "Не поддерживается" else "Требуется вход"

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("traffic_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Трафик и счётчики",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BlueMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.BarChart,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // 1. Live throughput speeds
        item {
            InspectorCard {
                SectionHeader(
                    title = "Текущая скорость",
                    subtitle = "Мгновенный обмен по данным /api/monitoring/traffic-statistics",
                    icon = Icons.Filled.Speed
                )
                Spacer(modifier = Modifier.height(12.dp))
                CompactMetricPairRow(
                    leftLabel = "Загрузка (DL)",
                    leftValue = if (traffic.available) {
                        NetworkUtils.formatSpeedBytesPerSec(traffic.currentDownloadRateBytesPerSec)
                    } else missingLabel,
                    rightLabel = "Отдача (UL)",
                    rightValue = if (traffic.available) {
                        NetworkUtils.formatSpeedBytesPerSec(traffic.currentUploadRateBytesPerSec)
                    } else missingLabel,
                    leftColor = if (traffic.available) CyanAccent else TextSecondary,
                    rightColor = if (traffic.available) BlueAccent else TextSecondary
                )
            }
        }

        // 2. Session & Total Traffic
        item {
            InspectorCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(
                        title = "Объём за сессию и всего",
                        subtitle = "Получено / отправлено / общее время",
                        icon = Icons.Filled.DataUsage,
                        modifier = Modifier.weight(1f)
                    )
                    ProvenanceBadge(provenance = ProvenanceTag.CONFIRMED_IN_DEX)
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(6.dp))

                KeyValueRow(
                    label = "Сессия — получено",
                    value = traffic.currentDownloadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                    monospaceValue = traffic.currentDownloadBytes != null
                )
                KeyValueRow(
                    label = "Сессия — отправлено",
                    value = traffic.currentUploadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                    monospaceValue = traffic.currentUploadBytes != null
                )
                val sessionTotal = if (traffic.currentDownloadBytes != null || traffic.currentUploadBytes != null) {
                    (traffic.currentDownloadBytes ?: 0L) + (traffic.currentUploadBytes ?: 0L)
                } else null
                KeyValueRow(
                    label = "Сессия — суммарно",
                    value = sessionTotal?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                    monospaceValue = sessionTotal != null,
                    valueColor = if (sessionTotal != null) CyanAccent else TextSecondary
                )
                KeyValueRow(
                    label = "Время текущей сессии",
                    value = traffic.currentConnectSeconds?.let { NetworkUtils.formatDurationSeconds(it) } ?: missingLabel,
                    monospaceValue = traffic.currentConnectSeconds != null
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = palette.borderSubtle
                )

                KeyValueRow(
                    label = "Всего получено",
                    value = traffic.totalDownloadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                    monospaceValue = traffic.totalDownloadBytes != null
                )
                KeyValueRow(
                    label = "Всего отправлено",
                    value = traffic.totalUploadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                    monospaceValue = traffic.totalUploadBytes != null
                )
                val grandTotal = if (traffic.totalDownloadBytes != null || traffic.totalUploadBytes != null) {
                    (traffic.totalDownloadBytes ?: 0L) + (traffic.totalUploadBytes ?: 0L)
                } else null
                KeyValueRow(
                    label = "Всего суммарно",
                    value = grandTotal?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                    monospaceValue = grandTotal != null,
                    valueColor = if (grandTotal != null) StatusSuccess else TextSecondary
                )
                KeyValueRow(
                    label = "Общее время соединения",
                    value = traffic.totalConnectSeconds?.let { NetworkUtils.formatDurationSeconds(it) } ?: missingLabel,
                    monospaceValue = traffic.totalConnectSeconds != null
                )
            }
        }

        // 3. Monthly Statistics, Day Used, Start Date, Quota
        item {
            InspectorCard {
                SectionHeader(
                    title = "Месячная и суточная статистика",
                    subtitle = "Данные month_statistics, start_date и dayUsed",
                    icon = Icons.Filled.CalendarMonth
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(6.dp))

                KeyValueRow(
                    label = "За месяц — получено",
                    value = traffic.monthDownloadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                    monospaceValue = traffic.monthDownloadBytes != null
                )
                KeyValueRow(
                    label = "За месяц — отправлено",
                    value = traffic.monthUploadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                    monospaceValue = traffic.monthUploadBytes != null
                )
                KeyValueRow(
                    label = "Использовано за день",
                    value = traffic.dayUsedBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                    monospaceValue = traffic.dayUsedBytes != null
                )
                KeyValueRow(
                    label = "Дата начала периода",
                    value = traffic.monthStartDate ?: missingLabel,
                    monospaceValue = traffic.monthStartDate != null
                )

                val monthSum = (traffic.monthDownloadBytes ?: 0L) + (traffic.monthUploadBytes ?: 0L)
                val limit = traffic.dataLimitBytes
                if (limit != null && limit > 0L) {
                    val ratio = (monthSum.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow(
                        label = "Лимит тарифа",
                        value = "${NetworkUtils.formatBytes(monthSum)} / ${NetworkUtils.formatBytes(limit)}",
                        monospaceValue = true
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (ratio > 0.85f) StatusWarning else CyanAccent,
                        trackColor = palette.secondarySurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // 4. 3-day / Daily Breakdown
        item {
            InspectorCard {
                SectionHeader(
                    title = "По дням и за 3 дня",
                    subtitle = "statistics_3days и get-statistic-by-day",
                    icon = Icons.Filled.BarChart
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(10.dp))

                if (traffic.dailyHistory.isNotEmpty()) {
                    DailyTrafficBarChart(entries = traffic.dailyHistory)
                    Spacer(modifier = Modifier.height(12.dp))
                    traffic.dailyHistory.forEach { entry ->
                        KeyValueRow(
                            label = entry.dateLabel,
                            value = "↓ ${NetworkUtils.formatBytes(entry.downloadBytes)}  ↑ ${NetworkUtils.formatBytes(entry.uploadBytes)}",
                            monospaceValue = true
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isAuthenticated) {
                                "Посуточная статистика не поддерживается этой прошивкой или роутер не вернул данных."
                            } else {
                                "Выполните вход администратора для загрузки статистики по дням."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
