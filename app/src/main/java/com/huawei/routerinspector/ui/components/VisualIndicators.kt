package com.huawei.routerinspector.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DailyTrafficEntry
import com.huawei.routerinspector.models.SpeedSample
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BrandEmblemCoral
import com.huawei.routerinspector.ui.theme.BrandEmblemRed
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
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

/**
 * Pure Jetpack Compose hardware visualization of a modern dual-antenna Huawei LTE/Wi-Fi router
 * resting inside concentric cyan holographic network rings and subtle reactive LED glow.
 */
@Composable
fun HuaweiRouterHeroCanvas(
    connectionState: ConnectionState,
    isAuthenticated: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "routerPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val ringAccent = when {
        connectionState == ConnectionState.UNREACHABLE -> StatusError
        connectionState == ConnectionState.PROBING -> CyanAccent
        connectionState == ConnectionState.CONNECTED && isAuthenticated -> CyanAccent
        connectionState == ConnectionState.CONNECTED || connectionState == ConnectionState.PARTIAL -> BlueAccent
        else -> BlueAccent.copy(alpha = 0.7f)
    }

    val ledColor = when {
        connectionState == ConnectionState.UNREACHABLE -> StatusError
        connectionState == ConnectionState.PROBING -> CyanAccent
        connectionState == ConnectionState.CONNECTED && isAuthenticated -> StatusSuccess
        connectionState == ConnectionState.CONNECTED || connectionState == ConnectionState.PARTIAL -> StatusWarning
        else -> TextTertiary
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Ambient radial aura behind router
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    ringAccent.copy(alpha = 0.24f * pulse),
                    PurpleAccent.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(w * 0.50f, h * 0.56f),
                radius = w * 0.58f
            ),
            radius = w * 0.58f,
            center = Offset(w * 0.50f, h * 0.56f)
        )

        // Concentric glowing base holographic rings
        val baseCenterY = h * 0.72f
        val ringSpecs = listOf(
            Triple(0.92f, 0.28f, 0.24f * pulse),
            Triple(0.76f, 0.22f, 0.46f * pulse),
            Triple(0.60f, 0.17f, 0.72f * pulse)
        )
        ringSpecs.forEach { (wFrac, hFrac, alpha) ->
            val rw = w * wFrac
            val rh = h * hFrac
            drawOval(
                brush = Brush.horizontalGradient(
                    listOf(
                        ringAccent.copy(alpha = alpha * 0.3f),
                        CyanAccent.copy(alpha = alpha),
                        ringAccent.copy(alpha = alpha * 0.3f)
                    )
                ),
                topLeft = Offset((w - rw) / 2f, baseCenterY - rh / 2f),
                size = Size(rw, rh),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        // Back subtle wave arcs behind antennas
        val wavePath1 = Path().apply {
            moveTo(w * 0.04f, h * 0.34f)
            cubicTo(w * 0.28f, h * 0.20f, w * 0.55f, h * 0.45f, w * 0.96f, h * 0.24f)
        }
        val wavePath2 = Path().apply {
            moveTo(w * 0.06f, h * 0.44f)
            cubicTo(w * 0.32f, h * 0.30f, w * 0.62f, h * 0.52f, w * 0.95f, h * 0.36f)
        }
        drawPath(
            path = wavePath1,
            color = CyanAccent.copy(alpha = 0.22f * pulse),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = wavePath2,
            color = PurpleAccent.copy(alpha = 0.18f * pulse),
            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round)
        )

        // Left & Right dual upright router antennas
        val antBodyBrush = Brush.verticalGradient(
            listOf(Color(0xFFF6F9FF), Color(0xFFD6E2F5), Color(0xFFA7B8D6))
        )
        val leftAntX = w * 0.27f
        val rightAntX = w * 0.74f
        val antW = w * 0.056f

        // Left antenna (taller back-left perspective)
        drawRoundRect(
            brush = antBodyBrush,
            topLeft = Offset(leftAntX, h * 0.14f),
            size = Size(antW, h * 0.42f),
            cornerRadius = CornerRadius(antW * 0.5f, antW * 0.5f)
        )
        // Right antenna (slightly lower front-right perspective)
        drawRoundRect(
            brush = antBodyBrush,
            topLeft = Offset(rightAntX, h * 0.22f),
            size = Size(antW, h * 0.40f),
            cornerRadius = CornerRadius(antW * 0.5f, antW * 0.5f)
        )

        // Isometric router chassis points
        val pTop = Offset(w * 0.44f, h * 0.46f)
        val pRight = Offset(w * 0.85f, h * 0.59f)
        val pBottom = Offset(w * 0.54f, h * 0.77f)
        val pLeft = Offset(w * 0.16f, h * 0.61f)
        val thickness = h * 0.085f

        // Drop shadow under chassis
        val shadowPath = Path().apply {
            moveTo(pLeft.x, pLeft.y + thickness * 1.15f)
            lineTo(pBottom.x, pBottom.y + thickness * 1.25f)
            lineTo(pRight.x, pRight.y + thickness * 1.15f)
            lineTo(pTop.x, pTop.y + thickness)
            close()
        }
        drawPath(shadowPath, color = Color(0xFF01040B).copy(alpha = 0.72f))

        // Front-left bevel face
        val frontLeftFace = Path().apply {
            moveTo(pLeft.x, pLeft.y)
            lineTo(pBottom.x, pBottom.y)
            lineTo(pBottom.x, pBottom.y + thickness)
            lineTo(pLeft.x, pLeft.y + thickness)
            close()
        }
        drawPath(
            path = frontLeftFace,
            brush = Brush.linearGradient(
                listOf(Color(0xFFB7C6E0), Color(0xFF8396BA)),
                start = pLeft,
                end = pBottom
            )
        )

        // Front-right bevel face
        val frontRightFace = Path().apply {
            moveTo(pBottom.x, pBottom.y)
            lineTo(pRight.x, pRight.y)
            lineTo(pRight.x, pRight.y + thickness)
            lineTo(pBottom.x, pBottom.y + thickness)
            close()
        }
        drawPath(
            path = frontRightFace,
            brush = Brush.linearGradient(
                listOf(Color(0xFF9FB0D1), Color(0xFF6B7FA3)),
                start = pBottom,
                end = pRight
            )
        )

        // Top glossy white/silver deck
        val topDeck = Path().apply {
            moveTo(pTop.x, pTop.y)
            lineTo(pRight.x, pRight.y)
            lineTo(pBottom.x, pBottom.y)
            lineTo(pLeft.x, pLeft.y)
            close()
        }
        drawPath(
            path = topDeck,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFE6EEFA), Color(0xFFC8D7EF)),
                start = pTop,
                end = pBottom
            )
        )
        drawPath(
            path = topDeck,
            color = Color.White.copy(alpha = 0.65f),
            style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
        )

        // Subtle center emblem dot/mark on router top deck
        val centerDeck = Offset(
            (pTop.x + pBottom.x + pLeft.x + pRight.x) / 4f,
            (pTop.y + pBottom.y + pLeft.y + pRight.y) / 4f
        )
        drawCircle(
            color = BrandEmblemRed.copy(alpha = 0.78f),
            radius = w * 0.025f,
            center = centerDeck
        )

        // Glowing reactive front LED status strip
        val ledStart = Offset(
            pLeft.x + (pBottom.x - pLeft.x) * 0.34f,
            pLeft.y + (pBottom.y - pLeft.y) * 0.34f + thickness * 0.52f
        )
        val ledEnd = Offset(
            pLeft.x + (pBottom.x - pLeft.x) * 0.64f,
            pLeft.y + (pBottom.y - pLeft.y) * 0.64f + thickness * 0.52f
        )
        drawLine(
            color = ledColor.copy(alpha = 0.45f * pulse),
            start = ledStart,
            end = ledEnd,
            strokeWidth = 6.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = ledColor,
            start = ledStart,
            end = ledEnd,
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round
        )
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
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "signalGaugeProgress"
    )

    Box(
        modifier = modifier.size(214.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 11.dp.toPx()
            val inset = strokePx / 2f + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (hasData) CyanAccent.copy(alpha = 0.16f) else palette.secondarySurface.copy(alpha = 0.25f),
                        palette.cardSurface.copy(alpha = 0.65f),
                        Color.Transparent
                    ),
                    radius = size.minDimension * 0.52f
                ),
                radius = size.minDimension * 0.50f
            )

            drawCircle(
                color = palette.cardSurface.copy(alpha = 0.90f),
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
                    color = accentColor.copy(alpha = 0.22f),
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
                            PurpleAccent,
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
                activeColor = if (hasData) CyanAccent else TextTertiary,
                inactiveColor = palette.borderSubtle,
                barWidth = 6.dp,
                maxHeight = 30.dp,
                spacing = 4.dp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = primarySignalText,
                style = MonoTextStyle.copy(
                    fontSize = 25.sp,
                    lineHeight = 29.sp,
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

/**
 * Dual-wave smooth speed chart driven exclusively by real SpeedSample readings from the router.
 * Never fabricates wave spikes when fewer than 2 real samples exist.
 */
@Composable
fun DualTrafficWaveChart(
    samples: List<SpeedSample>,
    hasData: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val padTop = 6.dp.toPx()
            val padBottom = 4.dp.toPx()
            val usableH = (h - padTop - padBottom).coerceAtLeast(8f)

            // Horizontal subtle reference lines
            listOf(0.28f, 0.62f).forEach { yFrac ->
                val y = padTop + usableH * yFrac
                drawLine(
                    color = palette.borderSubtle.copy(alpha = 0.40f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            }

            if (!hasData || samples.size < 2) {
                // Honest calm baseline when fewer than 2 real telemetry points exist
                val baseDlY = h - padBottom - usableH * 0.22f
                val baseUlY = h - padBottom - usableH * 0.10f
                drawLine(
                    color = CyanAccent.copy(alpha = if (hasData) 0.55f else 0.24f),
                    start = Offset(0f, baseDlY),
                    end = Offset(w, baseDlY),
                    strokeWidth = 1.8.dp.toPx()
                )
                drawLine(
                    color = PurpleAccent.copy(alpha = if (hasData) 0.45f else 0.20f),
                    start = Offset(0f, baseUlY),
                    end = Offset(w, baseUlY),
                    strokeWidth = 1.5.dp.toPx()
                )
                return@Canvas
            }

            val maxRate = samples.maxOf { maxOf(it.downloadBytesPerSec, it.uploadBytesPerSec) }
                .coerceAtLeast(1024L)
                .toFloat()

            fun buildSmoothLine(values: List<Float>): Pair<Path, Path> {
                val points = values.mapIndexed { idx, v ->
                    val x = if (values.size == 1) w else w * idx.toFloat() / (values.size - 1).toFloat()
                    val norm = (v / maxRate).coerceIn(0.03f, 0.96f)
                    val y = h - padBottom - usableH * norm
                    Offset(x, y)
                }
                val line = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val ctrlX = (p0.x + p1.x) / 2f
                        cubicTo(ctrlX, p0.y, ctrlX, p1.y, p1.x, p1.y)
                    }
                }
                val area = Path().apply {
                    addPath(line)
                    lineTo(points.last().x, h)
                    lineTo(points.first().x, h)
                    close()
                }
                return line to area
            }

            val (dlLine, dlArea) = buildSmoothLine(samples.map { it.downloadBytesPerSec.toFloat() })
            val (ulLine, ulArea) = buildSmoothLine(samples.map { it.uploadBytesPerSec.toFloat() })

            // Download fill + stroke (Cyan / Blue)
            drawPath(
                path = dlArea,
                brush = Brush.verticalGradient(
                    listOf(CyanAccent.copy(alpha = 0.28f), BlueAccent.copy(alpha = 0.06f), Color.Transparent)
                )
            )
            drawPath(
                path = dlLine,
                color = CyanAccent,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Upload fill + stroke (Purple)
            drawPath(
                path = ulArea,
                brush = Brush.verticalGradient(
                    listOf(PurpleAccent.copy(alpha = 0.25f), Color.Transparent)
                )
            )
            drawPath(
                path = ulLine,
                color = PurpleAccent,
                style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        if (samples.size < 2) {
            Text(
                text = if (hasData) "Накопление динамики скорости…" else "Ожидание данных скорости",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 4.dp)
            )
        }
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
                .height(128.dp),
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
                            .height(96.dp)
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
                                brush = Brush.verticalGradient(listOf(PurpleAccent, BlueAccent)),
                                topLeft = Offset(0f, topY),
                                size = Size(size.width, ulH + 2f),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                        if (dlH > 0f) {
                            drawRoundRect(
                                brush = Brush.verticalGradient(listOf(CyanAccent, BlueAccent)),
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

/** Six-bar gradient equalizer: blue on the left, violet on the right. */
@Composable
fun SignalEqualizer(
    activeBars: Int,
    totalBars: Int = 6,
    modifier: Modifier = Modifier,
    barWidth: Dp = 8.dp,
    maxHeight: Dp = 46.dp,
    spacing: Dp = 5.dp
) {
    val palette = LocalInspectorPalette.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.Bottom
    ) {
        for (i in 1..totalBars) {
            val fraction = (i.toFloat() / totalBars.toFloat()).coerceIn(0.3f, 1f)
            val active = i <= activeBars
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(maxHeight * fraction)
                    .clip(RoundedCornerShape(barWidth / 2))
                    .background(
                        if (active) {
                            Brush.verticalGradient(listOf(CyanAccent, BlueAccent, PurpleAccent))
                        } else {
                            Brush.verticalGradient(
                                listOf(palette.borderSubtle, palette.borderSubtle.copy(alpha = 0.5f))
                            )
                        }
                    )
            )
        }
    }
}

/** Large neon Wi-Fi glyph with a soft cyan glow, used as the Wi-Fi screen hero. */
@Composable
fun NeonWifiGlyph(
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
    enabled: Boolean = true
) {
    val glow = if (enabled) CyanAccent else TextTertiary
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val center = Offset(w * 0.5f, h * 0.78f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glow.copy(alpha = 0.30f), Color.Transparent),
                center = center,
                radius = w * 0.62f
            ),
            radius = w * 0.62f,
            center = center
        )

        for (i in 1..3) {
            val radius = w * 0.18f * i
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(CyanAccent, BlueAccent, PurpleAccent, CyanAccent)
                ),
                radius = radius,
                center = center,
                style = Stroke(
                    width = (5.dp.toPx() - i * 0.6.dp.toPx()).coerceAtLeast(2f),
                    cap = StrokeCap.Round
                )
            )
        }

        drawCircle(color = glow, radius = w * 0.075f, center = center)
    }
}

