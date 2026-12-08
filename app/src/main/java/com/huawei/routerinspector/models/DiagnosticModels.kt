package com.huawei.routerinspector.models

enum class ProvenanceTag(val labelRu: String, val codeLabel: String) {
    CONFIRMED_IN_DEX("Подтверждено в DEX", "CONFIRMED IN DEX"),
    CONFIRMED_ON_ROUTER("Подтверждено роутером", "CONFIRMED ON ROUTER"),
    HYPOTHESIS("Гипотеза", "HYPOTHESIS"),
    NOT_ESTABLISHED("Не установлено", "NOT ESTABLISHED")
}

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

enum class RefreshIntervalOption(val seconds: Int, val labelRu: String) {
    MANUAL(0, "Вручную"),
    SEC_5(5, "5 сек"),
    SEC_10(10, "10 сек"),
    SEC_30(30, "30 сек"),
    SEC_60(60, "60 сек")
}

enum class ThemeStyleOption(val labelRu: String) {
    DEEP_TECH_NAVY("Тёмно-синяя (Tech)"),
    AMOLED_DARK("AMOLED Чёрная")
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

enum class AuthFamily(val labelRu: String) {
    MBB("MBB (XML)"),
    HOME("HOME (JSON)"),
    UNKNOWN("Не определено")
}

enum class AuthProtocolKind(val labelRu: String) {
    UNKNOWN("Не определено"),
    HILINK_SHA256_B64("MBB Legacy Token + SHA256/Base64 (type=4)"),
    HILINK_LEGACY_B64("MBB Legacy Token + Base64 (type=3)"),
    HILINK_SCRAM_SHA256("MBB SCRAM-SHA256 (extern_password_type=1)"),
    HOME_SCRAM_JSON("HOME SCRAM-SHA256 (JSON)"),
    HOME_LEGACY_JSON("HOME Legacy (JSON)"),
    NO_AUTH_REQUIRED("Сессия активна / без входа"),
    UNSUPPORTED("Неподдерживаемый протокол")
}

enum class ApiAvailabilityStatus(val labelRu: String) {
    AVAILABLE("Доступен"),
    AUTH_REQUIRED("Требуется вход"),
    REDIRECT_307("Редирект 307"),
    NOT_FOUND("Не поддерживается"),
    FORBIDDEN("Доступ запрещён"),
    ERROR("Ошибка ответа"),
    NOT_CHECKED("Не проверено")
}

enum class DiagnosticStepStatus(val labelRu: String) {
    PASS("OK"),
    WARN("Предупреждение"),
    FAIL("Ошибка"),
    SKIPPED("Пропущено"),
    PENDING("Ожидание")
}

enum class DiagnosticFailureCategory(val labelRu: String) {
    NONE("Норма"),
    WIFI_DISCONNECTED("Нет Wi-Fi подключения"),
    NETWORK_ERROR("Сетевая ошибка"),
    HTTP_307_REDIRECT("HTTP 307 перенаправление"),
    SESSION_ID_ERROR("Ошибка SessionID"),
    CSRF_ERROR("Ошибка CSRF-токена"),
    STATE_LOGIN_ERROR("Ошибка state-login"),
    UNSUPPORTED_PROTOCOL("Неподдерживаемый протокол"),
    CHALLENGE_RESPONSE_ERROR("Ошибка challenge-response"),
    WRONG_PASSWORD("Неверный пароль (отклонено роутером)"),
    LOCKED_OUT("Временная блокировка входа"),
    AUTH_REQUIRED("Требуется авторизация"),
    ENDPOINT_UNAVAILABLE("Эндпоинт недоступен"),
    XML_PARSE_ERROR("Ошибка XML/JSON ответа")
}

data class DiagnosticStepResult(
    val stepNumber: Int,
    val title: String,
    val status: DiagnosticStepStatus,
    val category: DiagnosticFailureCategory = DiagnosticFailureCategory.NONE,
    val detail: String,
    val httpCode: Int? = null,
    val redirectLocation: String? = null,
    val provenance: ProvenanceTag? = null
)

data class VerifiedField(
    val label: String,
    val value: String? = null,
    val source: String? = null,
    val confidence: ConfidenceStatus = ConfidenceStatus.UNKNOWN,
    val provenance: ProvenanceTag? = null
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
    val redirectLocation: String? = null,
    val redirectChain: List<String> = emptyList(),
    val cookiesPreservedOnRedirect: Boolean? = null,
    val redirectDiagnosis: String? = null,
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
    val family: AuthFamily = AuthFamily.UNKNOWN,
    val protocolKind: AuthProtocolKind = AuthProtocolKind.UNKNOWN,
    val provenance: ProvenanceTag = ProvenanceTag.HYPOTHESIS,
    val tokenEndpoint: String? = null,
    val loginStateEndpoint: String? = null,
    val loginEndpoint: String? = null,
    val logoutEndpoint: String? = null,
    val detectedPasswordType: Int? = null,
    val externPasswordType: Int? = null,
    val firstLogin: Int? = null,
    val rsaPaddingType: Int? = null,
    val detectedUserName: String? = null,
    val csrfTokenSource: String? = null,
    val cookieBasedSession: Boolean = false,
    val usernameRequired: Boolean = false,
    val sesTokInfoStatusCode: Int? = null,
    val sesTokInfoRedirectLocation: String? = null,
    val lowercaseSesTokInfoResult: String? = null,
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
    val statusMessage: String = "Введите пароль WebUI для подключения к роутеру",
    val errorCode: String? = null,
    val errorDetail: String? = null,
    val remainingAttempts: Int? = null,
    val waitTimeSeconds: Int? = null,
    val lockoutUntilMillis: Long? = null,
    val rsaKeyVerified: Boolean = false,
    val rememberCredentialsEnabled: Boolean = false,
    val authTraceLogs: List<String> = emptyList()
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
    val redirectLocation: String? = null,
    val cookiesPreserved: Boolean? = null,
    val csrfPreserved: Boolean? = null,
    val latencyMs: Long? = null,
    val provenance: ProvenanceTag = ProvenanceTag.HYPOTHESIS,
    val note: String = ""
)

data class DeviceIdentityInfo(
    val model: VerifiedField = VerifiedField.unknown("Модель роутера"),
    val hardwareVersion: VerifiedField = VerifiedField.unknown("Аппаратная ревизия"),
    val firmwareVersion: VerifiedField = VerifiedField.unknown("Версия прошивки"),
    val webUiVersion: VerifiedField = VerifiedField.unknown("Версия WebUI"),
    val manufacturer: VerifiedField = VerifiedField.unknown("Производитель"),
    val imei: VerifiedField = VerifiedField.unknown("IMEI"),
    val imsi: VerifiedField = VerifiedField.unknown("IMSI"),
    val iccid: VerifiedField = VerifiedField.unknown("ICCID"),
    val temperature: VerifiedField = VerifiedField.unknown("Температура"),
    val serialNumber: VerifiedField = VerifiedField.unknown("Серийный номер"),
    val deviceIdentifiers: VerifiedField = VerifiedField.unknown("Идентификаторы устройства"),
    val platformInfo: VerifiedField = VerifiedField.unknown("Аппаратная платформа"),
    val featureSummary: VerifiedField = VerifiedField.unknown("Поддерживаемые функции"),
    val extraAttributes: Map<String, String> = emptyMap(),
    val overallDetectionStatus: String = "Диагностика не выполнялась"
)

data class MonitoringStatusInfo(
    val available: Boolean = false,
    val connectionStatusCode: String? = null,
    val connectionStatusText: String? = null,
    val signalIcon: Int? = null,
    val signalStrength: String? = null,
    val maxSignal: Int? = null,
    val currentNetworkType: String? = null,
    val currentNetworkTypeEx: String? = null,
    val currentServiceDomain: String? = null,
    val currentSysmode: String? = null,
    val simStatus: String? = null,
    val simlockStatus: String? = null,
    val roamingStatus: String? = null,
    val flyMode: Boolean? = null,
    val currentWifiUser: Int? = null,
    val totalWifiUser: Int? = null,
    val uptimeSeconds: Long? = null,
    val batteryLevel: Int? = null,
    val batteryPercent: Int? = null,
    val batteryStatusCode: String? = null,
    val batteryStatusText: String? = null,
    val wanIpAddress: String? = null,
    val wanIpv6Address: String? = null,
    val defaultGateway: String? = null,
    val dnsServers: String? = null,
    val primaryDns: String? = null,
    val secondaryDns: String? = null,
    val msisdn: String? = null,
    val wanAccessType: String? = null,
    val wifiConnectionStatus: String? = null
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
    val serviceDomain: String? = null,
    val sysMode: String? = null,
    val simStatus: String? = null,
    val simLockStatus: String? = null,
    val pinStatus: String? = null,
    val roamingStatus: String? = null,
    val flyMode: Boolean? = null,
    val networkMode: String? = null,
    val wanIpAddress: String? = null,
    val wanIpv6Address: String? = null,
    val defaultGateway: String? = null,
    val primaryDns: String? = null,
    val secondaryDns: String? = null,
    val dnsServers: String? = null,
    val wanAccessType: String? = null,
    val signalBars: Int? = null,
    val maxSignalBars: Int? = null,
    val signalStrengthRaw: String? = null,
    val uptimeSeconds: Long? = null,
    val batteryPercent: Int? = null,
    val batteryLevel: Int? = null,
    val batteryStatusText: String? = null,
    val sourceNotes: List<String> = emptyList(),
    val unavailableReason: String? = null,
    val wifiConnectionStatus: String? = null,
    val mobileDataSwitch: Boolean? = null,
    val apnProfiles: List<String> = emptyList(),
    val accessList: List<String> = emptyList()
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
    val tac: String? = null,
    val lac: String? = null,
    val earfcn: String? = null,
    val frequencyInfo: String? = null,
    val bandwidth: String? = null,
    val mode: String? = null,
    val notConfirmedInDexNote: String = "RSRP/RSRQ/SINR/RSSI/EARFCN/PCI/TAC/LAC/Cell ID не найдены в DEX HiLink 9.0.1.323; отображаются только если роутер отдаёт /api/device/signal.",
    val unavailableReason: String? = null
)

data class DailyTrafficEntry(
    val dateLabel: String,
    val downloadBytes: Long,
    val uploadBytes: Long
) {
    val totalBytes: Long get() = downloadBytes + uploadBytes
}

data class SpeedSample(
    val timestampMillis: Long,
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long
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
    val dayUsedBytes: Long? = null,
    val monthStartDate: String? = null,
    val dataLimitBytes: Long? = null,
    val monthThresholdBytes: Long? = null,
    val turnOffDataSwitch: Boolean? = null,
    val dailyHistory: List<DailyTrafficEntry> = emptyList(),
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
    val totalWifiUserCapacity: Int? = null,
    val clients: List<ConnectedClientInfo> = emptyList(),
    val clientsApiStatus: ApiAvailabilityStatus = ApiAvailabilityStatus.NOT_CHECKED,
    val unavailableReason: String? = null,
    val guestWifiEnabled: Boolean? = null,
    val guestWifiSsid: String? = null,
    val guestWifiDurationMinutes: Int? = null,
    val wpsEnabled: Boolean? = null,
    val macFilterMode: String? = null,
    val macFilterList: List<String> = emptyList()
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
    val wifiConnected: Boolean? = null,
    val detectedGatewayIp: String? = null,
    val autoGatewayTrackingEnabled: Boolean = true,
    val activeProtocolUsed: String? = null,
    val httpProbe: ProtocolProbeResult? = null,
    val httpsProbe: ProtocolProbeResult? = null,
    val webUiEndpoints: List<WebUiEndpointProbe> = emptyList(),
    val htmlInspection: HtmlInspectionResult? = null,
    val sessionInfo: SessionInfo = SessionInfo(),
    val deviceInfo: DeviceIdentityInfo = DeviceIdentityInfo(),
    val monitoringStatus: MonitoringStatusInfo = MonitoringStatusInfo(),
    val mobileNetwork: MobileNetworkInfo = MobileNetworkInfo(),
    val radioSignal: RadioSignalInfo = RadioSignalInfo(),
    val trafficStats: TrafficStatsInfo = TrafficStatsInfo(),
    val speedHistory: List<SpeedSample> = emptyList(),
    val wifiInfo: WifiInfo = WifiInfo(),
    val capabilityMatrix: List<CapabilityEntry> = emptyList(),
    val discoveredApis: List<DiscoveredApiEndpoint> = emptyList(),
    val diagnosticSteps: List<DiagnosticStepResult> = emptyList(),
    val diagnosticErrors: List<DiagnosticErrorEntry> = emptyList(),
    val summaryMessage: String = "Подключитесь к Wi-Fi роутера и запустите диагностику."
)
