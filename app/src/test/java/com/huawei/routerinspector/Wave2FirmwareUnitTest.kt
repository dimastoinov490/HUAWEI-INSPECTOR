package com.huawei.routerinspector

import com.huawei.routerinspector.firmware.CrcStatus
import com.huawei.routerinspector.firmware.FileFirmwareHistoryStore
import com.huawei.routerinspector.firmware.FileFirmwareRepository
import com.huawei.routerinspector.firmware.FirmwareAnalysisResult
import com.huawei.routerinspector.firmware.FirmwareAnalyzer
import com.huawei.routerinspector.firmware.FirmwareBinParser
import com.huawei.routerinspector.firmware.FirmwareCompatibilityStatus
import com.huawei.routerinspector.firmware.FirmwareComparison
import com.huawei.routerinspector.firmware.FirmwareDeviceContext
import com.huawei.routerinspector.firmware.FirmwareFileInfo
import com.huawei.routerinspector.firmware.FirmwareHashCalculator
import com.huawei.routerinspector.firmware.FirmwareHexDump
import com.huawei.routerinspector.firmware.FirmwarePackage
import com.huawei.routerinspector.firmware.FirmwarePackageFormat
import com.huawei.routerinspector.firmware.FirmwarePartition
import com.huawei.routerinspector.firmware.FirmwareSignature
import com.huawei.routerinspector.firmware.FirmwareVerdict
import com.huawei.routerinspector.firmware.UpdateMechanismResearch
import com.huawei.routerinspector.firmware.UpdateStepStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Wave 2: streaming hash, hex view, head-only analysis, comparison and persistent history.
 * The synthetic containers are made by this test; they are not E5576-322 firmware.
 */
class Wave2FirmwareUnitTest {

    private val analyzer = FirmwareAnalyzer()
    private val device = FirmwareDeviceContext(
        model = "E5576-322",
        firmwareVersion = "10.0.4.9(H695SP3C982)",
        webUiVersion = "10.0.5.1(W11SP1C7201)"
    )

    // ---- hashing ----------------------------------------------------------------------------

    @Test
    fun `streaming sha256 matches the byte array hash`() {
        val bytes = ByteArray(300_000) { (it % 251).toByte() }
        val streamed = FirmwareHashCalculator.sha256Hex(ByteArrayInputStream(bytes))
        assertEquals(FirmwareHashCalculator.sha256Hex(bytes), streamed)
    }

