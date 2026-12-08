package com.huawei.routerinspector.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary

/**
 * "Signal Deck" design language.
 *
 * A single visual grammar for every screen: panels with a bright left rail, oversized numeric
 * readouts, mono labels in uppercase, dotted separators and one accent per status. Only real
 * telemetry is rendered — every null value is shown as an explicit "—" / "нет данных" label.
 */

val PanelShape = RoundedCornerShape(16.dp)
val TileShape = RoundedCornerShape(14.dp)
val InspectorCardPadding = 16.dp
val InspectorCardSpacing = 12.dp
val SettingsRowHeight = 52.dp

enum class Tone { NEUTRAL, INFO, SUCCESS, WARNING, ERROR, MUTED }

fun toneColor(tone: Tone): Color = when (tone) {
    Tone.SUCCESS -> StatusSuccess
    Tone.WARNING -> StatusWarning
    Tone.ERROR -> StatusError
    Tone.INFO -> CyanAccent
    Tone.NEUTRAL -> BlueAccent
    Tone.MUTED -> TextTertiary
}

/** Screen header: mono eyebrow, big title, optional subtitle and trailing actions. */
@Composable
fun ScreenHeader(
    eyebrow: String,
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val palette = LocalInspectorPalette.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(2.dp)
                    .background(Brush.horizontalGradient(listOf(BlueAccent, CyanAccent)))
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = eyebrow,
                color = CyanAccent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.weight(1f))
            trailing?.invoke()
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 27.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(palette.borderSubtle, palette.borderSubtle.copy(alpha = 0.15f))
                    )
                )
        )
    }
}

/** Primary surface: dark glass with a luminous left rail. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    tone: Tone = Tone.INFO,
    contentPadding: Int = 18,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalInspectorPalette.current
    val accent = toneColor(tone)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(PanelShape)
            .background(
                Brush.verticalGradient(
                    listOf(palette.glassTop, palette.glassBottom)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.34f), palette.borderSubtle.copy(alpha = 0.35f))
                ),
                shape = PanelShape
            )
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.05f))))
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = contentPadding.dp, vertical = contentPadding.dp),
            content = content
        )
    }
}

@Composable
fun SectionTitle(text: String, index: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (index != null) {
            Text(
                text = index,
                color = CyanAccent,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

@Composable
fun MonoLabel(text: String, color: Color = TextTertiary, size: Int = 10) {
    Text(
        text = text.uppercase(),
        color = color,
        fontSize = size.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        fontFamily = FontFamily.Monospace,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Oversized numeric readout used by the KPI grid. */
@Composable
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    accent: Color = CyanAccent,
    available: Boolean = true
) {
    val palette = LocalInspectorPalette.current
    Column(
        modifier = modifier
            .clip(TileShape)
            .background(palette.cardSurface.copy(alpha = 0.72f))
            .border(1.dp, palette.borderSubtle.copy(alpha = 0.55f), TileShape)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (available) accent else TextTertiary)
            )
            Spacer(Modifier.width(7.dp))
            MonoLabel(label)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            color = if (available) TextPrimary else TextTertiary,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!hint.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = hint,
                color = TextTertiary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun Chip(text: String, tone: Tone = Tone.NEUTRAL, solid: Boolean = false) {
    val accent = toneColor(tone)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (solid) accent.copy(alpha = 0.18f) else Color.Transparent)
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** Label/value row with a dotted leader, copy support and honest "нет данных" fallback. */
@Composable
fun DataRow(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    onCopy: (() -> Unit)? = null
) {
    val hasValue = !value.isNullOrBlank()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .let { if (onCopy != null && hasValue) it.clickable { onCopy() } else it }
            .padding(vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = TextSecondary,
                fontSize = 12.5.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = value?.takeIf { it.isNotBlank() } ?: "—",
                color = if (hasValue) TextPrimary else TextTertiary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = if (mono || hasValue) FontFamily.Monospace else FontFamily.Default,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.6f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End
            )
        }
    }
}

@Composable
fun DottedDivider(color: Color = LocalInspectorPalette.current.borderSubtle) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(color.copy(alpha = 0.0f), color.copy(alpha = 0.6f), color.copy(alpha = 0.0f))
                )
            )
    )
}

/** Inline status/notice block with a tone-coloured rail. */
@Composable
fun Notice(
    title: String,
    message: String?,
    tone: Tone = Tone.INFO,
    modifier: Modifier = Modifier
) {
    val accent = toneColor(tone)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.08f))
            .border(1.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (!message.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(message, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
}

/** Two-option segmented switch used for Mobile / Wi-Fi. */
@Composable
fun SegmentedTabs(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    tags: List<String?> = emptyList(),
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.cardSurface.copy(alpha = 0.6f))
            .border(1.dp, palette.borderSubtle.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) {
                            Brush.horizontalGradient(listOf(BlueAccent.copy(alpha = 0.38f), CyanAccent.copy(alpha = 0.22f)))
                        } else {
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .let { base -> tags.getOrNull(index)?.let { base.testTag(it) } ?: base }
                    .clickable { onSelect(index) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) TextPrimary else TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

/** Small labelled square action used in quick-action rows. */
@Composable
fun QuickTile(
    label: String,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.INFO
) {
    val palette = LocalInspectorPalette.current
    val accent = toneColor(tone)
    Column(
        modifier = modifier
            .clip(TileShape)
            .background(palette.secondarySurface.copy(alpha = 0.55f))
            .border(1.dp, palette.borderSubtle.copy(alpha = 0.5f), TileShape)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.16f))
                .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.height(10.dp))
        Text(label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(caption, color = TextTertiary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Large numeric hero used for signal / traffic. */
@Composable
fun HeroReadout(
    value: String,
    unit: String?,
    caption: String,
    tone: Tone = Tone.INFO,
    modifier: Modifier = Modifier
) {
    val accent = toneColor(tone)
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = TextPrimary,
                fontSize = 40.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1).sp
            )
            if (!unit.isNullOrBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = unit,
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(caption, color = TextSecondary, fontSize = 12.sp)
    }
}

fun statusTone(available: Boolean?, warning: Boolean = false): Tone = when {
    available == true && !warning -> Tone.SUCCESS
    available == true && warning -> Tone.WARNING
    available == null -> Tone.MUTED
    else -> Tone.ERROR
}

@Composable
fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    title: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(SettingsRowHeight)
            .let { base -> if (onClick != null) base.clickable(onClick = onClick) else base }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(
                text = value,
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
        trailing?.invoke()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.borderSubtle.copy(alpha = 0.4f))
    )
}
