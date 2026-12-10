package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.MonitoringStatusInfo
import com.huawei.routerinspector.models.RadioSignalInfo

class NetworkInformationRepository {

    fun parseMonitoringStatus(responses: Map<String, HiLinkHttpResponse>): MonitoringStatusInfo {
        val statusResp = responses["/api/monitoring/status"]?.takeIf { it.isSuccessfulPayload }
            ?: return MonitoringStatusInfo(available = false)
        val m = HuaweiPayloadParser.parseFlatFields(statusResp.body)
        if (m.isEmpty()) return MonitoringStatusInfo(available = false)

        fun pick(vararg keys: String): String? {
            for (k in keys) {
                val v = m.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value
                if (!v.isNullOrBlank()) return v
            }
            return null
        }

        val connCode = pick("ConnectionStatus", "connectionStatus")
        val batteryStatusRaw = pick("BatteryStatus", "batteryStatus")
        val flyModeRaw = pick("FlyMode", "flyMode")

        return MonitoringStatusInfo(
            available = true,
            connectionStatusCode = connCode,
            connectionStatusText = mapConnectionStatus(connCode),
            signalIcon = pick("SignalIcon", "signalIcon")?.toIntOrNull(),
            signalStrength = pick("SignalStrength", "signalStrength"),
            maxSignal = pick("maxsignal", "maxSignal")?.toIntOrNull(),
            currentNetworkType = pick("CurrentNetworkType", "currentNetworkType"),
            currentNetworkTypeEx = pick("CurrentNetworkTypeEx", "currentNetworkTypeEx"),
            currentServiceDomain = pick("CurrentServiceDomain", "currentServiceDomain"),
            currentSysmode = pick("CurrentSysmode", "currentSysmode"),
            simStatus = pick("SimStatus", "simStatus"),
            simlockStatus = pick("simlockStatus", "SimlockStatus"),
            roamingStatus = pick("RoamingStatus", "roamingStatus"),
            flyMode = when (flyModeRaw) {
                "1", "true" -> true
                "0", "false" -> false
                else -> null
            },
            currentWifiUser = pick("CurrentWifiUser", "currentWifiUser")?.toIntOrNull(),
            totalWifiUser = pick("TotalWifiUser", "totalWifiUser")?.toIntOrNull(),
            uptimeSeconds = pick("uptime", "Uptime")?.toLongOrNull(),
            batteryLevel = pick("BatteryLevel", "batteryLevel")?.toIntOrNull(),
            batteryPercent = pick("BatteryPercent", "batteryPercent")?.toIntOrNull(),
            batteryStatusCode = batteryStatusRaw,
            batteryStatusText = mapBatteryStatus(batteryStatusRaw),
            wanIpAddress = pick("WanIPAddress", "wanIPAddress"),
            wanIpv6Address = pick("WanIPv6Address", "wanIPv6Address"),
            defaultGateway = pick("DefaultGateway", "defaultGateway"),
            dnsServers = pick("DnsServers", "dnsServers"),
            primaryDns = pick("PrimaryDns", "primaryDns"),
            secondaryDns = pick("SecondaryDns", "secondaryDns"),
            msisdn = pick("Msisdn", "msisdn"),
            wanAccessType = pick("WanAccessType", "wanAccessType"),
            wifiConnectionStatus = pick("WifiConnectionStatus", "wifiConnectionStatus")
        )
    }

