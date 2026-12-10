package com.huawei.routerinspector.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConfidenceStatus
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticFailureCategory
import com.huawei.routerinspector.models.DiagnosticStepResult
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.CyanMuted
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusErrorContainer
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusSuccessContainer
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.StatusWarningContainer
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary

enum class CheckIndicatorState {
    PASS,
    WARN,
    FAIL,
    NEUTRAL
}

@Composable
fun NextGenBackdropBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalInspectorPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF040817),
                        Color(0xFF0C153B)
                    )
                )
            )
            .drawBehind {
                // Blue glow in the upper third
                val topGlow = Offset(size.width * 0.42f, size.height * 0.20f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF2563EB).copy(alpha = 0.30f),
                            Color.Transparent
                        ),
                        center = topGlow,
                        radius = size.width * 0.95f
                    ),
                    radius = size.width * 0.95f,
                    center = topGlow
                )
                // Cyan glow in the upper third
                val cyanGlow = Offset(size.width * 0.72f, size.height * 0.10f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF22D3EE).copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = cyanGlow,
                        radius = size.width * 0.72f
                    ),
                    radius = size.width * 0.72f,
                    center = cyanGlow
                )
                // Violet glow on the right, around the middle
                val violetGlow = Offset(size.width * 0.92f, size.height * 0.48f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF7C3AED).copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = violetGlow,
                        radius = size.width * 0.85f
                    ),
                    radius = size.width * 0.85f,
                    center = violetGlow
                )
            },
        content = content
    )
}

@Composable
fun InspectorCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    premiumSheen: Boolean = false,
    containerColor: Color? = null,
    contentPadding: Dp = CardPadding,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalInspectorPalette.current
    val shape = PanelShape
    val glassBrush = when {
        containerColor != null ->
            Brush.verticalGradient(listOf(containerColor.copy(alpha = 0.92f), containerColor.copy(alpha = 0.78f)))
        premiumSheen ->
            Brush.linearGradient(
                listOf(Color(0xF0212E6B), Color(0xE63A1F6C))
            )
        highlighted ->
            Brush.verticalGradient(
                listOf(
                    palette.elevatedSurface.copy(alpha = 0.88f),
                    palette.glassBottom
                )
            )
        else ->
            Brush.linearGradient(listOf(Color(0xB81A2654), Color(0xD10B112B)))
    }

    val borderBrush = if (highlighted || premiumSheen) {
        Brush.linearGradient(listOf(Color(0x994C7DFF), Color(0x8C7C3AED)))
    } else {
        Brush.linearGradient(
            listOf(
                Color(0x8C60A5FA),
                Color(0x407C3AED),
                Color(0x261E293B)
            )
        )
    }

    val glowColor = if (highlighted) PurpleAccent else BlueAccent
    val glowModifier = Modifier.shadow(
        elevation = if (highlighted) 14.dp else 8.dp,
        shape = shape,
        clip = false,
        ambientColor = glowColor.copy(alpha = 0.55f),
        spotColor = glowColor.copy(alpha = 0.55f)
    )

    val innerContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(glassBrush)
                .background(
                    Brush.radialGradient(
                        colors = listOf(glowColor.copy(alpha = if (highlighted) 0.20f else 0.10f), Color.Transparent),
                        center = Offset(0f, 0f),
                        radius = 700f
                    )
                )
                .padding(contentPadding),
            content = content
        )
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().then(glowModifier),
            color = Color.Transparent,
            shape = shape,
            border = BorderStroke(1.dp, borderBrush)
        ) {
            innerContent()
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth().then(glowModifier),
            color = Color.Transparent,
            shape = shape,
            border = BorderStroke(1.dp, borderBrush)
        ) {
            innerContent()
        }
    }
}

