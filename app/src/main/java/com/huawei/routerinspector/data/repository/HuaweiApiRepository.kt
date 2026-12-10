package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.models.DeviceIdentityInfo
import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.MonitoringStatusInfo
import com.huawei.routerinspector.models.TrafficStatsInfo

interface HuaweiDeviceRepository {
    suspend fun deviceInfo(baseUrl: String, isAuthenticated: Boolean): DeviceIdentityInfo
}

interface HuaweiNetworkRepository {
    suspend fun status(baseUrl: String, isAuthenticated: Boolean): Pair<MonitoringStatusInfo, MobileNetworkInfo>
    suspend fun trafficStats(baseUrl: String, mobileStatus: String?, isAuthenticated: Boolean): TrafficStatsInfo
}

/**
 * Facade repository matching the architectural contract in Section 2 & 10.4
 * (`HuaweiApiRepository` -> `HuaweiDeviceRepository` & `HuaweiNetworkRepository`).
 */
class HuaweiApiRepository(
    private val client: HuaweiHiLinkClient,
    private val deviceMapper: DeviceInformationRepository = DeviceInformationRepository(),
    private val networkMapper: NetworkInformationRepository = NetworkInformationRepository(),
    private val trafficMapper: TrafficRepository = TrafficRepository()
) : HuaweiDeviceRepository, HuaweiNetworkRepository {

    override suspend fun deviceInfo(baseUrl: String, isAuthenticated: Boolean): DeviceIdentityInfo {
        val responses = linkedMapOf<String, HiLinkHttpResponse>()
        responses["/api/device/basic_information"] = client.authorizedGet(baseUrl, "/api/device/basic_information")
        if (isAuthenticated) {
            responses["/api/device/information"] = client.authorizedGet(baseUrl, "/api/device/information")
            responses["/api/system/deviceinfo"] = client.authorizedGet(baseUrl, "/api/system/deviceinfo")
        }
        return deviceMapper.parseDeviceInformation(responses, DeviceIdentityInfo(), isAuthenticated)
    }

    override suspend fun status(
        baseUrl: String,
        isAuthenticated: Boolean
    ): Pair<MonitoringStatusInfo, MobileNetworkInfo> {
        val responses = linkedMapOf<String, HiLinkHttpResponse>()
        responses["/api/monitoring/status"] = client.authorizedGet(baseUrl, "/api/monitoring/status")
        if (isAuthenticated) {
            responses["/api/net/current-plmn"] = client.authorizedGet(baseUrl, "/api/net/current-plmn")
            responses["/api/net/net-mode"] = client.authorizedGet(baseUrl, "/api/net/net-mode")
        }
        val mon = networkMapper.parseMonitoringStatus(responses)
        val mobile = networkMapper.parseMobileNetworkInfo(responses, isAuthenticated)
        return mon to mobile
    }

    override suspend fun trafficStats(
        baseUrl: String,
        mobileStatus: String?,
        isAuthenticated: Boolean
    ): TrafficStatsInfo {
        val responses = linkedMapOf<String, HiLinkHttpResponse>()
        if (isAuthenticated) {
            responses["/api/monitoring/traffic-statistics"] = client.authorizedGet(baseUrl, "/api/monitoring/traffic-statistics")
            responses["/api/monitoring/month_statistics"] = client.authorizedGet(baseUrl, "/api/monitoring/month_statistics")
            responses["/api/monitoring/start_date"] = client.authorizedGet(baseUrl, "/api/monitoring/start_date")
        }
        return trafficMapper.parseTrafficStats(responses, mobileStatus, isAuthenticated)
    }
}
