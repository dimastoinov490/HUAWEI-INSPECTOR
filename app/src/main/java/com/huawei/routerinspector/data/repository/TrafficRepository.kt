package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.models.DailyTrafficEntry
import com.huawei.routerinspector.models.TrafficStatsInfo

class TrafficRepository {

    fun parseTrafficStats(
        responses: Map<String, HiLinkHttpResponse>,
        mobileConnectionStatus: String?,
        isAuthenticated: Boolean
    ): TrafficStatsInfo {
        val trafficResp = responses["/api/monitoring/traffic-statistics"]?.takeIf { it.isSuccessfulPayload }
        val monthResp = responses["/api/monitoring/month_statistics"]?.takeIf { it.isSuccessfulPayload }
        val startDateResp = responses["/api/monitoring/start_date"]?.takeIf { it.isSuccessfulPayload }
        val threeDaysResp = responses["/api/monitoring/statistics_3days"]?.takeIf { it.isSuccessfulPayload }
        val byDayResp = responses["/api/monitoring/get-statistic-by-day"]?.takeIf { it.isSuccessfulPayload }

        if (trafficResp == null && monthResp == null && startDateResp == null && threeDaysResp == null && byDayResp == null) {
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
        val sMap = HuaweiPayloadParser.parseFlatFields(startDateResp?.body)

        val dailyHistory = parseDailyEntries(byDayResp?.body, threeDaysResp?.body)

        val turnOffDataSwitch = when (sMap["turnoffdataswitch"] ?: sMap["TurnOffDataSwitch"] ?: tMap["turnoffdataswitch"] ?: tMap["TurnOffDataSwitch"] ?: mMap["turnoffdataswitch"] ?: mMap["TurnOffDataSwitch"]) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
        }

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
            dayUsedBytes = mMap["CurrentDayUsed"]?.toLongOrNull()
                ?: mMap["DayUsed"]?.toLongOrNull(),
            monthStartDate = sMap["StartDay"]?.takeIf { it.isNotBlank() }
                ?: sMap["start_date"]?.takeIf { it.isNotBlank() },
            dataLimitBytes = sMap["DataLimit"]?.toLongOrNull(),
            monthThresholdBytes = sMap["MonthThreshold"]?.toLongOrNull(),
            turnOffDataSwitch = turnOffDataSwitch,
            dailyHistory = dailyHistory,
            mobileConnectionState = mobileConnectionStatus
        )
    }

    private fun parseDailyEntries(byDayBody: String?, threeDaysBody: String?): List<DailyTrafficEntry> {
        val rawBlocks = buildList {
            for (body in listOfNotNull(byDayBody, threeDaysBody)) {
                addAll(HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "Day"))
                addAll(HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "Statistic"))
                addAll(HuaweiPayloadParser.parseJsonObjectArray(body, listOf("Days", "days", "statistics", "list")))
            }
        }
        return rawBlocks.mapNotNull { map ->
            val date = map["Date"] ?: map["date"] ?: map["Day"] ?: map["day"] ?: return@mapNotNull null
            val dl = (map["Download"] ?: map["download"] ?: map["Rx"] ?: map["rx"])?.toLongOrNull() ?: 0L
            val ul = (map["Upload"] ?: map["upload"] ?: map["Tx"] ?: map["tx"])?.toLongOrNull() ?: 0L
            DailyTrafficEntry(
                dateLabel = date,
                downloadBytes = dl,
                uploadBytes = ul
            )
        }.distinctBy { it.dateLabel }
    }
}
