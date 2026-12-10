package com.huawei.routerinspector

import com.huawei.routerinspector.backup.BackupComparison
import com.huawei.routerinspector.backup.BackupContainer
import com.huawei.routerinspector.backup.BackupKind
import com.huawei.routerinspector.backup.BackupLibraryStore
import com.huawei.routerinspector.backup.BackupReportExporter
import com.huawei.routerinspector.backup.BackupResearchNotes
import com.huawei.routerinspector.backup.IntegrityVerdict
import com.huawei.routerinspector.backup.NvramBackupAnalyzer
import com.huawei.routerinspector.firmware.FirmwareDeviceContext
import com.huawei.routerinspector.hilink.EvidenceLevel
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wave 4: local backup research. All files are synthetic. No router was contacted.
 */
class Wave4BackupUnitTest {

    private fun crcWithTrailer(body: ByteArray): ByteArray {
        val crc = CRC32().apply { update(body) }.value
        return body + byteArrayOf(
            (crc shr 24).toByte(),
            (crc shr 16).toByte(),
            (crc shr 8).toByte(),
            crc.toByte()
        )
    }

    // ---- format detection ----------------------------------------------------------------

    @Test
    fun `xml configuration is recognised and its kind is a configuration backup`() {
        val xml = "<config><ssid>Home</ssid><password>secret123</password></config>"
            .toByteArray()
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.bak", xml)

        assertEquals(BackupContainer.HUAWEI_XML_CONFIG, analysis.container)
        assertEquals(BackupKind.CONFIGURATION_BACKUP, analysis.kind)
        assertTrue(analysis.printableRatio > 0.9)
        assertFalse(analysis.encryptedLikely)
        assertFalse(analysis.decryptAttempted)
        assertEquals(64, analysis.sha256.length)
    }

    @Test
    fun `gzip and zip magic are detected`() {
        val gzip = NvramBackupAnalyzer.analyzeBytes(
            "a.gz",
            byteArrayOf(0x1F, 0x8B.toByte(), 8, 0, 0, 0, 0, 0, 0, 0)
        )
        val zip = NvramBackupAnalyzer.analyzeBytes(
            "a.zip",
            byteArrayOf(0x50, 0x4B, 3, 4, 20, 0, 0, 0)
        )
        assertEquals(BackupContainer.GZIP, gzip.container)
        assertEquals(BackupContainer.ZIP, zip.container)
        assertTrue(gzip.compressedLikely)
        assertTrue(zip.compressedLikely)
    }

    @Test
    fun `unknown high entropy file is only a hypothesis of encryption`() {
        val random = ByteArray(64 * 1024) { ((it * 7919 + 13) % 251).toByte() }
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.bak", random)

        assertEquals(BackupContainer.UNKNOWN, analysis.container)
        assertTrue(analysis.entropyBits > 6.5)
        val encryptionFinding = analysis.findings.first { it.title.startsWith("Признаки шифрования") }
        assertEquals(EvidenceLevel.HYPOTHESIS, encryptionFinding.level)
        assertTrue(analysis.findings.any { it.level == EvidenceLevel.NOT_ESTABLISHED })
    }

    @Test
    fun `empty file does not crash and reports too small`() {
        val analysis = NvramBackupAnalyzer.analyzeBytes("empty.bak", ByteArray(0))
        assertEquals(0L, analysis.sizeBytes)
        assertEquals(BackupContainer.UNKNOWN, analysis.container)
        assertEquals(IntegrityVerdict.TOO_SMALL, analysis.integrity)
        assertEquals(0, analysis.strings.size)
        assertNull(analysis.error)
    }

    @Test
    fun `truncated stream still reports the real size and the head only`() {
        val size = 3L * 1024 * 1024
        val data = ByteArray(size.toInt()) { 'A'.code.toByte() }
        val analysis = NvramBackupAnalyzer.analyzeBytes("big.bak", data, truncated = true)

        assertEquals(size, analysis.sizeBytes)
        assertTrue(analysis.truncated)
        assertTrue(analysis.stringsLimitedToHead)
        assertTrue(analysis.totalBlocks > 100)
    }

    // ---- integrity -----------------------------------------------------------------------

