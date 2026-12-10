package com.huawei.routerinspector.ui.firmware

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.firmware.ComparisonStatus
import com.huawei.routerinspector.firmware.CrcStatus
import com.huawei.routerinspector.firmware.FirmwareAnalysisResult
import com.huawei.routerinspector.firmware.FirmwareCheck
import com.huawei.routerinspector.firmware.FirmwareComparisonResult
import com.huawei.routerinspector.firmware.FirmwareHistoryEntry
import com.huawei.routerinspector.firmware.FirmwarePartition
import com.huawei.routerinspector.firmware.FirmwareDeviceContext
import com.huawei.routerinspector.firmware.FirmwareReportExporter
import com.huawei.routerinspector.firmware.FirmwareResearchNotes
import com.huawei.routerinspector.firmware.FirmwareVerdict
import com.huawei.routerinspector.firmware.RecoveryResearch
import com.huawei.routerinspector.firmware.UpdateMechanismResearch
import com.huawei.routerinspector.firmware.UpdateStepStatus
import com.huawei.routerinspector.hilink.ApiEvidenceBook
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.CardSpacing
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.components.KeyValueRow
import com.huawei.routerinspector.ui.components.SectionHeader
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PurpleAccent
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Firmware Manager, research mode.
 *
 * The screen can read a local BIN and describe it. It cannot send a file to the router: the
 * transfer button is disabled on purpose until the package format, the transport and the
 * bootloader checks are confirmed.
 */
