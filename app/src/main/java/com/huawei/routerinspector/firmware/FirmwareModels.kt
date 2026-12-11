package com.huawei.routerinspector.firmware

import com.huawei.routerinspector.hilink.EvidenceLevel

/**
 * Result of reading one firmware file in the Firmware Manager.
 *
 * The models keep three things apart on purpose:
 *  - what the file contains (bytes, offsets),
 *  - what the evidence says (an [EvidenceLevel] for each claim),
 *  - what the app may do (nothing in this version: no transfer is connected).
 */

/** How well the container of a file is known. */
enum class FirmwarePackageFormat(val label: String) {
    BALONG_BIN("Balong BIN (A55AAA55)"),
    UNKNOWN("Неизвестный формат")
}

enum class FirmwareCompression(val label: String) {
    NONE("Без сжатия"),
    ZLIB("zlib (78 DA)"),
    LZMA("LZMA (5D … FF)"),
    UNKNOWN("Не определено")
}

enum class CrcStatus(val label: String) {
    VERIFIED("Совпадает"),
    MISMATCH("Не совпадает"),
    NOT_CHECKED("Не проверено"),
    NOT_AVAILABLE("Нет данных")
}

/**
 * Compatibility verdict.
 *
 * [UNKNOWN] is the default and it is not a pass: an unknown structure, an unknown model or an
 * unchecked signature never counts as compatible.
 */
enum class FirmwareVerdict(val label: String) {
    INCOMPATIBLE("Несовместим"),
    UNKNOWN("Не подтверждено"),
    LIKELY_COMPATIBLE("Похоже совместим (не доказано)")
}

/**
 * Verdict in the words of the task. [CONFIRMED] exists so the UI can show the target state, but
 * this wave never returns it: no signature and no install path are confirmed for E5576-322.
 */
enum class FirmwareCompatibilityStatus(val labelRu: String) {
    /** Needs a verified signature and a confirmed install path. Never returned today. */
    CONFIRMED("Совместимость подтверждена"),
    PARTIALLY_CONFIRMED("Совместимость частично подтверждена"),
    LIKELY("Совместимость вероятна, но не доказана"),
    NOT_ESTABLISHED("Совместимость не установлена"),
    MODEL_MISMATCH("Модель не совпадает"),
    PLATFORM_MISMATCH("Платформа не совпадает"),
    VERSION_UNKNOWN("Версия неизвестна"),
    UNKNOWN_FORMAT("Формат неизвестен"),
    DAMAGED("Файл повреждён"),
    INSUFFICIENT_DATA("Недостаточно данных")
}

data class FirmwarePartition(
    val index: Int,
    val headerOffset: Long,
    val headerSizeBytes: Int,
    val partitionCode: Int,
    val partitionName: String?,
    val payloadOffset: Long,
    val payloadSize: Long,
    val compression: FirmwareCompression,
    val versionRaw: String?,
    val platform: String?,
    val firmwareVersion: String?,
    val compatibilityCode: String?,
    val buildDate: String?,
    val buildTime: String?,
    val headerCrc: CrcStatus,
    val blockCrc: CrcStatus,
    val blocksExpected: Int,
    val blocksChecked: Int,
    val blocksMismatched: Int
) {
    val codeHex: String get() = "0x%06X".format(partitionCode)
}

/**
 * Signature block detection.
 *
 * Only the length of the trailing block is compared with the sizes that balongflash recognises.
 * The app does NOT verify the signature and never says that a signature is valid.
 */
data class FirmwareSignature(
    val present: Boolean,
    val sizeBytes: Int?,
    val note: String
)

data class FirmwarePackage(
    val format: FirmwarePackageFormat,
    val prefixBytes: Int,
    val dloadId: Int?,
    val partitions: List<FirmwarePartition>,
    val tailBytes: Long,
    val signature: FirmwareSignature,
    val platform: String?,
    val firmwareVersion: String?,
    val buildDate: String?,
    val problems: List<String>
)

data class FirmwareFileInfo(
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    /** Hex view of the file head. Null when the file was not read. */
    val headHex: String? = null,
    /** False when only the head was read (large file). */
    val analyzedFully: Boolean = true,
    /** False when the size came from the stream, not from the file metadata. */
    val sizeFromMetadata: Boolean = true
)

/** One statement of the report. [passed] = null means "not proven either way". */
data class FirmwareCheck(
    val title: String,
    val detail: String,
    val level: EvidenceLevel,
    val passed: Boolean? = null
)

data class FirmwareAnalysisResult(
    val file: FirmwareFileInfo,
    val packageInfo: FirmwarePackage?,
    val verdict: FirmwareVerdict,
    val verdictReason: String,
    val checks: List<FirmwareCheck>,
    val warnings: List<String>,
    val error: String? = null,
    val status: FirmwareCompatibilityStatus = FirmwareCompatibilityStatus.INSUFFICIENT_DATA,
    /** Formats found by magic bytes. A hit is not a working component. */
    val signatures: List<FirmwareSignatureHit> = emptyList(),
    /** False when the file was read as a stream and the size is not from the metadata. */
    val sizeKnownFromMetadata: Boolean = true
)

/** Device values that compatibility is checked against. */
data class FirmwareDeviceContext(
    val model: String?,
    val firmwareVersion: String?,
    val webUiVersion: String?
)

data class FirmwareHistoryEntry(
    val id: Long,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val firmwareVersion: String?,
    val platform: String?,
    val verdict: FirmwareVerdict,
    val checkedAtMillis: Long,
    val status: FirmwareCompatibilityStatus = FirmwareCompatibilityStatus.INSUFFICIENT_DATA
)

/**
 * Short text for the Firmware Manager screen: what the online-update research proved so far.
 * It is kept next to the parser so the UI and the report show the same labels.
 */
object FirmwareResearchNotes {

    val ONLINE_CHECK_LEVEL = EvidenceLevel.HYPOTHESIS
    val TRANSFER_LEVEL = EvidenceLevel.NOT_ESTABLISHED

    fun onlineUpdateSummary(): String = buildString {
        appendLine("Проверка новой версии: POST/GET /api/online-update/check-new-version — ${ONLINE_CHECK_LEVEL.code}.")
        appendLine("Статус обновления: GET /api/online-update/status — ${ONLINE_CHECK_LEVEL.code}.")
        appendLine("Список компонентов: GET /api/online-update/url-list — ${ONLINE_CHECK_LEVEL.code}.")
        appendLine("Локальная передача BIN через WebUI: ${TRANSFER_LEVEL.code}.")
        append("Передача прошивки в приложении не подключена.")
    }
}
