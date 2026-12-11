package com.huawei.routerinspector

import com.huawei.routerinspector.backup.BackupAcquisition
import com.huawei.routerinspector.backup.BackupByteDiff
import com.huawei.routerinspector.backup.BackupComparison
import com.huawei.routerinspector.backup.BackupContainer
import com.huawei.routerinspector.backup.BackupResearchNotes
import com.huawei.routerinspector.backup.BackupReportExporter
import com.huawei.routerinspector.backup.NvramBackupAnalyzer
import com.huawei.routerinspector.firmware.FirmwareDeviceContext
import com.huawei.routerinspector.hilink.ApiEvidenceBook
import com.huawei.routerinspector.hilink.EvidenceLevel
import java.io.ByteArrayInputStream
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wave 4 final completion: base64 wrapper, container profiles, byte-level comparison and the
 * documented backup flow. All files are synthetic. No router was contacted and no password was
 * tried.
 */
class Wave4FinalUnitTest {

    private val xmlConfig = (
        "<config><ssid>Home</ssid><password>secret123</password>" +
            "<apn>internet.example</apn></config>"
        ).toByteArray()

    private fun wrapped(bytes: ByteArray, lineLength: Int = 76): ByteArray {
        val encoded = Base64.getEncoder().encodeToString(bytes)
        return encoded.chunked(lineLength).joinToString("\r\n").toByteArray()
    }

    // ---- base64 wrapper -------------------------------------------------------------------

    @Test
    fun `base64 text is unwrapped and the decoded xml is analysed`() {
        val file = wrapped(xmlConfig)
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.bak", file)

        assertTrue(analysis.base64Wrapped)
        assertEquals(file.size.toLong(), analysis.sizeBytes)
        assertEquals(xmlConfig.size.toLong(), analysis.decodedSizeBytes)
        assertEquals(BackupContainer.HUAWEI_XML_CONFIG, analysis.container)
        assertEquals(64, analysis.sha256.length)
        assertEquals(64, analysis.decodedSha256?.length)
        assertFalse(analysis.decryptAttempted)
    }

