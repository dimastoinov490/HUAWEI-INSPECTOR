package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.models.ConfidenceStatus
import com.huawei.routerinspector.models.DeviceIdentityInfo
import com.huawei.routerinspector.models.VerifiedField

class DeviceInformationRepository {

    fun parseDeviceInformation(
        responses: Map<String, HiLinkHttpResponse>,
        fallbackInfo: DeviceIdentityInfo,
        isAuthenticated: Boolean
    ): DeviceIdentityInfo {
        val basicResp = responses["/api/device/basic_information"]?.takeIf { it.isSuccessfulPayload }
        val fullResp = responses["/api/device/information"]?.takeIf { it.isSuccessfulPayload }
        val featureResp = responses["/api/device/feature-switch"]?.takeIf { it.isSuccessfulPayload }
        val configResp = responses["/config/device/config.xml"]?.takeIf { it.isSuccessfulPayload }

        val basicMap = HuaweiPayloadParser.parseFlatFields(basicResp?.body)
        val fullMap = HuaweiPayloadParser.parseFlatFields(fullResp?.body)
        val featureMap = HuaweiPayloadParser.parseFlatFields(featureResp?.body)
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

        // Model
        val modelMatch = pickFirst(
            "DeviceName" to fullMap,
            "devicename" to basicMap,
            "model" to configMap,
            "devicename" to configMap
        )
        val modelField = if (modelMatch != null) {
            VerifiedField(
                label = "Модель роутера",
                value = modelMatch.second,
                source = "HiLink API (${modelMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED
            )
        } else {
            fallbackInfo.model
        }

        // Manufacturer
        val mfgMatch = pickFirst(
            "Manufacturer" to fullMap,
            "manufacturer" to basicMap,
            "VendorName" to fullMap
        )
        val manufacturerField = when {
            mfgMatch != null -> VerifiedField(
                label = "Производитель",
                value = mfgMatch.second,
                source = "HiLink API (${mfgMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED
            )
            basicMap.isNotEmpty() || fullMap.isNotEmpty() -> VerifiedField(
                label = "Производитель",
                value = "Huawei",
                source = "Подтверждённый HiLink API",
                confidence = ConfidenceStatus.CONFIRMED
            )
            else -> fallbackInfo.manufacturer
        }

        // Hardware Version
        val hwMatch = pickFirst(
            "HardwareVersion" to fullMap,
            "HardwareVersion" to basicMap,
            "hwversion" to configMap
        )
        val hardwareField = if (hwMatch != null) {
            VerifiedField(
                label = "Аппаратная ревизия",
                value = hwMatch.second,
                source = "HiLink API (${hwMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED
            )
        } else {
            fallbackInfo.hardwareVersion
        }

        // Firmware / Software Version
        val fwMatch = pickFirst(
            "SoftwareVersion" to fullMap,
            "SoftwareVersion" to basicMap,
            "softwareversion" to configMap
        )
        val firmwareField = if (fwMatch != null) {
            VerifiedField(
                label = "Версия прошивки",
                value = fwMatch.second,
                source = "HiLink API (${fwMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED
            )
        } else {
            fallbackInfo.firmwareVersion
        }

        // WebUI Version
        val webUiMatch = pickFirst(
            "WebUIVersion" to fullMap,
            "WebUIVersion" to basicMap,
            "webui" to configMap
        )
        val webUiField = if (webUiMatch != null) {
            VerifiedField(
                label = "Версия WebUI",
                value = webUiMatch.second,
                source = "HiLink API (${webUiMatch.first})",
                confidence = ConfidenceStatus.CONFIRMED
            )
        } else {
            fallbackInfo.webUiVersion
        }

        // IMEI
        val imeiValue = pickFirst("Imei" to fullMap, "IMEI" to fullMap, "imei" to basicMap)?.second
        val imeiField = if (!imeiValue.isNullOrBlank()) {
            VerifiedField("IMEI", imeiValue, "GET /api/device/information", ConfidenceStatus.CONFIRMED)
        } else {
            VerifiedField("IMEI", null, authNote, ConfidenceStatus.UNAVAILABLE)
        }

        // Serial Number
        val serialValue = pickFirst("SerialNumber" to fullMap, "sn" to fullMap, "Serial" to basicMap)?.second
        val serialField = if (!serialValue.isNullOrBlank()) {
            VerifiedField("Серийный номер", serialValue, "GET /api/device/information", ConfidenceStatus.CONFIRMED)
        } else {
            VerifiedField("Серийный номер", null, authNote, ConfidenceStatus.UNAVAILABLE)
        }

        // Identifiers
        val idParts = listOfNotNull(
            pickFirst("ProductFamily" to basicMap, "ProductFamily" to fullMap)?.second?.let { "Family: $it" },
            pickFirst("classify" to basicMap, "Classify" to fullMap)?.second?.let { "Class: $it" },
            pickFirst("workmode" to basicMap, "WorkMode" to fullMap)?.second?.let { "Mode: $it" }
        )
        val identifiersField = if (idParts.isNotEmpty()) {
            VerifiedField("Идентификаторы устройства", idParts.joinToString(" • "), "HiLink Device API", ConfidenceStatus.CONFIRMED)
        } else {
            fallbackInfo.deviceIdentifiers
        }

        // Platform Info
        val platformParts = listOfNotNull(
            pickFirst("SpreadName" to fullMap)?.second,
            pickFirst("MacAddress1" to fullMap)?.second?.let { "MAC: $it" },
            pickFirst("DeviceType" to fullMap)?.second?.let { "Type: $it" },
            fallbackInfo.platformInfo.value
        ).distinct()
        val platformField = if (platformParts.isNotEmpty()) {
            VerifiedField(
                label = "Аппаратная платформа",
                value = platformParts.joinToString(" • "),
                source = if (fullMap.isNotEmpty()) "GET /api/device/information" else fallbackInfo.platformInfo.source,
                confidence = if (fullMap.isNotEmpty()) ConfidenceStatus.CONFIRMED else fallbackInfo.platformInfo.confidence
            )
        } else {
            fallbackInfo.platformInfo
        }

        // Feature switch
        val enabledFeatures = featureMap.entries
            .filter { (_, v) -> v == "1" || v.equals("true", ignoreCase = true) }
            .map { it.key }
        val featureField = when {
            featureMap.isNotEmpty() -> VerifiedField(
                label = "Поддерживаемые функции",
                value = if (enabledFeatures.isNotEmpty()) {
                    enabledFeatures.take(12).joinToString(", ")
                } else {
                    "Параметров: ${featureMap.size}"
                },
                source = "GET /api/device/feature-switch",
                confidence = ConfidenceStatus.CONFIRMED
            )
            else -> VerifiedField("Поддерживаемые функции", null, authNote, ConfidenceStatus.UNAVAILABLE)
        }

        val extras = linkedMapOf<String, String>()
        listOf("Imsi", "Iccid", "Msisdn", "MacAddress1", "MacAddress2", "supportmode", "ProductFamily", "workmode")
            .forEach { key ->
                val v = fullMap[key] ?: basicMap[key]
                if (!v.isNullOrBlank()) {
                    extras[key] = v
                }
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
            serialNumber = serialField,
            deviceIdentifiers = identifiersField,
            platformInfo = platformField,
            featureSummary = featureField,
            extraAttributes = extras,
            overallDetectionStatus = overallStatus
        )
    }
}
