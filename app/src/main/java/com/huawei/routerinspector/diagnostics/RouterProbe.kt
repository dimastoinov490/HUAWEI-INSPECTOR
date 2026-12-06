package com.huawei.routerinspector.diagnostics

import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DeviceIdentityInfo
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProtocolProbeResult
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.models.WebUiEndpointProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

class RouterProbe(
    private val networkProbe: NetworkProbe = NetworkProbe()
) {

    suspend fun inspect(
        host: String,
        protocolScheme: ProtocolScheme,
        detectedGatewayIp: String?
    ): DiagnosticSnapshot = withContext(Dispatchers.IO) {
        val httpDeferred = if (protocolScheme == ProtocolScheme.AUTO || protocolScheme == ProtocolScheme.HTTP_ONLY) {
            async { networkProbe.probeUrl("http", host, "/") }
        } else {
            null
        }

        val httpsDeferred = if (protocolScheme == ProtocolScheme.AUTO || protocolScheme == ProtocolScheme.HTTPS_ONLY) {
            async { networkProbe.probeUrl("https", host, "/") }
        } else {
            null
        }

        val httpResult = httpDeferred?.await()
        val httpsResult = httpsDeferred?.await()

        val primaryResult = selectPrimaryProbe(httpResult, httpsResult)
        val nowMillis = System.currentTimeMillis()

        if (primaryResult == null || !primaryResult.reachable) {
            val errorDetails = listOfNotNull(
                httpResult?.errorMessage?.let { "HTTP: $it" },
                httpsResult?.errorMessage?.let { "HTTPS: $it" }
            ).joinToString(" | ").ifBlank { "Узел $host не отвечает по HTTP/HTTPS" }

            return@withContext DiagnosticSnapshot(
                targetHost = host,
                protocolMode = protocolScheme,
                connectionState = ConnectionState.UNREACHABLE,
                timestampMillis = nowMillis,
                detectedGatewayIp = detectedGatewayIp,
                activeProtocolUsed = null,
                httpProbe = httpResult,
                httpsProbe = httpsResult,
                webUiEndpoints = emptyList(),
                htmlInspection = null,
                deviceInfo = DeviceIdentityInfo(
                    overallDetectionStatus = "Устройство недоступно ($host)"
                ),
                summaryMessage = errorDetails
            )
        }

        val activeScheme = primaryResult.scheme

        // Read-only GET checks for standard WebUI pages and public metadata files
        val homeProbe = async { networkProbe.probeUrl(activeScheme, host, "/html/home.html") }
        val indexProbe = async { networkProbe.probeUrl(activeScheme, host, "/html/index.html") }
        val basicInfoProbe = async { networkProbe.probeUrl(activeScheme, host, "/api/device/basic_information") }
        val configXmlProbe = async { networkProbe.probeUrl(activeScheme, host, "/config/device/config.xml") }

        val homeResult = homeProbe.await()
        val indexResult = indexProbe.await()
        val basicInfoResult = basicInfoProbe.await()
        val configXmlResult = configXmlProbe.await()

        val endpointProbes = listOf(
            buildEndpointProbe("/", primaryResult, "Корневая страница роутера"),
            buildEndpointProbe("/html/home.html", homeResult, "Главная страница Huawei HiLink WebUI"),
            buildEndpointProbe("/html/index.html", indexResult, "Альтернативная точка входа WebUI"),
            buildEndpointProbe("/api/device/basic_information", basicInfoResult, "Публичный XML-интерфейс базовых сведений"),
            buildEndpointProbe("/config/device/config.xml", configXmlResult, "Статический XML-файл конфигурации WebUI")
        )

        val bestHtmlBody = when {
            homeResult.reachable && homeResult.statusCode == 200 && !homeResult.bodySnippet.isNullOrBlank() ->
                homeResult.bodySnippet
            indexResult.reachable && indexResult.statusCode == 200 && !indexResult.bodySnippet.isNullOrBlank() ->
                indexResult.bodySnippet
            else -> primaryResult.bodySnippet
        }

        val htmlInspection = HtmlMetadataParser.parseHtml(
            html = bestHtmlBody,
            finalUrl = primaryResult.finalUrl,
            headers = primaryResult.headers
        )

        val basicXmlBody = basicInfoResult.bodySnippet?.takeIf { basicInfoResult.statusCode == 200 }
        val basicErrorCode = HtmlMetadataParser.extractHiLinkErrorCode(basicXmlBody)
        val basicBlockedReason = when {
            basicErrorCode != null -> "HiLink API вернул код $basicErrorCode (требуется сессия/авторизация)"
            basicInfoResult.statusCode in listOf(401, 403) -> "HTTP ${basicInfoResult.statusCode} (требуется авторизация)"
            basicInfoResult.statusCode == 404 -> "Эндпоинт /api/device/basic_information отсутствует (404)"
            else -> null
        }

        val configXmlBody = configXmlResult.bodySnippet?.takeIf { configXmlResult.statusCode == 200 }

        val deviceInfo = HtmlMetadataParser.buildDeviceIdentityInfo(
            html = bestHtmlBody,
            htmlResult = htmlInspection,
            headers = primaryResult.headers,
            finalUrl = primaryResult.finalUrl,
            basicInfoXml = basicXmlBody,
            configXml = configXmlBody,
            basicInfoBlockedReason = basicBlockedReason
        )

        val connectionState = if (primaryResult.statusCode in 200..399) {
            ConnectionState.CONNECTED
        } else {
            ConnectionState.PARTIAL
        }

        val summary = buildString {
            append("${activeScheme.uppercase()} ${primaryResult.statusCode ?: "—"} за ${primaryResult.latencyMs ?: 0} мс")
            if (htmlInspection.isHuaweiWebUi) {
                append(" • Обнаружен Huawei WebUI")
            }
            deviceInfo.model.value?.let { append(" • Модель: $it") }
            deviceInfo.firmwareVersion.value?.let { append(" • Прошивка: $it") }
        }

        DiagnosticSnapshot(
            targetHost = host,
            protocolMode = protocolScheme,
            connectionState = connectionState,
            timestampMillis = nowMillis,
            detectedGatewayIp = detectedGatewayIp,
            activeProtocolUsed = activeScheme.uppercase(),
            httpProbe = httpResult,
            httpsProbe = httpsResult,
            webUiEndpoints = endpointProbes,
            htmlInspection = htmlInspection,
            deviceInfo = deviceInfo,
            summaryMessage = summary
        )
    }

    private fun selectPrimaryProbe(
        http: ProtocolProbeResult?,
        https: ProtocolProbeResult?
    ): ProtocolProbeResult? {
        val candidates = listOfNotNull(http, https)
        return candidates.firstOrNull { it.reachable && it.statusCode in 200..399 }
            ?: candidates.firstOrNull { it.reachable }
            ?: candidates.firstOrNull()
    }

    private fun buildEndpointProbe(
        path: String,
        result: ProtocolProbeResult,
        defaultNote: String
    ): WebUiEndpointProbe {
        val xmlErr = HtmlMetadataParser.extractHiLinkErrorCode(result.bodySnippet)
        val note = when {
            !result.reachable -> result.errorMessage ?: "Нет ответа"
            xmlErr != null -> "Ответ XML с кодом ограничения $xmlErr"
            result.statusCode == 200 && result.redirectDiagnosis != null ->
                "$defaultNote (${result.redirectDiagnosis})"
            result.statusCode == 200 -> defaultNote
            result.statusCode in 300..399 -> result.redirectDiagnosis
                ?: "HTTP ${result.statusCode} -> ${result.redirectLocation ?: result.finalUrl ?: ""}"
            else -> "HTTP ${result.statusCode ?: "?"} ${result.statusMessage.orEmpty()}".trim()
        }
        val accessible = result.reachable && result.statusCode in 200..299 && xmlErr == null
        return WebUiEndpointProbe(
            path = path,
            statusCode = result.statusCode,
            accessible = accessible,
            contentType = result.contentType,
            note = note
        )
    }
}
