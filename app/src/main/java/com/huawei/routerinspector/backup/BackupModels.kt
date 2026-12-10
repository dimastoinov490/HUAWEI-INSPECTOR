package com.huawei.routerinspector.backup

import com.huawei.routerinspector.hilink.EvidenceLevel

/**
 * Models of the local backup research.
 *
 * The app reads a file that the user saved from the router WebUI. It never sends the file back,
 * never restores it and never claims that the format is decrypted. Every label below says what
 * was measured and what stays unknown.
 */

enum class BackupContainer(val label: String) {
    HUAWEI_XML_CONFIG("XML-документ (текст)"),
    HUAWEI_BINARY_CANDIDATE("Двоичный контейнер Huawei (кандидат)"),
    GZIP("GZIP"),
    ZIP("ZIP"),
    PLAIN_TEXT("Обычный текст"),
    UNKNOWN("Формат не распознан")
}

enum class BackupKind(val label: String) {
    CONFIGURATION_BACKUP("Резервная копия конфигурации"),
    USER_DATA("Пользовательские данные"),
    FIRMWARE_IMAGE("Образ прошивки"),
    MEMORY_DUMP("Полный дамп памяти"),
    UNKNOWN("Вид не установлен")
}

/** How the file reacts to a CRC32 test. A mismatch does not prove damage. */
enum class IntegrityVerdict(val label: String) {
    CRC32_TRAILER_MATCH("CRC32 в конце файла совпадает"),
    CRC32_TRAILER_MISMATCH("CRC32 в конце файла не совпадает"),
    CRC32_PREFIX_MATCH("CRC32 в начале файла совпадает"),
    NO_CHECKSUM_FOUND("Контрольная сумма не найдена"),
    TOO_SMALL("Файл слишком мал для проверки"),
    NOT_EVALUATED("Не проверялось")
}

data class EntropyBlock(
    val offset: Long,
    val sizeBytes: Int,
    val bits: Double
)

data class NvramString(
    val offset: Long,
    val encoding: String,
    val text: String,
    val redacted: Boolean
)

data class NvramFinding(
    val title: String,
    val detail: String,
    val level: EvidenceLevel,
    /** null = measured fact without a pass/fail meaning. */
    val passed: Boolean? = null
)

data class NvramFieldProbe(
    val offset: Long,
    val rawHex: String,
    val interpretation: String
)

/** One record of a possible TLV layout. The layout is a hypothesis, not a confirmed format. */
data class BackupTlvRecord(
    val offset: Long,
    val type: Int,
    val length: Int
)

/** A known Huawei container layout that the head bytes resemble. A match is a hypothesis. */
data class ContainerProfileMatch(
    val name: String,
    val level: EvidenceLevel,
    val detail: String
)

data class NvramAnalysis(
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val container: BackupContainer,
    val kind: BackupKind,
    val entropyBits: Double,
    val entropyBlocks: List<EntropyBlock>,
    val totalBlocks: Int,
    val printableRatio: Double,
    val headHex: String,
    val fields: List<NvramFieldProbe>,
    val strings: List<NvramString>,
    val stringsLimitedToHead: Boolean,
    val deviceHints: List<String>,
    val integrity: IntegrityVerdict,
    val encryptedLikely: Boolean,
    val compressedLikely: Boolean,
    val findings: List<NvramFinding>,
    val conclusion: String,
    /** Always false in this wave: no password and no key were proven. */
    val decryptAttempted: Boolean = false,
    /** True when only the first part of a large file was kept for strings and probes. */
    val truncated: Boolean = false,
    val error: String? = null,
    /** True when the file is base64 text and the decoded bytes were analysed instead. */
    val base64Wrapped: Boolean = false,
    val decodedSizeBytes: Long? = null,
    val decodedSha256: String? = null,
    /** Known container layouts that the head bytes resemble; each one is a hypothesis. */
    val containerProfiles: List<ContainerProfileMatch> = emptyList(),
    /** Possible TLV records found in the head. Empty when no plausible sequence was found. */
    val possibleTlvRecords: List<BackupTlvRecord> = emptyList()
)

data class BackupEntry(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val importedAtMillis: Long,
    val note: String?
)

data class BackupFieldDiff(
    val field: String,
    val left: String?,
    val right: String?,
    val same: Boolean
)

/** One range where two files differ. Offsets are measured from the start of each file. */
data class BackupByteRange(
    val offset: Long,
    val length: Int,
    val leftHex: String,
    val rightHex: String
)

data class BackupByteDiffResult(
    val comparedBytes: Long,
    val ranges: List<BackupByteRange>,
    val identicalPrefix: Boolean,
    val truncated: Boolean,
    val equalFiles: Boolean
)

data class BackupComparisonResult(
    val leftFileName: String,
    val rightFileName: String,
    val sizeEqual: Boolean,
    val shaEqual: Boolean,
    val fields: List<BackupFieldDiff>,
    val onlyInLeft: List<String>,
    val onlyInRight: List<String>,
    val summary: String,
    val warnings: List<String>,
    /** Always false: an equal shape does not prove an equal device or a valid backup. */
    val compatibilityProven: Boolean = false,
    /** Byte-level ranges, when both files were read. Empty when the files were not read. */
    val byteRanges: List<BackupByteRange> = emptyList(),
    val comparedBytes: Long = 0L,
    val byteScanTruncated: Boolean = false
)

/**
 * Fixed statements of the backup research. The screen and the documents read the same text, so a
 * claim cannot drift between them.
 */
object BackupResearchNotes {

    const val FORMAT_LEVEL_NOTE =
        "Формат nvram.bak: зашифрованный контейнер заявлен пользователем. " +
            "Алгоритм, ключ и проверка целостности в исходниках WebUI E5576-322 не подтверждены."

    /** What public client libraries say about the file. No router of this model answered. */
    const val BASE64_NOTE =
        "По комментариям трёх открытых клиентов HiLink файл nvram.bak — это NVRAM-дамп в base64. " +
            "Приложение проверяет обёртку локально и, если она есть, разбирает байты после декодирования. " +
            "Уровень: PARTIALLY CONFIRMED, на E5576-322 не проверено."

    val decryptLevel: EvidenceLevel = EvidenceLevel.NOT_ESTABLISHED

    fun restoreBlockReason(): String =
        "Восстановление из файла не подключено: штатный обработчик импорта и формат не подтверждены. " +
            "Неверная запись в NVRAM может сделать роутер недоступным."

    fun passwordPolicy(): String =
        "Пароль администратора в приложении не проверяется и не хранится для расшифровки. " +
            "Приложение не перебирает пароли и не обходит защиту."

    fun requiredEvidence(): List<String> = listOf(
        "Файл nvram.bak с реального E5576-322 (около 27 КБ) и его SHA-256.",
        "Исходник страницы резервирования WebUI и её JavaScript (обработчик экспорта и импорта).",
        "Ответ роутера на скачивание копии: заголовки, имя файла, размер.",
        "Повторная копия с другим паролем администратора: сравнение покажет, входит ли пароль в ключ.",
        "Две копии с разными настройками: сравнение покажет, какие блоки меняются."
    )

    /** Honest list of what a base64 unwrap does and does not prove. */
    fun base64Limits(): List<String> = listOf(
        "Base64 — это кодирование, а не шифрование. Декодирование не даёт ключ.",
        "После декодирования байты могут быть снова зашифрованы или сжаты.",
        "Совпадение размера с 27 КБ не доказывает тот же формат."
    )
}
