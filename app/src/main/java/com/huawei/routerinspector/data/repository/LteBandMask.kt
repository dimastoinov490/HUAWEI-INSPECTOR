package com.huawei.routerinspector.data.repository

object LteBandMask {
    private val bandValues = linkedMapOf(
        "B1" to 0x1L,
        "B3" to 0x4L,
        "B7" to 0x40L,
        "B8" to 0x80L,
        "B20" to 0x80000L,
        "B38" to 0x2000000000L,
        "B40" to 0x8000000000L,
        "ALL" to 0x7fffffffffffffffL,
        "ALL_BANDS" to 0x7fffffffffffffffL
    )

    fun valueForBand(band: String): Long? {
        val normalized = band.trim().uppercase()
        val key = if (normalized.startsWith("B")) normalized else "B$normalized"
        return bandValues[key] ?: bandValues[normalized]
    }

    fun calculate(bands: Collection<String>): String {
        var mask = 0L
        bands.forEach { band ->
            val value = valueForBand(band)
            if (value != null) mask = mask or value
        }
        if (mask == 0L && bands.any { it.contains("all", ignoreCase = true) }) {
            mask = 0x7fffffffffffffffL
        }
        return mask.toString(16)
    }


    fun calculate(vararg bands: String): String = calculate(bands.toList())

    fun calculateLteBandMask(bands: Collection<String>): String = calculate(bands)

    fun lteBandMask(bands: Collection<String>): String = calculate(bands)
}

fun calculateLteBandMask(bands: Collection<String>): String = LteBandMask.calculate(bands)
fun calculateLteBandMask(vararg bands: String): String = LteBandMask.calculate(bands.toList())

fun lteBandMask(bands: Collection<String>): String = LteBandMask.calculate(bands)
fun lteBandMask(vararg bands: String): String = LteBandMask.calculate(bands.toList())
