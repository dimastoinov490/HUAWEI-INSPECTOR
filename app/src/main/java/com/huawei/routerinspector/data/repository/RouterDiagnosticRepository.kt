package com.huawei.routerinspector.data.repository

import android.content.Context
import com.huawei.routerinspector.diagnostics.RouterProbe
import com.huawei.routerinspector.hilink.AndroidKeystoreCredentialVault
import com.huawei.routerinspector.hilink.ApiDiscoveryService
import com.huawei.routerinspector.hilink.HiLinkAuthOutcome
import com.huawei.routerinspector.hilink.HuaweiCryptoUtils
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.SavedCredentials
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticErrorEntry
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.MonitoringStatusInfo
import com.huawei.routerinspector.models.ProtocolProbeResult
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.models.RadioSignalInfo
import com.huawei.routerinspector.models.SessionInfo
import com.huawei.routerinspector.models.TrafficStatsInfo
import com.huawei.routerinspector.models.WifiInfo
import com.huawei.routerinspector.utils.NetworkUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class RouterDiagnosticRepository(
    private val appContext: Context,
    private val routerProbe: RouterProbe = RouterProbe(),
    private val sessionManager: HuaweiSessionManager = HuaweiSessionManager(AndroidKeystoreCredentialVault(appContext)),
    private val hiLinkClient: HuaweiHiLinkClient = HuaweiHiLinkClient(sessionManager),
    private val authRepository: HuaweiAuthRepository = HuaweiAuthRepository(hiLinkClient, sessionManager),
    private val apiDiscoveryService: ApiDiscoveryService = ApiDiscoveryService(hiLinkClient),
    private val deviceRepository: DeviceInformationRepository = DeviceInformationRepository(),
    private val networkRepository: NetworkInformationRepository = NetworkInformationRepository(),
    private val wifiRepository: WifiInformationRepository = WifiInformationRepository(),
    private val trafficRepository: TrafficRepository = TrafficRepository()
) {
    private val initialGateway = NetworkUtils.detectWifiGatewayIp(appContext)

    private val _snapshot = MutableStateFlow(
        DiagnosticSnapshot(
            targetHost = initialGateway ?: "192.168.8.1",
            detectedGatewayIp = initialGateway,
            sessionInfo = sessionManager.sessionInfo.value
        )
    )
    val snapshot: StateFlow<DiagnosticSnapshot> = _snapshot.asStateFlow()

    val sessionInfo: StateFlow<SessionInfo> = authRepository.sessionInfo

    fun refreshGatewayDetection(): String? {
        val gateway = NetworkUtils.detectWifiGatewayIp(appContext)
        _snapshot.update { it.copy(detectedGatewayIp = gateway) }
        return gateway
    }

    fun updateTargetHost(host: String) {
        _snapshot.update { it.copy(targetHost = host) }
    }

    fun updateProtocolMode(mode: ProtocolScheme) {
        _snapshot.update { it.copy(protocolMode = mode) }
    }

    fun loadSavedCredentials(): SavedCredentials? = authRepository.loadSavedCredentials()

    fun isRememberCredentialsEnabled(): Boolean = authRepository.isRememberEnabled()

    fun clearSavedCredentials() = authRepository.clearSavedCredentials()

    suspend fun runDiagnostics(rawHost: String, protocolMode: ProtocolScheme) {
        val sanitizedHost = NetworkUtils.sanitizeHost(rawHost)
        val gateway = NetworkUtils.detectWifiGatewayIp(appContext)

        _snapshot.update {
            it.copy(
                targetHost = sanitizedHost,
                protocolMode = protocolMode,
                connectionState = ConnectionState.PROBING,
                detectedGatewayIp = gateway,
                summaryMessage = "Выполняется диагностика $sanitizedHost…"
            )
        }

        val baseProbeSnapshot = routerProbe.inspect(
            host = sanitizedHost,
            protocolScheme = protocolMode,
            detectedGatewayIp = gateway
        )

        val redactedHttp = baseProbeSnapshot.httpProbe?.redactSensitive()
        val redactedHttps = baseProbeSnapshot.httpsProbe?.redactSensitive()
        val redactedHtml = baseProbeSnapshot.htmlInspection?.let { html ->
            html.copy(
                rawHtmlPreview = html.rawHtmlPreview?.let { HuaweiCryptoUtils.redactSensitiveText(it) }
            )
        }

        if (baseProbeSnapshot.connectionState == ConnectionState.UNREACHABLE) {
            val errors = buildUnreachableErrors(sanitizedHost, redactedHttp, redactedHttps)
            _snapshot.value = baseProbeSnapshot.copy(
                httpProbe = redactedHttp,
                httpsProbe = redactedHttps,
                htmlInspection = redactedHtml,
                sessionInfo = sessionManager.sessionInfo.value,
                monitoringStatus = MonitoringStatusInfo(available = false),
                mobileNetwork = MobileNetworkInfo(
                    available = false,
                    unavailableReason = "Роутер недоступен"
                ),
                radioSignal = RadioSignalInfo(
                    available = false,
                    unavailableReason = "Роутер недоступен"
                ),
                trafficStats = TrafficStatsInfo(
                    available = false,
                    unavailableReason = "Роутер недоступен"
                ),
                wifiInfo = WifiInfo(
                    available = false,
                    unavailableReason = "Роутер недоступен"
                ),
                diagnosticErrors = errors
            )
            return
        }

        val activeScheme = baseProbeSnapshot.activeProtocolUsed?.lowercase()
        val baseUrl = authRepository.resolveBaseUrl(sanitizedHost, activeScheme, protocolMode)

        authRepository.inspectAuthCapabilities(baseUrl)
        val isAuthenticated = if (sessionManager.sessionInfo.value.state == AuthSessionState.AUTHENTICATED) {
            authRepository.verifyActiveSession(baseUrl)
        } else {
            false
        }

        val enriched = collectApiTelemetry(
            baseSnapshot = baseProbeSnapshot.copy(
                httpProbe = redactedHttp,
                httpsProbe = redactedHttps,
                htmlInspection = redactedHtml
            ),
            baseUrl = baseUrl,
            isAuthenticated = isAuthenticated
        )
        _snapshot.value = enriched
    }

    /**
     * Lightweight telemetry refresh used by periodic auto-polling when already connected.
     */
    suspend fun refreshTelemetryOnly() {
        val current = _snapshot.value
        if (current.connectionState == ConnectionState.PROBING ||
            current.connectionState == ConnectionState.UNREACHABLE ||
            current.timestampMillis == null
        ) {
            return
        }
        val baseUrl = current.sessionInfo.activeBaseUrl
            ?: authRepository.resolveBaseUrl(current.targetHost, current.activeProtocolUsed?.lowercase(), current.protocolMode)

        val isAuthenticated = sessionManager.sessionInfo.value.state == AuthSessionState.AUTHENTICATED
        val refreshed = collectApiTelemetry(
            baseSnapshot = current,
            baseUrl = baseUrl,
            isAuthenticated = isAuthenticated
        )
        _snapshot.value = refreshed
    }

    suspend fun loginAndInspect(
        rawHost: String,
        protocolMode: ProtocolScheme,
        username: String,
        password: String,
        rememberCredentials: Boolean
    ): HiLinkAuthOutcome {
        val sanitizedHost = NetworkUtils.sanitizeHost(rawHost)
        val currentSnap = _snapshot.value
        val activeScheme = if (currentSnap.targetHost == sanitizedHost) {
            currentSnap.activeProtocolUsed?.lowercase()
        } else {
            null
        }

        val outcome = authRepository.login(
            host = sanitizedHost,
            activeScheme = activeScheme,
            protocolMode = protocolMode,
            username = username,
            password = password,
            rememberCredentials = rememberCredentials
        )

        _snapshot.update { it.copy(sessionInfo = sessionManager.sessionInfo.value) }

        if (outcome is HiLinkAuthOutcome.Success) {
            if (currentSnap.timestampMillis == null ||
                currentSnap.targetHost != sanitizedHost ||
                currentSnap.connectionState == ConnectionState.UNREACHABLE
            ) {
                runDiagnostics(sanitizedHost, protocolMode)
            } else {
                val enriched = collectApiTelemetry(
                    baseSnapshot = _snapshot.value,
                    baseUrl = outcome.baseUrl,
                    isAuthenticated = true
                )
                _snapshot.value = enriched
            }
        }
        return outcome
    }

    suspend fun logoutAndRefresh() {
        authRepository.logout()
        val current = _snapshot.value
        val baseUrl = current.sessionInfo.activeBaseUrl
            ?: authRepository.resolveBaseUrl(current.targetHost, current.activeProtocolUsed?.lowercase(), current.protocolMode)

        if (current.timestampMillis != null && current.connectionState != ConnectionState.UNREACHABLE) {
            val reScanned = collectApiTelemetry(
                baseSnapshot = current,
                baseUrl = baseUrl,
                isAuthenticated = false
            )
            _snapshot.value = reScanned
        } else {
            _snapshot.update {
                it.copy(
                    sessionInfo = sessionManager.sessionInfo.value,
                    monitoringStatus = MonitoringStatusInfo(available = false),
                    mobileNetwork = MobileNetworkInfo(available = false, unavailableReason = "Сессия завершена"),
                    radioSignal = RadioSignalInfo(available = false, unavailableReason = "Сессия завершена"),
                    trafficStats = TrafficStatsInfo(available = false, unavailableReason = "Сессия завершена"),
                    wifiInfo = WifiInfo(available = false, unavailableReason = "Сессия завершена")
                )
            }
        }
    }

    private suspend fun collectApiTelemetry(
        baseSnapshot: DiagnosticSnapshot,
        baseUrl: String,
        isAuthenticated: Boolean
    ): DiagnosticSnapshot {
        val discovery = apiDiscoveryService.discover(
            baseUrl = baseUrl,
            isAuthenticated = isAuthenticated,
            reloginProvider = if (isAuthenticated) ({ authRepository.tryAutoRelogin() }) else null
        )

        val currentSession = sessionManager.sessionInfo.value
        val effectiveAuth = currentSession.state == AuthSessionState.AUTHENTICATED

        val deviceInfo = deviceRepository.parseDeviceInformation(
            responses = discovery.responsesByPath,
            fallbackInfo = baseSnapshot.deviceInfo,
            isAuthenticated = effectiveAuth
        )
        val monStatus = networkRepository.parseMonitoringStatus(discovery.responsesByPath)
        val mobileNet = networkRepository.parseMobileNetworkInfo(
            responses = discovery.responsesByPath,
            isAuthenticated = effectiveAuth
        )
        val radioSignal = networkRepository.parseRadioSignalInfo(
            responses = discovery.responsesByPath,
            isAuthenticated = effectiveAuth
        )
        val traffic = trafficRepository.parseTrafficStats(
            responses = discovery.responsesByPath,
            mobileConnectionStatus = mobileNet.connectionStatus,
            isAuthenticated = effectiveAuth
        )
        val clientsStatus = listOf(
            "/api/wlan/host-list",
            "/api/wlan/station-information",
            "/api/lan/HostInfo",
            "/api/ntwk/lan_host"
        ).mapNotNull { path ->
            discovery.discoveredEndpoints.firstOrNull { it.path == path }?.status
        }.firstOrNull { it == ApiAvailabilityStatus.AVAILABLE }
            ?: discovery.discoveredEndpoints.firstOrNull { it.path == "/api/wlan/host-list" }?.status
            ?: ApiAvailabilityStatus.NOT_CHECKED

        val wifiInfo = wifiRepository.parseWifiInfo(
            responses = discovery.responsesByPath,
            clientsApiStatus = clientsStatus,
            isAuthenticated = effectiveAuth
        )

        val summary = buildString {
            deviceInfo.model.value?.let { append(it) } ?: append(baseSnapshot.targetHost)
            if (effectiveAuth) {
                append(" • Авторизован")
            } else {
                append(" • Гостевой режим")
            }
            mobileNet.networkType?.let { append(" • $it") }
            mobileNet.operatorName?.let { append(" ($it)") }
        }

        val combinedErrors = buildList {
            if (baseSnapshot.httpProbe?.reachable == false && baseSnapshot.httpsProbe?.reachable == true) {
                add(
                    DiagnosticErrorEntry(
                        source = "HTTP (порт 80)",
                        title = "HTTP недоступен, используется HTTPS",
                        explanation = baseSnapshot.httpProbe.errorMessage ?: "Порт 80 не отвечает"
                    )
                )
            }
            addAll(discovery.errors)
        }

        return baseSnapshot.copy(
            timestampMillis = System.currentTimeMillis(),
            sessionInfo = currentSession,
            deviceInfo = deviceInfo,
            monitoringStatus = monStatus,
            mobileNetwork = mobileNet,
            radioSignal = radioSignal,
            trafficStats = traffic,
            wifiInfo = wifiInfo,
            capabilityMatrix = discovery.capabilityMatrix,
            discoveredApis = discovery.discoveredEndpoints,
            diagnosticErrors = combinedErrors,
            summaryMessage = summary
        )
    }

    private fun buildUnreachableErrors(
        host: String,
        httpProbe: ProtocolProbeResult?,
        httpsProbe: ProtocolProbeResult?
    ): List<DiagnosticErrorEntry> {
        val list = mutableListOf<DiagnosticErrorEntry>()
        if (httpProbe != null && !httpProbe.reachable) {
            list.add(
                DiagnosticErrorEntry(
                    source = "HTTP://$host",
                    title = "Не удалось подключиться по HTTP",
                    explanation = httpProbe.errorMessage ?: "Роутер не отвечает по HTTP",
                    technicalDetail = httpProbe.errorType
                )
            )
        }
        if (httpsProbe != null && !httpsProbe.reachable) {
            list.add(
                DiagnosticErrorEntry(
                    source = "HTTPS://$host",
                    title = "Не удалось подключиться по HTTPS",
                    explanation = httpsProbe.errorMessage ?: "Роутер не отвечает по HTTPS",
                    technicalDetail = httpsProbe.errorType
                )
            )
        }
        return list
    }

    private fun ProtocolProbeResult.redactSensitive(): ProtocolProbeResult {
        return copy(
            headers = HuaweiCryptoUtils.redactHeaders(headers),
            bodySnippet = bodySnippet?.let { HuaweiCryptoUtils.redactSensitiveText(it) }
        )
    }
}
