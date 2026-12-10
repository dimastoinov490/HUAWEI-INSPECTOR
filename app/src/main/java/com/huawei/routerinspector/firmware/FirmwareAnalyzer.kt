package com.huawei.routerinspector.firmware

import com.huawei.routerinspector.hilink.EvidenceLevel
import java.security.MessageDigest

/**
 * Full analysis of one local firmware file.
 *
 * The analyzer is pure Kotlin: it only reads bytes that the user selected and the device values
 * that the app already read. It never talks to the router and never builds an upload request.
 */
class FirmwareAnalyzer(
    private val parser: FirmwareBinParser = FirmwareBinParser(),
    private val compatibilityChecker: FirmwareCompatibilityChecker = FirmwareCompatibilityChecker(),
    private val maxAnalysisBytes: Long = MAX_ANALYSIS_BYTES,
    private val statusEvaluator: FirmwareCompatibilityEvaluator = FirmwareCompatibilityEvaluator()
) {

    fun analyze(
        fileName: String,
        bytes: ByteArray,
        device: FirmwareDeviceContext
    ): FirmwareAnalysisResult {
        val size = bytes.size.toLong()
        val sha256 = sha256Hex(bytes)
        val file = FirmwareFileInfo(
            fileName = fileName,
            sizeBytes = size,
            sha256 = sha256,
            headHex = if (bytes.isEmpty()) null else FirmwareHexDump.format(bytes)
        )

        if (bytes.isEmpty()) {
            return FirmwareAnalysisResult(
                file = file,
                packageInfo = null,
                verdict = FirmwareVerdict.UNKNOWN,
                verdictReason = "Пустой файл. Структура не определена, совместимость не доказана.",
                checks = listOf(
                    FirmwareCheck(
                        title = "Структура пакета",
                        detail = "Файл пуст, разбор невозможен.",
                        level = EvidenceLevel.NOT_ESTABLISHED,
                        passed = false
                    )
                ),
                warnings = emptyList(),
                error = "Файл пуст.",
                status = FirmwareCompatibilityStatus.DAMAGED
            )
        }

        if (size > maxAnalysisBytes) {
            return FirmwareAnalysisResult(
                // Match the web analyzer: an oversized file is explicitly marked as partial.
                file = file.copy(analyzedFully = false),
                packageInfo = null,
                verdict = FirmwareVerdict.UNKNOWN,
                verdictReason = "Файл больше $maxAnalysisBytes байт. Разбор не выполнен.",
                checks = listOf(
                    FirmwareCheck(
                        title = "Размер файла",
                        detail = "Файл $size байт превышает безопасный лимит чтения.",
                        level = EvidenceLevel.NOT_ESTABLISHED,
                        passed = false
                    )
                ),
                warnings = listOf("Увеличьте лимит только после проверки размера файла вручную."),
                error = "Файл слишком большой для разбора.",
                status = FirmwareCompatibilityStatus.INSUFFICIENT_DATA,
                signatures = emptyList(),
                sizeKnownFromMetadata = true
            )
        }

        val packageInfo = parser.parse(bytes)
        val compatibility = compatibilityChecker.check(fileName, packageInfo, device)
        val signatures = FirmwareSignatures.scan(bytes, limit = minOf(bytes.size, SIGNATURE_SCAN_BYTES))
        val report = statusEvaluator.evaluate(
            fileName = fileName,
            fileSizeBytes = size,
            packageInfo = packageInfo,
            device = device,
            signatures = signatures
        )

        return FirmwareAnalysisResult(
            file = file,
            packageInfo = packageInfo,
            verdict = compatibility.verdict,
            verdictReason = report.reason,
            checks = compatibility.checks,
            warnings = compatibility.warnings,
            status = report.status,
            signatures = signatures
        )
    }

    /**
     * Analysis of a file that is too large for the heap.
     *
     * Only the head is parsed and the whole file is hashed by stream. CRC of payload blocks is not
     * checked, so the result can never claim compatibility.
     */
    fun analyzeHeadOnly(
        fileName: String,
        sizeBytes: Long,
        sha256: String,
        head: ByteArray,
        device: FirmwareDeviceContext,
        signatures: List<FirmwareSignatureHit> = emptyList(),
        sizeFromMetadata: Boolean = true
    ): FirmwareAnalysisResult {
        val magic = if (head.size > FirmwareBinParser.PREFIX_BYTES + 4) {
            FirmwareHexDump.magicText(head.copyOfRange(FirmwareBinParser.PREFIX_BYTES, FirmwareBinParser.PREFIX_BYTES + 4))
        } else null
        val looksLikeBalong = head.size > FirmwareBinParser.PREFIX_BYTES + 4 &&
            readMagic(head) == FirmwareBinParser.PARTITION_MAGIC

        val checks = mutableListOf(
            FirmwareCheck(
                title = "Размер файла",
                detail = "$sizeBytes байт, прочитаны только заголовок и хеш.",
                level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
                passed = true
            ),
            FirmwareCheck(
                title = "SHA-256",
                detail = "Хеш посчитан потоком по всему файлу.",
                level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
                passed = true
            ),
            FirmwareCheck(
                title = "Контейнер",
                detail = if (looksLikeBalong) {
                    "Сигнатура 0xA55AAA55 есть на смещении ${FirmwareBinParser.PREFIX_BYTES}. " +
                        "Разделы и CRC не проверены."
                } else {
                    "Сигнатура 0xA55AAA55 не найдена. Байты заголовка: ${magic ?: "нет данных"}."
                },
                level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
                passed = looksLikeBalong
            ),
            FirmwareCheck(
                title = "Полный разбор",
                detail = "Файл больше лимита анализа. CRC блоков и разделы не проверены.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
        )
        if (device.model.isNullOrBlank()) {
            checks += FirmwareCheck(
                title = "Модель устройства",
                detail = "Модель роутера не определена.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
        }
        if (signatures.isNotEmpty()) {
            checks += FirmwareCheck(
                title = "Найденные сигнатуры",
                detail = signatures.take(8).joinToString(", ") { "${it.name} @ ${it.offset}" } +
                    " • всего ${signatures.size}",
                level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
                passed = true
            )
        } else {
            checks += FirmwareCheck(
                title = "Найденные сигнатуры",
                detail = "Известные сигнатуры не найдены.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
        }
        if (!sizeFromMetadata) {
            checks += FirmwareCheck(
                title = "Размер файла",
                detail = "Источник не сообщил размер. Файл прочитан потоком, лимит памяти соблюдён.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
        }

        return FirmwareAnalysisResult(
            file = FirmwareFileInfo(
                fileName = fileName,
                sizeBytes = sizeBytes,
                sha256 = sha256,
                headHex = FirmwareHexDump.format(head),
                analyzedFully = false,
                sizeFromMetadata = sizeFromMetadata
            ),
            packageInfo = null,
            verdict = FirmwareVerdict.UNKNOWN,
            verdictReason = "Файл больше лимита полного разбора. Совместимость не проверена.",
            checks = checks,
            warnings = listOf(
                "CRC и разделы не проверены: файл слишком большой.",
                "Проверка подписи не выполнена."
            ),
            status = FirmwareCompatibilityStatus.INSUFFICIENT_DATA,
            signatures = signatures,
            sizeKnownFromMetadata = sizeFromMetadata
        )
    }

    private fun readMagic(bytes: ByteArray): Int {
        val offset = FirmwareBinParser.PREFIX_BYTES
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun deriveStatus(
        compatibility: CompatibilityResult,
        packageInfo: FirmwarePackage
    ): FirmwareCompatibilityStatus {
        if (packageInfo.format == FirmwarePackageFormat.UNKNOWN) {
            return FirmwareCompatibilityStatus.UNKNOWN_FORMAT
        }
        val crcMismatch = packageInfo.partitions.any {
            it.headerCrc == CrcStatus.MISMATCH || it.blockCrc == CrcStatus.MISMATCH
        }
        if (crcMismatch) return FirmwareCompatibilityStatus.DAMAGED
        val modelCheck = compatibility.checks.firstOrNull { it.title == "Модель в имени файла" }
        if (modelCheck?.passed == false) return FirmwareCompatibilityStatus.MODEL_MISMATCH
        val platformCheck = compatibility.checks.firstOrNull { it.title == "Платформа" }
        if (platformCheck?.passed == false) return FirmwareCompatibilityStatus.PLATFORM_MISMATCH
        return when (compatibility.verdict) {
            FirmwareVerdict.LIKELY_COMPATIBLE -> FirmwareCompatibilityStatus.LIKELY
            FirmwareVerdict.INCOMPATIBLE -> FirmwareCompatibilityStatus.INSUFFICIENT_DATA
            FirmwareVerdict.UNKNOWN -> if (packageInfo.firmwareVersion == null) {
                FirmwareCompatibilityStatus.VERSION_UNKNOWN
            } else {
                FirmwareCompatibilityStatus.INSUFFICIENT_DATA
            }
        }
    }

    companion object {
        /** 128 MiB: larger than a known E5576 full package, small enough for one byte array. */
        const val MAX_ANALYSIS_BYTES = 128L * 1024 * 1024

        /** The signature scan of a parsed file reads the first 1 MiB only, for speed. */
        const val SIGNATURE_SCAN_BYTES = 1024 * 1024

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
    }
}

data class CompatibilityResult(
    val verdict: FirmwareVerdict,
    val reason: String,
    val checks: List<FirmwareCheck>,
    val warnings: List<String>
)

/**
 * Checks one parsed package against the connected device.
 *
 * Every check carries its evidence level. A check that the sources do not support is
 * [EvidenceLevel.NOT_ESTABLISHED] or [EvidenceLevel.HYPOTHESIS], never a pass that allows an
 * install. The verdict stays [FirmwareVerdict.UNKNOWN] unless the structure, the platform and the
 * model agree and a signature block was found.
 */
class FirmwareCompatibilityChecker {

    fun check(
        fileName: String,
        packageInfo: FirmwarePackage,
        device: FirmwareDeviceContext
    ): CompatibilityResult {
        val checks = mutableListOf<FirmwareCheck>()
        val warnings = mutableListOf<String>()
        var incompatible = false

        checks += FirmwareCheck(
            title = "Размер файла",
            detail = "${packageInfo.partitions.size} раздел(ов), хвост ${packageInfo.tailBytes} байт.",
            level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
            passed = true
        )

        if (packageInfo.format == FirmwarePackageFormat.UNKNOWN) {
            checks += FirmwareCheck(
                title = "Структура пакета",
                detail = packageInfo.problems.joinToString(" ").ifBlank { "Формат не распознан." },
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = false
            )
            return CompatibilityResult(
                verdict = FirmwareVerdict.UNKNOWN,
                reason = "Структура пакета не распознана. Неизвестный формат не считается совместимым.",
                checks = checks,
                warnings = warnings
            )
        }

        checks += FirmwareCheck(
            title = "Структура пакета",
            detail = "${packageInfo.format.label}, ${packageInfo.partitions.size} раздел(ов), " +
                "сигнатура 0xA55AAA55 на смещении ${packageInfo.prefixBytes}.",
            level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
            passed = true
        )

        val crcProblems = packageInfo.partitions.filter {
            it.headerCrc == CrcStatus.MISMATCH || it.blockCrc == CrcStatus.MISMATCH
        }
        val crcLevel = if (crcProblems.isEmpty()) {
            EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE
        } else {
            EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE
        }
        checks += FirmwareCheck(
            title = "Контрольные суммы CRC-16",
            detail = if (crcProblems.isEmpty()) {
                "Заголовки и блоки данных совпадают с таблицами CRC."
            } else {
                "Не совпадают: " + crcProblems.joinToString(", ") {
                    "раздел ${it.index} (${it.headerCrc.label}/${it.blockCrc.label})"
                }
            },
            level = crcLevel,
            passed = crcProblems.isEmpty()
        )
        if (crcProblems.isNotEmpty()) {
            incompatible = true
            warnings += "CRC не совпадает: файл повреждён или изменён после сборки."
        }

        val modelInName = MODEL_REGEX.find(fileName)?.value?.uppercase()
        val deviceModel = normalizeModel(device.model)
        val modelCheck = when {
            deviceModel == null -> FirmwareCheck(
                title = "Модель устройства",
                detail = "Модель роутера не определена. Совместимость проверить нельзя.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
            modelInName == null -> FirmwareCheck(
                title = "Модель в имени файла",
                detail = "Имя файла не содержит модель вида E5576-322. Идентификатор модели " +
                    "внутри контейнера не подтверждён.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
            modelInName == deviceModel -> FirmwareCheck(
                title = "Модель в имени файла",
                detail = "Имя файла: $modelInName, роутер: $deviceModel. Имя файла — не подпись.",
                level = EvidenceLevel.HYPOTHESIS,
                passed = true
            )
            else -> {
                incompatible = true
                FirmwareCheck(
                    title = "Модель в имени файла",
                    detail = "Имя файла: $modelInName, роутер: $deviceModel.",
                    level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
                    passed = false
                )
            }
        }
        checks += modelCheck
        if (modelCheck.passed == false) {
            warnings += "Файл относится к другой модели. Установка может вывести роутер из строя."
        }

        val platform = packageInfo.platform
        val platformCheck = when {
            platform == null -> FirmwareCheck(
                title = "Платформа",
                detail = "Поле платформы пустое. Совместимость платформы не установлена.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
            platform in KNOWN_E5576_PLATFORMS -> FirmwareCheck(
                title = "Платформа",
                detail = "Платформа $platform совпадает с известной для семейства E5576. " +
                    "Связь E5576-322 с этой платформой — гипотеза сообщества.",
                level = EvidenceLevel.HYPOTHESIS,
                passed = true
            )
            else -> {
                incompatible = true
                FirmwareCheck(
                    title = "Платформа",
                    detail = "Платформа файла: $platform. Для E5576 ожидается ${KNOWN_E5576_PLATFORMS.joinToString("/")}.",
                    level = EvidenceLevel.HYPOTHESIS,
                    passed = false
                )
            }
        }
        checks += platformCheck

        val packageVersion = packageInfo.firmwareVersion
        val versionCheck = when {
            packageVersion == null -> FirmwareCheck(
                title = "Версия прошивки",
                detail = "Версия в контейнере не найдена.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
            device.firmwareVersion == null -> FirmwareCheck(
                title = "Версия прошивки",
                detail = "Версия файла: $packageVersion. Версия роутера не определена.",
                level = EvidenceLevel.HYPOTHESIS,
                passed = null
            )
            else -> {
                val cmp = compareVersions(packageVersion, device.firmwareVersion)
                when {
                    cmp > 0 -> FirmwareCheck(
                        title = "Версия прошивки",
                        detail = "$packageVersion выше установленной ${device.firmwareVersion}.",
                        level = EvidenceLevel.HYPOTHESIS,
                        passed = true
                    )
                    cmp == 0 -> {
                        warnings += "Версия файла равна установленной. Смысл повторной установки не установлен."
                        FirmwareCheck(
                            title = "Версия прошивки",
                            detail = "$packageVersion совпадает с установленной ${device.firmwareVersion}.",
                            level = EvidenceLevel.HYPOTHESIS,
                            passed = null
                        )
                    }
                    else -> {
                        warnings += "Откат на старую версию не подтверждён. Роутер может отклонить файл."
                        FirmwareCheck(
                            title = "Версия прошивки",
                            detail = "$packageVersion ниже установленной ${device.firmwareVersion}. " +
                                "Ограничение отката не установлено.",
                            level = EvidenceLevel.NOT_ESTABLISHED,
                            passed = null
                        )
                    }
                }
            }
        }
        checks += versionCheck

        val signatureCheck = if (packageInfo.signature.present) {
            FirmwareCheck(
                title = "Цифровая подпись",
                detail = packageInfo.signature.note,
                level = EvidenceLevel.HYPOTHESIS,
                passed = null
            )
        } else {
            FirmwareCheck(
                title = "Цифровая подпись",
                detail = packageInfo.signature.note,
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = false
            )
        }
        checks += signatureCheck
        if (!packageInfo.signature.present) {
            warnings += "Блок подписи не найден. Установка такого файла не подтверждена."
        }

        checks += FirmwareCheck(
            title = "Способ установки",
            detail = "Локальная передача BIN через WebUI не подтверждена. Приложение не отправляет файл.",
            level = EvidenceLevel.NOT_ESTABLISHED,
            passed = null
        )

        packageInfo.problems.forEach { problem ->
            if (problem.isNotBlank()) warnings += problem
        }

        val verdict = when {
            incompatible -> FirmwareVerdict.INCOMPATIBLE
            packageInfo.signature.present &&
                modelCheck.passed == true &&
                platformCheck.passed == true &&
                versionCheck.passed == true &&
                crcProblems.isEmpty() &&
                packageInfo.partitions.isNotEmpty() -> FirmwareVerdict.LIKELY_COMPATIBLE
            else -> FirmwareVerdict.UNKNOWN
        }

        val reason = when (verdict) {
            FirmwareVerdict.INCOMPATIBLE ->
                "Файл несовместим с подключённым устройством. Не передавайте его роутеру."
            FirmwareVerdict.LIKELY_COMPATIBLE ->
                "Структура, CRC, модель и платформа совпадают. Подпись и способ установки не проверены, " +
                    "поэтому это не доказательство совместимости."
            FirmwareVerdict.UNKNOWN ->
                "Совместимость не доказана: не хватает подтверждённых данных о подписи, модели " +
                    "или способе передачи. Неизвестный формат не считается совместимым."
        }

        return CompatibilityResult(
            verdict = verdict,
            reason = reason,
            checks = checks,
            warnings = warnings.distinct()
        )
    }

    private fun normalizeModel(value: String?): String? {
        val text = value?.trim()?.uppercase() ?: return null
        if (text.isBlank()) return null
        return MODEL_REGEX.find(text)?.value?.uppercase() ?: text.takeIf { it.startsWith("E") }
    }

    companion object {
        val MODEL_REGEX = Regex("""E\d{4}-\d{2,3}""")

        /**
         * Platform strings reported by the community for the E5576 family (Balong V7R11/Hi6921).
         * This is HYPOTHESIS for E5576-322: the project has no E5576-322 BIN to confirm it.
         */
        val KNOWN_E5576_PLATFORMS = setOf("BV7R11HS", "BV7R11")

        /** Compares the numeric core of two versions, e.g. 10.0.5.1 vs 10.0.4.9. */
        fun compareVersions(left: String, right: String): Int {
            val a = numbers(left)
            val b = numbers(right)
            val size = maxOf(a.size, b.size)
            for (i in 0 until size) {
                val l = a.getOrElse(i) { 0 }
                val r = b.getOrElse(i) { 0 }
                if (l != r) return l.compareTo(r)
            }
            return 0
        }

        private fun numbers(value: String): List<Int> =
            Regex("""\d+""").findAll(value).mapNotNull { it.value.toIntOrNull() }.toList()
    }
}
