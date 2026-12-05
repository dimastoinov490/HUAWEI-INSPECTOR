package com.huawei.routerinspector.models

enum class ConfidenceStatus(val labelRu: String) {
    CONFIRMED("Подтверждено"),
    INDIRECT("Косвенно обнаружено"),
    UNKNOWN("Неизвестно"),
    UNAVAILABLE("Недоступно")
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

enum class AuthSessionState(val labelRu: String) {
    LOGGED_OUT("Не авторизован"),
    AUTHENTICATING("Выполняется вход…"),
    AUTHENTICATED("Авторизован"),
    EXPIRED("Сессия истекла"),
    ERROR("Ошибка входа")
}

enum class AuthProtocolKind(val labelRu: String) {
    UNKNOWN("Не определено"),
    HILINK_SHA256_B64("HiLink Token + SHA256/Base64 (type=4)"),
    HILINK_LEGACY_B64("HiLink Token + Base64 (legacy)"),
    HILINK_SCRAM_SHA256("HiLink SCRAM-SHA256"),
    NO_AUTH_REQUIRED("Авторизация не требуется / открытый WebUI"),
    UNSUPPORTED("Неподдерживаемый протокол")
}

enum class ApiAvailabilityStatus(val labelRu: String) {
    AVAILABLE("Доступен"),
    AUTH_REQUIRED("Требуется вход"),
    NOT_FOUND("Не поддерживается"),
    FORBIDDEN("Доступ запрещён"),
    ERROR("Ошибка ответа"),
    NOT_CHECKED("Не проверено")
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

data class WebUiAuthProfile(
    val protocolKind: AuthProtocolKind = AuthProtocolKind.UNKNOWN,
    val tokenEndpoint: String? = null,
    val loginStateEndpoint: String? = null,
    val loginEndpoint: String? = null,
    val logoutEndpoint: String? = null,
    val detectedPasswordType: Int? = null,
    val csrfTokenSource: String? = null,
    val cookieBasedSession: Boolean = false,
    val usernameRequired: Boolean = true,
    val inspectedScripts: List<String> = emptyList(),
    val notes: List<String> = emptyList()
)

data class SessionInfo(
    val state: AuthSessionState = AuthSessionState.LOGGED_OUT,
    val username: String = "admin",
    val activeBaseUrl: String? = null,
    val authProfile: WebUiAuthProfile = WebUiAuthProfile(),
    val lastAuthenticatedAtMillis: Long? = null,
    val lastVerifiedAtMillis: Long? = null,
    val hasSessionCookie: Boolean = false,
    val hasCsrfToken: Boolean = false,
    val statusMessage: String = "Выполните вход с паролем администратора WebUI",
    val errorCode: String? = null,
    val errorDetail: String? = null,
    val rememberCredentialsEnabled: Boolean = false
)

data class CapabilityEntry(
    val groupName: String,
    val status: ApiAvailabilityStatus,
    val detail: String
)

data class DiscoveredApiEndpoint(
    val path: String,
    val groupName: String,
    val format: String,
    val status: ApiAvailabilityStatus,
    val httpCode: Int? = null,
    val apiErrorCode: String? = null,
    val latencyMs: Long? = null,
    val note: String = ""
)

data class DeviceIdentityInfo(
    val model: VerifiedField = VerifiedField.unknown("Модель роутера"),
    val hardwareVersion: VerifiedField = VerifiedField.unknown("Аппаратная ревизия"),
    val firmwareVersion: VerifiedField = VerifiedField.unknown("Версия прошивки"),
    val webUiVersion: VerifiedField = VerifiedField.unknown("Версия WebUI"),
    val manufacturer: VerifiedField = VerifiedField.unknown("Производитель"),
    val imei: VerifiedField = VerifiedField.unknown("IMEI"),
    val serialNumber: VerifiedField = VerifiedField.unknown("Серийный номер"),
    val deviceIdentifiers: VerifiedField = VerifiedField.unknown("Идентификаторы устройства"),
    val platformInfo: VerifiedField = VerifiedField.unknown("Аппаратная платформа"),
    val featureSummary: VerifiedField = VerifiedField.unknown("Поддерживаемые функции"),
    val extraAttributes: Map<String, String> = emptyMap(),
    val overallDetectionStatus: String = "Диагностика не выполнялась"
)

data class MobileNetworkInfo(
    val available: Boolean = false,
    val connectionStatus: String? = null,
    val internetConnected: Boolean? = null,
    val operatorName: String? = null,
    val mcc: String? = null,
    val mnc: String? = null,
    val networkType: String? = null,
    val registrationState: String? = null,
    val simStatus: String? = null,
    val roamingStatus: String? = null,
    val networkMode: String? = null,
    val signalBars: Int? = null,
    val maxSignalBars: Int? = null,
    val sourceNotes: List<String> = emptyList(),
    val unavailableReason: String? = null
)

data class RadioSignalInfo(
    val available: Boolean = false,
    val rssiDbm: Int? = null,
    val rssiRaw: String? = null,
    val rsrpDbm: Int? = null,
    val rsrpRaw: String? = null,
    val rsrqDb: Double? = null,
    val rsrqRaw: String? = null,
    val sinrDb: Double? = null,
    val sinrRaw: String? = null,
    val signalLevelText: String? = null,
    val lteBand: String? = null,
    val channelNumber: String? = null,
    val cellId: String? = null,
    val pci: String? = null,
    val earfcn: String? = null,
    val frequencyInfo: String? = null,
    val bandwidth: String? = null,
    val mode: String? = null,
    val unavailableReason: String? = null
)

data class TrafficStatsInfo(
    val available: Boolean = false,
    val currentDownloadRateBytesPerSec: Long? = null,
    val currentUploadRateBytesPerSec: Long? = null,
    val currentDownloadBytes: Long? = null,
    val currentUploadBytes: Long? = null,
    val totalDownloadBytes: Long? = null,
    val totalUploadBytes: Long? = null,
    val currentConnectSeconds: Long? = null,
    val totalConnectSeconds: Long? = null,
    val monthDownloadBytes: Long? = null,
    val monthUploadBytes: Long? = null,
    val mobileConnectionState: String? = null,
    val unavailableReason: String? = null
)

data class ConnectedClientInfo(
    val hostName: String?,
    val ipAddress: String?,
    val macAddress: String?,
    val connectionType: String?,
    val status: String?,
    val associatedTimeSeconds: Long? = null
)

data class WifiInfo(
    val available: Boolean = false,
    val wifiEnabled: Boolean? = null,
    val ssid: String? = null,
    val frequencyBand: String? = null,
    val channel: String? = null,
    val channelWidth: String? = null,
    val securityMode: String? = null,
    val connectedClientsCount: Int? = null,
    val clients: List<ConnectedClientInfo> = emptyList(),
    val clientsApiStatus: ApiAvailabilityStatus = ApiAvailabilityStatus.NOT_CHECKED,
    val unavailableReason: String? = null
)

data class DiagnosticErrorEntry(
    val source: String,
    val title: String,
    val explanation: String,
    val technicalDetail: String? = null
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
    val sessionInfo: SessionInfo = SessionInfo(),
    val deviceInfo: DeviceIdentityInfo = DeviceIdentityInfo(),
    val mobileNetwork: MobileNetworkInfo = MobileNetworkInfo(),
    val radioSignal: RadioSignalInfo = RadioSignalInfo(),
    val trafficStats: TrafficStatsInfo = TrafficStatsInfo(),
    val wifiInfo: WifiInfo = WifiInfo(),
    val capabilityMatrix: List<CapabilityEntry> = emptyList(),
    val discoveredApis: List<DiscoveredApiEndpoint> = emptyList(),
    val diagnosticErrors: List<DiagnosticErrorEntry> = emptyList(),
    val summaryMessage: String = "Подключитесь к Wi-Fi роутера и запустите диагностику."
)
