package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.HuaweiAuthRepository
import com.huawei.routerinspector.diagnostics.RouterProbe
import com.huawei.routerinspector.hilink.ApiDiscoveryService
import com.huawei.routerinspector.hilink.HiLinkAuthOutcome
import com.huawei.routerinspector.hilink.HuaweiCryptoUtils
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.InMemoryCredentialVault
import com.huawei.routerinspector.models.ApiAvailabilityStatus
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
                    // password_type = 4 uses b64_sha256 + __RequestVerificationToken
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

        // Empty response endpoint
        server.createContext("/api/monitoring/month_statistics") { ex ->
            respond(ex, 200, "application/xml", "")
        }

        // Slow endpoint for timeout test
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

        // Simulate session expiration on router side
        simulateExpiredOnce = true
        val resp = client.authorizedGet(baseUrl, "/api/device/signal") {
            authRepo.tryAutoRelogin()
        }
        assertTrue(resp.isSuccessfulPayload)
        assertTrue(resp.body?.contains("-85dBm") == true)
        assertEquals(2, signalHits.get())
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
        // Reserve an ephemeral closed port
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