    fun parseMobileNetworkInfo(
        responses: Map<String, HiLinkHttpResponse>,
        isAuthenticated: Boolean
    ): MobileNetworkInfo {
        val statusResp = responses["/api/monitoring/status"]?.takeIf { it.isSuccessfulPayload }
        val plmnResp = responses["/api/net/current-plmn"]?.takeIf { it.isSuccessfulPayload }
        val modeResp = responses["/api/net/net-mode"]?.takeIf { it.isSuccessfulPayload }
        val netResp = responses["/api/net/network"]?.takeIf { it.isSuccessfulPayload }
        val convergedResp = responses["/api/monitoring/converged-status"]?.takeIf { it.isSuccessfulPayload }
        val pinResp = responses["/api/pin/status"]?.takeIf { it.isSuccessfulPayload }
        val simlockResp = responses["/api/pin/simlock"]?.takeIf { it.isSuccessfulPayload }
        val dialupResp = responses["/api/dialup/connection"]?.takeIf { it.isSuccessfulPayload }
        val dataswitchResp = responses["/api/dialup/mobile-dataswitch"]?.takeIf { it.isSuccessfulPayload }
        val profilesResp = responses["/api/dialup/profiles"]?.takeIf { it.isSuccessfulPayload }

        if (statusResp == null && plmnResp == null && modeResp == null && netResp == null && convergedResp == null) {
            return MobileNetworkInfo(
                available = false,
                unavailableReason = if (!isAuthenticated) {
                    "Выполните вход для получения данных мобильной сети"
                } else {
                    "Интерфейсы мобильной сети не вернули данных"
                }
            )
        }

        val mon = parseMonitoringStatus(responses)
        val statusMap = HuaweiPayloadParser.parseFlatFields(statusResp?.body)
        val plmnMap = HuaweiPayloadParser.parseFlatFields(plmnResp?.body)
        val modeMap = HuaweiPayloadParser.parseFlatFields(modeResp?.body)
        val netMap = HuaweiPayloadParser.parseFlatFields(netResp?.body)
        val convMap = HuaweiPayloadParser.parseFlatFields(convergedResp?.body)
        val pinMap = HuaweiPayloadParser.parseFlatFields(pinResp?.body)
        val simlockMap = HuaweiPayloadParser.parseFlatFields(simlockResp?.body)
        val dialupMap = HuaweiPayloadParser.parseFlatFields(dialupResp?.body)
        val dataswitchMap = HuaweiPayloadParser.parseFlatFields(dataswitchResp?.body)
        val profilesMapList = if (profilesResp != null) HuaweiPayloadParser.parseXmlRepeatedBlocks(profilesResp.body, "Profile") else emptyList()

        val connCode = mon.connectionStatusCode ?: convMap["ConnectionStatus"]
        val connectionStatusText = mapConnectionStatus(connCode)
        val internetConnected = when (connCode) {
            "901" -> true
            "902", "903" -> false
            else -> null
        }

        val operatorName = plmnMap["FullName"]?.takeIf { it.isNotBlank() }
            ?: plmnMap["ShortName"]?.takeIf { it.isNotBlank() }
        val numeric = plmnMap["Numeric"]?.trim()?.takeIf { it.length >= 5 && it.all(Char::isDigit) }
        val mcc = numeric?.substring(0, 3)
        val mnc = numeric?.substring(3)

        val netTypeCode = mon.currentNetworkTypeEx?.takeIf { it.isNotBlank() && it != "0" }
            ?: mon.currentNetworkType?.takeIf { it.isNotBlank() }
            ?: netMap["NetworkType"]?.takeIf { it.isNotBlank() }
        val networkTypeText = netTypeCode?.let(::mapNetworkType)

        // Values have context. In /api/monitoring/status 0 means "no SIM", while 4 means
        // "PIN required". In /api/pin/status 255 means "no SIM". A value from one answer is
        // never treated as absence inside another answer, and an unknown value is not absence.
        val monSim = mon.simStatus?.trim()
        val pinSimState = pinMap["SimState"]?.trim()
        val convSimState = convMap["SimState"]?.trim()
        val pinSaysAbsent = pinSimState == "255" && monSim.isNullOrBlank() && convSimState.isNullOrBlank()
        val simCode = monSim ?: convSimState ?: pinSimState
        val simText = when {
            monSim == "0" || convSimState == "0" -> "SIM-карта не установлена"
            pinSaysAbsent -> "SIM-карта не установлена"
            monSim == "4" -> "Требуется PIN-код"
            monSim == "5" -> "Требуется PUK-код"
            monSim == "1" -> "SIM-карта установлена"
            else -> simCode?.let(::mapSimStatus)
        }

        val simLockCode = mon.simlockStatus ?: simlockMap["SimLockEnable"] ?: simlockMap["simlockStatus"]
        val simLockText = when (simLockCode?.trim()) {
            "0" -> "Разблокирована"
            "1" -> "Заблокирована (SIM-lock)"
            null -> null
            else -> "Код: $simLockCode"
        }

        val pinText = pinMap["SimState"]?.let { mapPinState(it, pinMap["PinOptState"], pinMap["SimPinTimes"]) }

        val roamingCode = mon.roamingStatus ?: dialupMap["RoamAutoConnectEnable"]
        val roamingText = when (roamingCode) {
            "0" -> "Домашняя сеть"
            "1" -> "Роуминг"
            else -> null
        }

        val plmnStateCode = plmnMap["State"]
        val registrationText = when {
            simText == "SIM-карта не установлена" || statusMap["ServiceStatus"] == "1" ->
                "Нет SIM-карты / только экстренные"
            plmnStateCode == "0" && (statusMap["ServiceStatus"] == "2" || connCode == "901" || !operatorName.isNullOrBlank() || mcc != null) ->
                "Зарегистрирован в сети"
            plmnStateCode == "1" -> "Доступна / поиск сети"
            connCode == "901" -> "Подключён к сети оператора"
            statusMap["ServiceStatus"] == "2" -> "В сети (сервис активен)"
            statusMap["ServiceStatus"] == "0" -> "Нет сервиса"
            else -> null
        }

        val mobileDataSwitch = when (dataswitchMap["dataswitch"] ?: dataswitchMap["DataSwitch"]) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
        }
        val apnProfiles = profilesMapList.mapNotNull { it["Name"] ?: it["ProfileName"] ?: it["Apn"] }.filter { it.isNotBlank() }
        val accessList = (modeMap["AccessList"] ?: modeMap["accessList"] ?: netMap["AccessList"] ?: netMap["accessList"])
            ?.split(Regex("[,\\s]+"))
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()

