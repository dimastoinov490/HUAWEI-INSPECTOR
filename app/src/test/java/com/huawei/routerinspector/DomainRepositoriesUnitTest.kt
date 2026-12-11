package com.huawei.routerinspector

import androidx.test.core.app.ApplicationProvider
import com.huawei.routerinspector.data.repository.DeviceInformationRepository
import com.huawei.routerinspector.data.repository.NetworkInformationRepository
import com.huawei.routerinspector.data.repository.RouterDiagnosticRepository
import com.huawei.routerinspector.data.repository.TrafficRepository
import com.huawei.routerinspector.data.repository.WifiInformationRepository
import com.huawei.routerinspector.hilink.HiLinkAuthOutcome
import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiCryptoUtils
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.InMemoryCredentialVault
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthFamily
import com.huawei.routerinspector.models.AuthProtocolKind
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConfidenceStatus
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DeviceIdentityInfo
import com.huawei.routerinspector.models.DiagnosticFailureCategory
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.models.DiscoveredApiEndpoint
import com.huawei.routerinspector.models.HttpHeaderEntry
import com.huawei.routerinspector.models.ProtocolProbeResult
import com.huawei.routerinspector.models.SessionInfo
import com.huawei.routerinspector.models.WebUiAuthProfile
import com.huawei.routerinspector.utils.NetworkUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])

class DomainRepositoriesUnitTest {

    @Test
    fun `xml parser extracts flat fields and error blocks`() {
        val okXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <response>
                <DeviceName>E5576-322</DeviceName>
                <HardwareVersion>CL1E5576M</HardwareVersion>
                <SoftwareVersion>10.0.5.1(H192SP3C983)</SoftwareVersion>
                <Imei>861234567890123</Imei>
            </response>
        """.trimIndent()

        val fields = HuaweiPayloadParser.parseFlatFields(okXml)
        assertEquals("E5576-322", fields["DeviceName"])
        assertEquals("CL1E5576M", fields["HardwareVersion"])
        assertEquals("861234567890123", fields["Imei"])
        assertNull(HuaweiPayloadParser.extractApiError(okXml))

        val errXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <error>
                <code>108006</code>
                <message></message>
            </error>
        """.trimIndent()
        val apiErr = HuaweiPayloadParser.extractApiError(errXml)
        assertEquals("108006", apiErr?.code)
        assertTrue(apiErr?.isWrongCredentials == true)
    }

    @Test
    fun `json parser extracts nested fields, arrays, and huawei error codes`() {
        val okJson = """
            {
              "response": {
                "DeviceName": "E5576-322",
                "Manufacturer": "Huawei",
                "Imei": "860000111122223"
              }
            }
        """.trimIndent()
        val fields = HuaweiPayloadParser.parseFlatFields(okJson)
        assertEquals("E5576-322", fields["DeviceName"])
        assertEquals("Huawei", fields["Manufacturer"])
        assertEquals("860000111122223", fields["Imei"])
        assertNull(HuaweiPayloadParser.extractApiError(okJson))

        val hostsJson = """
            {
              "Hosts": [
                {"HostName": "Pixel-8", "IpAddress": "192.168.8.101", "MacAddress": "AA:BB:CC:11:22:33", "InterfaceType": "Wireless", "Active": 1}
              ]
            }
        """.trimIndent()
        val hostItems = HuaweiPayloadParser.parseJsonObjectArray(hostsJson, listOf("Hosts"))
        assertEquals(1, hostItems.size)
        assertEquals("Pixel-8", hostItems[0]["HostName"])

        val errJson = """{"error":{"code":"125002","message":"session expired"}}"""
        val err = HuaweiPayloadParser.extractApiError(errJson)
        assertEquals("125002", err?.code)
        assertTrue(err?.isSessionExpired == true)
    }

    @Test
    fun `huawei api error codes map accurately`() {
        assertTrue(HuaweiPayloadParser.buildError("108002").isWrongCredentials)
        assertTrue(HuaweiPayloadParser.buildError("125003").isCsrfError)
        assertFalse(HuaweiPayloadParser.buildError("125003").isSessionExpired)
        assertTrue(HuaweiPayloadParser.buildError("100002").isUnsupportedApi)
        assertTrue(HuaweiPayloadParser.buildError("100003").isAuthRequired)
    }

