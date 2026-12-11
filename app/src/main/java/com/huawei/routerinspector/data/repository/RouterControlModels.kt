package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HuaweiXmlCodec

data class ApnProfileEntry(
    val id: String?,
    val name: String,
    val apn: String,
    val username: String?,
    val isActive: Boolean
)

data class PlmnOperatorEntry(
    val index: String?,
    val stateCode: String,
    val stateLabel: String,
    val fullName: String,
    val shortName: String,
    val numeric: String,
    val ratCode: String,
    val ratLabel: String
)

data class WifiRepeaterStatus(
    val connected: Boolean,
    val ssid: String?,
    val bssid: String?,
    val signalQuality: String?,
    val rawSummary: String?
)

data class WifiRepeaterNetwork(
    val ssid: String,
    val mac: String?,
    val securityMode: String?,
    val signalStrength: String?,
    val channel: String?,
    val isConnected: Boolean = false
)

data class TrafficLimitSettings(
    val startDay: Int = 1,
    val dataLimit: String = "0",
    val monthThresholdPercent: Int = 90,
    val turnOffDataOnLimit: Boolean = false
)

data class AutoRebootSettings(
    val enabled: Boolean = false,
    val time: String = "03:00",
    val intervalDays: Int = 1,
    val supported: Boolean = true
)

data class SmsMessageItem(
    val index: String,
    val phone: String,
    val content: String,
    val date: String,
    val unread: Boolean,
    val boxType: Int
)

data class SecurityAndDhcpState(
    val dhcpEnabled: Boolean? = null,
    val dhcpStartIp: String? = null,
    val dhcpEndIp: String? = null,
    val firewallEnabled: Boolean? = null,
    val dmzEnabled: Boolean? = null,
    val dmzIpAddress: String? = null,
    val upnpEnabled: Boolean? = null
)

data class NetworkToolResult(
    val toolName: String,
    val success: Boolean,
    val summary: String,
    val details: List<Pair<String, String>> = emptyList()
)

data class RouterActionResult(
    val success: Boolean,
    val message: String
)

data class WifiConfigDetails(
    val ssid: String? = null,
    val authMode: String? = null,
    val encryption: String? = null,
    val channel: String? = null,
    val wifiMode: String? = null,
    val hidden: Boolean? = null,
    val wpsEnabled: Boolean? = null
) {
    /**
     * Keeps known values from [fallback] when this response is partial. A missing field must not
     * erase the value that the router returned earlier.
     */
    fun merge(fallback: WifiConfigDetails?): WifiConfigDetails = WifiConfigDetails(
        ssid = ssid ?: fallback?.ssid,
        authMode = authMode ?: fallback?.authMode,
        encryption = encryption ?: fallback?.encryption,
        channel = channel ?: fallback?.channel,
        wifiMode = wifiMode ?: fallback?.wifiMode,
        hidden = hidden ?: fallback?.hidden,
        wpsEnabled = wpsEnabled ?: fallback?.wpsEnabled
    )
}

data class PinStatusInfo(
    val pinEnabled: Boolean? = null,
    val pinVerified: Boolean? = null,
    val simStatus: String? = null,
    val remainingAttempts: Int? = null,
    val pukRequired: Boolean = false,
    val message: String? = null
)

data class AdvancedNetworkEntry(
    val title: String,
    val supported: Boolean,
    val values: List<Pair<String, String>> = emptyList(),
    val message: String? = null
)

