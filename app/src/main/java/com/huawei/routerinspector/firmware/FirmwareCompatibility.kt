package com.huawei.routerinspector.firmware

import com.huawei.routerinspector.hilink.EvidenceLevel

/**
 * Compatibility decision for one local file against the connected router.
 *
 * The evaluator has one rule above all others: a result never becomes
 * [FirmwareCompatibilityStatus.CONFIRMED] without a verified signature and a confirmed install
 * path. Neither exists for E5576-322 in this project, so the best possible answer today is
 * [FirmwareCompatibilityStatus.PARTIALLY_CONFIRMED], and even that needs a clean container, a
 * matching model and a known version.
 */
data class CompatibilityReport(
    val status: FirmwareCompatibilityStatus,
    val reason: String,
    val checks: List<FirmwareCheck>,
    val warnings: List<String>,
    /** Always false in this wave: no install path is confirmed. */
    val installAllowed: Boolean = false,
    val installBlockReason: String = INSTALL_BLOCK_REASON
) {
    companion object {
        const val INSTALL_BLOCK_REASON =
            "Установка заблокирована: способ передачи файла и проверка подписи для E5576-322 не подтверждены."
    }
}

class FirmwareCompatibilityEvaluator {

    fun evaluate(
        fileName: String,
        fileSizeBytes: Long?,
        packageInfo: FirmwarePackage?,
        device: FirmwareDeviceContext,
        signatures: List<FirmwareSignatureHit> = emptyList(),
        analyzedFully: Boolean = true
    ): CompatibilityReport {
        val checks = mutableListOf<FirmwareCheck>()
        val warnings = mutableListOf<String>()

        if (fileSizeBytes != null && fileSizeBytes == 0L) {
            return CompatibilityReport(
                status = FirmwareCompatibilityStatus.DAMAGED,
                reason = "Файл пуст. Разбор невозможен.",
                checks = listOf(
                    FirmwareCheck(
                        title = "Размер файла",
                        detail = "0 байт.",
                        level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
                        passed = false
                    )
                ),
                warnings = mutableListOf()
            )
        }

        checks += FirmwareCheck(
            title = "Размер файла",
            detail = when (fileSizeBytes) {
                null -> "Размер в метаданных отсутствует. Файл прочитан потоком."
                else -> "$fileSizeBytes байт."
            },
            level = if (fileSizeBytes == null) EvidenceLevel.NOT_ESTABLISHED
            else EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
            passed = fileSizeBytes != null
        )

        if (signatures.isNotEmpty()) {
            checks += FirmwareCheck(
                title = "Найденные сигнатуры",
                detail = signatures.take(8).joinToString(", ") { "${it.name} @ ${it.offset}" },
                level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
                passed = true
            )
        }

        if (packageInfo == null || packageInfo.format == FirmwarePackageFormat.UNKNOWN) {
            checks += FirmwareCheck(
                title = "Структура пакета",
                detail = packageInfo?.problems?.joinToString(" ").orEmpty().ifBlank { "Формат не распознан." },
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = false
            )
            return CompatibilityReport(
                status = FirmwareCompatibilityStatus.UNKNOWN_FORMAT,
                reason = "Формат контейнера не распознан. Неизвестный формат не считается совместимым.",
                checks = checks,
                warnings = warnings
            )
        }

        checks += FirmwareCheck(
            title = "Структура пакета",
            detail = "${packageInfo.format.label}, разделов: ${packageInfo.partitions.size}.",
            level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
            passed = packageInfo.partitions.isNotEmpty()
        )

        val crcProblem = packageInfo.partitions.any {
            it.headerCrc == CrcStatus.MISMATCH || it.blockCrc == CrcStatus.MISMATCH
        }
        checks += FirmwareCheck(
            title = "Контрольные суммы",
            detail = if (crcProblem) "CRC заголовка или блоков не совпадает." else "CRC заголовков и блоков совпадают.",
            level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
            passed = !crcProblem
        )
        if (crcProblem) {
            return CompatibilityReport(
                status = FirmwareCompatibilityStatus.DAMAGED,
                reason = "Файл повреждён: CRC не совпадает. Такой файл нельзя считать совместимым.",
                checks = checks,
                warnings = mutableListOf("CRC не совпадает. Файл изменён после сборки или скачан с ошибкой.")
            )
        }

        val reportedModel = normalizeModel(device.model)
        val modelInName = MODEL_REGEX.find(fileName)?.value?.uppercase()
        val modelCheck = when {
            reportedModel == null -> FirmwareCheck(
                title = "Модель устройства",
                detail = "Модель роутера не определена: сравнивать не с чем.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
            modelInName == null -> FirmwareCheck(
                title = "Модель в имени файла",
                detail = "Имя файла не содержит модель вида E5576-322. Идентификатор модели внутри " +
                    "контейнера не подтверждён.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
            modelInName == reportedModel -> FirmwareCheck(
                title = "Модель в имени файла",
                detail = "Имя файла: $modelInName, роутер: $reportedModel. Имя файла не является подписью.",
                level = EvidenceLevel.HYPOTHESIS,
                passed = true
            )
            else -> FirmwareCheck(
                title = "Модель в имени файла",
                detail = "Имя файла: $modelInName, роутер: $reportedModel.",
                level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
                passed = false
            )
        }
        checks += modelCheck
        if (modelCheck.passed == false) {
            return CompatibilityReport(
                status = FirmwareCompatibilityStatus.MODEL_MISMATCH,
                reason = "Файл относится к другой модели ($modelInName). Установка может вывести роутер из строя.",
                checks = checks,
                warnings = mutableListOf("Совместимые модели не взаимозаменяемы, даже на общей платформе.")
            )
        }

        val expectedPlatforms = platformsOf(reportedModel ?: device.model)
        val filePlatform = packageInfo.platform
        val platformCheck = when {
            filePlatform == null || expectedPlatforms.isEmpty() -> FirmwareCheck(
                title = "Платформа",
                detail = "Платформа файла: ${filePlatform ?: "не найдена"}, " +
                    "ожидаемая для устройства: ${expectedPlatforms.joinToString("/").ifBlank { "не определена" }}.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
            expectedPlatforms.any { it.equals(filePlatform, ignoreCase = true) } -> FirmwareCheck(
                title = "Платформа",
                detail = "Платформа файла: $filePlatform. Для семейства E5576 ожидается " +
                    "${expectedPlatforms.joinToString("/")}; связь E5576-322 с этой платформой — гипотеза.",
                level = EvidenceLevel.HYPOTHESIS,
                passed = true
            )
            else -> FirmwareCheck(
                title = "Платформа",
                detail = "Платформа файла: $filePlatform, ожидается ${expectedPlatforms.joinToString("/")}.",
                level = EvidenceLevel.HYPOTHESIS,
                passed = false
            )
        }
        checks += platformCheck
        if (platformCheck.passed == false) {
            return CompatibilityReport(
                status = FirmwareCompatibilityStatus.PLATFORM_MISMATCH,
                reason = "Платформа файла не совпадает с платформой устройства.",
                checks = checks,
                warnings = mutableListOf("Прошивка другой платформы не устанавливается на это устройство.")
            )
        }

        val signature = packageInfo.signature
        checks += FirmwareCheck(
            title = "Цифровая подпись",
            detail = if (signature.present) {
                "Хвостовой блок ${signature.sizeBytes} байт. Содержимое не проверено: ключ E5576-322 неизвестен."
            } else {
                "Блок подписи не найден."
            },
            level = EvidenceLevel.NOT_ESTABLISHED,
            passed = null
        )
        warnings += "Подпись не проверена, поэтому полная совместимость не подтверждается."

        if (!analyzedFully) {
            warnings += "Прочитана только часть файла: CRC и разделы не проверены."
            return CompatibilityReport(
                status = FirmwareCompatibilityStatus.INSUFFICIENT_DATA,
                reason = "Файл прочитан не полностью. Совместимость не установлена.",
                checks = checks,
                warnings = warnings
            )
        }

        val version = packageInfo.firmwareVersion
        val currentVersion = device.firmwareVersion
        if (version != null && currentVersion != null) {
            checks += FirmwareCheck(
                title = "Версия",
                detail = if (version == currentVersion) {
                    "Версия в файле совпадает с установленной ($version)."
                } else {
                    "Версия в файле: $version, установлена: $currentVersion."
                },
                level = EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
                passed = version != currentVersion
            )
            if (version == currentVersion) {
                warnings += "Такая версия уже установлена. Обновление ничего не изменит."
            }
        } else {
            checks += FirmwareCheck(
                title = "Версия",
                detail = "Версия файла: ${version ?: "не найдена"}, установленная: ${currentVersion ?: "не определена"}.",
                level = EvidenceLevel.NOT_ESTABLISHED,
                passed = null
            )
        }

        val modelProven = modelCheck.passed == true
        val status = when {
            modelProven && version != null && signature.present ->
                FirmwareCompatibilityStatus.PARTIALLY_CONFIRMED
            modelProven && version != null ->
                FirmwareCompatibilityStatus.NOT_ESTABLISHED
            else -> FirmwareCompatibilityStatus.INSUFFICIENT_DATA
        }
        val reason = when (status) {
            FirmwareCompatibilityStatus.PARTIALLY_CONFIRMED ->
                "Контейнер цел, модель и версия совпадают с устройством. Подпись и способ установки не " +
                    "подтверждены, поэтому установка по-прежнему заблокирована."
            FirmwareCompatibilityStatus.NOT_ESTABLISHED ->
                "Контейнер цел, модель в имени файла совпадает. Блок подписи не найден, полная " +
                    "совместимость не установлена."
            else ->
                "Данных недостаточно: модель или версия не определены."
        }

        return CompatibilityReport(
            status = status,
            reason = reason,
            checks = checks,
            warnings = warnings
        )
    }

    companion object {

        /**
         * Platforms expected for a device name.
         *
         * Only the E5576 family is mapped, and the mapping is [EvidenceLevel.HYPOTHESIS]: the
         * community reports Balong V7R11 / Hi6921 for this family. No other model is guessed.
         */
        fun platformsOf(model: String?): Set<String> {
            val normalized = normalizeModel(model) ?: return emptySet()
            return when {
                normalized.startsWith("E5576-") -> setOf("BV7R11HS", "BV7R11")
                else -> emptySet()
            }
        }
    }
}

/** One place for the model text rules. */
internal val MODEL_REGEX = Regex("""(?i)E\d{4}-\d{3}(?!\d)""")

internal fun normalizeModel(raw: String?): String? {
    val text = raw?.trim()?.uppercase() ?: return null
    if (text.isEmpty()) return null
    return MODEL_REGEX.find(text)?.value?.uppercase() ?: text
}
