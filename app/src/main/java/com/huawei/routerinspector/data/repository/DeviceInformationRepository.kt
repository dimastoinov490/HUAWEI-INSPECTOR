package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.models.ConfidenceStatus
import com.huawei.routerinspector.models.DeviceIdentityInfo
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.VerifiedField

class DeviceInformationRepository {

    fun parseDeviceInformation(
        responses: Map<String, HiLinkHttpResponse>,
        fallbackInfo: DeviceIdentityInfo,
        isAuthenticated: Boolean
    ): DeviceIdentityInfo {
        val basicResp = responses["/api/device/basic_information"]?.takeIf { it.isSuccessfulPayload }
        val fullResp = responses["/api/device/information"]?.takeIf { it.isSuccessfulPayload }
        val sysDevResp = responses["/api/system/deviceinfo"]?.takeIf { it.isSuccessfulPayload }
        val featureResp = responses["/api/device/feature-switch"]?.takeIf { it.isSuccessfulPayload }
        val moduleResp = responses["/api/global/module-switch"]?.takeIf { it.isSuccessfulPayload }
        val configResp = responses["/config/device/config.xml"]?.takeIf { it.isSuccessfulPayload }

        val basicMap = HuaweiPayloadParser.parseFlatFields(basicResp?.body)
        val fullMap = HuaweiPayloadParser.parseFlatFields(fullResp?.body)
        val sysDevMap = HuaweiPayloadParser.parseFlatFields(sysDevResp?.body)
        val featureMap = HuaweiPayloadParser.parseFlatFields(featureResp?.body)
        val moduleMap = HuaweiPayloadParser.parseFlatFields(moduleResp?.body)
        val configMap = HuaweiPayloadParser.parseFlatFields(configResp?.body)

        fun pickFirst(vararg candidates: Pair<String, Map<String, String>>): Pair<String, String>? {
            for ((key, map) in candidates) {
                val found = map.entries.firstOrNull {
                    it.key.equals(key, ignoreCase = true) && it.value.isNotBlank()
                }
                if (found != null) return found.key to found.value
            }
            return null
        }

        val authNote = if (!isAuthenticated) "Требуется вход администратора" else "Не предоставляется прошивкой"

        val modelMatch = pickFirst(
            "DeviceName" to fullMap,
            "deviceName" to fullMap,
            "devicename" to basicMap,
            "DeviceName" to sysDevMap,
            "model" to configMap,
            "devicename" to configMap
        )
        val modelField = if (modelMatch != null) {
            VerifiedField(
                label = "Модель роутера",
                value = modelMatch.second,
                source = "HiLink API (${modelMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED,
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
        } else {
            fallbackInfo.model
        }

        val mfgMatch = pickFirst(
            "Manufacturer" to fullMap,
            "manufacturer" to basicMap,
            "VendorName" to fullMap,
            "Manufacturer" to sysDevMap
        )
        val manufacturerField = when {
            mfgMatch != null -> VerifiedField(
                label = "Производитель",
                value = mfgMatch.second,
                source = "HiLink API (${mfgMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED,
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            basicMap.isNotEmpty() || fullMap.isNotEmpty() || sysDevMap.isNotEmpty() -> VerifiedField(
                label = "Производитель",
                value = "Huawei",
                source = "Подтверждённый HiLink API",
                confidence = ConfidenceStatus.CONFIRMED,
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            else -> fallbackInfo.manufacturer
        }

        val hwMatch = pickFirst(
            "HardwareVersion" to fullMap,
            "hardWareVersion" to fullMap,
            "HardwareVersion" to basicMap,
            "HardwareVersion" to sysDevMap,
            "hwversion" to configMap
        )
        val hardwareField = if (hwMatch != null) {
            VerifiedField(
                label = "Аппаратная ревизия",
                value = hwMatch.second,
                source = "HiLink API (${hwMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED,
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
        } else {
            fallbackInfo.hardwareVersion
        }

        val fwMatch = pickFirst(
            "SoftwareVersion" to fullMap,
            "softWareVersion" to fullMap,
            "SoftwareVersion" to basicMap,
            "SoftwareVersion" to sysDevMap,
            "softwareversion" to configMap
        )
        val firmwareField = if (fwMatch != null) {
            VerifiedField(
                label = "Версия прошивки",
                value = fwMatch.second,
                source = "HiLink API (${fwMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED,
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
        } else {
            fallbackInfo.firmwareVersion
        }

        val webUiMatch = pickFirst(
            "WebUIVersion" to fullMap,
            "webUIVersion" to fullMap,
            "WebUIVersion" to basicMap,
            "WebUIVersion" to sysDevMap,
            "webui" to configMap
        )
        val webUiField = if (webUiMatch != null) {
            VerifiedField(
                label = "Версия WebUI",
                value = webUiMatch.second,
                source = "HiLink API (${webUiMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED,
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
        } else {
            fallbackInfo.webUiVersion
        }

        val imeiValue = pickFirst(
            "Imei" to fullMap,
            "IMEI" to fullMap,
            "imei" to fullMap,
            "imei" to basicMap,
            "Imei" to sysDevMap
        )?.second
        val imeiField = if (!imeiValue.isNullOrBlank()) {
            VerifiedField("IMEI", imeiValue, "HiLink Device API", ConfidenceStatus.CONFIRMED, ProvenanceTag.CONFIRMED_ON_ROUTER)
        } else {
            VerifiedField("IMEI", null, authNote, ConfidenceStatus.UNAVAILABLE, ProvenanceTag.NOT_ESTABLISHED)
        }

        val imsiValue = pickFirst(
            "Imsi" to fullMap,
            "imsi" to fullMap,
            "IMSI" to fullMap,
            "Imsi" to basicMap,
            "Imsi" to sysDevMap
        )?.second
        val imsiField = if (!imsiValue.isNullOrBlank()) {
            VerifiedField("IMSI", imsiValue, "HiLink Device API", ConfidenceStatus.CONFIRMED, ProvenanceTag.CONFIRMED_ON_ROUTER)
        } else {
            VerifiedField("IMSI", null, authNote, ConfidenceStatus.UNAVAILABLE, ProvenanceTag.NOT_ESTABLISHED)
        }

        val iccidValue = pickFirst(
            "Iccid" to fullMap,
            "iccid" to fullMap,
            "ICCID" to fullMap,
            "Iccid" to basicMap,
            "Iccid" to sysDevMap
        )?.second
        val iccidField = if (!iccidValue.isNullOrBlank()) {
            VerifiedField("ICCID", iccidValue, "HiLink Device API", ConfidenceStatus.CONFIRMED, ProvenanceTag.CONFIRMED_ON_ROUTER)
        } else {
            VerifiedField("ICCID", null, authNote, ConfidenceStatus.UNAVAILABLE, ProvenanceTag.NOT_ESTABLISHED)
        }

        val temperatureValue = pickFirst(
            "Temperature" to fullMap,
            "temperature" to fullMap,
            "DeviceTemperature" to fullMap,
            "devicetemperature" to fullMap,
            "Temperature" to basicMap,
            "Temperature" to sysDevMap,
            "Temp" to fullMap
        )?.second
        val temperatureNote = if (!isAuthenticated) authNote else "Не предоставляется прошивкой"
        val temperatureField = if (!temperatureValue.isNullOrBlank()) {
            VerifiedField("Температура", temperatureValue, "HiLink Device API", ConfidenceStatus.CONFIRMED, ProvenanceTag.CONFIRMED_ON_ROUTER)
        } else {
            VerifiedField("Температура", null, temperatureNote, ConfidenceStatus.UNAVAILABLE, ProvenanceTag.NOT_ESTABLISHED)
        }

        val serialValue = pickFirst(
            "SerialNumber" to fullMap,
            "serialNumber" to fullMap,
            "sn" to fullMap,
            "Serial" to basicMap,
            "SerialNumber" to sysDevMap
        )?.second
        val serialField = if (!serialValue.isNullOrBlank()) {
            VerifiedField("Серийный номер", serialValue, "HiLink Device API", ConfidenceStatus.CONFIRMED, ProvenanceTag.CONFIRMED_ON_ROUTER)
        } else {
            VerifiedField("Серийный номер", null, authNote, ConfidenceStatus.UNAVAILABLE, ProvenanceTag.NOT_ESTABLISHED)
        }

        val idParts = listOfNotNull(
            pickFirst("ProductFamily" to basicMap, "ProductFamily" to fullMap)?.second?.let { "Family: $it" },
            pickFirst("classify" to basicMap, "Classify" to fullMap)?.second?.let { "Class: $it" },
            pickFirst("workmode" to basicMap, "WorkMode" to fullMap)?.second?.let { "Mode: $it" }
        )
        val identifiersField = if (idParts.isNotEmpty()) {
            VerifiedField("Идентификаторы устройства", idParts.joinToString(" • "), "HiLink Device API", ConfidenceStatus.CONFIRMED, ProvenanceTag.CONFIRMED_ON_ROUTER)
        } else {
            fallbackInfo.deviceIdentifiers
        }

        val platformParts = listOfNotNull(
            pickFirst("SpreadName" to fullMap, "SpreadName" to sysDevMap)?.second,
            pickFirst("MacAddress1" to fullMap, "macAddress1" to fullMap)?.second?.let { "MAC: $it" },
            pickFirst("DeviceType" to fullMap, "DeviceType" to sysDevMap)?.second?.let { "Type: $it" },
            fallbackInfo.platformInfo.value
        ).distinct()
        val platformField = if (platformParts.isNotEmpty()) {
            VerifiedField(
                label = "Аппаратная платформа",
                value = platformParts.joinToString(" • "),
                source = if (fullMap.isNotEmpty() || sysDevMap.isNotEmpty()) "HiLink Device API" else fallbackInfo.platformInfo.source,
                confidence = if (fullMap.isNotEmpty() || sysDevMap.isNotEmpty()) ConfidenceStatus.CONFIRMED else fallbackInfo.platformInfo.confidence,
                provenance = if (fullMap.isNotEmpty() || sysDevMap.isNotEmpty()) ProvenanceTag.CONFIRMED_ON_ROUTER else fallbackInfo.platformInfo.provenance
            )
        } else {
            fallbackInfo.platformInfo
        }

        val combinedSwitches = featureMap + moduleMap
        val enabledFeatures = combinedSwitches.entries
            .filter { (_, v) -> v == "1" || v.equals("true", ignoreCase = true) }
            .map { it.key }
        val featureField = when {
            combinedSwitches.isNotEmpty() -> VerifiedField(
                label = "Поддерживаемые функции",
                value = if (enabledFeatures.isNotEmpty()) {
                    enabledFeatures.take(12).joinToString(", ")
                } else {
                    "Параметров: ${combinedSwitches.size}"
                },
                source = "HiLink feature/module switch API",
                confidence = ConfidenceStatus.CONFIRMED,
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            else -> VerifiedField("Поддерживаемые функции", null, authNote, ConfidenceStatus.UNAVAILABLE, ProvenanceTag.NOT_ESTABLISHED)
        }

        val extras = linkedMapOf<String, String>()
        listOf(
            "Imsi", "Iccid", "Msisdn", "Temperature", "MacAddress1", "MacAddress2",
            "supportmode", "supportMode", "ProductFamily", "workmode", "upTime", "uptime"
        ).forEach { key ->
            val v = pickFirst(key to fullMap, key to basicMap, key to sysDevMap)?.second
            if (!v.isNullOrBlank() && !extras.containsKey(key)) {
                extras[key] = v
            }
        }

        val timeRebootMap = HuaweiPayloadParser.parseFlatFields(responses["/api/diagnosis/time_reboot"]?.takeIf { it.isSuccessfulPayload }?.body)
        if (timeRebootMap.isNotEmpty()) {
            extras["Автоперезагрузка"] = timeRebootMap.entries.joinToString(", ") { "${it.key}=${it.value}" }
        }
        val smsMap = HuaweiPayloadParser.parseFlatFields(responses["/api/sms/sms-count"]?.takeIf { it.isSuccessfulPayload }?.body)
        val smsUnread = smsMap.entries.firstOrNull { it.key.equals("LocalUnread", ignoreCase = true) }?.value
        val smsInbox = smsMap.entries.firstOrNull { it.key.equals("LocalInbox", ignoreCase = true) }?.value
        if (smsUnread != null || smsInbox != null) {
            extras["SMS"] = "Непрочитанных: ${smsUnread ?: "—"} / Входящих: ${smsInbox ?: "—"}"
        }

        val overallStatus = when {
            modelField.confidence == ConfidenceStatus.CONFIRMED &&
                firmwareField.confidence == ConfidenceStatus.CONFIRMED ->
                "Подтверждено: ${modelField.value} (${firmwareField.value})"
            modelField.value != null ->
                "Устройство: ${modelField.value}"
            else -> fallbackInfo.overallDetectionStatus
        }

        return DeviceIdentityInfo(
            model = modelField,
            hardwareVersion = hardwareField,
            firmwareVersion = firmwareField,
            webUiVersion = webUiField,
            manufacturer = manufacturerField,
            imei = imeiField,
            imsi = imsiField,
            iccid = iccidField,
            temperature = temperatureField,
            serialNumber = serialField,
            deviceIdentifiers = identifiersField,
            platformInfo = platformField,
            featureSummary = featureField,
            extraAttributes = extras,
            overallDetectionStatus = overallStatus
        )
    }
}
