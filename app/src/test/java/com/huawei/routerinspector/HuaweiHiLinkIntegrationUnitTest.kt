package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.HiLinkControlXmlBuilders
import com.huawei.routerinspector.data.repository.HuaweiAuthRepository
import com.huawei.routerinspector.data.repository.RouterControlRepository
import com.huawei.routerinspector.diagnostics.RouterProbe
import com.huawei.routerinspector.hilink.AuthMode
import com.huawei.routerinspector.hilink.ApiDiscoveryService
import com.huawei.routerinspector.hilink.HiLinkAuthOutcome
import com.huawei.routerinspector.hilink.HuaweiCryptoUtils
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiRouterDetector
import com.huawei.routerinspector.hilink.HuaweiScramSha256
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.HuaweiXmlCodec
import com.huawei.routerinspector.hilink.InMemoryCredentialVault
import com.huawei.routerinspector.hilink.WebUiResearchScanner
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthFamily
import com.huawei.routerinspector.models.AuthProtocolKind
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.ProtocolScheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class HuaweiHiLinkIntegrationUnitTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String

    private val expectedAdminPass = "RouterPass123"
    private val activeToken = "csrf_token_001"
    private val rotatedToken = "csrf_token_002"
    private val validSessionId = "SID_REAL_987654"

    private var simulateExpiredOnce = false
    private val signalHits = AtomicInteger(0)

    @Before
    fun setUp() {
        simulateExpiredOnce = false
        signalHits.set(0)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        baseUrl = "http://127.0.0.1:$port"

        server.createContext("/html/home.html") { ex ->
            val html = """
                <html><head>
                <title>Mobile WiFi E5576-322</title>
                <script src="/js/login.js"></script>
                </head><body>Huawei HiLink</body></html>
            """.trimIndent()
            respond(ex, 200, "text/html", html)
        }

        server.createContext("/js/login.js") { ex ->
            val js = """
                function doLogin() {
                    var p = b64_sha256(pwd);
                }
            """.trimIndent()
            respond(ex, 200, "application/javascript", js)
        }

        server.createContext("/api/webserver/SesTokInfo") { ex ->
            val xml = """<response><SesInfo>SessionID=$validSessionId</SesInfo><TokInfo>$activeToken</TokInfo></response>"""
            respond(ex, 200, "application/xml", xml)
        }

        server.createContext("/api/user/state-login") { ex ->
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            val loggedIn = cookie.contains("SessionID=$validSessionId") && !simulateExpiredOnce
            val state = if (loggedIn) 0 else -1
            val xml = """<response><State>$state</State><Username>admin</Username><password_type>4</password_type></response>"""
            respond(ex, 200, "application/xml", xml)
        }

        server.createContext("/api/user/login") { ex ->
            val body = ex.requestBody.bufferedReader().readText()
            val token = ex.requestHeaders.getFirst("__RequestVerificationToken")
            val expectedEncoded = HuaweiCryptoUtils.encodePasswordType4("admin", expectedAdminPass, activeToken)

            if (token != activeToken) {
                respond(ex, 200, "application/xml", "<error><code>125003</code><message/></error>")
                return@createContext
            }
            if (body.contains("<Password>$expectedEncoded</Password>")) {
                simulateExpiredOnce = false
                ex.responseHeaders.add("Set-Cookie", "SessionID=$validSessionId; Path=/; HttpOnly")
                ex.responseHeaders.add("__RequestVerificationTokenone", rotatedToken)
                respond(ex, 200, "application/xml", "<response>OK</response>")
            } else {
                respond(ex, 200, "application/xml", "<error><code>108006</code><message/></error>")
            }
        }

        server.createContext("/api/user/logout") { ex ->
            respond(ex, 200, "application/xml", "<response>OK</response>")
        }

        server.createContext("/api/device/basic_information") { ex ->
            respond(ex, 200, "application/xml", "<response><devicename>E5576-322</devicename><SoftwareVersion>10.0.5.1</SoftwareVersion></response>")
        }

        server.createContext("/api/device/information") { ex ->
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            if (cookie.contains(validSessionId)) {
                respond(ex, 200, "application/xml", "<response><DeviceName>E5576-322</DeviceName><Imei>861234500011223</Imei></response>")
            } else {
                respond(ex, 200, "application/xml", "<error><code>100003</code><message/></error>")
            }
        }

        server.createContext("/api/device/signal") { ex ->
            val hit = signalHits.incrementAndGet()
            if (simulateExpiredOnce && hit == 1) {
                respond(ex, 200, "application/xml", "<error><code>125002</code><message/></error>")
            } else {
                respond(ex, 200, "application/xml", "<response><rsrp>-85dBm</rsrp><sinr>16dB</sinr></response>")
            }
        }

        server.createContext("/api/monitoring/month_statistics") { ex ->
            respond(ex, 200, "application/xml", "")
        }

        server.createContext("/api/slow") { ex ->
            Thread.sleep(600)
            respond(ex, 200, "application/xml", "<response>late</response>")
        }

        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun `auth repository inspects WebUI JS, logs in with type4 hash, and reads protected API`() = runTest {
        val sessionManager = HuaweiSessionManager(InMemoryCredentialVault())
        val client = HuaweiHiLinkClient(sessionManager)
        val authRepo = HuaweiAuthRepository(client, sessionManager)

        val profile = authRepo.inspectAuthCapabilities(baseUrl)
        assertEquals(AuthProtocolKind.HILINK_SHA256_B64, profile.protocolKind)
        assertEquals(4, profile.detectedPasswordType)
        assertTrue(profile.inspectedScripts.contains("/js/login.js"))

        val outcome = authRepo.login(
            host = baseUrl.removePrefix("http://"),
            activeScheme = "http",
            protocolMode = ProtocolScheme.HTTP_ONLY,
            username = "admin",
            password = expectedAdminPass,
            rememberCredentials = false
        )
        assertTrue(outcome is HiLinkAuthOutcome.Success)

        val discovery = ApiDiscoveryService(client).discover(baseUrl, isAuthenticated = true)
        val devApi = discovery.discoveredEndpoints.first { it.path == "/api/device/information" }
        val missingApi = discovery.discoveredEndpoints.first { it.path == "/api/net/signal-para" }
        val emptyApi = discovery.discoveredEndpoints.first { it.path == "/api/monitoring/month_statistics" }

        assertEquals(ApiAvailabilityStatus.AVAILABLE, devApi.status)
        assertEquals(ApiAvailabilityStatus.NOT_FOUND, missingApi.status)
        assertEquals(ApiAvailabilityStatus.ERROR, emptyApi.status)
    }

    @Test
    fun `wrong password returns clear error and does not authenticate`() = runTest {
        val sessionManager = HuaweiSessionManager(InMemoryCredentialVault())
        val client = HuaweiHiLinkClient(sessionManager)
        val authRepo = HuaweiAuthRepository(client, sessionManager)

        val outcome = authRepo.login(
            host = baseUrl.removePrefix("http://"),
            activeScheme = "http",
            protocolMode = ProtocolScheme.HTTP_ONLY,
            username = "admin",
            password = "WrongPassword!",
            rememberCredentials = false
        )
        assertTrue(outcome is HiLinkAuthOutcome.Failure)
        val fail = outcome as HiLinkAuthOutcome.Failure
        assertTrue(fail.isWrongCredentials)
        assertEquals("108006", fail.errorCode)
    }

    @Test
    fun `expired session triggers automatic relogin and retries request`() = runTest {
        val sessionManager = HuaweiSessionManager(InMemoryCredentialVault())
        val client = HuaweiHiLinkClient(sessionManager)
        val authRepo = HuaweiAuthRepository(client, sessionManager)

        val login = authRepo.login(
            host = baseUrl.removePrefix("http://"),
            activeScheme = "http",
            protocolMode = ProtocolScheme.HTTP_ONLY,
            username = "admin",
            password = expectedAdminPass,
            rememberCredentials = false
        )
        assertTrue(login is HiLinkAuthOutcome.Success)

        simulateExpiredOnce = true
        val resp = client.authorizedGet(baseUrl, "/api/device/signal") {
            authRepo.tryAutoRelogin()
        }
        assertTrue(resp.isSuccessfulPayload)
        assertTrue(resp.body?.contains("-85dBm") == true)
        assertEquals(2, signalHits.get())
    }

    @Test
    fun `mbb scram sha256 end to end flow verifies client proof, serversignature, and rsapubkeysignature`() = runTest {
        val scramServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val scramBaseUrl = "http://127.0.0.1:${scramServer.address.port}"
        val saltHex = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        val iterations = 100
        val rsaNHex = "c1b2a3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f91".repeat(2)
        val rsaEHex = "010001"
        var capturedFirstNonce = ""
        var serverNonce = ""
        var authenticated = false

        scramServer.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(ex, 200, "application/xml", "<response><SesInfo>SessionID=ANON_SCRAM</SesInfo><TokInfo>TOK_SCRAM_1</TokInfo></response>")
        }
        scramServer.createContext("/api/user/state-login") { ex ->
            val state = if (authenticated) 0 else -1
            respond(
                ex,
                200,
                "application/xml",
                "<response><State>$state</State><extern_password_type>1</extern_password_type><password_type>4</password_type><firstlogin>0</firstlogin></response>"
            )
        }
        scramServer.createContext("/api/user/challenge_login") { ex ->
            val body = ex.requestBody.bufferedReader().readText()
            val fields = HuaweiXmlCodec.parseFlatFields(body)
            capturedFirstNonce = fields["firstnonce"].orEmpty()
            assertEquals(64, capturedFirstNonce.length)
            assertEquals("1", fields["mode"])
            serverNonce = capturedFirstNonce + "f".repeat(32)
            ex.responseHeaders.add("__RequestVerificationToken", "TOK_SCRAM_2")
            respond(
                ex,
                200,
                "application/xml",
                "<response><salt>$saltHex</salt><iterations>$iterations</iterations><servernonce>$serverNonce</servernonce><modeselected>1</modeselected></response>"
            )
        }
        scramServer.createContext("/api/user/authentication_login") { ex ->
            val body = ex.requestBody.bufferedReader().readText()
            val fields = HuaweiXmlCodec.parseFlatFields(body)
            val expected = HuaweiScramSha256.computeProof("TestPassw0rd", saltHex, iterations, capturedFirstNonce, serverNonce)
            if (fields["clientproof"] == expected.clientProofHex && fields["finalnonce"] == serverNonce) {
                authenticated = true
                val rsaSig = HuaweiScramSha256.bytesToHex(
                    HuaweiScramSha256.hmacSha256(HuaweiScramSha256.hexToBytes(rsaNHex), expected.serverKeyBytes)
                )
                ex.responseHeaders.add("Set-Cookie", "SessionID=AUTH_SCRAM_OK; Path=/; HttpOnly")
                ex.responseHeaders.add("__RequestVerificationToken", "TOK_SCRAM_3")
                respond(
                    ex,
                    200,
                    "application/xml",
                    "<response><errorCode>0</errorCode><serversignature>${expected.expectedServerSignatureHex}</serversignature><rsapubkeysignature>$rsaSig</rsapubkeysignature><rsan>$rsaNHex</rsan><rsae>$rsaEHex</rsae></response>"
                )
            } else {
                respond(ex, 200, "application/xml", "<error><code>108006</code><count>2</count><waitTime>0</waitTime></error>")
            }
        }

        scramServer.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            val repo = HuaweiAuthRepository(HuaweiHiLinkClient(sm), sm)

            val ok = repo.login(
                host = scramBaseUrl.removePrefix("http://"),
                activeScheme = "http",
                protocolMode = ProtocolScheme.HTTP_ONLY,
                username = "admin",
                password = "TestPassw0rd",
                rememberCredentials = false
            )
            assertTrue(ok is HiLinkAuthOutcome.Success)
            val success = ok as HiLinkAuthOutcome.Success
            assertEquals(AuthFamily.MBB, success.profile.family)
            assertEquals(AuthProtocolKind.HILINK_SCRAM_SHA256, success.profile.protocolKind)
            assertTrue(sm.sessionInfo.value.rsaKeyVerified)
            assertTrue(sm.getVerifiedRsaPublicKey() != null)

            // Verify lockout response blocks immediate subsequent retries
            authenticated = false
            scramServer.createContext("/api/user/authentication_login_locked") { }
            scramServer.removeContext("/api/user/authentication_login")
            scramServer.createContext("/api/user/authentication_login") { ex ->
                respond(ex, 200, "application/xml", "<error><code>108007</code><count>0</count><waitTime>30</waitTime></error>")
            }
            val locked = repo.login(
                host = scramBaseUrl.removePrefix("http://"),
                activeScheme = "http",
                protocolMode = ProtocolScheme.HTTP_ONLY,
                username = "admin",
                password = "Wrong",
                rememberCredentials = false
            )
            assertTrue(locked is HiLinkAuthOutcome.Failure)
            val lockFail = locked as HiLinkAuthOutcome.Failure
            assertTrue(lockFail.isLockedOut)
            assertEquals(30, lockFail.waitTimeSeconds)
            assertTrue(sm.isCurrentlyLockedOut() > 0L)
        } finally {
            scramServer.stop(0)
        }
    }

    @Test
    fun `home json family uses independent SCRAM flow when state-login returns 404`() = runTest {
        val homeServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val homeUrl = "http://127.0.0.1:${homeServer.address.port}"
        val saltHex = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        var capturedNonce = ""
        var srvNonce = ""

        homeServer.createContext("/api/user/state-login") { ex ->
            respond(ex, 404, "application/xml", "<error><code>100002</code></error>")
        }
        homeServer.createContext("/api/global/module-switch") { ex ->
            respond(ex, 200, "application/json", """{"supportScarmLoginSwitch":1}""")
        }
        homeServer.createContext("/api/system/deviceinfo") { ex ->
            respond(ex, 200, "application/json", """{"DeviceName":"Huawei Home"}""")
        }
        homeServer.createContext("/api/system/user_login_nonce") { ex ->
            val req = ex.requestBody.bufferedReader().readText()
            capturedNonce = Regex(""""firstnonce"\s*:\s*"([^"]+)"""").find(req)?.groupValues?.get(1).orEmpty()
            srvNonce = capturedNonce + "c".repeat(16)
            respond(ex, 200, "application/json", """{"salt":"$saltHex","iterations":50,"servernonce":"$srvNonce","modeselected":1}""")
        }
        homeServer.createContext("/api/system/user_login_proof") { ex ->
            val req = ex.requestBody.bufferedReader().readText()
            val expected = HuaweiScramSha256.computeProof("HomePass1", saltHex, 50, capturedNonce, srvNonce)
            if (req.contains(expected.clientProofHex)) {
                val homeRsaN = "c1b2a3d4e5f60718293a4b5c6d7e8f90".repeat(4)
                val homeRsaSig = HuaweiScramSha256.bytesToHex(
                    HuaweiScramSha256.hmacSha256(HuaweiScramSha256.hexToBytes(homeRsaN), expected.serverKeyBytes)
                )
                ex.responseHeaders.add("Set-Cookie", "SessionID=HOME_SID; Path=/")
                respond(ex, 200, "application/json", """{"errcode":0,"serversignature":"${expected.expectedServerSignatureHex}","rsan":"$homeRsaN","rsae":"010001","rsapubkeysignature":"$homeRsaSig"}""")
            } else {
                respond(ex, 200, "application/json", """{"errcode":108006}""")
            }
        }
        homeServer.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            val repo = HuaweiAuthRepository(HuaweiHiLinkClient(sm), sm)
            val outcome = repo.login(
                host = homeUrl.removePrefix("http://"),
                activeScheme = "http",
                protocolMode = ProtocolScheme.HTTP_ONLY,
                username = "admin",
                password = "HomePass1",
                rememberCredentials = false
            )
            assertTrue(outcome is HiLinkAuthOutcome.Success)
            val s = outcome as HiLinkAuthOutcome.Success
            assertEquals(AuthFamily.HOME, s.profile.family)
            assertEquals(AuthProtocolKind.HOME_SCRAM_JSON, s.profile.protocolKind)
        } finally {
            homeServer.stop(0)
        }
    }

    @Test
    fun `network timeout is handled cleanly without crashing`() = runTest {
        val shortClient = OkHttpClient.Builder()
            .connectTimeout(200, TimeUnit.MILLISECONDS)
            .readTimeout(200, TimeUnit.MILLISECONDS)
            .callTimeout(250, TimeUnit.MILLISECONDS)
            .build()
        val sessionManager = HuaweiSessionManager(InMemoryCredentialVault())
        val client = HuaweiHiLinkClient(sessionManager, shortClient)

        val resp = client.authorizedGet(baseUrl, "/api/slow")
        assertFalse(resp.reachable)
        assertTrue(resp.errorMessage != null)
    }

    @Test
    fun `unreachable router reports UNREACHABLE state cleanly`() = runTest {
        val closedPort = ServerSocket(0).use { it.localPort }
        val probe = RouterProbe()
        val snapshot = probe.inspect(
            host = "127.0.0.1:$closedPort",
            protocolScheme = ProtocolScheme.HTTP_ONLY,
            detectedGatewayIp = null
        )
        assertEquals(ConnectionState.UNREACHABLE, snapshot.connectionState)
        assertNullOrBlank(snapshot.deviceInfo.model.value)
    }

    @Test
    fun `sesTokInfo HTTP 307 redirect to index_html issues SessionID, resolves tokens, and detects lowercase sestokinfo 404`() = runTest {
        val redirServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val redirUrl = "http://127.0.0.1:${redirServer.address.port}"
        var bootVisited = false

        redirServer.createContext("/html/index.html") { ex ->
            bootVisited = true
            ex.responseHeaders.add("Set-Cookie", "SessionID=BOOT_SID_307; Path=/; HttpOnly")
            respond(ex, 200, "text/html", "<html><head><title>Mobile WiFi</title><script src=\"/js/public.js\"></script></head><body>Huawei</body></html>")
        }
        redirServer.createContext("/js/public.js") { ex ->
            respond(ex, 200, "application/javascript", "function ajaxPostData() { var token = '__RequestVerificationToken'; }")
        }
        redirServer.createContext("/api/webserver/SesTokInfo") { ex ->
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            if (!bootVisited || !cookie.contains("BOOT_SID_307")) {
                ex.responseHeaders.add("Location", "/html/index.html?origin=dGVzdA==")
                respond(ex, 307, "text/html", "")
            } else {
                respond(ex, 200, "application/xml", "<response><SesInfo>SessionID=BOOT_SID_307</SesInfo><TokInfo>TOK_AFTER_307</TokInfo></response>")
            }
        }
        redirServer.createContext("/api/webserver/sestokinfo") { ex ->
            respond(ex, 404, "text/plain", "Not Found")
        }
        redirServer.createContext("/api/user/state-login") { ex ->
            respond(
                ex,
                200,
                "application/xml",
                "<response><state>-1</state><extern_password_type>1</extern_password_type><password_type>4</password_type><rsapadingtype>1</rsapadingtype><userName></userName></response>"
            )
        }
        redirServer.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            val client = HuaweiHiLinkClient(sm)
            val profile = client.inspectWebUiAuthProfile(redirUrl)

            assertEquals(AuthFamily.MBB, profile.family)
            assertEquals(AuthProtocolKind.HILINK_SCRAM_SHA256, profile.protocolKind)
            assertEquals(1, profile.externPasswordType)
            assertEquals(4, profile.detectedPasswordType)
            assertEquals(1, profile.rsaPaddingType)
            assertEquals("HTTP 404 (регистр обязателен: используйте SesTokInfo)", profile.lowercaseSesTokInfoResult)
            assertTrue(sm.buildCookieHeader().orEmpty().contains("BOOT_SID_307"))
            assertTrue(sm.peekCsrfToken() == "TOK_AFTER_307")
        } finally {
            redirServer.stop(0)
        }
    }

    @Test
    fun `api discovery classifies HTTP 307 redirects with Location and cookie diagnostics`() = runTest {
        val redirApiServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val redirApiUrl = "http://127.0.0.1:${redirApiServer.address.port}"

        redirApiServer.createContext("/api/monitoring/status") { ex ->
            ex.responseHeaders.add("Location", "/html/index.html?origin=aHR0cDovLw==")
            ex.responseHeaders.add("Set-Cookie", "SessionID=REDIR_SID_1; Path=/")
            respond(ex, 307, "text/html", "")
        }
        redirApiServer.createContext("/api/device/basic_information") { ex ->
            respond(ex, 200, "application/xml", "<response><devicename>B535-232</devicename></response>")
        }
        redirApiServer.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            sm.updateSesInfo("SessionID=EXISTING_SID")
            sm.replaceCsrfToken("CSRF_123")
            val client = HuaweiHiLinkClient(sm)
            val discovery = ApiDiscoveryService(client).discover(redirApiUrl, isAuthenticated = false)

            val statusEp = discovery.discoveredEndpoints.first { it.path == "/api/monitoring/status" }
            assertEquals(ApiAvailabilityStatus.REDIRECT_307, statusEp.status)
            assertEquals(307, statusEp.httpCode)
            assertEquals("/html/index.html?origin=aHR0cDovLw==", statusEp.redirectLocation)
            assertEquals(true, statusEp.cookiesPreserved)
            assertEquals(true, statusEp.csrfPreserved)
        } finally {
            redirApiServer.stop(0)
        }
    }

    @Test
    fun `detector distinguishes real router SCRAM signature from Legacy type=3 and executes Legacy type=3 login`() = runTest {
        val legacyServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val legacyUrl = "http://127.0.0.1:${legacyServer.address.port}"
        val legacyPass = "LegacyPass!"

        legacyServer.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(ex, 200, "application/xml", "<response><SesInfo>SessionID=LEG_SID_1</SesInfo><TokInfo>LEG_TOK_1</TokInfo></response>")
        }
        legacyServer.createContext("/api/user/state-login") { ex ->
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            val state = if (cookie.contains("SessionID=LEG_AUTH_OK")) 0 else -1
            respond(ex, 200, "application/xml", "<response><State>$state</State><password_type>3</password_type><Username>admin</Username></response>")
        }
        legacyServer.createContext("/api/user/login") { ex ->
            val body = ex.requestBody.bufferedReader().readText()
            val expectedB64 = HuaweiCryptoUtils.encodePasswordType3(legacyPass)
            if (body.contains("<Password>$expectedB64</Password>")) {
                ex.responseHeaders.add("Set-Cookie", "SessionID=LEG_AUTH_OK; Path=/")
                respond(ex, 200, "application/xml", "<response>OK</response>")
            } else {
                respond(ex, 200, "application/xml", "<error><code>108006</code></error>")
            }
        }
        legacyServer.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            val client = HuaweiHiLinkClient(sm)
            val detection = HuaweiRouterDetector(client).detect(legacyUrl)
            assertEquals(AuthMode.LEGACY_MBB_T3, detection.authMode)
            assertEquals(AuthProtocolKind.HILINK_LEGACY_B64, detection.profile.protocolKind)

            val repo = HuaweiAuthRepository(client, sm)
            val outcome = repo.login(
                host = legacyUrl.removePrefix("http://"),
                activeScheme = "http",
                protocolMode = ProtocolScheme.HTTP_ONLY,
                username = "admin",
                password = legacyPass,
                rememberCredentials = false
            )
            assertTrue(outcome is HiLinkAuthOutcome.Success)
            assertEquals(AuthProtocolKind.HILINK_LEGACY_B64, (outcome as HiLinkAuthOutcome.Success).profile.protocolKind)
        } finally {
            legacyServer.stop(0)
        }
    }

    @Test
    fun `persistent CSRF error 125003 reports explicit isCsrfError flag after token refresh attempt`() = runTest {
        val csrfServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val csrfUrl = "http://127.0.0.1:${csrfServer.address.port}"

        csrfServer.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(ex, 200, "application/xml", "<response><SesInfo>SessionID=CSRF_SID</SesInfo><TokInfo>BAD_TOKEN</TokInfo></response>")
        }
        csrfServer.createContext("/api/user/state-login") { ex ->
            respond(ex, 200, "application/xml", "<response><State>-1</State><password_type>4</password_type></response>")
        }
        csrfServer.createContext("/api/user/login") { ex ->
            respond(ex, 200, "application/xml", "<error><code>125003</code><message/></error>")
        }
        csrfServer.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            val repo = HuaweiAuthRepository(HuaweiHiLinkClient(sm), sm)
            val outcome = repo.login(
                host = csrfUrl.removePrefix("http://"),
                activeScheme = "http",
                protocolMode = ProtocolScheme.HTTP_ONLY,
                username = "admin",
                password = "AnyPassword",
                rememberCredentials = false
            )
            assertTrue(outcome is HiLinkAuthOutcome.Failure)
            val fail = outcome as HiLinkAuthOutcome.Failure
            assertTrue(fail.isCsrfError)
            assertEquals("125003", fail.errorCode)
        } finally {
            csrfServer.stop(0)
        }
    }

    @Test
    fun `control repository executes signed HiLink POST actions and WebUI scanner discovers endpoints`() = runTest {
        val ctrlServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val ctrlUrl = "http://127.0.0.1:${ctrlServer.address.port}"
        var lastMobileSwitchXml = ""
        var lastRebootXml = ""

        ctrlServer.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(ex, 200, "application/xml", "<response><SesInfo>SessionID=CTRL_SID_1</SesInfo><TokInfo>CTRL_TOK_1</TokInfo></response>")
        }
        ctrlServer.createContext("/api/dialup/mobile-dataswitch") { ex ->
            if (ex.requestMethod == "POST") {
                lastMobileSwitchXml = ex.requestBody.bufferedReader().readText()
                respond(ex, 200, "application/xml", "<response>OK</response>")
            } else {
                respond(ex, 200, "application/xml", "<response><dataswitch>1</dataswitch></response>")
            }
        }
        ctrlServer.createContext("/api/device/control") { ex ->
            lastRebootXml = ex.requestBody.bufferedReader().readText()
            respond(ex, 200, "application/xml", "<response>OK</response>")
        }
        ctrlServer.createContext("/api/dialup/profiles") { ex ->
            respond(
                ex,
                200,
                "application/xml",
                "<response><CurrentProfile>1</CurrentProfile><Profiles><Profile><Index>1</Index><Name>MTS</Name><ApnName>internet.mts.ru</ApnName></Profile></Profiles></response>"
            )
        }
        ctrlServer.createContext("/html/home.html") { ex ->
            respond(ex, 200, "text/html", """<html><script src="/js/main.js"></script></html>""")
        }
        ctrlServer.createContext("/js/main.js") { ex ->
            respond(ex, 200, "application/javascript", """var u1="/api/net/net-mode"; var u2="/api/wlan/guestwifi";""")
        }
        ctrlServer.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            sm.updateSesInfo("SessionID=CTRL_SID_1")
            sm.replaceCsrfToken("CTRL_TOK_1")
            val client = HuaweiHiLinkClient(sm)

            val controlRepo = RouterControlRepository(client)
            val toggleRes = controlRepo.setMobileDataEnabled(ctrlUrl, enabled = false)
            assertTrue(toggleRes.success)
            assertTrue(lastMobileSwitchXml.contains("<dataswitch>0</dataswitch>"))

            val rebootRes = controlRepo.rebootRouter(ctrlUrl)
            assertTrue(rebootRes.success)
            assertTrue(lastRebootXml.contains("<Control>1</Control>"))

            val (profiles, msg) = controlRepo.fetchApnProfiles(ctrlUrl)
            assertEquals(null, msg)
            assertEquals(1, profiles.size)
            assertEquals("internet.mts.ru", profiles.first().apn)

            val scanReport = WebUiResearchScanner(client).scan(ctrlUrl)
            assertTrue(scanReport.discoveredApiPaths.contains("/api/net/net-mode"))
            assertTrue(scanReport.discoveredApiPaths.contains("/api/wlan/guestwifi"))
        } finally {
            ctrlServer.stop(0)
        }
    }

    @Test
    fun `control XML builders produce valid XML payloads for all HiLink actions`() {
        val apnXml = HiLinkControlXmlBuilders.buildSetActiveApnXml("2")
        assertTrue(apnXml.contains("<SetDefault>2</SetDefault>"))
        assertTrue(apnXml.contains("<CurrentProfile>2</CurrentProfile>"))

        val plmnXml = HiLinkControlXmlBuilders.buildRegisterPlmnXml(modeManual = true, numeric = "25001", rat = "7")
        assertTrue(plmnXml.contains("<Mode>1</Mode>"))
        assertTrue(plmnXml.contains("<Plmn>25001</Plmn>"))
        assertTrue(plmnXml.contains("<Rat>7</Rat>"))

        val wifiXml = HiLinkControlXmlBuilders.buildMultiBasicSettingsXml(
            listOf(mapOf("Index" to "0", "WifiSsid" to "My<Home>", "WifiWpapsk" to "Secret123", "WifiHide" to "1"))
        )
        assertTrue(wifiXml.contains("<WifiSsid>My&lt;Home&gt;</WifiSsid>"))
        assertTrue(wifiXml.contains("<WifiHide>1</WifiHide>"))
        assertTrue(wifiXml.contains("<WifiRestart>1</WifiRestart>"))

        val guestTimeXml = HiLinkControlXmlBuilders.buildGuestTimeSettingXml(8)
        assertTrue(guestTimeXml.contains("<Duration>8</Duration>"))

        val repeaterXml = HiLinkControlXmlBuilders.buildRepeaterConnectXml("UplinkAP", "AA:BB:CC:DD:EE:FF", "WPA2PSK", "Pass1234")
        assertTrue(repeaterXml.contains("<WifiSsid>UplinkAP</WifiSsid>"))
        assertTrue(repeaterXml.contains("<WifiMac>AA:BB:CC:DD:EE:FF</WifiMac>"))
        assertTrue(repeaterXml.contains("<WifiWpapsk>Pass1234</WifiWpapsk>"))

        val macFilterXml = HiLinkControlXmlBuilders.buildMacFilterExXml("2", listOf("aa:bb:cc:dd:ee:ff", "11:22:33:44:55:66"))
        assertTrue(macFilterXml.contains("<WifiMacFilterStatus>2</WifiMacFilterStatus>"))
        assertTrue(macFilterXml.contains("<WifiMacFilterMac0>AA:BB:CC:DD:EE:FF</WifiMacFilterMac0>"))
        assertTrue(macFilterXml.contains("<WifiMacFilterMac1>11:22:33:44:55:66</WifiMacFilterMac1>"))

        val trafficXml = HiLinkControlXmlBuilders.buildTrafficStartDateXml(15, "50GB", 85, true)
        assertTrue(trafficXml.contains("<StartDay>15</StartDay>"))
        assertTrue(trafficXml.contains("<DataLimit>50GB</DataLimit>"))
        assertTrue(trafficXml.contains("<MonthThreshold>85</MonthThreshold>"))
        assertTrue(trafficXml.contains("<turnoffdataswitch>1</turnoffdataswitch>"))

        val shutdownXml = HiLinkControlXmlBuilders.buildDeviceControlXml(4)
        assertTrue(shutdownXml.contains("<Control>4</Control>"))

        val timeRebootXml = HiLinkControlXmlBuilders.buildTimeRebootXml(true, "04:00")
        assertTrue(timeRebootXml.contains("<TimeRebootSwitch>1</TimeRebootSwitch>"))
        assertTrue(timeRebootXml.contains("<RestartTime>04:00</RestartTime>"))

        val smsListXml = HiLinkControlXmlBuilders.buildSmsListXml(boxType = 1)
        assertTrue(smsListXml.contains("<BoxType>1</BoxType>"))

        val smsReadXml = HiLinkControlXmlBuilders.buildMarkSmsReadXml("40001")
        assertTrue(smsReadXml.contains("<Index>40001</Index>"))

        val smsDeleteXml = HiLinkControlXmlBuilders.buildDeleteSmsXml("40002")
        assertTrue(smsDeleteXml.contains("<Index>40002</Index>"))

        val sendSmsXml = HiLinkControlXmlBuilders.buildSendSmsXml("+79990001122", "Hello", "2026-12-08 12:00:00")
        assertTrue(sendSmsXml.contains("<Phone>+79990001122</Phone>"))
        assertTrue(sendSmsXml.contains("<Content>Hello</Content>"))
        assertTrue(sendSmsXml.contains("<Length>5</Length>"))

        val pingXml = HiLinkControlXmlBuilders.buildPingXml("8.8.8.8")
        assertTrue(pingXml.contains("<Host>8.8.8.8</Host>"))

        val traceXml = HiLinkControlXmlBuilders.buildTracerouteXml("1.1.1.1")
        assertTrue(traceXml.contains("<Host>1.1.1.1</Host>"))
        assertTrue(traceXml.contains("<MaxHopCount>30</MaxHopCount>"))

        val dhcpXml = HiLinkControlXmlBuilders.buildDhcpSettingsXml(true)
        assertTrue(dhcpXml.contains("<DhcpStatus>1</DhcpStatus>"))

        val fwXml = HiLinkControlXmlBuilders.buildFirewallSwitchXml(false)
        assertTrue(fwXml.contains("<FirewallMainSwitch>0</FirewallMainSwitch>"))

        val dmzXml = HiLinkControlXmlBuilders.buildDmzXml(true, "192.168.8.150")
        assertTrue(dmzXml.contains("<DmzStatus>1</DmzStatus>"))
        assertTrue(dmzXml.contains("<DmzIPAddress>192.168.8.150</DmzIPAddress>"))

        val upnpXml = HiLinkControlXmlBuilders.buildUpnpXml(true)
        assertTrue(upnpXml.contains("<UpnpStatus>1</UpnpStatus>"))
    }

    @Test
    fun `control repository executes APN switch, PLMN, SMS, shutdown, ping, and security toggles`() = runTest {
        val extServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val extUrl = "http://127.0.0.1:${extServer.address.port}"
        var lastShutdownBody = ""
        var lastApnBody = ""
        var lastSmsDeleteBody = ""

        extServer.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(ex, 200, "application/xml", "<response><SesInfo>SessionID=EXT_SID</SesInfo><TokInfo>EXT_TOK</TokInfo></response>")
        }
        extServer.createContext("/api/dialup/profiles") { ex ->
            lastApnBody = ex.requestBody.bufferedReader().readText()
            respond(ex, 200, "application/xml", "<response>OK</response>")
        }
        extServer.createContext("/api/net/plmn-list") { ex ->
            respond(
                ex,
                200,
                "application/xml",
                "<response><Networks><Network><State>2</State><FullName>MTS</FullName><ShortName>MTS</ShortName><Numeric>25001</Numeric><Rat>7</Rat></Network></Networks></response>"
            )
        }
        extServer.createContext("/api/sms/sms-list") { ex ->
            respond(
                ex,
                200,
                "application/xml",
                "<response><Messages><Message><Smstat>0</Smstat><Index>40001</Index><Phone>+79001234567</Phone><Content>Test SMS</Content><Date>2026-12-08</Date></Message></Messages></response>"
            )
        }
        extServer.createContext("/api/sms/delete-sms") { ex ->
            lastSmsDeleteBody = ex.requestBody.bufferedReader().readText()
            respond(ex, 200, "application/xml", "<response>OK</response>")
        }
        extServer.createContext("/api/device/control") { ex ->
            lastShutdownBody = ex.requestBody.bufferedReader().readText()
            respond(ex, 200, "application/xml", "<response>OK</response>")
        }
        extServer.createContext("/api/diagnosis/diagnose_ping") { ex ->
            respond(ex, 200, "application/xml", "<response><LossRate>0%</LossRate><AvgTime>24ms</AvgTime></response>")
        }
        extServer.start()

        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            sm.updateSesInfo("SessionID=EXT_SID")
            sm.replaceCsrfToken("EXT_TOK")
            val repo = RouterControlRepository(HuaweiHiLinkClient(sm))

            val apnRes = repo.setActiveApnProfile(extUrl, "2")
            assertTrue(apnRes.success)
            assertTrue(lastApnBody.contains("<CurrentProfile>2</CurrentProfile>"))

            val (plmns, plmnErr) = repo.searchPlmnList(extUrl)
            assertEquals(null, plmnErr)
            assertEquals(1, plmns.size)
            assertEquals("MTS", plmns.first().fullName)
            assertEquals("4G (LTE)", plmns.first().ratLabel)

            val (smsList, smsErr) = repo.fetchSmsList(extUrl, boxType = 1)
            assertEquals(null, smsErr)
            assertEquals(1, smsList.size)
            assertTrue(smsList.first().unread)
            assertEquals("Test SMS", smsList.first().content)

            val delRes = repo.deleteSms(extUrl, "40001")
            assertTrue(delRes.success)
            assertTrue(lastSmsDeleteBody.contains("<Index>40001</Index>"))

            val shutRes = repo.shutdownRouter(extUrl)
            assertTrue(shutRes.success)
            assertTrue(lastShutdownBody.contains("<Control>4</Control>"))

            val pingRes = repo.runPing(extUrl, "8.8.8.8")
            assertTrue(pingRes.success)
            assertTrue(pingRes.details.any { it.first == "AvgTime" && it.second == "24ms" })
        } finally {
            extServer.stop(0)
        }
    }

    @Test
    fun `online update uses empty POST and polls status like the web client`() = runTest {
        val updateServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val updateUrl = "http://127.0.0.1:${updateServer.address.port}"
        var postMethod = ""
        var postBody = "not-empty"
        val statusHits = AtomicInteger(0)
        updateServer.createContext("/api/online-update/check-new-version") { ex ->
            postMethod = ex.requestMethod
            postBody = ex.requestBody.bufferedReader().readText()
            respond(ex, 200, "application/xml", "<response>OK</response>")
        }
        updateServer.createContext("/api/online-update/status") { ex ->
            val hit = statusHits.incrementAndGet()
            val value = if (hit == 1) "checking" else "no updates"
            respond(ex, 200, "application/xml", "<response><Status>$value</Status></response>")
        }
        updateServer.start()
        try {
            val session = HuaweiSessionManager(InMemoryCredentialVault())
            session.updateSesInfo("SessionID=UPDATE_SID")
            session.replaceCsrfToken("UPDATE_TOK")
            val repo = RouterControlRepository(HuaweiHiLinkClient(session))
            val result = repo.checkForUpdates(updateUrl)
            assertTrue(result.success)
            assertEquals("POST", postMethod)
            assertEquals("", postBody)
            assertEquals(2, statusHits.get())
            assertTrue(result.message.contains("no updates"))
        } finally {
            updateServer.stop(0)
        }
    }

    @Test
    fun `online update falls back to GET when POST is rejected with 405`() = runTest {
        val updateServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val updateUrl = "http://127.0.0.1:${updateServer.address.port}"
        var postHits = 0
        var getHits = 0
        updateServer.createContext("/api/online-update/check-new-version") { ex ->
            if (ex.requestMethod == "POST") {
                postHits++
                respond(ex, 405, "application/xml", "<error><code>405</code></error>")
            } else {
                getHits++
                respond(ex, 200, "application/xml", "<response>OK</response>")
            }
        }
        updateServer.createContext("/api/online-update/status") { ex ->
            respond(ex, 200, "application/xml", "<response><Status>up-to-date</Status></response>")
        }
        updateServer.start()
        try {
            val session = HuaweiSessionManager(InMemoryCredentialVault())
            session.updateSesInfo("SessionID=UPDATE_SID")
            session.replaceCsrfToken("UPDATE_TOK")
            val repo = RouterControlRepository(HuaweiHiLinkClient(session))
            val result = repo.checkForUpdates(updateUrl)
            assertTrue(result.success)
            assertEquals(1, postHits)
            assertEquals(1, getHits)
            assertTrue(result.message.contains("up-to-date"))
        } finally {
            updateServer.stop(0)
        }
    }

    private fun assertNullOrBlank(v: String?) {
        assertTrue(v.isNullOrBlank())
    }

    @Test
    fun `home scram detector matches web key substring and cookie session profile`() = runTest {
        val homeServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val homeBase = "http://127.0.0.1:${homeServer.address.port}"
        homeServer.createContext("/api/user/state-login") { ex ->
            respond(ex, 200, "application/xml", "<error><code>100002</code><message/></error>")
        }
        homeServer.createContext("/api/global/module-switch") { ex ->
            respond(ex, 200, "application/json", """{"prefix_supportScramLoginSwitch_suffix":"true"}""")
        }
        homeServer.createContext("/api/system/deviceinfo") { ex ->
            respond(ex, 200, "application/json", """{"DeviceName":"Huawei"}""")
        }
        homeServer.start()
        try {
            val detector = HuaweiRouterDetector(
                HuaweiHiLinkClient(HuaweiSessionManager(InMemoryCredentialVault()))
            )
            val detected = detector.detect(homeBase)
            assertEquals(AuthMode.SCRAM_HOME, detected.authMode)
            assertEquals(AuthFamily.HOME, detected.family)
            assertEquals(AuthProtocolKind.HOME_SCRAM_JSON, detected.profile.protocolKind)
            assertTrue(detected.profile.cookieBasedSession)
            assertFalse(detected.profile.usernameRequired)
        } finally {
            homeServer.stop(0)
        }
    }

    private fun respond(exchange: com.sun.net.httpserver.HttpExchange, code: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "$contentType; charset=utf-8")
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    @Test
    fun `state login accepts legacy case aliases for first login and RSA padding`() = runTest {
        val aliasServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        aliasServer.createContext("/api/user/state-login") { exchange ->
            respond(
                exchange,
                200,
                "application/xml",
                "<response><State>1</State><FirstLogin>1</FirstLogin><rsaPaddingType>2</rsaPaddingType></response>"
            )
        }
        aliasServer.start()
        try {
            val session = HuaweiSessionManager(InMemoryCredentialVault())
            val client = HuaweiHiLinkClient(session)
            val state = client.getLoginState("http://127.0.0.1:${aliasServer.address.port}")

            assertEquals(1, state.firstLogin)
            assertEquals(2, state.rsaPaddingType)
        } finally {
            aliasServer.stop(0)
        }
    }


    @Test
    fun `authorized research reads retain resources above the ordinary response cap`() = runTest {
        val largeServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val payload = "x".repeat(200 * 1024)
        largeServer.createContext("/large-resource") { exchange ->
            respond(exchange, 200, "text/plain", payload)
        }
        largeServer.start()
        try {
            val client = HuaweiHiLinkClient(HuaweiSessionManager(InMemoryCredentialVault()))
            val response = client.authorizedGet(
                baseUrl = "http://127.0.0.1:${largeServer.address.port}",
                path = "/large-resource",
                reloginProvider = null,
                timeoutMs = 5_000L,
                maxBytes = 2 * 1024 * 1024
            )

            assertTrue(response.reachable)
            assertFalse(response.truncated)
            assertEquals(payload.toByteArray(Charsets.UTF_8).size, response.bytesRead)
        } finally {
            largeServer.stop(0)
        }
    }


    @Test
    fun `token refresh reports success when an existing CSRF token survives endpoint failures`() = runTest {
        val unavailableServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        unavailableServer.createContext("/") { exchange ->
            respond(exchange, 404, "text/plain", "not found")
        }
        unavailableServer.start()
        try {
            val session = HuaweiSessionManager(InMemoryCredentialVault())
            session.pushCsrfToken("already-issued-token")
            val client = HuaweiHiLinkClient(session)

            val refreshed = client.refreshTokens("http://127.0.0.1:${unavailableServer.address.port}")

            assertTrue(refreshed)
            assertEquals("already-issued-token", session.peekCsrfToken())
        } finally {
            unavailableServer.stop(0)
        }
    }

}
