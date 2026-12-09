package com.huawei.routerinspector.ui.monitor

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.monitor.MonitorInterval
import com.huawei.routerinspector.monitor.MonitorPeriod
import com.huawei.routerinspector.monitor.SignalEvent
import com.huawei.routerinspector.monitor.SignalHistoryTools
import com.huawei.routerinspector.monitor.SignalMetric
import com.huawei.routerinspector.monitor.SignalSample
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.ProvenanceBadge
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.components.SignalHistoryChart
import com.huawei.routerinspector.ui.components.chartRangeLabel
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * LTE monitor with local signal history.
 *
 * Every value comes from the snapshot that the app already read. A value the router does not give
 * is shown as "Не подтверждено", not as zero and not as an estimate.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LteMonitorScreen(
    snapshot: DiagnosticSnapshot,
    samples: List<SignalSample>,
    events: List<SignalEvent>,
    interval: MonitorInterval,
    refreshIntervalLabel: String,
    lastSampleAtMillis: Long?,
    onIntervalSelected: (MonitorInterval) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val radio = snapshot.radioSignal
    val mobile = snapshot.mobileNetwork
    val maxBars = radio.available.takeIf { it }?.let { mobile.maxSignalBars }

    var period by rememberSaveable { mutableStateOf(MonitorPeriod.HOUR_1) }
    var metric by rememberSaveable { mutableStateOf(SignalMetric.RSRP) }

    BackHandler { onBack() }

    val now = System.currentTimeMillis()
    val periodSamples = SignalHistoryTools.within(samples, period, now)
    val statistics = SignalHistoryTools.statistics(periodSamples, metric)
    val periodEvents = events.filter { it.timestampMillis >= now - period.millis }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("lte_monitor_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("lte_monitor_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = CyanAccent)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LTE-монитор",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Текущие параметры, история сигнала и события",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionHeader(
                        title = "Текущий сигнал",
                        icon = Icons.Filled.SignalCellularAlt,
                        subtitle = if (radio.available) {
                            "Источник: /api/device/signal, /api/net/signal-para, /api/monitoring/status"
                        } else {
                            "Радиопараметры не пришли. Показаны только данные /api/monitoring/status"
                        }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SignalRow("RSRP", radio.rsrpDbm?.let { "$it дБм" })
                    SignalRow("RSRQ", radio.rsrqDb?.let { "$it дБ" })
                    SignalRow("SINR", radio.sinrDb?.let { "$it дБ" })
                    SignalRow("SNR", null, note = "Роутер не отдаёт отдельное поле SNR")
                    SignalRow("RSSI", radio.rssiDbm?.let { "$it дБм" })
                    SignalRow(
                        "Уровень",
                        mobile.signalBars?.let { "$it / ${mobile.maxSignalBars ?: maxBars ?: "?"}" }
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                    KeyValueRow("Тип сети", mobile.networkType ?: "Не подтверждено")
                    KeyValueRow("Диапазон (Band)", radio.lteBand ?: "Не подтверждено")
                    KeyValueRow("EARFCN", radio.earfcn ?: "Не подтверждено", monospaceValue = true)
                    KeyValueRow("PCI", radio.pci ?: "Не подтверждено", monospaceValue = true)
                    KeyValueRow("Cell ID", radio.cellId ?: "Не подтверждено", monospaceValue = true)
                    KeyValueRow("TAC", radio.tac ?: "Не подтверждено", monospaceValue = true)
                    KeyValueRow(
                        "PLMN",
                        listOfNotNull(mobile.mcc, mobile.mnc).joinToString(" ").ifBlank { "Не подтверждено" },
                        monospaceValue = true
                    )
                    KeyValueRow("Оператор", mobile.operatorName ?: "Не подтверждено")
                    KeyValueRow("Состояние", mobile.connectionStatus ?: "Не подтверждено")
                    KeyValueRow("Частота", radio.frequencyInfo ?: "Не подтверждено")
                    KeyValueRow("Полоса", radio.bandwidth ?: "Не подтверждено")
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProvenanceBadge(ProvenanceTag.HYPOTHESIS)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "RSRP/RSRQ/SINR показываются только если прошивка отвечает на " +
                                "/api/device/signal. Нулевые значения не подставляются.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "История сигнала",
                        icon = Icons.Filled.Timeline,
                        subtitle = "Локальные измерения, ${samples.size} в памяти",
                        accentColor = PurpleAccent
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Последнее измерение: " +
                                (lastSampleAtMillis?.let { formatTime(it) } ?: "нет"),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        if (samples.isNotEmpty()) {
                            TextButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("lte_clear_history_button")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Очистить", color = TextSecondary)
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonitorPeriod.entries.forEach { option ->
                            FilterChip(
                                selected = period == option,
                                onClick = { period = option },
                                label = { Text(option.labelRu) },
                                modifier = Modifier.testTag("lte_period_${option.name}")
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SignalMetric.entries.forEach { option ->
                            FilterChip(
                                selected = metric == option,
                                onClick = { metric = option },
                                label = { Text(option.labelRu) },
                                modifier = Modifier.testTag("lte_metric_${option.name}")
                            )
                        }
                    }
                    SignalHistoryChart(samples = periodSamples, metric = metric)
                    if (periodSamples.isNotEmpty()) {
                        Text(
                            text = chartRangeLabel(
                                periodSamples.first().timestampMillis,
                                periodSamples.last().timestampMillis
                            ) + " • точек: ${periodSamples.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                    KeyValueRow("Минимум", statistics.formatMin())
                    KeyValueRow("Среднее", statistics.formatAverage())
                    KeyValueRow("Максимум", statistics.formatMax())
                    Text(
                        text = "Среднее считается только по измерениям с этим параметром.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                    Text(
                        text = "Интервал опроса",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonitorInterval.entries.forEach { option ->
                            FilterChip(
                                selected = interval == option,
                                onClick = { onIntervalSelected(option) },
                                label = { Text(option.labelRu) },
                                modifier = Modifier.testTag("lte_interval_${option.name}")
                            )
                        }
                    }
                    Text(
                        text = "По умолчанию 1 минута. Запись идёт из обычного опроса, без " +
                            "дополнительных запросов к роутеру.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "Фактическая частота зависит от интервала обновления диагностики: " +
                            "сейчас $refreshIntervalLabel. Выбранный интервал записи только ограничивает её " +
                            "сверху: запись не идёт чаще опроса, поэтому непрерывной телеметрии нет.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusWarning
                    )
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "История подключения",
                        icon = Icons.Filled.SignalCellularAlt,
                        subtitle = "Смена сети, соты, диапазона и потеря связи",
                        accentColor = StatusWarning
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (periodEvents.isEmpty()) {
                        Text(
                            text = "Событий за период ${period.labelRu} нет. " +
                                "Строка не появляется без подтверждённого изменения.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        periodEvents.takeLast(40).reversed().forEachIndexed { index, event ->
                            if (index > 0) {
                                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.5f))
                            }
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    text = "${formatTime(event.timestampMillis)} • ${event.type.labelRu}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                if (event.detail.isNotBlank()) {
                                    Text(
                                        text = event.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            InspectorCard {
                Text(
                    text = "История хранится на телефоне до 7 дней и не отправляется на роутер. " +
                        "Если связи нет, измерения не записываются.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun SignalRow(label: String, value: String?, note: String? = null) {
    KeyValueRow(
        label = label,
        value = value ?: note ?: "Не подтверждено",
        valueColor = if (value != null) TextPrimary else StatusWarning
    )
}

private fun formatTime(millis: Long): String =
    SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault()).format(Date(millis))
