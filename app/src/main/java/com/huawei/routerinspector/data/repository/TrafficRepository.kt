package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.models.TrafficStatsInfo

class TrafficRepository {

    fun parseTrafficStats(
        responses: Map<String, HiLinkHttpResponse>,
        mobileConnectionStatus: String?,
        isAuthenticated: Boolean
    ): TrafficStatsInfo {
        val trafficResp = responses["/api/monitoring/traffic-statistics"]?.takeIf { it.isSuccessfulPayload }
        val monthResp = responses["/api/monitoring/month_statistics"]?.takeIf { it.isSuccessfulPayload }

        if (trafficResp == null && monthResp == null) {
            return TrafficStatsInfo(
                available = false,
                mobileConnectionState = mobileConnectionStatus,
                unavailableReason = if (!isAuthenticated) {
                    "Выполните вход для просмотра статистики трафика"
                } else {
                    "Статистика трафика не поддерживается или недоступна"
                }
            )
        }

        val tMap = HuaweiPayloadParser.parseFlatFields(trafficResp?.body)
        val mMap = HuaweiPayloadParser.parseFlatFields(monthResp?.body)

        return TrafficStatsInfo(
            available = true,
            currentDownloadRateBytesPerSec = tMap["CurrentDownloadRate"]?.toLongOrNull(),
            currentUploadRateBytesPerSec = tMap["CurrentUploadRate"]?.toLongOrNull(),
            currentDownloadBytes = tMap["CurrentDownload"]?.toLongOrNull(),
            currentUploadBytes = tMap["CurrentUpload"]?.toLongOrNull(),
            totalDownloadBytes = tMap["TotalDownload"]?.toLongOrNull(),
            totalUploadBytes = tMap["TotalUpload"]?.toLongOrNull(),
            currentConnectSeconds = tMap["CurrentConnectTime"]?.toLongOrNull(),
            totalConnectSeconds = tMap["TotalConnectTime"]?.toLongOrNull(),
            monthDownloadBytes = mMap["CurrentMonthDownload"]?.toLongOrNull(),
            monthUploadBytes = mMap["CurrentMonthUpload"]?.toLongOrNull(),
            mobileConnectionState = mobileConnectionStatus
        )
    }
}
