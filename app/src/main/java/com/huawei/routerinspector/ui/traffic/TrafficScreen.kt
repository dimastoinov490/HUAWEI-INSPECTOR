package com.huawei.routerinspector.ui.traffic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.TrafficStatsInfo
import com.huawei.routerinspector.ui.components.DailyTrafficBarChart
import com.huawei.routerinspector.ui.components.DonutTrafficChart
import com.huawei.routerinspector.ui.components.NeonSpeedChart
import com.huawei.routerinspector.ui.design.DataRow
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.MetricTile
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.PrimaryCta
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.SegmentedTabs
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

enum class TrafficPeriodFilter(val labelRu: String) {
    SESSION("Сессия"),
    DAILY("Сутки"),
    MONTHLY("Месяц"),
    THREE_DAYS("3 дня")
}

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

    val totalDownload = (traffic.currentDownloadBytes ?: 0L) + (traffic.monthDownloadBytes ?: 0L)
    val totalUpload = (traffic.currentUploadBytes ?: 0L) + (traffic.monthUploadBytes ?: 0L)
    val grandTotal = (traffic.totalDownloadBytes ?: 0L) + (traffic.totalUploadBytes ?: 0L)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("traffic_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(
                eyebrow = "Статистика",
                title = "Трафик и счётчики",
                subtitle = "Динамика скорости и учёт объёмов данных"
            )
        }

        item {
            SegmentedTabs(
                items = TrafficPeriodFilter.entries.map { it.labelRu },
                selectedIndex = selectedPeriod.ordinal,
                onSelect = { index -> selectedPeriod = TrafficPeriodFilter.entries[index] },
                tags = TrafficPeriodFilter.entries.map { "traffic_period_${it.name.lowercase()}" }
            )
        }

        // Period summary directly under the pills.
        item {
            AnimatedContent(
                targetState = selectedPeriod,
                label = "trafficPeriodSwitch"
            ) { period ->
                when (period) {
                    TrafficPeriodFilter.SESSION -> {
                        Panel(tone = Tone.INFO) {
                            SectionTitle(text = "Объём за сессию и всего")
                            Text(
                                text = "Получено / отправлено / общее время",
                                color = TextTertiary,
                                fontSize = 11.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            DataRow(
                                "Сессия — получено",
                                traffic.currentDownloadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                            )
                            DottedDivider()
                            DataRow(
                                "Сессия — отправлено",
                                traffic.currentUploadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                            )
                            DottedDivider()
                            val sessionTotal = if (traffic.currentDownloadBytes != null || traffic.currentUploadBytes != null) {
                                (traffic.currentDownloadBytes ?: 0L) + (traffic.currentUploadBytes ?: 0L)
                            } else null
                            DataRow(
                                "Сессия — суммарно",
                                sessionTotal?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                            )
                            DottedDivider()
                            DataRow(
                                "Время текущей сессии",
                                traffic.currentConnectSeconds?.let { NetworkUtils.formatDurationSeconds(it) } ?: missingLabel,
                                mono = traffic.currentConnectSeconds != null
                            )
                            DottedDivider()
                            DataRow(
                                "Всего получено",
                                traffic.totalDownloadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                            )
                            DottedDivider()
                            DataRow(
                                "Всего отправлено",
                                traffic.totalUploadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                            )
                            DottedDivider()
                            DataRow(
                                "Всего суммарно",
                                if (grandTotal > 0L) NetworkUtils.formatBytes(grandTotal) else missingLabel
                            )
                            DottedDivider()
                            DataRow(
                                "Общее время соединения",
                                traffic.totalConnectSeconds?.let { NetworkUtils.formatDurationSeconds(it) } ?: missingLabel,
                                mono = traffic.totalConnectSeconds != null
                            )
                        }
                    }

                    TrafficPeriodFilter.DAILY -> {
                        Panel(tone = Tone.INFO) {
                            SectionTitle(text = "Суточная статистика")
                            Text(
                                text = "Счётчик dayUsed и последние доступные сутки",
                                color = TextTertiary,
                                fontSize = 11.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            val latestDay = traffic.dailyHistory.lastOrNull()
                            DataRow(
                                "Загружено сегодня",
                                latestDay?.downloadBytes?.let { NetworkUtils.formatBytes(it) }
                                    ?: traffic.dayUsedBytes?.let { NetworkUtils.formatBytes(it) }
                                    ?: missingLabel
                            )
                            DottedDivider()
                            DataRow(
                                "Отдано сегодня",
                                latestDay?.uploadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                            )
                            DottedDivider()
                            DataRow(
                                "Использовано за день (dayUsed)",
                                traffic.dayUsedBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                            )
                            latestDay?.let { day ->
                                DottedDivider()
                                DataRow("Последняя дата в отчёте", day.dateLabel, mono = true)
                                DottedDivider()
                                DataRow("Суммарно за сутки", NetworkUtils.formatBytes(day.totalBytes), mono = true)
                            }
                        }
                    }

                    TrafficPeriodFilter.MONTHLY -> {
                        Panel(tone = Tone.INFO) {
                            SectionTitle(text = "Месячная статистика")
                            Text(
                                text = "Данные month_statistics, start_date и квота тарифа",
                                color = TextTertiary,
                                fontSize = 11.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            DataRow(
                                "За месяц — получено",
                                traffic.monthDownloadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                            )
                            DottedDivider()
                            DataRow(
                                "За месяц — отправлено",
                                traffic.monthUploadBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                            )
                            DottedDivider()
                            DataRow("Дата начала периода", traffic.monthStartDate ?: missingLabel, mono = true)
                            MonthlyQuota(traffic = traffic, missingLabel = missingLabel)
                        }
                    }

                    TrafficPeriodFilter.THREE_DAYS -> {
                        DailyHistoryCard(traffic = traffic, isAuthenticated = isAuthenticated)
                    }
                }
            }
        }

        // Download / upload tiles for the current rates.
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Загрузка",
                    value = if (traffic.available) {
                        NetworkUtils.formatSpeedBytesPerSec(traffic.currentDownloadRateBytesPerSec)
                    } else missingLabel,
                    hint = "Входящая скорость",
                    available = traffic.available,
                    accent = BlueAccent,
                    icon = Icons.Filled.ArrowDownward,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Отдача",
                    value = if (traffic.available) {
                        NetworkUtils.formatSpeedBytesPerSec(traffic.currentUploadRateBytesPerSec)
                    } else missingLabel,
                    hint = "Исходящая скорость",
                    available = traffic.available,
                    accent = PurpleAccent,
                    icon = Icons.Filled.ArrowUpward,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Glowing speed chart.
        item {
            Panel(tone = Tone.INFO) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Скорость в реальном времени",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${snapshot.speedHistory.size} точ. · /api/monitoring/traffic-statistics",
                            color = TextTertiary,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                NeonSpeedChart(
                    samples = snapshot.speedHistory,
                    hasData = traffic.available,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LegendDot(color = CyanAccent, label = "Загрузка")
                    LegendDot(color = PurpleAccent, label = "Отдача")
                }
            }
        }

        // Total traffic with a donut chart.
        item {
            Panel(tone = Tone.NEUTRAL) {
                SectionTitle(text = "Общий трафик")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DonutTrafficChart(
                        downloadBytes = traffic.totalDownloadBytes ?: 0L,
                        uploadBytes = traffic.totalUploadBytes ?: 0L,
                        centerValue = NetworkUtils.formatBytes(
                            if (traffic.totalDownloadBytes != null || traffic.totalUploadBytes != null) grandTotal else null
                        ),
                        centerLabel = "Всего"
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LegendDot(color = CyanAccent, label = "Загрузка")
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = NetworkUtils.formatBytes(traffic.totalDownloadBytes),
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LegendDot(color = PurpleAccent, label = "Отдача")
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = NetworkUtils.formatBytes(traffic.totalUploadBytes),
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                DottedDivider()
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Лимит и сброс",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = traffic.dataLimitBytes?.let { NetworkUtils.formatBytes(it) } ?: "Не задан",
                        color = TextTertiary,
                        fontSize = 11.5.sp
                    )
                }
                MonthlyQuota(traffic = traffic, missingLabel = missingLabel)
                Spacer(Modifier.height(10.dp))
                ResetTrafficButton(
                    enabled = !actionInProgress && isAuthenticated,
                    actionInProgress = actionInProgress,
                    onClearTrafficStats = onClearTrafficStats
                )
            }
        }

        // Daily history chart and counters.
        if (selectedPeriod != TrafficPeriodFilter.THREE_DAYS) {
            item {
                DailyHistoryCard(traffic = traffic, isAuthenticated = isAuthenticated)
            }
        }

        item {
            Panel(tone = Tone.MUTED) {
                SectionTitle(text = "Параметры тарифа")
                DataRow("StartDay", traffic.monthStartDate ?: missingLabel, mono = traffic.monthStartDate != null)
                DottedDivider()
                DataRow(
                    "DataLimit",
                    traffic.dataLimitBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                )
                DottedDivider()
                DataRow(
                    "MonthThreshold",
                    traffic.monthThresholdBytes?.let { NetworkUtils.formatBytes(it) } ?: missingLabel
                )
                DottedDivider()
                DataRow(
                    "turnoffdataswitch",
                    when (traffic.turnOffDataSwitch) {
                        true -> "Вкл"
                        false -> "Выкл"
                        null -> missingLabel
                    }
                )
            }
        }

        item {
            Panel(tone = Tone.MUTED, contentPadding = 14) {
                Text(
                    text = "Счётчики получены из /api/monitoring/traffic-statistics и month_statistics. " +
                        "Пустой ответ показывается как «$missingLabel», без расчётных значений.",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(6.dp))
        Text(text = label, color = TextSecondary, fontSize = 11.5.sp)
    }
}

@Composable
private fun MonthlyQuota(traffic: TrafficStatsInfo, missingLabel: String) {
    val palette = LocalInspectorPalette.current
    val limit = traffic.dataLimitBytes
    if (limit == null || limit <= 0L) return
    val monthSum = (traffic.monthDownloadBytes ?: 0L) + (traffic.monthUploadBytes ?: 0L)
    val targetRatio = (monthSum.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
    val animatedRatio by animateFloatAsState(
        targetValue = targetRatio,
        animationSpec = tween(durationMillis = 500),
        label = "quotaProgress"
    )
    Spacer(Modifier.height(8.dp))
    DataRow(
        "Использовано из лимита",
        "${NetworkUtils.formatBytes(monthSum)} / ${NetworkUtils.formatBytes(limit)}",
        mono = true
    )
    LinearProgressIndicator(
        progress = { animatedRatio },
        color = if (targetRatio > 0.85f) StatusWarning else CyanAccent,
        trackColor = palette.secondarySurface,
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
    )
    if (monthSum == 0L && traffic.monthDownloadBytes == null) {
        Spacer(Modifier.height(4.dp))
        Text(text = missingLabel, color = TextTertiary, fontSize = 10.5.sp)
    }
}

@Composable
private fun ResetTrafficButton(
    enabled: Boolean,
    actionInProgress: Boolean,
    onClearTrafficStats: () -> Unit
) {
    var showResetDialog by remember { mutableStateOf(false) }
    PrimaryCta(
        label = if (actionInProgress) "Выполняется…" else "Сбросить статистику",
        onClick = { showResetDialog = true },
        enabled = enabled
    )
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

@Composable
private fun DailyHistoryCard(
    traffic: TrafficStatsInfo,
    isAuthenticated: Boolean
) {
    Panel(tone = Tone.NEUTRAL) {
        SectionTitle(text = "По дням и за 3 дня")
        Text(
            text = "statistics_3days и get-statistic-by-day",
            color = TextTertiary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace
        )
        Spacer(Modifier.height(10.dp))
        if (traffic.dailyHistory.isNotEmpty()) {
            DailyTrafficBarChart(entries = traffic.dailyHistory)
            Spacer(Modifier.height(12.dp))
            traffic.dailyHistory.forEach { entry ->
                DataRow(
                    entry.dateLabel,
                    "↓ ${NetworkUtils.formatBytes(entry.downloadBytes)}  ↑ ${NetworkUtils.formatBytes(entry.uploadBytes)}",
                    mono = true
                )
            }
        } else {
            Text(
                text = if (isAuthenticated) {
                    "Посуточная статистика не поддерживается этой прошивкой или роутер не вернул данных."
                } else {
                    "Выполните вход администратора для загрузки статистики по дням."
                },
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}