/** Ring chart with the total in the middle. */
@Composable
fun DonutTrafficChart(
    downloadBytes: Long,
    uploadBytes: Long,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val total = (downloadBytes + uploadBytes).coerceAtLeast(0L)
    val downloadFraction = if (total > 0L) downloadBytes.toFloat() / total.toFloat() else 0f

    Box(modifier = modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = palette.secondarySurface,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (total > 0L) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(BlueAccent, CyanAccent, CyanAccent)),
                    startAngle = -90f,
                    sweepAngle = 360f * downloadFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.sweepGradient(listOf(PurpleAccent, PurpleAccent)),
                    startAngle = -90f + 360f * downloadFraction + 3f,
                    sweepAngle = (360f * (1f - downloadFraction) - 6f).coerceAtLeast(0f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerValue,
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(text = centerLabel, color = TextTertiary, fontSize = 10.sp)
        }
    }
}

/** Speed chart: grid, glowing cyan line and real sample dots. No invented data. */
@Composable
fun NeonSpeedChart(
    samples: List<SpeedSample>,
    hasData: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val padTop = 8.dp.toPx()
            val padBottom = 6.dp.toPx()
            val usableH = (h - padTop - padBottom).coerceAtLeast(8f)

            // Grid: four horizontal rules.
            repeat(4) { index ->
                val y = padTop + usableH * index / 3f
                drawLine(
                    color = palette.borderSubtle.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            // Vertical rules.
            repeat(4) { index ->
                val x = w * index / 3f
                drawLine(
                    color = palette.borderSubtle.copy(alpha = 0.25f),
                    start = Offset(x, padTop),
                    end = Offset(x, h - padBottom),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (samples.size < 2) {
                val y = h - padBottom - usableH * 0.12f
                drawLine(
                    color = CyanAccent.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
                return@Canvas
            }

            val maxRate = samples.maxOf { maxOf(it.downloadBytesPerSec, it.uploadBytesPerSec) }
                .coerceAtLeast(1024L)
                .toFloat()
            val points = samples.mapIndexed { index, sample ->
                val x = w * index.toFloat() / (samples.size - 1).toFloat()
                val norm = (sample.downloadBytesPerSec.toFloat() / maxRate).coerceIn(0.04f, 0.96f)
                Offset(x, h - padBottom - usableH * norm)
            }

            val line = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 0 until points.lastIndex) {
                    val p0 = points[i]
                    val p1 = points[i + 1]
                    val midX = (p0.x + p1.x) / 2f
                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                }
            }
            val area = Path().apply {
                addPath(line)
                lineTo(points.last().x, h - padBottom)
                lineTo(points.first().x, h - padBottom)
                close()
            }

            drawPath(
                path = area,
                brush = Brush.verticalGradient(
                    listOf(CyanAccent.copy(alpha = 0.26f), Color.Transparent)
                )
            )
            // Glow pass under the real stroke.
            drawPath(
                path = line,
                color = CyanAccent.copy(alpha = 0.22f),
                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = line,
                color = CyanAccent,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            points.forEach { point ->
                drawCircle(color = CyanAccent, radius = 2.6.dp.toPx(), center = point)
                drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 1.1.dp.toPx(), center = point)
            }
        }
        if (samples.size < 2) {
            Text(
                text = if (hasData) "Накопление динамики скорости…" else "Ожидание данных скорости",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 4.dp)
            )
        }
    }
}

/** Large status circle with a check mark inside a green glow. */
@Composable
fun StatusCheckCircle(
    passed: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp
) {
    val accent = if (passed) StatusSuccess else StatusWarning
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.24f), Color.Transparent),
                    radius = radius
                ),
                radius = radius
            )
            drawCircle(
                color = accent.copy(alpha = 0.08f),
                radius = radius * 0.82f
            )
            drawCircle(
                color = accent,
                radius = radius * 0.82f,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = accent.copy(alpha = 0.16f),
                radius = radius * 0.70f
            )

            val check = Path().apply {
                moveTo(this@Canvas.size.width * 0.34f, this@Canvas.size.height * 0.52f)
                lineTo(this@Canvas.size.width * 0.45f, this@Canvas.size.height * 0.63f)
                lineTo(this@Canvas.size.width * 0.67f, this@Canvas.size.height * 0.38f)
            }
            drawPath(
                path = check,
                color = accent,
                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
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
