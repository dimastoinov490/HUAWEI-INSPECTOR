package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.hilink.HuaweiXmlCodec
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RouterControlRepository(
    private val client: HuaweiHiLinkClient
) {

    companion object {
        fun calculateLteBandMask(bands: Collection<String>): String = LteBandMask.calculate(bands)
        fun calculateLteBandMask(vararg bands: String): String = LteBandMask.calculate(bands.toList())
        fun lteBandMask(bands: Collection<String>): String = LteBandMask.calculate(bands)
        fun lteBandMask(vararg bands: String): String = LteBandMask.calculate(bands.toList())
    }

    suspend fun refreshControlState(
        baseUrl: String,
        isAuthenticated: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterControlState {
        if (!isAuthenticated) return RouterControlState()

        // The web implementation refreshes these independent endpoints together with Promise.all.
        // Keep the same bounded concurrency shape on Android to avoid a long serial startup refresh.
        val (refreshFields, multiResp, secState) = coroutineScope {
            val mapFields = async {
                listOf(
                    async { safeFlatGet(baseUrl, "/api/dialup/mobile-dataswitch", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/net/net-mode", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/net/net-mode-list", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/dialup/connectmode", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/wlan/guesttime-setting", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/wlan/multi-security-settings-ex", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/wlan/security-settings", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/wlan/wps-switch", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/monitoring/start_date", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/diagnosis/time_reboot", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/led/appctrlled", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/security/nat", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/security/sip", reloginProvider) },
                    async { safeFlatGet(baseUrl, "/api/security/https-remote", reloginProvider) }
                ).awaitAll()
            }
            val multi = async {
                client.authorizedGet(baseUrl, "/api/wlan/multi-basic-settings", reloginProvider)
            }
            val security = async { fetchSecurityAndDhcp(baseUrl, reloginProvider) }
            Triple(mapFields.await(), multi.await(), security.await())
        }
        val dataSwitchFields = refreshFields[0]
        val netModeFields = refreshFields[1]
        val netModeListFields = refreshFields[2]
        val connectModeFields = refreshFields[3]
        val guestTimeFields = refreshFields[4]
        val securityFieldsRaw = refreshFields[5]
        val secFallbackFields = refreshFields[6]
        val wpsFields = refreshFields[7]
        val startDateFields = refreshFields[8]
        val timeRebootFields = refreshFields[9]
        val ledFields = refreshFields[10]
        val natFields = refreshFields[11]
        val sipFields = refreshFields[12]
        val httpsRemoteFields = refreshFields[13]
        val mobileData = HiLinkControlParsers.parseFlag(dataSwitchFields["dataswitch"])
        val modeCode = netModeFields["NetworkMode"]?.trim()?.takeIf { it.isNotEmpty() }
        val connectModeFlag = HiLinkControlParsers.parseFlag(
            connectModeFields["AutoConnect"] ?: connectModeFields["ConnectMode"] ?: connectModeFields["auto_connect"]
        )
        val idleTimeoutRaw = connectModeFields["IdleTime"] ?: connectModeFields["IdleTimeout"] ?: connectModeFields["idle_time"]
        val ssids = if (multiResp.isSuccessfulPayload) {
            HuaweiPayloadParser.parseXmlRepeatedBlocks(multiResp.body, "Ssid")
        } else emptyList()
        val primaryBlock = ssids.firstOrNull { it["Index"].orEmpty().ifBlank { "0" } == "0" } ?: ssids.firstOrNull()
        val primaryHidden = primaryBlock?.let { blk ->
            HiLinkControlParsers.parseFlag(blk["WifiHide"] ?: blk["WifiBroadcast"])
        }
        val guestBlock = ssids.firstOrNull { it["Index"] == "1" }
        val guestEnabledFromSsid = guestBlock?.let {
            HiLinkControlParsers.parseFlag(it["WifiEnable"])
        }
        val guestEnabled = guestEnabledFromSsid ?: run {
            val guestFields = safeFlatGet(baseUrl, "/api/wlan/guestwifi", reloginProvider)
            HiLinkControlParsers.parseFlag(guestFields["WifiGuestEnable"] ?: guestFields["Enable"])
        }

        val guestHours = (guestTimeFields["Duration"] ?: guestTimeFields["WifiGuestTime"] ?: guestTimeFields["guesttime"])
            ?.trim()?.toIntOrNull()

        val securityFields = securityFieldsRaw.ifEmpty { secFallbackFields }
        val wpsEnabled = HiLinkControlParsers.parseFlag(wpsFields["WpsEnable"] ?: wpsFields["WPSEnable"])
        val wifiConfig = if (primaryBlock != null || securityFields.isNotEmpty()) {
            WifiConfigDetails(
                ssid = primaryBlock?.get("WifiSsid")?.takeIf { it.isNotBlank() },
                authMode = securityFields["WifiAuthmode"]?.takeIf { it.isNotBlank() }
                    ?: primaryBlock?.get("WifiAuthmode")?.takeIf { it.isNotBlank() },
                encryption = securityFields["WifiWpaencryptionmodes"]?.takeIf { it.isNotBlank() }
                    ?: primaryBlock?.get("WifiWpaencryptionmodes")?.takeIf { it.isNotBlank() },
                channel = securityFields["WifiChannel"]?.takeIf { it.isNotBlank() },
                wifiMode = securityFields["WifiMode"]?.takeIf { it.isNotBlank() },
                hidden = primaryHidden,
                wpsEnabled = wpsEnabled
            )
        } else null

        val trafficSettings = if (startDateFields.isNotEmpty()) {
            TrafficLimitSettings(
                startDay = startDateFields["StartDay"]?.trim()?.toIntOrNull()?.takeIf { it != 0 } ?: 1,
                dataLimit = startDateFields["DataLimit"]?.trim().orEmpty().ifEmpty { "0" },
                monthThresholdPercent = startDateFields["MonthThreshold"]?.trim()?.toIntOrNull()?.takeIf { it != 0 } ?: 90,
                turnOffDataOnLimit = HiLinkControlParsers.parseFlag(startDateFields["turnoffdataswitch"]) == true
            )
        } else null

        val autoReboot = if (timeRebootFields.isNotEmpty()) {
            AutoRebootSettings(
                enabled = HiLinkControlParsers.parseFlag(timeRebootFields["TimeRebootSwitch"] ?: timeRebootFields["Enable"]) == true,
                time = timeRebootFields["RestartTime"]?.trim()?.takeIf { it.isNotEmpty() }
                    ?: timeRebootFields["Time"]?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "03:00",
                intervalDays = (timeRebootFields["Interval"] ?: timeRebootFields["Days"])
                    ?.trim()?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                supported = true
            )
        } else null

        val ledEnabled = HiLinkControlParsers.parseFlag(
            ledFields["LedEnable"] ?: ledFields["LedStatus"] ?: ledFields["Enable"]
        )
        val natType = (natFields["NatType"] ?: natFields["NATType"] ?: natFields["Type"])
            ?.trim()?.takeIf { it.isNotEmpty() }
        val sipAlgEnabled = HiLinkControlParsers.parseFlag(
            sipFields["SipAlgEnable"] ?: sipFields["SipAlg"] ?: sipFields["Enable"]
        )
        val httpsRemoteEnabled = HiLinkControlParsers.parseFlag(
            httpsRemoteFields["HttpsRemoteEnable"] ?: httpsRemoteFields["RemoteHttps"] ?: httpsRemoteFields["Enable"]
        )
        return RouterControlState(
            mobileDataEnabled = mobileData,
            networkModeCode = modeCode,
            networkBandHex = netModeFields["NetworkBand"]?.trim()?.takeIf { it.isNotEmpty() },
            lteBandHex = netModeFields["LTEBand"]?.trim()?.takeIf { it.isNotEmpty() },
            networkModeList = netModeListFields.map { (key, value) -> key to value },
            connectModeAuto = connectModeFlag,
            connectModeIdleMinutes = idleTimeoutRaw?.trim()?.toIntOrNull(),
            lteBandMask = netModeFields["LTEBand"]?.trim()?.takeIf { it.isNotEmpty() },
            lteBandOptions = LteBandMask.decodeSelectedBands(netModeFields["LTEBand"]),
            connectMode = connectModeFlag?.let { if (it) "1" else "0" },
            idleTimeout = idleTimeoutRaw?.trim()?.takeIf { it.isNotEmpty() },
            ledEnabled = ledEnabled,
            natType = natType,
            sipAlgEnabled = sipAlgEnabled,
            httpsRemoteEnabled = httpsRemoteEnabled,
            guestWifiEnabled = guestEnabled,
            guestWifiDurationHours = guestHours,
            wifiPrimaryHidden = primaryHidden,
            wifiConfig = wifiConfig,
            wpsEnabled = wpsEnabled,
            trafficSettings = trafficSettings,
            autoReboot = autoReboot,
            securityAndDhcp = secState
        )
    }

    suspend fun setMobileDataEnabled(
        baseUrl: String,
        enabled: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val xml = HuaweiXmlCodec.buildRequestXml(linkedMapOf("dataswitch" to if (enabled) "1" else "0"))
        val resp = client.authorizedPostXml(baseUrl, "/api/dialup/mobile-dataswitch", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "Мобильные данные включены" else "Мобильные данные выключены")
    }

    suspend fun setWifiEnabled(
        baseUrl: String,
        enabled: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val flag = if (enabled) "1" else "0"
        val switchGet = client.authorizedGet(baseUrl, "/api/wlan/status-switch-settings", reloginProvider)
        if (switchGet.isSuccessfulPayload) {
            val radios = HuaweiPayloadParser.parseXmlRepeatedBlocks(switchGet.body, "radio")
            val radioXml = if (radios.isNotEmpty()) {
                buildString {
                    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><request><radios>")
                    radios.forEach { radio ->
                        val id = radio["ID"].orEmpty()
                        val idx = radio["index"] ?: radio["Index"]
                        append("<radio>")
                        if (id.isNotEmpty()) append("<ID>${HuaweiXmlCodec.escapeXml(id)}</ID>")
                        if (!idx.isNullOrEmpty()) append("<index>${HuaweiXmlCodec.escapeXml(idx)}</index>")
                        append("<WifiEnable>$flag</WifiEnable></radio>")
                    }
                    append("</radios></request>")
                }
            } else {
                HuaweiXmlCodec.buildRequestXml(linkedMapOf("WifiEnable" to flag))
            }
            val postResp = client.authorizedPostXml(baseUrl, "/api/wlan/status-switch-settings", radioXml, reloginProvider)
            if (HiLinkControlParsers.isWriteOk(postResp) || postResp.apiError?.isUnsupportedApi != true) {
                return HiLinkControlParsers.evaluateWriteResponse(postResp, if (enabled) "Wi-Fi включён" else "Wi-Fi выключен")
            }
        }
        val fields = linkedMapOf<String, String>().apply {
            putAll(safeFlatGet(baseUrl, "/api/wlan/basic-settings", reloginProvider))
            put("WifiEnable", flag)
        }
        val fallbackResp = client.authorizedPostXml(baseUrl, "/api/wlan/basic-settings", HuaweiXmlCodec.buildRequestXml(fields), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(fallbackResp, if (enabled) "Wi-Fi включён" else "Wi-Fi выключен")
    }

    suspend fun setNetworkMode(
        baseUrl: String,
        modeCode: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val currentFields = safeFlatGet(baseUrl, "/api/net/net-mode", reloginProvider)
        val payload = linkedMapOf(
            "NetworkMode" to modeCode,
            "NetworkBand" to (currentFields["NetworkBand"]?.takeIf { it.isNotBlank() } ?: "3FFFFFFF"),
            "LTEBand" to (currentFields["LTEBand"]?.takeIf { it.isNotBlank() } ?: "7FFFFFFFFFFFFFFF")
        )
        val resp = client.authorizedPostXml(baseUrl, "/api/net/net-mode", HuaweiXmlCodec.buildRequestXml(payload), reloginProvider)
        val modeLabel = when (modeCode) {
            "00", "030201" -> "Авто (4G/3G/2G)"
            "03" -> "Только 4G"
            "02" -> "Только 3G"
            "01" -> "Только 2G"
            else -> modeCode
        }
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Режим сети: $modeLabel")
    }

    suspend fun fetchApnProfiles(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Pair<List<ApnProfileEntry>, String?> {
        val resp = client.authorizedGet(baseUrl, "/api/dialup/profiles", reloginProvider)
        if (!resp.reachable) return emptyList<ApnProfileEntry>() to (resp.errorMessage ?: "Роутер недоступен")
        if (resp.apiError != null) return emptyList<ApnProfileEntry>() to resp.apiError.userMessage
        if (!resp.isSuccessfulPayload) return emptyList<ApnProfileEntry>() to "Профили APN недоступны (HTTP ${resp.statusCode ?: "—"})"

        val flat = HuaweiPayloadParser.parseFlatFields(resp.body)
        val currentId = flat["CurrentProfile"]?.trim()
        val blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(resp.body, "Profile")
            .ifEmpty { HuaweiPayloadParser.parseJsonObjectArray(resp.body, listOf("Profiles", "Profile", "profiles")) }
        val entries = blocks.map { map ->
            val id = map["Index"] ?: map["index"] ?: map["ID"]
            ApnProfileEntry(
                id = id,
                name = map["Name"]?.takeIf { it.isNotBlank() } ?: "Профиль ${id ?: ""}".trim(),
                apn = map["ApnName"]?.takeIf { it.isNotBlank() } ?: "—",
                username = map["Username"]?.takeIf { it.isNotBlank() } ?: map["UserName"]?.takeIf { it.isNotBlank() },
                isActive = id != null && id == currentId
            )
        }
        return entries to if (entries.isEmpty()) "Профили APN не обнаружены" else null
    }

    suspend fun setActiveApnProfile(
        baseUrl: String,
        profileId: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val xml = HiLinkControlXmlBuilders.buildSetActiveApnXml(profileId)
        val resp = client.authorizedPostXml(baseUrl, "/api/dialup/profiles", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Активный профиль APN переключён (№$profileId)")
    }

    suspend fun searchPlmnList(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Pair<List<PlmnOperatorEntry>, String?> {
        val resp = client.authorizedGet(baseUrl, "/api/net/plmn-list", reloginProvider, readTimeoutSeconds = 60L)
        if (!resp.reachable) return emptyList<PlmnOperatorEntry>() to (resp.errorMessage ?: "Роутер недоступен")
        if (resp.apiError != null) return emptyList<PlmnOperatorEntry>() to "${resp.apiError.userMessage} (код ${resp.apiError.code})"
        if (!resp.isSuccessfulPayload) return emptyList<PlmnOperatorEntry>() to "Поиск операторов отклонен (HTTP ${resp.statusCode ?: "—"})"
        val list = HiLinkControlParsers.parsePlmnList(resp.body)
        return list to if (list.isEmpty()) "Операторы не найдены" else null
    }

    suspend fun registerPlmnOperator(
        baseUrl: String,
        manual: Boolean,
        numeric: String?,
        rat: String?,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val xml = HiLinkControlXmlBuilders.buildRegisterPlmnXml(manual, numeric, rat)
        val resp = client.authorizedPostXml(baseUrl, "/api/net/register", xml, reloginProvider, readTimeoutSeconds = 30L)
        val label = if (manual) "Выбран оператор ${numeric.orEmpty()}" else "Включён автовыбор оператора"
        return HiLinkControlParsers.evaluateWriteResponse(resp, label)
    }

    suspend fun updatePrimaryWifiSettings(
        baseUrl: String,
        ssid: String,
        password: String?,
        hiddenBroadcast: Boolean,
        authMode: String? = null,
        encryption: String? = null,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        if (ssid.isBlank()) {
            return RouterActionResult(false, "Имя сети (SSID) не может быть пустым")
        }

        val currentResp = client.authorizedGet(baseUrl, "/api/wlan/multi-basic-settings", reloginProvider)
        val existingBlocks = if (currentResp.isSuccessfulPayload) {
            HuaweiPayloadParser.parseXmlRepeatedBlocks(currentResp.body, "Ssid")
        } else emptyList()
        val primaryExisting = existingBlocks.firstOrNull { it["Index"] == "0" } ?: existingBlocks.firstOrNull()

        // Keep the confirmed spelling of known values. Unknown values go back unchanged, so a save
        // never silently downgrades the security level. A blank argument keeps the router value.
        val authToWrite = WifiSecurity.normalizeAuthForWrite(authMode)
        val encryptionToWrite = WifiSecurity.normalizeEncryptionForWrite(encryption)
        val effectiveAuth = authToWrite ?: primaryExisting?.get("WifiAuthmode")
        WifiSecurity.passwordError(effectiveAuth, password)?.let { error ->
            return RouterActionResult(false, error)
        }

        val updatedBlocks = if (existingBlocks.isNotEmpty()) {
            existingBlocks.mapIndexed { idx, block ->
                val map = LinkedHashMap(block)
                val blockIdx = block["Index"] ?: idx.toString()
                if (blockIdx == "0" || idx == 0) {
                    map["WifiSsid"] = ssid.trim()
                    if (!password.isNullOrBlank()) map["WifiWpapsk"] = password
                    if (!authToWrite.isNullOrBlank()) map["WifiAuthmode"] = authToWrite
                    if (!encryptionToWrite.isNullOrBlank()) map["WifiWpaencryptionmodes"] = encryptionToWrite
                    if (authToWrite.isNullOrBlank() && map["WifiAuthmode"].isNullOrBlank()) {
                        map["WifiAuthmode"] = WifiSecurity.WPA2_PSK
                    }
                    map["WifiBroadcast"] = if (hiddenBroadcast) "1" else "0"
                    map.remove("WifiHide")
                }
                map
            }
        } else {
            listOf(linkedMapOf<String, String>().apply {
                put("Index", "0")
                put("WifiSsid", ssid.trim())
                if (!password.isNullOrBlank()) put("WifiWpapsk", password)
                put("WifiAuthmode", authToWrite ?: WifiSecurity.WPA2_PSK)
                if (WifiSecurity.supportsCipher(authToWrite)) {
                    put("WifiWpaencryptionmodes", encryptionToWrite ?: WifiSecurity.AES)
                } else if (!encryptionToWrite.isNullOrBlank()) {
                    put("WifiWpaencryptionmodes", encryptionToWrite)
                }
                put("WifiBroadcast", if (hiddenBroadcast) "1" else "0")
                put("WifiEnable", "1")
            })
        }

        val xml = HiLinkControlXmlBuilders.buildMultiBasicSettingsXml(updatedBlocks)
        // NOT ESTABLISHED. The APK proves the path and the `;enp` Content-Type suffix only.
        // It does not prove this body, the field list or the reply. Keep the /api/webserver/publickey
        // path as the source of the key. A missing key falls back to a plain XML POST.
        val resp = client.authorizedPostEncryptedXml(baseUrl, "/api/wlan/multi-basic-settings", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Настройки Wi-Fi ($ssid) сохранены")
    }

    suspend fun setWifiChannelAndMode(
        baseUrl: String,
        channel: String,
        wifiMode: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/wlan/multi-security-settings-ex", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildWifiSecuritySettingsXml(channel, wifiMode, existing)
        val resp = client.authorizedPostXml(
            baseUrl, "/api/wlan/multi-security-settings-ex", xml, reloginProvider
        )
        val channelLabel = if (channel == "0" || channel.isBlank()) "Авто" else channel
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Канал Wi-Fi: $channelLabel, режим: $wifiMode")
    }

    suspend fun setWpsEnabled(
        baseUrl: String,
        enabled: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/wlan/wps-switch", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildWpsSwitchXml(enabled, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/wlan/wps-switch", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "WPS включён" else "WPS выключен")
    }

    suspend fun changeAdminPassword(
        baseUrl: String,
        currentPassword: String,
        newPassword: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        if (currentPassword.isBlank() || newPassword.isBlank()) {
            return RouterActionResult(false, "Укажите текущий и новый пароль")
        }
        val xml = HiLinkControlXmlBuilders.buildAdminPasswordXml(currentPassword, newPassword)
        val resp = client.authorizedPostEncryptedXml(baseUrl, "/api/user/pwd", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Пароль администратора изменён")
    }

    suspend fun factoryResetRouter(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val resp = client.authorizedPostXml(
            baseUrl,
            "/api/device/control",
            HiLinkControlXmlBuilders.buildDeviceControlXml(2),
            reloginProvider
        )
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Команда сброса до заводских настроек отправлена")
    }

    suspend fun fetchPinStatus(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): PinStatusInfo {
        val resp = client.authorizedGet(baseUrl, "/api/pin/status", reloginProvider)
        if (!resp.reachable) return PinStatusInfo(message = resp.errorMessage ?: "Роутер недоступен")
        if (!resp.isSuccessfulPayload) {
            val reason = resp.apiError?.let { "${it.userMessage} (код ${it.code})" }
                ?: "Статус PIN недоступен (HTTP ${resp.statusCode ?: "—"})"
            return PinStatusInfo(message = reason)
        }
        val f = HuaweiPayloadParser.parseFlatFields(resp.body)
        return PinStatusInfo(
            pinEnabled = HiLinkControlParsers.parseFlag(f["PinEnable"] ?: f["PinOn"]),
            pinVerified = HiLinkControlParsers.parseFlag(f["PinVerify"] ?: f["PinStatus"]),
            simStatus = (f["SimStatus"] ?: f["SimState"])?.takeIf { it.isNotBlank() },
            remainingAttempts = (f["PinRemaining"] ?: f["RemainingTimes"])?.trim()?.toIntOrNull(),
            pukRequired = HiLinkControlParsers.parseFlag(f["PukRequired"] ?: f["PukTimes"]) == true
        )
    }

    suspend fun operatePin(
        baseUrl: String,
        operateType: Int,
        pin: String?,
        newPin: String? = null,
        puk: String? = null,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val xml = HiLinkControlXmlBuilders.buildPinOperateXml(operateType, pin, newPin, puk)
        val resp = client.authorizedPostXml(baseUrl, "/api/pin/operate", xml, reloginProvider)
        val label = when (operateType) {
            0 -> "PIN-код проверен"
            1 -> "PIN-код проверен и изменён"
            2 -> "Запрос PIN включён"
            3 -> "Запрос PIN выключен"
            4 -> "SIM разблокирована по PUK"
            else -> "Команда PIN отправлена"
        }
        return HiLinkControlParsers.evaluateWriteResponse(resp, label)
    }

    suspend fun fetchApnRetry(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): String? {
        val resp = client.authorizedGet(baseUrl, "/api/dialup/apn-retry", reloginProvider)
        if (!resp.isSuccessfulPayload) return null
        val f = HuaweiPayloadParser.parseFlatFields(resp.body)
        if (f.isEmpty()) return null
        return f.entries.take(6).joinToString(" • ") { "${it.key}: ${it.value}" }
    }

    suspend fun checkForUpdates(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        // The E5576 WebUI triggers this action with an empty POST; GET is only a fallback
        // for firmware that rejects POST with HTTP 405 or cannot be reached through that method.
        var checkResp = client.authorizedPostXml(
            baseUrl,
            "/api/online-update/check-new-version",
            "",
            reloginProvider,
            readTimeoutSeconds = 25L
        )
        if (!checkResp.reachable || checkResp.statusCode == 405) {
            checkResp = client.authorizedGet(
                baseUrl,
                "/api/online-update/check-new-version",
                reloginProvider,
                readTimeoutSeconds = 25L
            )
        }

        val apiCode = checkResp.apiError?.code
        if (apiCode == "100002" || apiCode == "100003") {
            val message = "Онлайн-обновление отключено оператором или не поддерживается этой прошивкой (код $apiCode)"
            return RouterActionResult(false, message)
        }
        if (!checkResp.reachable || checkResp.apiError != null || checkResp.statusCode !in 200..299) {
            return HiLinkControlParsers.evaluateWriteResponse(checkResp, "Проверка обновлений выполнена")
        }

        var lastStatus: String? = null
        for (attempt in 0 until 3) {
            kotlinx.coroutines.delay(if (attempt == 0) 1_000L else 1_500L)
            lastStatus = fetchOnlineUpdateStatus(baseUrl, reloginProvider)
            val current = lastStatus
            if (!current.isNullOrBlank() &&
                !current.contains("checking", ignoreCase = true) &&
                !Regex("""10\b""").containsMatchIn(current)
            ) {
                break
            }
        }
        val message = lastStatus?.takeIf { it.isNotBlank() }
            ?.let { "Статус обновления: $it" }
            ?: "Проверка обновлений выполнена"
        return RouterActionResult(true, message)
    }

    suspend fun fetchOnlineUpdateStatus(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): String? {
        val resp = client.authorizedGet(baseUrl, "/api/online-update/status", reloginProvider, readTimeoutSeconds = 20L)
        if (!resp.reachable) return resp.errorMessage ?: "Роутер недоступен"
        if (resp.apiError != null) return "${resp.apiError.userMessage} (код ${resp.apiError.code})"
        if (!resp.isSuccessfulPayload) return "Статус обновления недоступен (HTTP ${resp.statusCode ?: "—"})"
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        if (fields.isEmpty()) return resp.body?.trim()?.takeIf { it.isNotBlank() }
        return fields.entries.joinToString(" • ") { "${it.key}: ${it.value}" }
    }

    /**
     * Reads the optional advanced network pages. Firmware that does not publish an endpoint
     * answers `100003` / 404, and the entry is marked as not supported.
     */
    suspend fun fetchAdvancedNetwork(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): List<AdvancedNetworkEntry> {
        val pages = listOf(
            "DHCP" to "/api/dhcp/settings",
            "Static DHCP" to "/api/dhcp/static-addr-info",
            "Firewall" to "/api/security/firewall-switch",
            "DMZ" to "/api/security/dmz",
            "UPnP" to "/api/security/upnp",
            "Проброс портов" to "/api/security/virtual-servers",
            "LAN IP-фильтр" to "/api/security/lan-ip-filter",
            "DDNS" to "/api/ddns/ddns-list",
            "Статический DNS" to "/api/dns/static-dns"
        )
        return pages.map { (title, path) ->
            val resp = client.authorizedGet(baseUrl, path, reloginProvider)
            val unsupported = !resp.reachable || resp.apiError != null || !resp.isSuccessfulPayload
            if (unsupported) {
                val reason = when {
                    !resp.reachable -> resp.errorMessage ?: "Роутер недоступен"
                    resp.apiError != null ->
                        if (resp.apiError.isUnsupportedApi) "Не поддерживается"
                        else "${resp.apiError.userMessage} (код ${resp.apiError.code})"
                    else -> "Не поддерживается (HTTP ${resp.statusCode ?: "—"})"
                }
                AdvancedNetworkEntry(title = title, supported = false, message = reason)
            } else {
                val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
                AdvancedNetworkEntry(
                    title = title,
                    supported = true,
                    values = fields.entries.take(12).map { it.key to it.value }
                )
            }
        }
    }

    suspend fun setGuestWifiEnabled(
        baseUrl: String,
        enabled: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val flag = if (enabled) "1" else "0"
        val multiResp = client.authorizedGet(baseUrl, "/api/wlan/multi-basic-settings", reloginProvider)
        val ssids = if (multiResp.isSuccessfulPayload) {
            HuaweiPayloadParser.parseXmlRepeatedBlocks(multiResp.body, "Ssid")
        } else emptyList()

        if (ssids.any { it["Index"] == "1" }) {
            val updated = ssids.map { blk ->
                LinkedHashMap(blk).apply {
                    if (blk["Index"] == "1") put("WifiEnable", flag)
                }
            }
            val xml = HiLinkControlXmlBuilders.buildMultiBasicSettingsXml(updated)
            val resp = client.authorizedPostEncryptedXml(baseUrl, "/api/wlan/multi-basic-settings", xml, reloginProvider)
            return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "Гостевой Wi-Fi включён" else "Гостевой Wi-Fi выключен")
        }

        val guestFields = linkedMapOf<String, String>().apply {
            putAll(safeFlatGet(baseUrl, "/api/wlan/guestwifi", reloginProvider))
            if (containsKey("Enable")) put("Enable", flag) else put("WifiGuestEnable", flag)
        }
        val resp = client.authorizedPostXml(baseUrl, "/api/wlan/guestwifi", HuaweiXmlCodec.buildRequestXml(guestFields), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "Гостевой Wi-Fi включён" else "Гостевой Wi-Fi выключен")
    }

    suspend fun setGuestWifiDuration(
        baseUrl: String,
        durationHours: Int,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/wlan/guesttime-setting", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildGuestTimeSettingXml(durationHours, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/wlan/guesttime-setting", xml, reloginProvider)
        val desc = if (durationHours <= 0) "без ограничения времени" else "$durationHours ч."
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Время работы гостевого Wi-Fi: $desc")
    }

    suspend fun triggerWpsPbc(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val resp = client.authorizedPostXml(
            baseUrl, "/api/wlan/wps-pbc",
            HuaweiXmlCodec.buildRequestXml(linkedMapOf("WPSMode" to "0")), reloginProvider
        )
        return HiLinkControlParsers.evaluateWriteResponse(resp, "WPS PBC активирован (~2 мин.)")
    }

    suspend fun fetchRepeaterStatusAndProfiles(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Triple<WifiRepeaterStatus?, List<WifiRepeaterNetwork>, String?> {
        val statusResp = client.authorizedGet(baseUrl, "/api/wlan/station-information", reloginProvider)
        val status = if (statusResp.isSuccessfulPayload) {
            val f = HuaweiPayloadParser.parseFlatFields(statusResp.body)
            val ssid = f["WifiSsid"] ?: f["Ssid"] ?: f["SSID"]
            val connected = HiLinkControlParsers.parseFlag(f["ConnectStatus"] ?: f["Status"]) == true || !ssid.isNullOrBlank()
            WifiRepeaterStatus(
                connected = connected,
                ssid = ssid?.takeIf { it.isNotBlank() },
                bssid = (f["WifiMac"] ?: f["Bssid"])?.takeIf { it.isNotBlank() },
                signalQuality = (f["SignalStrength"] ?: f["Rssi"])?.takeIf { it.isNotBlank() },
                rawSummary = f.entries.take(4).joinToString(" • ") { "${it.key}=${it.value}" }.takeIf { it.isNotBlank() }
            )
        } else null

        val profileResp = client.authorizedGet(baseUrl, "/api/wlan/wifiprofile", reloginProvider)
        val profiles = if (profileResp.isSuccessfulPayload) {
            HiLinkControlParsers.parseWifiNetworks(profileResp.body)
        } else emptyList()

        val msg = when {
            !statusResp.reachable && !profileResp.reachable -> statusResp.errorMessage ?: "Роутер недоступен"
            statusResp.apiError != null && profileResp.apiError != null -> profileResp.apiError.userMessage
            else -> null
        }
        return Triple(status, profiles, msg)
    }

    suspend fun scanRepeaterNetworks(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Pair<List<WifiRepeaterNetwork>, String?> {
        val triggerResp = client.authorizedPostXml(
            baseUrl, "/api/wlan/wifiscan",
            HuaweiXmlCodec.buildRequestXml(linkedMapOf("Scan" to "1")),
            reloginProvider, readTimeoutSeconds = 20L
        )
        if (!triggerResp.reachable) {
            // Some firmware only answers GET on this endpoint.
            val getResp = client.authorizedGet(baseUrl, "/api/wlan/wifiscan", reloginProvider, readTimeoutSeconds = 20L)
            if (!getResp.reachable) return emptyList<WifiRepeaterNetwork>() to (triggerResp.errorMessage ?: "Роутер недоступен")
        }
        if (triggerResp.apiError != null && triggerResp.apiError.isUnsupportedApi) {
            return emptyList<WifiRepeaterNetwork>() to triggerResp.apiError.userMessage
        }

        delay(2000L)
        var resultResp = client.authorizedGet(baseUrl, "/api/wlan/wifiscanresult", reloginProvider, readTimeoutSeconds = 20L)
        if (resultResp.isSuccessfulPayload && HiLinkControlParsers.parseWifiNetworks(resultResp.body).isEmpty()) {
            delay(1000L)
            resultResp = client.authorizedGet(baseUrl, "/api/wlan/wifiscanresult", reloginProvider, readTimeoutSeconds = 20L)
        }
        if (!resultResp.reachable) return emptyList<WifiRepeaterNetwork>() to (resultResp.errorMessage ?: "Роутер недоступен")
        if (resultResp.apiError != null) return emptyList<WifiRepeaterNetwork>() to resultResp.apiError.userMessage
        val networks = HiLinkControlParsers.parseWifiNetworks(resultResp.body)
        return networks to if (networks.isEmpty()) "Доступные сети Wi-Fi не найдены" else null
    }

    /**
     * NOT ESTABLISHED: `wifiaddprofile` and `wifidial` are not in the APK and were never captured
     * from the WebUI. The UI shows this status and asks for an explicit confirmation before it sends.
     */
    suspend fun connectRepeaterNetwork(
        baseUrl: String,
        ssid: String,
        mac: String?,
        securityMode: String?,
        password: String?,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val encrypted = if (!password.isNullOrBlank()) {
            client.encryptWithVerifiedRsa(password) ?: password
        } else password
        val xml = HiLinkControlXmlBuilders.buildRepeaterConnectXml(ssid, mac, securityMode, encrypted)
        val addResp = client.authorizedPostXml(baseUrl, "/api/wlan/wifiaddprofile", xml, reloginProvider, readTimeoutSeconds = 20L)
        if (addResp.apiError != null && addResp.apiError.isUnsupportedApi) {
            // Fallback for firmware that still uses the combined profile endpoint.
            val legacyResp = client.authorizedPostXml(baseUrl, "/api/wlan/wifiprofile", xml, reloginProvider, readTimeoutSeconds = 20L)
            return HiLinkControlParsers.evaluateWriteResponse(legacyResp, "Подключение репитера к $ssid отправлено")
        }
        val dialResp = client.authorizedPostXml(baseUrl, "/api/wlan/wifidial", xml, reloginProvider, readTimeoutSeconds = 20L)
        val dialResult = HiLinkControlParsers.evaluateWriteResponse(dialResp, "Подключение репитера к $ssid отправлено")
        return if (dialResult.success || dialResp.apiError == null) dialResult
            else HiLinkControlParsers.evaluateWriteResponse(addResp, "Профиль $ssid добавлен")
    }

    suspend fun fetchMacFilterFull(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Pair<Triple<String?, String?, List<String>>, String?> {
        var resp = client.authorizedGet(baseUrl, "/api/wlan/multi-macfilter-settings-ex", reloginProvider)
        if (!resp.isSuccessfulPayload) resp = client.authorizedGet(baseUrl, "/api/wlan/multi-macfilter-settings", reloginProvider)
        if (!resp.isSuccessfulPayload) resp = client.authorizedGet(baseUrl, "/api/wlan/mac-filter", reloginProvider)
        if (!resp.reachable) return Triple(null, null, emptyList<String>()) to (resp.errorMessage ?: "Роутер недоступен")
        if (resp.apiError != null) return Triple(null, null, emptyList<String>()) to resp.apiError.userMessage
        if (!resp.isSuccessfulPayload) return Triple(null, null, emptyList<String>()) to "MAC-фильтр не поддерживается (HTTP ${resp.statusCode ?: "—"})"

        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        val modeCode = (fields["WifiMacFilterStatus"] ?: fields["MacFilterStatus"] ?: fields["FilterPolicy"])?.trim()
        val macs = HiLinkControlParsers.extractMacAddresses(resp.body, fields)
        return Triple(modeCode, HiLinkControlParsers.parseMacFilterModeLabel(modeCode), macs) to null
    }

    suspend fun updateMacFilter(
        baseUrl: String,
        modeCode: String,
        macList: List<String>,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val xml = HiLinkControlXmlBuilders.buildMacFilterExXml(modeCode, macList)
        val resp = client.authorizedPostXml(baseUrl, "/api/wlan/multi-macfilter-settings-ex", xml, reloginProvider)
        val label = HiLinkControlParsers.parseMacFilterModeLabel(modeCode)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "MAC-фильтр обновлён: $label")
    }

    suspend fun clearTrafficStats(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val resp = client.authorizedPostXml(
            baseUrl, "/api/monitoring/clear-traffic",
            HuaweiXmlCodec.buildRequestXml(linkedMapOf("ClearTraffic" to "1")), reloginProvider
        )
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Счётчики статистики трафика сброшены")
    }

    suspend fun updateTrafficSettings(
        baseUrl: String,
        startDay: Int,
        dataLimit: String,
        monthThresholdPercent: Int,
        turnOffDataOnLimit: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val xml = HiLinkControlXmlBuilders.buildTrafficStartDateXml(startDay, dataLimit, monthThresholdPercent, turnOffDataOnLimit)
        val resp = client.authorizedPostXml(baseUrl, "/api/monitoring/start_date", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Лимит трафика и день расчёта ($startDay) сохранены")
    }

    suspend fun rebootRouter(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val resp = client.authorizedPostXml(baseUrl, "/api/device/control", HiLinkControlXmlBuilders.buildDeviceControlXml(1), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Команда перезагрузки отправлена роутеру")
    }

    suspend fun shutdownRouter(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val resp = client.authorizedPostXml(baseUrl, "/api/device/control", HiLinkControlXmlBuilders.buildDeviceControlXml(4), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Команда выключения отправлена роутеру")
    }

    suspend fun setTimeReboot(
        baseUrl: String,
        enabled: Boolean,
        time: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/diagnosis/time_reboot", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildTimeRebootXml(enabled, time, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/diagnosis/time_reboot", xml, reloginProvider)
        val msg = if (enabled) "Автоперезагрузка включена ($time)" else "Автоперезагрузка выключена"
        return HiLinkControlParsers.evaluateWriteResponse(resp, msg)
    }

    suspend fun fetchSmsList(
        baseUrl: String,
        boxType: Int = 1,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Pair<List<SmsMessageItem>, String?> {
        val xml = HiLinkControlXmlBuilders.buildSmsListXml(boxType = boxType)
        val resp = client.authorizedPostXml(baseUrl, "/api/sms/sms-list", xml, reloginProvider)
        if (!resp.reachable) return emptyList<SmsMessageItem>() to (resp.errorMessage ?: "Роутер недоступен")
        if (resp.apiError != null) return emptyList<SmsMessageItem>() to resp.apiError.userMessage
        if (!resp.isSuccessfulPayload) return emptyList<SmsMessageItem>() to "Список SMS недоступен (HTTP ${resp.statusCode ?: "—"})"
        val items = HiLinkControlParsers.parseSmsMessages(resp.body, boxType)
        return items to if (items.isEmpty()) "Сообщений нет" else null
    }

    suspend fun markSmsRead(
        baseUrl: String,
        index: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val resp = client.authorizedPostXml(baseUrl, "/api/sms/set-read", HiLinkControlXmlBuilders.buildMarkSmsReadXml(index), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Сообщение отмечено как прочитанное")
    }

    suspend fun sendSms(
        baseUrl: String,
        phone: String,
        content: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        // Local check only: no call is made for an empty or clearly broken input.
        SmsComposer.phoneError(phone)?.let { return RouterActionResult(false, it) }
        SmsComposer.messageError(content)?.let { return RouterActionResult(false, it) }
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val xml = HiLinkControlXmlBuilders.buildSendSmsXml(phone, content, dateStr)
        val resp = client.authorizedPostXml(baseUrl, "/api/sms/send-sms", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "SMS отправлено на $phone")
    }

    suspend fun deleteSms(
        baseUrl: String,
        index: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val resp = client.authorizedPostXml(baseUrl, "/api/sms/delete-sms", HiLinkControlXmlBuilders.buildDeleteSmsXml(index), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "SMS удалено")
    }

    suspend fun runPing(
        baseUrl: String,
        host: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): NetworkToolResult {
        val resp = client.authorizedPostXml(
            baseUrl, "/api/diagnosis/diagnose_ping",
            HiLinkControlXmlBuilders.buildPingXml(host), reloginProvider, readTimeoutSeconds = 30L
        )
        return buildToolResult("Ping ($host)", resp)
    }

    suspend fun runTraceroute(
        baseUrl: String,
        host: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): NetworkToolResult {
        val resp = client.authorizedPostXml(
            baseUrl, "/api/diagnosis/diagnose_traceroute",
            HiLinkControlXmlBuilders.buildTracerouteXml(host), reloginProvider, readTimeoutSeconds = 45L
        )
        return buildToolResult("Traceroute ($host)", resp)
    }

    suspend fun runOneKeyDiag(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): NetworkToolResult {
        val resp = client.authorizedGet(baseUrl, "/api/monitoring/onekey_diag", reloginProvider, readTimeoutSeconds = 30L)
        return buildToolResult("Диагностика в 1 клик", resp)
    }

    suspend fun fetchSecurityAndDhcp(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): SecurityAndDhcpState {
        val (dhcp, fw, dmz, upnp) = coroutineScope {
            listOf(
                async { safeFlatGet(baseUrl, "/api/dhcp/settings", reloginProvider) },
                async { safeFlatGet(baseUrl, "/api/security/firewall-switch", reloginProvider) },
                async { safeFlatGet(baseUrl, "/api/security/dmz", reloginProvider) },
                async { safeFlatGet(baseUrl, "/api/security/upnp", reloginProvider) }
            ).awaitAll()
        }
        return SecurityAndDhcpState(
            dhcpEnabled = HiLinkControlParsers.parseFlag(dhcp["DhcpStatus"]),
            dhcpStartIp = dhcp["DhcpStartIPAddress"]?.trim()?.takeIf { it.isNotEmpty() },
            dhcpEndIp = dhcp["DhcpEndIPAddress"]?.trim()?.takeIf { it.isNotEmpty() },
            firewallEnabled = HiLinkControlParsers.parseFlag(fw["FirewallMainSwitch"] ?: fw["firewall_enable"]),
            dmzEnabled = HiLinkControlParsers.parseFlag(dmz["DmzStatus"]),
            dmzIpAddress = dmz["DmzIPAddress"]?.trim()?.takeIf { it.isNotEmpty() },
            upnpEnabled = HiLinkControlParsers.parseFlag(upnp["UpnpStatus"])
        )
    }

    suspend fun setDhcpEnabled(baseUrl: String, enabled: Boolean, reloginProvider: (suspend () -> Boolean)? = null): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/dhcp/settings", reloginProvider)
        val resp = client.authorizedPostXml(baseUrl, "/api/dhcp/settings", HiLinkControlXmlBuilders.buildDhcpSettingsXml(enabled, existing), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "DHCP включён" else "DHCP выключен")
    }

    suspend fun setFirewallEnabled(baseUrl: String, enabled: Boolean, reloginProvider: (suspend () -> Boolean)? = null): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/security/firewall-switch", reloginProvider)
        val resp = client.authorizedPostXml(baseUrl, "/api/security/firewall-switch", HiLinkControlXmlBuilders.buildFirewallSwitchXml(enabled, existing), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "Firewall включён" else "Firewall выключен")
    }

    suspend fun setDmzSettings(baseUrl: String, enabled: Boolean, ipAddress: String, reloginProvider: (suspend () -> Boolean)? = null): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/security/dmz", reloginProvider)
        val resp = client.authorizedPostXml(baseUrl, "/api/security/dmz", HiLinkControlXmlBuilders.buildDmzXml(enabled, ipAddress, existing), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "DMZ включён ($ipAddress)" else "DMZ выключен")
    }

    suspend fun setUpnpEnabled(baseUrl: String, enabled: Boolean, reloginProvider: (suspend () -> Boolean)? = null): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/security/upnp", reloginProvider)
        val resp = client.authorizedPostXml(baseUrl, "/api/security/upnp", HiLinkControlXmlBuilders.buildUpnpXml(enabled, existing), reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "UPnP включён" else "UPnP выключен")
    }

    // ---- Hidden / engineering endpoints ----

    suspend fun fetchNetworkModeList(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): List<Pair<String, String>> {
        val resp = client.authorizedGet(baseUrl, "/api/net/net-mode-list", reloginProvider)
        if (!resp.isSuccessfulPayload) return emptyList()
        return HuaweiPayloadParser.parseFlatFields(resp.body).entries.map { it.key to it.value }
    }

    suspend fun setLteBandLock(
        baseUrl: String,
        networkMode: String,
        networkBand: String?,
        lteBandMask: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val fields = linkedMapOf(
            "NetworkMode" to networkMode,
            "NetworkBand" to (networkBand?.takeIf { it.isNotBlank() } ?: "3FFFFFFF"),
            "LTEBand" to lteBandMask
        )
        val xml = HiLinkControlXmlBuilders.buildNetModeXml(fields)
        val resp = client.authorizedPostXml(baseUrl, "/api/net/net-mode", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "LTE-бэнды зафиксированы: $lteBandMask")
    }

    suspend fun fetchCellInfo(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): List<Pair<String, String>> {
        val resp = client.authorizedGet(baseUrl, "/api/net/cell-info", reloginProvider)
        if (!resp.isSuccessfulPayload) return emptyList()
        return HuaweiPayloadParser.parseFlatFields(resp.body).entries.map { it.key to it.value }
    }

    suspend fun fetchCspsState(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): String? {
        val resp = client.authorizedGet(baseUrl, "/api/net/csps_state", reloginProvider)
        if (!resp.isSuccessfulPayload) return null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        if (fields.isEmpty()) return resp.body?.trim()
        return fields.entries.joinToString(" • ") { "${it.key}: ${it.value}" }
    }

    suspend fun fetchConnectMode(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Pair<String?, String?> {
        val resp = client.authorizedGet(baseUrl, "/api/dialup/connectmode", reloginProvider)
        if (!resp.isSuccessfulPayload) return null to null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        val auto = fields["AutoConnect"] ?: fields["ConnectMode"] ?: fields["auto_connect"]
        val idle = fields["IdleTime"] ?: fields["IdleTimeout"] ?: fields["idle_time"]
        return auto to idle
    }

    suspend fun setConnectMode(
        baseUrl: String,
        autoConnect: Boolean,
        idleTimeoutMinutes: Int?,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/dialup/connectmode", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildConnectModeXml(autoConnect, idleTimeoutMinutes, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/dialup/connectmode", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Режим автоподключения сохранён")
    }

    suspend fun fetchWanPath(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): String? {
        val resp = client.authorizedGet(baseUrl, "/api/dialup/wanpath", reloginProvider)
        if (!resp.isSuccessfulPayload) return null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        if (fields.isEmpty()) return resp.body?.trim()
        return fields.entries.joinToString(" • ") { "${it.key}: ${it.value}" }
    }

    suspend fun fetchSimLockStatus(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Pair<Boolean?, Int?> {
        val resp = client.authorizedGet(baseUrl, "/api/pin/simlock", reloginProvider)
        if (!resp.isSuccessfulPayload) return null to null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        val locked = HiLinkControlParsers.parseFlag(fields["SimLockEnable"] ?: fields["SimlockStatus"] ?: fields["simlockStatus"])
        val attempts = (fields["RemainTimes"] ?: fields["RemainingTimes"] ?: fields["NckRemaining"])
            ?.trim()?.toIntOrNull()
        return locked to attempts
    }

    suspend fun fetchHandoverSetting(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Pair<Boolean?, String?> {
        val resp = client.authorizedGet(baseUrl, "/api/wlan/handover-setting", reloginProvider)
        if (!resp.isSuccessfulPayload) return null to null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        val enabled = HiLinkControlParsers.parseFlag(fields["HandoverEnable"] ?: fields["WifiOffload"] ?: fields["Enable"])
        val priority = fields["Priority"] ?: fields["HandoverPriority"]
        return enabled to priority
    }

    suspend fun setHandoverSetting(
        baseUrl: String,
        enabled: Boolean,
        priority: String? = null,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/wlan/handover-setting", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildHandoverSettingXml(enabled, priority, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/wlan/handover-setting", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Настройки Wi-Fi handover сохранены")
    }

    suspend fun fetchWpsApPin(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): String? {
        val resp = client.authorizedGet(baseUrl, "/api/wlan/wps-appin", reloginProvider)
        if (!resp.isSuccessfulPayload) return null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        return fields["WpsApPin"] ?: fields["ApPin"] ?: fields["Pin"]
    }

    suspend fun setWpsApPin(
        baseUrl: String,
        pin: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/wlan/wps-appin", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildWpsApPinXml(pin, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/wlan/wps-appin", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "WPS AP-PIN сохранён")
    }

    suspend fun fetchNatType(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): String? {
        val resp = client.authorizedGet(baseUrl, "/api/security/nat", reloginProvider)
        if (!resp.isSuccessfulPayload) return null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        return fields["NatType"] ?: fields["NATType"] ?: fields["Type"]
    }

    suspend fun setNatType(
        baseUrl: String,
        natType: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/security/nat", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildNatXml(natType, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/security/nat", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Тип NAT изменён: $natType")
    }

    suspend fun fetchSipAlg(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Boolean? {
        val resp = client.authorizedGet(baseUrl, "/api/security/sip", reloginProvider)
        if (!resp.isSuccessfulPayload) return null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        return HiLinkControlParsers.parseFlag(fields["SipAlgEnable"] ?: fields["SipAlg"] ?: fields["Enable"])
    }

    suspend fun setSipAlg(
        baseUrl: String,
        enabled: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/security/sip", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildSipXml(enabled, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/security/sip", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "SIP ALG включён" else "SIP ALG выключен")
    }

    suspend fun fetchSpecialApplications(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): List<Pair<String, String>> {
        val resp = client.authorizedGet(baseUrl, "/api/security/special-applications", reloginProvider)
        if (!resp.isSuccessfulPayload) return emptyList()
        return HuaweiPayloadParser.parseFlatFields(resp.body).entries.map { it.key to it.value }
    }

    suspend fun fetchUpnpPortMappings(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): List<Pair<String, String>> {
        val resp = client.authorizedGet(baseUrl, "/api/ntwk/lan_upnp_portmapping", reloginProvider)
        if (!resp.isSuccessfulPayload) return emptyList()
        val blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(resp.body, "PortMapping")
        if (blocks.isNotEmpty()) return blocks.flatMap { it.toList() }
        return HuaweiPayloadParser.parseFlatFields(resp.body).entries.map { it.key to it.value }
    }

    suspend fun fetchWhiteLanIpFilter(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): List<Pair<String, String>> {
        val resp = client.authorizedGet(baseUrl, "/api/security/white-lan-ip-filter", reloginProvider)
        if (!resp.isSuccessfulPayload) return emptyList()
        return HuaweiPayloadParser.parseFlatFields(resp.body).entries.map { it.key to it.value }
    }

    suspend fun fetchHttpsRemote(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Boolean? {
        val resp = client.authorizedGet(baseUrl, "/api/security/https-remote", reloginProvider)
        if (!resp.isSuccessfulPayload) return null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        return HiLinkControlParsers.parseFlag(fields["HttpsRemoteEnable"] ?: fields["RemoteHttps"] ?: fields["Enable"])
    }

    suspend fun setHttpsRemote(
        baseUrl: String,
        enabled: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/security/https-remote", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildHttpsRemoteXml(enabled, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/security/https-remote", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "Удалённый HTTPS включён" else "Удалённый HTTPS выключен")
    }

    suspend fun fetchDeveloperMode(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Pair<Boolean, String?> {
        val resp = client.authorizedGet(baseUrl, "/html/developermode.html", reloginProvider)
        if (!resp.reachable) return false to (resp.errorMessage ?: "Роутер недоступен")
        if (resp.statusCode == 404 || resp.apiError?.isUnsupportedApi == true) return false to "Не поддерживается прошивкой"
        if (resp.statusCode !in 200..299) return false to "HTTP ${resp.statusCode ?: "—"}"
        return true to (resp.body?.take(4000))
    }

    suspend fun fetchFactoryMac(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): String? {
        val resp = client.authorizedGet(baseUrl, "/api/device/factory_mac", reloginProvider)
        if (!resp.isSuccessfulPayload) return null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        return fields["FactoryMac"] ?: fields["MacAddress"] ?: fields.entries.firstOrNull()?.value
    }

    suspend fun fetchDeviceCapacity(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): List<Pair<String, String>> {
        val resp = client.authorizedGet(baseUrl, "/api/system/devcapacity", reloginProvider)
        if (!resp.isSuccessfulPayload) return emptyList()
        return HuaweiPayloadParser.parseFlatFields(resp.body).entries.map { it.key to it.value }
    }

    suspend fun fetchAdminLoginHistory(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): List<String> {
        val resp = client.authorizedGet(baseUrl, "/api/user/history-login", reloginProvider)
        if (!resp.isSuccessfulPayload) return emptyList()
        val blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(resp.body, "Login")
            .ifEmpty { HuaweiPayloadParser.parseXmlRepeatedBlocks(resp.body, "History") }
        if (blocks.isNotEmpty()) {
            return blocks.map { block ->
                block.entries.joinToString(" • ") { "${it.key}=${it.value}" }
            }
        }
        return HuaweiPayloadParser.parseFlatFields(resp.body).entries.map { "${it.key}: ${it.value}" }
    }

    suspend fun fetchLedStatus(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): Boolean? {
        val resp = client.authorizedGet(baseUrl, "/api/led/appctrlled", reloginProvider)
        if (!resp.isSuccessfulPayload) return null
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        return HiLinkControlParsers.parseFlag(fields["LedEnable"] ?: fields["LedStatus"] ?: fields["Enable"])
    }

    suspend fun setLedEnabled(
        baseUrl: String,
        enabled: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/led/appctrlled", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildLedXml(enabled, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/led/appctrlled", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, if (enabled) "LED включены" else "LED выключены")
    }

    suspend fun fetchSystemLog(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): String? {
        val infoResp = client.authorizedGet(baseUrl, "/api/log/loginfo", reloginProvider)
        val exportResp = client.authorizedGet(baseUrl, "/api/log/logexport", reloginProvider)
        val parts = mutableListOf<String>()
        if (infoResp.isSuccessfulPayload) parts += infoResp.body?.trim().orEmpty()
        if (exportResp.isSuccessfulPayload) parts += exportResp.body?.trim().orEmpty()
        if (parts.isEmpty()) {
            val resp = if (!infoResp.isSuccessfulPayload) infoResp else exportResp
            return if (resp.apiError?.code == "100003" || resp.endpointUnsupported) {
                "Не поддерживается прошивкой"
            } else resp.errorMessage
        }
        return parts.joinToString("\n\n")
    }

    suspend fun setAutoRebootSchedule(
        baseUrl: String,
        enabled: Boolean,
        intervalDays: Int,
        time: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): RouterActionResult {
        val existing = safeFlatGet(baseUrl, "/api/diagnosis/time_reboot", reloginProvider)
        val xml = HiLinkControlXmlBuilders.buildTimeRebootXml(enabled, time, intervalDays, existing)
        val resp = client.authorizedPostXml(baseUrl, "/api/diagnosis/time_reboot", xml, reloginProvider)
        return HiLinkControlParsers.evaluateWriteResponse(resp, "Расписание автоперезагрузки сохранено")
    }

    private suspend fun safeFlatGet(
        baseUrl: String,
        path: String,
        reloginProvider: (suspend () -> Boolean)?
    ): Map<String, String> {
        val resp = client.authorizedGet(baseUrl, path, reloginProvider)
        return if (resp.isSuccessfulPayload) HuaweiPayloadParser.parseFlatFields(resp.body) else emptyMap()
    }

    private fun buildToolResult(toolName: String, resp: com.huawei.routerinspector.hilink.HiLinkHttpResponse): NetworkToolResult {
        if (!resp.reachable) return NetworkToolResult(toolName, false, resp.errorMessage ?: "Роутер недоступен")
        if (resp.apiError != null) return NetworkToolResult(toolName, false, "${resp.apiError.userMessage} (код ${resp.apiError.code})")
        if (!resp.isSuccessfulPayload) return NetworkToolResult(toolName, false, "HTTP ${resp.statusCode ?: "—"}")
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        val pairs = fields.entries.map { it.key to it.value }
        val summary = pairs.take(3).joinToString(" • ") { "${it.first}: ${it.second}" }.ifEmpty { "Выполнено" }
        return NetworkToolResult(toolName, true, summary, pairs)
    }
}
