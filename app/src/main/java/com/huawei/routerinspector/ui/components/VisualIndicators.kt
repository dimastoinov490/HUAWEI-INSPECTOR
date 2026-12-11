package com.huawei.routerinspector.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import com.huawei.routerinspector.utils.NetworkUtils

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
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val isOnline = connectionState == ConnectionState.CONNECTED && isAuthenticated
    val partial = connectionState == ConnectionState.CONNECTED ||
        connectionState == ConnectionState.PARTIAL
    val lit = isOnline || partial || connectionState == ConnectionState.PROBING

    val signalLed = if (lit) Color(0xFF22D3EE) else Color(0xFF94A3B8)
    val wifiLed = when {
        isOnline -> Color(0xFF29D386)
        lit -> Color(0xFFF5B749)
        else -> Color(0xFF94A3B8)
    }
    val batteryLed = when {
        isOnline -> Color(0xFF22D3EE)
        lit -> Color(0xFFF5B749)
        else -> Color(0xFF94A3B8)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.50f
        val cy = h * 0.60f
        val halfW = w * 0.285f
        val halfH = h * 0.105f
        val thickness = h * 0.075f

        fun roundedPolygon(points: List<Offset>, corner: Float): Path {
            val path = Path()
            val n = points.size
            for (i in 0 until n) {
                val cur = points[i]
                val prev = points[(i - 1 + n) % n]
                val next = points[(i + 1) % n]
                val toPrev = prev - cur
                val toNext = next - cur
                val lenPrev = toPrev.getDistance()
                val lenNext = toNext.getDistance()
                if (lenPrev == 0f || lenNext == 0f) continue
                val a = cur + toPrev / lenPrev * corner
                val b = cur + toNext / lenNext * corner
                if (i == 0) path.moveTo(a.x, a.y) else path.lineTo(a.x, a.y)
                path.quadraticTo(cur.x, cur.y, b.x, b.y)
            }
            path.close()
            return path
        }

        // 1. Soft blue-violet neon glow under the body
        val auraCenter = Offset(cx, h * 0.74f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF2563EB).copy(alpha = 0.30f * pulse),
                    Color(0xFF22D3EE).copy(alpha = 0.14f * pulse),
                    Color.Transparent
                ),
                center = auraCenter,
                radius = w * 0.56f
            ),
            radius = w * 0.56f,
            center = auraCenter
        )

        // 2. Two thin glowing concentric ellipse shadows under the chassis
        val baseCenterY = h * 0.845f
        listOf(w * 0.74f to h * 0.155f, w * 0.54f to h * 0.105f).forEachIndexed { index, (ew, eh) ->
            val alpha = (if (index == 0) 0.30f else 0.42f) * pulse
            drawOval(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color(0xFF2563EB).copy(alpha = alpha * 0.35f),
                        Color(0xFF22D3EE).copy(alpha = alpha),
                        Color(0xFF2563EB).copy(alpha = alpha * 0.35f)
                    )
                ),
                topLeft = Offset(cx - ew / 2f, baseCenterY - eh / 2f),
                size = Size(ew, eh),
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        // 3. Two volumetric antennas under a slight upward angle
        val antBrush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFF8FAFC),
                Color(0xFFCBD5E1),
                Color(0xFF94A3B8)
            )
        )
        val antW = w * 0.052f
        val antLen = h * 0.46f

        listOf(
            Offset(cx - halfW * 0.62f, cy - halfH * 0.22f) to -11f,
            Offset(cx + halfW * 0.62f, cy - halfH * 0.22f) to 11f
        ).forEach { (base, tilt) ->
            rotate(degrees = tilt, pivot = base) {
                val left = base.x - antW / 2f
                val top = base.y - antLen
                drawRoundRect(
                    brush = antBrush,
                    topLeft = Offset(left, top),
                    size = Size(antW, antLen),
                    cornerRadius = CornerRadius(antW / 2f, antW / 2f)
                )
                // antenna tip cap
                drawRoundRect(
                    color = Color(0xFFF1F5F9),
                    topLeft = Offset(left, top),
                    size = Size(antW, antLen * 0.10f),
                    cornerRadius = CornerRadius(antW / 2f, antW / 2f)
                )
                // antenna base collar
                drawRoundRect(
                    color = Color(0xFF64748B),
                    topLeft = Offset(base.x - antW * 0.78f, base.y - antW * 0.55f),
                    size = Size(antW * 1.56f, antW * 0.75f),
                    cornerRadius = CornerRadius(antW * 0.35f, antW * 0.35f)
                )
            }
        }

        // 4. Isometric chassis geometry
        val pTop = Offset(cx, cy - halfH)
        val pRight = Offset(cx + halfW, cy)
        val pBottom = Offset(cx, cy + halfH)
        val pLeft = Offset(cx - halfW, cy)
        val deckPoints = listOf(pTop, pRight, pBottom, pLeft)
        val corner = w * 0.045f

        // Soft drop shadow
        drawPath(
            path = roundedPolygon(deckPoints.map { Offset(it.x, it.y + thickness * 1.35f) }, corner),
            color = Color(0xFF01040B).copy(alpha = 0.55f)
        )

        // Left 3D face
        val leftFace = Path().apply {
            moveTo(pLeft.x, pLeft.y)
            lineTo(pBottom.x, pBottom.y)
            lineTo(pBottom.x, pBottom.y + thickness)
            lineTo(pLeft.x, pLeft.y + thickness)
            close()
        }
        drawPath(
            path = leftFace,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF94A3B8), Color(0xFF64748B)),
                start = pLeft,
                end = Offset(pBottom.x, pBottom.y + thickness)
            )
        )

        // Right 3D face
        val rightFace = Path().apply {
            moveTo(pBottom.x, pBottom.y)
            lineTo(pRight.x, pRight.y)
            lineTo(pRight.x, pRight.y + thickness)
            lineTo(pBottom.x, pBottom.y + thickness)
            close()
        }
        drawPath(
            path = rightFace,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF94A3B8), Color(0xFF64748B)),
                start = pBottom,
                end = Offset(pRight.x, pRight.y + thickness)
            )
        )

        // Side groove on the front-right face
        val grooveStart = Offset(
            pBottom.x + (pRight.x - pBottom.x) * 0.22f,
            pBottom.y + (pRight.y - pBottom.y) * 0.22f + thickness * 0.55f
        )
        val grooveEnd = Offset(
            pBottom.x + (pRight.x - pBottom.x) * 0.72f,
            pBottom.y + (pRight.y - pBottom.y) * 0.72f + thickness * 0.55f
        )
        drawLine(
            color = Color(0xFF475569).copy(alpha = 0.85f),
            start = grooveStart,
            end = grooveEnd,
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFCBD5E1).copy(alpha = 0.35f),
            start = Offset(grooveStart.x, grooveStart.y + 1.6.dp.toPx()),
            end = Offset(grooveEnd.x, grooveEnd.y + 1.6.dp.toPx()),
            strokeWidth = 0.8.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Light glossy top deck
        drawPath(
            path = roundedPolygon(deckPoints, corner),
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFE2E8F0)),
                start = pTop,
                end = pBottom
            )
        )

        // Huawei petal emblem printed in the middle of the deck
        run {
            val pivot = Offset(cx, cy + halfH * 0.52f)
            val petalH = halfH * 1.05f
            listOf(-64f, -45f, -27f, -9f, 9f, 27f, 45f, 64f).forEach { deg ->
                rotate(degrees = deg, pivot = pivot) {
                    val petal = Path().apply {
                        val topY = pivot.y - petalH * 0.86f
                        val midY = pivot.y - petalH * 0.46f
                        val halfWidth = petalH * 0.135f
                        moveTo(pivot.x, pivot.y - petalH * 0.06f)
                        quadraticTo(pivot.x - halfWidth * 1.5f, midY, pivot.x, topY)
                        quadraticTo(pivot.x + halfWidth * 1.5f, midY, pivot.x, pivot.y - petalH * 0.06f)
                        close()
                    }
                    drawPath(path = petal, color = Color(0xFF2B3A73).copy(alpha = 0.88f))
                }
            }
        }
        drawPath(
            path = roundedPolygon(deckPoints, corner),
            color = Color.White.copy(alpha = 0.55f),
            style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
        )

        // Bright catchlight on the front edge
        drawLine(
            color = Color.White.copy(alpha = 0.55f),
            start = Offset(pLeft.x + halfW * 0.10f, pLeft.y + 0.6.dp.toPx()),
            end = Offset(pBottom.x - 1f, pBottom.y + 0.6.dp.toPx()),
            strokeWidth = 1.2.dp.toPx(),
            cap = StrokeCap.Round
        )

        // 5. Three glowing status LEDs on the top deck (no red dot)
        val ledY = cy + halfH * 0.34f
        val ledXs = listOf(cx - halfW * 0.34f, cx, cx + halfW * 0.34f)
        val ledColors = listOf(signalLed, wifiLed, batteryLed)
        val ledW = w * 0.030f
        val ledH = w * 0.014f

        ledXs.forEachIndexed { index, x ->
            val color = ledColors[index]
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.35f * pulse), Color.Transparent),
                    center = Offset(x, ledY),
                    radius = w * 0.055f
                ),
                radius = w * 0.055f,
                center = Offset(x, ledY)
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(x - ledW / 2f, ledY - ledH / 2f),
                size = Size(ledW, ledH),
                cornerRadius = CornerRadius(ledH / 2f, ledH / 2f)
            )
        }
    }
}

