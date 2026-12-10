package com.huawei.routerinspector

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiErrorMapper
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.HttpHeaderEntry
import com.huawei.routerinspector.scanner.CatalogStatus
import com.huawei.routerinspector.scanner.ResearchStatus
import com.huawei.routerinspector.scanner.WebUiResearchScanner
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixture test against a realistic E5576-322 style WebUI (frames, Russian/English menu, jQuery
 * `$.ajax` handlers, XML HiLink payloads, 100003 answers and one HTTP 403 page).
 *
 * It proves the catalog extraction end to end without a router: menu/controls/scripts are found,
 * GET-only probing is respected, blocked operations are never requested, and the resulting
 * statuses (found / confirmed by GET / unsupported / access denied / identified only) match what
 * the firmware answered. Every value below is invented; only the shapes mirror the device.
 */
class WebUiResearchScannerFixtureTest {

    private class E5576WebUiFixture {
        val requested = mutableListOf<String>()

        private val indexPage = """
            <!DOCTYPE html>
            <html>
            <head>
            <meta http-equiv="Content-Type" content="text/html; charset=utf-8">
            <title>HUAWEI Mobile WiFi</title>
            <script type="text/javascript" src="/js/public.js"></script>
            </head>
            <body>
              <div id="header">
                <a href="/html/home.html">Home</a>
                <a href="/html/status.html">Status</a>
              </div>
            </body>
            </html>
        """.trimIndent()

        private val homePage = """
            <html><head><title>HUAWEI Mobile WiFi</title></head>
            <body>
            <div id="menu">
              <a href="/html/status.html">Status</a>
              <a href="/html/sms.html">SMS</a>
              <a href="/html/network.html">Network</a>
              <a href="/html/wifi.html">Wi-Fi</a>
              <a href="/html/security.html">Security</a>
              <a href="/html/update.html">Update</a>
            </div>
            <script type="text/javascript" src="/js/main.js"></script>
            </body></html>
        """.trimIndent()

        private val statusPage = """
            <html><head><title>Status</title></head>
            <body>
            <div id="signal">--</div>
            <script type="text/javascript">
              function loadStatus() {
                jQuery.loadRemote("/api/monitoring/status", "#signal");
              }
            </script>
            </body></html>
        """.trimIndent()

        private val smsPage = """
            <html><head><title>SMS</title></head>
            <body>
            <form action="/api/sms/send-sms" method="post" name="smsForm">
              <input type="text" name="phoneNumber" placeholder="Phone number">
              <textarea name="smsContent" placeholder="Message"></textarea>
              <select name="smspara" aria-label="Send mode">
                <option value="0">Immediate</option>
                <option value="1">Scheduled</option>
              </select>
              <input type="submit" name="Send" value="Send">
            </form>
            <a href="/html/sms-inbox.html">Inbox</a>
            <script type="text/javascript">
            function loadSmsList() {
                $.ajax({
                    url: "/api/sms/sms-list",
                    type: "GET",
                    data: "<Request><PageIndex>1</PageIndex><ReadCount>20</ReadCount></Request>",
                    success: function (xml) { renderSmsList(xml); },
                    error: function () { showSmsError(); }
                });
            }

            // Inbox, outbox and drafts are all served by /api/sms/sms-list; the BoxType element
            // of the request body selects the folder, so one endpoint covers the whole section.
            function renderSmsList(xml) {
                var items = xml.getElementsByTagName("Message");
                document.getElementById("smsCount").innerHTML = items.length;
            }

            function showSmsError() { document.getElementById("smsTip").innerHTML = "read failed"; }

            function sendSms() {
                $.ajax({
                    url: "/api/sms/send-sms",
                    type: "POST",
                    data: "<Request><Phone>" + phone + "</Phone><Content>" + text + "</Content></Request>"
                });
            }

            function deleteSms() {
                $.ajax({ url: "/api/sms/delete-sms", type: "POST", data: "<Request><Index>40000</Index></Request>" });
            }
            </script>
            </body></html>
        """.trimIndent()

        private val networkPage = """
            <html><head><title>Network</title></head>
            <body>
            <a href="/api/net/plmn-list">Scan networks</a>
            <script type="text/javascript">
            function loadProfiles() {
                $.ajax({ url: "/api/dialup/profiles", type: "GET" });
            }
            </script>
            </body></html>
        """.trimIndent()

        private val wifiPage = """
            <html><head><title>Wi-Fi</title></head>
            <body>
            <input type="text" id="ssid" placeholder="SSID">
            <script type="text/javascript">
            function loadWifi() {
                $.ajax({ url: "/api/wlan/basic-settings", type: "GET" });
            }

            // Basic settings are sent as one XML body: SSID, auth mode, encryption mode and the
            // WPA pre-shared key. The scanner only records the field names it sees in the code,
            // and it never replays the request: the save below is only read as markup, the only
            // operation aimed at this path is a GET issued by the scanner itself.
            function saveWifi() {
                $.ajax({ url: "/api/wlan/basic-settings", type: "POST",
                         data: "<Request><WifiSsid>" + ssid + "</WifiSsid><WifiAuthmode>3</WifiAuthmode></Request>" });
            }
            </script>
            </body></html>
        """.trimIndent()

