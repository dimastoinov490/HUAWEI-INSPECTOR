package com.huawei.routerinspector.backup

import java.util.Locale

/**
 * Comparison of two backup files.
 *
 * The comparison shows differences only. Equal size, equal header bytes or an equal string set do
 * not prove that the files come from the same device or that a file can be restored.
 */
object BackupComparison {

    private const val MAX_STRINGS = 300

    fun compare(left: NvramAnalysis, right: NvramAnalysis): BackupComparisonResult {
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
        }
        val warnings = mutableListOf(
            "Сравнение не доказывает, что копия подходит для восстановления.",
            "Секретные значения в строках замаскированы до сравнения."
        )

        return BackupComparisonResult(
            leftFileName = left.fileName,
            rightFileName = right.fileName,
            sizeEqual = sizeEqual,
            shaEqual = shaEqual,
            fields = fields,
            onlyInLeft = (leftStrings - rightStrings).take(20).toList(),
            onlyInRight = (rightStrings - leftStrings).take(20).toList(),
            summary = summary,
            warnings = warnings
        )
    }
}