    @Test
    fun `crc32 trailer that matches is detected`() {
        val body = "HUAWEI NVRAM backup data".toByteArray()
        val analysis = NvramBackupAnalyzer.analyzeBytes("crc.bak", crcWithTrailer(body))
        assertEquals(IntegrityVerdict.CRC32_TRAILER_MATCH, analysis.integrity)
        assertEquals(true, analysis.findings.first { it.title == "Целостность" }.passed)
    }

    @Test
    fun `crc32 mismatch is not called corruption`() {
        val data = "some data with wrong tail".toByteArray() + byteArrayOf(1, 2, 3, 4)
        val analysis = NvramBackupAnalyzer.analyzeBytes("bad.bak", data)
        assertEquals(IntegrityVerdict.NO_CHECKSUM_FOUND, analysis.integrity)
        assertNull(analysis.findings.first { it.title == "Целостность" }.passed)
    }

    // ---- strings and masking -------------------------------------------------------------

    @Test
    fun `secret values are masked in strings`() {
        val xml = "<config><wifi_password>SuperSecret99</wifi_password><ssid>MyHome</ssid></config>"
            .toByteArray()
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.bak", xml)
        val all = analysis.strings.joinToString(" ") { it.text }

        assertFalse(all.contains("SuperSecret99"))
        assertTrue(all.contains("MyHome"))
        assertTrue(analysis.strings.any { it.redacted })
    }

    @Test
    fun `utf16 text is found`() {
        val text = "HUAWEI-E5576-322".map { "${it}\u0000" }.joinToString("")
        val bytes = byteArrayOf(0x11, 0x22) + text.toByteArray(Charsets.US_ASCII)
        val analysis = NvramBackupAnalyzer.analyzeBytes("u16.bak", bytes)
        assertTrue(analysis.strings.any { it.encoding == "UTF-16LE" })
    }

    @Test
    fun `model identifier in text becomes a device hint`() {
        val text = "device=E5576-322 cust=E5576-322-CUST".toByteArray()
        val analysis = NvramBackupAnalyzer.analyzeBytes("hint.bak", text)
        assertTrue(analysis.deviceHints.contains("E5576-322"))
    }

    @Test
    fun `header probes start at offset zero`() {
        val analysis = NvramBackupAnalyzer.analyzeBytes("p.bak", ByteArray(64) { it.toByte() })
        assertEquals(0L, analysis.fields.first().offset)
        assertTrue(analysis.fields.first().rawHex.startsWith("00 01 02"))
    }

    // ---- comparison ----------------------------------------------------------------------

    @Test
    fun `identical files compare as equal but compatibility is not proven`() {
        val bytes = "same configuration".toByteArray()
        val a = NvramBackupAnalyzer.analyzeBytes("a.bak", bytes)
        val b = NvramBackupAnalyzer.analyzeBytes("b.bak", bytes)
        val result = BackupComparison.compare(a, b)

        assertTrue(result.shaEqual)
        assertTrue(result.sizeEqual)
        assertTrue(result.fields.all { it.same })
        assertFalse(result.compatibilityProven)
    }

    @Test
    fun `different files list the changed fields`() {
        val a = NvramBackupAnalyzer.analyzeBytes("a.bak", "size=one".toByteArray())
        val b = NvramBackupAnalyzer.analyzeBytes("b.bak", "size=two-and-longer".toByteArray())
        val result = BackupComparison.compare(a, b)

        assertFalse(result.shaEqual)
        assertFalse(result.sizeEqual)
        assertTrue(result.fields.any { it.field == "Размер" && !it.same })
        assertTrue(result.warnings.isNotEmpty())
    }

    // ---- library -------------------------------------------------------------------------

    @Test
    fun `library import list and delete`() {
        val dir = Files.createTempDirectory("backup-lib").toFile()
        val store = BackupLibraryStore(dir)
        val entry = store.import(
            "nvram.bak",
            ByteArrayInputStream("backup-content".toByteArray()),
            1_700_000_000_000L,
            "test"
        )
        assertNotNull(entry)
        assertEquals(1, store.entries().size)
        assertEquals(entry!!.sha256, store.entries().first().sha256)
        assertNotNull(store.fileOf(entry.id))

        assertTrue(store.delete(entry.id))
        assertEquals(0, store.entries().size)
        assertNull(store.fileOf(entry.id))
        dir.deleteRecursively()
    }

