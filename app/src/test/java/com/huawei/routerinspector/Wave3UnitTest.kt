package com.huawei.routerinspector

import com.huawei.routerinspector.firmware.CrcStatus
import com.huawei.routerinspector.firmware.FirmwareAnalysisResult
import com.huawei.routerinspector.firmware.FirmwareBinParser
import com.huawei.routerinspector.firmware.FirmwareByteSource
import com.huawei.routerinspector.firmware.FirmwareCompatibilityEvaluator
import com.huawei.routerinspector.firmware.FirmwareCompatibilityStatus
import com.huawei.routerinspector.firmware.FirmwareCompression
import com.huawei.routerinspector.firmware.FirmwareDeviceContext
import com.huawei.routerinspector.firmware.FirmwareFileInfo
import com.huawei.routerinspector.firmware.FirmwareHashCalculator
import com.huawei.routerinspector.firmware.FirmwarePackage
import com.huawei.routerinspector.firmware.FirmwarePackageFormat
import com.huawei.routerinspector.firmware.FirmwarePartition
import com.huawei.routerinspector.firmware.FirmwareReportExporter
import com.huawei.routerinspector.firmware.FirmwareSignature
import com.huawei.routerinspector.firmware.FirmwareSignatureHit
import com.huawei.routerinspector.firmware.FirmwareSignatures
import com.huawei.routerinspector.firmware.FirmwareStreamAnalyzer
import com.huawei.routerinspector.firmware.FirmwareVerdict
import com.huawei.routerinspector.monitor.ClientEventType
import com.huawei.routerinspector.monitor.ClientMonitor
import com.huawei.routerinspector.monitor.ClientState
import com.huawei.routerinspector.monitor.ClientStateSource
import com.huawei.routerinspector.monitor.ClientStatusResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

/**
 * Wave 3: client state evidence, compatibility statuses, signature scan and stream analysis.
 * All files are synthetic. None of them is E5576-322 firmware.
 */
class Wave3UnitTest {

    private val device = FirmwareDeviceContext(
        model = "E5576-322",
        firmwareVersion = "10.0.5.1(H695SP3C983)",
        webUiVersion = "10.0.5.1(W11SP1C7201)"
    )

    // ---- client state -----------------------------------------------------------------------

    @Test
    fun `unknown status is unknown and never active`() {
        val monitor = ClientMonitor()
        val update = monitor.update(
            timestampMillis = 1_000L,
            rows = listOf(row("aa:bb:cc:dd:ee:01", status = "Состояние не сообщается"))
        )
        assertTrue(update.activeClients.isEmpty())
        assertEquals(1, update.unknownClients.size)
        assertEquals(ClientState.UNKNOWN, update.unknownClients.single().state)
        assertEquals(ClientStateSource.UNKNOWN, update.unknownClients.single().stateSource)
        assertNull(update.unknownClients.single().active)
        assertTrue(update.events.isEmpty())
    }

    @Test
    fun `status text is read in several languages`() {
        assertEquals(ClientState.ACTIVE, ClientStatusResolver.fromText("Connected"))
        assertEquals(ClientState.INACTIVE, ClientStatusResolver.fromText("Disconnected"))
        assertEquals(ClientState.ACTIVE, ClientStatusResolver.fromText("已连接"))
        assertEquals(ClientState.INACTIVE, ClientStatusResolver.fromText("未连接"))
        assertEquals(ClientState.ACTIVE, ClientStatusResolver.fromText("Подключено к Wi-Fi 2.4 ГГц"))
        assertEquals(ClientState.INACTIVE, ClientStatusResolver.fromText("Отключено"))
        assertNull(ClientStatusResolver.fromText("неизвестно"))
        assertEquals(true, ClientStatusResolver.fromFlag("1"))
        assertEquals(false, ClientStatusResolver.fromFlag("0"))
        assertNull(ClientStatusResolver.fromFlag("7"))
    }

