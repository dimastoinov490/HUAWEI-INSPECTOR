package com.huawei.routerinspector.ui.traffic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.ui.components.CompactMetricPairRow
import com.huawei.routerinspector.ui.components.DailyTrafficBarChart
import com.huawei.routerinspector.ui.components.DualTrafficWaveChart
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.ProvenanceBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.PurpleMuted
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

enum class TrafficPeriodFilter(val labelRu: String) {
    SESSION("Сессия"),
    DAILY("Сутки"),
    MONTHLY("Месяц"),
    THREE_DAYS("3 дня")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrafficScreen(
    snapshot: DiagnosticSnapshot,
    actionInProgress: Boolean = false,
    onClearTrafficStats: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val traffic = snapshot.trafficStats
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val missingLabel = if (isAuthenticated) "Не поддерживается" else "Требуется вход"
    var selectedPeriod by rememberSaveable { mutableStateOf(TrafficPeriodFilter.SESSION) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("traffic_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Period Selector Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Трафик и счётчики",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Динамика скорости и учёт объёмов данных",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    NextGenIconBadge(
                        icon = Icons.Filled.BarChart,
                        accentColor = CyanAccent,
                        size = 42.dp,
                        iconSize = 22.dp
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TrafficPeriodFilter.entries.forEach { period ->
                        val isSelected = selectedPeriod == period
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedPeriod = period },
                            label = {
                                Text(
                                    text = period.labelRu,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BlueMuted,
                                selectedLabelColor = CyanAccent,
                                containerColor = palette.secondarySurface.copy(alpha = 0.72f),
                                labelColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("traffic_period_${period.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // 1. Period-focused Interactive Summary Card (directly beneath period filter chips)
        item {
            AnimatedContent(
                targetState = selectedPeriod,
                label = "trafficPeriodSwitch"
            ) { period ->
                when (period) {
                    TrafficPeriodFilter.SESSION -> {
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
                                    accentColor = BlueAccent,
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

                    TrafficPeriodFilter.DAILY -> {
                        InspectorCard {
                            SectionHeader(
                                title = "Суточная статистика",
                                subtitle = "Счётчик dayUsed и последние доступные сутки",
                                icon = Icons.Filled.CalendarMonth,
                                accentColor = CyanAccent
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = palette.borderSubtle)
                            Spacer(modifier = Modifier.height(8.dp))

                            val latestDay = traffic.dailyHistory.lastOrNull()
                            CompactMetricPairRow(
                                leftLabel = "Загружено сегодня",
                                leftValue = latestDay?.downloadBytes?.let { NetworkUtils.formatBytes(it) }
                                    ?: traffic.dayUsedBytes?.let { NetworkUtils.formatBytes(it) }
                                    ?: missingLabel,
                                rightLabel = "Отдано сегодня",
                                rightValue = latestDay?.uploadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                                leftColor = CyanAccent,
                                rightColor = PurpleAccent
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            KeyValueRow(
                                label = "Использовано за день (dayUsed)",
                                value = traffic.dayUsedBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel,
                                monospaceValue = traffic.dayUsedBytes != null
                            )
                            latestDay?.let { day ->
                                KeyValueRow("Последняя дата в отчёте", day.dateLabel, monospaceValue = true)
                                KeyValueRow("Суммарно за сутки", NetworkUtils.formatBytes(day.totalBytes), monospaceValue = true, valueColor = StatusSuccess)
                            }
                        }
                    }

                    TrafficPeriodFilter.MONTHLY -> {
                        InspectorCard {
                            SectionHeader(
                                title = "Месячная статистика",
                                subtitle = "Данные month_statistics, start_date и квота тарифа",
                                icon = Icons.Filled.CalendarMonth,
                                accentColor = PurpleAccent
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = palette.borderSubtle)
                            Spacer(modifier = Modifier.height(8.dp))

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
                                label = "Дата начала периода",
                                value = traffic.monthStartDate ?: missingLabel,
                                monospaceValue = traffic.monthStartDate != null
                            )

                            val monthSum = (traffic.monthDownloadBytes ?: 0L) + (traffic.monthUploadBytes ?: 0L)
                            val limit = traffic.dataLimitBytes
                            if (limit != null && limit > 0L) {
                                val targetRatio = (monthSum.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
                                val animatedRatio by animateFloatAsState(
                                    targetValue = targetRatio,
                                    animationSpec = tween(durationMillis = 500),
                                    label = "quotaProgress"
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                KeyValueRow(
                                    label = "Лимит тарифа",
                                    value = "${NetworkUtils.formatBytes(monthSum)} / ${NetworkUtils.formatBytes(limit)}",
                                    monospaceValue = true
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { animatedRatio },
                                    color = if (targetRatio > 0.85f) StatusWarning else CyanAccent,
                                    trackColor = palette.secondarySurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }

                    TrafficPeriodFilter.THREE_DAYS -> {
                        DailyHistoryCard(
                            traffic = traffic,
                            isAuthenticated = isAuthenticated
                        )
                    }
                }
            }
        }

        // 2. Live Speed + Real Dual-Wave Chart
        item {
            InspectorCard(highlighted = traffic.available) {
                SectionHeader(
                    title = "Скорость в реальном времени",
                    subtitle = "Данные /api/monitoring/traffic-statistics (${snapshot.speedHistory.size} точ.)",
                    icon = Icons.Filled.Speed,
                    accentColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CyanAccent.copy(alpha = 0.08f))
                            .border(1.dp, CyanAccent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.ArrowDownward,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Загрузка (DL)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (traffic.available) {
                                NetworkUtils.formatSpeedBytesPerSec(traffic.currentDownloadRateBytesPerSec)
                            } else missingLabel,
                            style = MonoTextStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = if (traffic.available) CyanAccent else TextSecondary
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PurpleMuted.copy(alpha = 0.45f))
                            .border(1.dp, PurpleAccent.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                tint = PurpleAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Отдача (UL)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (traffic.available) {
                                NetworkUtils.formatSpeedBytesPerSec(traffic.currentUploadRateBytesPerSec)
                            } else missingLabel,
                            style = MonoTextStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = if (traffic.available) PurpleAccent else TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                DualTrafficWaveChart(
                    samples = snapshot.speedHistory,
                    hasData = traffic.available,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                )
            }
        }

        // 3. Always-visible Monthly Overview + Daily Breakdown when not already selected above
        if (selectedPeriod != TrafficPeriodFilter.MONTHLY) {
            item {
                val monthSum = (traffic.monthDownloadBytes ?: 0L) + (traffic.monthUploadBytes ?: 0L)
                InspectorCard {
                    SectionHeader(
                        title = "Месячная и суточная статистика",
                        subtitle = "Данные month_statistics, start_date и dayUsed",
                        icon = Icons.Filled.CalendarMonth,
                        accentColor = PurpleAccent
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
        }

        if (selectedPeriod != TrafficPeriodFilter.THREE_DAYS) {
            item {
                DailyHistoryCard(
                    traffic = traffic,
                    isAuthenticated = isAuthenticated
                )
            }
        }
        item {
            var showResetDialog by remember { mutableStateOf(false) }
            InspectorCard {
                SectionHeader(
                    title = "Лимит и расчётный период",
                    subtitle = "StartDay, DataLimit, MonthThreshold, turnoffdataswitch",
                    icon = Icons.Filled.CalendarMonth,
                    accentColor = BlueAccent,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(6.dp))
                KeyValueRow(label = "StartDay", value = traffic.monthStartDate ?: missingLabel, monospaceValue = traffic.monthStartDate != null)
                KeyValueRow(label = "DataLimit", value = traffic.dataLimitBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel, monospaceValue = traffic.dataLimitBytes != null)
                KeyValueRow(label = "MonthThreshold", value = traffic.monthThresholdBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel, monospaceValue = traffic.monthThresholdBytes != null)
                KeyValueRow(label = "turnoffdataswitch", value = when (traffic.turnOffDataSwitch) {
                    true -> "Вкл"
                    false -> "Выкл"
                    null -> missingLabel
                }, monospaceValue = traffic.turnOffDataSwitch != null)
                Spacer(modifier = Modifier.height(10.dp))
                androidx.compose.material3.Button(
                    onClick = { showResetDialog = true },
                    enabled = !actionInProgress && isAuthenticated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (actionInProgress) "Выполняется…" else "Сбросить статистику трафика")
                }
            }
            if (showResetDialog) {
                AlertDialog(
                    onDismissRequest = { showResetDialog = false },
                    title = { Text("Сбросить статистику трафика?") },
                    text = { Text("Счётчики трафика будут сброшены на роутере.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showResetDialog = false
                            onClearTrafficStats()
                        }) { Text("Сбросить") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showResetDialog = false }) { Text("Отмена") }
                    }
                )
            }
        }

    }
}

@Composable
private fun DailyHistoryCard(
    traffic: com.huawei.routerinspector.models.TrafficStatsInfo,
    isAuthenticated: Boolean
) {
    val palette = LocalInspectorPalette.current
    InspectorCard {
        SectionHeader(
            title = "По дням и за 3 дня",
            subtitle = "statistics_3days и get-statistic-by-day",
            icon = Icons.Filled.BarChart,
            accentColor = CyanAccent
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