    @Test
    fun `outer sha stays the hash of the file on disk`() {
        val file = wrapped(xmlConfig)
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.bak", file)

        val expected = java.security.MessageDigest.getInstance("SHA-256")
            .digest(file)
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, analysis.sha256)
        assertTrue(analysis.decodedSha256 != analysis.sha256)
    }

    @Test
    fun `base64 unwrap adds a finding and keeps text hidden`() {
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.bak", wrapped(xmlConfig))

        val wrapper = analysis.findings.first()
        assertEquals("Обёртка base64", wrapper.title)
        assertEquals(EvidenceLevel.PARTIALLY_CONFIRMED, wrapper.level)
        assertTrue(analysis.conclusion.contains("base64"))
        assertFalse(analysis.strings.any { it.text.contains("secret123") })
    }

    @Test
    fun `a text file without base64 stays as it is`() {
        val text = "nvram=1\nssid=Home\npassword=secret123\n".toByteArray()
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.txt", text)

        assertFalse(analysis.base64Wrapped)
        assertNull(analysis.decodedSizeBytes)
        assertEquals(text.size.toLong(), analysis.sizeBytes)
    }

    @Test
    fun `a broken base64 text is not decoded`() {
        val broken = "QUJD".repeat(20).toByteArray() + byteArrayOf('!'.code.toByte())
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.bak", broken)

        assertFalse(analysis.base64Wrapped)
        assertNull(analysis.decodedSizeBytes)
    }

    @Test
    fun `a short base64 text is not decoded`() {
        val short = Base64.getEncoder().encodeToString("hello".toByteArray()).toByteArray()
        val analysis = NvramBackupAnalyzer.analyzeBytes("small.bak", short)

        assertFalse(analysis.base64Wrapped)
    }

    // ---- container profiles ---------------------------------------------------------------

    @Test
    fun `balong magic matches the firmware container profile as a hypothesis`() {
        val bytes = byteArrayOf(0xA5.toByte(), 0x5A, 0xAA.toByte(), 0x55) + ByteArray(60)
        val analysis = NvramBackupAnalyzer.analyzeBytes("dump.bin", bytes)

        assertEquals(BackupContainer.HUAWEI_BINARY_CANDIDATE, analysis.container)
        val profile = analysis.containerProfiles.first()
        assertTrue(profile.name.contains("Balong"))
        assertEquals(EvidenceLevel.HYPOTHESIS, profile.level)
    }

    @Test
    fun `the ont container magic is reported as another family`() {
        val bytes = byteArrayOf(0x01, 0x00, 0x00, 0x00) + ByteArray(60) { 7 }
        val analysis = NvramBackupAnalyzer.analyzeBytes("config.bin", bytes)

        val profile = analysis.containerProfiles.first()
        assertTrue(profile.name.contains("ONT"))
        assertEquals(EvidenceLevel.HYPOTHESIS, profile.level)
        assertTrue(profile.detail.contains("Другое семейство"))
    }

    @Test
    fun `a plausible tlv head is reported with its type and length`() {
        val head = byteArrayOf(0, 0, 0, 2, 0, 0, 0, 16) + ByteArray(40) { 3 }
        val analysis = NvramBackupAnalyzer.analyzeBytes("config.bin", head)

        val profile = analysis.containerProfiles.first()
        assertTrue(profile.name.startsWith("TLV"))
        assertTrue(profile.detail.contains("Тип=2"))
    }

    @Test
    fun `a file without a magic gets the honest no-magic note`() {
        val bytes = ByteArray(64) { (it * 7).toByte() }
        val analysis = NvramBackupAnalyzer.analyzeBytes("random.bin", bytes)

        val profile = analysis.containerProfiles.first()
        assertEquals(EvidenceLevel.NOT_ESTABLISHED, profile.level)
        assertTrue(profile.name.contains("без магии"))
    }

    // ---- byte comparison ------------------------------------------------------------------

    @Test
    fun `equal files have no differing range`() {
        val bytes = ByteArray(4096) { it.toByte() }
        val diff = BackupByteDiff.compare(
            ByteArrayInputStream(bytes),
            ByteArrayInputStream(bytes.copyOf())
        )

        assertTrue(diff.ranges.isEmpty())
        assertTrue(diff.equalFiles)
        assertEquals(4096L, diff.comparedBytes)
        assertFalse(diff.truncated)
    }

    @Test
    fun `one changed byte is reported with its offset and both values`() {
        val left = ByteArray(100) { 1 }
        val right = ByteArray(100) { 1 }
        right[40] = 9

        val diff = BackupByteDiff.compare(
            ByteArrayInputStream(left),
            ByteArrayInputStream(right)
        )

        assertEquals(1, diff.ranges.size)
        val range = diff.ranges.first()
        assertEquals(40L, range.offset)
        assertEquals(1, range.length)
        assertEquals("01", range.leftHex)
        assertEquals("09", range.rightHex)
        assertFalse(diff.equalFiles)
    }

    @Test
    fun `a longer file reports the tail difference`() {
        val left = ByteArray(32) { 5 }
        val right = ByteArray(48) { 5 }

        val diff = BackupByteDiff.compare(
            ByteArrayInputStream(left),
            ByteArrayInputStream(right)
        )

        assertEquals(1, diff.ranges.size)
        assertEquals(32L, diff.ranges.first().offset)
        assertEquals(16, diff.ranges.first().length)
    }

    @Test
    fun `the scan stops at the byte limit`() {
        val left = ByteArray(1024) { 1 }
        val right = ByteArray(1024) { 2 }

        val diff = BackupByteDiff.compare(
            ByteArrayInputStream(left),
            ByteArrayInputStream(right),
            maxBytes = 10
        )

        assertTrue(diff.truncated)
        assertEquals(10L, diff.comparedBytes)
        assertFalse(diff.equalFiles)
    }

    @Test
    fun `equal prefix with an unread tail is not reported as equal files`() {
        val left = ByteArray(20) { 7 }
        val right = ByteArray(30) { 7 }
        val diff = BackupByteDiff.compare(
            ByteArrayInputStream(left),
            ByteArrayInputStream(right),
            maxBytes = 10
        )
        assertTrue(diff.truncated)
        assertEquals(10L, diff.comparedBytes)
        assertFalse(diff.equalFiles)
    }

    @Test
    fun `the number of ranges is bounded`() {
        val left = ByteArray(400)
        val right = ByteArray(400) { index -> if (index % 2 == 0) 1 else 0 }

        val diff = BackupByteDiff.compare(
            ByteArrayInputStream(left),
            ByteArrayInputStream(right)
        )

        assertEquals(BackupByteDiff.MAX_RANGES, diff.ranges.size)
        assertTrue(diff.truncated)
        assertEquals(128L, diff.comparedBytes)
        assertTrue(diff.ranges.first().leftHex.isNotEmpty())
    }

    // ---- comparison and report ------------------------------------------------------------

    @Test
    fun `comparison reports byte ranges and the base64 field`() {
        val leftBytes = wrapped(xmlConfig)
        val rightBytes = wrapped(xmlConfig.copyOf().also { it[5] = 'X'.code.toByte() })
        val left = NvramBackupAnalyzer.analyzeBytes("a.bak", leftBytes)
        val right = NvramBackupAnalyzer.analyzeBytes("b.bak", rightBytes)
        val byteDiff = BackupByteDiff.compare(
            ByteArrayInputStream(leftBytes),
            ByteArrayInputStream(rightBytes)
        )

        val result = BackupComparison.compare(left, right, byteDiff)

        assertFalse(result.compatibilityProven)
        assertTrue(result.byteRanges.isNotEmpty())
        assertTrue(result.comparedBytes > 0)
        assertTrue(result.summary.contains("Областей различий"))
        assertTrue(result.fields.any { it.field == "Обёртка base64" && it.same })
    }

    @Test
    fun `report shows the wrapper, the byte ranges and the limits`() {
        val leftBytes = wrapped(xmlConfig)
        val rightBytes = wrapped(xmlConfig.copyOf().also { it[5] = 'X'.code.toByte() })
        val left = NvramBackupAnalyzer.analyzeBytes("a.bak", leftBytes)
        val right = NvramBackupAnalyzer.analyzeBytes("b.bak", rightBytes)
        val result = BackupComparison.compare(
            left,
            right,
            BackupByteDiff.compare(ByteArrayInputStream(leftBytes), ByteArrayInputStream(rightBytes))
        )
        val device = FirmwareDeviceContext(
            model = "E5576-322",
            firmwareVersion = "10.0.5.1(H695SP3C983)",
            webUiVersion = "10.0.5.1(W11SP1C7201)"
        )

        val text = BackupReportExporter.text(left, device, result, generatedAtMillis = 0L)

        assertTrue(text.contains("Расшифровка: не выполнялась"))
        assertTrue(text.contains("Обёртка base64: есть"))
        assertTrue(text.contains("Побайтовые различия"))
        assertTrue(text.contains("Base64 — это кодирование"))
        assertFalse(text.contains("secret123"))
    }

    @Test
    fun `the hex head shows bytes only, not a readable secret`() {
        val xml = "<config><password>secret123</password></config>".toByteArray()
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.bak", xml)

        assertFalse(analysis.headHex.contains("secret123"))
        assertTrue(analysis.headHex.contains("73 65 63 72 65 74 31 32 33"))
    }

    // ---- documented backup flow -----------------------------------------------------------

    @Test
    fun `the backup trigger is documented and not sent`() {
        assertEquals(EvidenceLevel.PARTIALLY_CONFIRMED, BackupAcquisition.controlBackup.level)
        assertTrue(BackupAcquisition.controlBackup.detail.contains("Control>3"))
        assertTrue(BackupAcquisition.controlBackup.detail.contains("сброс"))
        assertEquals(4, BackupAcquisition.steps.size)
        assertTrue(BackupAcquisition.NO_AUTOMATIC_DOWNLOAD.contains("не запускает"))
    }

    @Test
    fun `the download path is documented with its limit`() {
        assertTrue(BackupAcquisition.fileDownload.detail.contains("nvram.bak"))
        assertEquals(EvidenceLevel.PARTIALLY_CONFIRMED, BackupAcquisition.fileDownload.level)
        assertEquals(EvidenceLevel.PARTIALLY_CONFIRMED, BackupAcquisition.payloadShape.level)
        assertEquals(EvidenceLevel.CONFIRMED_IN_SOURCE, BackupAcquisition.importStep.level)
    }

    @Test
    fun `the api book lists the backup calls at a partial level`() {
        assertEquals(EvidenceLevel.PARTIALLY_CONFIRMED, ApiEvidenceBook.deviceControlBackup.level)
        assertEquals(EvidenceLevel.PARTIALLY_CONFIRMED, ApiEvidenceBook.nvramBackupDownload.level)
        assertNotNull(ApiEvidenceBook.find("/nvram.bak", "GET"))
        val summary = ApiEvidenceBook.backupSummary()
        assertTrue(summary.contains("PARTIALLY CONFIRMED"))
        assertTrue(summary.contains("NOT ESTABLISHED"))
    }

    @Test
    fun `a plausible tlv sequence is reported as a hypothesis`() {
        val bytes = byteArrayOf(0, 0, 0, 2, 0, 0, 0, 4, 1, 2, 3, 4, 0, 0, 0, 3, 0, 0, 0, 2, 5, 6)
        val records = NvramBackupAnalyzer.findPossibleTlvRecords(bytes)

        assertEquals(2, records.size)
        assertEquals(2, records[0].type)
        assertEquals(4, records[0].length)
        assertEquals(3, records[1].type)
    }

    @Test
    fun `an invalid tlv sequence is not reported`() {
        val bytes = ByteArray(32) { 0 }
        assertTrue(NvramBackupAnalyzer.findPossibleTlvRecords(bytes).isEmpty())
    }

    @Test
    fun `the notes reject reading a base64 wrap as encryption`() {
        val notes = BackupResearchNotes.base64Limits()
        assertTrue(notes.any { it.contains("не шифрование") })
        assertTrue(notes.any { it.contains("не даёт ключ") })
        assertEquals(EvidenceLevel.NOT_ESTABLISHED, BackupResearchNotes.decryptLevel)
    }
}