    @Test
    fun `streaming sha256 matches the known vector`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            FirmwareHashCalculator.sha256Hex(ByteArrayInputStream("abc".toByteArray()))
        )
    }

    @Test
    fun `read head stops at the limit`() {
        val bytes = ByteArray(1000) { it.toByte() }
        val head = FirmwareHashCalculator.readHead(ByteArrayInputStream(bytes), 64)
        assertEquals(64, head.size)
        assertEquals(0, head[0].toInt())
        assertEquals(63, head[63].toInt())
    }

    // ---- hex dump ---------------------------------------------------------------------------

    @Test
    fun `hex dump shows offsets and marks truncation`() {
        val dump = FirmwareHexDump.format(ByteArray(600) { 0x41 }, limit = 32)
        assertTrue(dump.contains("00000000"))
        assertTrue(dump.contains("41"))
        assertTrue(dump.contains("показано 32 из 600"))
    }

    @Test
    fun `hex dump of an empty file says so`() {
        assertEquals("Файл пуст.", FirmwareHexDump.format(ByteArray(0)))
    }

    // ---- head-only analysis -----------------------------------------------------------------

    @Test
    fun `large file analysis checks the head and never claims compatibility`() {
        val head = ByteArray(4096)
        writeIntLe(head, FirmwareBinParser.PREFIX_BYTES, 0xA55AAA55.toInt())
        val result = analyzer.analyzeHeadOnly(
            fileName = "E5576-322_big.bin",
            sizeBytes = 300L * 1024L * 1024L,
            sha256 = "abc",
            head = head,
            device = device
        )
        assertFalse(result.file.analyzedFully)
        assertEquals(FirmwareVerdict.UNKNOWN, result.verdict)
        assertEquals(FirmwareCompatibilityStatus.INSUFFICIENT_DATA, result.status)
        assertNull(result.packageInfo)
        val container = result.checks.first { it.title == "Контейнер" }
        assertEquals(true, container.passed)
    }

    @Test
    fun `large unknown file reports the missing signature`() {
        val result = analyzer.analyzeHeadOnly(
            fileName = "unknown.img",
            sizeBytes = 200_000_000L,
            sha256 = "def",
            head = ByteArray(1024) { 1 },
            device = device
        )
        val container = result.checks.first { it.title == "Контейнер" }
        assertEquals(false, container.passed)
        assertTrue(result.warnings.isNotEmpty())
    }

    // ---- compatibility status ---------------------------------------------------------------

    @Test
    fun `unknown format is reported as unknown format`() {
        val result = analyzer.analyze("something.bin", ByteArray(512) { it.toByte() }, device)
        assertEquals(FirmwareCompatibilityStatus.UNKNOWN_FORMAT, result.status)
    }

    @Test
    fun `empty file is reported as damaged`() {
        val result = analyzer.analyze("empty.bin", ByteArray(0), device)
        assertEquals(FirmwareCompatibilityStatus.DAMAGED, result.status)
    }

    @Test
    fun `another model is reported as a model mismatch`() {
        val result = analyzer.analyze("E5573-322_UPDATE_10.0.5.1.BIN", minimalBin(), device)
        assertEquals(FirmwareCompatibilityStatus.MODEL_MISMATCH, result.status)
    }

    // ---- comparison -------------------------------------------------------------------------

    @Test
    fun `comparison of two equal packages has no differences`() {
        val left = resultWith("a.bin", samplePackage(platform = "BV7R11HS", version = "10.0.5.1"))
        val right = resultWith("a.bin", samplePackage(platform = "BV7R11HS", version = "10.0.5.1"))
        val comparison = FirmwareComparison.compare(left, right)
        assertTrue(comparison.identical)
        assertFalse(comparison.compatibilityProven)
    }

    @Test
    fun `comparison lists different platform and partitions`() {
        val left = resultWith("a.bin", samplePackage(platform = "BV7R11HS", version = "10.0.5.1"))
        val right = resultWith(
            "b.bin",
            samplePackage(platform = "BV7R11HS", version = "10.0.7.1", partitions = listOf(partition(1, 5_000)))
        )
        val comparison = FirmwareComparison.compare(left, right)
        assertFalse(comparison.identical)
        assertTrue(comparison.fields.any { it.field == "Версия" && it.status.name == "DIFFERENT" })
        assertTrue(comparison.fields.any { it.field == "Размер файла" || it.field == "Разделов" })
        assertFalse(comparison.compatibilityProven)
    }

    @Test
    fun `comparison does not call similar structure compatible`() {
        val left = resultWith("E5576-322_a.bin", samplePackage(platform = "BV7R11HS", version = "10.0.5.1"))
        val right = resultWith("E5576-322_b.bin", samplePackage(platform = "BV7R11HS", version = "10.0.5.1"))
        val comparison = FirmwareComparison.compare(left, right)
        assertFalse(comparison.compatibilityProven)
        assertTrue(comparison.warnings.any { it.contains("не доказывает") })
    }

    // ---- persistent history -----------------------------------------------------------------

    @Test
    fun `file history store survives a reload and keeps the status`() {
        val file = File.createTempFile("firmware-history", ".txt")
        file.deleteOnExit()
        val repository = FileFirmwareRepository(FileFirmwareHistoryStore(file))
        val result = resultWith("E5576-322_update.bin", samplePackage(platform = "BV7R11HS", version = "10.0.5.1"))
        repository.record(result, 1_700_000_000_000L)
        assertEquals(1, repository.history().size)

        val reloaded = FileFirmwareRepository(FileFirmwareHistoryStore(file))
        val entry = reloaded.history().single()
        assertEquals("E5576-322_update.bin", entry.fileName)
        assertEquals("10.0.5.1", entry.firmwareVersion)
        assertEquals(FirmwareVerdict.LIKELY_COMPATIBLE, entry.verdict)
        reloaded.clear()
        assertTrue(reloaded.history().isEmpty())
        file.delete()
    }

    // ---- update research --------------------------------------------------------------------

    @Test
    fun `update research marks the chain as not established and blocks custom firmware`() {
        assertEquals(13, UpdateMechanismResearch.steps.size)
        assertTrue(UpdateMechanismResearch.steps.any { it.status == UpdateStepStatus.UNKNOWN })
        assertTrue(UpdateMechanismResearch.customFirmwareConclusion.contains("не подтверждена"))
        assertEquals(9, UpdateMechanismResearch.researchAnswers().size)
        assertTrue(UpdateMechanismResearch.transferOptions.all { it.feasibility.name != "CONFIRMED" })
    }

    // ---- builders ---------------------------------------------------------------------------

    private fun resultWith(name: String, packageInfo: FirmwarePackage): FirmwareAnalysisResult =
        FirmwareAnalysisResult(
            file = FirmwareFileInfo(name, 1000, "sha-$name"),
            packageInfo = packageInfo,
            verdict = FirmwareVerdict.LIKELY_COMPATIBLE,
            verdictReason = "",
            checks = emptyList(),
            warnings = emptyList(),
            status = FirmwareCompatibilityStatus.LIKELY
        )

    private fun samplePackage(
        platform: String?,
        version: String?,
        partitions: List<FirmwarePartition> = listOf(partition(0x200000, 300))
    ) = FirmwarePackage(
        format = FirmwarePackageFormat.BALONG_BIN,
        prefixBytes = FirmwareBinParser.PREFIX_BYTES,
        dloadId = 1,
        partitions = partitions,
        tailBytes = 2958,
        signature = FirmwareSignature(true, 2958, "не проверена"),
        platform = platform,
        firmwareVersion = version,
        buildDate = null,
        problems = emptyList()
    )

    private fun partition(code: Int, size: Long) = FirmwarePartition(
        index = 0,
        headerOffset = 0x5C,
        headerSizeBytes = 98,
        partitionCode = code,
        partitionName = null,
        payloadOffset = 0x5C + 98,
        payloadSize = size,
        compression = com.huawei.routerinspector.firmware.FirmwareCompression.NONE,
        versionRaw = null,
        platform = null,
        firmwareVersion = null,
        compatibilityCode = null,
        buildDate = null,
        buildTime = null,
        headerCrc = CrcStatus.VERIFIED,
        blockCrc = CrcStatus.VERIFIED,
        blocksExpected = 1,
        blocksChecked = 1,
        blocksMismatched = 0
    )

    /** Smallest container the parser accepts: one partition, no block table. */
    private fun minimalBin(): ByteArray {
        val header = ByteArray(98)
        writeIntLe(header, 0, 0xA55AAA55.toInt())
        writeIntLe(header, 4, 98)
        writeIntLe(header, 0x14, 0x200000)
        writeIntLe(header, 0x18, 8)
        writeShortLe(header, 0x5E, 0)
        val headerCrc = crc16(header, 0, 98, 0x5C..0x5D)
        writeShortLe(header, 0x5C, headerCrc)
        val prefix = ByteArray(FirmwareBinParser.PREFIX_BYTES)
        return prefix + header + ByteArray(8) + ByteArray(2958)
    }

    private fun crc16(bytes: ByteArray, from: Int, to: Int, zeroRange: IntRange? = null): Int {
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