    @Test
    fun `unauthenticated mode never fabricates network, signal, wifi, or traffic data`() {
        val netRepo = NetworkInformationRepository()
        val wifiRepo = WifiInformationRepository()
        val trafficRepo = TrafficRepository()
        val devRepo = DeviceInformationRepository()

        val mobile = netRepo.parseMobileNetworkInfo(emptyMap(), isAuthenticated = false)
        val signal = netRepo.parseRadioSignalInfo(emptyMap(), isAuthenticated = false)
        val wifi = wifiRepo.parseWifiInfo(emptyMap(), ApiAvailabilityStatus.NOT_CHECKED, isAuthenticated = false)
        val traffic = trafficRepo.parseTrafficStats(emptyMap(), null, isAuthenticated = false)
        val device = devRepo.parseDeviceInformation(emptyMap(), DeviceIdentityInfo(), isAuthenticated = false)

        assertFalse(mobile.available)
        assertNull(mobile.operatorName)
        assertFalse(signal.available)
        assertNull(signal.rsrpDbm)
        assertFalse(wifi.available)
        assertNull(wifi.ssid)
        assertFalse(traffic.available)
        assertNull(traffic.totalDownloadBytes)
        assertEquals(ConfidenceStatus.UNAVAILABLE, device.imei.confidence)
        assertNull(device.imei.value)
    }

    @Test
    fun `network, signal, wifi, and traffic repositories parse authentic HiLink XML responses`() {
        val responses = mapOf(
            "/api/monitoring/status" to okResp(
                "<response><ConnectionStatus>901</ConnectionStatus><SignalIcon>4</SignalIcon><CurrentNetworkType>19</CurrentNetworkType><SimStatus>1</SimStatus><CurrentWifiUser>2</CurrentWifiUser></response>"
            ),
            "/api/net/current-plmn" to okResp(
                "<response><State>0</State><FullName>MTS RUS</FullName><Numeric>25001</Numeric></response>"
            ),
            "/api/device/signal" to okResp(
                "<response><pci>214</pci><cell_id>1234567</cell_id><rsrq>-9dB</rsrq><rsrp>-88dBm</rsrp><rssi>-65dBm</rssi><sinr>14dB</sinr><band>3</band><earfcn>DL:1600 UL:19600</earfcn></response>"
            ),
            "/api/monitoring/traffic-statistics" to okResp(
                "<response><CurrentConnectTime>3665</CurrentConnectTime><CurrentDownloadRate>1048576</CurrentDownloadRate><CurrentUploadRate>524288</CurrentUploadRate><TotalDownload>536870912</TotalDownload><TotalUpload>104857600</TotalUpload></response>"
            ),
            "/api/wlan/basic-settings" to okResp(
                "<response><WifiEnable>1</WifiEnable><WifiSsid>E5576-Net</WifiSsid><WifiChannel>6</WifiChannel><WifiAuthmode>WPA2-PSK</WifiAuthmode><WifiWpaencryptionmodes>AES</WifiWpaencryptionmodes></response>"
            ),
            "/api/wlan/host-list" to okResp(
                "<response><Hosts><Host><HostName>Laptop</HostName><IpAddress>192.168.8.100</IpAddress><MacAddress>00:11:22:33:44:55</MacAddress><InterfaceType>Wireless</InterfaceType><Active>1</Active></Host></Hosts></response>"
            )
        )

        val netRepo = NetworkInformationRepository()
        val mobile = netRepo.parseMobileNetworkInfo(responses, isAuthenticated = true)
        assertTrue(mobile.available)
        assertEquals("MTS RUS", mobile.operatorName)
        assertEquals("250", mobile.mcc)
        assertEquals("01", mobile.mnc)
        assertEquals("4G / LTE", mobile.networkType)
        assertEquals("SIM-карта установлена", mobile.simStatus)

        val signal = netRepo.parseRadioSignalInfo(responses, isAuthenticated = true)
        assertTrue(signal.available)
        assertEquals(-88, signal.rsrpDbm)
        assertEquals(-9.0, signal.rsrqDb)
        assertEquals(14.0, signal.sinrDb)
        assertEquals("214", signal.pci)
        assertEquals("Band 3", signal.lteBand)

        val traffic = TrafficRepository().parseTrafficStats(responses, mobile.connectionStatus, isAuthenticated = true)
        assertTrue(traffic.available)
        assertEquals(1048576L, traffic.currentDownloadRateBytesPerSec)
        assertEquals(3665L, traffic.currentConnectSeconds)

        val wifi = WifiInformationRepository().parseWifiInfo(responses, ApiAvailabilityStatus.AVAILABLE, isAuthenticated = true)
        assertTrue(wifi.available)
        assertEquals("E5576-Net", wifi.ssid)
        assertEquals("2.4 ГГц", wifi.frequencyBand)
        assertEquals("WPA2-PSK (AES)", wifi.securityMode)
        assertEquals(1, wifi.clients.size)
        assertEquals("Laptop", wifi.clients[0].hostName)
    }