/**
 * Displays `drawable/router_hero` when present in app resources, or falls back to
 * the pure-Compose glowing router visual [HuaweiRouterHeroCanvas].
 */
@Composable
fun RouterHeroVisual(
    connectionState: ConnectionState,
    isAuthenticated: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val routerHeroResId = remember(context) {
        context.resources.getIdentifier("router_hero", "drawable", context.packageName)
    }
    if (routerHeroResId != 0) {
        // The JPG has an opaque dark background: fade its edges so it melts into the neon backdrop.
        Image(
            painter = painterResource(id = routerHeroResId),
            contentDescription = "Huawei Router",
            contentScale = ContentScale.Fit,
            modifier = modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.18f to Color.Black,
                            0.82f to Color.Black,
                            1f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.16f to Color.Black,
                            0.84f to Color.Black,
                            1f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        )
    } else {
        HuaweiRouterHeroCanvas(
            connectionState = connectionState,
            isAuthenticated = isAuthenticated,
            modifier = modifier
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
    gradientColors: List<Color> = listOf(
        Color(0xFF22D3EE),
        Color(0xFF3B82F6),
        Color(0xFFA855F7)
    ),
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
                if (isActive) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(gradientColors),
                        cornerRadius = CornerRadius(size.width / 2f, size.width / 2f)
                    )
                } else {
                    drawRoundRect(
                        color = resolvedInactive,
                        cornerRadius = CornerRadius(size.width / 2f, size.width / 2f)
                    )
                }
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
    networkTypeBadge: String? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val animatedProgress by animateFloatAsState(
        targetValue = if (hasData) progressFraction.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "signalGaugeProgress"
    )

    Box(
        modifier = modifier.size(168.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 10.dp.toPx()
            val inset = strokePx / 2f + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (hasData) CyanAccent.copy(alpha = 0.22f) else palette.secondarySurface.copy(alpha = 0.25f),
                        if (hasData) BlueAccent.copy(alpha = 0.14f) else Color.Transparent,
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
                    style = Stroke(width = strokePx + 5.dp.toPx(), cap = StrokeCap.Round)
                )

                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            CyanAccent,
                            BlueAccent,
                            Color(0xFFA855F7),
                            CyanAccent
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
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            SignalBarsIndicator(
                activeBars = activeBars,
                totalBars = 5,
                activeColor = if (hasData) CyanAccent else TextTertiary,
                inactiveColor = palette.borderSubtle,
                barWidth = 5.dp,
                maxHeight = 24.dp,
                spacing = 3.5.dp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = primarySignalText,
                style = MonoTextStyle.copy(
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (hasData) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = networkTypeBadge ?: qualityText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = if (networkTypeBadge != null) 13.sp else 11.sp,
                    fontWeight = if (networkTypeBadge != null) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (networkTypeBadge != null && hasData) CyanAccent else if (hasData) TextSecondary else TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF22D3EE), Color(0xFF3B82F6), Color(0xFFA855F7))
                ),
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
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFF22D3EE))
                ),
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