@Composable
fun FirmwareManagerScreen(
    snapshot: DiagnosticSnapshot,
    analysis: FirmwareAnalysisResult?,
    isAnalyzing: Boolean,
    history: List<FirmwareHistoryEntry>,
    comparison: FirmwareComparisonResult? = null,
    onAnalyzeDocument: (Uri) -> Unit,
    onCompareDocument: (Uri) -> Unit = {},
    onClearComparison: () -> Unit = {},
    onCancelAnalysis: () -> Unit = {},
    onClearHistory: () -> Unit,
    onOpenBackup: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val context = LocalContext.current
    fun exportReport() {
        val current = analysis ?: return
        val device = FirmwareDeviceContext(
            model = snapshot.deviceInfo.model.value,
            firmwareVersion = snapshot.deviceInfo.firmwareVersion.value,
            webUiVersion = snapshot.deviceInfo.webUiVersion.value
        )
        val report = FirmwareReportExporter.text(current, device, comparison)
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, "Отчёт о прошивке ${current.file.fileName}")
            putExtra(android.content.Intent.EXTRA_TEXT, report)
        }
        context.startActivity(android.content.Intent.createChooser(intent, "Экспорт отчёта"))
    }
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onAnalyzeDocument) }
    val comparisonPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onCompareDocument) }

    BackHandler { onBack() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("firmware_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("firmware_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = CyanAccent
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Менеджер прошивок",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Режим исследования: передача отключена",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeader(
                        title = "Устройство",
                        icon = Icons.Filled.Memory,
                        subtitle = "Данные только для проверки совместимости"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    KeyValueRow("Модель", snapshot.deviceInfo.model.value ?: "не определена")
                    KeyValueRow("Прошивка", snapshot.deviceInfo.firmwareVersion.value ?: "не определена", monospaceValue = true)
                    KeyValueRow("WebUI", snapshot.deviceInfo.webUiVersion.value ?: "не определена", monospaceValue = true)
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                    Text(
                        text = "Эталон — Huawei E5576-322. Проверка идёт по имени файла, полям контейнера " +
                            "и данным роутера.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "Резервные копии и NVRAM",
                        icon = Icons.Filled.Security,
                        subtitle = "Локальный разбор копии конфигурации"
                    )
                    Text(
                        text = "Отдельный раздел читает файл резервной копии WebUI (например nvram.bak): " +
                            "заголовок, строки, энтропию и контрольную сумму. Восстановление отключено.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = onOpenBackup,
                        modifier = Modifier.testTag("firmware_open_backup_button")
                    ) {
                        Text("Открыть резервные копии")
                    }
                }
            }
        }

        item {
            InspectorCard(highlighted = true) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Проверка BIN-файла",
                        icon = Icons.Filled.UploadFile,
                        subtitle = "Файл читается на телефоне и не покидает его"
                    )
                    Text(
                        text = "Выберите файл прошивки. Приложение прочитает заголовок, разделы, CRC и " +
                            "посчитает SHA-256. Размер файла не меняется.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            enabled = !isAnalyzing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanAccent,
                                contentColor = TextPrimary
                            ),
                            modifier = Modifier.testTag("firmware_pick_button")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Выбрать BIN-файл")
                        }
                        if (isAnalyzing) {
                            Spacer(modifier = Modifier.width(14.dp))
                            CircularProgressIndicator(
                                color = CyanAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = onCancelAnalysis,
                                modifier = Modifier.testTag("firmware_cancel_button")
                            ) {
                                Text("Отмена", color = TextSecondary)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { comparisonPicker.launch(arrayOf("*/*")) },
                        enabled = analysis != null && !isAnalyzing,
                        modifier = Modifier.testTag("firmware_compare_button")
                    ) {
                        Text("Сравнить с другим файлом")
                    }
                    Text(
                        text = "Лимит полного разбора: 128 МиБ. Для большего файла считается SHA-256 " +
                            "потоком и читается только заголовок.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        analysis?.let { result ->
            item {
                InspectorCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader(
                            title = "Отчёт о совместимости",
                            icon = Icons.Filled.Security,
                            accentColor = verdictColor(result.verdict),
                            subtitle = result.verdict.label
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        KeyValueRow("Файл", result.file.fileName)
                        KeyValueRow("Размер", formatBytes(result.file.sizeBytes))
                        KeyValueRow("SHA-256", result.file.sha256, monospaceValue = true)
                        KeyValueRow("Статус", result.status.labelRu)
                        KeyValueRow(
                            "Прочитан полностью",
                            if (result.file.analyzedFully) "да" else "только заголовок"
                        )
                        KeyValueRow(
                            "Формат",
                            result.packageInfo?.format?.label ?: "не распознан"
                        )
                        KeyValueRow("Платформа", result.packageInfo?.platform ?: "не найдена", monospaceValue = true)
                        KeyValueRow(
                            "Версия",
                            result.packageInfo?.firmwareVersion ?: "не найдена",
                            monospaceValue = true
                        )
                        KeyValueRow(
                            "Подпись",
                            when {
                                result.packageInfo?.signature?.present == true ->
                                    "блок ${result.packageInfo.signature.sizeBytes} байт, не проверен"
                                else -> "не найдена"
                            }
                        )
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                        Text(
                            text = result.verdictReason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = verdictColor(result.verdict)
                        )
                        result.error?.let { error ->
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusError
                            )
                        }
                        OutlinedButton(
                            onClick = { exportReport() },
                            modifier = Modifier.testTag("firmware_export_report_button")
                        ) {
                            Text("Экспорт отчёта")
                        }
                    }
                }
            }

            item {
                InspectorCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader(
                            title = "Найденные сигнатуры",
                            icon = Icons.Filled.Memory,
                            subtitle = "Совпадение байт не доказывает рабочий компонент"
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (result.signatures.isEmpty()) {
                            Text(
                                text = "Известные сигнатуры не найдены.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        } else {
                            result.signatures.take(20).forEach { hit ->
                                KeyValueRow(
                                    hit.name,
                                    "смещение ${hit.offset}",
                                    monospaceValue = true
                                )
                            }
                            Text(
                                text = "Показано до 20 из ${result.signatures.size}. " +
                                    "Это только найденные байты, не подтверждённая структура.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Проверки",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    InspectorCard(contentPadding = 14.dp) {
                        result.checks.forEachIndexed { index, check ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = palette.borderSubtle.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                            CheckRow(check)
                        }
                    }
                }
            }

            if (!result.warnings.isEmpty()) {
                item {
                    InspectorCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Предупреждения",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = StatusWarning
                            )
                            result.warnings.forEach { warning ->
                                Text(
                                    text = "• $warning",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            val partitions = result.packageInfo?.partitions.orEmpty()
            if (partitions.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Разделы контейнера",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        InspectorCard(contentPadding = 14.dp) {
                            partitions.forEachIndexed { index, partition ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = palette.borderSubtle.copy(alpha = 0.5f),
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                                PartitionRow(partition)
                            }
                        }
                    }
                }
            }
        }

        comparison?.let { compared ->
            item {
                InspectorCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader(
                            title = "Сравнение файлов",
                            icon = Icons.Filled.Memory,
                            subtitle = "Совместимость не доказывается сходством",
                            accentColor = PurpleAccent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        KeyValueRow("Файл A", compared.leftFileName)
                        KeyValueRow("Файл B", compared.rightFileName)
                        Text(
                            text = compared.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        compared.fields.forEach { diff ->
                            KeyValueRow(
                                diff.field,
                                "${diff.left ?: "—"} / ${diff.right ?: "—"} • ${diff.status.labelRu}",
                                valueColor = when (diff.status) {
                                    ComparisonStatus.DIFFERENT -> StatusWarning
                                    else -> TextPrimary
                                }
                            )
                        }
                        if (compared.partitions.isNotEmpty()) {
                            HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                            Text("Разделы", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                            compared.partitions.forEach { diff ->
                                KeyValueRow(
                                    diff.code,
                                    "${diff.leftSize ?: "—"} / ${diff.rightSize ?: "—"} Б • ${diff.status.labelRu}",
                                    valueColor = if (diff.status == ComparisonStatus.DIFFERENT) StatusWarning else TextPrimary
                                )
                            }
                        }
                        compared.warnings.forEach { warning ->
                            Text("• $warning", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        TextButton(
                            onClick = onClearComparison,
                            modifier = Modifier.testTag("firmware_clear_comparison_button")
                        ) {
                            Text("Закрыть сравнение", color = TextSecondary)
                        }
                    }
                }
            }
        }

        analysis?.file?.headHex?.let { head ->
            item {
                InspectorCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader(
                            title = "Hex-заголовок файла",
                            icon = Icons.Filled.Memory,
                            subtitle = "Только чтение. Подписью называется только документированный блок."
                        )
                        Text(
                            text = head,
                            style = MonoTextStyle.copy(fontSize = 10.sp),
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "Штатное обновление: цепочка",
                        icon = Icons.Filled.Security,
                        subtitle = "Жёлтый — не установлено, красный — не поддерживается",
                        accentColor = StatusWarning
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    UpdateMechanismResearch.steps.forEach { step ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${step.number}. ${step.title}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                            Text(
                                text = "${step.status.labelRu} • ${step.status.level.code}",
                                style = MaterialTheme.typography.labelSmall,
                                color = updateStatusColor(step.status)
                            )
                            Text(
                                text = step.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                    Text(
                        text = UpdateMechanismResearch.customFirmwareConclusion,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusWarning
                    )
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "Восстановление",
                        icon = Icons.Filled.Security,
                        accentColor = StatusWarning,
                        subtitle = "Кнопок восстановления нет"
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    RecoveryResearch.options.forEach { option ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = option.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                            Text(
                                text = option.level.code,
                                style = MaterialTheme.typography.labelSmall,
                                color = when (option.level) {
                                    com.huawei.routerinspector.hilink.EvidenceLevel.CONFIRMED_IN_SOURCE -> StatusSuccess
                                    com.huawei.routerinspector.hilink.EvidenceLevel.UNSUPPORTED -> StatusError
                                    else -> StatusWarning
                                }
                            )
                            Text(
                                text = option.detail + (option.needs?.let { " Нужно: $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                    Text(
                        text = RecoveryResearch.conclusion,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusWarning
                    )
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "Передача прошивки",
                        icon = Icons.Filled.Security,
                        accentColor = StatusWarning,
                        subtitle = "Не подключена: способ не подтверждён"
                    )
                    Text(
                        text = FirmwareResearchNotes.onlineUpdateSummary(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = ApiEvidenceBook.firmwareSummary(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("firmware_transfer_disabled_button")
                    ) {
                        Text("Передать роутеру (не подключено)")
                    }
                    Text(
                        text = "Приложение не отправляет POST/PUT и не перезагружает роутер. Прогресс " +
                            "установки не показывается, потому что роутер не даёт подтверждённого прогресса.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "История проверок",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        TextButton(
                            onClick = onClearHistory,
                            modifier = Modifier.testTag("firmware_clear_history_button")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Очистить", color = TextSecondary)
                        }
                    }
                    InspectorCard(contentPadding = 14.dp) {
                        history.forEachIndexed { index, entry ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = palette.borderSubtle.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                            HistoryRow(entry)
                        }
                    }
                }
            }
        } else {
            item {
                InspectorCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = PurpleAccent)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "История пуста. Проверенные файлы появятся здесь.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        item {
            InspectorCard {
                Text(
                    text = "Локальная библиотека хранит только результаты проверки: имя, размер, " +
                        "SHA-256, версию и статус. Сами BIN-файлы приложение не копирует и не хранит.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun CheckRow(check: FirmwareCheck) {
    val color = when (check.passed) {
        true -> StatusSuccess
        false -> StatusError
        null -> StatusWarning
    }
    val mark = when (check.passed) {
        true -> "OK"
        false -> "!"
        null -> "?"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = mark,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = color,
            modifier = Modifier.width(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = check.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary
            )
            Text(
                text = check.detail,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Text(
                text = check.level.code,
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
        }
    }
}

@Composable
private fun PartitionRow(partition: FirmwarePartition) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "${partition.index}. ${partition.partitionName ?: "Раздел"} (${partition.codeHex})",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary
        )
        Text(
            text = "Смещение ${partition.headerOffset}, заголовок ${partition.headerSizeBytes} Б, " +
                "данные ${formatBytes(partition.payloadSize)}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Text(
            text = "Сжатие: ${partition.compression.label} • CRC заголовка: ${partition.headerCrc.label} • " +
                "CRC блоков: ${partition.blockCrc.label} (${partition.blocksChecked - partition.blocksMismatched}" +
                "/${partition.blocksExpected})",
            style = MaterialTheme.typography.bodySmall,
            color = if (partition.headerCrc == CrcStatus.MISMATCH || partition.blockCrc == CrcStatus.MISMATCH) {
                StatusError
            } else TextSecondary
        )
        partition.compatibilityCode?.let {
            Text("Код совместимости: $it", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun HistoryRow(entry: FirmwareHistoryEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.fileName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = entry.verdict.label,
                style = MaterialTheme.typography.labelSmall,
                color = verdictColor(entry.verdict)
            )
        }
        Text(
            text = "${formatBytes(entry.sizeBytes)} • ${entry.platform ?: "платформа ?"} • " +
                "${entry.firmwareVersion ?: "версия ?"}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Text(
            text = "SHA-256: ${entry.sha256}",
            style = MonoTextStyle.copy(fontSize = 10.sp),
            color = TextSecondary
        )
        Text(
            text = formatDate(entry.checkedAtMillis),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

private fun updateStatusColor(status: UpdateStepStatus) = when (status) {
    UpdateStepStatus.CONFIRMED_IN_APP,
    UpdateStepStatus.CONFIRMED_IN_WEBUI,
    UpdateStepStatus.CONF_MERGED -> StatusSuccess
    UpdateStepStatus.NOT_SUPPORTED -> StatusError
    UpdateStepStatus.HYPOTHESIS,
    UpdateStepStatus.UNKNOWN,
    UpdateStepStatus.NEEDS_DEVICE -> StatusWarning
}

private fun verdictColor(verdict: FirmwareVerdict) = when (verdict) {
    FirmwareVerdict.INCOMPATIBLE -> StatusError
    FirmwareVerdict.LIKELY_COMPATIBLE -> StatusSuccess
    FirmwareVerdict.UNKNOWN -> StatusWarning
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f МиБ", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f КиБ", bytes / 1024.0)
    else -> "$bytes Б"
}

private fun formatDate(millis: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(millis))
