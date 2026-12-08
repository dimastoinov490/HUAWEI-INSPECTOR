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
import com.huawei.routerinspector.scanner.CollectedResource
import com.huawei.routerinspector.scanner.ResearchProgress
import com.huawei.routerinspector.scanner.ResearchReport
import com.huawei.routerinspector.scanner.SkippedResource
import com.huawei.routerinspector.scanner.NetworkLogEntry
import com.huawei.routerinspector.scanner.ResearchPackageExporter
import com.huawei.routerinspector.scanner.ResearchReportStore
import com.huawei.routerinspector.scanner.ResearchRunState
import com.huawei.routerinspector.scanner.ResearchStatus
import com.huawei.routerinspector.scanner.WebUiResearchScanner
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthFamily
import com.huawei.routerinspector.models.AuthProtocolKind
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticErrorEntry
import com.huawei.routerinspector.models.DiagnosticFailureCategory
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.DiagnosticStepResult
import com.huawei.routerinspector.models.DiagnosticStepStatus
import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.MonitoringStatusInfo
import com.huawei.routerinspector.models.ProtocolProbeResult
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.RadioSignalInfo
import com.huawei.routerinspector.models.SessionInfo
import com.huawei.routerinspector.models.SpeedSample
import com.huawei.routerinspector.models.TrafficStatsInfo
import com.huawei.routerinspector.models.WifiInfo
import com.huawei.routerinspector.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    private val initialWifiConnected = NetworkUtils.isWifiOrEthernetConnected(appContext)

    val client: HuaweiHiLinkClient get() = hiLinkClient
    suspend fun tryAutoRelogin(): Boolean = authRepository.tryAutoRelogin()
    private val initialGateway = NetworkUtils.detectWifiGatewayIp(appContext)
    private var lastAuthOutcome: HiLinkAuthOutcome? = null

    private val researchReportStore = ResearchReportStore(appContext)
    private val researchPackageExporter = ResearchPackageExporter(appContext)
    private var researchScanner: WebUiResearchScanner? = null
    private var collectedResources: Map<String, CollectedResource> = emptyMap()
    private var collectedNetworkLog: List<NetworkLogEntry> = emptyList()
    private var collectedSkippedResources: List<SkippedResource> = emptyList()

    private val _researchState = MutableStateFlow(ResearchRunState())
    val researchState: StateFlow<ResearchRunState> = _researchState.asStateFlow()

    private val _snapshot = MutableStateFlow(
        DiagnosticSnapshot(
            targetHost = initialGateway ?: "192.168.8.1",
            wifiConnected = initialWifiConnected,
            detectedGatewayIp = initialGateway,
            sessionInfo = sessionManager.sessionInfo.value
        )
    )
    val snapshot: StateFlow<DiagnosticSnapshot> = _snapshot.asStateFlow()

    val sessionInfo: StateFlow<SessionInfo> = authRepository.sessionInfo

    val wifiNetworkState: Flow<NetworkUtils.WifiNetworkState> =
        NetworkUtils.observeWifiGatewayChanges(appContext)

    fun refreshGatewayDetection(): String? {
        val wifiConnected = NetworkUtils.isWifiOrEthernetConnected(appContext)
        val gateway = if (wifiConnected) NetworkUtils.detectWifiGatewayIp(appContext) else null
        _snapshot.update {
            it.copy(
                wifiConnected = wifiConnected,
                detectedGatewayIp = gateway,
                autoGatewayTrackingEnabled = true
            )
        }
        return gateway
    }

    /**
     * Handles live Wi-Fi / gateway transitions without sticking to a stale router IP
     * (e.g. switching between 192.168.1.1 and 192.168.8.1). Returns new host if target switched.
     */
    fun handleWifiNetworkChange(state: NetworkUtils.WifiNetworkState): String? {
        val current = _snapshot.value
        val newGateway = state.gatewayIp
        val shouldSwitchHost = current.autoGatewayTrackingEnabled &&
            !newGateway.isNullOrBlank() &&
            newGateway != current.targetHost

        if (shouldSwitchHost) {
            sessionManager.markLoggedOut(clearSavedVault = false)
            lastAuthOutcome = null
            _snapshot.update {
                it.copy(
                    wifiConnected = state.isWifiConnected,
                    detectedGatewayIp = newGateway,
                    targetHost = newGateway,
                    connectionState = ConnectionState.IDLE,
                    timestampMillis = null,
                    speedHistory = emptyList(),
                    sessionInfo = sessionManager.sessionInfo.value,
                    summaryMessage = "Обнаружена смена Wi-Fi: шлюз $newGateway"
                )
            }
            return newGateway
        } else {
            _snapshot.update {
                it.copy(
                    wifiConnected = state.isWifiConnected,
                    detectedGatewayIp = newGateway
                )
            }
            return null
        }
    }

    fun setAutoGatewayTracking(enabled: Boolean) {
        _snapshot.update { it.copy(autoGatewayTrackingEnabled = enabled) }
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
        val wifiConnected = NetworkUtils.isWifiOrEthernetConnected(appContext)
        val gateway = if (wifiConnected) NetworkUtils.detectWifiGatewayIp(appContext) else null

        _snapshot.update {
            it.copy(
                targetHost = sanitizedHost,
                protocolMode = protocolMode,
                connectionState = ConnectionState.PROBING,
                wifiConnected = wifiConnected,
                detectedGatewayIp = gateway,
                summaryMessage = "Выполняется диагностика $sanitizedHost…"
            )
        }

        val baseProbeSnapshot = routerProbe.inspect(
            host = sanitizedHost,
            protocolScheme = protocolMode,
            detectedGatewayIp = gateway
        ).copy(
            wifiConnected = wifiConnected,
            autoGatewayTrackingEnabled = _snapshot.value.autoGatewayTrackingEnabled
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
            val unreachableSnap = baseProbeSnapshot.copy(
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
                speedHistory = emptyList(),
                wifiInfo = WifiInfo(
                    available = false,
                    unavailableReason = "Роутер недоступен"
                ),
                diagnosticErrors = errors
            )
            _snapshot.value = unreachableSnap.copy(
                diagnosticSteps = buildDiagnosticSteps(unreachableSnap, lastAuthOutcome)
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
        lastAuthOutcome = outcome

        if (outcome is HiLinkAuthOutcome.Success) {
            // A research run that paused on an expired session can now be continued by the user.
            _researchState.update { state ->
                if (state.report?.status == ResearchStatus.PAUSED_SESSION) {
                    state.copy(
                        requiresLogin = false,
                        message = "Сессия восстановлена. Нажмите «Продолжить сканирование»."
                    )
                } else {
                    state
                }
            }
        }

        _snapshot.update { snap ->
            val updated = snap.copy(sessionInfo = sessionManager.sessionInfo.value)
            if (updated.timestampMillis != null) {
                updated.copy(diagnosticSteps = buildDiagnosticSteps(updated, outcome))
            } else {
                updated
            }
        }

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
        lastAuthOutcome = null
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
            _snapshot.update { snap ->
                val updated = snap.copy(
                    sessionInfo = sessionManager.sessionInfo.value,
                    monitoringStatus = MonitoringStatusInfo(available = false),
                    mobileNetwork = MobileNetworkInfo(available = false, unavailableReason = "Сессия завершена"),
                    radioSignal = RadioSignalInfo(available = false, unavailableReason = "Сессия завершена"),
                    trafficStats = TrafficStatsInfo(available = false, unavailableReason = "Сессия завершена"),
                    speedHistory = emptyList(),
                    wifiInfo = WifiInfo(available = false, unavailableReason = "Сессия завершена")
                )
                updated.copy(diagnosticSteps = buildDiagnosticSteps(updated, null))
            }
        }
    }

    /**
     * Full WebUI research that reuses the app's authenticated session (no second login form).
     * Pauses instead of failing when the router ends the session; [resumeResearch] continues it.
     */
    suspend fun startResearch() = runResearch(resume = false)

    suspend fun resumeResearch() = runResearch(resume = true)

    fun currentResearchReport(): ResearchReport? = _researchState.value.report

    suspend fun saveResearchReport(): List<String> = withContext(Dispatchers.IO) {
        val report = _researchState.value.report ?: return@withContext emptyList()
        val files = researchReportStore.save(report)
        _researchState.update { state ->
            state.copy(
                savedFiles = if (files.isEmpty()) state.savedFiles else files,
                message = if (files.isEmpty()) {
                    "Не удалось сохранить файлы отчёта"
                } else {
                    "Отчёт сохранён: ${files.joinToString(" и ")}"
                }
            )
        }
        files
    }

    /** Runs the ZIP build off the main thread: it hashes and compresses every stored body. */
    suspend fun exportResearchPackage(): String? = withContext(Dispatchers.IO) {
        val report = _researchState.value.report ?: return@withContext null
        val snap = _snapshot.value
        val deviceInfo = buildMap<String, String> {
            snap.deviceInfo.model.value?.let { put("model", it) }
            snap.deviceInfo.manufacturer.value?.let { put("manufacturer", it) }
            snap.deviceInfo.firmwareVersion.value?.let { put("firmware", it) }
            snap.deviceInfo.webUiVersion.value?.let { put("webUiVersion", it) }
            put("baseUrl", report.baseUrl)
        }
        val result = researchPackageExporter.export(
            ResearchPackageExporter.Input(
                report = report,
                rawResources = collectedResources,
                networkLog = collectedNetworkLog,
                deviceInfo = deviceInfo,
                skippedResources = collectedSkippedResources
            )
        )
        _researchState.update { state ->
            state.copy(
                // The archive is reported when it exists and reopens, even if some entries failed:
                // a warning is not a reason to hide a ZIP that the user can already share.
                exportedZipPath = if (result.succeeded) result.zipPath else state.exportedZipPath,
                message = when {
                    !result.succeeded ->
                        "ZIP не создан: ${result.errors.joinToString("; ").ifBlank { "архив не открылся" }}"
                    result.complete ->
                        "ZIP создан: ${result.zipPath} (${result.fileCount} файлов, ${result.totalBytes} Б)"
                    else ->
                        "ZIP создан: ${result.zipPath} (${result.fileCount} файлов, ${result.totalBytes} Б). " +
                            "Не всё включено: ${result.incompleteReasons.joinToString("; ")}"
                }
            )
        }
        result.zipPath
    }

    private suspend fun runResearch(resume: Boolean) {
        if (_researchState.value.running) return

        val session = sessionManager.sessionInfo.value
        if (session.state != AuthSessionState.AUTHENTICATED) {
            _researchState.update {
                it.copy(
                    requiresLogin = true,
                    message = "Сканирование работает только в авторизованной сессии. Войдите в роутер и запустите снова."
                )
            }
            return
        }

        val snap = _snapshot.value
        val baseUrl = session.activeBaseUrl
            ?: authRepository.resolveBaseUrl(
                snap.targetHost,
                snap.activeProtocolUsed?.lowercase(),
                snap.protocolMode
            )

        when (authRepository.verifySession(baseUrl)) {
            SessionVerification.UNREACHABLE -> {
                _researchState.update {
                    it.copy(
                        requiresLogin = false,
                        message = "Роутер недоступен по сети. Проверьте подключение к Wi-Fi роутера и повторите запуск: " +
                            "это не ошибка авторизации, сессия сохранена."
                    )
                }
                return
            }
            SessionVerification.EXPIRED -> {
                _researchState.update {
                    it.copy(
                        requiresLogin = true,
                        message = "Сессия роутера завершена. Войдите снова, чтобы запустить или продолжить исследование."
                    )
                }
                return
            }
            SessionVerification.ACTIVE -> Unit
        }

        val resumable = researchScanner?.takeIf { it.hasResumableSession() }
        if (resume && resumable == null) {
            _researchState.update {
                it.copy(
                    requiresLogin = false,
                    message = "Нет приостановленного сканирования. Запустите новое исследование."
                )
            }
            return
        }

        val scanner = resumable ?: WebUiResearchScanner(
            fetch = { path ->
                hiLinkClient.authorizedGet(
                    baseUrl = baseUrl,
                    path = path,
                    reloginProvider = { authRepository.tryAutoRelogin() },
                    timeoutMs = RESEARCH_REQUEST_TIMEOUT_MS,
                    // The research archive needs whole pages/scripts: 2 MB per body instead of the
                    // 128 KB cap used by the diagnostic screens. The scanner keeps the cap and
                    // marks a body truncated only when the router really sent more.
                    maxBytes = WebUiResearchScanner.MAX_RESOURCE_BYTES
                )
            }
        ).also { researchScanner = it }

        _researchState.update {
            it.copy(
                running = true,
                requiresLogin = false,
                message = null,
                progress = ResearchProgress()
            )
        }

        try {
            val onProgress: (ResearchProgress) -> Unit = { progress ->
                _researchState.update { it.copy(progress = progress) }
            }
            val rawReport = if (resume) {
                scanner.resume(onProgress)
            } else {
                scanner.start(baseUrl, onProgress)
            }
            collectedResources = scanner.collectedResources()
            collectedNetworkLog = scanner.networkLog()
            collectedSkippedResources = scanner.skippedResources()
            val report = rawReport.copy(context = buildResearchContext(baseUrl))
            val files = if (
                report.status == ResearchStatus.COMPLETED ||
                report.status == ResearchStatus.PAUSED_SESSION
            ) {
                researchReportStore.save(report)
            } else {
                emptyList()
            }
            _researchState.update {
                it.copy(
                    running = false,
                    report = report,
                    savedFiles = files,
                    requiresLogin = report.status == ResearchStatus.PAUSED_SESSION,
                    message = when (report.status) {
                        ResearchStatus.COMPLETED ->
                            "Прочитано ${report.documents.size} документов, проверено ${report.endpoints.size} путей" +
                                if (files.isEmpty()) "." else ". Отчёт сохранён."
                        ResearchStatus.PAUSED_SESSION ->
                            "Сессия роутера завершилась. Войдите снова и нажмите «Продолжить сканирование»."
                        ResearchStatus.FAILED -> report.note
                        else -> null
                    }
                )
            }
        } finally {
            _researchState.update { it.copy(running = false) }
        }
    }

    private fun buildResearchContext(baseUrl: String): Map<String, String> {
        val snap = _snapshot.value
        val session = sessionManager.sessionInfo.value
        val device = snap.deviceInfo
        return buildMap {
            put("generatedBy", "Huawei Router Inspector — WebUiResearchScanner")
            put("baseUrl", baseUrl)
            put("sessionUser", session.username)
            put("sessionState", session.state.name)
            put(
                "authProtocol",
                "${session.authProfile.family.labelRu} / ${session.authProfile.protocolKind.labelRu}"
            )
            device.model.value?.let { put("model", it) }
            device.manufacturer.value?.let { put("manufacturer", it) }
            device.firmwareVersion.value?.let { put("firmware", it) }
            device.webUiVersion.value?.let { put("webUiVersion", it) }
            put("targetHost", snap.targetHost)
            put("generatedAtLocal", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            put("scope", "HTML, JavaScript, XML/JSON и /api/ пути, доступные после входа")
            put("methods", "GET (только чтение)")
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

        val nowMillis = System.currentTimeMillis()
        val updatedSpeedHistory = if (traffic.available &&
            (traffic.currentDownloadRateBytesPerSec != null || traffic.currentUploadRateBytesPerSec != null)
        ) {
            (baseSnapshot.speedHistory + SpeedSample(
                timestampMillis = nowMillis,
                downloadBytesPerSec = (traffic.currentDownloadRateBytesPerSec ?: 0L).coerceAtLeast(0L),
                uploadBytesPerSec = (traffic.currentUploadRateBytesPerSec ?: 0L).coerceAtLeast(0L)
            )).takeLast(24)
        } else if (!effectiveAuth && !traffic.available) {
            emptyList()
        } else {
            baseSnapshot.speedHistory
        }

        val result = baseSnapshot.copy(
            timestampMillis = nowMillis,
            sessionInfo = currentSession,
            deviceInfo = deviceInfo,
            monitoringStatus = monStatus,
            mobileNetwork = mobileNet,
            radioSignal = radioSignal,
            trafficStats = traffic,
            speedHistory = updatedSpeedHistory,
            wifiInfo = wifiInfo,
            capabilityMatrix = discovery.capabilityMatrix,
            discoveredApis = discovery.discoveredEndpoints,
            diagnosticErrors = combinedErrors,
            summaryMessage = summary
        )
        return result.copy(diagnosticSteps = buildDiagnosticSteps(result, lastAuthOutcome))
    }

    /**
     * Builds the ordered 13-step connection & telemetry diagnostics pipeline (Section 13).
     */
    fun buildDiagnosticSteps(
        snap: DiagnosticSnapshot,
        authOutcome: HiLinkAuthOutcome?
    ): List<DiagnosticStepResult> {
        val isLocalLoopback = snap.targetHost.startsWith("127.0.0.1") || snap.targetHost.startsWith("localhost")
        val reachable = snap.connectionState != ConnectionState.UNREACHABLE &&
            (snap.httpProbe?.reachable == true || snap.httpsProbe?.reachable == true)
        val primaryProbe = snap.httpProbe?.takeIf { it.reachable } ?: snap.httpsProbe?.takeIf { it.reachable }
        val profile = snap.sessionInfo.authProfile
        val session = snap.sessionInfo
        val isAuth = session.state == AuthSessionState.AUTHENTICATED

        // Step 1: Wi-Fi подключение
        val step1 = when {
            snap.wifiConnected == true -> DiagnosticStepResult(
                stepNumber = 1,
                title = "Wi-Fi подключение",
                status = DiagnosticStepStatus.PASS,
                detail = "Подключено к локальной сети Wi-Fi / Ethernet"
            )
            isLocalLoopback -> DiagnosticStepResult(
                stepNumber = 1,
                title = "Wi-Fi подключение",
                status = DiagnosticStepStatus.WARN,
                detail = "Используется локальный тестовый адрес ${snap.targetHost}"
            )
            else -> DiagnosticStepResult(
                stepNumber = 1,
                title = "Wi-Fi подключение",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.WIFI_DISCONNECTED,
                detail = "Активное подключение Wi-Fi к роутеру не обнаружено"
            )
        }

        // Step 2: Определение шлюза
        val step2 = when {
            !snap.detectedGatewayIp.isNullOrBlank() -> DiagnosticStepResult(
                stepNumber = 2,
                title = "Определение шлюза",
                status = DiagnosticStepStatus.PASS,
                detail = "Шлюз: ${snap.detectedGatewayIp} (цель: ${snap.targetHost})"
            )
            snap.targetHost.isNotBlank() && isLocalLoopback -> DiagnosticStepResult(
                stepNumber = 2,
                title = "Определение шлюза",
                status = DiagnosticStepStatus.WARN,
                detail = "Системный шлюз недоступен, используется ${snap.targetHost}"
            )
            else -> DiagnosticStepResult(
                stepNumber = 2,
                title = "Определение шлюза",
                status = DiagnosticStepStatus.WARN,
                category = DiagnosticFailureCategory.WIFI_DISCONNECTED,
                detail = "Шлюз не получен от Wi-Fi; проверяется адрес ${snap.targetHost}"
            )
        }

        // Step 3: Доступность WebUI
        val webUiEndpoint = snap.webUiEndpoints.firstOrNull {
            it.path in listOf("/html/home.html", "/html/index.html", "/") && it.accessible
        }
        val redirect307Probe = listOfNotNull(snap.httpProbe, snap.httpsProbe)
            .firstOrNull { it.statusCode in 300..399 || !it.redirectLocation.isNullOrBlank() }
        val step3 = when {
            !reachable -> DiagnosticStepResult(
                stepNumber = 3,
                title = "Доступность WebUI",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.NETWORK_ERROR,
                detail = snap.diagnosticErrors.firstOrNull()?.explanation ?: "Роутер не отвечает по HTTP/HTTPS"
            )
            primaryProbe?.webUiAccessible == true || snap.htmlInspection?.isHuaweiWebUi == true || webUiEndpoint != null ->
                DiagnosticStepResult(
                    stepNumber = 3,
                    title = "Доступность WebUI",
                    status = DiagnosticStepStatus.PASS,
                    httpCode = primaryProbe?.statusCode,
                    redirectLocation = redirect307Probe?.redirectLocation,
                    detail = buildString {
                        append("${snap.activeProtocolUsed ?: "HTTP"} ${primaryProbe?.statusCode ?: 200}")
                        redirect307Probe?.redirectLocation?.let { append(" (редирект -> $it)") }
                    },
                    provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
                )
            redirect307Probe != null -> DiagnosticStepResult(
                stepNumber = 3,
                title = "Доступность WebUI",
                status = DiagnosticStepStatus.WARN,
                category = DiagnosticFailureCategory.HTTP_307_REDIRECT,
                httpCode = redirect307Probe.statusCode,
                redirectLocation = redirect307Probe.redirectLocation,
                detail = redirect307Probe.redirectDiagnosis ?: "HTTP ${redirect307Probe.statusCode} -> ${redirect307Probe.redirectLocation}"
            )
            else -> DiagnosticStepResult(
                stepNumber = 3,
                title = "Доступность WebUI",
                status = DiagnosticStepStatus.WARN,
                httpCode = primaryProbe?.statusCode,
                detail = "Хост отвечает (HTTP ${primaryProbe?.statusCode ?: "—"}), но Huawei WebUI HTML не подтверждён"
            )
        }

        if (!reachable) {
            return listOf(step1, step2, step3) + (4..13).map { num ->
                DiagnosticStepResult(
                    stepNumber = num,
                    title = stepTitle(num),
                    status = DiagnosticStepStatus.SKIPPED,
                    category = DiagnosticFailureCategory.NETWORK_ERROR,
                    detail = "Пропущено: узел ${snap.targetHost} недоступен"
                )
            }
        }

        // Step 4: Получение SessionID
        val step4 = when {
            session.hasSessionCookie || profile.cookieBasedSession -> DiagnosticStepResult(
                stepNumber = 4,
                title = "Получение SessionID",
                status = DiagnosticStepStatus.PASS,
                httpCode = profile.sesTokInfoStatusCode,
                detail = "SessionID / Cookie получены и активны",
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            profile.family == AuthFamily.HOME -> DiagnosticStepResult(
                stepNumber = 4,
                title = "Получение SessionID",
                status = DiagnosticStepStatus.WARN,
                detail = "Семья HOME выдаёт SessionID после login proof"
            )
            profile.sesTokInfoStatusCode in 300..399 -> DiagnosticStepResult(
                stepNumber = 4,
                title = "Получение SessionID",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.HTTP_307_REDIRECT,
                httpCode = profile.sesTokInfoStatusCode,
                redirectLocation = profile.sesTokInfoRedirectLocation,
                detail = "SesTokInfo вернул HTTP ${profile.sesTokInfoStatusCode} -> ${profile.sesTokInfoRedirectLocation ?: "—"}"
            )
            else -> DiagnosticStepResult(
                stepNumber = 4,
                title = "Получение SessionID",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.SESSION_ID_ERROR,
                httpCode = profile.sesTokInfoStatusCode,
                detail = "Cookie SessionID не выдана роутером"
            )
        }

        // Step 5: Получение CSRF
        val step5 = when {
            session.hasCsrfToken -> DiagnosticStepResult(
                stepNumber = 5,
                title = "Получение CSRF",
                status = DiagnosticStepStatus.PASS,
                httpCode = profile.sesTokInfoStatusCode,
                detail = buildString {
                    append("CSRF-токен получен (${profile.csrfTokenSource ?: "SesTokInfo"})")
                    profile.lowercaseSesTokInfoResult?.let { append(" • sestokinfo: $it") }
                },
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            profile.family == AuthFamily.HOME -> DiagnosticStepResult(
                stepNumber = 5,
                title = "Получение CSRF",
                status = DiagnosticStepStatus.WARN,
                detail = "В семье HOME CSRF может не требоваться до входа"
            )
            profile.sesTokInfoStatusCode in 300..399 -> DiagnosticStepResult(
                stepNumber = 5,
                title = "Получение CSRF",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.HTTP_307_REDIRECT,
                httpCode = profile.sesTokInfoStatusCode,
                redirectLocation = profile.sesTokInfoRedirectLocation,
                detail = "SesTokInfo вернул HTTP ${profile.sesTokInfoStatusCode} -> ${profile.sesTokInfoRedirectLocation ?: "—"}; CSRF-токен не выдан"
            )
            else -> DiagnosticStepResult(
                stepNumber = 5,
                title = "Получение CSRF",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.CSRF_ERROR,
                httpCode = profile.sesTokInfoStatusCode,
                detail = "CSRF-токен (__RequestVerificationToken / TokInfo) не получен"
            )
        }

        // Step 6: Получение state-login
        val stateLoginNote = profile.notes.firstOrNull { it.contains("state-login", ignoreCase = true) }
        val step6 = when {
            profile.family == AuthFamily.MBB -> DiagnosticStepResult(
                stepNumber = 6,
                title = "Получение state-login",
                status = DiagnosticStepStatus.PASS,
                httpCode = 200,
                detail = "extern_password_type=${profile.externPasswordType ?: "—"}, password_type=${profile.detectedPasswordType ?: "—"}, rsapadingtype=${profile.rsaPaddingType ?: "—"}",
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            profile.family == AuthFamily.HOME -> DiagnosticStepResult(
                stepNumber = 6,
                title = "Получение state-login",
                status = DiagnosticStepStatus.WARN,
                detail = "MBB state-login отсутствует (обнаружена семья HOME JSON)"
            )
            stateLoginNote?.contains("307") == true -> DiagnosticStepResult(
                stepNumber = 6,
                title = "Получение state-login",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.HTTP_307_REDIRECT,
                httpCode = 307,
                detail = stateLoginNote
            )
            else -> DiagnosticStepResult(
                stepNumber = 6,
                title = "Получение state-login",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.STATE_LOGIN_ERROR,
                detail = stateLoginNote ?: "Не удалось получить /api/user/state-login"
            )
        }

        // Step 7: Определение протокола
        val step7 = when {
            profile.protocolKind != AuthProtocolKind.UNKNOWN &&
                profile.protocolKind != AuthProtocolKind.UNSUPPORTED &&
                profile.protocolKind != AuthProtocolKind.HOME_LEGACY_JSON ->
                DiagnosticStepResult(
                    stepNumber = 7,
                    title = "Определение протокола",
                    status = DiagnosticStepStatus.PASS,
                    detail = "${profile.family.labelRu} • ${profile.protocolKind.labelRu}",
                    provenance = profile.provenance
                )
            else -> DiagnosticStepResult(
                stepNumber = 7,
                title = "Определение протокола",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.UNSUPPORTED_PROTOCOL,
                detail = "Протокол не подтверждён (${profile.protocolKind.labelRu})",
                provenance = profile.provenance
            )
        }

        // Step 8: Авторизация
        val failOutcome = authOutcome as? HiLinkAuthOutcome.Failure
        val step8 = when {
            isAuth -> DiagnosticStepResult(
                stepNumber = 8,
                title = "Авторизация",
                status = DiagnosticStepStatus.PASS,
                detail = buildString {
                    append("Авторизован (${session.username})")
                    if (session.rsaKeyVerified) append(" • ServerSignature проверена, RSA-ключ получен")
                },
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            failOutcome != null -> {
                val cat = when {
                    failOutcome.isLockedOut -> DiagnosticFailureCategory.LOCKED_OUT
                    failOutcome.isWrongCredentials -> DiagnosticFailureCategory.WRONG_PASSWORD
                    failOutcome.isCsrfError -> DiagnosticFailureCategory.CSRF_ERROR
                    failOutcome.isSessionIdError -> DiagnosticFailureCategory.SESSION_ID_ERROR
                    failOutcome.isHttp307 -> DiagnosticFailureCategory.HTTP_307_REDIRECT
                    failOutcome.isXmlParseError -> DiagnosticFailureCategory.XML_PARSE_ERROR
                    failOutcome.isChallengeResponseError -> DiagnosticFailureCategory.CHALLENGE_RESPONSE_ERROR
                    failOutcome.isUnsupportedProtocol -> DiagnosticFailureCategory.UNSUPPORTED_PROTOCOL
                    failOutcome.isNetworkError -> DiagnosticFailureCategory.NETWORK_ERROR
                    else -> DiagnosticFailureCategory.AUTH_REQUIRED
                }
                DiagnosticStepResult(
                    stepNumber = 8,
                    title = "Авторизация",
                    status = DiagnosticStepStatus.FAIL,
                    category = cat,
                    redirectLocation = failOutcome.redirectLocation,
                    detail = failOutcome.reason
                )
            }
            session.state == AuthSessionState.ERROR -> DiagnosticStepResult(
                stepNumber = 8,
                title = "Авторизация",
                status = DiagnosticStepStatus.FAIL,
                category = when (session.errorCode) {
                    "108006", "108002", "108001" -> DiagnosticFailureCategory.WRONG_PASSWORD
                    "108007" -> DiagnosticFailureCategory.LOCKED_OUT
                    "125001", "125003" -> DiagnosticFailureCategory.CSRF_ERROR
                    "125002", "125004" -> DiagnosticFailureCategory.SESSION_ID_ERROR
                    else -> DiagnosticFailureCategory.AUTH_REQUIRED
                },
                detail = session.errorDetail ?: session.statusMessage
            )
            session.state == AuthSessionState.EXPIRED -> DiagnosticStepResult(
                stepNumber = 8,
                title = "Авторизация",
                status = DiagnosticStepStatus.WARN,
                category = DiagnosticFailureCategory.SESSION_ID_ERROR,
                detail = "Сессия истекла, требуется повторный вход"
            )
            else -> DiagnosticStepResult(
                stepNumber = 8,
                title = "Авторизация",
                status = DiagnosticStepStatus.WARN,
                category = DiagnosticFailureCategory.AUTH_REQUIRED,
                detail = "Гостевой режим (введите пароль для защищённых API)"
            )
        }

        // Step 9: Проверка защищённого API
        val protectedProbe = snap.discoveredApis.firstOrNull { it.path == "/api/device/information" }
            ?: snap.discoveredApis.firstOrNull { it.path == "/api/system/deviceinfo" }
            ?: snap.discoveredApis.firstOrNull { it.path == "/api/monitoring/traffic-statistics" }
        val step9 = when {
            protectedProbe == null || protectedProbe.status == ApiAvailabilityStatus.NOT_CHECKED -> DiagnosticStepResult(
                stepNumber = 9,
                title = "Проверка защищённого API",
                status = DiagnosticStepStatus.SKIPPED,
                category = DiagnosticFailureCategory.AUTH_REQUIRED,
                detail = "Требуется авторизация"
            )
            protectedProbe.status == ApiAvailabilityStatus.AVAILABLE -> DiagnosticStepResult(
                stepNumber = 9,
                title = "Проверка защищённого API",
                status = DiagnosticStepStatus.PASS,
                httpCode = protectedProbe.httpCode,
                detail = "${protectedProbe.path} доступен (${protectedProbe.format})",
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            protectedProbe.status == ApiAvailabilityStatus.REDIRECT_307 -> DiagnosticStepResult(
                stepNumber = 9,
                title = "Проверка защищённого API",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.HTTP_307_REDIRECT,
                httpCode = protectedProbe.httpCode,
                redirectLocation = protectedProbe.redirectLocation,
                detail = protectedProbe.note
            )
            protectedProbe.status == ApiAvailabilityStatus.AUTH_REQUIRED -> DiagnosticStepResult(
                stepNumber = 9,
                title = "Проверка защищённого API",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.AUTH_REQUIRED,
                httpCode = protectedProbe.httpCode,
                detail = protectedProbe.note
            )
            else -> DiagnosticStepResult(
                stepNumber = 9,
                title = "Проверка защищённого API",
                status = DiagnosticStepStatus.WARN,
                category = DiagnosticFailureCategory.ENDPOINT_UNAVAILABLE,
                httpCode = protectedProbe.httpCode,
                detail = protectedProbe.note
            )
        }

        // Step 10: Получение данных устройства
        val devOk = snap.deviceInfo.model.value != null || snap.deviceInfo.imei.value != null
        val step10 = when {
            devOk -> DiagnosticStepResult(
                stepNumber = 10,
                title = "Получение данных устройства",
                status = DiagnosticStepStatus.PASS,
                detail = listOfNotNull(snap.deviceInfo.model.value, snap.deviceInfo.firmwareVersion.value, snap.deviceInfo.imei.value)
                    .joinToString(" • ").ifBlank { "Данные получены" },
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            !isAuth -> DiagnosticStepResult(
                stepNumber = 10,
                title = "Получение данных устройства",
                status = DiagnosticStepStatus.WARN,
                category = DiagnosticFailureCategory.AUTH_REQUIRED,
                detail = "Частичные или недоступные данные без входа"
            )
            else -> DiagnosticStepResult(
                stepNumber = 10,
                title = "Получение данных устройства",
                status = DiagnosticStepStatus.FAIL,
                category = DiagnosticFailureCategory.ENDPOINT_UNAVAILABLE,
                detail = "Эндпоинты устройства не вернули данных"
            )
        }

        // Step 11: Получение сетевых данных
        val step11 = when {
            snap.mobileNetwork.available -> DiagnosticStepResult(
                stepNumber = 11,
                title = "Получение сетевых данных",
                status = DiagnosticStepStatus.PASS,
                detail = listOfNotNull(snap.mobileNetwork.operatorName, snap.mobileNetwork.networkType, snap.mobileNetwork.wanIpAddress)
                    .joinToString(" • ").ifBlank { "Данные сети получены" },
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            !isAuth -> DiagnosticStepResult(
                stepNumber = 11,
                title = "Получение сетевых данных",
                status = DiagnosticStepStatus.SKIPPED,
                category = DiagnosticFailureCategory.AUTH_REQUIRED,
                detail = "Требуется авторизация"
            )
            else -> DiagnosticStepResult(
                stepNumber = 11,
                title = "Получение сетевых данных",
                status = DiagnosticStepStatus.WARN,
                category = DiagnosticFailureCategory.ENDPOINT_UNAVAILABLE,
                detail = snap.mobileNetwork.unavailableReason ?: "Сетевые API недоступны"
            )
        }

        // Step 12: Получение данных Wi-Fi
        val step12 = when {
            snap.wifiInfo.available -> DiagnosticStepResult(
                stepNumber = 12,
                title = "Получение данных Wi-Fi",
                status = DiagnosticStepStatus.PASS,
                detail = listOfNotNull(snap.wifiInfo.ssid, snap.wifiInfo.frequencyBand, snap.wifiInfo.connectedClientsCount?.let { "Клиентов: $it" })
                    .joinToString(" • ").ifBlank { "Данные Wi-Fi получены" },
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            !isAuth -> DiagnosticStepResult(
                stepNumber = 12,
                title = "Получение данных Wi-Fi",
                status = DiagnosticStepStatus.SKIPPED,
                category = DiagnosticFailureCategory.AUTH_REQUIRED,
                detail = "Требуется авторизация"
            )
            else -> DiagnosticStepResult(
                stepNumber = 12,
                title = "Получение данных Wi-Fi",
                status = DiagnosticStepStatus.WARN,
                category = DiagnosticFailureCategory.ENDPOINT_UNAVAILABLE,
                detail = snap.wifiInfo.unavailableReason ?: "Wi-Fi API недоступны"
            )
        }

        // Step 13: Получение статистики
        val step13 = when {
            snap.trafficStats.available -> DiagnosticStepResult(
                stepNumber = 13,
                title = "Получение статистики",
                status = DiagnosticStepStatus.PASS,
                detail = "↓ ${NetworkUtils.formatBytes(snap.trafficStats.totalDownloadBytes)} / ↑ ${NetworkUtils.formatBytes(snap.trafficStats.totalUploadBytes)}",
                provenance = ProvenanceTag.CONFIRMED_ON_ROUTER
            )
            !isAuth -> DiagnosticStepResult(
                stepNumber = 13,
                title = "Получение статистики",
                status = DiagnosticStepStatus.SKIPPED,
                category = DiagnosticFailureCategory.AUTH_REQUIRED,
                detail = "Требуется авторизация"
            )
            else -> DiagnosticStepResult(
                stepNumber = 13,
                title = "Получение статистики",
                status = DiagnosticStepStatus.WARN,
                category = DiagnosticFailureCategory.ENDPOINT_UNAVAILABLE,
                detail = snap.trafficStats.unavailableReason ?: "Статистика трафика недоступна"
            )
        }

        return listOf(step1, step2, step3, step4, step5, step6, step7, step8, step9, step10, step11, step12, step13)
    }

    private fun stepTitle(num: Int): String = when (num) {
        1 -> "Wi-Fi подключение"
        2 -> "Определение шлюза"
        3 -> "Доступность WebUI"
        4 -> "Получение SessionID"
        5 -> "Получение CSRF"
        6 -> "Получение state-login"
        7 -> "Определение протокола"
        8 -> "Авторизация"
        9 -> "Проверка защищённого API"
        10 -> "Получение данных устройства"
        11 -> "Получение сетевых данных"
        12 -> "Получение данных Wi-Fi"
        13 -> "Получение статистики"
        else -> "Шаг $num"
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

    private companion object {
        const val RESEARCH_REQUEST_TIMEOUT_MS = 5_000L
    }
}