        private val securityPage = """
            <html><head><title>Security</title></head>
            <body>
            <script type="text/javascript">
            function loadMacFilter() {
                $.ajax({ url: "/api/security/mac-filter", type: "GET" });
            }
            </script>
            </body></html>
        """.trimIndent()

        private val updatePage = """
            <html><head><title>Update</title></head>
            <body>
            <script type="text/javascript">
            function checkUpdate() {
                $.ajax({ url: "/api/online-update/status", type: "GET" });
            }
            </script>
            </body></html>
        """.trimIndent()

        private val publicJs = """
            var publicConfig = { baseUrl: "", language: "en-us" };

            function getXmlDocument(status) {
                return this.responseXML;
            }
        """.trimIndent()

        private val mainJs = """
            var pollTimer = null;

            function refreshStatus() {
                $.ajax({
                    url: "/api/monitoring/status",
                    type: "GET",
                    dataType: "xml",
                    success: function (xml) { renderSignal(xml); },
                    error: function () { renderOffline(); }
                });
            }

            function renderSignal(xml) { document.getElementById("signal").innerHTML = "on"; }

            function renderOffline() { document.getElementById("signal").innerHTML = "off"; }

            function loadDeviceInformation() {
                $.ajax({
                    url: "/api/device/information",
                    type: "GET",
                    dataType: "xml",
                    success: function (xml) { renderDevice(xml); }
                });
            }

            // The device name, serial number, IMEI and firmware versions live behind this GET.
            function renderDevice(xml) { document.getElementById("device").innerHTML = "loaded"; }

            function getUssdResult() {
                $.ajax({ url: "/api/ussd/get", type: "GET" });
            }

            function startReboot() {
                $.ajax({ url: "/api/device/reboot", type: "POST" });
            }

            function startFirmwareUpdate() {
                $.ajax({ url: "/api/online-update/update", type: "POST" });
            }
        """.trimIndent()

        fun fetch(path: String): HiLinkHttpResponse {
            requested.add(path)
            return when (path) {
                "/", "/html/index.html" -> html(path, indexPage)
                "/html/home.html" -> html(path, homePage)
                "/html/status.html" -> html(path, statusPage)
                "/html/sms.html" -> html(path, smsPage)
                "/html/network.html" -> html(path, networkPage)
                "/html/wifi.html" -> html(path, wifiPage)
                "/html/security.html" -> html(path, securityPage)
                "/html/update.html" -> html(path, updatePage)
                "/js/public.js" -> js(path, publicJs)
                "/js/main.js" -> js(path, mainJs)
                "/api/monitoring/status" -> xml(
                    path,
                    "<response><ConnectionStatus>901</ConnectionStatus><SignalIcon>5</SignalIcon>" +
                        "<SignalBar>5</SignalBar><CurrentNetworkType>19</CurrentNetworkType>" +
                        "<RoamingStatus>0</RoamingStatus></response>"
                )
                "/api/device/information" -> xml(
                    path,
                    "<response><DeviceName>E5576-322</DeviceName>" +
                        "<SerialNumber>FIXTURE_SERIAL_9X8Y7Z</SerialNumber>" +
                        "<Imei>FIXTURE_IMEI_860000000000000</Imei>" +
                        "<HardwareVersion>CL1E5573SM11</HardwareVersion>" +
                        "<SoftwareVersion>21.328.62.00.00</SoftwareVersion>" +
                        "<WebUIVersion>17.100.14.03.03</WebUIVersion></response>"
                )
                "/api/sms/sms-list" -> xml(
                    path,
                    "<response><Count>1</Count><Messages><Message><Index>40000</Index>" +
                        "<Phone>FIXTURE_PHONE_79160000000</Phone>" +
                        "<Content>FIXTURE_SMS_BODY</Content><Date>2026-12-07 10:00:00</Date>" +
                        "</Message></Messages></response>"
                )
                "/api/wlan/basic-settings" -> xml(
                    path,
                    "<response><WifiSsid>HUAWEI-FIXTURE</WifiSsid><WifiAuthmode>3</WifiAuthmode>" +
                        "<WifiWpapsk>FIXTURE_WIFI_KEY</WifiWpapsk></response>"
                )
                "/api/online-update/status" -> xml(
                    path,
                    "<response><CheckStatus>0</CheckStatus>" +
                        "<CurrentVersion>21.328.62.00.00</CurrentVersion></response>"
                )
                "/api/ussd/get" -> xml(
                    path,
                    "<response><content>FIXTURE_USSD_RESULT</content></response>"
                )
                // POST-only endpoint hit with GET: firmware answers 100003, treated as unsupported.
                "/api/sms/send-sms" -> xml(path, "<error><code>100003</code></error>").copy(
                    apiError = HuaweiErrorMapper.fromCode("100003"),
                    endpointUnsupported = true
                )
                // 100003 without the endpoint-unsupported proof: access problem, not a missing path.
                "/api/dialup/profiles" -> xml(path, "<error><code>100003</code></error>").copy(
                    apiError = HuaweiErrorMapper.fromCode("100003")
                )
                "/api/security/mac-filter" -> HiLinkHttpResponse(
                    url = "http://192.168.8.1$path",
                    reachable = true,
                    statusCode = 403,
                    body = "<html><body>403 Forbidden</body></html>",
                    headers = listOf(HttpHeaderEntry("Content-Type", "text/html"))
                )
                else -> HiLinkHttpResponse(
                    url = "http://192.168.8.1$path",
                    reachable = true,
                    statusCode = 404,
                    body = ""
                )
            }
        }

