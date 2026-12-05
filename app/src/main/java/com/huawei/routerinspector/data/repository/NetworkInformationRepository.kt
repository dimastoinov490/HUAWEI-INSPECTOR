package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.RadioSignalInfo

class NetworkInformationRepository {

    fun parseMobileNetworkInfo(
        responses: Map<String, HiLinkHttpResponse>,
        isAuthenticated: Boolean
    ): MobileNetworkInfo {
        val statusResp = responses["/api/monitoring/status"]?.takeIf { it.isSuccessfulPayload }
        val plmnResp = responses["/api/net/current-plmn"]?.takeIf { it.isSuccessfulPayload }
        val modeResp = responses["/api/net/net-mode"]?.takeIf { it.isSuccessfulPayload }
        val convergedResp = responses["/api/monitoring/converged-status"]?.takeIf { it.isSuccessfulPayload }

        if (statusResp == null && plmnResp == null && modeResp == null && convergedResp == null) {
            return MobileNetworkInfo(
                available = false,
                unavailableReason = if (!isAuthenticated) {
                    "Выполните вход для получения данных мобильной сети"
                } else {
                    "Интерфейсы мобильной сети не вернули данных"
                }
            )
        }

        val statusMap = HuaweiPayloadParser.parseFlatFields(statusResp?.body)
        val plmnMap = HuaweiPayloadParser.parseFlatFields(plmnResp?.body)
        val modeMap = HuaweiPayloadParser.parseFlatFields(modeResp?.body)
        val convMap = HuaweiPayloadParser.parseFlatFields(convergedResp?.body)

        val connCode = statusMap["ConnectionStatus"] ?: convMap["ConnectionStatus"]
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

        val netTypeCode = statusMap["CurrentNetworkTypeEx"]?.takeIf { it.isNotBlank() && it != "0" }
            ?: statusMap["CurrentNetworkType"]?.takeIf { it.isNotBlank() }
        val networkTypeText = netTypeCode?.let(::mapNetworkType)

        val simCode = statusMap["SimStatus"] ?: convMap["SimState"]
        val simText = simCode?.let(::mapSimStatus)

        val roamingCode = statusMap["RoamingStatus"]
        val roamingText = when (roamingCode) {
            "0" -> "Домашняя сеть"
            "1" -> "Роуминг"
            else -> null
        }

        val plmnStateCode = plmnMap["State"]
        val registrationText = when {
            plmnStateCode == "0" -> "Зарегистрирован в сети"
            plmnStateCode == "1" -> "Доступна / поиск сети"
            connCode == "901" -> "Подключён к сети оператора"
            statusMap["ServiceStatus"] == "2" -> "В сети (сервис активен)"
            statusMap["ServiceStatus"] == "0" -> "Нет сервиса"
            else -> null
        }

        val networkModeText = modeMap["NetworkMode"]?.let(::mapNetworkMode)
        val signalBars = statusMap["SignalIcon"]?.toIntOrNull()
        val maxBars = statusMap["maxsignal"]?.toIntOrNull() ?: if (signalBars != null) 5 else null

        val sources = listOfNotNull(
            statusResp?.let { "/api/monitoring/status" },
            plmnResp?.let { "/api/net/current-plmn" },
            modeResp?.let { "/api/net/net-mode" },
            convergedResp?.let { "/api/monitoring/converged-status" }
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
            simStatus = simText,
            roamingStatus = roamingText,
            networkMode = networkModeText,
            signalBars = signalBars,
            maxSignalBars = maxBars,
            sourceNotes = sources
        )
    }

    fun parseRadioSignalInfo(
        responses: Map<String, HiLinkHttpResponse>,
        isAuthenticated: Boolean
    ): RadioSignalInfo {
        val signalResp = responses["/api/device/signal"]?.takeIf { it.isSuccessfulPayload }
        val paraResp = responses["/api/net/signal-para"]?.takeIf { it.isSuccessfulPayload }
        val statusResp = responses["/api/monitoring/status"]?.takeIf { it.isSuccessfulPayload }

        if (signalResp == null && paraResp == null) {
            return RadioSignalInfo(
                available = false,
                unavailableReason = if (!isAuthenticated) {
                    "Требуется вход администратора для чтения радиопараметров"
                } else {
                    "API радиосигнала не поддерживается или недоступен на этой прошивке"
                }
            )
        }

        val sigMap = HuaweiPayloadParser.parseFlatFields(signalResp?.body)
        val paraMap = HuaweiPayloadParser.parseFlatFields(paraResp?.body)
        val statusMap = HuaweiPayloadParser.parseFlatFields(statusResp?.body)
        val merged = paraMap + sigMap

        val rssiRaw = merged["rssi"]?.takeIf { it.isNotBlank() }
        val rsrpRaw = merged["rsrp"]?.takeIf { it.isNotBlank() }
        val rsrqRaw = merged["rsrq"]?.takeIf { it.isNotBlank() }
        val sinrRaw = merged["sinr"]?.takeIf { it.isNotBlank() }

        val rssiDbm = parseNumericInt(rssiRaw)
        val rsrpDbm = parseNumericInt(rsrpRaw)
        val rsrqDb = parseNumericDouble(rsrqRaw)
        val sinrDb = parseNumericDouble(sinrRaw)

        val signalBars = statusMap["SignalIcon"]?.toIntOrNull()
        val maxBars = statusMap["maxsignal"]?.toIntOrNull() ?: 5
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
        "1" -> "Готова"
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
