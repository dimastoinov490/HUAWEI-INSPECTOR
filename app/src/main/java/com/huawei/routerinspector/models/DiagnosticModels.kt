package com.huawei.routerinspector.models

enum class ConfidenceStatus(val labelRu: String) {
    CONFIRMED("Подтверждено"),
    INDIRECT("Косвенно обнаружено"),
    UNKNOWN("Неизвестно"),
    UNAVAILABLE("Недоступно через текущий интерфейс")
}

enum class ProtocolScheme(val labelRu: String) {
    AUTO("HTTP + HTTPS"),
    HTTP_ONLY("Только HTTP"),
    HTTPS_ONLY("Только HTTPS")
}

enum class ConnectionState(val labelRu: String) {
    IDLE("Ожидание проверки"),
    PROBING("Выполняется опрос…"),
    CONNECTED("Подключено"),
    PARTIAL("Частичный отклик"),
    UNREACHABLE("Роутер недоступен")
}

data class VerifiedField(
    val label: String,
    val value: String? = null,
    val source: String? = null,
    val confidence: ConfidenceStatus = ConfidenceStatus.UNKNOWN
) {
    companion object {
        fun unknown(label: String, note: String? = null): VerifiedField =
            VerifiedField(
                label = label,
                value = null,
                source = note,
                confidence = ConfidenceStatus.UNKNOWN
            )
    }
}

data class HttpHeaderEntry(
    val name: String,
    val value: String
)

data class ProtocolProbeResult(
    val scheme: String,
    val requestUrl: String,
    val reachable: Boolean,
    val statusCode: Int? = null,
    val statusMessage: String? = null,
    val finalUrl: String? = null,
    val redirectChain: List<String> = emptyList(),
    val contentType: String? = null,
    val contentLength: Long? = null,
    val latencyMs: Long? = null,
    val headers: List<HttpHeaderEntry> = emptyList(),
    val webUiAccessible: Boolean = false,
    val bodySnippet: String? = null,
    val errorType: String? = null,
    val errorMessage: String? = null
)

data class WebUiEndpointProbe(
    val path: String,
    val statusCode: Int? = null,
    val accessible: Boolean = false,
    val contentType: String? = null,
    val note: String = ""
)

data class HtmlInspectionResult(
    val pageTitle: String? = null,
    val metaTags: Map<String, String> = emptyMap(),
    val scriptSources: List<String> = emptyList(),
    val detectedIndicators: List<String> = emptyList(),
    val rawHtmlPreview: String? = null,
    val isHuaweiWebUi: Boolean = false
)

data class DeviceIdentityInfo(
    val model: VerifiedField = VerifiedField.unknown("Модель роутера"),
    val hardwareVersion: VerifiedField = VerifiedField.unknown("Аппаратная ревизия"),
    val firmwareVersion: VerifiedField = VerifiedField.unknown("Версия прошивки"),
    val webUiVersion: VerifiedField = VerifiedField.unknown("Версия WebUI"),
    val manufacturer: VerifiedField = VerifiedField.unknown("Производитель"),
    val deviceIdentifiers: VerifiedField = VerifiedField.unknown("Идентификаторы устройства"),
    val platformInfo: VerifiedField = VerifiedField.unknown("Сведения о платформе"),
    val overallDetectionStatus: String = "Диагностика не выполнялась"
)

data class DiagnosticSnapshot(
    val targetHost: String = "192.168.8.1",
    val protocolMode: ProtocolScheme = ProtocolScheme.AUTO,
    val connectionState: ConnectionState = ConnectionState.IDLE,
    val timestampMillis: Long? = null,
    val detectedGatewayIp: String? = null,
    val activeProtocolUsed: String? = null,
    val httpProbe: ProtocolProbeResult? = null,
    val httpsProbe: ProtocolProbeResult? = null,
    val webUiEndpoints: List<WebUiEndpointProbe> = emptyList(),
    val htmlInspection: HtmlInspectionResult? = null,
    val deviceInfo: DeviceIdentityInfo = DeviceIdentityInfo(),
    val summaryMessage: String = "Подключитесь к Wi-Fi роутера и запустите диагностику."
)
