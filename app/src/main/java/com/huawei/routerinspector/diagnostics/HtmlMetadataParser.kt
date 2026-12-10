package com.huawei.routerinspector.diagnostics

import com.huawei.routerinspector.models.ConfidenceStatus
import com.huawei.routerinspector.models.DeviceIdentityInfo
import com.huawei.routerinspector.models.HtmlInspectionResult
import com.huawei.routerinspector.models.HttpHeaderEntry
import com.huawei.routerinspector.models.VerifiedField

object HtmlMetadataParser {

    private val titleRegex = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val metaRegex = Regex("<meta\\s+([^>]+)>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val scriptSrcRegex = Regex("<script[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val attrNameRegex = Regex("name=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val attrPropRegex = Regex("property=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val attrContentRegex = Regex("content=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)

    private val huaweiModelRegex = Regex("\\b(E\\d{4}[a-zA-Z0-9-]*|B\\d{3}[a-zA-Z0-9-]*|H\\d{3}[a-zA-Z0-9-]*|HG\\d{3,4}[a-zA-Z0-9-]*)\\b")
    private val firmwareHintRegex = Regex("(?i)(?:SoftwareVersion|firmware[_\\s-]?version|ver|swver)[\"'\\s:=<>]{1,6}([0-9]{2}\\.[0-9]{3}\\.[0-9]{2}\\.[0-9]{2}\\.[0-9]{2,4})")
    private val webUiHintRegex = Regex("(?i)(?:WebUIVersion|webui[_\\s-]?version|uiver)[\"'\\s:=<>]{1,6}([0-9]{2}\\.[0-9]{3}\\.[0-9]{2}\\.[0-9]{2}\\.[0-9]{2,4})")

    fun parseHtml(
        html: String?,
        finalUrl: String? = null,
        headers: List<HttpHeaderEntry> = emptyList()
    ): HtmlInspectionResult {
        if (html.isNullOrBlank()) {
            return HtmlInspectionResult(
                isHuaweiWebUi = isHuaweiByHeadersOrUrl(headers, finalUrl),
                detectedIndicators = collectHeaderUrlIndicators(headers, finalUrl)
            )
        }

        val title = titleRegex.find(html)?.groupValues?.getOrNull(1)
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val metaTags = linkedMapOf<String, String>()
        metaRegex.findAll(html).forEach { match ->
            val attrs = match.groupValues[1]
            val key = attrNameRegex.find(attrs)?.groupValues?.getOrNull(1)
                ?: attrPropRegex.find(attrs)?.groupValues?.getOrNull(1)
            val content = attrContentRegex.find(attrs)?.groupValues?.getOrNull(1)
            if (!key.isNullOrBlank() && content != null) {
                metaTags[key.trim()] = content.trim()
            }
        }

        val scripts = scriptSrcRegex.findAll(html)
            .mapNotNull { it.groupValues.getOrNull(1)?.trim() }
            .distinct()
            .take(15)
            .toList()

        val indicators = mutableListOf<String>()
        indicators.addAll(collectHeaderUrlIndicators(headers, finalUrl))

        val lowerHtml = html.lowercase()
        val knownMarkers = listOf(
            "huawei" to "Упоминание Huawei в HTML",
            "mobile wifi" to "Маркер Mobile WiFi",
            "hilink" to "Маркер HiLink WebUI",
            "/html/home.html" to "Стандартный путь HiLink /html/home.html",
            "/html/index.html" to "Путь /html/index.html",
            "/api/webserver/" to "Ссылка на HiLink API (/api/webserver/)",
            "csrf_token" to "Механизм CSRF-токенов WebUI",
            "balong" to "Упоминание платформы Balong",
            "emui" to "Маркер интерфейса EMUI Router"
        )
        knownMarkers.forEach { (marker, description) ->
            if (lowerHtml.contains(marker)) {
                indicators.add(description)
            }
        }

        val modelMatches = huaweiModelRegex.findAll(html)
            .map { it.groupValues[1] }
            .distinct()
            .take(3)
            .toList()
        if (modelMatches.isNotEmpty()) {
            indicators.add("Обнаружен паттерн модели: ${modelMatches.joinToString(", ")}")
        }

        val distinctIndicators = indicators.distinct()
        val isHuawei = distinctIndicators.any {
            it.contains("Huawei", ignoreCase = true) ||
                it.contains("HiLink", ignoreCase = true) ||
                it.contains("Mobile WiFi", ignoreCase = true) ||
                it.contains("EMUI", ignoreCase = true)
        }

        val preview = html.trim()
            .replace("\r\n", "\n")
            .take(1200)
            .takeIf { it.isNotEmpty() }

        return HtmlInspectionResult(
            pageTitle = title,
            metaTags = metaTags,
            scriptSources = scripts,
            detectedIndicators = distinctIndicators,
            rawHtmlPreview = preview,
            isHuaweiWebUi = isHuawei
        )
    }

    fun parseXmlTag(xml: String?, tagName: String): String? {
        if (xml.isNullOrBlank()) return null
        val regex = Regex("<$tagName>\\s*([^<]+?)\\s*</$tagName>", RegexOption.IGNORE_CASE)
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun hasHiLinkXmlError(xml: String?): Boolean {
        if (xml.isNullOrBlank()) return false
        return xml.contains("<error>", ignoreCase = true) && xml.contains("<code>", ignoreCase = true)
    }

    fun extractHiLinkErrorCode(xml: String?): String? {
        if (!hasHiLinkXmlError(xml)) return null
        return parseXmlTag(xml, "code")
    }

    fun buildDeviceIdentityInfo(
        html: String?,
        htmlResult: HtmlInspectionResult?,
        headers: List<HttpHeaderEntry>,
        finalUrl: String?,
        basicInfoXml: String?,
        configXml: String?,
        basicInfoBlockedReason: String?
    ): DeviceIdentityInfo {
        val xmlValid = !basicInfoXml.isNullOrBlank() && !hasHiLinkXmlError(basicInfoXml)
        val cfgValid = !configXml.isNullOrBlank() && !hasHiLinkXmlError(configXml)

        // 1. Model
        val xmlModel = if (xmlValid) parseXmlTag(basicInfoXml, "devicename") else null
        val cfgModel = if (cfgValid) parseXmlTag(configXml, "devicename") ?: parseXmlTag(configXml, "model") else null
        val htmlModel = listOfNotNull(
            htmlResult?.pageTitle?.let { huaweiModelRegex.find(it)?.groupValues?.getOrNull(1) },
            html?.let { huaweiModelRegex.find(it)?.groupValues?.getOrNull(1) }
        ).firstOrNull()

        val modelField = when {
            !xmlModel.isNullOrBlank() -> VerifiedField(
                label = "Модель роутера",
                value = xmlModel,
                source = "GET /api/device/basic_information (<devicename>)",
                confidence = ConfidenceStatus.CONFIRMED
            )
            !cfgModel.isNullOrBlank() -> VerifiedField(
                label = "Модель роутера",
                value = cfgModel,
                source = "GET /config/device/config.xml",
                confidence = ConfidenceStatus.CONFIRMED
            )
            !htmlModel.isNullOrBlank() -> VerifiedField(
                label = "Модель роутера",
                value = htmlModel,
                source = "HTML/Title WebUI",
                confidence = ConfidenceStatus.INDIRECT
            )
            basicInfoBlockedReason != null -> VerifiedField(
                label = "Модель роутера",
                value = null,
                source = basicInfoBlockedReason,
                confidence = ConfidenceStatus.UNAVAILABLE
            )
            else -> VerifiedField.unknown("Модель роутера", "Не найдена в публичном HTML и заголовках")
        }

        // 2. Hardware revision
        val xmlHw = if (xmlValid) parseXmlTag(basicInfoXml, "HardwareVersion") else null
        val cfgHw = if (cfgValid) parseXmlTag(configXml, "HardwareVersion") ?: parseXmlTag(configXml, "hwversion") else null
        val hardwareField = when {
            !xmlHw.isNullOrBlank() -> VerifiedField(
                label = "Аппаратная ревизия",
                value = xmlHw,
                source = "GET /api/device/basic_information (<HardwareVersion>)",
                confidence = ConfidenceStatus.CONFIRMED
            )
            !cfgHw.isNullOrBlank() -> VerifiedField(
                label = "Аппаратная ревизия",
                value = cfgHw,
                source = "GET /config/device/config.xml",
                confidence = ConfidenceStatus.CONFIRMED
            )
            basicInfoBlockedReason != null -> VerifiedField(
                label = "Аппаратная ревизия",
                value = null,
                source = basicInfoBlockedReason,
                confidence = ConfidenceStatus.UNAVAILABLE
            )
            else -> VerifiedField.unknown("Аппаратная ревизия", "Не публикуется на главной странице")
        }

        // 3. Firmware version
        val xmlFw = if (xmlValid) parseXmlTag(basicInfoXml, "SoftwareVersion") else null
        val cfgFw = if (cfgValid) parseXmlTag(configXml, "SoftwareVersion") ?: parseXmlTag(configXml, "softwareversion") else null
        val htmlFw = html?.let { firmwareHintRegex.find(it)?.groupValues?.getOrNull(1) }
        val firmwareField = when {
            !xmlFw.isNullOrBlank() -> VerifiedField(
                label = "Версия прошивки",
                value = xmlFw,
                source = "GET /api/device/basic_information (<SoftwareVersion>)",
                confidence = ConfidenceStatus.CONFIRMED
            )
            !cfgFw.isNullOrBlank() -> VerifiedField(
                label = "Версия прошивки",
                value = cfgFw,
                source = "GET /config/device/config.xml",
                confidence = ConfidenceStatus.CONFIRMED
            )
            !htmlFw.isNullOrBlank() -> VerifiedField(
                label = "Версия прошивки",
                value = htmlFw,
                source = "HTML/JS WebUI",
                confidence = ConfidenceStatus.INDIRECT
            )
            basicInfoBlockedReason != null -> VerifiedField(
                label = "Версия прошивки",
                value = null,
                source = basicInfoBlockedReason,
                confidence = ConfidenceStatus.UNAVAILABLE
            )
            else -> VerifiedField.unknown("Версия прошивки", "Не найдена без авторизованного API")
        }

        // 4. WebUI version
        val xmlWebUi = if (xmlValid) parseXmlTag(basicInfoXml, "WebUIVersion") else null
        val cfgWebUi = if (cfgValid) parseXmlTag(configXml, "WebUIVersion") ?: parseXmlTag(configXml, "webui") else null
        val htmlWebUi = html?.let { webUiHintRegex.find(it)?.groupValues?.getOrNull(1) }
        val webUiField = when {
            !xmlWebUi.isNullOrBlank() -> VerifiedField(
                label = "Версия WebUI",
                value = xmlWebUi,
                source = "GET /api/device/basic_information (<WebUIVersion>)",
                confidence = ConfidenceStatus.CONFIRMED
            )
            !cfgWebUi.isNullOrBlank() -> VerifiedField(
                label = "Версия WebUI",
                value = cfgWebUi,
                source = "GET /config/device/config.xml",
                confidence = ConfidenceStatus.CONFIRMED
            )
            !htmlWebUi.isNullOrBlank() -> VerifiedField(
                label = "Версия WebUI",
                value = htmlWebUi,
                source = "HTML/JS WebUI",
                confidence = ConfidenceStatus.INDIRECT
            )
            htmlResult?.isHuaweiWebUi == true -> VerifiedField(
                label = "Версия WebUI",
                value = "Huawei HiLink WebUI (версия не раскрыта)",
                source = finalUrl ?: "HTML WebUI",
                confidence = ConfidenceStatus.INDIRECT
            )
            else -> VerifiedField.unknown("Версия WebUI")
        }

        // 5. Manufacturer
        val serverHeader = headers.firstOrNull { it.name.equals("Server", ignoreCase = true) }?.value
        val manufacturerField = when {
            xmlValid || (htmlResult?.isHuaweiWebUi == true) -> VerifiedField(
                label = "Производитель",
                value = "Huawei",
                source = if (xmlValid) "HiLink XML API" else "Сигнатуры WebUI / заголовки",
                confidence = if (xmlValid) ConfidenceStatus.CONFIRMED else ConfidenceStatus.INDIRECT
            )
            !serverHeader.isNullOrBlank() -> VerifiedField(
                label = "Производитель",
                value = "Не подтверждён (Server: $serverHeader)",
                source = "HTTP Header: Server",
                confidence = ConfidenceStatus.INDIRECT
            )
            else -> VerifiedField.unknown("Производитель")
        }

        // 6. Device identifiers
        val productFamily = if (xmlValid) parseXmlTag(basicInfoXml, "ProductFamily") else null
        val classify = if (xmlValid) parseXmlTag(basicInfoXml, "classify") else null
        val workMode = if (xmlValid) parseXmlTag(basicInfoXml, "workmode") else null
        val idParts = listOfNotNull(
            productFamily?.let { "Family: $it" },
            classify?.let { "Class: $it" },
            workMode?.let { "Mode: $it" }
        )
        val identifiersField = when {
            idParts.isNotEmpty() -> VerifiedField(
                label = "Идентификаторы устройства",
                value = idParts.joinToString(" • "),
                source = "GET /api/device/basic_information",
                confidence = ConfidenceStatus.CONFIRMED
            )
            basicInfoBlockedReason != null -> VerifiedField(
                label = "Идентификаторы устройства",
                value = null,
                source = basicInfoBlockedReason,
                confidence = ConfidenceStatus.UNAVAILABLE
            )
            else -> VerifiedField.unknown("Идентификаторы устройства", "IMEI/Serial требуют авторизованный доступ")
        }

        // 7. Platform info
        val platformHints = mutableListOf<String>()
        if (!serverHeader.isNullOrBlank()) platformHints.add("HTTP Server: $serverHeader")
        if (finalUrl?.contains("/html/home.html", ignoreCase = true) == true) {
            platformHints.add("HiLink WebUI")
        }
        if (htmlResult?.detectedIndicators?.any { it.contains("Balong", ignoreCase = true) } == true) {
            platformHints.add("Упоминание Balong")
        }
        val platformField = when {
            platformHints.isNotEmpty() -> VerifiedField(
                label = "Сведения о платформе",
                value = platformHints.joinToString(" • "),
                source = "HTTP Headers + WebUI",
                confidence = ConfidenceStatus.INDIRECT
            )
            else -> VerifiedField.unknown("Сведения о платформе")
        }

        val overallStatus = when {
            modelField.confidence == ConfidenceStatus.CONFIRMED &&
                firmwareField.confidence == ConfidenceStatus.CONFIRMED ->
                "Подтверждено устройство Huawei (${modelField.value})"
            htmlResult?.isHuaweiWebUi == true ->
                "Обнаружен интерфейс Huawei WebUI (требуется доп. API или авторизация для полных данных)"
            serverHeader != null ->
                "Обнаружен HTTP-сервер ($serverHeader), подтверждённых признаков Huawei нет"
            else ->
                "Устройство не распознано"
        }

        return DeviceIdentityInfo(
            model = modelField,
            hardwareVersion = hardwareField,
            firmwareVersion = firmwareField,
            webUiVersion = webUiField,
            manufacturer = manufacturerField,
            deviceIdentifiers = identifiersField,
            platformInfo = platformField,
            overallDetectionStatus = overallStatus
        )
    }

    private fun isHuaweiByHeadersOrUrl(headers: List<HttpHeaderEntry>, finalUrl: String?): Boolean {
        val urlMatch = finalUrl?.contains("/html/home.html", ignoreCase = true) == true ||
            finalUrl?.contains("/html/index.html", ignoreCase = true) == true
        val headerMatch = headers.any {
            it.value.contains("huawei", ignoreCase = true) ||
                it.value.contains("hilink", ignoreCase = true)
        }
        return urlMatch || headerMatch
    }

    private fun collectHeaderUrlIndicators(
        headers: List<HttpHeaderEntry>,
        finalUrl: String?
    ): List<String> {
        val result = mutableListOf<String>()
        headers.firstOrNull { it.name.equals("Server", ignoreCase = true) }?.let {
            result.add("HTTP Server: ${it.value}")
        }
        if (finalUrl != null && finalUrl.contains("/html/home.html", ignoreCase = true)) {
            result.add("Редирект на /html/home.html (типично для Huawei HiLink)")
        }
        return result
    }
}
