package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.WifiSecurity
import com.huawei.routerinspector.hilink.ApiEvidenceBook
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.InMemoryCredentialVault
import com.huawei.routerinspector.hilink.LocalHostPolicy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixtures are synthetic. No real router was contacted. The addresses below are the documented
 * private ranges and the documented router address 192.168.8.1.
 */
class Wave1SecurityUnitTest {

    // ---- Local network policy ---------------------------------------------------------------

    @Test
    fun `loopback and private IPv4 addresses may receive credentials`() {
        assertTrue(LocalHostPolicy.mayReceiveCredentials("http://127.0.0.1:8080/api/x"))
        assertTrue(LocalHostPolicy.mayReceiveCredentials("http://localhost/api/x"))
        assertTrue(LocalHostPolicy.mayReceiveCredentials("http://192.168.8.1"))
        assertTrue(LocalHostPolicy.mayReceiveCredentials("http://192.168.8.1:8080/api/x"))
        assertTrue(LocalHostPolicy.mayReceiveCredentials("http://10.0.0.5/api"))
        assertTrue(LocalHostPolicy.mayReceiveCredentials("http://172.16.0.1/api"))
        assertTrue(LocalHostPolicy.mayReceiveCredentials("http://172.31.255.254/api"))
        assertTrue(LocalHostPolicy.mayReceiveCredentials("http://169.254.10.10/api"))
    }

    @Test
    fun `public IPv4 addresses may not receive credentials`() {
        assertFalse(LocalHostPolicy.mayReceiveCredentials("http://8.8.8.8/api"))
        assertFalse(LocalHostPolicy.mayReceiveCredentials("http://172.32.0.1/api"))
        assertFalse(LocalHostPolicy.mayReceiveCredentials("http://172.15.0.1/api"))
        assertFalse(LocalHostPolicy.mayReceiveCredentials("https://update.hicloud.com:8180/x"))
        assertFalse(LocalHostPolicy.mayReceiveCredentials("http://192.169.8.1/api"))
    }

    @Test
    fun `local names are accepted and public names are not`() {
        assertTrue(LocalHostPolicy.isPrivateOrLocalHost("router"))
        assertTrue(LocalHostPolicy.isPrivateOrLocalHost("mifi.local"))
        assertTrue(LocalHostPolicy.isPrivateOrLocalHost("huawei.lan"))
        assertTrue(LocalHostPolicy.isPrivateOrLocalHost("192.168.8.1:80"))
        assertTrue(LocalHostPolicy.isPrivateOrLocalHost("::1"))
        assertTrue(LocalHostPolicy.isPrivateOrLocalHost("fd00::1"))
        assertFalse(LocalHostPolicy.isPrivateOrLocalHost("example.com"))
        assertFalse(LocalHostPolicy.isPrivateOrLocalHost("router.example.com"))
        assertFalse(LocalHostPolicy.isPrivateOrLocalHost(""))
    }

    @Test
    fun `user info cannot select a public target`() {
        // A URL like http://192.168.8.1@evil.example/api targets evil.example, not the router.
        assertEquals("evil.example", LocalHostPolicy.hostOf("http://192.168.8.1@evil.example/api"))
        assertFalse(LocalHostPolicy.mayReceiveCredentials("http://192.168.8.1@evil.example/api"))
    }

    @Test
    fun `cleartext detection sees only plain http`() {
        assertTrue(LocalHostPolicy.isCleartext("http://192.168.8.1/api"))
        assertFalse(LocalHostPolicy.isCleartext("https://192.168.8.1/api"))
    }

    // ---- Client guard -----------------------------------------------------------------------

    @Test
    fun `client refuses to send a session cookie to a public host`() = runTest {
        val session = HuaweiSessionManager(InMemoryCredentialVault())
        session.updateSesInfo("SessionID=fixture-session")
        val client = HuaweiHiLinkClient(session)

        val response = client.rawGet("http://example.com", "/api/device/information")

        assertFalse(response.reachable)
        assertEquals(HuaweiHiLinkClient.ERROR_NONLOCAL_TARGET, response.errorType)
        assertNull(response.statusCode)
        assertTrue(response.errorMessage?.contains("не входит в локальную сеть") == true)
    }

    // ---- Wi-Fi pickers keep unknown router values -------------------------------------------

    @Test
    fun `channel picker keeps a channel that is not in the confirmed list`() {
        val choices = WifiSecurity.channelChoices("36")
        assertEquals("36", choices.last().first)
        assertTrue(choices.last().second.contains("текущий"))
        assertTrue(choices.first().first == "0")
        // A confirmed channel does not add a duplicate entry.
        assertEquals(14, WifiSecurity.channelChoices("6").size)
        assertTrue(WifiSecurity.channelChoices(null).none { it.first == "36" })
    }

    @Test
    fun `mode picker keeps a mode that is not in the confirmed list`() {
        assertTrue(WifiSecurity.wifiModeChoices("802.11ax").contains("802.11ax"))
        assertEquals(WifiSecurity.wifiModes, WifiSecurity.wifiModeChoices("802.11n"))
        assertNull(WifiSecurity.wifiModeChoices(null).firstOrNull { it == "802.11ax" })
    }

    // ---- Evidence book ----------------------------------------------------------------------

    @Test
    fun `wifi write evidence stays unconfirmed and is listed`() {
        assertNotNull(ApiEvidenceBook.multiSecuritySettingsWrite)
        assertFalse(ApiEvidenceBook.multiSecuritySettingsWrite.level.code == "CONFIRMED IN WEBUI")
        assertTrue(ApiEvidenceBook.all.contains(ApiEvidenceBook.multiSecuritySettingsWrite))
        assertTrue(ApiEvidenceBook.all.contains(ApiEvidenceBook.wpsSwitchWrite))
        assertTrue(ApiEvidenceBook.all.contains(ApiEvidenceBook.guestWifiWrite))
    }

    @Test
    fun `wifi settings summary names every write level`() {
        val summary = ApiEvidenceBook.wifiSettingsSummary()
        assertTrue(summary.contains("Канал и режим"))
        assertTrue(summary.contains("WPS"))
        assertTrue(summary.contains("Гостевая сеть"))
        assertTrue(summary.contains(ApiEvidenceBook.multiBasicSettingsWrite.level.code))
    }
}
