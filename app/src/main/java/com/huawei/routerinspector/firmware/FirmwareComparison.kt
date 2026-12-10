package com.huawei.routerinspector.firmware

/**
 * Side-by-side comparison of two local BIN analyses.
 *
 * A similar structure is NOT compatibility. The report says what is equal and what is different;
 * it never upgrades the verdict of either file.
 */
enum class ComparisonStatus(val labelRu: String) {
    SAME("Совпадает"),
    DIFFERENT("Отличается"),
    UNKNOWN("Нет данных")
}

data class FirmwareFieldDiff(
    val field: String,
    val left: String?,
    val right: String?,
    val status: ComparisonStatus
)

data class FirmwarePartitionDiff(
    val code: String,
    val leftSize: Long?,
    val rightSize: Long?,
    val leftCrc: CrcStatus?,
    val rightCrc: CrcStatus?,
    val status: ComparisonStatus
)

data class FirmwareComparisonResult(
    val leftFileName: String,
    val rightFileName: String,
    val fields: List<FirmwareFieldDiff>,
    val partitions: List<FirmwarePartitionDiff>,
    val onlyInLeft: List<String>,
    val onlyInRight: List<String>,
    val summary: String,
    val warnings: List<String>,
    /** Always false in this wave: a comparison cannot prove that a file is installable. */
    val compatibilityProven: Boolean = false
) {
    val identical: Boolean
        get() = fields.all { it.status == ComparisonStatus.SAME } &&
            partitions.all { it.status == ComparisonStatus.SAME } &&
            onlyInLeft.isEmpty() && onlyInRight.isEmpty()
}

object FirmwareComparison {

    fun compare(left: FirmwareAnalysisResult, right: FirmwareAnalysisResult): FirmwareComparisonResult {
        val leftPackage = left.packageInfo
        val rightPackage = right.packageInfo

        val fields = listOf(
            fieldDiff("Размер файла", left.file.sizeBytes.toString(), right.file.sizeBytes.toString()),
            fieldDiff("SHA-256", left.file.sha256, right.file.sha256),
            fieldDiff("Формат", leftPackage?.format?.label, rightPackage?.format?.label),
            fieldDiff("Платформа", leftPackage?.platform, rightPackage?.platform),
            fieldDiff("Версия", leftPackage?.firmwareVersion, rightPackage?.firmwareVersion),
            fieldDiff("Дата сборки", leftPackage?.buildDate, rightPackage?.buildDate),
            fieldDiff(
                "Разделов",
                leftPackage?.partitions?.size?.toString(),
                rightPackage?.partitions?.size?.toString()
            ),
            fieldDiff(
                "Блок подписи",
                leftPackage?.let { it.signature.sizeBytes?.toString() ?: "нет" },
                rightPackage?.let { it.signature.sizeBytes?.toString() ?: "нет" }
            ),
            fieldDiff("Итог проверки", left.verdict.label, right.verdict.label)
        )

        val leftPartitions = leftPackage?.partitions.orEmpty().associateBy { it.partitionCode }
        val rightPartitions = rightPackage?.partitions.orEmpty().associateBy { it.partitionCode }
        val codes = (leftPartitions.keys + rightPartitions.keys).sorted()
        val partitionDiffs = codes.map { code ->
            val a = leftPartitions[code]
            val b = rightPartitions[code]
            FirmwarePartitionDiff(
                code = "0x%06X".format(code),
                leftSize = a?.payloadSize,
                rightSize = b?.payloadSize,
                leftCrc = a?.blockCrc,
                rightCrc = b?.blockCrc,
                status = when {
                    a == null || b == null -> ComparisonStatus.DIFFERENT
                    a.payloadSize == b.payloadSize &&
                        a.compression == b.compression &&
                        a.blockCrc == b.blockCrc -> ComparisonStatus.SAME
                    else -> ComparisonStatus.DIFFERENT
                }
            )
        }

        val onlyInLeft = leftPartitions.keys.filter { it !in rightPartitions }.map { "0x%06X".format(it) }
        val onlyInRight = rightPartitions.keys.filter { it !in leftPartitions }.map { "0x%06X".format(it) }

        val differentFields = fields.count { it.status == ComparisonStatus.DIFFERENT }
        val differentPartitions = partitionDiffs.count { it.status == ComparisonStatus.DIFFERENT }
        val summary = when {
            left.file.sha256 == right.file.sha256 -> "Файлы идентичны по SHA-256."
            differentFields == 0 && differentPartitions == 0 && onlyInLeft.isEmpty() && onlyInRight.isEmpty() ->
                "Метаданные и разделы совпадают, но SHA-256 различается: содержимое файлов не одинаково."
            else -> "Различаются полей: $differentFields, разделов: $differentPartitions, " +
                "только слева: ${onlyInLeft.size}, только справа: ${onlyInRight.size}."
        }

        val warnings = buildList {
            add("Совпадение структуры не доказывает совместимость с E5576-322.")
            if (left.verdict != right.verdict) {
                add("Итоговые проверки файлов различаются: ${left.verdict.label} / ${right.verdict.label}.")
            }
            if (left.file.sha256 == right.file.sha256 && left.file.fileName != right.file.fileName) {
                add("Файлы одинаковы по содержимому, но названы по-разному.")
            }
        }

        return FirmwareComparisonResult(
            leftFileName = left.file.fileName,
            rightFileName = right.file.fileName,
            fields = fields,
            partitions = partitionDiffs,
            onlyInLeft = onlyInLeft,
            onlyInRight = onlyInRight,
            summary = summary,
            warnings = warnings
        )
    }

    private fun fieldDiff(field: String, left: String?, right: String?): FirmwareFieldDiff {
        val status = when {
            left == null && right == null -> ComparisonStatus.SAME
            left == null || right == null -> ComparisonStatus.UNKNOWN
            left == right -> ComparisonStatus.SAME
            else -> ComparisonStatus.DIFFERENT
        }
        return FirmwareFieldDiff(field = field, left = left, right = right, status = status)
    }
}
