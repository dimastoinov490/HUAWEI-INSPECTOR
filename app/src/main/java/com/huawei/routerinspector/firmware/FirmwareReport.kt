package com.huawei.routerinspector.firmware

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Plain-text report of one firmware analysis.
 *
 * The text holds only what the app read from a local file and from the router answers that it
 * already had. It contains no password, no session token, no CSRF value and no file bytes.
 */
object FirmwareReportExporter {

    fun text(
        result: FirmwareAnalysisResult,
        device: FirmwareDeviceContext,
        comparison: FirmwareComparisonResult? = null,
        generatedAtMillis: Long = System.currentTimeMillis()
    ): String = buildString {
        appendLine("HUAWEI ROUTER INSPECTOR — ОТЧЁТ О ПРОШИВКЕ")
        appendLine("Создан: ${formatDate(generatedAtMillis)}")
        appendLine()
        appendLine("УСТРОЙСТВО")
        appendLine("  Модель: ${device.model ?: "не определена"}")
        appendLine("  Прошивка: ${device.firmwareVersion ?: "не определена"}")
        appendLine("  WebUI: ${device.webUiVersion ?: "не определена"}")
        appendLine()
        appendLine("ФАЙЛ")
        appendLine("  Имя: ${result.file.fileName}")
        appendLine("  Размер: ${result.file.sizeBytes} байт")
        appendLine("  Размер из метаданных: ${if (result.file.sizeFromMetadata) "да" else "нет, прочитан потоком"}")
        appendLine("  SHA-256: ${result.file.sha256}")
        appendLine("  Прочитан полностью: ${if (result.file.analyzedFully) "да" else "только голова"}")
        appendLine()
        appendLine("ИТОГ")
        appendLine("  Статус: ${result.status.labelRu} (${result.status.name})")
        appendLine("  Вердикт: ${result.verdict.label} (${result.verdict.name})")
        appendLine("  Причина: ${result.verdictReason}")
        appendLine("  Установка: запрещена — ${CompatibilityReport.INSTALL_BLOCK_REASON}")
        appendLine()
        appendLine("КОНТЕЙНЕР")
        val pkg = result.packageInfo
        if (pkg == null) {
            appendLine("  Формат не разобран.")
        } else {
            appendLine("  Формат: ${pkg.format.label}")
            appendLine("  Платформа: ${pkg.platform ?: "не найдена"}")
            appendLine("  Версия: ${pkg.firmwareVersion ?: "не найдена"}")
            appendLine("  Разделов: ${pkg.partitions.size}")
            appendLine("  Блок подписи: ${if (pkg.signature.present) "${pkg.signature.sizeBytes} байт (не проверен)" else "не найден"}")
            pkg.partitions.forEach { partition ->
                appendLine(
                    "  - ${partition.index}. ${partition.partitionName ?: "раздел"} " +
                        "${partition.codeHex}: данные ${partition.payloadSize} Б, " +
                        "сжатие ${partition.compression.label}, CRC заголовка ${partition.headerCrc.label}, " +
                        "CRC блоков ${partition.blockCrc.label}"
                )
            }
            pkg.problems.forEach { appendLine("  ! $it") }
        }
        appendLine()
        appendLine("СИГНАТУРЫ")
        if (result.signatures.isEmpty()) {
            appendLine("  Не найдены.")
        } else {
            result.signatures.forEach { hit ->
                appendLine("  - ${hit.name} @ ${hit.offset}: ${hit.note}")
            }
        }
        appendLine()
        appendLine("ПРОВЕРКИ")
        result.checks.forEach { check ->
            val mark = when (check.passed) {
                true -> "OK"
                false -> "НЕТ"
                null -> "?"
            }
            appendLine("  [$mark] ${check.title}: ${check.detail} (${check.level.code})")
        }
        if (result.warnings.isNotEmpty()) {
            appendLine()
            appendLine("ПРЕДУПРЕЖДЕНИЯ")
            result.warnings.forEach { appendLine("  - $it") }
        }
        comparison?.let { cmp ->
            appendLine()
            appendLine("СРАВНЕНИЕ")
            appendLine("  A: ${cmp.leftFileName}")
            appendLine("  B: ${cmp.rightFileName}")
            appendLine("  Итог: ${cmp.summary}")
            cmp.fields.forEach { diff ->
                appendLine("  - ${diff.field}: ${diff.left ?: "—"} / ${diff.right ?: "—"} (${diff.status.name})")
            }
        }
        appendLine()
        appendLine("ОГРАНИЧЕНИЯ")
        appendLine("  Подпись не проверена: ключ и алгоритм E5576-322 не подтверждены.")
        appendLine("  Способ передачи файла роутеру не подтверждён.")
        appendLine("  Приложение не отправляло запросы роутеру при создании отчёта.")
    }

    private fun formatDate(millis: Long): String =
        SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(millis))
}