    @Test
    fun `flag wins over text and unknown text with a flag is proven`() {
        assertEquals(ClientState.INACTIVE, ClientStatusResolver.resolve(false, "Подключено"))
        assertEquals(ClientState.ACTIVE, ClientStatusResolver.resolve(true, null))
        assertEquals(ClientState.UNKNOWN, ClientStatusResolver.resolve(null, null))
    }

    @Test
    fun `a missing client list does not disconnect the devices`() {
        val monitor = ClientMonitor()
        val mac = "aa:bb:cc:dd:ee:02"
        monitor.update(1_000L, listOf(row(mac, status = "1")))
        val empty = monitor.noteEmptyAnswer(2_000L)

        assertFalse(empty.answerUsable)
        assertEquals(1, empty.activeClients.size)
        assertEquals(ClientState.ACTIVE, empty.activeClients.single().state)
        assertTrue(empty.events.isEmpty())
    }

    @Test
    fun `a device gone from a complete answer is inactive with presence evidence`() {
        val monitor = ClientMonitor()
        val mac = "aa:bb:cc:dd:ee:03"
        monitor.update(1_000L, listOf(row(mac, status = "1"), row("aa:bb:cc:dd:ee:04", status = "0")))
        val after = monitor.update(
            2_000L,
            listOf(row("aa:bb:cc:dd:ee:04", status = "0"))
        )
        val gone = after.knownClients.first { it.mac == mac }
        assertEquals(ClientState.INACTIVE, gone.state)
        assertEquals(ClientStateSource.ROUTER_PRESENCE, gone.stateSource)
        assertEquals(1, after.events.count { it.type == ClientEventType.DISAPPEARED })
    }

    @Test
    fun `an unknown device becomes appeared only when the router confirms it`() {
        val monitor = ClientMonitor()
        val mac = "aa:bb:cc:dd:ee:05"
        val first = monitor.update(1_000L, listOf(row(mac, status = "нет данных")))
        assertTrue(first.events.isEmpty())

        val second = monitor.update(2_000L, listOf(row(mac, status = "Connected")))
        assertEquals(ClientEventType.APPEARED, second.events.single().type)
        assertEquals(1, second.activeClients.size)
        assertEquals(0, second.unknownCount)
    }

    @Test
    fun `stored event history survives a restart of the monitor`() {
        val monitor = ClientMonitor()
        monitor.update(1_000L, listOf(row("aa:bb:cc:dd:ee:06", status = "1")))
        val saved = monitor.events()

        val restarted = ClientMonitor()
        restarted.restoreEvents(saved)
        assertEquals(1, restarted.events().size)
    }

    // ---- compatibility ----------------------------------------------------------------------

    @Test
    fun `unknown format is not compatible`() {
        val report = FirmwareCompatibilityEvaluator().evaluate(
            fileName = "E5576-322_unknown.bin",
            fileSizeBytes = 10,
            packageInfo = null,
            device = device
        )
        assertEquals(FirmwareCompatibilityStatus.UNKNOWN_FORMAT, report.status)
        assertFalse(report.installAllowed)
    }

    @Test
    fun `a CRC mismatch is a damaged file`() {
        val report = FirmwareCompatibilityEvaluator().evaluate(
            fileName = "E5576-322_10.0.5.1.bin",
            fileSizeBytes = 1000,
            packageInfo = samplePackage(status = "BV7R11HS", version = "10.0.5.1", crc = CrcStatus.MISMATCH),
            device = device
        )
        assertEquals(FirmwareCompatibilityStatus.DAMAGED, report.status)
        assertFalse(report.installAllowed)
    }

    @Test
    fun `another model is a model mismatch`() {
        val report = FirmwareCompatibilityEvaluator().evaluate(
            fileName = "E5573-322_10.0.5.1.bin",
            fileSizeBytes = 1000,
            packageInfo = samplePackage(status = "BV7R11HS", version = "10.0.5.1"),
            device = device
        )
        assertEquals(FirmwareCompatibilityStatus.MODEL_MISMATCH, report.status)
    }

    @Test
    fun `another platform is a platform mismatch`() {
        val report = FirmwareCompatibilityEvaluator().evaluate(
            fileName = "E5576-322_10.0.5.1.bin",
            fileSizeBytes = 1000,
            packageInfo = samplePackage(status = "BV7R99XX", version = "10.0.5.1"),
            device = device
        )
        assertEquals(FirmwareCompatibilityStatus.PLATFORM_MISMATCH, report.status)
    }

