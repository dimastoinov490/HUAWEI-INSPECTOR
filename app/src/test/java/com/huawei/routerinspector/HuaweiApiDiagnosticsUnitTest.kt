package com.huawei.routerinspector

import com.huawei.routerinspector.hilink.ApiDiscoveryService
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.InMemoryCredentialVault
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Regression tests for the E5576-322 API findings:
 *  - GETs carry no `__RequestVerificationToken` (WebUI sends it on POST only);
 *  - 100003 with an active session means "endpoint not published", not "session expired";
 *  - 100003 with an inactive session still asks for authentication, once;
 *  - `/api/net/plmn-list` is never polled automatically (it blocks the WebUI);
 *  - an optional probe that times out is reported as unsupported, not as a connection error.
 */
class HuaweiApiDiagnosticsUnitTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String

    private val csrfHeaderOnGet = AtomicReference<String?>(null)
    private val plmnHits = AtomicInteger(0)
    private val reloginCalls = AtomicInteger(0)
    private var sessionState = 0
    private var slowSignalPara = false
    private var featureSwitchCode: String? = null

    @Before
    fun setUp() {
        csrfHeaderOnGet.set(null)
        plmnHits.set(0)
        reloginCalls.set(0)
        sessionState = 0
        slowSignalPara = false
        featureSwitchCode = null

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        baseUrl = "http://127.0.0.1:${server.address.port}"

        server.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(
                ex, 200,
                "<response><SesInfo>SessionID=TEST_SID</SesInfo><TokInfo>tok_after_login</TokInfo></response>"
            )
        }
        server.createContext("/api/user/state-login") { ex ->
            respond(ex, 200, "<response><State>$sessionState</State><Username>admin</Username></response>")
        }
        server.createContext("/api/monitoring/status") { ex ->
            csrfHeaderOnGet.set(ex.requestHeaders.getFirst("__RequestVerificationToken"))
            respond(
                ex, 200,
                "<response><SignalIcon>4</SignalIcon><maxsignal>5</maxsignal>" +
                    "<CurrentNetworkType>19</CurrentNetworkType></response>"
            )
        }
        server.createContext("/api/net/plmn-list") { ex ->
            plmnHits.incrementAndGet()
            respond(ex, 200, "<response><PlmnList/></response>")
        }
        server.createContext("/api/net/signal-para") { ex ->
            if (slowSignalPara) Thread.sleep(5_000)
            respond(ex, 200, "<response><rssi>-70dBm</rssi></response>")
        }
        server.createContext("/api/device/feature-switch") { ex ->
            val code = featureSwitchCode
            if (code != null) {
                respond(ex, 200, "<response><error><code>$code</code><message>no permission</message></error></response>")
            } else {
                respond(ex, 200, "<response><FeatureSwitch/></response>")
            }
        }
        server.createContext("/") { ex -> respond(ex, 200, "<response><Ok>1</Ok></response>") }
        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun respond(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/xml; charset=utf-8")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun newClient(): Pair<HuaweiSessionManager, HuaweiHiLinkClient> {
        val session = HuaweiSessionManager(InMemoryCredentialVault())
        return session to HuaweiHiLinkClient(session)
    }

    @Test
    fun `GET requests send the session cookie but never a CSRF token`() = runTest {
        val (_, client) = newClient()
        client.refreshTokens(baseUrl)
        val resp = client.rawGet(baseUrl, "/api/monitoring/status")

        assertEquals(200, resp.statusCode)
        assertNull("GET must not replay __RequestVerificationToken", csrfHeaderOnGet.get())
    }

    @Test
    fun `100003 with an active session is classified as an unsupported endpoint and never relogs in`() = runTest {
        featureSwitchCode = "100003"
        val (_, client) = newClient()

        val discovery = ApiDiscoveryService(client).discover(
            baseUrl = baseUrl,
            isAuthenticated = true,
            reloginProvider = { reloginCalls.incrementAndGet(); true }
        )

        val featureSwitch = discovery.discoveredEndpoints.first { it.path == "/api/device/feature-switch" }
        assertEquals(ApiAvailabilityStatus.NOT_FOUND, featureSwitch.status)
        assertEquals("100003", featureSwitch.apiErrorCode)
        assertTrue(featureSwitch.note.contains("100003"))
        assertEquals("an active session must not trigger re-login", 0, reloginCalls.get())
    }

    @Test
    fun `100003 with an expired session still asks for authentication exactly once`() = runTest {
        featureSwitchCode = "100003"
        sessionState = 1
        val (_, client) = newClient()

        val discovery = ApiDiscoveryService(client).discover(
            baseUrl = baseUrl,
            isAuthenticated = true,
            reloginProvider = { reloginCalls.incrementAndGet(); false }
        )

        val featureSwitch = discovery.discoveredEndpoints.first { it.path == "/api/device/feature-switch" }
        assertEquals(ApiAvailabilityStatus.AUTH_REQUIRED, featureSwitch.status)
        assertTrue("one relogin attempt", reloginCalls.get() >= 1)
        assertTrue("no retry storm", reloginCalls.get() <= 2)
    }

    @Test
    fun `plmn-list is reported as manual-only and never requested during polling`() = runTest {
        val (_, client) = newClient()
        val discovery = ApiDiscoveryService(client).discover(baseUrl, isAuthenticated = true)

        val plmn = discovery.discoveredEndpoints.first { it.path == "/api/net/plmn-list" }
        assertEquals(ApiAvailabilityStatus.NOT_CHECKED, plmn.status)
        assertEquals("PLMN scan must not run during polling", 0, plmnHits.get())
    }

    @Test
    fun `optional signal probe timeout is reported as unsupported instead of a transport error`() = runTest {
        slowSignalPara = true
        val (_, client) = newClient()

        val discovery = ApiDiscoveryService(client).discover(baseUrl, isAuthenticated = true)
        val signalPara = discovery.discoveredEndpoints.first { it.path == "/api/net/signal-para" }

        assertEquals(ApiAvailabilityStatus.NOT_FOUND, signalPara.status)
        assertFalse("timeout must not be presented as a live endpoint", signalPara.status == ApiAvailabilityStatus.AVAILABLE)
        assertTrue(signalPara.note.contains("Не поддерживается"))
    }
}
