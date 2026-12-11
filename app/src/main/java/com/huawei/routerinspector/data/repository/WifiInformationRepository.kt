package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.ConnectedClientInfo
import com.huawei.routerinspector.models.WifiInfo

class WifiInformationRepository {

    fun parseWifiInfo(
        responses: Map<String, HiLinkHttpResponse>,
        clientsApiStatus: ApiAvailabilityStatus,
        isAuthenticated: Boolean
    ): WifiInfo {
        val basicResp = responses["/api/wlan/basic-settings"]?.takeIf { it.isSuccessfulPayload }
        val multiResp = responses["/api/wlan/multi-basic-settings"]?.takeIf { it.isSuccessfulPayload }
        val secResp = responses["/api/wlan/security-settings"]?.takeIf { it.isSuccessfulPayload }
        val switchResp = responses["/api/wlan/status-switch-settings"]?.takeIf { it.isSuccessfulPayload }
        val hostListResp = responses["/api/wlan/host-list"]?.takeIf { it.isSuccessfulPayload }
        val stationResp = responses["/api/wlan/station-information"]?.takeIf { it.isSuccessfulPayload }
        val lanHostResp = responses["/api/lan/HostInfo"]?.takeIf { it.isSuccessfulPayload }
        val ntwkLanResp = responses["/api/ntwk/lan_host"]?.takeIf { it.isSuccessfulPayload }
        val statusResp = responses["/api/monitoring/status"]?.takeIf { it.isSuccessfulPayload }
        val guestTimeResp = responses["/api/wlan/guesttime-setting"]?.takeIf { it.isSuccessfulPayload }
        val wpsResp = responses["/api/wlan/wps-switch"]?.takeIf { it.isSuccessfulPayload }
        val macFilterResp = responses["/api/wlan/multi-macfilter-settings-ex"]?.takeIf { it.isSuccessfulPayload }

        val statusMap = HuaweiPayloadParser.parseFlatFields(statusResp?.body)
        val statusWifiCount = (statusMap["CurrentWifiUser"] ?: statusMap["currentWifiUser"])?.toIntOrNull()
        val totalWifiCap = (statusMap["TotalWifiUser"] ?: statusMap["totalWifiUser"])?.toIntOrNull()

        if (basicResp == null && multiResp == null && secResp == null && switchResp == null &&
            hostListResp == null && stationResp == null && lanHostResp == null && ntwkLanResp == null &&
            statusWifiCount == null
        ) {
            return WifiInfo(
                available = false,
                clientsApiStatus = clientsApiStatus,
                unavailableReason = if (!isAuthenticated) {
                    "Выполните вход для просмотра параметров Wi-Fi и списка клиентов"
                } else {
                    "Интерфейсы Wi-Fi не поддерживаются или недоступны"
                }
            )
        }

        val basicMap = HuaweiPayloadParser.parseFlatFields(basicResp?.body)
        val multiSsidList = parseMultiSsids(multiResp?.body)
        val primaryMulti = multiSsidList.firstOrNull { it["WifiEnable"] == "1" } ?: multiSsidList.firstOrNull().orEmpty()
        val secMap = HuaweiPayloadParser.parseFlatFields(secResp?.body)
        val switchMap = HuaweiPayloadParser.parseFlatFields(switchResp?.body)
        val guestTimeMap = HuaweiPayloadParser.parseFlatFields(guestTimeResp?.body)
        val wpsMap = HuaweiPayloadParser.parseFlatFields(wpsResp?.body)
        val macFilterMap = HuaweiPayloadParser.parseFlatFields(macFilterResp?.body)

        val merged = basicMap + primaryMulti + secMap + switchMap

        val wifiEnabled = when (merged["WifiEnable"] ?: switchMap["WifiEnable"] ?: statusMap["WifiStatus"]) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
        }

        val ssid = merged["WifiSsid"]?.takeIf { it.isNotBlank() }
            ?: merged["ssid"]?.takeIf { it.isNotBlank() }