    @Test
    fun `a matching clean package is only partially confirmed`() {
        val report = FirmwareCompatibilityEvaluator().evaluate(
            fileName = "E5576-322_10.0.5.1.bin",
            fileSizeBytes = 1000,
            packageInfo = samplePackage(status = "BV7R11HS", version = "10.0.6.1"),
            device = device
        )
        assertEquals(FirmwareCompatibilityStatus.PARTIALLY_CONFIRMED, report.status)
        assertFalse(report.installAllowed)
        assertTrue(report.installBlockReason.contains("заблокирована"))
    }

    @Test
    fun `an empty file is damaged and an unknown model is not a pass`() {
        val empty = FirmwareCompatibilityEvaluator().evaluate(
            fileName = "E5576-322_empty.bin",
            fileSizeBytes = 0,
            packageInfo = null,
            device = device
        )
        assertEquals(FirmwareCompatibilityStatus.DAMAGED, empty.status)

        val noModel = FirmwareCompatibilityEvaluator().evaluate(
            fileName = "E5576-322_10.0.5.1.bin",
            fileSizeBytes = 1000,
            packageInfo = samplePackage(status = "BV7R11HS", version = "10.0.5.1"),
            device = FirmwareDeviceContext(model = null, firmwareVersion = null, webUiVersion = null)
        )
        assertFalse(noModel.status == FirmwareCompatibilityStatus.CONFIRMED)
        assertFalse(noModel.installAllowed)
    }

    // ---- signatures -------------------------------------------------------------------------

    @Test
    fun `signature scan finds known magic at the right offset`() {
        val bytes = ByteArray(256) { 0 }
        // ELF at 0
        bytes[0] = 0x7F
        bytes[1] = 0x45
        bytes[2] = 0x4C
        bytes[3] = 0x46
        // gzip at 64
        bytes[64] = 0x1F.toByte()
        bytes[65] = 0x8B.toByte()
        // Balong partition at 92 (0x5C)
        bytes[92] = 0x55
        bytes[93] = 0xAA.toByte()
        bytes[94] = 0x5A
        bytes[95] = 0xA5.toByte()

        val hits = FirmwareSignatures.scan(bytes)
        assertTrue(hits.any { it.name == "ELF" && it.offset == 0L })
        assertTrue(hits.any { it.name == "Gzip" && it.offset == 64L })
        assertTrue(hits.any { it.name == "Balong раздел" && it.offset == 92L })
    }

    @Test
    fun `signature scan of random bytes finds nothing`() {
        val bytes = ByteArray(4096) { (it * 7 + 1).toByte() }
        assertTrue(FirmwareSignatures.scan(bytes).isEmpty())
    }

    // ---- stream analysis --------------------------------------------------------------------

    @Test
    fun `stream analysis works when the size is unknown`() {
        val bytes = ByteArray(300_000) { (it % 253).toByte() }
        bytes[100] = 0x1F
        bytes[101] = 0x8B.toByte()

        val result = FirmwareStreamAnalyzer().analyze(source(bytes, knownSize = null))
        assertNull(result.sizeBytes)
        assertFalse(result.sizeFromMetadata)
        assertEquals(bytes.size.toLong(), result.scannedBytes)
        assertEquals(FirmwareHashCalculator.sha256Hex(ByteArrayInputStream(bytes)), result.sha256)
        assertTrue(result.signatures.any { it.name == "Gzip" && it.offset == 100L })
        assertEquals(64 * 1024, result.head.size)
    }

