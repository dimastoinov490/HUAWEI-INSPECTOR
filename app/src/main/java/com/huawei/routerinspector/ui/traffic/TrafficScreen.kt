package com.huawei.routerinspector.ui.traffic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.data.repository.TrafficLimitSettings
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.TrafficStatsInfo
import com.huawei.routerinspector.monitor.MonitorPeriod
import com.huawei.routerinspector.monitor.TrafficHistoryTools
import com.huawei.routerinspector.monitor.TrafficSample
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.CompactMetricPairRow
import com.huawei.routerinspector.ui.components.DailyTrafficBarChart
import com.huawei.routerinspector.ui.components.DualTrafficWaveChart
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.MetricTile
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.components.ProvenanceBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.TrafficDonutChart
import com.huawei.routerinspector.ui.components.TrafficHistoryChart
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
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
    isControlBusy: Boolean = false,
    trafficSettings: TrafficLimitSettings? = null,
    onUpdateTrafficSettings: (startDay: Int, dataLimit: String, monthThreshold: Int, turnOffData: Boolean) -> Unit = { _, _, _, _ -> },
    onClearTrafficStats: () -> Unit = {},
    localHistory: List<TrafficSample> = emptyList(),
    onResetLocalHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val traffic = snapshot.trafficStats
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    val missingLabel = if (isAuthenticated) "Не поддерживается" else "Требуется вход"
    var selectedPeriod by rememberSaveable { mutableStateOf(TrafficPeriodFilter.SESSION) }
    var localPeriod by rememberSaveable { mutableStateOf(MonitorPeriod.HOUR_1) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showLimitDialog by remember { mutableStateOf(false) }

    if (showLimitDialog) {
        val current = trafficSettings ?: TrafficLimitSettings()
        var startDayText by remember(current.startDay) { mutableStateOf(current.startDay.toString()) }
        var dataLimitText by remember(current.dataLimit) { mutableStateOf(current.dataLimit) }
        var thresholdText by remember(current.monthThresholdPercent) { mutableStateOf(current.monthThresholdPercent.toString()) }
        var turnOff by remember(current.turnOffDataOnLimit) { mutableStateOf(current.turnOffDataOnLimit) }

        AlertDialog(
            onDismissRequest = { showLimitDialog = false },
            containerColor = palette.cardSurface,
            title = {
                Text(
                    text = "Лимит трафика и день расчёта",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startDayText,
                        onValueChange = { startDayText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("День расчётного периода (1–31)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("traffic_start_day_input")
                    )
                    OutlinedTextField(
                        value = dataLimitText,
                        onValueChange = { dataLimitText = it },
                        label = { Text("Месячный лимит (напр. 50GB или 1024MB)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("traffic_limit_input")
                    )
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { thresholdText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Порог предупреждения (%)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("traffic_threshold_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Отключать интернет при лимите",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = turnOff,
                            onCheckedChange = { turnOff = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = TextPrimary, checkedTrackColor = CyanAccent),
                            modifier = Modifier.testTag("traffic_turnoff_switch")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val day = (startDayText.toIntOrNull() ?: 1).coerceIn(1, 31)
                        val thr = (thresholdText.toIntOrNull() ?: 90).coerceIn(1, 100)
                        onUpdateTrafficSettings(day, dataLimitText.trim().ifEmpty { "0" }, thr, turnOff)
                        showLimitDialog = false
                    },
                    enabled = !isControlBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                    modifier = Modifier.testTag("traffic_limit_save_button")
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLimitDialog = false }) {
                    Text("Отмена", color = CyanAccent)
                }
            },
            modifier = Modifier.testTag("traffic_limit_settings_dialog")
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = palette.cardSurface,
            title = {
                Text(
                    text = "Сбросить статистику трафика?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Счётчики сессионного и суммарного трафика на роутере будут обнулены. Это действие нельзя отменить.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onClearTrafficStats()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusError,
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier.testTag("traffic_reset_confirm_button")
                ) {
                    Text("Сбросить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Отмена", color = CyanAccent)
                }
            },
            modifier = Modifier.testTag("traffic_reset_confirm_dialog")
        )
    }

    val dlVolume = when (selectedPeriod) {
        TrafficPeriodFilter.DAILY -> traffic.dailyHistory.lastOrNull()?.downloadBytes ?: traffic.dayUsedBytes
        TrafficPeriodFilter.MONTHLY -> traffic.monthDownloadBytes
        TrafficPeriodFilter.THREE_DAYS -> traffic.dailyHistory.sumOf { it.downloadBytes }.takeIf { traffic.dailyHistory.isNotEmpty() }
        TrafficPeriodFilter.SESSION -> traffic.currentDownloadBytes ?: traffic.totalDownloadBytes
    }
    val ulVolume = when (selectedPeriod) {
        TrafficPeriodFilter.DAILY -> traffic.dailyHistory.lastOrNull()?.uploadBytes
        TrafficPeriodFilter.MONTHLY -> traffic.monthUploadBytes
        TrafficPeriodFilter.THREE_DAYS -> traffic.dailyHistory.sumOf { it.uploadBytes }.takeIf { traffic.dailyHistory.isNotEmpty() }
        TrafficPeriodFilter.SESSION -> traffic.currentUploadBytes ?: traffic.totalUploadBytes
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("traffic_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        // 1. Header + Period Selector Chips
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

        // 2. Two Equal MetricTiles: Download & Upload
        item {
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
                    } else missingLabel,
                    subtitle = dlVolume?.let { NetworkUtils.formatBytes(it) },
                    icon = Icons.Filled.ArrowDownward,
                    accentColor = CyanAccent,
                    valueColor = if (traffic.available) CyanAccent else TextSecondary,
                    monospaceValue = traffic.available,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Отдача",
                    value = if (traffic.available) {
                        NetworkUtils.formatSpeedBytesPerSec(traffic.currentUploadRateBytesPerSec)
                    } else missingLabel,
                    subtitle = ulVolume?.let { NetworkUtils.formatBytes(it) },
                    icon = Icons.Filled.ArrowUpward,
                    accentColor = PurpleAccent,
                    valueColor = if (traffic.available) PurpleAccent else TextSecondary,
                    monospaceValue = traffic.available,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Real-time Speed Wave Chart
        item {
            InspectorCard(highlighted = traffic.available) {
                SectionHeader(
                    title = "Скорость в реальном времени",
                    subtitle = "Данные /api/monitoring/traffic-statistics (${snapshot.speedHistory.size} точ.)",
                    icon = Icons.Filled.Speed,
                    accentColor = CyanAccent
                )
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

        // 3b. Local history: speed from counter deltas, stored on the phone.
        item {
            val now = System.currentTimeMillis()
            val periodSamples = TrafficHistoryTools.within(localHistory, localPeriod, now)
            val totals = TrafficHistoryTools.totals(periodSamples)
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "Локальная история скорости",
                        subtitle = "Расчёт по разнице счётчиков, ${localHistory.size} точ. в памяти",
                        icon = Icons.Filled.Speed,
                        accentColor = PurpleAccent
                    )
                    Text(
                        text = "Это не официальная статистика роутера. Скорость считается локально " +
                            "по двум замерам счётчиков. При перезагрузке роутера и на разрыве связи " +
                            "пик не создаётся.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonitorPeriod.entries.forEach { option ->
                            FilterChip(
                                selected = localPeriod == option,
                                onClick = { localPeriod = option },
                                label = { Text(option.labelRu) },
                                modifier = Modifier.testTag("traffic_period_${option.name}")
                            )
                        }
                    }
                    TrafficHistoryChart(samples = periodSamples)
                    KeyValueRow(
                        "Принято за период",
                        if (totals.sampleCount == 0) "Нет данных" else NetworkUtils.formatBytes(totals.downloadBytes),
                        monospaceValue = totals.sampleCount > 0
                    )
                    KeyValueRow(
                        "Отправлено за период",
                        if (totals.sampleCount == 0) "Нет данных" else NetworkUtils.formatBytes(totals.uploadBytes)
                    )
                    KeyValueRow("Измерений", totals.sampleCount.toString())
                    if (localHistory.isNotEmpty()) {
                        TextButton(
                            onClick = onResetLocalHistory,
                            modifier = Modifier.testTag("traffic_reset_local_button")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Сбросить локальную историю", color = TextSecondary)
                        }
                    }
                }
            }
        }

        // 4. Total Traffic Donut Chart (Download vs Upload)
        item {
            InspectorCard {
                SectionHeader(
                    title = "Общий трафик",
                    subtitle = "Соотношение загрузки и отдачи",
                    icon = Icons.Filled.DataUsage,
                    accentColor = BlueAccent
                )
                Spacer(modifier = Modifier.height(12.dp))
                TrafficDonutChart(
                    downloadBytes = traffic.totalDownloadBytes ?: traffic.currentDownloadBytes,
                    uploadBytes = traffic.totalUploadBytes ?: traffic.currentUploadBytes,
                    hasData = traffic.available,
                    missingLabel = missingLabel
                )
            }
        }

        // 5. Period-focused Interactive Summary Card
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

        // 6. Limit & Billing Period Card (when not in Monthly tab)
        if (selectedPeriod != TrafficPeriodFilter.MONTHLY) {
            item {
                val monthSum = (traffic.monthDownloadBytes ?: 0L) + (traffic.monthUploadBytes ?: 0L)
                InspectorCard {
                    SectionHeader(
                        title = "Лимит и расчётный период",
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

        if (isAuthenticated) {
            item {
                OutlinedButton(
                    onClick = { showLimitDialog = true },
                    enabled = !isControlBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("traffic_limit_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Настроить лимит и день расчёта", color = CyanAccent)
                }
            }
            item {
                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    enabled = !isControlBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("traffic_reset_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.65f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        tint = StatusError,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Сбросить статистику", color = StatusError)
                }
            }
        }
    }
}

@Composable
private fun DailyHistoryCard(
    traffic: TrafficStatsInfo,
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