@Composable
fun TrafficDonutChart(
    downloadBytes: Long?,
    uploadBytes: Long?,
    hasData: Boolean,
    missingLabel: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val dl = (downloadBytes ?: 0L).coerceAtLeast(0L)
    val ul = (uploadBytes ?: 0L).coerceAtLeast(0L)
    val total = dl + ul
    val dlFraction = if (hasData && total > 0L) (dl.toFloat() / total.toFloat()).coerceIn(0.04f, 0.96f) else 0f

    val animatedDl by animateFloatAsState(
        targetValue = dlFraction,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "donutDl"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(116.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 13.dp.toPx()
                val inset = strokeWidth / 2f + 4.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = palette.secondarySurface,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )

                if (hasData && total > 0L) {
                    val dlSweep = 360f * animatedDl
                    val ulSweep = 360f - dlSweep

                    drawArc(
                        brush = Brush.sweepGradient(listOf(BlueAccent, CyanAccent)),
                        startAngle = -90f,
                        sweepAngle = dlSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                    drawArc(
                        color = PurpleAccent,
                        startAngle = -90f + dlSweep,
                        sweepAngle = ulSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (hasData && (downloadBytes != null || uploadBytes != null)) {
                        NetworkUtils.formatBytes(total)
                    } else {
                        "—"
                    },
                    style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = if (hasData) TextPrimary else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Всего",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextSecondary
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TrafficDonutLegendItem(
                color = BlueAccent,
                label = "Загрузка",
                value = if (hasData && downloadBytes != null) NetworkUtils.formatBytes(downloadBytes) else missingLabel,
                hasValue = hasData && downloadBytes != null
            )
            TrafficDonutLegendItem(
                color = PurpleAccent,
                label = "Отдача",
                value = if (hasData && uploadBytes != null) NetworkUtils.formatBytes(uploadBytes) else missingLabel,
                hasValue = hasData && uploadBytes != null
            )
        }
    }
}

@Composable
private fun TrafficDonutLegendItem(
    color: Color,
    label: String,
    value: String,
    hasValue: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
            color = if (hasValue) TextPrimary else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
