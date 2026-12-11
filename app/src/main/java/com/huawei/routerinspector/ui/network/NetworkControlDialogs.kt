package com.huawei.routerinspector.ui.network

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimPinDialog(
    isAuthenticated: Boolean,
    controlState: RouterControlState,
    onOperatePin: (operateType: Int, pin: String?, newPin: String?, puk: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    var operateType by remember { mutableStateOf(0) }
    var pin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var puk by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val actions = listOf(
        0 to "Проверить PIN",
        2 to "Вкл. запрос PIN",
        3 to "Выкл. запрос PIN",
        4 to "Разблокировать по PUK"
    )
    val needsPuk = operateType == 4
    val pinValid = pin.length in 4..8 && pin.all { it.isDigit() }
    val valid = when {
        needsPuk -> puk.length in 8..16 && newPin.length in 4..8
        operateType == 2 || operateType == 3 -> pinValid
        else -> pinValid
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        title = {
            Text(
                text = "PIN-код SIM",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isAuthenticated) {
                    Text(
                        text = "Выполните вход администратора для управления PIN-кодом.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    controlState.pinStatus?.let { status ->
                        Text(
                            text = buildString {
                                append("Запрос PIN: ")
                                append(
                                    when (status.pinEnabled) {
                                        true -> "включён"
                                        false -> "выключен"
                                        null -> "—"
                                    }
                                )
                                status.remainingAttempts?.let { append(" • попыток: $it") }
                                if (status.pukRequired) append(" • нужен PUK")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        actions.forEach { (code, label) ->
                            FilterChip(
                                selected = operateType == code,
                                enabled = !controlState.isBusy,
                                onClick = {
                                    operateType = code
                                    error = null
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BlueMuted,
                                    selectedLabelColor = CyanAccent
                                ),
                                modifier = Modifier.testTag("sim_pin_action_$code")
                            )
                        }
                    }
                    if (needsPuk) {
                        OutlinedTextField(
                            value = puk,
                            onValueChange = { puk = it.filter { c -> c.isDigit() } },
                            label = { Text("PUK-код") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sim_pin_puk_input")
                        )
                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { newPin = it.filter { c -> c.isDigit() } },
                            label = { Text("Новый PIN (4–8 цифр)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sim_pin_new_input")
                        )
                    } else {
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it.filter { c -> c.isDigit() } },
                            label = { Text("PIN-код (4–8 цифр)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sim_pin_input")
                        )
                    }
                    error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = StatusError)
                    }
                }
            }
        },
        confirmButton = {
            if (isAuthenticated) {
                Button(
                    onClick = {
                        if (!valid) {
                            error = "Проверьте формат PIN/PUK"
                            return@Button
                        }
                        val sentPin = if (needsPuk) null else pin
                        val sentNewPin = if (needsPuk) newPin else null
                        val sentPuk = if (needsPuk) puk else null
                        onOperatePin(operateType, sentPin, sentNewPin, sentPuk)
                        onDismiss()
                    },
                    enabled = !controlState.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                    modifier = Modifier.testTag("sim_pin_submit_button")
                ) {
                    Text("Отправить")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = CyanAccent)
            }
        },
        modifier = Modifier.testTag("sim_pin_dialog")
    )
}

@Composable
fun ApnProfilesDialog(
    isAuthenticated: Boolean,
    controlState: RouterControlState,
    onSelectProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        title = {
            Text(
                text = "Профили APN",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    !isAuthenticated -> {
                        Text(
                            text = "Выполните вход администратора для просмотра и переключения профилей APN.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    controlState.isBusy && controlState.apnProfiles.isEmpty() -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = CyanAccent
                            )
                            Text(
                                text = "Загрузка профилей APN…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                    controlState.apnProfiles.isEmpty() -> {
                        Text(
                            text = controlState.apnFetchMessage ?: "Профили APN не обнаружены",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    else -> {
                        Text(
                            text = "Нажмите на профиль, чтобы сделать его активным:",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        controlState.apnProfiles.forEach { profile ->
                            val canSelect = !profile.isActive && !profile.id.isNullOrBlank() && !controlState.isBusy
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.secondarySurface.copy(alpha = 0.65f))
                                    .border(
                                        1.dp,
                                        if (profile.isActive) StatusSuccess.copy(alpha = 0.55f) else palette.borderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable(enabled = canSelect) {
                                        profile.id?.let(onSelectProfile)
                                    }
                                    .padding(10.dp)
                                    .testTag("apn_profile_item_${profile.id ?: profile.name}"),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary
                                    )
                                    if (profile.isActive) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = StatusSuccess,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Активный",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StatusSuccess
                                            )
                                        }
                                    } else if (!profile.id.isNullOrBlank()) {
                                        Text(
                                            text = "Выбрать",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = CyanAccent
                                        )
                                    }
                                }
                                Text(
                                    text = "APN: ${profile.apn}",
                                    style = MonoTextStyle,
                                    color = CyanAccent
                                )
                                profile.username?.let { u ->
                                    Text(
                                        text = "Пользователь: $u",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = CyanAccent)
            }
        },
        modifier = Modifier.testTag("network_apn_dialog")
    )
}

@Composable
fun PlmnOperatorDialog(
    isAuthenticated: Boolean,
    controlState: RouterControlState,
    onSearchPlmn: () -> Unit,
    onSelectOperator: (manual: Boolean, numeric: String?, rat: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        title = {
            Text(
                text = "Выбор оператора (PLMN)",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isAuthenticated) {
                    Text(
                        text = "Выполните вход администратора для сканирования и ручного выбора оператора.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSearchPlmn,
                            enabled = !controlState.isSearchingPlmn && !controlState.isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("plmn_search_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (controlState.isSearchingPlmn) "Поиск…" else "Искать")
                        }
                        OutlinedButton(
                            onClick = { onSelectOperator(false, null, null) },
                            enabled = !controlState.isSearchingPlmn && !controlState.isBusy,
                            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("plmn_auto_button")
                        ) {
                            Text("Авто", color = CyanAccent)
                        }
                    }

                    if (controlState.isSearchingPlmn) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = CyanAccent
                            )
                            Text(
                                text = "Поиск доступных операторов (до 60 с)…",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    controlState.plmnMessage?.let { msg ->
                        Text(text = msg, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }

                    controlState.plmnList.forEach { op ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.secondarySurface.copy(alpha = 0.68f))
                                .border(
                                    1.dp,
                                    if (op.stateCode == "2") StatusSuccess.copy(alpha = 0.5f) else palette.borderSubtle,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = !controlState.isBusy && !controlState.isSearchingPlmn) {
                                    onSelectOperator(true, op.numeric, op.ratCode)
                                }
                                .padding(10.dp)
                                .testTag("plmn_item_${op.numeric}"),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${op.fullName} (${op.ratLabel})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = op.stateLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (op.stateCode == "2") StatusSuccess else CyanAccent
                                )
                            }
                            Text(
                                text = "PLMN: ${op.numeric} • RAT ${op.ratCode}",
                                style = MonoTextStyle,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = CyanAccent)
            }
        },
        modifier = Modifier.testTag("network_plmn_dialog")
    )
}
