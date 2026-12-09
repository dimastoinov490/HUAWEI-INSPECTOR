package com.huawei.routerinspector.firmware

/**
 * Reader for the Huawei Balong update BIN container.
 *
 * Evidence for the layout: `forth32/balongflash` (`ptable.h`, `ptable.c`, `util.c`) and the
 * `balong-toolkit/docs` map of a V7R11 image. The same layout is reported for the E5576 family
 * (V7R11 / Hi6921), but no E5576-322 file was analysed in this project, so every field is
 * reported with the level that the parser can actually support.
 *
 * Rules of this parser:
 *  - It never writes to the file and never extracts partitions.
 *  - A broken field stops the chain at that point and stays in [FirmwarePackage.problems].
 *  - It does not claim that a signature exists only because bytes remain: only the known
 *    balongflash signature lengths are reported, and never as verified.
 */
class FirmwareBinParser {

    fun parse(bytes: ByteArray): FirmwarePackage {
        val problems = mutableListOf<String>()
        if (bytes.size < PREFIX_BYTES + PARTITION_HEADER_BYTES) {
            return unknown(problems + "Файл короче заголовка контейнера (${bytes.size} байт).")
        }

        val magic = readIntLe(bytes, PREFIX_BYTES)
        if (magic != PARTITION_MAGIC) {
            return unknown(
                problems + "Сигнатура 0xA55AAA55 не найдена по смещению $PREFIX_BYTES " +
                    "(найдено 0x%08X).".format(magic)
            )
        }

        val dloadId = bytes[0].toInt() and 0xFF
        val partitions = mutableListOf<FirmwarePartition>()
        var offset: Long = PREFIX_BYTES.toLong()
        var tailStart: Long = bytes.size.toLong()

        while (offset + PARTITION_HEADER_BYTES <= bytes.size) {
            if (readIntLe(bytes, offset.toInt()) != PARTITION_MAGIC) {
                tailStart = offset
                break
            }
            val headerSize = readIntLe(bytes, offset.toInt() + 4)
            val payloadSize = readIntLe(bytes, offset.toInt() + 0x18).toLong() and 0xFFFFFFFFL
            val blockSize = readShortLe(bytes, offset.toInt() + 0x5E)

            if (headerSize < PARTITION_HEADER_BYTES) {
                problems += "Раздел ${partitions.size}: размер заголовка $headerSize меньше 98."
                tailStart = offset
                break
            }
            val imageOffset = offset + headerSize
            val imageEnd = imageOffset + payloadSize
            if (payloadSize <= 0L || imageEnd > bytes.size) {
                problems += "Раздел ${partitions.size}: размер данных $payloadSize выходит за конец файла."
                tailStart = offset
                break
            }

            val headerCrc = checkHeaderCrc(bytes, offset.toInt())
            val blockTableBytes = headerSize.toLong() - PARTITION_HEADER_BYTES
            val blocksExpected = if (blockSize > 0) {
                ((payloadSize + blockSize - 1) / blockSize).toInt()
            } else 0
            val blockResult = if (blockSize > 0 && blockTableBytes == blocksExpected * 2L) {
                checkBlockCrc(
                    bytes = bytes,
                    tableOffset = offset.toInt() + PARTITION_HEADER_BYTES,
                    imageOffset = imageOffset.toInt(),
                    payloadSize = payloadSize,
                    blockSize = blockSize
                )
            } else BlockCrcResult(CrcStatus.NOT_AVAILABLE, 0, 0)

            val versionRaw = readAscii(bytes, offset.toInt() + 0x3C, 32)
            val (platform, version) = splitVersion(versionRaw)
            val code = readIntLe(bytes, offset.toInt() + 0x14)

            partitions += FirmwarePartition(
                index = partitions.size,
                headerOffset = offset,
                headerSizeBytes = headerSize,
                partitionCode = code,
                partitionName = PARTITION_NAMES[code],
                payloadOffset = imageOffset,
                payloadSize = payloadSize,
                compression = detectCompression(bytes, imageOffset.toInt(), payloadSize.toInt()),
                versionRaw = versionRaw,
                platform = platform,
                firmwareVersion = version,
                compatibilityCode = readAscii(bytes, offset.toInt() + 0x0C, 8),
                buildDate = readAscii(bytes, offset.toInt() + 0x1C, 16),
                buildTime = readAscii(bytes, offset.toInt() + 0x2C, 16),
                headerCrc = headerCrc,
                blockCrc = blockResult.status,
                blocksExpected = blocksExpected,
                blocksChecked = blockResult.checked,
                blocksMismatched = blockResult.mismatched
            )

            val next = imageEnd + ((4 - (imageEnd % 4)) % 4)
            if (next <= offset) {
                problems += "Раздел ${partitions.size - 1}: нулевой шаг цепочки, разбор остановлен."
                tailStart = imageEnd
                break
            }
            offset = next
            tailStart = offset
        }

        if (partitions.isEmpty()) {
            problems += "Разделы не найдены."
        }

        val tailBytes: Long = (bytes.size.toLong() - tailStart).coerceAtLeast(0L)
        val signature = detectSignature(tailBytes)

        return FirmwarePackage(
            format = FirmwarePackageFormat.BALONG_BIN,
            prefixBytes = PREFIX_BYTES,
            dloadId = dloadId,
            partitions = partitions,
            tailBytes = tailBytes,
            signature = signature,
            platform = partitions.firstNotNullOfOrNull { it.platform },
            firmwareVersion = partitions.firstNotNullOfOrNull { it.firmwareVersion },
            buildDate = partitions.firstNotNullOfOrNull { it.buildDate },
            problems = problems
        )
    }