    @Test
    fun `sensitive tokens and cookies are redacted from headers and report text`() {
        val headers = listOf(
            HttpHeaderEntry("Server", "NWS_SP"),
            HttpHeaderEntry("Set-Cookie", "SessionID=SECRET12345; Path=/; HttpOnly"),
            HttpHeaderEntry("__RequestVerificationToken", "TOKEN_XYZ_999")
        )
        val redacted = HuaweiCryptoUtils.redactHeaders(headers)
        assertEquals("NWS_SP", redacted[0].value)
        assertFalse(redacted[1].value.contains("SECRET12345"))
        assertEquals("[REDACTED]", redacted[2].value)

        val rawText = "Cookie: SessionID=ABC999; <TokInfo>TOK_SECRET</TokInfo>"
        val cleanText = HuaweiCryptoUtils.redactSensitiveText(rawText)
        assertFalse(cleanText.contains("ABC999"))
        assertFalse(cleanText.contains("TOK_SECRET"))
    }

    @Test
    fun `device and radio repositories parse IMSI, ICCID, Temperature, TAC, LAC and leave missing tags unfabricated`() {
        val devRepo = DeviceInformationRepository()
        val netRepo = NetworkInformationRepository()

        val fullXml = """
            <response>
                <DeviceName>B535-232</DeviceName>
                <Imei>861111222233334</Imei>
                <Imsi>250019988776655</Imsi>
                <Iccid>8970101234567890123</Iccid>
            </response>
        """.trimIndent()
        val responsesWithOptionalTags = mapOf(
            "/api/device/information" to okResp(fullXml),
            "/api/device/signal" to okResp("<response><cell_id>998877</cell_id><pci>120</pci><tac>5100</tac></response>")
        )

        val devInfo = devRepo.parseDeviceInformation(responsesWithOptionalTags, DeviceIdentityInfo(), isAuthenticated = true)
        assertEquals("250019988776655", devInfo.imsi.value)
        assertEquals("8970101234567890123", devInfo.iccid.value)
        assertNull(devInfo.temperature.value)
        assertEquals(ConfidenceStatus.UNAVAILABLE, devInfo.temperature.confidence)

        val sigInfo = netRepo.parseRadioSignalInfo(responsesWithOptionalTags, isAuthenticated = true)
        assertEquals("5100", sigInfo.tac)
        assertNull(sigInfo.lac)

        // When firmware explicitly returns Temperature and lac, parse them faithfully
        val withTempAndLac = mapOf(
            "/api/device/information" to okResp("<response><Temperature>39C</Temperature></response>"),
            "/api/device/signal" to okResp("<response><tac>5100</tac><lac>1422</lac></response>")
        )
        assertEquals("39C", devRepo.parseDeviceInformation(withTempAndLac, DeviceIdentityInfo(), isAuthenticated = true).temperature.value)
        assertEquals("1422", netRepo.parseRadioSignalInfo(withTempAndLac, isAuthenticated = true).lac)
    }

    @Test
    fun `diagnostic repository switches router gateway cleanly on Wi-Fi change and builds 13 diagnostic steps`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val sm = HuaweiSessionManager(InMemoryCredentialVault())
        sm.updateSesInfo("SessionID=OLD_ROUTER")
        sm.replaceCsrfToken("OLD_CSRF")
        sm.markAuthenticated(
            baseUrl = "http://192.168.1.1",
            username = "admin",
            password = "pass",
            rememberCredentials = false,
            hostForVault = "192.168.1.1",
            profile = WebUiAuthProfile(family = AuthFamily.MBB, protocolKind = AuthProtocolKind.HILINK_SCRAM_SHA256)
        )

