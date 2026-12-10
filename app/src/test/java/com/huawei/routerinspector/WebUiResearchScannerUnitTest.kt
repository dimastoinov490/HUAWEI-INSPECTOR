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
    fun `stores the root document and large pages instead of dropping them`() = runTest {
        val largeBody = "<html><body>" + "A".repeat(200_000) + "</body></html>"
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                when (path) {
                    "/" -> HiLinkHttpResponse(
                        url = "http://192.168.8.1/",
                        reachable = true,
                        statusCode = 200,
                        body = largeBody,
                        bytesRead = largeBody.toByteArray().size,
                        contentLength = largeBody.toByteArray().size.toLong(),
                        headers = listOf(
                            com.huawei.routerinspector.models.HttpHeaderEntry("Content-Type", "text/html")
                        )
                    )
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
        val resources = scanner.collectedResources()

        assertTrue(resources.containsKey("index-root.html"))
        assertEquals(largeBody.toByteArray().size, resources.getValue("index-root.html").bytes.size)
        assertFalse(resources.getValue("index-root.html").truncated)
        assertEquals(1, report.storedResources)
        val root = report.documents.first { it.path == "/" }
        assertTrue(root.sizeBytes > 128 * 1024)
        assertFalse(root.truncated)
    }

    @Test
    fun `truncated response is stored and flagged instead of being skipped`() = runTest {
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                if (path == "/") {
                    HiLinkHttpResponse(
                        url = "http://192.168.8.1/",
                        reachable = true,
                        statusCode = 200,
                        body = "<html>" + "B".repeat(1200) + "</html>",
                        truncated = true,
                        contentLength = 2_500_000,
                        bytesRead = 1200,
                        headers = listOf(
                            com.huawei.routerinspector.models.HttpHeaderEntry("Content-Type", "text/html")
                        )
                    )
                } else {
                    HiLinkHttpResponse(url = "http://192.168.8.1$path", reachable = true, statusCode = 404, body = "")
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")
        val stored = scanner.collectedResources().getValue("index-root.html")

        assertTrue(stored.truncated)
        assertTrue(stored.originalBytes >= 2_500_000)
        assertTrue(report.documents.first { it.path == "/" }.truncated)
        assertEquals(2_500_000L, report.documents.first { it.path == "/" }.declaredBytes)
        assertTrue(report.errors.any { it.contains("усечён") })
    }

    @Test
    fun `empty response is recorded with a reason and scanning continues`() = runTest {
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                if (path == "/") {
                    HiLinkHttpResponse(
                        url = "http://192.168.8.1/",
                        reachable = true,
                        statusCode = 200,
                        body = "<html><a href=\"/html/empty.html\">x</a></html>",
                        headers = listOf(
                            com.huawei.routerinspector.models.HttpHeaderEntry("Content-Type", "text/html")
                        )
                    )
                } else {
                    HiLinkHttpResponse(url = "http://192.168.8.1$path", reachable = true, statusCode = 200, body = "")
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")

        assertEquals(ResearchStatus.COMPLETED, report.status)
        assertTrue(report.skippedResources.any { it.path == "/html/empty.html" && it.reason.contains("Пустой") })
    }

    @Test
    fun `timeout is classified as a network error and does not pause the session`() = runTest {
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                when (path) {
                    "/" -> html("/api/device/information")
                    "/api/device/information" -> HiLinkHttpResponse(
                        url = "http://192.168.8.1/api/device/information",
                        reachable = false,
                        errorType = "TIMEOUT",
                        errorMessage = "Read timed out",
                        timedOut = true,
                        latencyMs = 6000
                    )
                    else -> HiLinkHttpResponse(url = "http://192.168.8.1$path", reachable = true, statusCode = 404, body = "")
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")

        assertEquals(ResearchStatus.COMPLETED, report.status)
        val endpoint = report.endpoints.first { it.path == "/api/device/information" }
        assertEquals(ApiAvailabilityStatus.ERROR, endpoint.status)
        assertTrue(endpoint.note.contains("Таймаут"))
        assertTrue(scanner.networkLog().any { it.error != null && it.latencyMs == 6000L })
    }

    @Test
    fun `keeps percent-encoded paths instead of rewriting them`() = runTest {
        val requested = mutableListOf<String>()
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                requested.add(path)
                if (path == "/") {
                    html("/html/na%20me.html")
                } else {
                    HiLinkHttpResponse(
                        url = "http://192.168.8.1$path",
                        reachable = true,
                        statusCode = 200,
                        body = "<html>ok</html>",
                        headers = listOf(
                            com.huawei.routerinspector.models.HttpHeaderEntry("Content-Type", "text/html")
                        )
                    )
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")

        assertTrue(requested.contains("/html/na%20me.html"))
        assertTrue(scanner.collectedResources().containsKey("html/na%20me.html"))
        assertTrue(report.documents.any { it.path == "/html/na%20me.html" })
    }

    @Test
    fun `static pages whose names mention upgrade or backup are still read`() = runTest {
        val requested = mutableListOf<String>()
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                requested.add(path)
                when (path) {
                    "/" -> html("/html/upgrade.html", "/html/backup.html", "/js/firmware.js", "/api/device/reboot")
                    "/api/device/reboot" -> notFound()
                    else -> HiLinkHttpResponse(
                        url = "http://192.168.8.1$path",
                        reachable = true,
                        statusCode = 200,
                        body = "<html>ok</html>",
                        headers = listOf(
                            com.huawei.routerinspector.models.HttpHeaderEntry("Content-Type", "text/html")
                        )
                    )
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")

        assertTrue(requested.contains("/html/upgrade.html"))
        assertTrue(requested.contains("/html/backup.html"))
        assertTrue(requested.contains("/js/firmware.js"))
        assertFalse(requested.contains("/api/device/reboot"))
        assertTrue(report.skippedPaths.contains("/api/device/reboot"))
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

    @Test
    fun `reads emui menu_v2 config xml and queues the pages it declares`() = runTest {
        val config = """
            <config>
              <menu_v2>
                <main>
                  <wlanbasicsettings>
                    <pagename>wlanbasicsettings</pagename>
                  </wlanbasicsettings>
                  <dhcpsettings/>
                </main>
              </menu_v2>
            </config>
        """.trimIndent()

        val requested = mutableListOf<String>()
        val scanner = WebUiResearchScanner(
            fetch = { path ->
                requested.add(path)
                when (path) {
                    "/config/global/config.xml" -> xml(config)
                    "/js/wlanbasicsettings.js" -> HiLinkHttpResponse(
                        url = "http://192.168.8.1/js/wlanbasicsettings.js",
                        reachable = true,
                        statusCode = 200,
                        body = "var a = \"/api/wlan/basic-settings\";",
                        headers = listOf(
                            com.huawei.routerinspector.models.HttpHeaderEntry(
                                "Content-Type",
                                "application/javascript"
                            )
                        )
                    )
                    "/api/wlan/basic-settings" -> xml("<response><SsidName>Synthetic</SsidName></response>")
                    else -> notFound()
                }
            }
        )

        val report = scanner.start("http://192.168.8.1")

        assertTrue(requested.contains("/config/global/config.xml"))
        assertTrue(requested.contains("/js/wlanbasicsettings.js"))
        assertTrue(report.menuItems.any { it.target == "/js/wlanbasicsettings.js" })
        assertTrue(report.endpoints.any { it.path == "/api/wlan/basic-settings" })
        assertTrue(report.documents.any { it.path == "/config/global/config.xml" && it.kind == "XML" })
    }
    @Test
    fun `manual stop leaves the remaining research queue resumable`() = runTest {
        lateinit var scanner: WebUiResearchScanner
        scanner = WebUiResearchScanner(
            fetch = {
                scanner.stop()
                html()
            },
            maxDocuments = 10,
            maxEndpointProbes = 10
        )

        val report = scanner.start("http://192.168.8.1")

        assertEquals(ResearchStatus.PAUSED_SESSION, report.status)
        assertTrue(report.note.contains("остановлено пользователем", ignoreCase = true))
        assertTrue(scanner.hasResumableSession())
    }

}
