package com.huawei.routerinspector

import com.huawei.routerinspector.firmware.CrcStatus
import com.huawei.routerinspector.firmware.FirmwareAnalysisResult
import com.huawei.routerinspector.firmware.FirmwareAnalyzer
import com.huawei.routerinspector.firmware.FirmwareBinParser
import com.huawei.routerinspector.firmware.FirmwareCompatibilityStatus
import com.huawei.routerinspector.firmware.FirmwareCheck
import com.huawei.routerinspector.firmware.FirmwareDeviceContext
import com.huawei.routerinspector.firmware.FirmwareResearchNotes
import com.huawei.routerinspector.firmware.FirmwareVerdict
import com.huawei.routerinspector.firmware.InMemoryFirmwareRepository
import com.huawei.routerinspector.hilink.EvidenceLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the local BIN reader.
 *
 * The synthetic container is built by the test itself. It follows the layout that balongflash
 * documents, but it is NOT a real E5576-322 firmware: the tests check the parser logic only.
 */
class FirmwareAnalyzerUnitTest {

    private val analyzer = FirmwareAnalyzer()
    private val device = FirmwareDeviceContext(
        model = "E5576-322",
        firmwareVersion = "10.0.4.9(H695SP3C982)",
        webUiVersion = "10.0.5.1(W11SP1C7201)"
    )

    // ---- 1. correct BIN ---------------------------------------------------------------------

    @Test
    fun `valid balong bin is parsed with partitions crc platform and version`() {
        val bytes = buildBin()
        val result = analyzer.analyze("E5576-322_UPDATE_10.0.5.1.BIN", bytes, device)

        assertNotNull(result.packageInfo)
        val pkg = result.packageInfo!!
        assertEquals("BALONG_BIN", pkg.format.name)
        assertEquals(1, pkg.partitions.size)
        val partition = pkg.partitions.first()
        assertEquals("M3Boot_R11", partition.partitionName)
        assertEquals(CrcStatus.VERIFIED, partition.headerCrc)
        assertEquals(CrcStatus.VERIFIED, partition.blockCrc)
        assertEquals("BV7R11HS", pkg.platform)
        assertEquals("10.0.5.1(H695SP3C983)", pkg.firmwareVersion)
        assertEquals(2958, pkg.signature.sizeBytes)
        assertTrue(pkg.signature.present)
        assertEquals(FirmwareVerdict.LIKELY_COMPATIBLE, result.verdict)
    }

    // ---- 2. unknown header ------------------------------------------------------------------

    @Test
    fun `unknown header is not treated as a firmware package`() {
        val result = analyzer.analyze("custom.bin", ByteArray(512) { it.toByte() }, device)

        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
        assertEquals("UNKNOWN", result.packageInfo?.format?.name)
        val structure = result.checks.first { it.title == "Структура пакета" }
        assertEquals(EvidenceLevel.NOT_ESTABLISHED, structure.level)
        assertFalse(structure.passed ?: true)
    }

    // ---- 3. file size -----------------------------------------------------------------------

    @Test
    fun `file above the analysis limit is rejected before parsing`() {
        val small = FirmwareAnalyzer(maxAnalysisBytes = 32)
        val result = small.analyze("E5576-322.bin", buildBin(payloadSize = 128), device)

        assertNotNull(result.error)
        assertTrue(result.verdictReason.contains("32"))
        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
        assertNull(result.packageInfo)
        assertFalse(result.file.analyzedFully)
        assertEquals(FirmwareCompatibilityStatus.INSUFFICIENT_DATA, result.status)
        assertTrue(result.sizeKnownFromMetadata)
    }

    @Test
    fun `empty file is reported and never compatible`() {
        val result = analyzer.analyze("empty.bin", ByteArray(0), device)
        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
        assertEquals("Файл пуст.", result.error)
    }

    // ---- 4. SHA-256 -------------------------------------------------------------------------

