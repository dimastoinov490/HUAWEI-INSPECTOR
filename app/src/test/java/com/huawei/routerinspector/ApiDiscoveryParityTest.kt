package com.huawei.routerinspector

import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.hilink.ApiDiscoveryService
import com.huawei.routerinspector.hilink.ApiDiscoverySpec
import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.InMemoryCredentialVault
import com.huawei.routerinspector.models.ProvenanceTag
import org.junit.Assert.assertEquals
import org.junit.Test

class ApiDiscoveryParityTest {
    private val service = ApiDiscoveryService(
        HuaweiHiLinkClient(HuaweiSessionManager(InMemoryCredentialVault()))
    )
    private val spec = ApiDiscoverySpec(
        path = "/api/example",
        groupName = "Тест",
        requiresAuthByDefault = true,
        provenance = ProvenanceTag.NOT_ESTABLISHED,
        description = "Fixture"
    )

    @Test
    fun non_empty_html_2xx_payload_is_available_like_web() {
        val response = HiLinkHttpResponse(
            url = "http://192.168.8.1/api/example",
            reachable = true,
            statusCode = 200,
            body = "<html><body>Router response</body></html>"
        )
        assertEquals(ApiAvailabilityStatus.AVAILABLE, service.classifyResponse(spec, response))
    }

    @Test
    fun empty_2xx_payload_is_not_reported_as_available() {
        val response = HiLinkHttpResponse(
            url = "http://192.168.8.1/api/example",
            reachable = true,
            statusCode = 200,
            body = "  "
        )
        assertEquals(ApiAvailabilityStatus.ERROR, service.classifyResponse(spec, response))
    }
}