    @Test
    fun `library rejects an empty file`() {
        val dir = Files.createTempDirectory("backup-empty").toFile()
        val store = BackupLibraryStore(dir)
        assertNull(store.import("empty.bak", ByteArrayInputStream(ByteArray(0)), 1L))
        assertEquals(0, store.entries().size)
        dir.deleteRecursively()
    }

    @Test
    fun `library rejects a file over the cap and leaves nothing`() {
        val dir = Files.createTempDirectory("backup-cap").toFile()
        val store = BackupLibraryStore(dir, maxFileBytes = 8)
        assertNull(store.import("big.bak", ByteArrayInputStream(ByteArray(64)), 1L))
        assertEquals(0, store.entries().size)
        assertTrue(dir.listFiles().orEmpty().isEmpty())
        dir.deleteRecursively()
    }

    @Test
    fun `library survives a new instance and keeps the name`() {
        val dir = Files.createTempDirectory("backup-reload").toFile()
        BackupLibraryStore(dir).import("my nvram.bak", ByteArrayInputStream("x".toByteArray()), 5L)
        val reloaded = BackupLibraryStore(dir).entries()
        assertEquals(1, reloaded.size)
        assertEquals("my nvram.bak", reloaded.first().fileName)
        dir.deleteRecursively()
    }

    @Test
    fun `unsafe characters in a file name are replaced`() {
        val dir = Files.createTempDirectory("backup-name").toFile()
        val entry = BackupLibraryStore(dir).import(
            "../../etc/passwd\nname",
            ByteArrayInputStream("data".toByteArray()),
            6L
        )
        assertNotNull(entry)
        assertFalse(entry!!.fileName.contains('/'))
        assertFalse(entry.fileName.contains(".."))
        dir.deleteRecursively()
    }

    // ---- report --------------------------------------------------------------------------

    @Test
    fun `report states that no decryption was done and masks secrets`() {
        val xml = "<config><wifi_password>TopSecret42</wifi_password></config>".toByteArray()
        val analysis = NvramBackupAnalyzer.analyzeBytes("nvram.bak", xml)
        val report = BackupReportExporter.text(
            analysis,
            FirmwareDeviceContext("E5576-322", "10.0.5.1(H695SP3C983)", "10.0.5.1(W11SP1C7201)"),
            generatedAtMillis = 1_700_000_000_000L
        )
        assertTrue(report.contains("Расшифровка: не выполнялась"))
        assertFalse(report.contains("TopSecret42"))
        assertTrue(report.contains("E5576-322"))
        assertTrue(report.contains("SHA-256"))
    }

    @Test
    fun `report includes a comparison and the block reason`() {
        val a = NvramBackupAnalyzer.analyzeBytes("a.bak", "one".toByteArray())
        val b = NvramBackupAnalyzer.analyzeBytes("b.bak", "two".toByteArray())
        val report = BackupReportExporter.text(
            a,
            FirmwareDeviceContext(null, null, null),
            BackupComparison.compare(a, b)
        )
        assertTrue(report.contains("Сравнение"))
        assertTrue(report.contains("B: b.bak"))
        assertTrue(report.contains("Восстановление из файла не подключено"))
    }

    @Test
    fun `restore policy is fixed and names the risk`() {
        val reason = BackupResearchNotes.restoreBlockReason()
        assertTrue(reason.contains("не подключено"))
        assertEquals(EvidenceLevel.NOT_ESTABLISHED, BackupResearchNotes.decryptLevel)
        assertTrue(BackupResearchNotes.requiredEvidence().isNotEmpty())
    }

    @Test
    fun `file is never modified by the analyzer`() {
        val dir = Files.createTempDirectory("backup-readonly").toFile()
        val file = File(dir, "nvram.bak").apply { writeBytes("keep-me".toByteArray()) }
        val before = file.readBytes()
        file.inputStream().use { NvramBackupAnalyzer.analyze(file.name, it, file.length()) }
        assertTrue(before.contentEquals(file.readBytes()))
        dir.deleteRecursively()
    }
}