    @Test
    fun `stream analysis of a large file keeps memory bounded`() {
        val chunk = ByteArray(1024 * 1024)
        val source = object : FirmwareByteSource {
            override val name: String = "big.bin"
            override val knownSizeBytes: Long = 6L * 1024L * 1024L
            override fun openStream(): InputStream = object : InputStream() {
                private var sent = 0
                override fun read(): Int = if (sent++ < knownSizeBytes) 0x41 else -1
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (sent >= knownSizeBytes) return -1
                    val count = minOf(len.toLong(), knownSizeBytes - sent).toInt()
                    System.arraycopy(chunk, 0, b, off, count)
                    sent += count
                    return count
                }
            }
        }
        val result = FirmwareStreamAnalyzer().analyze(source)
        assertEquals(6L * 1024L * 1024L, result.sizeBytes)
        assertFalse(result.truncated)
        assertEquals(64, result.sha256.length)
    }

    @Test
    fun `stream analysis stops at the limit and says so`() {
        val bytes = ByteArray(4096) { 0x42 }
        val result = FirmwareStreamAnalyzer(
            chunkBytes = 512,
            maxScanBytes = 1024
        ).analyze(source(bytes, knownSize = bytes.size.toLong()))
        assertTrue(result.truncated)
        assertTrue(result.scannedBytes <= 1024)
    }

    // ---- report -----------------------------------------------------------------------------

    @Test
    fun `report holds the status and no secret`() {
        val result = FirmwareAnalysisResult(
            file = FirmwareFileInfo("E5576-322_10.0.5.1.bin", 1000, "deadbeef"),
            packageInfo = samplePackage(status = "BV7R11HS", version = "10.0.5.1"),
            verdict = FirmwareVerdict.UNKNOWN,
            verdictReason = "Проверка не завершена",
            checks = emptyList(),
            warnings = emptyList(),
            status = FirmwareCompatibilityStatus.PARTIALLY_CONFIRMED,
            signatures = listOf(FirmwareSignatureHit("ELF", 0, "Исполняемый образ ELF."))
        )
        val text = FirmwareReportExporter.text(result, device, generatedAtMillis = 0L)
        assertTrue(text.contains("Совместимость частично подтверждена"))
        assertTrue(text.contains("ELF @ 0"))
        assertTrue(text.contains("deadbeef"))
        assertFalse(text.contains("password", ignoreCase = true))
        assertFalse(text.contains("token", ignoreCase = true))
    }

    // ---- builders ---------------------------------------------------------------------------

    private fun row(mac: String, status: String?) = ClientMonitor.ClientRow(
        macAddress = mac,
        name = "Device",
        ipAddress = "192.168.8.10",
        connectionType = "Wi-Fi",
        statusText = status,
        active = ClientStatusResolver.fromFlag(status)
            ?: ClientStatusResolver.fromText(status)?.active
    )

    private fun source(bytes: ByteArray, knownSize: Long?): FirmwareByteSource =
        object : FirmwareByteSource {
            override val name: String = "test.bin"
            override val knownSizeBytes: Long? = knownSize
            override fun openStream(): InputStream = ByteArrayInputStream(bytes)
        }

    private fun samplePackage(
        status: String?,
        version: String?,
        crc: CrcStatus = CrcStatus.VERIFIED
    ) = FirmwarePackage(
        format = FirmwarePackageFormat.BALONG_BIN,
        prefixBytes = FirmwareBinParser.PREFIX_BYTES,
        dloadId = 1,
        partitions = listOf(partition(status, version, crc)),
        tailBytes = 2958,
        signature = FirmwareSignature(true, 2958, "не проверена"),
        platform = status,
        firmwareVersion = version,
        buildDate = null,
        problems = emptyList()
    )

    private fun partition(code: String?, version: String?, crc: CrcStatus) = FirmwarePartition(
        index = 0,
        headerOffset = 0x5C,
        headerSizeBytes = 98,
        partitionCode = 0x200000,
        partitionName = "M3Boot_R11",
        payloadOffset = 0x5C + 98,
        payloadSize = 1000,
        compression = FirmwareCompression.NONE,
        versionRaw = version,
        platform = code,
        firmwareVersion = version,
        compatibilityCode = null,
        buildDate = null,
        buildTime = null,
        headerCrc = crc,
        blockCrc = crc,
        blocksExpected = 1,
        blocksChecked = 1,
        blocksMismatched = if (crc == CrcStatus.MISMATCH) 1 else 0
    )
}
