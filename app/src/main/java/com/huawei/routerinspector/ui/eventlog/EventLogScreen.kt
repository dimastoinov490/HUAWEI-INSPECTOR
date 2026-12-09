package com.huawei.routerinspector.ui.eventlog

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SegmentedTabs
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.design.toneColor
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import com.huawei.routerinspector.utils.NetworkUtils

private const val FILTER_ALL = "Все"
private const val FILTER_ERRORS = "Ошибки"
private const val FILTER_INFO = "Инфо"

private data class EventEntry(
    val title: String,
    val detail: String?,
    val path: String?,
    val tone: Tone
)

private val apiPathRegex = Regex("""/api/[A-Za-z0-9_./?=&-]+""")

@Composable
fun EventLogScreen(
    snapshot: DiagnosticSnapshot,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf(FILTER_ALL) }
    val timestamp = NetworkUtils.formatTimestamp(snapshot.timestampMillis)

    val errorEntries = snapshot.diagnosticErrors.map { error ->
        EventEntry(
            title = error.title,
            detail = error.explanation.takeIf { it.isNotBlank() },
            path = error.source.takeIf { it.isNotBlank() },
            tone = Tone.ERROR
        )
    }
    val stepEntries = snapshot.diagnosticSteps.map { step ->
        val location = step.redirectLocation ?: apiPathRegex.find(step.detail)?.value
        EventEntry(
            title = "${step.stepNumber}. ${step.title}",
            detail = "${step.status.labelRu} · ${step.detail}".takeIf { step.detail.isNotBlank() },
            path = location,
            tone = when (step.status) {
                DiagnosticStepStatus.PASS -> Tone.INFO
                DiagnosticStepStatus.WARN -> Tone.WARNING
                DiagnosticStepStatus.FAIL -> Tone.ERROR
                else -> Tone.MUTED
            }
        )
    }
    val entries = when (filter) {
        FILTER_ERRORS -> errorEntries
        FILTER_INFO -> stepEntries
        else -> errorEntries + stepEntries
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("event_log_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ScreenHeader(eyebrow = "Журнал", title = "События", subtitle = "Ошибки и шаги диагностики")
        }
        item {
            SegmentedTabs(
                items = listOf(FILTER_ALL, FILTER_ERRORS, FILTER_INFO),
                selectedIndex = when (filter) {
                    FILTER_ERRORS -> 1
                    FILTER_INFO -> 2
                    else -> 0
                },
                onSelect = { index ->
                    filter = when (index) {
                        1 -> FILTER_ERRORS
                        2 -> FILTER_INFO
                        else -> FILTER_ALL
                    }
                },
                tags = listOf("event_filter_all", "event_filter_errors", "event_filter_info")
            )
        }
        if (entries.isEmpty()) {
            item {
                Panel {
                    Text("Событий пока нет", color = TextSecondary, fontSize = 12.5.sp)
                }
            }
        } else {
            itemsIndexed(entries) { index, entry ->
                val palette = LocalInspectorPalette.current
                val accent = toneColor(entry.tone)
                Row(modifier = Modifier.fillMaxWidth()) {
                    // Timeline rail: line plus coloured dot.
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(intrinsicHeightOf(entry))
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val x = size.width / 2f
                            if (index != entries.lastIndex) {
                                drawLine(
                                    color = palette.borderSubtle.copy(alpha = 0.7f),
                                    start = Offset(x, size.height * 0.18f),
                                    end = Offset(x, size.height),
                                    strokeWidth = 1.5.dp.toPx()
                                )
                            }
                            drawCircle(
                                color = accent.copy(alpha = 0.22f),
                                radius = 8.dp.toPx(),
                                center = Offset(x, size.height * 0.14f)
                            )
                            drawCircle(
                                color = accent,
                                radius = 4.dp.toPx(),
                                center = Offset(x, size.height * 0.14f)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Panel(tone = entry.tone, contentPadding = 14, modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.title,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (entry.detail != null) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = entry.detail,
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = entry.path ?: "—",
                                color = accent,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = timestamp,
                                color = TextTertiary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
        item {
            Panel(tone = Tone.MUTED, contentPadding = 14) {
                Text(
                    text = "Журнал строится из фактических шагов диагностики и ошибок API. " +
                        "Пустые записи не добавляются.",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

/** Fixed rail height so the timeline line stays short and even. */
private fun intrinsicHeightOf(entry: EventEntry): androidx.compose.ui.unit.Dp {
    val lines = 2 + if (entry.detail != null) 2 else 0
    return (68 + lines * 6).dp
}
