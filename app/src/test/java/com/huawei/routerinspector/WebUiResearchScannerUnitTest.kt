package com.huawei.routerinspector

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiErrorMapper
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.scanner.CatalogStatus
import com.huawei.routerinspector.scanner.ResearchStatus
import com.huawei.routerinspector.scanner.WebUiResearchScanner
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebUiResearchScannerUnitTest {

    private fun html(vararg links: String): HiLinkHttpResponse {
        val anchors = links.joinToString("") { "<a href=\"$it\">x</a>" }
        return HiLinkHttpResponse(
            url = "http://192.168.8.1/",
            reachable = true,
            statusCode = 200,
            body = "<html><head><title>Huawei Mobile WiFi</title></head><body>$anchors</body></html>",
            headers = listOf(com.huawei.routerinspector.models.HttpHeaderEntry("Content-Type", "text/html"))
        )
    }

    private fun xml(body: String): HiLinkHttpResponse = HiLinkHttpResponse(
        url = "http://192.168.8.1/api",
        reachable = true,
        statusCode = 200,
        body = body,
        headers = listOf(com.huawei.routerinspector.models.HttpHeaderEntry("Content-Type", "text/xml"))
    )

    private fun notFound(): HiLinkHttpResponse = HiLinkHttpResponse(
        url = "http://192.168.8.1/api",
        reachable = true,
        statusCode = 200,
        body = "<error><code>100003</code></error>",
        apiError = HuaweiErrorMapper.fromCode("100003"),
        endpointUnsupported = true
    )

    @Test
    fun `crawls html and javascript and probes discovered api paths`() = runTest {
        val script = """
            var a = "/api/device/information";
            var b = '/api/monitoring/status';
            var danger = "/api/device/reboot";
            var scan = "/api/net/plmn-list";
        """.trimIndent()

        val requested = mutableListOf<String>()
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                requested.add(path)
                when (path) {
                    "/", "/html/home.html" -> html("/html/status.html", "/js/public.js")
                    "/html/index.html", "/html/redirect.html" -> notFound()
                    "/html/status.html" -> html()
                    "/js/public.js" -> HiLinkHttpResponse(
                        url = "http://192.168.8.1/js/public.js",
                        reachable = true,
                        statusCode = 200,
                        body = script,
                        headers = listOf(
                            com.huawei.routerinspector.models.HttpHeaderEntry(
                                "Content-Type",
                                "application/javascript"
                            )
                        )
                    )
                    "/api/device/information" -> xml("<response><DeviceName>E5576-322</DeviceName></response>")
                    "/api/monitoring/status" -> xml("<response><SignalIcon>4</SignalIcon></response>")
                    else -> notFound()
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")

        assertEquals(ResearchStatus.COMPLETED, report.status)
        assertTrue(report.documents.any { it.path == "/js/public.js" && it.kind == "JS" })
        assertTrue(report.documents.any { it.path == "/html/status.html" })
        assertTrue(report.endpoints.any { it.path == "/api/device/information" && it.status == ApiAvailabilityStatus.AVAILABLE })
        assertTrue(report.endpoints.any { it.path == "/api/monitoring/status" && it.status == ApiAvailabilityStatus.AVAILABLE })
        assertTrue(report.skippedPaths.contains("/api/device/reboot"))
        assertTrue(report.skippedPaths.contains("/api/net/plmn-list"))
        assertFalse(requested.contains("/api/device/reboot"))
        assertFalse(requested.contains("/api/net/plmn-list"))
        assertTrue(report.endpoints.all { it.methods == listOf("GET") })
    }

    @Test
    fun `pauses on expired session and resumes without re-reading documents`() = runTest {
        var sessionAlive = false
        val documentFetches = mutableMapOf<String, Int>()

        val scanner = WebUiResearchScanner(
            fetch = { path ->
                if (path.startsWith("/api/")) {
                    if (sessionAlive) {
                        xml("<response><ok>1</ok></response>")
                    } else {
                        HiLinkHttpResponse(
                            url = "http://192.168.8.1$path",
                            reachable = true,
                            statusCode = 200,
                            body = "<error><code>125002</code></error>",
                            apiError = HuaweiErrorMapper.fromCode("125002")
                        )
                    }
                } else {
                    documentFetches[path] = (documentFetches[path] ?: 0) + 1
                    if (path == "/") {
                        html("/api/device/information")
                    } else {
                        html()
                    }
                }
            }
        )

        val paused = scanner.start("http://192.168.8.1")
        assertEquals(ResearchStatus.PAUSED_SESSION, paused.status)
        assertTrue(paused.note.contains("Сессия"))
        assertTrue(scanner.hasResumableSession())

        val documentsBeforeResume = paused.documents.size
        sessionAlive = true
        val resumed = scanner.resume()

        assertEquals(ResearchStatus.COMPLETED, resumed.status)
        assertEquals(documentsBeforeResume, resumed.documents.size)
        assertTrue(resumed.endpoints.any {
            it.path == "/api/device/information" && it.status == ApiAvailabilityStatus.AVAILABLE
        })
        assertEquals(1, documentFetches["/"])
    }

    @Test
    fun `report contains paths but never response bodies`() = runTest {
        val secret = "SUPER_SECRET_SESSION_VALUE"
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                if (path == "/") {
                    html("/api/device/information")
                } else if (path == "/api/device/information") {
                    xml("<response><Token>$secret</Token></response>")
                } else {
                    HiLinkHttpResponse(
                        url = "http://192.168.8.1$path",
                        reachable = true,
                        statusCode = 404,
                        body = ""
                    )
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")
        val json = report.toJson()
        val text = report.toText()

        assertTrue(json.contains("\"endpoints\""))
        assertTrue(json.contains("/api/device/information"))
        assertFalse(json.contains(secret))
        assertFalse(text.contains(secret))
        assertTrue(text.contains("только GET"))
    }

    @Test
    fun `unnamed endpoint unsupported is reported as not supported`() = runTest {
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                when (path) {
                    "/" -> html("/api/device/feature-switch")
                    "/api/device/feature-switch" -> notFound()
                    else -> HiLinkHttpResponse(
                        url = "http://192.168.8.1$path",
                        reachable = true,
                        statusCode = 404,
                        body = ""
                    )
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")
        val endpoint = report.endpoints.first { it.path == "/api/device/feature-switch" }

        assertEquals(ApiAvailabilityStatus.NOT_FOUND, endpoint.status)
        assertEquals("100003", endpoint.apiErrorCode)
        assertTrue(endpoint.note.contains("100003"))
        val entry = report.catalog.first { it.api == "/api/device/feature-switch" }
        assertEquals(CatalogStatus.UNSUPPORTED, entry.status)
    }

    @Test
    fun `collects menu controls declared calls and builds catalog`() = runTest {
        val page = """
            <html><head><title>SMS</title></head><body>
            <a href="/html/sms.html">Сообщения</a>
            <form action="/api/sms/send-sms" method="post">
              <input type="text" name="Phone" placeholder="Номер" value="SECRET_VALUE">
              <select name="Mode"><option value="0">Немедленно</option></select>
              <button name="Send">Отправить</button>
            </form>
            <script>
              function sendSms(){ var m = "POST"; var u = "/api/sms/send-sms"; }
            </script>
            </body></html>
        """.trimIndent()

        val scanner = WebUiResearchScanner(
            fetch = { path ->
                when (path) {
                    "/" -> HiLinkHttpResponse(
                        url = "http://192.168.8.1/",
                        reachable = true,
                        statusCode = 200,
                        body = page,
                        headers = listOf(
                            com.huawei.routerinspector.models.HttpHeaderEntry("Content-Type", "text/html")
                        )
                    )
                    "/html/sms.html" -> html()
                    "/api/sms/send-sms" -> xml("<response><Index>1</Index></response>")
                    else -> HiLinkHttpResponse(
                        url = "http://192.168.8.1$path",
                        reachable = true,
                        statusCode = 404,
                        body = ""
                    )
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")

        assertTrue(report.menuItems.any { it.label == "Сообщения" && it.target == "/html/sms.html" })
        assertTrue(report.uiControls.any { it.kind == "поле ввода" && it.name == "Phone" && it.label == "Номер" })
        assertTrue(report.uiControls.any { it.kind == "список" && it.name == "Mode" && it.options.contains("Немедленно") })
        assertTrue(report.uiControls.any { it.label == "Отправить" })

        val entry = report.catalog.first { it.api == "/api/sms/send-sms" }
        assertEquals("SMS", entry.section)
        assertEquals(CatalogStatus.CONFIRMED_ON_ROUTER, entry.status)
        assertTrue(entry.params.contains("Index"))
        assertTrue(report.declaredApiCalls.any {
            it.path == "/api/sms/send-sms" && it.declaredMethod == "POST"
        })

        val json = report.toJson()
        assertTrue(json.contains("\"catalog\""))
        assertTrue(json.contains("\"catalogSummary\""))
        assertFalse(json.contains("SECRET_VALUE"))
        assertTrue(report.toText().contains("Каталог функций"))
    }

    @Test
    fun `catalog marks blocked operations as identified but never requested`() = runTest {
        val page = """
            <html><body>
              <a href="/api/device/reboot">Перезагрузка</a>
              <a href="/api/device/feature-switch">Функция</a>
            </body></html>
        """.trimIndent()
        val requested = mutableListOf<String>()

        val scanner = WebUiResearchScanner(
            fetch = { path ->
                requested.add(path)
                when (path) {
                    "/" -> HiLinkHttpResponse(
                        url = "http://192.168.8.1/",
                        reachable = true,
                        statusCode = 200,
                        body = page,
                        headers = listOf(
                            com.huawei.routerinspector.models.HttpHeaderEntry("Content-Type", "text/html")
                        )
                    )
                    "/api/device/feature-switch" -> notFound()
                    else -> HiLinkHttpResponse(
                        url = "http://192.168.8.1$path",
                        reachable = true,
                        statusCode = 404,
                        body = ""
                    )
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")

        assertFalse(requested.contains("/api/device/reboot"))
        val rebootEntry = report.catalog.first { it.api == "/api/device/reboot" }
        assertEquals(CatalogStatus.API_IDENTIFIED, rebootEntry.status)
        assertTrue(rebootEntry.note.contains("не запрашивает"))
        assertEquals(
            CatalogStatus.UNSUPPORTED,
            report.catalog.first { it.api == "/api/device/feature-switch" }.status
        )
        assertEquals(report.catalog.size, report.catalog.map { it.id }.distinct().size)
    }
}