data class RouterControlState(
    val mobileDataEnabled: Boolean? = null,
    val networkModeCode: String? = null,
    // Direct counterparts of the archived web RouterControlState fields.
    val networkBandHex: String? = null,
    val lteBandHex: String? = null,
    val networkModeList: List<Pair<String, String>> = emptyList(),
    val connectModeAuto: Boolean? = null,
    val connectModeIdleMinutes: Int? = null,
    val guestWifiEnabled: Boolean? = null,
    val guestWifiDurationHours: Int? = null,
    val wifiPrimaryHidden: Boolean? = null,
    val wifiConfig: WifiConfigDetails? = null,
    val wpsEnabled: Boolean? = null,
    val pinStatus: PinStatusInfo? = null,
    val apnRetry: String? = null,
    val advancedNetwork: List<AdvancedNetworkEntry> = emptyList(),
    val updateCheckMessage: String? = null,
    val apnProfiles: List<ApnProfileEntry> = emptyList(),
    val apnFetchMessage: String? = null,
    val plmnList: List<PlmnOperatorEntry> = emptyList(),
    val plmnMessage: String? = null,
    val isSearchingPlmn: Boolean = false,
    val macFilterModeCode: String? = null,
    val macFilterMode: String? = null,
    val macFilterEntries: List<String> = emptyList(),
    val macFilterFetchMessage: String? = null,
    val repeaterStatus: WifiRepeaterStatus? = null,
    val repeaterSavedProfiles: List<WifiRepeaterNetwork> = emptyList(),
    val repeaterScanResults: List<WifiRepeaterNetwork> = emptyList(),
    val repeaterMessage: String? = null,
    val isScanningRepeater: Boolean = false,
    val trafficSettings: TrafficLimitSettings? = null,
    val autoReboot: AutoRebootSettings? = null,
    val smsMessages: List<SmsMessageItem> = emptyList(),
    val smsFetchMessage: String? = null,
    val isLoadingSms: Boolean = false,
    val securityAndDhcp: SecurityAndDhcpState = SecurityAndDhcpState(),
    val pingResult: NetworkToolResult? = null,
    val tracerouteResult: NetworkToolResult? = null,
    val oneKeyDiagResult: NetworkToolResult? = null,
    val isRunningTool: Boolean = false,
    val isBusy: Boolean = false,

    // Hidden / engineering features
    val lteBandMask: String? = null,
    val lteBandOptions: List<String> = emptyList(),
    val cellInfo: List<Pair<String, String>> = emptyList(),
    val cspsState: String? = null,
    val connectMode: String? = null,
    val idleTimeout: String? = null,
    val wanPath: String? = null,
    val simLockStatus: String? = null,
    val simLockAttempts: Int? = null,
    val handoverEnabled: Boolean? = null,
    val handoverPriority: String? = null,
    val wpsApPin: String? = null,
    val natType: String? = null,
    val sipAlgEnabled: Boolean? = null,
    val upnpPorts: String? = null,
    val whiteLanIpFilter: String? = null,
    val httpsRemoteEnabled: Boolean? = null,
    val developerModeStatus: String? = null,
    val developerModeContent: String? = null,
    val factoryMac: String? = null,
    val deviceCapacity: String? = null,
    val adminLoginHistory: List<String> = emptyList(),
    val ledEnabled: Boolean? = null,
    val systemLog: String? = null
)

object HiLinkControlXmlBuilders {

    fun buildSetActiveApnXml(profileId: String): String = HuaweiXmlCodec.buildRequestXml(
        linkedMapOf(
            "SetDefault" to profileId,
            "Delete" to "0",
            "Modify" to "0",
            "CurrentProfile" to profileId
        )
    )

    fun buildRegisterPlmnXml(modeManual: Boolean, numeric: String?, rat: String?): String =
        HuaweiXmlCodec.buildRequestXml(
            linkedMapOf(
                "Mode" to if (modeManual) "1" else "0",
                "Plmn" to if (modeManual) numeric.orEmpty().trim() else "",
                "Rat" to if (modeManual) rat.orEmpty().trim().ifEmpty { "7" } else ""
            )
        )

