package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser

internal object HiLinkControlParsers {

    fun calculateLteBandMask(bands: Collection<String>): String = LteBandMask.calculate(bands)
    fun calculateLteBandMask(vararg bands: String): String = LteBandMask.calculate(bands.toList())
    fun lteBandMask(bands: Collection<String>): String = LteBandMask.calculate(bands)
    fun lteBandMask(vararg bands: String): String = LteBandMask.calculate(bands.toList())

    fun parseFlag(value: String?): Boolean? = when (value?.trim()?.lowercase()) {
        "1", "true", "on", "yes" -> true
        "0", "false", "off", "no" -> false
        else -> null
    }

    fun isWriteOk(resp: HiLinkHttpResponse): Boolean {
        if (!resp.reachable || resp.statusCode !in 200..299 || resp.apiError != null) return false
        val body = resp.body?.trim().orEmpty()
        return body.isEmpty() || body.contains("OK", ignoreCase = true)
    }

    fun evaluateWriteResponse(resp: HiLinkHttpResponse, successMsg: String): RouterActionResult {
        if (!resp.reachable) {
            return RouterActionResult(false, resp.errorMessage ?: "Роутер недоступен")
        }
        if (resp.apiError != null) {
            // Codes are read in context. 100003 can mean "no rights" or "this method is not
            // accepted here", and 125003 can mean a stale CSRF token or a session error. The
            // text says both options instead of declaring one meaning.
            val contextNote = when (resp.apiError.code) {
                "100003" -> ". Код 100003: нет прав или прошивка не принимает этот метод записи"
                "125003" -> ". Код 125003: устаревший CSRF-токен или сессия; повторите после входа"
                else -> ""
            }
            val detail = resp.apiError.userMessage + contextNote
            val codeSuffix = resp.apiError.code.takeIf { it.isNotBlank() }?.let { " (код $it)" }.orEmpty()
            return RouterActionResult(false, "$detail$codeSuffix")
        }
        if (resp.statusCode in 300..399) {
            return RouterActionResult(
                false,
                resp.redirectDiagnosis ?: "Сессия истекла (HTTP ${resp.statusCode})"
            )
        }
        if (resp.statusCode !in 200..299) {
            return RouterActionResult(false, "Роутер отклонил запрос (HTTP ${resp.statusCode ?: "—"})")
        }
        val parsedErr = HuaweiPayloadParser.extractApiError(resp.body)
        if (parsedErr != null) {
            return RouterActionResult(false, "${parsedErr.userMessage} (код ${parsedErr.code})")
        }
        return RouterActionResult(true, successMsg)
    }

    private fun firstNonEmpty(fields: Map<String, String>, vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key -> fields[key]?.takeIf { it.isNotEmpty() } }

    fun parsePlmnList(body: String?): List<PlmnOperatorEntry> {
        val blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "Network")
            .ifEmpty { HuaweiPayloadParser.parseJsonObjectArray(body, listOf("Networks", "Network", "networks")) }
        return blocks.mapNotNull { m ->
            val numeric = m["Numeric"]?.trim().orEmpty()
            val fullName = m["FullName"]?.trim().orEmpty()
            val shortName = m["ShortName"]?.trim().orEmpty()
            if (numeric.isEmpty() && fullName.isEmpty() && shortName.isEmpty()) return@mapNotNull null
            val stateCode = m["State"]?.trim().orEmpty()
            val stateLabel = when (stateCode) {
                "1" -> "Доступен"
                "2" -> "Текущий"
                "3" -> "Запрещён"
                else -> "Неизвестно"
            }
            val ratCode = m["Rat"]?.trim().orEmpty()
            val ratLabel = when (ratCode) {
                "0" -> "2G (GSM)"
                "2" -> "3G (UMTS)"
                "7" -> "4G (LTE)"
                else -> ratCode.ifEmpty { "Авто" }
            }
            PlmnOperatorEntry(
                index = m["Index"]?.trim()?.takeIf { it.isNotEmpty() },
                stateCode = stateCode,
                stateLabel = stateLabel,
                fullName = fullName.ifEmpty { shortName.ifEmpty { numeric } },
                shortName = shortName.ifEmpty { fullName.ifEmpty { numeric } },
                numeric = numeric,
                ratCode = ratCode,
                ratLabel = ratLabel
            )
        }
    }

    fun parseWifiNetworks(body: String?): List<WifiRepeaterNetwork> {
        val blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "AP")
            .ifEmpty { HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "WifiProfile") }
            .ifEmpty { HuaweiPayloadParser.parseJsonObjectArray(body, listOf("APs", "AP", "Profiles")) }
        return blocks.mapNotNull { m ->
            // JavaScript's || falls through on an empty string; keep the same alias order.
            val ssid = firstNonEmpty(m, "WifiSsid", "Ssid", "SSID")?.trim().orEmpty()
            if (ssid.isEmpty()) return@mapNotNull null
            WifiRepeaterNetwork(
                ssid = ssid,
                mac = firstNonEmpty(m, "WifiMac", "Bssid", "Mac")?.trim()?.takeIf { it.isNotEmpty() },
                securityMode = firstNonEmpty(m, "WifiAuthmode", "SecurityMode", "AuthMode")?.trim()?.takeIf { it.isNotEmpty() },
                signalStrength = firstNonEmpty(m, "SignalStrength", "Signal", "Rssi", "RSSI")?.trim()?.takeIf { it.isNotEmpty() },
                channel = firstNonEmpty(m, "WifiChannel", "Channel")?.trim()?.takeIf { it.isNotEmpty() },
                isConnected = parseFlag(firstNonEmpty(m, "WifiStatus", "Status")) == true
            )
        }
    }

    fun parseSmsMessages(body: String?, boxType: Int): List<SmsMessageItem> {
        val blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "Message")
            .ifEmpty { HuaweiPayloadParser.parseJsonObjectArray(body, listOf("Messages", "Message")) }
        return blocks.mapNotNull { m ->
            val index = m["Index"]?.trim().orEmpty()
            if (index.isEmpty()) return@mapNotNull null
            SmsMessageItem(
                index = index,
                phone = m["Phone"]?.trim().orEmpty().ifEmpty { "Неизвестно" },
                content = m["Content"]?.trim().orEmpty(),
                date = m["Date"]?.trim().orEmpty(),
                unread = m["Smstat"]?.trim() == "0",
                boxType = m["BoxType"]?.let { raw ->
                    if (raw.trim().isEmpty()) 0 else raw.trim().toDoubleOrNull()?.toInt() ?: boxType
                } ?: boxType
            )
        }
    }

    fun parseMacFilterModeLabel(modeCode: String?): String = when (modeCode?.trim()) {
        "0" -> "Отключён"
        "1" -> "Белый список (разрешить)"
        "2" -> "Чёрный список (заблокировать)"
        null -> "Не определено"
        else -> "Режим $modeCode"
    }

    fun extractMacAddresses(body: String?, flat: Map<String, String>): List<String> {
        val fromFlat = flat.entries
            .filter { (k, v) -> k.contains("Mac", ignoreCase = true) && v.contains(":") }
            .map { it.value.trim().uppercase() }
        val hostBlocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, "Host")
            .mapNotNull { it["MacAddress"]?.trim()?.uppercase()?.takeIf { m -> m.contains(":") } }
        return (fromFlat + hostBlocks).distinct()
    }
}
