package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.HuaweiAuthRepository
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
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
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

    // --- Independent SCRAM implementation used by the mock router. It deliberately does NOT call
    // HuaweiScramSha256, so a bug in the production code cannot make these tests pass.
    private data class WireScram(val clientProof: String, val serverSignature: String, val serverKey: ByteArray)

    private fun wireHmac(key: ByteArray, message: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(message)

    private fun wireHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    private fun wireHexToBytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun wirePbkdf2(password: ByteArray, salt: ByteArray, iterations: Int): ByteArray {
        var u = wireHmac(password, salt + byteArrayOf(0, 0, 0, 1))
        val t = u.copyOf()
        repeat(iterations - 1) {
            u = wireHmac(password, u)
            for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
        }
        return t
    }

    /** Huawei wire order: every HMAC is HmacSHA256(message, key), i.e. key = message, msg = key. */
    private fun huaweiWireScram(
        password: String,
        saltHex: String,
        iterations: Int,
        firstNonce: String,
        serverNonce: String
    ): WireScram {
        val salted = wirePbkdf2(password.toByteArray(Charsets.UTF_8), wireHexToBytes(saltHex), iterations)
        val clientKey = wireHmac("Client Key".toByteArray(Charsets.UTF_8), salted)
        val serverKey = wireHmac("Server Key".toByteArray(Charsets.UTF_8), salted)
        val authMessage = "$firstNonce,$serverNonce,$serverNonce".toByteArray(Charsets.UTF_8)
        val storedKey = MessageDigest.getInstance("SHA-256").digest(clientKey)
        val clientSignature = wireHmac(authMessage, storedKey)
        val proof = ByteArray(32) { i -> (clientKey[i].toInt() xor clientSignature[i].toInt()).toByte() }
        return WireScram(wireHex(proof), wireHex(wireHmac(authMessage, serverKey)), serverKey)
    }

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
        val resp = client.authorizedGet(
            baseUrl = baseUrl,
            path = "/api/device/signal",
            reloginProvider = { authRepo.tryAutoRelogin() }
        )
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
            val expected = huaweiWireScram("TestPassw0rd", saltHex, iterations, capturedFirstNonce, serverNonce)
            if (fields["clientproof"] == expected.clientProof && fields["finalnonce"] == serverNonce) {
                authenticated = true
                val rsaSig = wireHex(wireHmac(expected.serverKey, wireHexToBytes(rsaNHex)))
                ex.responseHeaders.add("Set-Cookie", "SessionID=AUTH_SCRAM_OK; Path=/; HttpOnly")
                ex.responseHeaders.add("__RequestVerificationToken", "TOK_SCRAM_3")
                respond(
                    ex,
                    200,
                    "application/xml",
                    "<response><errorCode>0</errorCode><serversignature>${expected.serverSignature}</serversignature><rsapubkeysignature>$rsaSig</rsapubkeysignature><rsan>$rsaNHex</rsan><rsae>$rsaEHex</rsae></response>"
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
            val expected = huaweiWireScram("HomePass1", saltHex, 50, capturedNonce, srvNonce)
            if (req.contains(expected.clientProof)) {
                val homeRsaN = "c1b2a3d4e5f60718293a4b5c6d7e8f90".repeat(4)
                val homeRsaSig = wireHex(wireHmac(expected.serverKey, wireHexToBytes(homeRsaN)))
                ex.responseHeaders.add("Set-Cookie", "SessionID=HOME_SID; Path=/")
                respond(ex, 200, "application/json", """{"errcode":0,"serversignature":"${expected.serverSignature}","rsan":"$homeRsaN","rsae":"010001","rsapubkeysignature":"$homeRsaSig"}""")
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
            // GET carries the SessionID cookie only: WebUI attaches __RequestVerificationToken to
            // POSTs, and replaying a rotated token on a GET made E5576 firmware answer 100003.
            assertEquals(false, statusEp.csrfPreserved)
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
    fun `scram auth sends the token rotated by challenge response instead of the stale bootstrap token`() = runTest {
        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val url = "http://127.0.0.1:${srv.address.port}"
        val saltHex = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        val iterations = 100
        val rsaNHex = "c1b2a3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f91".repeat(2)
        val rsaEHex = "010001"
        var firstNonce = ""
        var serverNonce = ""
        var authenticated = false
        var authToken = ""

        srv.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(ex, 200, "application/xml", "<response><SesInfo>SessionID=SID_ROTATE</SesInfo><TokInfo>TOK_BOOTSTRAP</TokInfo></response>")
        }
        srv.createContext("/api/user/state-login") { ex ->
            val state = if (authenticated) 0 else -1
            respond(
                ex,
                200,
                "application/xml",
                "<response><State>$state</State><extern_password_type>1</extern_password_type><password_type>4</password_type></response>"
            )
        }
        srv.createContext("/api/user/challenge_login") { ex ->
            val fields = HuaweiXmlCodec.parseFlatFields(ex.requestBody.bufferedReader().readText())
            firstNonce = fields["firstnonce"].orEmpty()
            serverNonce = firstNonce + "a".repeat(32)
            ex.responseHeaders.add("__RequestVerificationToken", "TOK_AFTER_CHALLENGE")
            respond(
                ex,
                200,
                "application/xml",
                "<response><salt>$saltHex</salt><iterations>$iterations</iterations><servernonce>$serverNonce</servernonce></response>"
            )
        }
        srv.createContext("/api/user/authentication_login") { ex ->
            authToken = ex.requestHeaders.getFirst("__RequestVerificationToken").orEmpty()
            val fields = HuaweiXmlCodec.parseFlatFields(ex.requestBody.bufferedReader().readText())
            val expected = huaweiWireScram("RotatePass1", saltHex, iterations, firstNonce, serverNonce)
            when {
                authToken != "TOK_AFTER_CHALLENGE" ->
                    respond(ex, 200, "application/xml", "<error><code>125003</code><message/></error>")
                fields["clientproof"] == expected.clientProof -> {
                    authenticated = true
                    val rsaSig = wireHex(wireHmac(expected.serverKey, wireHexToBytes(rsaNHex)))
                    respond(
                        ex,
                        200,
                        "application/xml",
                        "<response><errorCode>0</errorCode><serversignature>${expected.serverSignature}</serversignature>" +
                            "<rsapubkeysignature>$rsaSig</rsapubkeysignature><rsan>$rsaNHex</rsan><rsae>$rsaEHex</rsae></response>"
                    )
                }
                else -> respond(ex, 200, "application/xml", "<error><code>108006</code></error>")
            }
        }
        srv.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            val outcome = HuaweiAuthRepository(HuaweiHiLinkClient(sm), sm).login(
                host = url.removePrefix("http://"),
                activeScheme = "http",
                protocolMode = ProtocolScheme.HTTP_ONLY,
                username = "admin",
                password = "RotatePass1",
                rememberCredentials = false
            )
            assertTrue(outcome is HiLinkAuthOutcome.Success)
            assertEquals("TOK_AFTER_CHALLENGE", authToken)
        } finally {
            srv.stop(0)
        }
    }

    @Test
    fun `csrf 125003 on authentication_login refreshes the session once and retries the request`() = runTest {
        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val url = "http://127.0.0.1:${srv.address.port}"
        val saltHex = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        val iterations = 100
        val rsaNHex = "c1b2a3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f91".repeat(2)
        val rsaEHex = "010001"
        var firstNonce = ""
        var serverNonce = ""
        var sesTokHits = 0
        var authAttempts = 0
        var authenticated = false

        srv.createContext("/api/webserver/SesTokInfo") { ex ->
            sesTokHits++
            val token = if (sesTokHits == 1) "TOK_BOOTSTRAP" else "TOK_REFRESHED"
            respond(ex, 200, "application/xml", "<response><SesInfo>SessionID=SID_RETRY</SesInfo><TokInfo>$token</TokInfo></response>")
        }
        srv.createContext("/api/user/state-login") { ex ->
            val state = if (authenticated) 0 else -1
            respond(
                ex,
                200,
                "application/xml",
                "<response><State>$state</State><extern_password_type>1</extern_password_type><password_type>4</password_type></response>"
            )
        }
        srv.createContext("/api/user/challenge_login") { ex ->
            val fields = HuaweiXmlCodec.parseFlatFields(ex.requestBody.bufferedReader().readText())
            firstNonce = fields["firstnonce"].orEmpty()
            serverNonce = firstNonce + "b".repeat(32)
            respond(
                ex,
                200,
                "application/xml",
                "<response><salt>$saltHex</salt><iterations>$iterations</iterations><servernonce>$serverNonce</servernonce></response>"
            )
        }
        srv.createContext("/api/user/authentication_login") { ex ->
            authAttempts++
            val token = ex.requestHeaders.getFirst("__RequestVerificationToken").orEmpty()
            val fields = HuaweiXmlCodec.parseFlatFields(ex.requestBody.bufferedReader().readText())
            val expected = huaweiWireScram("RetryPass1", saltHex, iterations, firstNonce, serverNonce)
            when {
                token != "TOK_REFRESHED" ->
                    respond(ex, 200, "application/xml", "<error><code>125003</code><message/></error>")
                fields["clientproof"] == expected.clientProof -> {
                    authenticated = true
                    val rsaSig = wireHex(wireHmac(expected.serverKey, wireHexToBytes(rsaNHex)))
                    respond(
                        ex,
                        200,
                        "application/xml",
                        "<response><errorCode>0</errorCode><serversignature>${expected.serverSignature}</serversignature>" +
                            "<rsapubkeysignature>$rsaSig</rsapubkeysignature><rsan>$rsaNHex</rsan><rsae>$rsaEHex</rsae></response>"
                    )
                }
                else -> respond(ex, 200, "application/xml", "<error><code>108006</code></error>")
            }
        }
        srv.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            val outcome = HuaweiAuthRepository(HuaweiHiLinkClient(sm), sm).login(
                host = url.removePrefix("http://"),
                activeScheme = "http",
                protocolMode = ProtocolScheme.HTTP_ONLY,
                username = "admin",
                password = "RetryPass1",
                rememberCredentials = false
            )
            assertTrue(outcome is HiLinkAuthOutcome.Success)
            assertEquals(2, authAttempts)
            assertTrue(sesTokHits >= 2)
        } finally {
            srv.stop(0)
        }
    }

    @Test
    fun `api discovery classifies 100003 and 100002 with distinct statuses`() = runTest {
        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val url = "http://127.0.0.1:${srv.address.port}"
        srv.createContext("/api/device/basic_information") { ex ->
            respond(ex, 200, "application/xml", "<response><devicename>E5576-322</devicename></response>")
        }
        srv.createContext("/api/device/information") { ex ->
            respond(ex, 200, "application/xml", "<error><code>100003</code><message/></error>")
        }
        srv.createContext("/api/net/signal-para") { ex ->
            respond(ex, 200, "application/xml", "<error><code>100002</code><message/></error>")
        }
        srv.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            sm.updateSesInfo("SessionID=TEST_SID")
            sm.replaceCsrfToken("TEST_CSRF")
            val client = HuaweiHiLinkClient(sm)
            val discovery = ApiDiscoveryService(client).discover(url, isAuthenticated = true)
            val devInfo = discovery.discoveredEndpoints.first { it.path == "/api/device/information" }
            val signalPara = discovery.discoveredEndpoints.first { it.path == "/api/net/signal-para" }
            assertEquals(ApiAvailabilityStatus.AUTH_REQUIRED, devInfo.status)
            assertEquals("100003", devInfo.apiErrorCode)
            assertEquals(ApiAvailabilityStatus.NOT_FOUND, signalPara.status)
            assertEquals("100002", signalPara.apiErrorCode)
        } finally {
            srv.stop(0)
        }
    }

    @Test
    fun `api discovery classifies timed out endpoint as error with timeout message`() = runTest {
        val shortClient = OkHttpClient.Builder()
            .connectTimeout(200, TimeUnit.MILLISECONDS)
            .readTimeout(200, TimeUnit.MILLISECONDS)
            .callTimeout(250, TimeUnit.MILLISECONDS)
            .build()
        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val url = "http://127.0.0.1:${srv.address.port}"
        srv.createContext("/api/device/basic_information") { ex ->
            Thread.sleep(600)
            respond(ex, 200, "application/xml", "<response><devicename>E5576-322</devicename></response>")
        }
        srv.start()
        try {
            val sm = HuaweiSessionManager(InMemoryCredentialVault())
            val client = HuaweiHiLinkClient(sm, shortClient)
            val discovery = ApiDiscoveryService(client).discover(url, isAuthenticated = false)
            val basic = discovery.discoveredEndpoints.first { it.path == "/api/device/basic_information" }
            assertEquals(ApiAvailabilityStatus.ERROR, basic.status)
            assertTrue(basic.note.contains("Тайм-аут", ignoreCase = true) || (basic.note.contains("не ответил", ignoreCase = true)))
        } finally {
            srv.stop(0)
        }
    }

    private fun assertNullOrBlank(v: String?) {
        assertTrue(v.isNullOrBlank())
    }

    private fun respond(exchange: com.sun.net.httpserver.HttpExchange, code: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "$contentType; charset=utf-8")
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