        val networkModeText = (modeMap["NetworkMode"] ?: netMap["NetworkMode"])?.let(::mapNetworkMode)
        val signalBars = mon.signalIcon
        val maxBars = mon.maxSignal ?: if (signalBars != null) 5 else null

        val serviceDomainText = when (mon.currentServiceDomain) {
            "0" -> "Нет сервиса"
            "1" -> "Только CS"
            "2" -> "Только PS"
            "3" -> "CS + PS"
            "4" -> "CS поиск"
            null -> null
            else -> mon.currentServiceDomain
        }

        val sysModeText = when (mon.currentSysmode) {
            "0" -> "Нет сервиса"
            "2" -> "CDMA"
            "3" -> "GSM/GPRS"
            "4" -> "HDR"
            "5" -> "WCDMA"
            "7" -> "LTE"
            "8" -> "NR (5G)"
            null -> null
            else -> "Sysmode ${mon.currentSysmode}"
        }

        val sources = listOfNotNull(
            statusResp?.let { "/api/monitoring/status" },
            plmnResp?.let { "/api/net/current-plmn" },
            modeResp?.let { "/api/net/net-mode" },
            netResp?.let { "/api/net/network" },
            convergedResp?.let { "/api/monitoring/converged-status" },
            pinResp?.let { "/api/pin/status" },
            simlockResp?.let { "/api/pin/simlock" }
        )

