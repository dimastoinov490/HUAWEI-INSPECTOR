package com.huawei.routerinspector.ui.network

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.SignalBarsIndicator
import com.huawei.routerinspector.ui.components.SignalEqualizer
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.DataRow
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.MetricTile
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.PrimaryCta
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.SettingsRow
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.design.toneColor
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import kotlin.math.roundToInt

@Composable
fun NetworkScreen(
    snapshot: DiagnosticSnapshot,
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    actionInProgress: Boolean = false,
    onSetMobileDataEnabled: (Boolean) -> Unit = {},
    onSetNetworkMode: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val mobile = snapshot.mobileNetwork
    val signal = snapshot.radioSignal
    val monitoring = snapshot.monitoringStatus
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED

    val bars = mobile.signalBars ?: signal.signalLevelText?.substringBefore(" ")?.toIntOrNull()
    val maxBars = mobile.maxSignalBars ?: 5
    val hasSignal = signal.available || mobile.signalBars != null
    val signalAccent = when {
        !hasSignal -> TextTertiary
        (bars ?: 0) >= 4 -> StatusSuccess
        (bars ?: 0) >= 3 -> CyanAccent
        (bars ?: 0) >= 2 -> StatusWarning
        else -> com.huawei.routerinspector.ui.theme.StatusError
    }
    val rsrpValue = signal.rsrpDbm?.let { "$it dBm" } ?: signal.rsrpRaw ?: "—"
    var showPlmnDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(
                eyebrow = "Сеть",
                title = mobile.operatorName ?: "Мобильная сеть",
                subtitle = listOfNotNull(mobile.networkType, mobile.connectionStatus).joinToString(" · ")
                    .ifBlank { "Данные мобильной сети ещё не получены" }
            )
        }

        // Hero: circular signal ring on the left, network identity on the right.
        item {
            Panel(tone = if (hasSignal) Tone.SUCCESS else Tone.MUTED) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SignalRing(
                        activeBars = bars?.coerceIn(0, maxBars) ?: 0,
                        totalBars = maxBars,
                        networkType = mobile.networkType,
                        accent = signalAccent,
                        hasData = hasSignal
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mobile.networkType ?: "—",
                            color = TextPrimary,
                            fontSize = 22.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = mobile.operatorName ?: "Оператор не определён",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(signalAccent, CircleShape)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = mobile.connectionStatus
                                    ?: mobile.registrationState
                                    ?: "Статус не получен",
                                color = signalAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2
                            )
                        }
                        if (mobile.sysMode != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Режим: ${mobile.sysMode}",
                                color = TextTertiary,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // Signal level: big readout plus a six-bar gradient equalizer.
        item {
            Panel(tone = Tone.INFO) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Уровень сигнала", color = TextSecondary, fontSize = 12.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = rsrpValue,
                                color = TextPrimary,
                                fontSize = 28.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.8).sp
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when {
                                signal.rsrqDb != null || signal.rsrqRaw != null ->
                                    "RSRQ ${signal.rsrqDb?.let { "$it dB" } ?: signal.rsrqRaw}"
                                bars != null -> "$bars из $maxBars полос"
                                else -> signal.unavailableReason ?: "Данные сигнала недоступны"
                            },
                            color = TextTertiary,
                            fontSize = 11.sp,
                            maxLines = 2
                        )
                    }
                    val equalizerBars = bars?.let { (it.toFloat() / maxBars * 6f).roundToInt() }
                        ?: if (hasSignal) 4 else 0
                    SignalEqualizer(
                        activeBars = equalizerBars.coerceIn(0, 6),
                        totalBars = 6,
                        barWidth = 8.dp,
                        maxHeight = 46.dp,
                        spacing = 5.dp
                    )
                }
                if (!signal.available && !isAuthenticated) {
                    Spacer(Modifier.height(10.dp))
                    Notice(
                        title = "Требуется вход",
                        message = "RSRP, RSRQ и SINR отдаются только авторизованной сессии.",
                        tone = Tone.INFO
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Тип сети",
                    value = mobile.networkType ?: "—",
                    hint = mobile.serviceDomain,
                    available = mobile.networkType != null,
                    accent = CyanAccent,
                    icon = Icons.Filled.SignalCellularAlt,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Оператор",
                    value = mobile.operatorName ?: "—",
                    hint = listOfNotNull(mobile.mcc, mobile.mnc).joinToString("/").ifBlank { null },
                    available = mobile.operatorName != null,
                    accent = toneColor(Tone.INFO),
                    icon = Icons.Filled.SimCard,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SectionTitle(text = "Параметры сети", index = "01")
            Panel(tone = Tone.INFO) {
                DataRow("RSRP", signal.rsrpRaw ?: signal.rsrpDbm?.let { "$it dBm" })
                DottedDivider()
                DataRow("RSRQ", signal.rsrqRaw ?: signal.rsrqDb?.let { "$it dB" })
                DottedDivider()
                DataRow("SINR", signal.sinrRaw ?: signal.sinrDb?.let { "$it dB" })
                DottedDivider()
                DataRow("Cell ID / PCI", listOfNotNull(signal.cellId, signal.pci).joinToString(" · ").ifBlank { null })
                DottedDivider()
                DataRow("Band / канал", listOfNotNull(signal.lteBand, signal.channelNumber, signal.bandwidth).joinToString(" · ").ifBlank { null })
                DottedDivider()
                DataRow("Регистрация", mobile.registrationState)
                DottedDivider()
                DataRow("Роуминг", mobile.roamingStatus)
                if (!signal.available) {
                    Spacer(Modifier.height(10.dp))
                    Notice(
                        title = "Чего нет — того нет",
                        message = signal.unavailableReason
                            ?: "Прошивка не вернула RSRP/RSRQ/SINR. Эти поля не рассчитываются приложением.",
                        tone = Tone.WARNING
                    )
                }
            }
        }

        item {
            SectionTitle(text = "Управление", index = "02")
            Panel(tone = Tone.INFO) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Мобильные данные", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = mobile.mobileDataSwitch == true,
                        onCheckedChange = onSetMobileDataEnabled,
                        enabled = !actionInProgress && isAuthenticated,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = BlueAccent,
                            checkedThumbColor = TextPrimary
                        )
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Режим сети", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                val modeOptions = listOf(
                    "00" to "Авто (00)",
                    "03" to "Только 4G (03)",
                    "02" to "Только 3G (02)",
                    "01" to "Только 2G (01)"
                ).filter { mobile.accessList.isEmpty() || mobile.accessList.contains(it.first) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    modeOptions.forEach { (code, label) ->
                        FilterChip(
                            selected = false,
                            onClick = { onSetNetworkMode(code) },
                            label = { Text(label, fontSize = 11.sp) },
                            enabled = !actionInProgress && isAuthenticated
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                DottedDivider()
                SettingsRow(
                    icon = Icons.Filled.SimCard,
                    title = "Состояние PIN",
                    value = listOfNotNull(mobile.simLockStatus, mobile.pinStatus)
                        .joinToString(" · ").ifBlank { "—" },
                    tone = Tone.WARNING,
                    showDivider = false
                )
            }
        }

        item {
            PrimaryCta(
                label = "Список PLMN",
                onClick = { showPlmnDialog = true }
            )
        }

        item {
            SectionTitle(text = "Регистрация и SIM", index = "03")
            Panel(tone = Tone.NEUTRAL) {
                DataRow("Состояние", mobile.connectionStatus)
                DottedDivider()
                DataRow("Домен сервиса", mobile.serviceDomain)
                DottedDivider()
                DataRow("Режим сети", mobile.networkMode)
                DottedDivider()
                DataRow("SIM", mobile.simStatus)
                DottedDivider()
                DataRow("Оператор", mobile.operatorName)
                DottedDivider()
                DataRow("MCC / MNC", listOfNotNull(mobile.mcc, mobile.mnc).joinToString(" / ").ifBlank { null })
            }
        }

        item {
            SectionTitle(text = "Профили APN", index = "04")
            Panel(tone = Tone.NEUTRAL) {
                if (mobile.apnProfiles.isEmpty()) {
                    Text("Профили не получены", color = TextTertiary, fontSize = 12.sp)
                } else {
                    mobile.apnProfiles.forEachIndexed { index, profile ->
                        Text(profile, color = TextPrimary, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace)
                        if (index != mobile.apnProfiles.lastIndex) Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }

        item {
            SectionTitle(text = "WAN и DNS", index = "05")
            Panel(tone = Tone.INFO) {
                DataRow("WAN IPv4", mobile.wanIpAddress, mono = true)
                DottedDivider()
                DataRow("WAN IPv6", mobile.wanIpv6Address, mono = true)
                DottedDivider()
                DataRow("Шлюз", mobile.defaultGateway, mono = true)
                DottedDivider()
                DataRow(
                    "DNS",
                    mobile.dnsServers ?: listOfNotNull(mobile.primaryDns, mobile.secondaryDns)
                        .joinToString(", ").ifBlank { null },
                    mono = true
                )
                DottedDivider()
                DataRow("Тип доступа", mobile.wanAccessType)
            }
        }

        item {
            Panel(tone = Tone.MUTED, contentPadding = 14) {
                Text(
                    text = "Источники: " + mobile.sourceNotes.joinToString(", ").ifBlank { "—" },
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 15.sp
                )
                if (monitoring.available) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "monitoring/status: signalIcon=${monitoring.signalIcon ?: "—"}, " +
                            "signalStrength=${monitoring.signalStrength ?: "—"}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }

    if (showPlmnDialog) {
        AlertDialog(
            onDismissRequest = { showPlmnDialog = false },
            title = { Text("Список PLMN") },
            text = {
                Column {
                    DataRow("Оператор", mobile.operatorName)
                    DottedDivider()
                    DataRow("MCC", mobile.mcc, mono = true)
                    DottedDivider()
                    DataRow("MNC", mobile.mnc, mono = true)
                    DottedDivider()
                    DataRow("Регистрация", mobile.registrationState)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Полный список PLMN эта прошивка не публикует. Показаны только " +
                            "фактические данные текущей регистрации.",
                        color = TextTertiary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlmnDialog = false }) { Text("Закрыть") }
            }
        )
    }
}

/** 112 dp signal ring with a gradient arc, five bars and the network type inside. */
@Composable
private fun SignalRing(
    activeBars: Int,
    totalBars: Int,
    networkType: String?,
    accent: androidx.compose.ui.graphics.Color,
    hasData: Boolean
) {
    val palette = LocalInspectorPalette.current
    val progress = if (totalBars > 0) activeBars.toFloat() / totalBars.toFloat() else 0f
    Box(
        modifier = Modifier.size(112.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2f + 3.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (hasData) CyanAccent.copy(alpha = 0.18f) else palette.secondarySurface.copy(alpha = 0.2f),
                        palette.cardSurface.copy(alpha = 0.9f),
                        androidx.compose.ui.graphics.Color.Transparent
                    ),
                    radius = size.minDimension * 0.52f
                ),
                radius = size.minDimension * 0.52f
            )
            drawArc(
                color = palette.secondarySurface,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (progress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(PurpleAccent, BlueAccent, CyanAccent, accent)
                    ),
                    startAngle = 135f,
                    sweepAngle = 270f * progress.coerceIn(0.06f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SignalBarsIndicator(
                activeBars = activeBars.coerceIn(0, totalBars),
                totalBars = totalBars,
                activeColor = accent,
                inactiveColor = palette.borderSubtle,
                barWidth = 5.dp,
                maxHeight = 24.dp,
                spacing = 3.dp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = networkType ?: "—",
                color = if (hasData) TextPrimary else TextSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