    @Test
    fun `sha256 matches the known vector for abc`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            FirmwareAnalyzer.sha256Hex("abc".toByteArray())
        )
    }

    @Test
    fun `analysis reports the sha256 of the exact file bytes`() {
        val bytes = buildBin()
        val result = analyzer.analyze("E5576-322.bin", bytes, device)
        assertEquals(FirmwareAnalyzer.sha256Hex(bytes), result.file.sha256)
        assertEquals(bytes.size.toLong(), result.file.sizeBytes)
    }

    // ---- 5. damaged file --------------------------------------------------------------------

    @Test
    fun `payload change breaks block crc and makes the file incompatible`() {
        val bytes = buildBin()
        bytes[FirmwareBinParser.PREFIX_BYTES + 200] = 0x7F
        val result = analyzer.analyze("E5576-322_UPDATE.BIN", bytes, device)

        val partition = result.packageInfo!!.partitions.first()
        assertEquals(CrcStatus.MISMATCH, partition.blockCrc)
        assertEquals(FirmwareVerdict.INCOMPATIBLE, result.verdict)
        assertTrue(result.warnings.any { it.contains("CRC") })
    }

    @Test
    fun `truncated partition is reported as a problem not as a valid package`() {
        val bytes = buildBin().copyOfRange(0, FirmwareBinParser.PREFIX_BYTES + 120)
        val result = analyzer.analyze("E5576-322.BIN", bytes, device)

        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
        assertEquals(0, result.packageInfo?.partitions?.size)
        assertTrue(result.packageInfo!!.problems.isNotEmpty())
    }

    // ---- 6. model mismatch ------------------------------------------------------------------

    @Test
    fun `file name of another model is incompatible`() {
        val result = analyzer.analyze("E5573-322_UPDATE_10.0.5.1.BIN", buildBin(), device)

        assertEquals(FirmwareVerdict.INCOMPATIBLE, result.verdict)
        val check = result.checks.first { it.title == "Модель в имени файла" }
        assertEquals(false, check.passed)
        assertEquals(EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE, check.level)
    }

    @Test
    fun `file without a model name cannot prove compatibility`() {
        val result = analyzer.analyze("update.bin", buildBin(), device)
        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
        val check = result.checks.first { it.title == "Модель в имени файла" }
        assertEquals(EvidenceLevel.NOT_ESTABLISHED, check.level)
        assertNull(check.passed)
    }

    // ---- 7. version mismatch ----------------------------------------------------------------

    @Test
    fun `downgrade is a warning and never a confirmed compatibility`() {
        val newer = device.copy(firmwareVersion = "10.0.7.1(H695SP3C999)")
        val result = analyzer.analyze("E5576-322_UPDATE_10.0.5.1.BIN", buildBin(), newer)

        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
        assertTrue(result.warnings.any { it.contains("Откат") })
        val check = result.checks.first { it.title == "Версия прошивки" }
        assertEquals(EvidenceLevel.NOT_ESTABLISHED, check.level)
        assertNull(check.passed)
    }

    @Test
    fun `same version does not enable an install claim`() {
        val same = device.copy(firmwareVersion = "10.0.5.1(H695SP3C983)")
        val result = analyzer.analyze("E5576-322_UPDATE_10.0.5.1.BIN", buildBin(), same)

        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
        assertTrue(result.warnings.any { it.contains("равна установленной") })
    }

    // ---- 8. unknown structure ---------------------------------------------------------------

    @Test
    fun `home gateway HWNP package is an unknown format`() {
        val bytes = ByteArray(1024)
        "HWNP".toByteArray().copyInto(bytes)
        val result = analyzer.analyze("E5576-322_UPDATE.BIN", bytes, device)

        assertEquals("UNKNOWN", result.packageInfo?.format?.name)
        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
    }

    // ---- 9. signature not confirmed ---------------------------------------------------------

    @Test
    fun `missing signature block is reported and blocks the verdict`() {
        val result = analyzer.analyze("E5576-322_UPDATE.BIN", buildBin(signatureSize = 0), device)

        val signatureCheck = result.checks.first { it.title == "Цифровая подпись" }
        assertEquals(EvidenceLevel.NOT_ESTABLISHED, signatureCheck.level)
        assertEquals(false, signatureCheck.passed)
        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
        assertTrue(result.warnings.any { it.contains("подписи") })
    }

    @Test
    fun `found signature block is still not verified`() {
        val result = analyzer.analyze("E5576-322_UPDATE.BIN", buildBin(), device)
        val signatureCheck = result.checks.first { it.title == "Цифровая подпись" }
        assertEquals(EvidenceLevel.HYPOTHESIS, signatureCheck.level)
        assertNull(signatureCheck.passed)
        assertTrue(signatureCheck.detail.contains("не проверена"))
    }

    // ---- 10. unknown update format ----------------------------------------------------------

    @Test
    fun `transfer stays not established in every report`() {
        val result = analyzer.analyze("E5576-322_UPDATE.BIN", buildBin(), device)
        val transfer = result.checks.first { it.title == "Способ установки" }
        assertEquals(EvidenceLevel.NOT_ESTABLISHED, transfer.level)
        assertNull(transfer.passed)
        assertTrue(FirmwareResearchNotes.onlineUpdateSummary().contains("NOT ESTABLISHED"))
        assertTrue(FirmwareResearchNotes.onlineUpdateSummary().contains("не подключена"))
    }

    // ---- history ----------------------------------------------------------------------------

    @Test
    fun `history keeps newest entries up to the limit and clears`() {
        val repository = InMemoryFirmwareRepository()
        repeat(InMemoryFirmwareRepository.MAX_ENTRIES + 5) { index ->
            repository.record(sampleResult("file$index.bin"), 1_000L + index)
        }
        assertEquals(InMemoryFirmwareRepository.MAX_ENTRIES, repository.history().size)
        assertEquals("file${InMemoryFirmwareRepository.MAX_ENTRIES + 4}.bin", repository.history().first().fileName)
        repository.clear()
        assertTrue(repository.history().isEmpty())
    }

    // ---- builder ----------------------------------------------------------------------------

    private fun sampleResult(name: String): FirmwareAnalysisResult =
        analyzer.analyze(name, buildBin(), device)

    private fun buildBin(
        payloadSize: Int = 300,
        signatureSize: Int = 2958,
        versionText: String = ":BV7R11HS:10.0.5.1(H695SP3C983)"
    ): ByteArray {
        val payload = ByteArray(payloadSize) { (it and 0xFF).toByte() }
        val blockSize = 64
        val blocks = (payloadSize + blockSize - 1) / blockSize
        val headerSize = 98 + blocks * 2

        val header = ByteArray(headerSize)
        writeIntLe(header, 0, 0xA55AAA55.toInt())
        writeIntLe(header, 4, headerSize)
        writeIntLe(header, 8, 1)
        "HWEW11.1".toByteArray(Charsets.US_ASCII).copyInto(header, 0x0C)
        writeIntLe(header, 0x14, 0x200000)
        writeIntLe(header, 0x18, payloadSize)
        "2021.03.01".toByteArray().copyInto(header, 0x1C)
        "12:00:00".toByteArray().copyInto(header, 0x2C)
        versionText.toByteArray(Charsets.US_ASCII).copyInto(header, 0x3C)
        writeShortLe(header, 0x5E, blockSize)

        for (block in 0 until blocks) {
            val start = block * blockSize
            val end = minOf(payloadSize, start + blockSize)
            val crc = crc16(payload, start, end)
            writeShortLe(header, 98 + block * 2, crc)
        }
        val headerCrc = crc16(header, 0, 98, zeroRange = 0x5C..0x5D)
        writeShortLe(header, 0x5C, headerCrc)

        val prefix = ByteArray(FirmwareBinParser.PREFIX_BYTES)
        prefix[0] = 1
        val body = prefix + header + payload
        val padded = body + ByteArray((4 - body.size % 4) % 4)
        return padded + ByteArray(signatureSize)
    }

    private fun crc16(
        bytes: ByteArray,
        from: Int,
        to: Int,
        zeroRange: IntRange? = null
    ): Int {
        var crc = 0xFFFF
        for (i in from until to) {
            val value = if (zeroRange != null && i in zeroRange) 0 else bytes[i].toInt() and 0xFF
            crc = crc xor value
            repeat(8) {
                crc = if (crc and 1 != 0) (crc ushr 1) xor 0x8408 else crc ushr 1
            }
        }
        return crc.inv() and 0xFFFF
    }

    private fun writeIntLe(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value and 0xFF).toByte()
        bytes[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        bytes[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        bytes[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLe(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value and 0xFF).toByte()
        bytes[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}
