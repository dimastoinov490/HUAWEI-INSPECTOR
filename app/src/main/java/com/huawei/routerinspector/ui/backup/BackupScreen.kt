package com.huawei.routerinspector.ui.backup

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.backup.BackupAcquisition
import com.huawei.routerinspector.backup.BackupComparisonResult
import com.huawei.routerinspector.backup.BackupEntry
import com.huawei.routerinspector.backup.BackupResearchNotes
import com.huawei.routerinspector.backup.NvramAnalysis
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
 * Backup and recovery research.
 *
 * The screen reads a backup file that the user saves from the WebUI. It keeps a local copy, shows
 * the measured structure and masks secrets. It does not decrypt, does not restore and does not
 * send the file to the router.
 */
@Composable
fun BackupScreen(
    snapshot: DiagnosticSnapshot,
    entries: List<BackupEntry>,
    analysis: NvramAnalysis?,
    comparison: BackupComparisonResult?,
    isAnalyzing: Boolean,
    onImport: (Uri) -> Unit,
    onAnalyzeStored: (String) -> Unit,
    onCompareStored: (String) -> Unit,
    onDeleteStored: (String) -> Unit,
    onClearComparison: () -> Unit,
    onExportReport: () -> String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalInspectorPalette.current
    val context = LocalContext.current

    fun shareReport() {
        val text = onExportReport() ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Отчёт о резервной копии")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Экспорт отчёта"))
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImport)
    }

    BackHandler { onBack() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("backup_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(CardSpacing)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("backup_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = CyanAccent)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Резервные копии",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Локальный разбор. Восстановление отключено",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "Четыре разных вещи",
                        icon = Icons.Filled.Security,
                        subtitle = "Их нельзя путать"
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "1. Резервная копия конфигурации — настройки (например nvram.bak).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "2. Пользовательские данные — SMS, контакты, записи.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "3. Образ прошивки — BIN-пакет с разделами.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "4. Полный дамп памяти — копия всей флеш-памяти.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                    Text(
                        text = "nvram.bak — это не прошивка. Приложение не считает его образом " +
                            "прошивки и не предлагает установку.",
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
                        title = "Как роутер отдаёт копию",
                        icon = Icons.Filled.Security,
                        subtitle = "Документировано, но приложение не вызывает"
                    )
                    Spacer(Modifier.height(4.dp))
                    BackupAcquisition.steps.forEach { step ->
                        Text(
                            text = "${step.number}. ${step.title}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                        Text(
                            text = step.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            text = step.level.code,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (step.level) {
                                com.huawei.routerinspector.hilink.EvidenceLevel.CONFIRMED_IN_SOURCE -> StatusSuccess
                                com.huawei.routerinspector.hilink.EvidenceLevel.NOT_ESTABLISHED -> TextSecondary
                                else -> StatusWarning
                            }
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                    Text(
                        text = BackupAcquisition.NO_AUTOMATIC_DOWNLOAD,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusWarning
                    )
                }
            }
        }

        item {
            InspectorCard(highlighted = true) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Добавить копию",
                        icon = Icons.Filled.UploadFile,
                        subtitle = "Файл сохраняется только на телефоне"
                    )
                    Text(
                        text = "Сохраните резервную копию через WebUI роутера, затем выберите файл. " +
                            "Приложение сохранит копию в своей папке и прочитает заголовок, строки, " +
                            "энтропию и контрольную сумму.",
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
                            modifier = Modifier.testTag("backup_import_button")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Выбрать файл копии")
                        }
                        if (isAnalyzing) {
                            Spacer(modifier = Modifier.width(14.dp))
                            CircularProgressIndicator(
                                color = CyanAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = "Лимит копии: 64 МиБ. Секреты в строках маскируются. " +
                            "Пароль администратора не запрашивается.",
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
                            title = "Разбор файла",
                            icon = Icons.Filled.Lock,
                            accentColor = if (result.encryptedLikely) StatusWarning else CyanAccent,
                            subtitle = result.container.label
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        KeyValueRow("Файл", result.fileName)
                        KeyValueRow("Размер", "${result.sizeBytes} байт")
                        KeyValueRow("SHA-256", result.sha256.ifBlank { "не посчитан" }, monospaceValue = true)
                        KeyValueRow("Вид", result.kind.label)
                        KeyValueRow(
                            "Энтропия",
                            String.format(Locale.US, "%.2f бита на байт", result.entropyBits),
                            monospaceValue = true
                        )
                        KeyValueRow(
                            "Печатных байт",
                            String.format(Locale.US, "%.0f%%", result.printableRatio * 100)
                        )
                        KeyValueRow("Целостность", result.integrity.label)
                        KeyValueRow(
                            "Шифрование",
                            if (result.encryptedLikely) "возможно (гипотеза)" else "не установлено"
                        )
                        KeyValueRow(
                            "Сжатие",
                            if (result.compressedLikely) "возможно (гипотеза)" else "не установлено"
                        )
                        KeyValueRow("Расшифровка", "не выполнялась")
                        if (result.base64Wrapped) {
                            KeyValueRow("Обёртка base64", "есть, декодирована локально")
                            KeyValueRow(
                                "Размер после декодирования",
                                "${result.decodedSizeBytes ?: 0} байт"
                            )
                            KeyValueRow(
                                "SHA-256 содержимого",
                                result.decodedSha256?.take(32)?.plus("…") ?: "не посчитан",
                                monospaceValue = true
                            )
                        }
                        HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                        Text(
                            text = result.conclusion,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        result.error?.let { error ->
                            Text(error, style = MaterialTheme.typography.bodySmall, color = StatusError)
                        }
                        OutlinedButton(
                            onClick = { shareReport() },
                            modifier = Modifier.testTag("backup_export_button")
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
                            title = "Наблюдения",
                            icon = Icons.Filled.Security,
                            subtitle = "Уровень доказательности указан у каждого пункта"
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        result.findings.forEach { finding ->
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = finding.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = finding.level.code,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (finding.level) {
                                            com.huawei.routerinspector.hilink.EvidenceLevel.CONFIRMED_IN_SOURCE,
                                            com.huawei.routerinspector.hilink.EvidenceLevel.CONFIRMED_IN_WEBUI,
                                            com.huawei.routerinspector.hilink.EvidenceLevel.CONFIRMED_ON_ROUTER,
                                            com.huawei.routerinspector.hilink.EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE -> StatusSuccess
                                            com.huawei.routerinspector.hilink.EvidenceLevel.UNSUPPORTED -> StatusError
                                            else -> StatusWarning
                                        }
                                    )
                                }
                                Text(
                                    text = finding.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (result.deviceHints.isNotEmpty()) {
                item {
                    InspectorCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SectionHeader(
                                title = "Идентификаторы в тексте",
                                icon = Icons.Filled.Security,
                                subtitle = "Найдены как текст, не как проверенные поля"
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            result.deviceHints.forEach { hint ->
                                Text("• $hint", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            if (result.strings.isNotEmpty()) {
                item {
                    InspectorCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SectionHeader(
                                title = "Строки",
                                icon = Icons.Filled.Lock,
                                subtitle = "Секреты замаскированы при чтении"
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            result.strings.take(20).forEach { hit ->
                                Text(
                                    text = "${hit.offset} ${hit.encoding}: ${hit.text}",
                                    style = MonoTextStyle.copy(fontSize = 10.sp),
                                    color = TextSecondary
                                )
                            }
                            if (result.strings.size > 20) {
                                Text(
                                    text = "Показано 20 из ${result.strings.size}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (result.containerProfiles.isNotEmpty()) {
                item {
                        InspectorCard {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SectionHeader(
                                    title = "Похожие форматы Huawei",
                                    icon = Icons.Filled.Security,
                                    subtitle = "Совпадение по байтам, не по документации"
                                )
                                Spacer(Modifier.height(4.dp))
                                result.containerProfiles.forEach { profile ->
                                    Text(
                                        text = "${profile.name} · ${profile.level.code}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = profile.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                if (result.possibleTlvRecords.isNotEmpty()) {
                item {
                    InspectorCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SectionHeader(
                                title = "Возможные TLV-записи",
                                icon = Icons.Filled.Security,
                                subtitle = "Гипотеза, не подтверждённый формат"
                            )
                            Spacer(Modifier.height(4.dp))
                            result.possibleTlvRecords.take(16).forEach { record ->
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "0x%08X  тип %d  длина %d",
                                        record.offset,
                                        record.type,
                                        record.length
                                    ),
                                    style = MonoTextStyle.copy(fontSize = 10.sp),
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (result.entropyBits > 0 && result.entropyBlocks.isNotEmpty()) {
                    item {
                        InspectorCard {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SectionHeader(
                                    title = "Энтропия по блокам",
                                icon = Icons.Filled.Security,
                                subtitle = "Показано ${result.entropyBlocks.size} из ${result.totalBlocks} блоков"
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            result.entropyBlocks.take(16).forEach { block ->
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%08X  %d Б  %.2f",
                                        block.offset,
                                        block.sizeBytes,
                                        block.bits
                                    ),
                                    style = MonoTextStyle.copy(fontSize = 10.sp),
                                    color = if (block.bits >= 7.9) StatusWarning else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            item {
                InspectorCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionHeader(
                            title = "Заголовок",
                            icon = Icons.Filled.Security,
                            subtitle = "Только чтение"
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        result.fields.forEach { probe ->
                            KeyValueRow(
                                "Смещение ${probe.offset}",
                                "${probe.rawHex} • ${probe.interpretation}",
                                monospaceValue = true
                            )
                        }
                        Text(
                            text = result.headHex,
                            style = MonoTextStyle.copy(fontSize = 10.sp),
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        comparison?.let { diff ->
            item {
                InspectorCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader(
                            title = "Сравнение копий",
                            icon = Icons.Filled.Security,
                            accentColor = PurpleAccent,
                            subtitle = diff.summary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        KeyValueRow("A", diff.leftFileName)
                        KeyValueRow("B", diff.rightFileName)
                        diff.fields.forEach { field ->
                            KeyValueRow(
                                field.field,
                                "${field.left ?: "—"} / ${field.right ?: "—"}",
                                valueColor = if (field.same) TextPrimary else StatusWarning
                            )
                        }
                        if (diff.byteRanges.isNotEmpty()) {
                            HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                            Text(
                                text = "Различия по байтам",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextSecondary
                            )
                            Text(
                                text = "Сравнено ${diff.comparedBytes} байт. Областей: ${diff.byteRanges.size}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            diff.byteRanges.take(12).forEach { range ->
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%08X +%d  A: %s  B: %s",
                                        range.offset,
                                        range.length,
                                        range.leftHex,
                                        range.rightHex
                                    ),
                                    style = MonoTextStyle.copy(fontSize = 10.sp),
                                    color = StatusWarning
                                )
                            }
                            if (diff.byteRanges.size > 12) {
                                Text(
                                    text = "Показано 12 из ${diff.byteRanges.size}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        if (diff.onlyInLeft.isNotEmpty()) {
                            HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                            Text("Только в A", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                            diff.onlyInLeft.forEach {
                                Text("• $it", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                        if (diff.onlyInRight.isNotEmpty()) {
                            Text("Только в B", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                            diff.onlyInRight.forEach {
                                Text("• $it", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                        diff.warnings.forEach {
                            Text("! $it", style = MaterialTheme.typography.bodySmall, color = StatusWarning)
                        }
                        TextButton(
                            onClick = onClearComparison,
                            modifier = Modifier.testTag("backup_clear_comparison")
                        ) {
                            Text("Закрыть сравнение", color = TextSecondary)
                        }
                    }
                }
            }
        }

        item {
            InspectorCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(
                        title = "Локальная библиотека",
                        icon = Icons.Filled.UploadFile,
                        subtitle = if (entries.isEmpty()) "Пусто" else "Файлов: ${entries.size}"
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (entries.isEmpty()) {
                        Text(
                            text = "Сохранённые копии появятся здесь. Они лежат в папке приложения и " +
                                "не копируются в облако.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        entries.forEachIndexed { index, entry ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = palette.borderSubtle.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            BackupRow(
                                entry = entry,
                                enabled = !isAnalyzing,
                                onAnalyze = { onAnalyzeStored(entry.id) },
                                onCompare = { onCompareStored(entry.id) },
                                onDelete = { onDeleteStored(entry.id) }
                            )
                        }
                    }
                    Text(
                        text = "Модель роутера: ${snapshot.deviceInfo.model.value ?: "не определена"}. " +
                            "Копия не доказывает свою пригодность без штатного формата.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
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
                        subtitle = "Кнопки восстановления нет"
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = BackupResearchNotes.restoreBlockReason(),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusWarning
                    )
                    Text(
                        text = BackupResearchNotes.passwordPolicy(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                    Text(
                        text = "Что нужно для следующего шага",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                    BackupResearchNotes.requiredEvidence().forEach {
                        Text("• $it", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }

        item {
            InspectorCard {
                Text(
                    text = BackupResearchNotes.FORMAT_LEVEL_NOTE,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = com.huawei.routerinspector.hilink.ApiEvidenceBook.backupSummary(),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun BackupRow(
    entry: BackupEntry,
    enabled: Boolean,
    onAnalyze: () -> Unit,
    onCompare: () -> Unit,
    onDelete: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.fileName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary
                )
                Text(
                    text = "${entry.sizeBytes} Б • ${formatDate(entry.importedAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            IconButton(onClick = onDelete, enabled = enabled) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "Удалить копию",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = "SHA-256: ${entry.sha256}",
            style = MonoTextStyle.copy(fontSize = 10.sp),
            color = TextSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onAnalyze, enabled = enabled) {
                Text("Разобрать", color = CyanAccent)
            }
            TextButton(onClick = onCompare, enabled = enabled) {
                Text("Сравнить", color = CyanAccent)
            }
        }
    }
}

private fun formatDate(millis: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(millis))