        return MobileNetworkInfo(
            available = true,
            connectionStatus = connectionStatusText,
            internetConnected = internetConnected,
            operatorName = operatorName,
            mcc = mcc,
            mnc = mnc,
            networkType = networkTypeText,
            registrationState = registrationText,
            serviceDomain = serviceDomainText,
            sysMode = sysModeText,
            simStatus = simText,
            simLockStatus = simLockText,
            pinStatus = pinText,
            roamingStatus = roamingText,
            flyMode = mon.flyMode,
            networkMode = networkModeText,
            wanIpAddress = mon.wanIpAddress,
            wanIpv6Address = mon.wanIpv6Address,
            defaultGateway = mon.defaultGateway,
            primaryDns = mon.primaryDns,
            secondaryDns = mon.secondaryDns,
            dnsServers = mon.dnsServers,
            wanAccessType = mon.wanAccessType,
            signalBars = signalBars,
            maxSignalBars = maxBars,
            signalStrengthRaw = mon.signalStrength,
            uptimeSeconds = mon.uptimeSeconds,
            batteryPercent = mon.batteryPercent,
            batteryLevel = mon.batteryLevel,
            batteryStatusText = mon.batteryStatusText,
            sourceNotes = sources,
            wifiConnectionStatus = mon.wifiConnectionStatus,
            mobileDataSwitch = mobileDataSwitch,
            apnProfiles = apnProfiles,
            accessList = accessList
        )
    }

    fun parseRadioSignalInfo(
        responses: Map<String, HiLinkHttpResponse>,
        isAuthenticated: Boolean
    ): RadioSignalInfo {
        val signalResp = responses["/api/device/signal"]?.takeIf { it.isSuccessfulPayload }
        val paraResp = responses["/api/net/signal-para"]?.takeIf { it.isSuccessfulPayload }
        val statusResp = responses["/api/monitoring/status"]?.takeIf { it.isSuccessfulPayload }
        val statusMap = HuaweiPayloadParser.parseFlatFields(statusResp?.body)

        if (signalResp == null && paraResp == null) {
            // E5576-322 exposes radio quality only through /api/monitoring/status
            // (SignalIcon/SignalStrength/maxSignal). Show it instead of "unsupported".
            val fallbackBars = (statusMap["SignalIcon"] ?: statusMap["signalIcon"])?.toIntOrNull()
            val fallbackMax = (statusMap["maxsignal"] ?: statusMap["maxSignal"])?.toIntOrNull() ?: 5
            val fallbackStrength = (statusMap["SignalStrength"] ?: statusMap["signalStrength"])
                ?.takeIf { it.isNotBlank() }
            if (fallbackBars != null || fallbackStrength != null) {
                val mode = (statusMap["CurrentNetworkType"] ?: statusMap["currentNetworkType"])
                    ?.takeIf { it.isNotBlank() }
                return RadioSignalInfo(
                    available = true,
                    signalLevelText = fallbackBars?.let { "$it / $fallbackMax" },
                    mode = mode
                )
            }
            return RadioSignalInfo(
                available = false,
                unavailableReason = if (!isAuthenticated) {
                    "Требуется вход администратора для проверки радиопараметров"
                } else {
                    "Прошивка не отдаёт RSRP/RSRQ/SINR: /api/device/signal и /api/net/signal-para " +
                        "не подтверждены для E5576-322, а /api/monitoring/status не вернул SignalIcon"
                }
            )
        }

        val sigMap = HuaweiPayloadParser.parseFlatFields(signalResp?.body)
        val paraMap = HuaweiPayloadParser.parseFlatFields(paraResp?.body)
        val merged = paraMap + sigMap

        val rssiRaw = merged["rssi"]?.takeIf { it.isNotBlank() }
        val rsrpRaw = merged["rsrp"]?.takeIf { it.isNotBlank() }
        val rsrqRaw = merged["rsrq"]?.takeIf { it.isNotBlank() }
        val sinrRaw = merged["sinr"]?.takeIf { it.isNotBlank() }

        val rssiDbm = parseNumericInt(rssiRaw)
        val rsrpDbm = parseNumericInt(rsrpRaw)
        val rsrqDb = parseNumericDouble(rsrqRaw)
        val sinrDb = parseNumericDouble(sinrRaw)

        val signalBars = (statusMap["SignalIcon"] ?: statusMap["signalIcon"])?.toIntOrNull()
        val maxBars = (statusMap["maxsignal"] ?: statusMap["maxSignal"])?.toIntOrNull() ?: 5
        val signalLevelText = when {
            signalBars != null -> "$signalBars / $maxBars"
            rsrpDbm != null -> classifyRsrpQuality(rsrpDbm)
            else -> null
        }

        val bandRaw = merged["band"]?.takeIf { it.isNotBlank() }
        val lteBand = bandRaw?.let { if (it.startsWith("B", ignoreCase = true)) it.uppercase() else "Band $it" }

        val earfcn = merged["earfcn"]?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(
                merged["dl_earfcn"]?.takeIf { it.isNotBlank() }?.let { "DL:$it" },
                merged["ul_earfcn"]?.takeIf { it.isNotBlank() }?.let { "UL:$it" }
            ).takeIf { it.isNotEmpty() }?.joinToString(" / ")

        val dlFreq = merged["dlfrequency"]?.takeIf { it.isNotBlank() }
        val ulFreq = merged["ulfrequency"]?.takeIf { it.isNotBlank() }
        val freqInfo = listOfNotNull(
            dlFreq?.let { "DL $it" },
            ulFreq?.let { "UL $it" }
        ).takeIf { it.isNotEmpty() }?.joinToString(" • ")

        val bandwidth = listOfNotNull(
            merged["dlbandwidth"]?.takeIf { it.isNotBlank() }?.let { "DL $it" },
            merged["ulbandwidth"]?.takeIf { it.isNotBlank() }?.let { "UL $it" }
        ).takeIf { it.isNotEmpty() }?.joinToString(" / ")

        val plmnMap = HuaweiPayloadParser.parseFlatFields(responses["/api/net/current-plmn"]?.takeIf { it.isSuccessfulPayload }?.body)
        val tacValue = merged.entries.firstOrNull { it.key.equals("tac", ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }
            ?: plmnMap.entries.firstOrNull { it.key.equals("tac", ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }
        val lacValue = merged.entries.firstOrNull { it.key.equals("lac", ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }
            ?: plmnMap.entries.firstOrNull { it.key.equals("lac", ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }

        return RadioSignalInfo(
            available = true,
            rssiDbm = rssiDbm,
            rssiRaw = rssiRaw,
            rsrpDbm = rsrpDbm,
            rsrpRaw = rsrpRaw,
            rsrqDb = rsrqDb,
            rsrqRaw = rsrqRaw,
            sinrDb = sinrDb,
            sinrRaw = sinrRaw,
            signalLevelText = signalLevelText,
            lteBand = lteBand,
            channelNumber = merged["ch"]?.takeIf { it.isNotBlank() } ?: merged["arfcn"]?.takeIf { it.isNotBlank() },
            cellId = merged["cell_id"]?.takeIf { it.isNotBlank() },
            pci = merged["pci"]?.takeIf { it.isNotBlank() },
            tac = tacValue,
            lac = lacValue,
            earfcn = earfcn,
            frequencyInfo = freqInfo,
            bandwidth = bandwidth,
            mode = merged["mode"]?.takeIf { it.isNotBlank() }
        )
    }

    private fun parseNumericInt(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("-?\\d+").find(raw) ?: return null
        return match.value.toIntOrNull()
    }

    private fun parseNumericDouble(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("-?\\d+(?:\\.\\d+)?").find(raw) ?: return null
        return match.value.toDoubleOrNull()
    }

    private fun classifyRsrpQuality(rsrp: Int): String = when {
        rsrp >= -80 -> "Отличный ($rsrp дБм)"
        rsrp >= -90 -> "Хороший ($rsrp дБм)"
        rsrp >= -100 -> "Средний ($rsrp дБм)"
        else -> "Слабый ($rsrp дБм)"
    }

    private fun mapBatteryStatus(code: String?): String? = when (code?.trim()) {
        "0" -> "Разрядка (от батареи)"
        "1" -> "Зарядка"
        "2" -> "Без батареи (от сети)"
        "3" -> "Полный заряд"
        "-1" -> "Низкий заряд"
        null -> null
        else -> "Статус $code"
    }

    private fun mapPinState(simState: String, pinOpt: String?, pinTimes: String?): String {
        val base = when (simState.trim()) {
            "257", "1" -> "PIN не требуется (готов)"
            "260" -> "Требуется ввод PIN"
            "261" -> "Требуется PUK"
            "255" -> "SIM не обнаружена"
            else -> "Состояние PIN: $simState"
        }
        return if (!pinTimes.isNullOrBlank() && simState.trim() == "260") {
            "$base (попыток: $pinTimes)"
        } else {
            base
        }
    }

    private fun mapConnectionStatus(code: String?): String? = when (code?.trim()) {
        "900" -> "Подключение…"
        "901" -> "Подключено"
        "902" -> "Отключено"
        "903" -> "Отключение…"
        "2", "3", "5", "8", "20", "21", "23", "27", "28", "29", "30", "31", "32", "33", "65538", "65539", "65567", "65568", "131073", "131074", "131076", "131078" -> "Ошибка подключения ($code)"
        null -> null
        else -> "Код состояния: $code"
    }

    private fun mapSimStatus(code: String): String = when (code.trim()) {
        "1" -> "SIM-карта установлена"
        "0", "255" -> "Отсутствует"
        "2" -> "Недействительна"
        "3" -> "Роуминг ограничен"
        "4" -> "Требуется PIN-код"
        "5" -> "Требуется PUK-код"
        "240" -> "Только экстренные вызовы"
        else -> "Код SIM: $code"
    }

    private fun mapNetworkType(code: String): String = when (code.trim()) {
        "0" -> "Нет сети"
        "1" -> "2G (GSM)"
        "2" -> "2G (GPRS)"
        "3" -> "2G (EDGE)"
        "4" -> "3G (WCDMA)"
        "5" -> "3G (HSDPA)"
        "6" -> "3G (HSUPA)"
        "7" -> "3G (HSPA)"
        "8" -> "3G (TD-SCDMA)"
        "9" -> "3G (HSPA+)"
        "10" -> "EV-DO rev.0"
        "11" -> "EV-DO rev.A"
        "12" -> "EV-DO rev.B"
        "13" -> "1xRTT"
        "14" -> "UMB"
        "15" -> "1xEVDV"
        "16" -> "3xRTT"
        "17" -> "3G (HSPA+ 64QAM)"
        "18" -> "3G (HSPA+ MIMO)"
        "19", "101" -> "4G / LTE"
        "41" -> "3G (UMTS)"
        "44" -> "3G (HSPA)"
        "45" -> "3G (HSPA+)"
        "46" -> "3G (DC-HSPA+)"
        "64" -> "3G (HSPA+)"
        "65" -> "3G (DC-HSPA+)"
        "1011" -> "4G+ (LTE-A)"
        "111" -> "5G NR"
        else -> "Тип сети ($code)"
    }

    private fun mapNetworkMode(code: String): String = when (code.trim()) {
        "00" -> "Авто (4G/3G/2G)"
        "01" -> "Только 2G (GSM)"
        "02" -> "Только 3G (WCDMA)"
        "03" -> "Только 4G (LTE)"
        "0302" -> "4G / 3G"
        "030201" -> "Авто (4G/3G/2G)"
        "0201" -> "3G / 2G"
        else -> "Режим ($code)"
    }
}
