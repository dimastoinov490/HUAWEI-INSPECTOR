package com.huawei.routerinspector.data.repository

/**
 * LTE band-mask definitions and helpers kept in parity with the archived web implementation.
 *
 * These values describe the bands exposed by the E5576-322 research UI; they do not imply that
 * every band is supported by every firmware or operator. Unknown mask bits are preserved by
 * callers and are not presented as known bands.
 */
data class LteBandDefinition(
    val id: String,
    val label: String,
    val frequency: String,
    val bit: Long
)

object LteBandMask {
    private const val ALL_MASK: Long = 0x7fffffffffffffffL

    val supportedBands: List<LteBandDefinition> = listOf(
        LteBandDefinition("B1", "B1 (2100 МГц)", "2100 MHz FDD", 0x1L),
        LteBandDefinition("B3", "B3 (1800 МГц)", "1800 MHz FDD", 0x4L),
        LteBandDefinition("B7", "B7 (2600 МГц)", "2600 MHz FDD", 0x40L),
        LteBandDefinition("B8", "B8 (900 МГц)", "900 MHz FDD", 0x80L),
        LteBandDefinition("B20", "B20 (800 МГц)", "800 MHz FDD", 0x80000L),
        LteBandDefinition("B38", "B38 (2600 TDD)", "2600 MHz TDD", 0x2000000000L),
        LteBandDefinition("B40", "B40 (2300 TDD)", "2300 MHz TDD", 0x8000000000L)
    )

    const val ALL_BANDS_HEX: String = "7fffffffffffffff"

    private val bandValues: Map<String, Long> =
        supportedBands.associate { it.id to it.bit } +
            mapOf("ALL" to ALL_MASK, "ALL_BANDS" to ALL_MASK)

    fun valueForBand(band: String): Long? {
        val normalized = band.trim().uppercase()
        val key = if (normalized.startsWith("B")) normalized else "B$normalized"
        return bandValues[key] ?: bandValues[normalized]
    }

    /**
     * Mirrors the web implementation: an empty or unrecognized selection resolves to the
     * all-bands mask rather than the invalid zero mask.
     */
    fun calculate(bands: Collection<String>): String {
        var mask = 0L
        bands.forEach { band ->
            val value = valueForBand(band)
            if (value != null) mask = mask or value
        }
        if (mask == 0L && bands.any { it.contains("all", ignoreCase = true) }) {
            mask = ALL_MASK
        }
        if (mask == 0L) mask = ALL_MASK
        return mask.toString(16)
    }

    fun calculate(vararg bands: String): String = calculate(bands.toList())

    fun calculateLteBandMask(bands: Collection<String>): String = calculate(bands)

    fun lteBandMask(bands: Collection<String>): String = calculate(bands)

    /** Decode the known bands selected by a router-provided hexadecimal mask. */
    fun decodeSelectedBands(hexMask: String?): List<String> {
        val raw = hexMask?.trim()?.removePrefix("0x")?.removePrefix("0X") ?: return emptyList()
        if (raw.isEmpty() || !raw.matches(Regex("^[0-9a-fA-F]+$"))) return emptyList()
        val value = raw.toLongOrNull(16) ?: return emptyList()
        if ((value and ALL_MASK) == ALL_MASK) return listOf("ALL")
        return supportedBands.filter { (value and it.bit) == it.bit }.map { it.id }
    }

    /** Human-readable summary matching the web UI behavior. */
    fun formatBandMaskSummary(hexMask: String?): String {
        val decoded = decodeSelectedBands(hexMask)
        if (decoded.isEmpty()) return hexMask?.trim()?.takeIf { it.isNotEmpty() } ?: "Авто"
        if (decoded.contains("ALL")) return "Все диапазоны (Авто)"
        return decoded.joinToString(", ")
    }
}

fun calculateLteBandMask(bands: Collection<String>): String = LteBandMask.calculate(bands)
fun calculateLteBandMask(vararg bands: String): String = LteBandMask.calculate(bands.toList())
fun lteBandMask(bands: Collection<String>): String = LteBandMask.calculate(bands)
fun lteBandMask(vararg bands: String): String = LteBandMask.calculate(bands.toList())