        val repo = RouterDiagnosticRepository(appContext = ctx, sessionManager = sm)
        repo.updateTargetHost("192.168.1.1")

        val switched = repo.handleWifiNetworkChange(
            NetworkUtils.WifiNetworkState(isWifiConnected = true, gatewayIp = "192.168.8.1")
        )
        assertEquals("192.168.8.1", switched)
        assertEquals("192.168.8.1", repo.snapshot.value.targetHost)
        assertEquals(AuthSessionState.LOGGED_OUT, repo.snapshot.value.sessionInfo.state)

        // Verify 13 diagnostic steps & specific failure categories
        val diagSnap = DiagnosticSnapshot(
            targetHost = "192.168.8.1",
            wifiConnected = true,
            detectedGatewayIp = "192.168.8.1",
            connectionState = ConnectionState.PARTIAL,
            httpProbe = ProtocolProbeResult(
                scheme = "HTTP",
                requestUrl = "http://192.168.8.1",
                reachable = true,
                statusCode = 200,
                webUiAccessible = true
            ),
            sessionInfo = SessionInfo(
                state = AuthSessionState.ERROR,
                hasSessionCookie = true,
                hasCsrfToken = false,
                authProfile = WebUiAuthProfile(
                    family = AuthFamily.MBB,
                    protocolKind = AuthProtocolKind.HILINK_SCRAM_SHA256,
                    sesTokInfoStatusCode = 307,
                    sesTokInfoRedirectLocation = "/html/index.html?origin=abc",
                    detectedPasswordType = 4,
                    externPasswordType = 1,
                    rsaPaddingType = 1
                )
            ),
            discoveredApis = listOf(
                DiscoveredApiEndpoint(
                    path = "/api/device/information",
                    groupName = "Устройство",
                    format = "XML",
                    status = ApiAvailabilityStatus.REDIRECT_307,
                    httpCode = 307,
                    redirectLocation = "/html/index.html?origin=abc"
                )
            )
        )
        val steps = repo.buildDiagnosticSteps(
            diagSnap,
            HiLinkAuthOutcome.Failure("Неверный пароль", errorCode = "108006", isWrongCredentials = true)
        )
        assertEquals(13, steps.size)
        assertEquals(DiagnosticStepStatus.PASS, steps[0].status)
        assertEquals(DiagnosticStepStatus.PASS, steps[1].status)
        assertEquals(DiagnosticStepStatus.PASS, steps[2].status)
        assertEquals(DiagnosticStepStatus.PASS, steps[3].status)
        assertEquals(DiagnosticStepStatus.FAIL, steps[4].status)
        assertEquals(DiagnosticFailureCategory.HTTP_307_REDIRECT, steps[4].category)
        assertEquals(DiagnosticStepStatus.PASS, steps[6].status)
        assertEquals(DiagnosticStepStatus.FAIL, steps[7].status)
        assertEquals(DiagnosticFailureCategory.WRONG_PASSWORD, steps[7].category)
        assertEquals(DiagnosticStepStatus.FAIL, steps[8].status)
        assertEquals(DiagnosticFailureCategory.HTTP_307_REDIRECT, steps[8].category)
    }

    @Test
    fun `no sim or service status 1 is not registered in network`() {
        val responses = mapOf(
            "/api/monitoring/status" to okResp(
                "<response><ConnectionStatus>902</ConnectionStatus><SimStatus>4</SimStatus><ServiceStatus>1</ServiceStatus></response>"
            ),
            "/api/net/current-plmn" to okResp(
                "<response><State>0</State><FullName></FullName><Numeric></Numeric></response>"
            )
        )
        val mobile = NetworkInformationRepository().parseMobileNetworkInfo(responses, isAuthenticated = true)
        org.junit.Assert.assertNotEquals("Зарегистрирован в сети", mobile.registrationState)
        org.junit.Assert.assertEquals("Нет SIM-карты / только экстренные", mobile.registrationState)
    }

    private fun okResp(body: String) = HiLinkHttpResponse(
        url = "http://192.168.8.1/test",
        reachable = true,
        statusCode = 200,
        body = body
    )
}
