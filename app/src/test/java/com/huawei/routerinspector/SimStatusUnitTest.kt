package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.NetworkInformationRepository
import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Mock unit tests for SIM detection.
 *
 * The value table is HYPOTHESIS: the field names are in the APK, the meaning of each value is not
 * confirmed on a router. The tests keep the values in their own context:
 * /api/monitoring/status 0 = no SIM, 4 = PIN required, 1 = present;
 * /api/pin/status 255 = no SIM only when the monitoring answer says nothing.
 */
class SimStatusUnitTest {

    private fun ok(body: String) = HiLinkHttpResponse(
        url = "http://192.168.8.1/test",
        reachable = true,
        statusCode = 200,
        body = body
    )

    @Test
    fun `sim status 4 means PIN is required not a missing sim`() {
        val responses = mapOf(
            "/api/monitoring/status" to ok(
                "<response><ConnectionStatus>902</ConnectionStatus><SimStatus>4</SimStatus></response>"
            )
        )
        val mobile = NetworkInformationRepository().parseMobileNetworkInfo(responses, isAuthenticated = true)
        assertEquals("Требуется PIN-код", mobile.simStatus)
        assertNotEquals("SIM-карта не установлена", mobile.simStatus)
        assertNotEquals("Зарегистрирован в сети", mobile.registrationState)
    }

    @Test
    fun `sim status 0 means no sim card`() {
        val responses = mapOf(
            "/api/monitoring/status" to ok(
                "<response><ConnectionStatus>902</ConnectionStatus><SimStatus>0</SimStatus></response>"
            )
        )
        val mobile = NetworkInformationRepository().parseMobileNetworkInfo(responses, isAuthenticated = true)
        assertEquals("SIM-карта не установлена", mobile.simStatus)
    }

    @Test
    fun `pin sim state 255 means no sim card`() {
        val responses = mapOf(
            "/api/monitoring/status" to ok("<response><ConnectionStatus>902</ConnectionStatus></response>"),
            "/api/pin/status" to ok("<response><SimState>255</SimState></response>")
        )
        val mobile = NetworkInformationRepository().parseMobileNetworkInfo(responses, isAuthenticated = true)
        assertEquals("SIM-карта не установлена", mobile.simStatus)
    }

    @Test
    fun `pin sim state 255 does not override a present sim in monitoring`() {
        val responses = mapOf(
            "/api/monitoring/status" to ok(
                "<response><ConnectionStatus>901</ConnectionStatus><SimStatus>1</SimStatus></response>"
            ),
            "/api/pin/status" to ok("<response><SimState>255</SimState></response>")
        )
        val mobile = NetworkInformationRepository().parseMobileNetworkInfo(responses, isAuthenticated = true)
        assertEquals("SIM-карта установлена", mobile.simStatus)
    }

    @Test
    fun `sim status 1 means sim card is present`() {
        val responses = mapOf(
            "/api/monitoring/status" to ok(
                "<response><ConnectionStatus>901</ConnectionStatus><SimStatus>1</SimStatus></response>"
            )
        )
        val mobile = NetworkInformationRepository().parseMobileNetworkInfo(responses, isAuthenticated = true)
        assertEquals("SIM-карта установлена", mobile.simStatus)
    }

    @Test
    fun `unknown sim value is not reported as a missing sim`() {
        val responses = mapOf(
            "/api/monitoring/status" to ok(
                "<response><ConnectionStatus>901</ConnectionStatus><SimStatus>7</SimStatus></response>"
            )
        )
        val mobile = NetworkInformationRepository().parseMobileNetworkInfo(responses, isAuthenticated = true)
        assertEquals("Код SIM: 7", mobile.simStatus)
    }
}
