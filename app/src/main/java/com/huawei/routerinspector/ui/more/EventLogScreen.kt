package com.huawei.routerinspector.ui.more

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

enum class EventLogFilter(val labelRu: String) {
    ALL("Все"),
    ERRORS("Ошибки"),
    INFO("Инфо")
}

private data class EventLogEntry(
    val isError: Boolean,
    val title: String,
    val source: String,
    val detail: String,
    val timeLabel: String
)

@Composable
fun EventLogScreen(
    snapshot: DiagnosticSnapshot,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val palette = LocalInspectorPalette.current
    var selectedFilter by rememberSaveable { mutableStateOf(EventLogFilter.ALL) }
    val timeLabel = NetworkUtils.formatTimestamp(snapshot.timestampMillis)

    val allEvents = remember(snapshot) {
        buildList {
            snapshot.diagnosticErrors.forEach { err ->
                add(
                    EventLogEntry(
                        isError = true,
                        title = err.title,
                        source = err.source,
                        detail = listOfNotNull(err.explanation, err.technicalDetail).joinToString(" • "),
                        timeLabel = timeLabel
                    )
                )
            }
            snapshot.discoveredApis.forEach { api ->
                when (api.status) {
                    ApiAvailabilityStatus.ERROR,
                    ApiAvailabilityStatus.REDIRECT_307,
                    ApiAvailabilityStatus.FORBIDDEN -> add(
                        EventLogEntry(
                            isError = true,
                            title = "${api.status.labelRu}${api.httpCode?.let { " ($it)" } ?: ""}",
                            source = api.path,
                            detail = api.note,
                            timeLabel = timeLabel
                        )
                    )
                    ApiAvailabilityStatus.AVAILABLE -> add(
                        EventLogEntry(
                            isError = false,
                            title = "Запрос выполнен успешно",
                            source = api.path,
                            detail = buildString {
                                append(api.format)
                                api.latencyMs?.let { append(" • $it мс") }
                            },
                            timeLabel = timeLabel
                        )
                    )
                    else -> Unit
                }
            }
            snapshot.diagnosticSteps.forEach { step ->
                if (step.status == DiagnosticStepStatus.FAIL) {
                    add(
                        EventLogEntry(
                            isError = true,
                            title = "Шаг ${step.stepNumber}: ${step.title}",
                            source = step.category.labelRu,
                            detail = step.detail,
                            timeLabel = timeLabel
                        )
                    )
                } else if (step.status == DiagnosticStepStatus.PASS) {
                    add(
                        EventLogEntry(
                            isError = false,
                            title = "Шаг ${step.stepNumber}: ${step.title}",
                            source = "HiLink Pipeline",
                            detail = step.detail,
                            timeLabel = timeLabel
                        )
                    )
                }
            }
            snapshot.sessionInfo.authTraceLogs.forEach { line ->
                val isErr = line.contains("ошиб", ignoreCase = true) ||
                    line.contains("fail", ignoreCase = true) ||
                    line.contains("307") ||
                    line.contains("error", ignoreCase = true)
                add(
                    EventLogEntry(
                        isError = isErr,
                        title = if (isErr) "Ошибка сессии" else "Событие авторизации",
                        source = "Auth Trace",
                        detail = line,
                        timeLabel = timeLabel
                    )
                )
            }
        }
    }

    val filteredEvents = when (selectedFilter) {
        EventLogFilter.ALL -> allEvents
        EventLogFilter.ERRORS -> allEvents.filter { it.isError }
        EventLogFilter.INFO -> allEvents.filter { !it.isError }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("event_log_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("event_log_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Журнал событий",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
                NextGenIconBadge(
                    icon = Icons.Filled.History,
                    accentColor = CyanAccent,
                    size = 40.dp,
                    iconSize = 20.dp
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EventLogFilter.entries.forEach { filter ->
                    val selected = selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = filter },
                        label = {
                            Text(
                                text = filter.labelRu,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BlueMuted,
                            selectedLabelColor = CyanAccent,
                            containerColor = palette.secondarySurface.copy(alpha = 0.72f),
                            labelColor = TextSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("event_log_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        item {
            InspectorCard {
                if (filteredEvents.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "События отсутствуют",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Запустите опрос роутера на вкладке «Главная» или в «Диагностике», чтобы увидеть события API.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        filteredEvents.forEachIndexed { idx, entry ->
                            val dotColor = if (entry.isError) StatusError else CyanAccent
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(20.dp)
                                ) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    if (idx < filteredEvents.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 4.dp)
                                                .width(1.5.dp)
                                                .height(40.dp)
                                                .background(PurpleAccent.copy(alpha = 0.35f))
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (entry.isError) StatusError else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.source,
                                        style = MonoTextStyle,
                                        color = CyanAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (entry.detail.isNotBlank()) {
                                        Text(
                                            text = entry.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = entry.timeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextTertiary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
