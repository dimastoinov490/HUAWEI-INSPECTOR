package com.huawei.routerinspector.ui.more

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.data.repository.SmsComposer
import com.huawei.routerinspector.data.repository.SmsMessageItem
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.NextGenIconBadge
import com.huawei.routerinspector.ui.theme.BlueAccent
import com.huawei.routerinspector.ui.theme.BlueMuted
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@Composable
fun SmsScreen(
    snapshot: DiagnosticSnapshot,
    controlState: RouterControlState,
    onLoadSms: (boxType: Int) -> Unit,
    onMarkRead: (index: String) -> Unit,
    onSendSms: (phone: String, content: String, boxType: Int) -> Unit,
    onDeleteSms: (index: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val isAuthenticated = snapshot.sessionInfo.state == AuthSessionState.AUTHENTICATED
    var selectedBoxType by remember { mutableIntStateOf(1) } // 1=Inbox, 2=Outbox
    var showSendDialog by remember { mutableStateOf(false) }
    var smsToDelete by remember { mutableStateOf<SmsMessageItem?>(null) }
    var selectedSmsDetail by remember { mutableStateOf<SmsMessageItem?>(null) }

    BackHandler { onBack() }

    LaunchedEffect(isAuthenticated, selectedBoxType) {
        if (isAuthenticated) onLoadSms(selectedBoxType)
    }

    if (showSendDialog) {
        var phone by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        val phoneError = SmsComposer.phoneError(phone).takeIf { phone.isNotBlank() }
        val messageError = SmsComposer.messageError(body).takeIf { body.isNotBlank() }
        AlertDialog(
            onDismissRequest = { showSendDialog = false },
            containerColor = palette.cardSurface,
            title = {
                Text(
                    text = "Новое SMS",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Номер получателя") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_send_phone_input")
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Текст сообщения") },
                        minLines = 3,
                        maxLines = 5,
                        isError = messageError != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_send_body_input")
                    )
                    if (messageError != null) {
                        Text(
                            text = messageError,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusError,
                            modifier = Modifier.testTag("sms_send_body_error")
                        )
                    } else if (body.isNotEmpty()) {
                        Text(
                            text = SmsComposer.summary(body),
                            style = MonoTextStyle,
                            color = TextSecondary,
                            modifier = Modifier.testTag("sms_send_counter")
                        )
                    }
                    Text(
                        text = "Латиница — 160 символов на SMS, кириллица — 70 символов на SMS.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendSms(phone.trim(), body.trim(), selectedBoxType)
                        showSendDialog = false
                    },
                    enabled = phoneError == null && messageError == null && !controlState.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BlueAccent, contentColor = TextPrimary),
                    modifier = Modifier.testTag("sms_send_confirm_button")
                ) {
                    Text("Отправить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSendDialog = false }) {
                    Text("Отмена", color = CyanAccent)
                }
            },
            modifier = Modifier.testTag("sms_send_dialog")
        )
    }

    smsToDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { smsToDelete = null },
            containerColor = palette.cardSurface,
            title = {
                Text(
                    text = "Удалить SMS?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Сообщение от ${item.phone} будет удалено из памяти SIM/роутера без возможности восстановления.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSms(item.index)
                        smsToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError, contentColor = TextPrimary),
                    modifier = Modifier.testTag("sms_delete_confirm_button")
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = { smsToDelete = null }) {
                    Text("Отмена", color = CyanAccent)
                }
            },
            modifier = Modifier.testTag("sms_delete_confirm_dialog")
        )
    }

    selectedSmsDetail?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedSmsDetail = null },
            containerColor = palette.cardSurface,
            title = {
                Text(
                    text = msg.phone,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = msg.date, style = MonoTextStyle, color = CyanAccent)
                    HorizontalDivider(color = palette.borderSubtle)
                    Text(text = msg.content, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedSmsDetail = null }) {
                    Text("Закрыть", color = CyanAccent)
                }
            },
            modifier = Modifier.testTag("sms_detail_dialog")
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            if (isAuthenticated) {
                FloatingActionButton(
                    onClick = { showSendDialog = true },
                    containerColor = BlueAccent,
                    contentColor = TextPrimary,
                    modifier = Modifier.testTag("sms_compose_fab")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить SMS")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("sms_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(CardSpacing)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sms_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = TextPrimary)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "SMS-сообщения",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = "Память SIM и роутера Huawei",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isAuthenticated) {
                            IconButton(
                                onClick = { onLoadSms(selectedBoxType) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("sms_refresh_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Обновить SMS", tint = CyanAccent)
                            }
                        }
                        NextGenIconBadge(icon = Icons.Filled.Email, accentColor = CyanAccent, size = 42.dp, iconSize = 22.dp)
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedBoxType == 1,
                        onClick = { selectedBoxType = 1 },
                        label = { Text("Входящие") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BlueMuted,
                            selectedLabelColor = CyanAccent
                        ),
                        modifier = Modifier.testTag("sms_box_inbox")
                    )
                    FilterChip(
                        selected = selectedBoxType == 2,
                        onClick = { selectedBoxType = 2 },
                        label = { Text("Исходящие") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BlueMuted,
                            selectedLabelColor = CyanAccent
                        ),
                        modifier = Modifier.testTag("sms_box_outbox")
                    )
                }
            }

            when {
                !isAuthenticated -> {
                    item {
                        InspectorCard {
                            Text(
                                text = "Выполните вход администратора для чтения и отправки SMS с роутера.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
                controlState.isLoadingSms -> {
                    item {
                        InspectorCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = CyanAccent)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Загрузка SMS…", color = TextSecondary)
                            }
                        }
                    }
                }
                controlState.smsMessages.isEmpty() -> {
                    item {
                        InspectorCard {
                            Text(
                                text = controlState.smsFetchMessage ?: "Сообщений в этой папке нет",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
                else -> {
                    items(controlState.smsMessages, key = { "${it.boxType}_${it.index}" }) { msg ->
                        InspectorCard(highlighted = msg.unread) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        selectedSmsDetail = msg
                                        if (msg.unread) onMarkRead(msg.index)
                                    }
                                    .testTag("sms_item_${msg.index}"),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = msg.phone,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = if (msg.unread) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (msg.unread) CyanAccent else TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (msg.unread) {
                                            IconButton(
                                                onClick = { onMarkRead(msg.index) },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.MarkEmailRead,
                                                    contentDescription = "Отметить прочитанным",
                                                    tint = CyanAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { smsToDelete = msg },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("sms_delete_button_${msg.index}")
                                        ) {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = "Удалить SMS",
                                                tint = StatusError,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = msg.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (msg.date.isNotBlank()) {
                                    Text(
                                        text = msg.date,
                                        style = MonoTextStyle,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
