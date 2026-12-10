package com.huawei.routerinspector.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.monitor.SignalMetric
import com.huawei.routerinspector.monitor.SignalSample
import com.huawei.routerinspector.monitor.TrafficSample
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Charts of real measurements.
 *
 * A gap in the data is a gap on the chart: points are drawn only for stored samples that have the
 * value. Nothing is interpolated or replaced with zero.
 */
@Composable
fun SignalHistoryChart(
    samples: List<SignalSample>,
    metric: SignalMetric,
    modifier: Modifier = Modifier,
    color: Color = CyanAccent
) {
    val points = samples.mapNotNull { sample ->
        metric.valueOf(sample)?.let { sample.timestampMillis to it }
    }
    ChartFrame(
        hasData = points.size >= 2,
        modifier = modifier.testTag("signal_history_chart")
    ) {
        val minValue = points.minOf { it.second }
        val maxValue = points.maxOf { it.second }
        val span = (maxValue - minValue).takeIf { it > 0.0 } ?: 1.0
        val minTime = points.first().first
        val maxTime = points.last().first
        val timeSpan = (maxTime - minTime).takeIf { it > 0L } ?: 1L

        drawGrid()

        var previous: Offset? = null
        for ((time, value) in points) {
            val x = ((time - minTime).toFloat() / timeSpan) * size.width
            val y = size.height - ((value - minValue) / span).toFloat() * size.height
            val current = Offset(x, y)
            previous?.let { drawLine(color = color, start = it, end = current, strokeWidth = 2f) }
            drawCircle(color = color, radius = 2.5f, center = current)
            previous = current
        }
    }
}

@Composable
fun TrafficHistoryChart(
    samples: List<TrafficSample>,
    modifier: Modifier = Modifier
) {
    val download = samples.mapNotNull { sample ->
        sample.derivedDownloadRate?.let { sample.timestampMillis to it.toDouble() }
    }
    val upload = samples.mapNotNull { sample ->
        sample.derivedUploadRate?.let { sample.timestampMillis to it.toDouble() }
    }
    val all = download + upload
    ChartFrame(hasData = all.size >= 2, modifier = modifier.testTag("traffic_history_chart")) {
        val minTime = all.minOf { it.first }
        val maxTime = all.maxOf { it.first }
        val timeSpan = (maxTime - minTime).takeIf { it > 0L } ?: 1L
        val maxRate = all.maxOf { it.second }.takeIf { it > 0.0 } ?: 1.0

        drawGrid()

        fun drawSeries(series: List<Pair<Long, Double>>, color: Color) {
            var previous: Offset? = null
            for ((time, value) in series) {
                val x = ((time - minTime).toFloat() / timeSpan) * size.width
                val y = size.height - (value / maxRate).toFloat() * size.height
                val current = Offset(x, y)
                previous?.let { drawLine(color = color, start = it, end = current, strokeWidth = 2f) }
                previous = current
            }
        }

        drawSeries(download, CyanAccent)
        drawSeries(upload, PurpleAccent)
    }
}

@Composable
private fun ChartFrame(
    hasData: Boolean,
    modifier: Modifier,
    content: DrawScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp),
        contentAlignment = Alignment.Center
    ) {
        if (hasData) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawGrid()
                content()
            }
        } else {
            Text(
                text = "Нет данных для графика. Нужны минимум два измерения.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.testTag("chart_empty_state")
            )
        }
    }
}

private fun DrawScope.drawGrid() {
    val borderColor = Color.White.copy(alpha = 0.10f)
    val steps = 4
    for (i in 0..steps) {
        val y = size.height * i / steps
        drawLine(
            color = borderColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f
        )
    }
}

/** Short caption under a chart. */
fun chartRangeLabel(firstMillis: Long, lastMillis: Long): String {
    val format = SimpleDateFormat("HH:mm", Locale.getDefault())
    return "${format.format(Date(firstMillis))} — ${format.format(Date(lastMillis))}"
}