@Composable
fun NextGenIconBadge(
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp
) {
    val badgeShape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 6.dp,
                shape = badgeShape,
                clip = false,
                ambientColor = accentColor.copy(alpha = 0.70f),
                spotColor = accentColor.copy(alpha = 0.70f)
            )
            .clip(badgeShape)
            .background(
                Brush.radialGradient(
                    listOf(
                        accentColor.copy(alpha = 0.34f),
                        accentColor.copy(alpha = 0.10f)
                    )
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(accentColor.copy(alpha = 0.75f), accentColor.copy(alpha = 0.20f))),
                badgeShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun NextGenGlassTile(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val palette = LocalInspectorPalette.current
    val shape = RoundedCornerShape(18.dp)
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 76.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        color = Color.Transparent,
        shape = shape,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(accentColor.copy(alpha = 0.36f), palette.glassBorderEnd))
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(palette.glassTop, palette.glassBottom)))
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            NextGenIconBadge(
                icon = icon,
                accentColor = accentColor,
                size = 36.dp,
                iconSize = 18.dp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun GlassMetricColumnCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextPrimary,
    monospace: Boolean = false
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = if (monospace) {
                MonoTextStyle.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            } else {
                MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            },
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accentColor: Color = CyanAccent
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NextGenIconBadge(
            icon = icon,
            accentColor = accentColor,
            size = 36.dp,
            iconSize = 18.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    leadingCheck: Boolean = false
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingCheck) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(color),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color(0xFF06150E),
                    modifier = Modifier.size(11.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Large status badge from the mockup: check circle + coloured title + muted subtitle. */
@Composable
fun HeroStatusPill(
    title: String,
    subtitle: String,
    color: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    leadingCheck: Boolean = true
) {
    val pillShape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .shadow(
                elevation = 12.dp,
                shape = pillShape,
                clip = false,
                ambientColor = color.copy(alpha = 0.6f),
                spotColor = color.copy(alpha = 0.6f)
            )
            .clip(pillShape)
            .background(
                Brush.horizontalGradient(
                    listOf(containerColor, containerColor.copy(alpha = 0.72f))
                )
            )
            .border(1.dp, color.copy(alpha = 0.55f), pillShape)
            .heightIn(min = 50.dp)
            .padding(start = 6.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center
        ) {
            if (leadingCheck) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF06150E))
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                color = color,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = color.copy(alpha = 0.86f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ConnectionStatusBadge(
    state: ConnectionState,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val (bg, fg) = when (state) {
        ConnectionState.CONNECTED -> StatusSuccessContainer to StatusSuccess
        ConnectionState.PROBING -> CyanMuted to CyanAccent
        ConnectionState.PARTIAL -> StatusWarningContainer to StatusWarning
        ConnectionState.UNREACHABLE -> StatusErrorContainer to StatusError
        ConnectionState.IDLE -> palette.secondarySurface to TextSecondary
    }
    StatusPill(
        text = state.labelRu,
        color = fg,
        containerColor = bg,
        leadingCheck = state == ConnectionState.CONNECTED,
        modifier = modifier
    )
}

@Composable
fun AuthStatusBadge(
    state: AuthSessionState,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val (bg, fg) = when (state) {
        AuthSessionState.AUTHENTICATED -> StatusSuccessContainer to StatusSuccess
        AuthSessionState.AUTHENTICATING -> CyanMuted to CyanAccent
        AuthSessionState.EXPIRED -> StatusWarningContainer to StatusWarning
        AuthSessionState.ERROR -> StatusErrorContainer to StatusError
        AuthSessionState.LOGGED_OUT -> palette.secondarySurface to TextSecondary
    }
    StatusPill(
        text = state.labelRu,
        color = fg,
        containerColor = bg,
        leadingCheck = state == AuthSessionState.AUTHENTICATED,
        modifier = modifier
    )
}

@Composable
fun ApiStatusBadge(
    status: ApiAvailabilityStatus,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val (bg, fg) = when (status) {
        ApiAvailabilityStatus.AVAILABLE -> StatusSuccessContainer to StatusSuccess
        ApiAvailabilityStatus.AUTH_REQUIRED -> StatusWarningContainer to StatusWarning
        ApiAvailabilityStatus.REDIRECT_307 -> StatusWarningContainer to StatusWarning
        ApiAvailabilityStatus.NOT_FOUND -> palette.secondarySurface to TextTertiary
        ApiAvailabilityStatus.FORBIDDEN -> StatusErrorContainer to StatusError
        ApiAvailabilityStatus.ERROR -> StatusErrorContainer to StatusError
        ApiAvailabilityStatus.NOT_CHECKED -> BlueMuted to TextSecondary
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = status.labelRu,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ProvenanceBadge(
    provenance: ProvenanceTag,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val (bg, fg) = when (provenance) {
        ProvenanceTag.CONFIRMED_IN_DEX -> CyanMuted to CyanAccent
        ProvenanceTag.CONFIRMED_ON_ROUTER -> StatusSuccessContainer to StatusSuccess
        ProvenanceTag.HYPOTHESIS -> StatusWarningContainer to StatusWarning
        ProvenanceTag.NOT_ESTABLISHED -> palette.secondarySurface to TextTertiary
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = provenance.codeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ConfidenceBadge(
    confidence: ConfidenceStatus,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val (bg, fg) = when (confidence) {
        ConfidenceStatus.CONFIRMED -> StatusSuccessContainer to StatusSuccess
        ConfidenceStatus.INDIRECT -> CyanMuted to CyanAccent
        ConfidenceStatus.UNKNOWN -> palette.secondarySurface to TextSecondary
        ConfidenceStatus.UNAVAILABLE -> StatusWarningContainer to StatusWarning
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = confidence.labelRu,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun DiagnosticCheckRow(
    label: String,
    resultText: String,
    state: CheckIndicatorState,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val (circleBg, iconTint, iconVec) = when (state) {
        CheckIndicatorState.PASS -> Triple(StatusSuccess, Color(0xFF06150E), Icons.Filled.Check)
        CheckIndicatorState.WARN -> Triple(StatusWarning, Color(0xFF1F1403), Icons.Filled.PriorityHigh)
        CheckIndicatorState.FAIL -> Triple(StatusError, Color(0xFF1E050A), Icons.Filled.Close)
        CheckIndicatorState.NEUTRAL -> Triple(palette.secondarySurface, TextSecondary, Icons.Filled.PriorityHigh)
    }
    val valueColor = when (state) {
        CheckIndicatorState.PASS -> TextPrimary
        CheckIndicatorState.WARN -> StatusWarning
        CheckIndicatorState.FAIL -> StatusError
        CheckIndicatorState.NEUTRAL -> TextSecondary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(circleBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconVec,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = resultText,
            style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor
        )
    }
}

@Composable
fun KeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    monospaceValue: Boolean = false,
    valueColor: Color = TextPrimary,
    onCopy: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.weight(0.44f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = if (monospaceValue) MonoTextStyle else MaterialTheme.typography.bodyMedium,
            color = valueColor,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.56f)
        )
        if (onCopy != null) {
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Копировать $label",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun CompactMetricPairRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String,
    modifier: Modifier = Modifier,
    leftColor: Color = TextPrimary,
    rightColor: Color = TextPrimary
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CompactMetricBox(
            label = leftLabel,
            value = leftValue,
            valueColor = leftColor,
            modifier = Modifier.weight(1f)
        )
        CompactMetricBox(
            label = rightLabel,
            value = rightValue,
            valueColor = rightColor,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun CompactMetricBox(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    Column(
        modifier = modifier
            .clip(TileShape)
            .background(palette.secondarySurface.copy(alpha = 0.72f))
            .border(
                1.dp,
                Brush.linearGradient(listOf(palette.glassBorderStart.copy(alpha = 0.45f), palette.borderSubtle)),
                TileShape
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun DiagnosticStepRow(
    step: DiagnosticStepResult,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val (bg, fg) = when (step.status) {
        DiagnosticStepStatus.PASS -> StatusSuccessContainer to StatusSuccess
        DiagnosticStepStatus.WARN -> StatusWarningContainer to StatusWarning
        DiagnosticStepStatus.FAIL -> StatusErrorContainer to StatusError
        DiagnosticStepStatus.SKIPPED -> palette.secondarySurface to TextTertiary
        DiagnosticStepStatus.PENDING -> BlueMuted to TextSecondary
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(TileShape)
            .background(palette.secondarySurface.copy(alpha = 0.65f))
            .border(1.dp, fg.copy(alpha = 0.25f), TileShape)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(bg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = step.stepNumber.toString(),
                        style = MonoTextStyle.copy(fontWeight = FontWeight.Bold),
                        color = fg
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .border(1.dp, fg.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = buildString {
                        append(step.status.labelRu)
                        step.httpCode?.let { append(" • $it") }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    maxLines = 1
                )
            }
        }

        if (step.category != DiagnosticFailureCategory.NONE) {
            Text(
                text = "Категория: ${step.category.labelRu}",
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
        Text(
            text = step.detail,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        if (!step.redirectLocation.isNullOrBlank()) {
            Text(
                text = "Location: ${step.redirectLocation}",
                style = MonoTextStyle,
                color = StatusWarning
            )
        }
        step.provenance?.let { prov ->
            ProvenanceBadge(provenance = prov)
        }
    }
}