        private fun html(path: String, body: String) = HiLinkHttpResponse(
            url = "http://192.168.8.1$path",
            reachable = true,
            statusCode = 200,
            body = body,
            headers = listOf(HttpHeaderEntry("Content-Type", "text/html; charset=utf-8"))
        )

        private fun js(path: String, body: String) = HiLinkHttpResponse(
            url = "http://192.168.8.1$path",
            reachable = true,
            statusCode = 200,
            body = body,
            headers = listOf(HttpHeaderEntry("Content-Type", "application/javascript"))
        )

        private fun xml(path: String, body: String) = HiLinkHttpResponse(
            url = "http://192.168.8.1$path",
            reachable = true,
            statusCode = 200,
            body = body,
            headers = listOf(HttpHeaderEntry("Content-Type", "text/xml; charset=utf-8"))
        )
    }

    @Test
    fun `realistic e5576 webui fixture produces the expected function catalog`() = runTest {
        val fixture = E5576WebUiFixture()
        val scanner = WebUiResearchScanner(fetch = fixture::fetch)

        val report = scanner.start("http://192.168.8.1")

        assertEquals(ResearchStatus.COMPLETED, report.status)
        assertTrue(report.errors.isEmpty())
        assertFalse(scanner.hasResumableSession())

        // ---- pages, scripts, menu ----------------------------------------------------------
        assertTrue(report.documents.any { it.path == "/html/sms.html" && it.kind == "HTML" && it.title == "SMS" })
        assertTrue(report.documents.any { it.path == "/js/main.js" && it.kind == "JS" })
        assertTrue(
            report.jsFiles.first { it.path == "/js/main.js" }.functions.containsAll(
                listOf("refreshStatus", "loadDeviceInformation", "getUssdResult", "startReboot")
            )
        )
        assertTrue(report.menuItems.any { it.page == "/html/home.html" && it.label == "SMS" && it.target == "/html/sms.html" })
        assertTrue(report.menuItems.any { it.label == "Wi-Fi" && it.target == "/html/wifi.html" })

        // ---- controls (names and labels only, never values) --------------------------------
        assertTrue(report.uiControls.any { it.name == "phoneNumber" && it.label == "Phone number" })
        assertTrue(report.uiControls.any { it.kind == "многострочное поле" && it.name == "smsContent" })
        assertEquals(
            listOf("Immediate", "Scheduled"),
            report.uiControls.first { it.name == "smspara" }.options
        )
        assertTrue(report.uiControls.any { it.kind == "кнопка" && it.name == "Send" && it.page == "/html/sms.html" })
        assertTrue(report.uiControls.any { it.kind == "форма" && it.name == "/api/sms/send-sms" && it.label == "метод POST" })

        // ---- declared API calls ------------------------------------------------------------
        val smsListCall = report.declaredApiCalls.first { it.path == "/api/sms/sms-list" }
        assertEquals("GET", smsListCall.declaredMethod)
        assertTrue(smsListCall.requestFields.contains("PageIndex"))
        val sendSmsCall = report.declaredApiCalls.first { it.path == "/api/sms/send-sms" }
        assertEquals("POST", sendSmsCall.declaredMethod)
        assertTrue(sendSmsCall.requestFields.containsAll(listOf("Phone", "Content")))
        assertEquals("POST", report.declaredApiCalls.first { it.path == "/api/device/reboot" }.declaredMethod)

        // ---- endpoints: only GET was ever issued -------------------------------------------
        assertTrue(report.endpoints.all { it.methods == listOf("GET") })
        assertEquals(
            ApiAvailabilityStatus.AVAILABLE,
            report.endpoints.first { it.path == "/api/online-update/status" }.status
        )
        assertEquals(
            ApiAvailabilityStatus.AUTH_REQUIRED,
            report.endpoints.first { it.path == "/api/dialup/profiles" }.status
        )
        assertEquals(
            ApiAvailabilityStatus.FORBIDDEN,
            report.endpoints.first { it.path == "/api/security/mac-filter" }.status
        )
        assertTrue(
            report.endpoints.first { it.path == "/api/wlan/basic-settings" }
                .declaredMethods.containsAll(listOf("GET", "POST"))
        )

        // ---- catalog statuses and sections ------------------------------------------------
        fun entry(api: String) = report.catalog.first { it.api == api }

        assertEquals(CatalogStatus.CONFIRMED_ON_ROUTER, entry("/api/monitoring/status").status)
        assertEquals("Мониторинг", entry("/api/monitoring/status").section)
        assertEquals(CatalogStatus.CONFIRMED_ON_ROUTER, entry("/api/device/information").status)
        assertEquals("Устройство", entry("/api/device/information").section)
        assertTrue(entry("/api/device/information").params.contains("Imei"))

        assertEquals(CatalogStatus.CONFIRMED_ON_ROUTER, entry("/api/sms/sms-list").status)
        assertEquals("SMS", entry("/api/sms/sms-list").section)
        // GET on a POST-only endpoint answers 100003, but the WebUI declares POST for it: the
        // catalog reports the operation as identified (needs POST), not as unsupported.
        assertEquals(CatalogStatus.API_IDENTIFIED, entry("/api/sms/send-sms").status)
        assertTrue(entry("/api/sms/send-sms").note.contains("POST"))
        assertEquals("Wi-Fi", entry("/api/wlan/basic-settings").section)
        assertEquals(CatalogStatus.CONFIRMED_ON_ROUTER, entry("/api/wlan/basic-settings").status)
        assertEquals("Обновление прошивки", entry("/api/online-update/status").section)
        assertEquals(CatalogStatus.CONFIRMED_ON_ROUTER, entry("/api/online-update/status").status)
        assertEquals("USSD", entry("/api/ussd/get").section)

        assertEquals(CatalogStatus.ACCESS_DENIED, entry("/api/dialup/profiles").status)
        assertEquals("Мобильная сеть", entry("/api/dialup/profiles").section)
        assertEquals(CatalogStatus.ACCESS_DENIED, entry("/api/security/mac-filter").status)
        assertEquals("Безопасность", entry("/api/security/mac-filter").section)

        // A page linked by the WebUI but not served by this firmware is not "found".
        val missingPage = report.catalog.first { it.page == "/html/sms-inbox.html" }
        assertEquals(CatalogStatus.UNSUPPORTED, missingPage.status)
        assertTrue(missingPage.note.contains("HTTP 404"))

        // ---- blocked operations are identified but never requested ------------------------
        val blocked = listOf(
            "/api/device/reboot",
            "/api/sms/delete-sms",
            "/api/online-update/update",
            "/api/net/plmn-list"
        )
        blocked.forEach { path ->
            assertTrue(path, report.skippedPaths.contains(path))
            assertFalse(path, fixture.requested.contains(path))
            val blockedEntry = entry(path)
            assertEquals(CatalogStatus.API_IDENTIFIED, blockedEntry.status)
            assertTrue(blockedEntry.note.contains("не запрашивает"))
        }

        // ---- report hygiene ---------------------------------------------------------------
        assertEquals(report.catalog.size, report.catalog.map { it.id }.distinct().size)
        assertEquals(0, report.catalogCount(CatalogStatus.UNKNOWN))
        assertTrue(report.catalog.all { it.title.isNotBlank() && it.section.isNotBlank() })
        assertTrue(report.catalog.all { it.purpose.isNotBlank() && it.note.isNotBlank() })

        val json = report.toJson()
        val text = report.toText()
        listOf(
            "FIXTURE_SERIAL_9X8Y7Z",
            "FIXTURE_IMEI_860000000000000",
            "FIXTURE_PHONE_79160000000",
            "FIXTURE_SMS_BODY",
            "FIXTURE_WIFI_KEY",
            "FIXTURE_USSD_RESULT"
        ).forEach { secret ->
            assertFalse(secret, json.contains(secret))
            assertFalse(secret, text.contains(secret))
        }
        assertTrue(json.contains("\"Imei\""))
        assertTrue(json.contains("\"Phone\""))
        assertTrue(json.contains("\"catalog\""))
        assertTrue(text.contains("только GET"))
        assertTrue(text.contains("[Каталог функций]"))
        assertTrue(report.confirmedCount >= 5)
        // Every available GET endpoint becomes exactly one "confirmed on router" catalog entry.
        assertEquals(report.availableCount, report.confirmedCount)
    }
}