        val channelRaw = merged["WifiChannel"]?.takeIf { it.isNotBlank() }
            ?: merged["channel"]?.takeIf { it.isNotBlank() }
        val channelText = when (channelRaw) {
            "0" -> "Авто"
            null -> null
            else -> channelRaw
        }

        val bandText = deriveFrequencyBand(merged, channelRaw)
        val bandwidthText = mapBandwidth(merged["WifiBandWidth"] ?: merged["wifibwd"] ?: merged["wifi24gbwd"])
        val securityText = mapSecurityMode(merged)

        val clients = parseClients(
            hostListResp?.body,
            stationResp?.body,
            lanHostResp?.body,
            ntwkLanResp?.body
        )
        val count = when {
            clients.isNotEmpty() -> clients.size
            statusWifiCount != null -> statusWifiCount
            else -> null
        }

        return WifiInfo(
            available = true,
            wifiEnabled = wifiEnabled,
            ssid = ssid,
            frequencyBand = bandText,
            channel = channelText,
            channelWidth = bandwidthText,
            securityMode = securityText,
            connectedClientsCount = count,
            totalWifiUserCapacity = totalWifiCap,
            clients = clients,
            clientsApiStatus = clientsApiStatus,
            guestWifiEnabled = (multiSsidList.getOrNull(1)?.get("WifiEnable") ?: guestTimeMap["Enable"])?.let { it == "1" || it.equals("true", ignoreCase = true) },
            guestWifiSsid = multiSsidList.getOrNull(1)?.get("WifiSsid")?.takeIf { it.isNotBlank() },
            guestWifiDurationMinutes = (guestTimeMap["Time"] ?: guestTimeMap["Duration"] ?: guestTimeMap["ValidTime"])?.toIntOrNull(),
            wpsEnabled = (wpsMap["WpsEnable"] ?: wpsMap["wpsSwitch"] ?: wpsMap["WpsSwitch"])?.let { it == "1" || it.equals("true", ignoreCase = true) },
            macFilterMode = macFilterMap["Mode"] ?: macFilterMap["FilterMode"] ?: macFilterMap["macFilterMode"],
            macFilterList = parseMacFilterList(macFilterResp?.body, macFilterMap)
        )
    }

    private fun parseMultiSsids(body: String?): List<Map<String, String>> {
        if (body.isNullOrBlank()) return emptyList()
        val xmlList = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "Ssid")
        if (xmlList.isNotEmpty()) return xmlList
        return HuaweiPayloadParser.parseJsonObjectArray(body, listOf("Ssids", "Ssid", "ssids"))
    }

    private fun parseClients(vararg bodies: String?): List<ConnectedClientInfo> {
        val rawHosts = buildList {
            for (body in bodies) {
                if (body.isNullOrBlank()) continue
                val xmlHosts = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "Host")
                val xmlStations = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "Station")
                val jsonHosts = HuaweiPayloadParser.parseJsonObjectArray(
                    body,
                    listOf("Hosts", "Host", "hosts", "HostInfo", "Stations", "lan_host")
                )
                addAll(xmlHosts)
                addAll(xmlStations)
                addAll(jsonHosts)
                if (isNotEmpty()) break
            }
        }

        return rawHosts.map { map ->
            val iface = map["InterfaceType"] ?: map["ActualName"] ?: map["AccessType"]
            val connType = when {
                iface.equals("Wireless", ignoreCase = true) || iface?.contains("wifi", ignoreCase = true) == true -> "Wi-Fi"
                iface.equals("Ethernet", ignoreCase = true) || iface?.contains("lan", ignoreCase = true) == true -> "LAN / USB"
                !iface.isNullOrBlank() -> iface
                else -> "Wi-Fi"
            }
            val activeCode = map["Active"] ?: map["Status"]
            val statusText = when (activeCode) {
                "1", "true", "Active" -> "Подключено"
                "0", "false", "Inactive" -> "Неактивно"
                else -> activeCode
            }
            ConnectedClientInfo(
                hostName = map["HostName"]?.takeIf { it.isNotBlank() } ?: map["DeviceName"]?.takeIf { it.isNotBlank() },
                ipAddress = map["IpAddress"]?.takeIf { it.isNotBlank() } ?: map["IPAddress"]?.takeIf { it.isNotBlank() },
                macAddress = map["MacAddress"]?.takeIf { it.isNotBlank() } ?: map["MACAddress"]?.takeIf { it.isNotBlank() },
                connectionType = connType,
                status = statusText,
                associatedTimeSeconds = map["AssociatedTime"]?.toLongOrNull()
            )
        }
    }

    private fun parseMacFilterList(body: String?, flat: Map<String, String>): List<String> {
        val collected = linkedSetOf<String>()
        for (tag in listOf("Mac", "Host", "Item", "Address", "MacAddress")) {
            HuaweiPayloadParser.parseXmlRepeatedBlocks(body, tag).forEach { block ->
                val mac = block.entries.firstOrNull { it.key.contains("mac", ignoreCase = true) || it.key.contains("address", ignoreCase = true) }?.value
                if (!mac.isNullOrBlank()) collected.add(mac.trim())
            }
        }
        // Fallback: flat comma/space separated fields
        flat.entries.forEach { (k, v) ->
            if (k.contains("mac", ignoreCase = true) || k.contains("list", ignoreCase = true)) {
                v.split(Regex("[,; ]+"))
                    .map { it.trim() }
                    .filter { it.matches(Regex("[0-9A-Fa-f]{2}([:-][0-9A-Fa-f]{2}){5}")) }
                    .forEach { collected.add(it) }
            }
        }
        return collected.toList()
    }

    private fun deriveFrequencyBand(map: Map<String, String>, channelRaw: String?): String? {
        val bandCode = map["wifiband"] ?: map["WifiBand"] ?: map["band"]
        if (bandCode != null) {
            return when (bandCode.trim()) {
                "0" -> "2.4 ГГц"
                "1" -> "5 ГГц"
                "2" -> "2.4 / 5 ГГц"
                else -> bandCode
            }
        }
        val chInt = channelRaw?.toIntOrNull()
        if (chInt != null) {
            return when {
                chInt in 1..14 -> "2.4 ГГц"
                chInt >= 36 -> "5 ГГц"
                else -> null
            }
        }
        val mode = map["WifiMode"]?.lowercase() ?: return null
        return when {
            mode.contains("a/n") || mode.contains("ac") || mode.contains("ax") -> "5 ГГц / Dual-Band"
            mode.contains("b/g") || mode.contains("g/n") -> "2.4 ГГц"
            else -> null
        }
    }

    private fun mapBandwidth(raw: String?): String? = when (raw?.trim()) {
        null, "" -> null
        "0" -> "Авто (20/40 МГц)"
        "1", "20" -> "20 МГц"
        "2", "40" -> "40 МГц"
        "3", "80" -> "80 МГц"
        else -> "$raw МГц"
    }

    private fun mapSecurityMode(map: Map<String, String>): String? {
        val authMode = map["WifiAuthmode"]?.trim() ?: return null
        val wpaEnc = map["WifiWpaencryptionmodes"]?.trim()
        val basicEnc = map["WifiBasicencryptionmodes"]?.trim()

        val base = when (authMode.uppercase()) {
            "OPEN" -> if (basicEnc.equals("WEP", ignoreCase = true)) "WEP" else "Открытая сеть"
            "SHARE" -> "WEP (Shared)"
            "WPA-PSK" -> "WPA-PSK"
            "WPA2-PSK" -> "WPA2-PSK"
            "WPA/WPA2-PSK" -> "WPA / WPA2-PSK"
            "WPA3-SAE", "WPA3-PSK" -> "WPA3-SAE"
            "WPA2/WPA3-PSK", "WPA2-PSK/WPA3-SAE" -> "WPA2 / WPA3"
            else -> authMode
        }
        val cipher = when (wpaEnc?.uppercase()) {
            "AES" -> "AES"
            "TKIP" -> "TKIP"
            "MIX", "TKIPANDAES" -> "TKIP + AES"
            else -> null
        }
        return if (cipher != null && !base.contains("Открытая", ignoreCase = true)) "$base ($cipher)" else base
    }
}