    private fun unknown(problems: List<String>) = FirmwarePackage(
        format = FirmwarePackageFormat.UNKNOWN,
        prefixBytes = PREFIX_BYTES,
        dloadId = null,
        partitions = emptyList(),
        tailBytes = 0,
        signature = FirmwareSignature(false, null, "Формат не распознан, блок подписи не определён."),
        platform = null,
        firmwareVersion = null,
        buildDate = null,
        problems = problems
    )

    private fun checkHeaderCrc(bytes: ByteArray, headerOffset: Int): CrcStatus {
        val stored = readShortLe(bytes, headerOffset + 0x5C)
        var crc = 0xFFFF
        for (i in 0 until PARTITION_HEADER_BYTES) {
            val value = if (i == 0x5C || i == 0x5D) 0 else bytes[headerOffset + i].toInt() and 0xFF
            crc = crc xor value
            repeat(8) {
                crc = if (crc and 1 != 0) (crc ushr 1) xor 0x8408 else crc ushr 1
            }
        }
        crc = crc.inv() and 0xFFFF
        return if (crc == stored) CrcStatus.VERIFIED else CrcStatus.MISMATCH
    }

    private data class BlockCrcResult(val status: CrcStatus, val checked: Int, val mismatched: Int)

    private fun checkBlockCrc(
        bytes: ByteArray,
        tableOffset: Int,
        imageOffset: Int,
        payloadSize: Long,
        blockSize: Int
    ): BlockCrcResult {
        val blocks = ((payloadSize + blockSize - 1) / blockSize).toInt()
        var mismatched = 0
        for (i in 0 until blocks) {
            val start = imageOffset + i * blockSize
            val end = minOf(imageOffset + payloadSize, (start + blockSize).toLong()).toInt()
            val computed = crc16(bytes, start, end)
            val stored = readShortLe(bytes, tableOffset + i * 2)
            if (computed != stored) mismatched++
        }
        return BlockCrcResult(
            status = if (mismatched == 0) CrcStatus.VERIFIED else CrcStatus.MISMATCH,
            checked = blocks,
            mismatched = mismatched
        )
    }

    private fun crc16(bytes: ByteArray, from: Int, to: Int): Int {
        var crc = 0xFFFF
        for (i in from until to) {
            crc = crc xor (bytes[i].toInt() and 0xFF)
            repeat(8) {
                crc = if (crc and 1 != 0) (crc ushr 1) xor 0x8408 else crc ushr 1
            }
        }
        return crc.inv() and 0xFFFF
    }

    private fun detectCompression(bytes: ByteArray, offset: Int, size: Int): FirmwareCompression {
        if (size < 2 || offset + 2 > bytes.size) return FirmwareCompression.UNKNOWN
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        if (b0 == 0x78 && b1 == 0xDA) return FirmwareCompression.ZLIB
        if (b0 == 0x5D && size >= 13 && offset + 13 <= bytes.size &&
            (5..12).all { (bytes[offset + it].toInt() and 0xFF) == 0xFF }
        ) {
            return FirmwareCompression.LZMA
        }
        return FirmwareCompression.NONE
    }

    private fun detectSignature(tailBytes: Long): FirmwareSignature = when (tailBytes.toInt()) {
        in KNOWN_SIGNATURE_SIZES -> FirmwareSignature(
            present = true,
            sizeBytes = tailBytes.toInt(),
            note = "Хвост совпадает по размеру с известным блоком подписи balongflash. " +
                "Подпись не проверена: ключ и алгоритм для E5576-322 не подтверждены."
        )
        else -> FirmwareSignature(
            present = false,
            sizeBytes = null,
            note = if (tailBytes == 0L) {
                "После последнего раздела нет данных: блок подписи не найден."
            } else {
                "Хвост $tailBytes байт не совпадает с известными размерами блока подписи. " +
                    "Наличие подписи не установлено."
            }
        )
    }

    private fun splitVersion(raw: String?): Pair<String?, String?> {
        if (raw.isNullOrBlank()) return null to null
        val parts = raw.split(':').map { it.trim() }.filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> null to null
            parts.size == 1 -> null to parts[0]
            else -> parts[0] to parts[1]
        }
    }

    private fun readAscii(bytes: ByteArray, offset: Int, length: Int): String? {
        if (offset < 0 || offset + length > bytes.size) return null
        val end = (offset until offset + length).firstOrNull { bytes[it] == 0.toByte() } ?: (offset + length)
        val text = String(bytes, offset, end - offset, Charsets.US_ASCII).trim()
        return text.ifEmpty { null }
    }

    private fun readIntLe(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun readShortLe(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    companion object {
        const val PREFIX_BYTES = 0x5C
        const val PARTITION_HEADER_BYTES = 98
        const val PARTITION_MAGIC = 0xA55AAA55.toInt()

        /** Signature lengths recognised by `signver.c` of balongflash. */
        val KNOWN_SIGNATURE_SIZES = setOf(2958, 2694, 1110, 846, 3750)

        /**
         * Partition codes from balongflash `ptable.h`. A code outside this table is shown as a
         * number, not with an invented name.
         */
        val PARTITION_NAMES = mapOf(
            0x110000 to "Fastboot",
            0x200000 to "M3Boot_R11",
            0x90000 to "Kernel_R11",
            0x220000 to "VxWorks_R11",
            0x590000 to "System",
            0x100000 to "System",
            0x560000 to "WEBUI",
            0x5B0000 to "WEBUI",
            0x570000 to "APP",
            0x5A0000 to "APP",
            0x5C0000 to "CUST"
        )
    }
}
