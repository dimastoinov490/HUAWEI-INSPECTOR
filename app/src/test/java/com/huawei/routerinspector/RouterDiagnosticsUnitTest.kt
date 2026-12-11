package com.huawei.routerinspector

import com.huawei.routerinspector.diagnostics.HtmlMetadataParser
import com.huawei.routerinspector.models.ConfidenceStatus
import com.huawei.routerinspector.models.HttpHeaderEntry
import com.huawei.routerinspector.utils.NetworkUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterDiagnosticsUnitTest {

    @Test
    fun `sanitizeHost strips scheme and path`() {
        assertEquals("192.168.8.1", NetworkUtils.sanitizeHost("http://192.168.8.1/html/home.html"))
        assertEquals("192.168.8.1", NetworkUtils.sanitizeHost(" https://192.168.8.1/ "))
    }

    @Test
    fun `isValidHostOrIp validates ipv4 and hostnames`() {
        assertTrue(NetworkUtils.isValidHostOrIp("192.168.8.1"))
        assertTrue(NetworkUtils.isValidHostOrIp("192.168.1.1:8080"))
        assertTrue(NetworkUtils.isValidHostOrIp("hi.link"))
        assertFalse(NetworkUtils.isValidHostOrIp("999.168.8.1"))
        assertFalse(NetworkUtils.isValidHostOrIp(""))
    }

    @Test
    fun `parseHtml detects Huawei HiLink indicators and model`() {
        val sampleHtml = """
            <!doctype html>
            <html>
            <head>
                <title>Mobile WiFi E5576-322</title>
                <meta name="csrf_token" content="abc" />
                <script src="/js/main.js"></script>
            </head>
            <body>Huawei Mobile WiFi HiLink</body>
            </html>
        """.trimIndent()

        val result = HtmlMetadataParser.parseHtml(
            html = sampleHtml,
            finalUrl = "http://192.168.8.1/html/home.html",
            headers = listOf(HttpHeaderEntry("Server", "NWS_SP"))
        )

        assertEquals("Mobile WiFi E5576-322", result.pageTitle)
        assertTrue(result.isHuaweiWebUi)
        assertTrue(result.scriptSources.contains("/js/main.js"))

        val identity = HtmlMetadataParser.buildDeviceIdentityInfo(
            html = sampleHtml,
            htmlResult = result,
            headers = listOf(HttpHeaderEntry("Server", "NWS_SP")),
            finalUrl = "http://192.168.8.1/html/home.html",
            basicInfoXml = null,
            configXml = null,
            basicInfoBlockedReason = null
        )

        assertEquals("E5576-322", identity.model.value)
        assertEquals(ConfidenceStatus.INDIRECT, identity.model.confidence)
        assertEquals("Huawei", identity.manufacturer.value)
    }

    @Test
    fun `buildDeviceIdentityInfo marks confirmed fields from public XML`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <response>
                <devicename>E5576-322</devicename>
                <SoftwareVersion>10.0.5.1(H192SP3C983)</SoftwareVersion>
                <WebUIVersion>WEBUI 10.0.5.1(W2SP7C7110)</WebUIVersion>
                <HardwareVersion>CL1E5576M</HardwareVersion>
                <ProductFamily>LTE</ProductFamily>
            </response>
        """.trimIndent()

        val identity = HtmlMetadataParser.buildDeviceIdentityInfo(
            html = null,
            htmlResult = null,
            headers = emptyList(),
            finalUrl = "http://192.168.8.1/html/home.html",
            basicInfoXml = xml,
            configXml = null,
            basicInfoBlockedReason = null
        )

        assertEquals("E5576-322", identity.model.value)
        assertEquals(ConfidenceStatus.CONFIRMED, identity.model.confidence)
        assertEquals("10.0.5.1(H192SP3C983)", identity.firmwareVersion.value)
        assertEquals(ConfidenceStatus.CONFIRMED, identity.firmwareVersion.confidence)
        assertEquals("CL1E5576M", identity.hardwareVersion.value)
    }

    @Test
    fun `diagnostic snapshot starts with empty real speedHistory and records real samples only`() {
        val initial = com.huawei.routerinspector.models.DiagnosticSnapshot()
        assertTrue(initial.speedHistory.isEmpty())

        val s1 = com.huawei.routerinspector.models.SpeedSample(1000L, 2_500_000L, 450_000L)
        val s2 = com.huawei.routerinspector.models.SpeedSample(2000L, 3_100_000L, 520_000L)
        val updated = initial.copy(speedHistory = listOf(s1, s2))
        assertEquals(2, updated.speedHistory.size)
        assertEquals(2_500_000L, updated.speedHistory.first().downloadBytesPerSec)
        assertEquals(520_000L, updated.speedHistory.last().uploadBytesPerSec)
    }
}
