package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.NetworkInformationRepository
import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Mock unit tests for SIM detection on the confirmed E5576-322 status values.
 */
class SimStatusUnitTest {

    private fun ok(body: String) = HiLinkHttpResponse(
        url = "http://192.168.8.1/test",
        reachable = true,
        statusCode = 200,
        body = body
    )

    @Test
    fun `sim status 4 means no sim card`() {
        val responses = mapOf(
            "/api/monitoring/status" to ok(
                "<response><ConnectionStatus>902</ConnectionStatus><SimStatus>4</SimStatus></response>"
            )
        )
        val mobile = NetworkInformationRepository().parseMobileNetworkInfo(responses, isAuthenticated = true)
        assertEquals("SIM-карта не установлена", mobile.simStatus)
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
    fun `sim status 1 means sim card is present`() {
        val responses = mapOf(
            "/api/monitoring/status" to ok(
                "<response><ConnectionStatus>901</ConnectionStatus><SimStatus>1</SimStatus></response>"
            )
        )
        val mobile = NetworkInformationRepository().parseMobileNetworkInfo(responses, isAuthenticated = true)
        assertEquals("SIM-карта установлена", mobile.simStatus)
    }
}
