package com.huawei.routerinspector.backup

import java.io.InputStream
import java.util.Locale

/**
 * Comparison of two backup files.
 *
 * The comparison shows differences only. Equal size, equal header bytes or an equal string set do
 * not prove that the files come from the same device or that a file can be restored.
 */
object BackupComparison {

    private const val MAX_STRINGS = 300

    fun compare(
        left: NvramAnalysis,
        right: NvramAnalysis,
        byteDiff: BackupByteDiffResult? = null
    ): BackupComparisonResult {
        val fields = mutableListOf<BackupFieldDiff>()
        fun add(name: String, a: String?, b: String?) {
            fields += BackupFieldDiff(name, a, b, a == b)
        }
        add("Контейнер", left.container.label, right.container.label)
        add("Вид", left.kind.label, right.kind.label)
        add("Размер", left.sizeBytes.toString(), right.sizeBytes.toString())
        add("SHA-256", left.sha256, right.sha256)
        add(
            "Энтропия",
            String.format(Locale.US, "%.2f", left.entropyBits),
            String.format(Locale.US, "%.2f", right.entropyBits)
        )
        add("Целостность", left.integrity.label, right.integrity.label)
        add("Строк", left.strings.size.toString(), right.strings.size.toString())
        add(
            "Идентификаторы",
            left.deviceHints.joinToString(", ").ifBlank { "нет" },
            right.deviceHints.joinToString(", ").ifBlank { "нет" }
        )
        add(
            "Обёртка base64",
            if (left.base64Wrapped) "есть" else "нет",
            if (right.base64Wrapped) "есть" else "нет"
        )

        val leftStrings = left.strings.map { it.text }.take(MAX_STRINGS).toSet()
        val rightStrings = right.strings.map { it.text }.take(MAX_STRINGS).toSet()

        val sizeEqual = left.sizeBytes == right.sizeBytes
        val shaEqual = left.sha256.isNotBlank() && left.sha256 == right.sha256
        val summary = buildString {
            append(
                if (shaEqual) "Файлы побайтово совпадают (одинаковый SHA-256). "
                else "Файлы различаются. "
            )
            append(if (sizeEqual) "Размер одинаковый. " else "Размер разный. ")
            append("Различий в строках: ${leftStrings.union(rightStrings).size - leftStrings.intersect(rightStrings).size}.")
            if (byteDiff != null) {
                append(
                    if (byteDiff.ranges.isEmpty()) " Побайтовое сравнение: различий нет."
                    else " Областей различий: ${byteDiff.ranges.size}."
                )
            }
        }
        val warnings = mutableListOf(
            "Сравнение не доказывает, что копия подходит для восстановления.",
            "Секретные значения в строках замаскированы до сравнения."
        )
        if (byteDiff != null) {
            warnings += "Совпадение размеров областей не связывает байты с конкретными настройками."
            if (byteDiff.truncated) {
                warnings += "Побайтовое сравнение остановлено на лимите; остаток файлов не сравнивался."
            }
        }

        return BackupComparisonResult(
            leftFileName = left.fileName,
            rightFileName = right.fileName,
            sizeEqual = sizeEqual,
            shaEqual = shaEqual,
            fields = fields,
            onlyInLeft = (leftStrings - rightStrings).take(20).toList(),
            onlyInRight = (rightStrings - leftStrings).take(20).toList(),
            summary = summary,
            warnings = warnings,
            byteRanges = byteDiff?.ranges.orEmpty(),
            comparedBytes = byteDiff?.comparedBytes ?: 0L,
            byteScanTruncated = byteDiff?.truncated == true
        )
    }
}

/**
 * Byte-level comparison of two files.
 *
 * It reads both files once, in parallel, and keeps only the ranges that differ. A range is a
 * measured fact: "these bytes are not equal". It is not an interpretation of any setting, because
 * no field layout of `nvram.bak` is confirmed.
 */
object BackupByteDiff {

    /** Stop after this many bytes; two 27 KB files fit easily. */
    const val MAX_SCAN_BYTES = 8L * 1024 * 1024

    /** Upper bound of reported ranges. */
    const val MAX_RANGES = 64

    /** Upper bound of bytes shown for one range. */
    const val MAX_RANGE_BYTES = 32

    fun compare(
        left: InputStream,
        right: InputStream,
        maxBytes: Long = MAX_SCAN_BYTES
    ): BackupByteDiffResult {
        var offset = 0L
        var compared = 0L
        var truncated = false
        var equal = true
        val ranges = mutableListOf<BackupByteRange>()
        var currentStart = -1L
        var currentLength = 0
        var currentLeft = mutableListOf<Int>()
        var currentRight = mutableListOf<Int>()
        var stopped = false

        fun flush() {
            if (currentStart < 0) return
            ranges += BackupByteRange(
                offset = currentStart,
                length = currentLength,
                leftHex = currentLeft.joinToString(" ") { "%02X".format(it) },
                rightHex = currentRight.joinToString(" ") { "%02X".format(it) }
            )
            currentStart = -1L
            currentLength = 0
            currentLeft = mutableListOf()
            currentRight = mutableListOf()
        }

        val leftBuffer = ByteArray(64 * 1024)
        val rightBuffer = ByteArray(64 * 1024)
        left.use { leftStream ->
            right.use { rightStream ->
                while (!stopped) {
                    val leftRead = leftStream.read(leftBuffer)
                    val rightRead = rightStream.read(rightBuffer)
                    if (leftRead <= 0 && rightRead <= 0) break
                    val count = maxOf(leftRead, rightRead)
                    val remaining = (maxBytes - offset).coerceAtLeast(0L)
                    val comparedCount = minOf(count.toLong(), remaining).toInt()
                    if (comparedCount < count) truncated = true
                    var processedCount = 0
                    for (index in 0 until comparedCount) {
                        val a = if (index < leftRead) leftBuffer[index].toInt() and 0xFF else -1
                        val b = if (index < rightRead) rightBuffer[index].toInt() and 0xFF else -1
                        if (a == b) {
                            flush()
                        } else {
                            equal = false
                            if (currentStart < 0) {
                                if (ranges.size >= MAX_RANGES) {
                                    truncated = true
                                    stopped = true
                                    break
                                }
                                currentStart = offset + index
                            }
                            currentLength++
                            if (currentLeft.size < MAX_RANGE_BYTES) {
                                currentLeft += a
                                currentRight += b
                            }
                        }
                        processedCount++
                    }
                    compared += processedCount
                    offset += processedCount
                    if (truncated || leftRead <= 0 && rightRead <= 0) break
                }
                flush()
            }
        }
        return BackupByteDiffResult(
            comparedBytes = compared,
            ranges = ranges,
            identicalPrefix = ranges.isEmpty(),
            truncated = truncated,
            equalFiles = equal && !truncated
        )
    }
}
