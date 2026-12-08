package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient

data class RouterActionResult(
    val success: Boolean,
    val message: String
)

class RouterControlRepository(
    private val client: HuaweiHiLinkClient,
    private val reloginProvider: suspend () -> Boolean
) {
    suspend fun setMobileDataEnabled(baseUrl: String, enabled: Boolean): RouterActionResult {
        val flag = if (enabled) 1 else 0
        val xml = """<?xml version="1.0" encoding="UTF-8"?><request><dataswitch>$flag</dataswitch></request>"""
        return executeControl(baseUrl, "/api/dialup/mobile-dataswitch", xml, "Мобильные данные ${if (enabled) "включены" else "отключены"}")
    }

    suspend fun setNetworkMode(
        baseUrl: String,
        networkMode: String,
        networkBand: String = "3FFFFFFF",
        lteBand: String = "7fffffffffffffff"
    ): RouterActionResult {
        val xml = """<?xml version="1.0" encoding="UTF-8"?><request><NetworkMode>$networkMode</NetworkMode><NetworkBand>$networkBand</NetworkBand><LTEBand>$lteBand</LTEBand></request>"""
        return executeControl(baseUrl, "/api/net/net-mode", xml, "Режим сети обновлён")
    }

    suspend fun setWifiRadioEnabled(baseUrl: String, enabled: Boolean): RouterActionResult {
        val flag = if (enabled) 1 else 0
        val xml = """<?xml version="1.0" encoding="UTF-8"?><request><radios><radio><wifienable>$flag</wifienable><index>0</index><ID>InternetGatewayDevice.X_Config.Wifi.Radio.1.</ID></radio></radios></request>"""
        return executeControl(baseUrl, "/api/wlan/status-switch-settings", xml, "Wi-Fi ${if (enabled) "включён" else "отключён"}")
    }

    suspend fun triggerWpsPbc(baseUrl: String): RouterActionResult {
        val xml = """<?xml version="1.0" encoding="UTF-8"?><request><wpspin></wpspin></request>"""
        return executeControl(baseUrl, "/api/wlan/wps-pbc", xml, "WPS-подключение запущено (2 мин)")
    }

    suspend fun clearTrafficStats(baseUrl: String): RouterActionResult {
        val xml = """<?xml version="1.0" encoding="UTF-8"?><request><ClearTraffic>1</ClearTraffic></request>"""
        return executeControl(baseUrl, "/api/monitoring/clear-traffic", xml, "Статистика трафика сброшена")
    }

    suspend fun rebootRouter(baseUrl: String): RouterActionResult {
        val xml = """<?xml version="1.0" encoding="UTF-8"?><request><Control>1</Control></request>"""
        return executeControl(baseUrl, "/api/device/control", xml, "Команда перезагрузки отправлена")
    }

    private suspend fun executeControl(
        baseUrl: String,
        path: String,
        xml: String,
        successMessage: String
    ): RouterActionResult {
        val resp: HiLinkHttpResponse = client.authorizedPostXml(baseUrl, path, xml, reloginProvider)
        return if (resp.reachable && resp.statusCode in 200..299 && resp.apiError == null) {
            RouterActionResult(true, successMessage)
        } else {
            val err = resp.apiError?.let { "${it.code}: ${it.userMessage}".trimEnd(':', ' ') }
                ?: resp.errorMessage
                ?: "HTTP ${resp.statusCode}"
            RouterActionResult(false, "Ошибка ($path): $err")
        }
    }
}