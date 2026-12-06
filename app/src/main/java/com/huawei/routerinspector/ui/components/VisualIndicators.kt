package com.huawei.routerinspector.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.DailyTrafficEntry
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BrandEmblemCoral
import com.huawei.routerinspector.ui.theme.BrandEmblemRed
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary

@Composable
fun HuaweiFanEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val pivot = Offset(w * 0.5f, h * 0.80f)
        val angles = listOf(-64f, -45f, -27f, -9f, 9f, 27f, 45f, 64f)
        val brush = Brush.verticalGradient(
            colors = listOf(BrandEmblemCoral, BrandEmblemRed)
        )

        angles.forEach { deg ->
            val lenFactor = when {
                kotlin.math.abs(deg) < 15f -> 0.66f
                kotlin.math.abs(deg) < 35f -> 0.62f
                kotlin.math.abs(deg) < 50f -> 0.56f
                else -> 0.48f
            }
            rotate(degrees = deg, pivot = pivot) {
                val petalPath = Path().apply {
                    val topY = pivot.y - h * lenFactor
                    val midY = pivot.y - h * (lenFactor * 0.55f)
                    val halfWidth = w * 0.068f
                    moveTo(pivot.x, pivot.y - h * 0.06f)
                    quadraticTo(pivot.x - halfWidth * 1.45f, midY, pivot.x, topY)
                    quadraticTo(pivot.x + halfWidth * 1.45f, midY, pivot.x, pivot.y - h * 0.06f)
                    close()
                }
                drawPath(path = petalPath, brush = brush)
            }
        }
    }
}

@Composable
fun SignalBarsIndicator(
    activeBars: Int,
    totalBars: Int = 5,
    activeColor: Color = StatusSuccess,
    inactiveColor: Color? = null,
    barWidth: Dp = 4.dp,
    maxHeight: Dp = 18.dp,
    spacing: Dp = 3.dp,
    modifier: Modifier = Modifier
) {
    val resolvedInactive = inactiveColor ?: LocalInspectorPalette.current.borderSubtle
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.Bottom
    ) {
        for (i in 1..totalBars) {
            val fraction = (i.toFloat() / totalBars.toFloat()).coerceIn(0.28f, 1f)
            val isActive = i <= activeBars
            Canvas(
                modifier = Modifier
                    .width(barWidth)
                    .height(maxHeight * fraction)
            ) {
                drawRoundRect(
                    color = if (isActive) activeColor else resolvedInactive,
                    cornerRadius = CornerRadius(size.width / 2f, size.width / 2f)
                )
            }
        }
    }
}

@Composable
fun CircularSignalGauge(
    primarySignalText: String,
    qualityText: String,
    progressFraction: Float,
    activeBars: Int,
    accentColor: Color,
    hasData: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val animatedProgress by animateFloatAsState(
        targetValue = if (hasData) progressFraction.coerceIn(0.06f, 1f) else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "signalGaugeProgress"
    )

    Box(
        modifier = modifier.size(214.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 11.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (hasData) BlueAccent.copy(alpha = 0.16f) else palette.secondarySurface.copy(alpha = 0.25f),
                        palette.cardSurface.copy(alpha = 0.55f),
                        Color.Transparent
                    ),
                    radius = size.minDimension * 0.52f
                ),
                radius = size.minDimension * 0.50f
            )

            drawCircle(
                color = palette.cardSurface.copy(alpha = 0.92f),
                radius = (size.minDimension - inset * 2f) * 0.47f
            )

            drawArc(
                color = palette.secondarySurface,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            if (animatedProgress > 0f) {
                drawArc(
                    color = accentColor.copy(alpha = 0.20f),
                    startAngle = 135f,
                    sweepAngle = 270f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx + 6.dp.toPx(), cap = StrokeCap.Round)
                )

                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            BlueAccent,
                            CyanAccent,
                            accentColor
                        )
                    ),
                    startAngle = 135f,
                    sweepAngle = 270f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            SignalBarsIndicator(
                activeBars = activeBars,
                totalBars = 5,
                activeColor = if (hasData) BlueAccent else TextTertiary,
                inactiveColor = palette.borderSubtle,
                barWidth = 6.dp,
                maxHeight = 32.dp,
                spacing = 4.dp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = primarySignalText,
                style = MonoTextStyle.copy(
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (hasData) TextPrimary else TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = qualityText,
                style = MaterialTheme.typography.bodySmall,
                color = if (hasData) TextSecondary else TextTertiary
            )
        }
    }
}

@Composable
fun TrafficAreaWave(
    hasData: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val lineColor = if (hasData) CyanAccent else palette.borderSubtle

        val linePath = Path().apply {
            moveTo(0f, h * 0.85f)
            cubicTo(w * 0.20f, h * 0.72f, w * 0.34f, h * 0.82f, w * 0.50f, h * 0.52f)
            cubicTo(w * 0.64f, h * 0.28f, w * 0.78f, h * 0.45f, w, h * 0.16f)
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = if (hasData) 0.28f else 0.08f),
                    Color.Transparent
                )
            )
        )
        drawPath(
            path = linePath,
            color = lineColor.copy(alpha = if (hasData) 0.85f else 0.35f),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun DailyTrafficBarChart(
    entries: List<DailyTrafficEntry>,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    if (entries.isEmpty()) return
    val maxTotal = entries.maxOf { it.totalBytes }.coerceAtLeast(1L)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            entries.forEach { entry ->
                val totalFrac = (entry.totalBytes.toFloat() / maxTotal.toFloat()).coerceIn(0.06f, 1f)
                val dlFrac = if (entry.totalBytes > 0L) {
                    (entry.downloadBytes.toFloat() / entry.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else 0.5f

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(22.dp)
                            .height(94.dp)
                    ) {
                        drawRoundRect(
                            color = palette.secondarySurface,
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                        val barH = size.height * totalFrac
                        val topY = size.height - barH
                        val dlH = barH * dlFrac
                        val ulH = barH - dlH

                        if (ulH > 0f) {
                            drawRoundRect(
                                color = BlueAccent,
                                topLeft = Offset(0f, topY),
                                size = Size(size.width, ulH + 2f),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                        if (dlH > 0f) {
                            drawRoundRect(
                                color = CyanAccent,
                                topLeft = Offset(0f, topY + ulH),
                                size = Size(size.width, dlH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = entry.dateLabel.takeLast(5),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

fun computeSignalColor(rsrpDbm: Int?, rssiDbm: Int?, bars: Int?): Color {
    return when {
        rsrpDbm != null -> when {
            rsrpDbm >= -80 -> StatusSuccess
            rsrpDbm >= -95 -> CyanAccent
            rsrpDbm >= -108 -> StatusWarning
            else -> StatusError
        }
        rssiDbm != null -> when {
            rssiDbm >= -70 -> StatusSuccess
            rssiDbm >= -85 -> CyanAccent
            rssiDbm >= -95 -> StatusWarning
            else -> StatusError
        }
        bars != null -> when {
            bars >= 4 -> StatusSuccess
            bars == 3 -> CyanAccent
            bars == 2 -> StatusWarning
            else -> StatusError
        }
        else -> TextTertiary
    }
}
