package com.huawei.routerinspector.backup

import com.huawei.routerinspector.firmware.FirmwareDeviceContext
import com.huawei.routerinspector.scanner.SecretRedactor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Text report of the local backup research.
 *
 * The report is safe to share: strings were masked when they were read, and every value is masked
 * again here. It states that no decryption and no restore were performed.
 */
object BackupReportExporter {

    fun text(
        analysis: NvramAnalysis,
        device: FirmwareDeviceContext,
        comparison: BackupComparisonResult? = null,
        generatedAtMillis: Long = System.currentTimeMillis()
    ): String = buildString {
        val date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(generatedAtMillis))
        appendLine("ОТЧЁТ О РЕЗЕРВНОЙ КОПИИ")
        appendLine("Сформирован: $date")
        appendLine()
        appendLine("Устройство (данные приложения)")
        appendLine("  Модель: ${device.model ?: "не определена"}")
        appendLine("  Прошивка: ${device.firmwareVersion ?: "не определена"}")
        appendLine("  WebUI: ${device.webUiVersion ?: "не определена"}")
        appendLine()
        appendLine("Файл")
        appendLine("  Имя: ${analysis.fileName}")
        appendLine("  Размер: ${analysis.sizeBytes} байт")
        appendLine("  SHA-256: ${analysis.sha256.ifBlank { "не посчитан" }}")
        appendLine("  Контейнер: ${analysis.container.label}")
        appendLine("  Вид: ${analysis.kind.label}")
        appendLine("  Энтропия: ${String.format(Locale.US, "%.2f", analysis.entropyBits)} бита на байт")
        appendLine("  Печатных байт: ${String.format(Locale.US, "%.0f", analysis.printableRatio * 100)}%")
        appendLine("  Целостность: ${analysis.integrity.label}")
        appendLine("  Шифрование (гипотеза): ${if (analysis.encryptedLikely) "возможно" else "не установлено"}")
        appendLine("  Сжатие (гипотеза): ${if (analysis.compressedLikely) "возможно" else "не установлено"}")
        appendLine("  Расшифровка: не выполнялась")
        appendLine("  Обёртка base64: ${if (analysis.base64Wrapped) "есть" else "не найдена"}")
        analysis.decodedSizeBytes?.let { size ->
            appendLine("  Размер после декодирования: $size байт")
            appendLine("  SHA-256 содержимого: ${analysis.decodedSha256?.ifBlank { "не посчитан" } ?: "не посчитан"}")
        }
        if (analysis.containerProfiles.isNotEmpty()) {
            appendLine("  Похожие форматы: ${analysis.containerProfiles.joinToString("; ") { "${it.name} (${it.level.code})" }}")
        }
        if (analysis.possibleTlvRecords.isNotEmpty()) {
            appendLine("  Возможные TLV-записи: ${analysis.possibleTlvRecords.size}")
            analysis.possibleTlvRecords.take(12).forEach { record ->
                appendLine(String.format(Locale.US, "    0x%08X  тип %d  длина %d", record.offset, record.type, record.length))
            }
        }
        appendLine()
        appendLine("Как роутер отдаёт копию (приложение не вызывает)")
        BackupAcquisition.steps.forEach { step ->
            appendLine("  ${step.number}. ${step.title} [${step.level.code}]")
        }
        appendLine("  ${BackupAcquisition.NO_AUTOMATIC_DOWNLOAD}")
        appendLine()
        appendLine("Вывод")
        appendLine("  ${analysis.conclusion}")
        appendLine()
        appendLine("Наблюдения")
        analysis.findings.forEach { finding ->
            appendLine("  [${finding.level.code}] ${finding.title}: ${finding.detail}")
        }
        if (analysis.deviceHints.isNotEmpty()) {
            appendLine()
            appendLine("Идентификаторы в тексте файла")
            analysis.deviceHints.forEach { appendLine("  $it") }
        }
        if (analysis.strings.isNotEmpty()) {
            appendLine()
            appendLine("Строки (до 40, секреты замаскированы)")
            analysis.strings.take(40).forEach { hit ->
                appendLine("  ${hit.offset} ${hit.encoding}: ${SecretRedactor.redact(hit.text)}")
            }
        }
        appendLine()
        appendLine("Заголовок файла")
        analysis.headHex.lineSequence().take(16).forEach { appendLine("  $it") }
        comparison?.let { diff ->
            appendLine()
            appendLine("Сравнение")
            appendLine("  A: ${diff.leftFileName}")
            appendLine("  B: ${diff.rightFileName}")
            appendLine("  ${diff.summary}")
            if (diff.byteRanges.isNotEmpty()) {
                appendLine("  Побайтовые различия: ${diff.byteRanges.size} областей, сравнено ${diff.comparedBytes} байт")
                diff.byteRanges.take(16).forEach { range ->
                    appendLine(
                        String.format(
                            Locale.US,
                            "    0x%08X +%d A=%s B=%s",
                            range.offset,
                            range.length,
                            range.leftHex,
                            range.rightHex
                        )
                    )
                }
            }
            diff.fields.forEach { field ->
                appendLine(
                    "  ${field.field}: ${SecretRedactor.redact(field.left ?: "—")} / " +
                        SecretRedactor.redact(field.right ?: "—") + if (field.same) " (совпадает)" else " (разные)"
                )
            }
            diff.warnings.forEach { appendLine("  ! $it") }
        }
        appendLine()
        appendLine("Ограничения")
        appendLine("  ${BackupResearchNotes.FORMAT_LEVEL_NOTE}")
        BackupResearchNotes.base64Limits().forEach { appendLine("  $it") }
        appendLine("  ${BackupResearchNotes.restoreBlockReason()}")
        append("  ${BackupResearchNotes.passwordPolicy()}")
    }
}
