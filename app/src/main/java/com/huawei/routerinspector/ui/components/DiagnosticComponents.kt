package com.huawei.routerinspector.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConfidenceStatus
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticFailureCategory
import com.huawei.routerinspector.models.DiagnosticStepResult
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.CyanMuted
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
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
fun InspectorCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalInspectorPalette.current
    val shape = RoundedCornerShape(18.dp)
    val baseColor = containerColor ?: palette.cardSurface
    val bg = if (highlighted) palette.elevatedSurface.copy(alpha = 0.82f) else baseColor
    val borderColor = if (highlighted) CyanAccent.copy(alpha = 0.35f) else palette.borderSubtle

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            color = bg,
            shape = shape,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = if (highlighted) 2.dp else 0.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = bg,
            shape = shape,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = if (highlighted) 2.dp else 0.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val palette = LocalInspectorPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.secondarySurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CyanAccent,
                modifier = Modifier.size(18.dp)
            )
        }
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
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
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
            .clip(RoundedCornerShape(14.dp))
            .background(palette.secondarySurface)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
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
            .clip(RoundedCornerShape(12.dp))
            .background(palette.secondarySurface)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
            .padding(10.dp),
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