    fun buildMultiBasicSettingsXml(ssids: List<Map<String, String>>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><request><Ssids>")
        ssids.forEach { block ->
            append("<Ssid>")
            block.forEach { (k, v) ->
                if (k.isNotBlank()) {
                    // Match the web builder's sanitizeTagName before interpolating router fields.
                    val safeTag = k.filter {
                        it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' ||
                            it == '_' || it == '-' || it == ':'
                    }
                    require(safeTag.isNotEmpty()) { "Invalid XML tag name" }
                    append("<$safeTag>${HuaweiXmlCodec.escapeXml(v)}</$safeTag>")
                }
            }
            append("</Ssid>")
        }
        append("</Ssids><WifiRestart>1</WifiRestart></request>")
    }

    fun buildGuestTimeSettingXml(durationHours: Int, existingFields: Map<String, String> = emptyMap()): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            when {
                containsKey("WifiGuestTime") -> put("WifiGuestTime", durationHours.toString())
                containsKey("guesttime") -> put("guesttime", durationHours.toString())
                else -> put("Duration", durationHours.toString())
            }
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildRepeaterConnectXml(
        ssid: String,
        mac: String?,
        securityMode: String?,
        password: String?
    ): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><request><AP>")
        append("<WifiSsid>${HuaweiXmlCodec.escapeXml(ssid)}</WifiSsid>")
        if (!mac.isNullOrBlank()) {
            append("<WifiMac>${HuaweiXmlCodec.escapeXml(mac.trim())}</WifiMac>")
        }
        val auth = securityMode?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (password.isNullOrEmpty()) "NONE" else "WPA2PSK"
        append("<WifiAuthmode>${HuaweiXmlCodec.escapeXml(auth)}</WifiAuthmode>")
        if (!password.isNullOrEmpty()) {
            append("<WifiWpapsk>${HuaweiXmlCodec.escapeXml(password)}</WifiWpapsk>")
        }
        append("<WifiStatus>1</WifiStatus>")
        append("</AP></request>")
    }

    fun buildMacFilterExXml(modeCode: String, macList: List<String>): String = buildString {
        val cleanMacs = macList.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct().take(16)
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><request><Ssids><Ssid>")
        append("<Index>0</Index>")
        append("<WifiMacFilterStatus>${HuaweiXmlCodec.escapeXml(modeCode)}</WifiMacFilterStatus>")
        cleanMacs.forEachIndexed { idx, mac ->
            append("<WifiMacFilterMac$idx>${HuaweiXmlCodec.escapeXml(mac)}</WifiMacFilterMac$idx>")
        }
        append("</Ssid></Ssids></request>")
    }

    fun buildTrafficStartDateXml(
        startDay: Int,
        dataLimit: String,
        monthThresholdPercent: Int,
        turnOffDataOnLimit: Boolean
    ): String = HuaweiXmlCodec.buildRequestXml(
        linkedMapOf(
            "StartDay" to startDay.coerceIn(1, 31).toString(),
            "DataLimit" to dataLimit.trim().ifEmpty { "0" },
            "MonthThreshold" to monthThresholdPercent.coerceIn(1, 100).toString(),
            "turnoffdataswitch" to if (turnOffDataOnLimit) "1" else "0"
        )
    )

    fun buildDeviceControlXml(controlCode: Int): String = HuaweiXmlCodec.buildRequestXml(
        linkedMapOf("Control" to controlCode.toString())
    )

    fun buildTimeRebootXml(
        enabled: Boolean,
        time: String,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            val flag = if (enabled) "1" else "0"
            if (containsKey("Enable")) put("Enable", flag) else put("TimeRebootSwitch", flag)
            if (containsKey("Time")) put("Time", time) else put("RestartTime", time)
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildTimeRebootXml(
        enabled: Boolean,
        time: String,
        intervalDays: Int,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            val flag = if (enabled) "1" else "0"
            if (containsKey("Enable")) put("Enable", flag) else put("TimeRebootSwitch", flag)
            if (containsKey("Time")) put("Time", time) else put("RestartTime", time)
            if (containsKey("Interval")) put("Interval", intervalDays.toString())
            else if (containsKey("Days")) put("Days", intervalDays.toString())
            else put("Interval", intervalDays.toString())
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildTimeRebootXml(
        enabled: Boolean,
        intervalDays: Int,
        time: String,
        existingFields: Map<String, String> = emptyMap()
    ): String = buildTimeRebootXml(enabled, time, intervalDays, existingFields)

    fun buildSmsListXml(boxType: Int, pageIndex: Int = 1, readCount: Int = 20): String =
        HuaweiXmlCodec.buildRequestXml(
            linkedMapOf(
                "PageIndex" to pageIndex.toString(),
                "ReadCount" to readCount.toString(),
                "BoxType" to boxType.toString(),
                "SortType" to "0",
                "Ascending" to "0",
                "UnreadPreferred" to "0"
            )
        )

    fun buildMarkSmsReadXml(index: String): String = HuaweiXmlCodec.buildRequestXml(
        linkedMapOf("Index" to index.trim())
    )

    fun buildDeleteSmsXml(index: String): String = HuaweiXmlCodec.buildRequestXml(
        linkedMapOf("Index" to index.trim())
    )

    fun buildSendSmsXml(phone: String, content: String, dateFormatted: String): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><request>")
        append("<Index>-1</Index>")
        append("<Phones><Phone>${HuaweiXmlCodec.escapeXml(phone.trim())}</Phone></Phones>")
        append("<Sca></Sca>")
        append("<Content>${HuaweiXmlCodec.escapeXml(content)}</Content>")
        append("<Length>${content.length}</Length>")
        append("<Reserved>1</Reserved>")
        append("<Date>${HuaweiXmlCodec.escapeXml(dateFormatted)}</Date>")
        append("</request>")
    }

    fun buildPingXml(host: String, count: Int = 4, timeoutMs: Int = 4000, packetSize: Int = 56): String =
        HuaweiXmlCodec.buildRequestXml(
            linkedMapOf(
                "Host" to host.trim(),
                "Timeout" to timeoutMs.toString(),
                "PacketSize" to packetSize.toString(),
                "Count" to count.toString()
            )
        )

    fun buildTracerouteXml(host: String, maxHops: Int = 30, timeoutMs: Int = 4000): String =
        HuaweiXmlCodec.buildRequestXml(
            linkedMapOf(
                "Host" to host.trim(),
                "MaxHopCount" to maxHops.toString(),
                "Timeout" to timeoutMs.toString()
            )
        )

    fun buildDhcpSettingsXml(enabled: Boolean, existingFields: Map<String, String> = emptyMap()): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            put("DhcpStatus", if (enabled) "1" else "0")
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildFirewallSwitchXml(enabled: Boolean, existingFields: Map<String, String> = emptyMap()): String {
        val flag = if (enabled) "1" else "0"
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            when {
                containsKey("firewall_enable") -> put("firewall_enable", flag)
                else -> put("FirewallMainSwitch", flag)
            }
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildDmzXml(enabled: Boolean, ipAddress: String, existingFields: Map<String, String> = emptyMap()): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            put("DmzStatus", if (enabled) "1" else "0")
            put("DmzIPAddress", ipAddress.trim())
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildUpnpXml(enabled: Boolean, existingFields: Map<String, String> = emptyMap()): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            put("UpnpStatus", if (enabled) "1" else "0")
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildWifiSecuritySettingsXml(
        channel: String,
        wifiMode: String,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            put("WifiChannel", channel.trim().ifEmpty { "0" })
            put("WifiMode", wifiMode.trim().ifEmpty { "802.11b/g/n" })
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildWpsSwitchXml(enabled: Boolean, existingFields: Map<String, String> = emptyMap()): String {
        val flag = if (enabled) "1" else "0"
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            if (containsKey("WPSEnable")) put("WPSEnable", flag) else put("WpsEnable", flag)
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildAdminPasswordXml(currentPassword: String, newPassword: String): String =
        HuaweiXmlCodec.buildRequestXml(
            linkedMapOf(
                "CurrentPassword" to currentPassword,
                "NewPassword" to newPassword
            )
        )

    fun buildPinOperateXml(
        operateType: Int,
        currentPin: String?,
        newPin: String?,
        puk: String?
    ): String = HuaweiXmlCodec.buildRequestXml(
        linkedMapOf(
            "OperateType" to operateType.toString(),
            "CurrentPin" to currentPin.orEmpty().trim(),
            "NewPin" to newPin.orEmpty().trim(),
            "Puk" to puk.orEmpty().trim()
        )
    )

    fun buildNetModeXml(fields: Map<String, String>): String =
        HuaweiXmlCodec.buildRequestXml(fields)

    fun buildNetModeXml(networkMode: String, networkBand: String?, lteBand: String = "7fffffffffffffff"): String =
        HuaweiXmlCodec.buildRequestXml(
            linkedMapOf(
                "NetworkMode" to networkMode,
                "NetworkBand" to (networkBand?.trim()?.takeIf { it.isNotEmpty() } ?: "3FFFFFFF"),
                "LTEBand" to lteBand
            )
        )

    fun buildConnectModeXml(
        autoConnect: Boolean,
        idleTimeoutMinutes: Int?,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            val flag = if (autoConnect) "1" else "0"
            if (containsKey("ConnectMode") && !containsKey("AutoConnect")) put("ConnectMode", flag)
            else put("AutoConnect", flag)
            if (idleTimeoutMinutes != null) {
                if (containsKey("IdleTimeout") && !containsKey("IdleTime")) put("IdleTimeout", idleTimeoutMinutes.toString())
                else put("IdleTime", idleTimeoutMinutes.toString())
            }
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildHandoverSettingXml(
        enabled: Boolean,
        priority: String?,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            put("HandoverEnable", if (enabled) "1" else "0")
            if (!priority.isNullOrBlank()) put("Priority", priority.trim())
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildWpsApPinXml(
        pin: String,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            put("WpsApPin", pin.trim())
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildNatXml(
        natType: String,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            if (containsKey("NATType") && !containsKey("NatType")) put("NATType", natType.trim())
            else put("NatType", natType.trim())
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildSipXml(
        enabled: Boolean,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            val flag = if (enabled) "1" else "0"
            if (containsKey("SipAlg") && !containsKey("SipAlgEnable")) put("SipAlg", flag)
            else put("SipAlgEnable", flag)
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildWhiteLanIpFilterXml(
        enabled: Boolean,
        ipAddresses: List<String>,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            put("Enable", if (enabled) "1" else "0")
            ipAddresses.forEachIndexed { idx, ip ->
                put("Ip$idx", ip.trim())
            }
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildHttpsRemoteXml(
        enabled: Boolean,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            val flag = if (enabled) "1" else "0"
            if (containsKey("RemoteHttps") && !containsKey("HttpsRemoteEnable")) put("RemoteHttps", flag)
            else put("HttpsRemoteEnable", flag)
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }

    fun buildLedXml(
        enabled: Boolean,
        existingFields: Map<String, String> = emptyMap()
    ): String {
        val fields = linkedMapOf<String, String>().apply {
            putAll(existingFields)
            val flag = if (enabled) "1" else "0"
            if (containsKey("LedStatus") && !containsKey("LedEnable")) put("LedStatus", flag)
            else put("LedEnable", flag)
        }
        return HuaweiXmlCodec.buildRequestXml(fields)
    }
}

// Back-compat alias for the previous builder signature used by repository code.
fun buildTimeRebootXmlCompat(enabled: Boolean, time: String, existingFields: Map<String, String> = emptyMap()): String =
    HiLinkControlXmlBuilders.buildTimeRebootXml(enabled, time, existingFields)
