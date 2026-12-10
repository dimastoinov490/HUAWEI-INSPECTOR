package com.huawei.routerinspector.ui

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huawei.routerinspector.backup.BackupByteDiff
import com.huawei.routerinspector.backup.BackupComparison
import com.huawei.routerinspector.backup.BackupComparisonResult
import com.huawei.routerinspector.backup.BackupContainer
import com.huawei.routerinspector.backup.BackupEntry
import com.huawei.routerinspector.backup.BackupKind
import com.huawei.routerinspector.backup.BackupLibraryStore
import com.huawei.routerinspector.backup.BackupReportExporter
import com.huawei.routerinspector.backup.IntegrityVerdict
import com.huawei.routerinspector.backup.NvramAnalysis
import com.huawei.routerinspector.backup.NvramBackupAnalyzer
import com.huawei.routerinspector.data.repository.HiLinkControlParsers
import com.huawei.routerinspector.data.repository.HuaweiAuthRepository
import com.huawei.routerinspector.data.repository.RouterActionResult
import com.huawei.routerinspector.data.repository.RouterControlRepository
import com.huawei.routerinspector.data.repository.LteBandMask
import com.huawei.routerinspector.data.repository.RouterControlState
import com.huawei.routerinspector.data.repository.RouterDiagnosticRepository
import com.huawei.routerinspector.data.repository.TrafficLimitSettings
import com.huawei.routerinspector.firmware.FileFirmwareHistoryStore
import com.huawei.routerinspector.firmware.FileFirmwareRepository
import com.huawei.routerinspector.firmware.FirmwareAnalysisResult
import com.huawei.routerinspector.firmware.FirmwareAnalyzer
import com.huawei.routerinspector.firmware.FirmwareByteSource
import com.huawei.routerinspector.firmware.FirmwareComparison
import com.huawei.routerinspector.firmware.FirmwareComparisonResult
import com.huawei.routerinspector.firmware.FirmwareDeviceContext
import com.huawei.routerinspector.firmware.FirmwareHashCalculator
import com.huawei.routerinspector.firmware.FirmwareHistoryEntry
import com.huawei.routerinspector.firmware.FirmwareStreamAnalyzer
import com.huawei.routerinspector.monitor.ClientEvent
import com.huawei.routerinspector.monitor.ClientEventStore
import com.huawei.routerinspector.monitor.ClientMonitor
import com.huawei.routerinspector.monitor.ClientRowMapper
import com.huawei.routerinspector.monitor.ClientUpdate
import com.huawei.routerinspector.monitor.FileClientEventStore
import com.huawei.routerinspector.monitor.FileSignalHistoryStore
import com.huawei.routerinspector.monitor.FileTrafficHistoryStore
import com.huawei.routerinspector.monitor.MonitorInterval
import com.huawei.routerinspector.monitor.SignalHistoryRecorder
import com.huawei.routerinspector.monitor.SignalHistoryTools
import com.huawei.routerinspector.monitor.SignalSample
import com.huawei.routerinspector.monitor.SignalSampleFactory
import com.huawei.routerinspector.monitor.TrafficCounters
import com.huawei.routerinspector.monitor.TrafficHistoryRecorder
import com.huawei.routerinspector.monitor.TrafficSample
import com.huawei.routerinspector.monitor.TrafficStep
import com.huawei.routerinspector.hilink.AndroidKeystoreCredentialVault
import com.huawei.routerinspector.hilink.HiLinkAuthOutcome
import com.huawei.routerinspector.hilink.HuaweiCryptoUtils
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.scanner.WebUiResearchScanner as FullWebUiResearchScanner
import com.huawei.routerinspector.scanner.ResearchPackageExporter
import com.huawei.routerinspector.scanner.ResearchReportStore
import com.huawei.routerinspector.scanner.ResearchRunState
import com.huawei.routerinspector.scanner.ResearchStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.models.RefreshIntervalOption
import com.huawei.routerinspector.models.ThemeStyleOption
import com.huawei.routerinspector.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

class RouterInspectorViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val sessionManager = HuaweiSessionManager(AndroidKeystoreCredentialVault(application.applicationContext))
    private val hiLinkClient = HuaweiHiLinkClient(sessionManager)
    private val authRepository = HuaweiAuthRepository(hiLinkClient, sessionManager)
    private val repository = RouterDiagnosticRepository(
        appContext = application.applicationContext,
        sessionManager = sessionManager,
        hiLinkClient = hiLinkClient,
        authRepository = authRepository
    )
    private val controlRepository = RouterControlRepository(hiLinkClient)
    private var fullResearchScanner: FullWebUiResearchScanner? = null
    private var fullResearchJob: Job? = null
    private val firmwareAnalyzer = FirmwareAnalyzer()
    private val firmwareRepository = FileFirmwareRepository(
        FileFirmwareHistoryStore(File(application.filesDir, "firmware_history.txt"))
    )

    private val filesDir: File = application.filesDir
    private val signalRecorder = SignalHistoryRecorder(
        FileSignalHistoryStore(File(filesDir, "signal_history.txt"))
    )
    private val trafficRecorder = TrafficHistoryRecorder(
        FileTrafficHistoryStore(File(filesDir, "traffic_history.txt"))
    )
    private val clientMonitor = ClientMonitor()
    private val clientEventStore: ClientEventStore =
        FileClientEventStore(File(filesDir, "client_events.txt"))

    val snapshot: StateFlow<DiagnosticSnapshot> = repository.snapshot

    private val _controlState = MutableStateFlow(RouterControlState())
    val controlState: StateFlow<RouterControlState> = _controlState.asStateFlow()

    private val _actionFeedback = MutableStateFlow<String?>(null)
    val actionFeedback: StateFlow<String?> = _actionFeedback.asStateFlow()

    private val _researchRunState = MutableStateFlow(ResearchRunState())
    val researchRunState: StateFlow<ResearchRunState> = _researchRunState.asStateFlow()

    private val _firmwareAnalysis = MutableStateFlow<FirmwareAnalysisResult?>(null)
    val firmwareAnalysis: StateFlow<FirmwareAnalysisResult?> = _firmwareAnalysis.asStateFlow()

    private val _firmwareHistory = MutableStateFlow<List<FirmwareHistoryEntry>>(emptyList())
    val firmwareHistory: StateFlow<List<FirmwareHistoryEntry>> = _firmwareHistory.asStateFlow()

    private val _isAnalyzingFirmware = MutableStateFlow(false)
    val isAnalyzingFirmware: StateFlow<Boolean> = _isAnalyzingFirmware.asStateFlow()

    private val _firmwareComparison = MutableStateFlow<FirmwareComparisonResult?>(null)
    val firmwareComparison: StateFlow<FirmwareComparisonResult?> = _firmwareComparison.asStateFlow()

    private val _signalSamples = MutableStateFlow(signalRecorder.load())
    val signalSamples: StateFlow<List<SignalSample>> = _signalSamples.asStateFlow()

    private val _signalEvents = MutableStateFlow(SignalHistoryTools.events(_signalSamples.value))
    val signalEvents: StateFlow<List<com.huawei.routerinspector.monitor.SignalEvent>> = _signalEvents.asStateFlow()

    private val _signalLastSampleAt = MutableStateFlow(_signalSamples.value.lastOrNull()?.timestampMillis)
    val signalLastSampleAt: StateFlow<Long?> = _signalLastSampleAt.asStateFlow()

    private val _monitorInterval = MutableStateFlow(loadMonitorInterval())
    val monitorInterval: StateFlow<MonitorInterval> = _monitorInterval.asStateFlow()

    private val _trafficHistory = MutableStateFlow(trafficRecorder.load())
    val trafficHistory: StateFlow<List<TrafficSample>> = _trafficHistory.asStateFlow()

    private val _clientUpdate = MutableStateFlow(
        ClientUpdate(
            activeClients = emptyList(),
            knownClients = emptyList(),
            events = emptyList(),
            invalidRows = 0,
            sourceNote = ClientMonitor.DEFAULT_SOURCE
        )
    )
    val clientUpdate: StateFlow<ClientUpdate> = _clientUpdate.asStateFlow()

    private val _clientEvents = MutableStateFlow(clientEventStore.load())
    val clientEvents: StateFlow<List<ClientEvent>> = _clientEvents.asStateFlow()


    private val _hostInput = MutableStateFlow(repository.snapshot.value.targetHost)
    val hostInput: StateFlow<String> = _hostInput.asStateFlow()

    private val _hostError = MutableStateFlow<String?>(null)
    val hostError: StateFlow<String?> = _hostError.asStateFlow()

    private val _selectedProtocol = MutableStateFlow(ProtocolScheme.AUTO)
    val selectedProtocol: StateFlow<ProtocolScheme> = _selectedProtocol.asStateFlow()

    private val _usernameInput = MutableStateFlow("admin")
    val usernameInput: StateFlow<String> = _usernameInput.asStateFlow()

    private val _passwordInput = MutableStateFlow("")
    val passwordInput: StateFlow<String> = _passwordInput.asStateFlow()

    private val _rememberCredentials = MutableStateFlow(false)
    val rememberCredentials: StateFlow<Boolean> = _rememberCredentials.asStateFlow()

    private val _isLoggingIn = MutableStateFlow(false)
    val isLoggingIn: StateFlow<Boolean> = _isLoggingIn.asStateFlow()

    private val _showLoginDialog = MutableStateFlow(false)
    val showLoginDialog: StateFlow<Boolean> = _showLoginDialog.asStateFlow()

    private val _refreshInterval = MutableStateFlow(loadRefreshInterval())
    val refreshInterval: StateFlow<RefreshIntervalOption> = _refreshInterval.asStateFlow()

    private val _themeStyle = MutableStateFlow(loadThemeStyle())
    val themeStyle: StateFlow<ThemeStyleOption> = _themeStyle.asStateFlow()

    private val _lockoutRemainingSeconds = MutableStateFlow(0L)
    val lockoutRemainingSeconds: StateFlow<Long> = _lockoutRemainingSeconds.asStateFlow()

    private var autoRefreshJob: Job? = null
    private var lockoutTickerJob: Job? = null
    private var firmwareAnalysisJob: Job? = null

    init {
        runCatching { clientMonitor.restoreEvents(clientEventStore.load()) }
        val rememberEnabled = repository.isRememberCredentialsEnabled()
        _rememberCredentials.value = rememberEnabled
        if (rememberEnabled) {
            repository.loadSavedCredentials()?.let { saved ->
                if (saved.host.isNotBlank()) {
                    _hostInput.value = saved.host
                    repository.updateTargetHost(saved.host)
                }
                if (saved.username.isNotBlank()) {
                    _usernameInput.value = saved.username
                }
                _passwordInput.value = saved.password
            }
        }
        viewModelScope.launch {
            snapshot.collect { snap ->
                val until = snap.sessionInfo.lockoutUntilMillis
                if (until != null && until > System.currentTimeMillis()) {
                    startLockoutTicker(until)
                } else {
                    lockoutTickerJob?.cancel()
                    _lockoutRemainingSeconds.value = 0L
                }
            }
        }
        viewModelScope.launch {
            snapshot.collect { snap ->
                recordMonitorData(snap)
            }
        }
        viewModelScope.launch {
            repository.wifiNetworkState.collect { wifiState ->
                val switchedHost = repository.handleWifiNetworkChange(wifiState)
                if (!switchedHost.isNullOrBlank()) {
                    _hostInput.value = switchedHost
                    _hostError.value = null
                    repository.runDiagnostics(switchedHost, _selectedProtocol.value)
                }
            }
        }
        restartAutoRefreshLoop()
    }

    fun openLoginDialog() {
        _showLoginDialog.value = true
    }

    fun dismissLoginDialog() {
        _showLoginDialog.value = false
    }

    fun onHostInputChanged(newValue: String) {
        _hostInput.value = newValue
        val sanitized = NetworkUtils.sanitizeHost(newValue)
        val detected = snapshot.value.detectedGatewayIp
        if (!detected.isNullOrBlank() && sanitized != detected) {
            repository.setAutoGatewayTracking(false)
        }
        if (_hostError.value != null && NetworkUtils.isValidHostOrIp(newValue)) {
            _hostError.value = null
        }
    }

    fun applyHostPreset(host: String) {
        _hostInput.value = host
        _hostError.value = null
        repository.setAutoGatewayTracking(host == snapshot.value.detectedGatewayIp)
        repository.updateTargetHost(host)
    }

    fun onProtocolSelected(protocolScheme: ProtocolScheme) {
        _selectedProtocol.value = protocolScheme
        repository.updateProtocolMode(protocolScheme)
    }

    fun onUsernameChanged(value: String) {
        _usernameInput.value = value
    }

    fun onPasswordChanged(value: String) {
        _passwordInput.value = value
    }

    fun onRememberCredentialsChanged(enabled: Boolean) {
        _rememberCredentials.value = enabled
        if (!enabled) {
            repository.clearSavedCredentials()
        }
    }

    fun clearSavedCredentials() {
        repository.clearSavedCredentials()
        _rememberCredentials.value = false
        _passwordInput.value = ""
    }

    fun setRefreshInterval(option: RefreshIntervalOption) {
        _refreshInterval.value = option
        prefs.edit().putString(KEY_REFRESH_INTERVAL, option.name).apply()
        restartAutoRefreshLoop()
    }

    fun setThemeStyle(option: ThemeStyleOption) {
        _themeStyle.value = option
        prefs.edit().putString(KEY_THEME_STYLE, option.name).apply()
    }

    fun refreshGateway() {
        val detected = repository.refreshGatewayDetection()
        if (!detected.isNullOrBlank()) {
            _hostInput.value = detected
            _hostError.value = null
            repository.updateTargetHost(detected)
        }
    }

    fun runDiagnostics() {
        val currentState = snapshot.value.connectionState
        if (currentState == ConnectionState.PROBING) return

        val rawHost = _hostInput.value
        if (!NetworkUtils.isValidHostOrIp(rawHost)) {
            _hostError.value = "Укажите корректный IPv4-адрес или имя хоста (например, 192.168.8.1)"
            return
        }

        val sanitized = NetworkUtils.sanitizeHost(rawHost)
        _hostInput.value = sanitized
        _hostError.value = null

        viewModelScope.launch {
            repository.runDiagnostics(sanitized, _selectedProtocol.value)
            refreshControlStateInternal()
        }
    }

    fun login() {
        if (_isLoggingIn.value || _lockoutRemainingSeconds.value > 0L) return
        val rawHost = _hostInput.value
        if (!NetworkUtils.isValidHostOrIp(rawHost)) {
            _hostError.value = "Укажите корректный IPv4-адрес или имя хоста (например, 192.168.8.1)"
            return
        }
        val sanitized = NetworkUtils.sanitizeHost(rawHost)
        _hostInput.value = sanitized
        _hostError.value = null

        val user = _usernameInput.value.trim().ifEmpty { "admin" }
        val pass = _passwordInput.value
        val remember = _rememberCredentials.value

        viewModelScope.launch {
            _isLoggingIn.value = true
            try {
                val outcome = repository.loginAndInspect(
                    rawHost = sanitized,
                    protocolMode = _selectedProtocol.value,
                    username = user,
                    password = pass,
                    rememberCredentials = remember
                )
                if (outcome is HiLinkAuthOutcome.Success) {
                    _showLoginDialog.value = false
                    if (!remember) {
                        _passwordInput.value = ""
                    }
                    refreshControlStateInternal()
                }
            } finally {
                _isLoggingIn.value = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logoutAndRefresh()
            _controlState.value = RouterControlState()
            if (!_rememberCredentials.value) {
                _passwordInput.value = ""
            }
        }
    }

    fun consumeActionFeedback() {
        _actionFeedback.value = null
    }

    fun toggleMobileData(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setMobileDataEnabled(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { it.copy(mobileDataEnabled = enabled) }
                    repository.refreshTelemetryOnly()
                }
            }
    }

    fun toggleWifi(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setWifiEnabled(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    repository.refreshTelemetryOnly()
                }
            }
    }

    fun rebootRouter() = runControlCommand { baseUrl ->
        controlRepository.rebootRouter(baseUrl) { authRepository.tryAutoRelogin() }
    }

    fun shutdownRouter() = runControlCommand { baseUrl ->
        controlRepository.shutdownRouter(baseUrl) { authRepository.tryAutoRelogin() }
    }

    fun setTimeReboot(enabled: Boolean, time: String) = runControlCommand { baseUrl ->
        controlRepository.setTimeReboot(baseUrl, enabled, time) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { state ->
                        state.copy(
                            autoReboot = (state.autoReboot ?: com.huawei.routerinspector.data.repository.AutoRebootSettings())
                                .copy(enabled = enabled, time = time)
                        )
                    }
                }
            }
    }

    fun setNetworkMode(modeCode: String) = runControlCommand { baseUrl ->
        controlRepository.setNetworkMode(baseUrl, modeCode) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { it.copy(networkModeCode = modeCode) }
                    repository.refreshTelemetryOnly()
                }
            }
    }

    fun loadApnProfiles() {
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isBusy = true) }
            try {
                val (profiles, msg) = controlRepository.fetchApnProfiles(baseUrl) {
                    authRepository.tryAutoRelogin()
                }
                _controlState.update {
                    it.copy(apnProfiles = profiles, apnFetchMessage = msg)
                }
            } finally {
                _controlState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun setActiveApnProfile(profileId: String) = runControlCommand { baseUrl ->
        controlRepository.setActiveApnProfile(baseUrl, profileId) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { state ->
                        state.copy(
                            apnProfiles = state.apnProfiles.map { it.copy(isActive = it.id == profileId) }
                        )
                    }
                    repository.refreshTelemetryOnly()
                }
            }
    }

    fun searchPlmnList() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isSearchingPlmn = true, plmnMessage = null) }
            try {
                val (list, msg) = controlRepository.searchPlmnList(baseUrl) {
                    authRepository.tryAutoRelogin()
                }
                _controlState.update { it.copy(plmnList = list, plmnMessage = msg) }
            } finally {
                _controlState.update { it.copy(isSearchingPlmn = false) }
            }
        }
    }

    fun registerPlmnOperator(manual: Boolean, numeric: String? = null, rat: String? = null) = runControlCommand { baseUrl ->
        controlRepository.registerPlmnOperator(baseUrl, manual, numeric, rat) {
            authRepository.tryAutoRelogin()
        }.also { res ->
            if (res.success) {
                repository.refreshTelemetryOnly()
            }
        }
    }

    fun updatePrimaryWifiSettings(
        ssid: String,
        password: String?,
        hiddenBroadcast: Boolean,
        authMode: String? = null,
        encryption: String? = null
    ) = runControlCommand { baseUrl ->
        controlRepository.updatePrimaryWifiSettings(
            baseUrl = baseUrl,
            ssid = ssid,
            password = password,
            hiddenBroadcast = hiddenBroadcast,
            authMode = authMode,
            encryption = encryption
        ) { authRepository.tryAutoRelogin() }.also { res ->
            if (res.success) {
                _controlState.update { state ->
                    state.copy(
                        wifiPrimaryHidden = hiddenBroadcast,
                        wifiConfig = (state.wifiConfig ?: com.huawei.routerinspector.data.repository.WifiConfigDetails())
                            .copy(
                                ssid = ssid,
                                hidden = hiddenBroadcast,
                                authMode = authMode ?: state.wifiConfig?.authMode,
                                encryption = encryption ?: state.wifiConfig?.encryption
                            )
                    )
                }
                repository.refreshTelemetryOnly()
            }
        }
    }

    fun setWifiChannelAndMode(channel: String, wifiMode: String) = runControlCommand { baseUrl ->
        controlRepository.setWifiChannelAndMode(baseUrl, channel, wifiMode) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { state ->
                        state.copy(
                            wifiConfig = (state.wifiConfig ?: com.huawei.routerinspector.data.repository.WifiConfigDetails())
                                .copy(channel = channel, wifiMode = wifiMode)
                        )
                    }
                    repository.refreshTelemetryOnly()
                }
            }
    }

    fun setWpsEnabled(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setWpsEnabled(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { it.copy(wpsEnabled = enabled) }
                }
            }
    }

    fun changeAdminPassword(currentPassword: String, newPassword: String) = runControlCommand { baseUrl ->
        controlRepository.changeAdminPassword(baseUrl, currentPassword, newPassword) {
            authRepository.tryAutoRelogin()
        }
    }

    fun factoryResetRouter() = runControlCommand { baseUrl ->
        controlRepository.factoryResetRouter(baseUrl) { authRepository.tryAutoRelogin() }
    }

    fun loadPinStatus() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val status = controlRepository.fetchPinStatus(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(pinStatus = status) }
        }
    }

    fun operatePin(operateType: Int, pin: String?, newPin: String? = null, puk: String? = null) =
        runControlCommand { baseUrl ->
            controlRepository.operatePin(baseUrl, operateType, pin, newPin, puk) {
                authRepository.tryAutoRelogin()
            }.also { res ->
                if (res.success) {
                    val status = controlRepository.fetchPinStatus(baseUrl) { authRepository.tryAutoRelogin() }
                    _controlState.update { it.copy(pinStatus = status) }
                }
            }
        }

    fun loadApnRetry() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val retry = controlRepository.fetchApnRetry(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(apnRetry = retry) }
        }
    }

    fun checkForUpdates() = runControlCommand { baseUrl ->
        val res = controlRepository.checkForUpdates(baseUrl) { authRepository.tryAutoRelogin() }
        var status: String? = null
        for (attempt in 0 until 3) {
            kotlinx.coroutines.delay(1500L)
            val polled = controlRepository.fetchOnlineUpdateStatus(baseUrl) { authRepository.tryAutoRelogin() }
            if (!polled.isNullOrBlank()) {
                status = polled
                break
            }
        }
        val message = if (status.isNullOrBlank()) res.message else "${res.message}\n$status"
        _controlState.update { it.copy(updateCheckMessage = message) }
        RouterActionResult(res.success, message)
    }

    /**
     * Local only: reads the selected BIN, checks its structure and records the result.
     * No router request is made and no firmware bytes leave the phone.
     */
    fun analyzeFirmwareDocument(uri: Uri) {
        if (_isAnalyzingFirmware.value) return
        firmwareAnalysisJob?.cancel()
        firmwareAnalysisJob = viewModelScope.launch {
            _isAnalyzingFirmware.value = true
            try {
                val result = readFirmwareResult(uri)
                _firmwareAnalysis.value = result
                _firmwareComparison.value = null
                firmwareRepository.record(result, System.currentTimeMillis())
                _firmwareHistory.value = firmwareRepository.history()
                _actionFeedback.value = result.error ?: "Файл проверен: ${result.verdict.label}"
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                _actionFeedback.value = "Анализ отменён."
                throw cancelled
            } catch (error: Exception) {
                _actionFeedback.value = "Ошибка чтения файла: ${error.message ?: "неизвестная ошибка"}"
            } finally {
                _isAnalyzingFirmware.value = false
            }
        }
    }

    /** Cancels the running file read. Nothing on the router changes. */
    fun cancelFirmwareAnalysis() {
        firmwareAnalysisJob?.cancel()
        firmwareAnalysisJob = null
        _isAnalyzingFirmware.value = false
    }

    /**
     * Compares the current file with a second local file.
     * The comparison never claims compatibility.
     */
    fun compareFirmwareDocument(uri: Uri) {
        val base = _firmwareAnalysis.value
        if (base == null) {
            _actionFeedback.value = "Сначала проверьте первый файл."
            return
        }
        if (_isAnalyzingFirmware.value) return
        firmwareAnalysisJob?.cancel()
        firmwareAnalysisJob = viewModelScope.launch {
            _isAnalyzingFirmware.value = true
            try {
                val second = readFirmwareResult(uri)
                _firmwareComparison.value = FirmwareComparison.compare(base, second)
                _actionFeedback.value = "Сравнение готово. Совместимость не доказана."
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                _actionFeedback.value = "Анализ отменён."
                throw cancelled
            } catch (error: Exception) {
                _actionFeedback.value = "Ошибка чтения файла: ${error.message ?: "неизвестная ошибка"}"
            } finally {
                _isAnalyzingFirmware.value = false
            }
        }
    }

    fun clearFirmwareComparison() {
        _firmwareComparison.value = null
    }

    /**
     * Reads and analyses one local file.
     *
     * When the size is not in the metadata, the file is scanned as a stream first. Only a small
     * file may then be read into memory for the full partition pass; a large one keeps the
     * head-only result. The app never allocates memory for a file of unknown size.
     */
    private suspend fun readFirmwareResult(uri: Uri): FirmwareAnalysisResult {
        val resolver = getApplication<Application>().contentResolver
        val document = describeDocument(resolver, uri)
        val device = FirmwareDeviceContext(
            model = snapshot.value.deviceInfo.model.value,
            firmwareVersion = snapshot.value.deviceInfo.firmwareVersion.value,
            webUiVersion = snapshot.value.deviceInfo.webUiVersion.value
        )
        return withContext(Dispatchers.IO) {
            val size = document.second
            if (size != null && size in 1..FirmwareAnalyzer.MAX_ANALYSIS_BYTES) {
                val bytes = readDocumentBytes(resolver, uri, FirmwareAnalyzer.MAX_ANALYSIS_BYTES + 1)
                    ?: throw IllegalStateException("Не удалось прочитать файл. Выберите файл заново.")
                ensureActive()
                firmwareAnalyzer.analyze(document.first, bytes, device)
            } else {
                val stream = FirmwareStreamAnalyzer().analyze(
                    resolverSource(resolver, uri, document.first, size)
                )
                ensureActive()
                val smallEnough = stream.scannedBytes in 1..FirmwareAnalyzer.MAX_ANALYSIS_BYTES &&
                    !stream.truncated
                if (smallEnough) {
                    val bytes = readDocumentBytes(resolver, uri, FirmwareAnalyzer.MAX_ANALYSIS_BYTES + 1)
                    if (bytes != null) {
                        ensureActive()
                        return@withContext firmwareAnalyzer.analyze(document.first, bytes, device)
                    }
                }
                firmwareAnalyzer.analyzeHeadOnly(
                    fileName = document.first,
                    sizeBytes = stream.sizeBytes ?: stream.scannedBytes,
                    sha256 = stream.sha256,
                    head = stream.head,
                    device = device,
                    signatures = stream.signatures,
                    sizeFromMetadata = stream.sizeFromMetadata
                )
            }
        }
    }

    private fun resolverSource(
        resolver: ContentResolver,
        uri: Uri,
        name: String,
        size: Long?
    ): FirmwareByteSource = object : FirmwareByteSource {
        override val name: String = name
        override val knownSizeBytes: Long? = size
        override fun openStream(): java.io.InputStream =
            resolver.openInputStream(uri) ?: throw IllegalStateException(
                "Не удалось прочитать файл. Выберите файл заново."
            )
    }

    fun clearFirmwareHistory() {
        firmwareRepository.clear()
        _firmwareHistory.value = emptyList()
    }

    // ---- local backup research -------------------------------------------------------------

    private val backupLibrary = BackupLibraryStore(File(application.filesDir, "backups"))
    private var backupJob: Job? = null

    private val _backupEntries = MutableStateFlow<List<BackupEntry>>(emptyList())
    val backupEntries: StateFlow<List<BackupEntry>> = _backupEntries.asStateFlow()

    private val _nvramAnalysis = MutableStateFlow<NvramAnalysis?>(null)
    val nvramAnalysis: StateFlow<NvramAnalysis?> = _nvramAnalysis.asStateFlow()

    private val _backupComparison = MutableStateFlow<BackupComparisonResult?>(null)
    val backupComparison: StateFlow<BackupComparisonResult?> = _backupComparison.asStateFlow()

    private val _isAnalyzingBackup = MutableStateFlow(false)
    val isAnalyzingBackup: StateFlow<Boolean> = _isAnalyzingBackup.asStateFlow()

    private fun deviceContext() = FirmwareDeviceContext(
        model = snapshot.value.deviceInfo.model.value,
        firmwareVersion = snapshot.value.deviceInfo.firmwareVersion.value,
        webUiVersion = snapshot.value.deviceInfo.webUiVersion.value
    )

    /**
     * Copies a local backup file into the app library and reads it.
     * Nothing is sent to the router and nothing is restored.
     */
    fun importBackup(uri: Uri) {
        if (_isAnalyzingBackup.value) return
        backupJob?.cancel()
        backupJob = viewModelScope.launch {
            _isAnalyzingBackup.value = true
            try {
                val resolver = getApplication<Application>().contentResolver
                val document = describeDocument(resolver, uri)
                val entry = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { stream ->
                        backupLibrary.import(document.first, stream, System.currentTimeMillis())
                    } ?: throw IllegalStateException("Не удалось открыть файл.")
                }
                if (entry == null) {
                    _actionFeedback.value = "Файл пуст или больше 64 МиБ. Копия не сохранена."
                    return@launch
                }
                ensureActive()
                _backupEntries.value = backupLibrary.entries()
                val analysis = withContext(Dispatchers.IO) { analyzeStored(entry) }
                ensureActive()
                _nvramAnalysis.value = analysis
                _backupComparison.value = null
                _actionFeedback.value = "Копия сохранена на телефоне. Расшифровка не выполнялась."
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _actionFeedback.value = "Ошибка чтения копии: ${error.message ?: "неизвестная ошибка"}"
            } finally {
                _isAnalyzingBackup.value = false
            }
        }
    }

    /** Reads one file from the library again. */
    fun analyzeStoredBackup(id: String) {
        if (_isAnalyzingBackup.value) return
        val entry = _backupEntries.value.firstOrNull { it.id == id }
            ?: backupLibrary.entries().firstOrNull { it.id == id }
            ?: return
        backupJob?.cancel()
        backupJob = viewModelScope.launch {
            _isAnalyzingBackup.value = true
            try {
                val analysis = withContext(Dispatchers.IO) { analyzeStored(entry) }
                ensureActive()
                _nvramAnalysis.value = analysis
                _backupComparison.value = null
                _actionFeedback.value = "Файл прочитан. Расшифровка не выполнялась."
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _actionFeedback.value = "Ошибка чтения: ${error.message ?: "неизвестная ошибка"}"
            } finally {
                _isAnalyzingBackup.value = false
            }
        }
    }

    /** Compares the current analysis with another stored file. */
    fun compareStoredBackup(id: String) {
        val base = _nvramAnalysis.value
        if (base == null) {
            _actionFeedback.value = "Сначала откройте первый файл."
            return
        }
        if (_isAnalyzingBackup.value) return
        val entry = _backupEntries.value.firstOrNull { it.id == id }
            ?: backupLibrary.entries().firstOrNull { it.id == id }
            ?: return
        backupJob?.cancel()
        backupJob = viewModelScope.launch {
            _isAnalyzingBackup.value = true
            try {
                val second = withContext(Dispatchers.IO) { analyzeStored(entry) }
                ensureActive()
                val byteDiff = withContext(Dispatchers.IO) {
                    val baseEntry = _backupEntries.value
                        .firstOrNull { it.fileName == base.fileName }
                    val baseFile = baseEntry?.let { backupLibrary.fileOf(it.id) }
                    val otherFile = backupLibrary.fileOf(entry.id)
                    if (baseFile != null && otherFile != null) {
                        baseFile.inputStream().use { left ->
                            otherFile.inputStream().use { right ->
                                BackupByteDiff.compare(left, right)
                            }
                        }
                    } else {
                        null
                    }
                }
                ensureActive()
                _backupComparison.value = BackupComparison.compare(base, second, byteDiff)
                _actionFeedback.value = "Сравнение готово. Оно не доказывает пригодность копии."
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _actionFeedback.value = "Ошибка сравнения: ${error.message ?: "неизвестная ошибка"}"
            } finally {
                _isAnalyzingBackup.value = false
            }
        }
    }

    fun deleteBackupEntry(id: String) {
        val current = _nvramAnalysis.value
        val wasCurrent = current != null && _backupEntries.value
            .firstOrNull { it.id == id }
            ?.let { it.fileName == current.fileName } == true
        backupLibrary.delete(id)
        if (wasCurrent) {
            _nvramAnalysis.value = null
            _backupComparison.value = null
        }
        _backupEntries.value = backupLibrary.entries()
        _actionFeedback.value = "Копия удалена с телефона."
    }

    fun clearBackupComparison() {
        _backupComparison.value = null
    }

    fun refreshBackupLibrary() {
        _backupEntries.value = backupLibrary.entries()
    }

    /** Text report of the current analysis. Secrets are already masked. */
    fun backupReportText(): String? {
        val current = _nvramAnalysis.value ?: return null
        return BackupReportExporter.text(current, deviceContext(), _backupComparison.value)
    }

    private fun analyzeStored(entry: BackupEntry): NvramAnalysis {
        val file = backupLibrary.fileOf(entry.id)
            ?: return NvramAnalysis(
                fileName = entry.fileName,
                sizeBytes = entry.sizeBytes,
                sha256 = entry.sha256,
                container = BackupContainer.UNKNOWN,
                kind = BackupKind.UNKNOWN,
                entropyBits = 0.0,
                entropyBlocks = emptyList(),
                totalBlocks = 0,
                printableRatio = 0.0,
                headHex = "",
                fields = emptyList(),
                strings = emptyList(),
                stringsLimitedToHead = false,
                deviceHints = emptyList(),
                integrity = IntegrityVerdict.NOT_EVALUATED,
                encryptedLikely = false,
                compressedLikely = false,
                findings = emptyList(),
                conclusion = "Файл не найден.",
                error = "Файл не найден в локальной библиотеке."
            )
        return file.inputStream().use { stream ->
            NvramBackupAnalyzer.analyze(entry.fileName, stream, entry.sizeBytes)
        }
    }

    fun setMonitorInterval(option: MonitorInterval) {
        _monitorInterval.value = option
        prefs.edit().putString(KEY_MONITOR_INTERVAL, option.name).apply()
    }

    fun clearSignalHistory() {
        signalRecorder.clear()
        _signalSamples.value = emptyList()
        _signalEvents.value = emptyList()
        _signalLastSampleAt.value = null
    }

    fun resetLocalTrafficHistory() {
        trafficRecorder.clear()
        _trafficHistory.value = emptyList()
    }

    fun clearClientEvents() {
        _clientEvents.value = emptyList()
        clientEventStore.clear()
    }

    /** Clears the full local client monitor, including known devices and transition history. */
    fun clearClientMonitor() {
        clientMonitor.clear()
        _clientEvents.value = emptyList()
        clientEventStore.clear()
        _clientUpdate.value = ClientUpdate(
            activeClients = emptyList(),
            knownClients = emptyList(),
            events = emptyList(),
            invalidRows = 0,
            sourceNote = "Локальная история устройств очищена."
        )
    }

    /**
     * Stores one measurement per poll. It never creates a request: the snapshot is the one that
     * the normal diagnostic refresh already produced.
     */
    private fun recordMonitorData(snap: com.huawei.routerinspector.models.DiagnosticSnapshot) {
        val timestamp = snap.timestampMillis ?: return
        val interval = _monitorInterval.value
        if (interval.writesAutomatically) {
            val minInterval = interval.seconds * 1000L
            val sample = SignalSampleFactory.from(snap.radioSignal, snap.mobileNetwork, timestamp)
            if (signalRecorder.append(sample, minInterval)) {
                signalRecorder.persist()
                _signalSamples.value = signalRecorder.snapshot()
                _signalEvents.value = SignalHistoryTools.events(_signalSamples.value)
                _signalLastSampleAt.value = sample.timestampMillis
            }
        }

        val traffic = snap.trafficStats
        if (traffic.available && (traffic.totalDownloadBytes != null || traffic.totalUploadBytes != null)) {
            val counters = TrafficCounters(
                downloadBytes = traffic.totalDownloadBytes,
                uploadBytes = traffic.totalUploadBytes,
                routerDownloadRate = traffic.currentDownloadRateBytesPerSec,
                routerUploadRate = traffic.currentUploadRateBytesPerSec,
                connected = snap.mobileNetwork.internetConnected
            )
            val step = trafficRecorder.append(timestamp, counters, LOCAL_TRAFFIC_INTERVAL_MS)
            if (step is TrafficStep.Stored) {
                trafficRecorder.persist()
                _trafficHistory.value = trafficRecorder.snapshot()
            }
        }

        val clients = snap.wifiInfo.clients
        if (clients.isEmpty()) {
            // An absent list is not a list of zero devices: no state changes, no events.
            _clientUpdate.value = clientMonitor.noteEmptyAnswer(timestamp)
        } else {
            val update = clientMonitor.update(
                timestampMillis = timestamp,
                rows = ClientRowMapper.from(clients)
            )
            _clientUpdate.value = update
            if (update.events.isNotEmpty()) {
                _clientEvents.value = (_clientEvents.value + update.events)
                    .takeLast(ClientMonitor.MAX_EVENTS)
                clientEventStore.save(_clientEvents.value)
            }
        }
    }

    private fun loadMonitorInterval(): MonitorInterval {
        val raw = prefs.getString(KEY_MONITOR_INTERVAL, null) ?: return MonitorInterval.MIN_1
        return MonitorInterval.entries.firstOrNull { it.name == raw } ?: MonitorInterval.MIN_1
    }

    /**
     * Name and size from the document provider.
     * The size is null, not zero, when the provider does not report it: an unknown size is not an
     * empty file.
     */
    private fun describeDocument(resolver: ContentResolver, uri: Uri): Pair<String, Long?> {
        var name = uri.lastPathSegment ?: "firmware.bin"
        var size: Long? = null
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                    }
                }
        }
        return name to size
    }

    private fun readDocumentBytes(
        resolver: ContentResolver,
        uri: Uri,
        limitBytes: Long
    ): ByteArray? {
        val input = resolver.openInputStream(uri) ?: return null
        return input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (total < limitBytes) {
                val read = stream.read(buffer)
                if (read < 0) break
                val allowed = minOf(read.toLong(), limitBytes - total).toInt()
                output.write(buffer, 0, allowed)
                total += allowed
            }
            output.toByteArray()
        }
    }

    fun loadAdvancedNetwork() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isBusy = true) }
            try {
                val entries = controlRepository.fetchAdvancedNetwork(baseUrl) {
                    authRepository.tryAutoRelogin()
                }
                _controlState.update { it.copy(advancedNetwork = entries) }
            } finally {
                _controlState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun toggleGuestWifi(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setGuestWifiEnabled(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { it.copy(guestWifiEnabled = enabled) }
                }
            }
    }

    fun setGuestWifiDuration(hours: Int) = runControlCommand { baseUrl ->
        controlRepository.setGuestWifiDuration(baseUrl, hours) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { it.copy(guestWifiDurationHours = hours) }
                }
            }
    }

    fun triggerWpsPbc() = runControlCommand { baseUrl ->
        controlRepository.triggerWpsPbc(baseUrl) { authRepository.tryAutoRelogin() }
    }

    fun loadRepeaterStatus() {
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isBusy = true) }
            try {
                val (status, profiles, msg) = controlRepository.fetchRepeaterStatusAndProfiles(baseUrl) {
                    authRepository.tryAutoRelogin()
                }
                _controlState.update {
                    it.copy(
                        repeaterStatus = status,
                        repeaterSavedProfiles = profiles,
                        repeaterMessage = msg
                    )
                }
            } finally {
                _controlState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun scanRepeaterNetworks() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isScanningRepeater = true, repeaterMessage = null) }
            try {
                val (nets, msg) = controlRepository.scanRepeaterNetworks(baseUrl) {
                    authRepository.tryAutoRelogin()
                }
                _controlState.update { it.copy(repeaterScanResults = nets, repeaterMessage = msg) }
            } finally {
                _controlState.update { it.copy(isScanningRepeater = false) }
            }
        }
    }

    /**
     * The connect POST is NOT ESTABLISHED. A 2xx answer alone does not prove a link, so the app
     * re-reads the repeater status and reports success only when the router shows the same SSID.
     */
    fun connectRepeaterNetwork(ssid: String, mac: String?, securityMode: String?, password: String?) =
        runControlCommand { baseUrl ->
            val result = controlRepository.connectRepeaterNetwork(baseUrl, ssid, mac, securityMode, password) {
                authRepository.tryAutoRelogin()
            }
            if (!result.success) {
                result
            } else {
                val (status, profiles, _) = controlRepository.fetchRepeaterStatusAndProfiles(baseUrl) {
                    authRepository.tryAutoRelogin()
                }
                _controlState.update { it.copy(repeaterStatus = status, repeaterSavedProfiles = profiles) }
                val confirmed = status?.connected == true &&
                    status.ssid?.equals(ssid, ignoreCase = true) == true
                if (confirmed) {
                    result.copy(message = "${result.message} · Роутер подтвердил сеть $ssid")
                } else {
                    result.copy(
                        success = false,
                        message = "${result.message} · Роутер не подтвердил подключение. " +
                            "Команда отправлена, но результат не доказан. Обновите статус."
                    )
                }
            }
        }

    fun loadMacFilter() {
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isBusy = true) }
            try {
                val (triple, msg) = controlRepository.fetchMacFilterFull(baseUrl) {
                    authRepository.tryAutoRelogin()
                }
                _controlState.update {
                    it.copy(
                        macFilterModeCode = triple.first,
                        macFilterMode = triple.second,
                        macFilterEntries = triple.third,
                        macFilterFetchMessage = msg
                    )
                }
            } finally {
                _controlState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun updateMacFilter(modeCode: String, macList: List<String>) = runControlCommand { baseUrl ->
        controlRepository.updateMacFilter(baseUrl, modeCode, macList) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    val clean = macList.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct()
                    _controlState.update {
                        it.copy(
                            macFilterModeCode = modeCode,
                            macFilterMode = HiLinkControlParsers.parseMacFilterModeLabel(modeCode),
                            macFilterEntries = clean,
                            macFilterFetchMessage = null
                        )
                    }
                }
            }
    }

    fun toggleClientInternetBlock(mac: String, block: Boolean) = runControlCommand { baseUrl ->
        val normalized = mac.trim().uppercase()
        val (triple, _) = controlRepository.fetchMacFilterFull(baseUrl) { authRepository.tryAutoRelogin() }
        val existingList = triple.third.map { it.trim().uppercase() }.toMutableList()
        val targetMode = if (block) "2" else (triple.first ?: "2")
        if (block) {
            if (!existingList.contains(normalized)) existingList.add(normalized)
        } else {
            existingList.removeAll { it.equals(normalized, ignoreCase = true) }
        }
        controlRepository.updateMacFilter(baseUrl, targetMode, existingList) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update {
                        it.copy(
                            macFilterModeCode = targetMode,
                            macFilterMode = HiLinkControlParsers.parseMacFilterModeLabel(targetMode),
                            macFilterEntries = existingList.distinct(),
                            macFilterFetchMessage = null
                        )
                    }
                    repository.refreshTelemetryOnly()
                }
            }
    }

    fun clearTrafficStats() = runControlCommand { baseUrl ->
        controlRepository.clearTrafficStats(baseUrl) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    repository.refreshTelemetryOnly()
                }
            }
    }

    fun updateTrafficSettings(
        startDay: Int,
        dataLimit: String,
        monthThresholdPercent: Int,
        turnOffDataOnLimit: Boolean
    ) = runControlCommand { baseUrl ->
        controlRepository.updateTrafficSettings(
            baseUrl = baseUrl,
            startDay = startDay,
            dataLimit = dataLimit,
            monthThresholdPercent = monthThresholdPercent,
            turnOffDataOnLimit = turnOffDataOnLimit
        ) { authRepository.tryAutoRelogin() }.also { res ->
            if (res.success) {
                _controlState.update {
                    it.copy(
                        trafficSettings = TrafficLimitSettings(
                            startDay = startDay,
                            dataLimit = dataLimit,
                            monthThresholdPercent = monthThresholdPercent,
                            turnOffDataOnLimit = turnOffDataOnLimit
                        )
                    )
                }
                repository.refreshTelemetryOnly()
            }
        }
    }

    fun loadSmsList(boxType: Int = 1) {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isLoadingSms = true, smsFetchMessage = null) }
            try {
                val (items, msg) = controlRepository.fetchSmsList(baseUrl, boxType) {
                    authRepository.tryAutoRelogin()
                }
                _controlState.update { it.copy(smsMessages = items, smsFetchMessage = msg) }
            } finally {
                _controlState.update { it.copy(isLoadingSms = false) }
            }
        }
    }

    fun markSmsRead(index: String) = runControlCommand { baseUrl ->
        controlRepository.markSmsRead(baseUrl, index) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { state ->
                        state.copy(smsMessages = state.smsMessages.map {
                            if (it.index == index) it.copy(unread = false) else it
                        })
                    }
                }
            }
    }

    fun sendSms(phone: String, content: String, activeBoxType: Int = 2) = runControlCommand { baseUrl ->
        controlRepository.sendSms(baseUrl, phone, content) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    val (items, msg) = controlRepository.fetchSmsList(baseUrl, activeBoxType) {
                        authRepository.tryAutoRelogin()
                    }
                    _controlState.update { it.copy(smsMessages = items, smsFetchMessage = msg) }
                }
            }
    }

    fun deleteSms(index: String) = runControlCommand { baseUrl ->
        controlRepository.deleteSms(baseUrl, index) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { state ->
                        state.copy(smsMessages = state.smsMessages.filterNot { it.index == index })
                    }
                }
            }
    }

    fun runPing(host: String) = runNetworkTool { baseUrl ->
        val res = controlRepository.runPing(baseUrl, host) { authRepository.tryAutoRelogin() }
        _controlState.update { it.copy(pingResult = res) }
        res.summary
    }

    fun runTraceroute(host: String) = runNetworkTool { baseUrl ->
        val res = controlRepository.runTraceroute(baseUrl, host) { authRepository.tryAutoRelogin() }
        _controlState.update { it.copy(tracerouteResult = res) }
        res.summary
    }

    fun runOneKeyDiag() = runNetworkTool { baseUrl ->
        val res = controlRepository.runOneKeyDiag(baseUrl) { authRepository.tryAutoRelogin() }
        _controlState.update { it.copy(oneKeyDiagResult = res) }
        res.summary
    }

    fun setDhcpEnabled(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setDhcpEnabled(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { it.copy(securityAndDhcp = it.securityAndDhcp.copy(dhcpEnabled = enabled)) }
                }
            }
    }

    fun setFirewallEnabled(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setFirewallEnabled(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { it.copy(securityAndDhcp = it.securityAndDhcp.copy(firewallEnabled = enabled)) }
                }
            }
    }

    fun setDmzSettings(enabled: Boolean, ipAddress: String) = runControlCommand { baseUrl ->
        controlRepository.setDmzSettings(baseUrl, enabled, ipAddress) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update {
                        it.copy(securityAndDhcp = it.securityAndDhcp.copy(dmzEnabled = enabled, dmzIpAddress = ipAddress))
                    }
                }
            }
    }

    fun setUpnpEnabled(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setUpnpEnabled(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update { it.copy(securityAndDhcp = it.securityAndDhcp.copy(upnpEnabled = enabled)) }
                }
            }
    }

    /** Starts the full WebUI research workflow, including document/catalog extraction and ZIP evidence. */
    fun startResearch() {
        if (_researchRunState.value.running) return
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _researchRunState.update {
                it.copy(running = false, requiresLogin = true, message = "Войдите в роутер перед запуском исследования.")
            }
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        val scanner = FullWebUiResearchScanner(
            fetch = { path ->
                hiLinkClient.authorizedGet(baseUrl, path) { authRepository.tryAutoRelogin() }
            }
        )
        fullResearchScanner = scanner
        _researchRunState.value = ResearchRunState(running = true)
        fullResearchJob = viewModelScope.launch(Dispatchers.IO) {
            val report = scanner.start(baseUrl) { progress ->
                _researchRunState.update {
                    it.copy(running = true, progress = progress, report = scanner.currentReport())
                }
            }
            _researchRunState.update {
                it.copy(
                    running = false,
                    progress = scanner.currentReport().let { current ->
                        it.progress.copy(
                            documentsRead = current.documents.size,
                            endpointsProbed = current.endpoints.size
                        )
                    },
                    report = report,
                    requiresLogin = report.status == ResearchStatus.PAUSED_SESSION &&
                        !report.note.contains("остановлено пользователем", ignoreCase = true),
                    message = report.note
                )
            }
        }
    }

    /** Requests a graceful stop after the currently running read-only request. */
    fun stopResearch() {
        fullResearchScanner?.stop()
    }

    /** Resumes the same scanner queue after the user restores the router session. */
    fun resumeResearch() {
        if (_researchRunState.value.running) return
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _researchRunState.update {
                it.copy(running = false, requiresLogin = true, message = "Сначала войдите в роутер, затем продолжите исследование.")
            }
            return
        }
        val scanner = fullResearchScanner
        if (scanner == null || !scanner.hasResumableSession()) {
            startResearch()
            return
        }
        _researchRunState.update { it.copy(running = true, requiresLogin = false, message = null) }
        fullResearchJob = viewModelScope.launch(Dispatchers.IO) {
            val report = scanner.resume { progress ->
                _researchRunState.update {
                    it.copy(running = true, progress = progress, report = scanner.currentReport())
                }
            }
            _researchRunState.update {
                it.copy(
                    running = false,
                    progress = it.progress.copy(
                        documentsRead = report.documents.size,
                        endpointsProbed = report.endpoints.size
                    ),
                    report = report,
                    requiresLogin = report.status == ResearchStatus.PAUSED_SESSION &&
                        !report.note.contains("остановлено пользователем", ignoreCase = true),
                    message = report.note
                )
            }
        }
    }

    fun saveResearchReport() {
        val report = _researchRunState.value.report ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val files = ResearchReportStore(getApplication()).save(report)
            _researchRunState.update {
                it.copy(
                    savedFiles = files,
                    message = if (files.isNotEmpty()) "JSON и TXT отчёты сохранены." else "Не удалось сохранить отчёты."
                )
            }
        }
    }

    fun exportResearchPackage() {
        val report = _researchRunState.value.report ?: return
        val scanner = fullResearchScanner
        val device = snapshot.value.deviceInfo
        val deviceInfo = linkedMapOf<String, String>().apply {
            listOf(
                "model" to device.model.value,
                "hardwareVersion" to device.hardwareVersion.value,
                "firmwareVersion" to device.firmwareVersion.value,
                "webUiVersion" to device.webUiVersion.value,
                "manufacturer" to device.manufacturer.value,
                "imei" to device.imei.value,
                "imsi" to device.imsi.value,
                "iccid" to device.iccid.value,
                "serialNumber" to device.serialNumber.value,
                "platformInfo" to device.platformInfo.value
            ).forEach { (key, value) -> value?.takeIf { it.isNotBlank() }?.let { put(key, it) } }
            putAll(device.extraAttributes)
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = ResearchPackageExporter(getApplication()).export(
                ResearchPackageExporter.Input(
                    report = report,
                    rawResources = scanner?.collectedResources().orEmpty(),
                    networkLog = scanner?.networkLog().orEmpty(),
                    deviceInfo = deviceInfo,
                    skippedResources = scanner?.skippedResources().orEmpty()
                )
            )
            _researchRunState.update {
                it.copy(
                    exportedZipPath = result.zipPath.takeIf { result.succeeded },
                    message = when {
                        result.succeeded && result.complete -> "ZIP-пакет создан и проверен."
                        result.succeeded -> "ZIP-пакет создан с ограничениями: ${result.incompleteReasons.joinToString("; ")}"
                        else -> "Не удалось создать ZIP-пакет: ${result.errors.joinToString("; ")}"
                    }
                )
            }
        }
    }

    fun researchReportJson(): String = _researchRunState.value.report?.toJson().orEmpty()

    fun researchReportText(): String = _researchRunState.value.report?.toText().orEmpty()

    fun setLteBandLock(networkMode: String, networkBand: String?, bands: List<String>) = runControlCommand { baseUrl ->
        val mask = LteBandMask.calculate(bands)
        controlRepository.setLteBandLock(baseUrl, networkMode, networkBand, mask) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update {
                        it.copy(
                            lteBandMask = mask,
                            lteBandHex = mask,
                            lteBandOptions = LteBandMask.decodeSelectedBands(mask)
                        )
                    }
                }
            }
    }

    fun loadCellInfo() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isBusy = true) }
            try {
                val info = controlRepository.fetchCellInfo(baseUrl) { authRepository.tryAutoRelogin() }
                val csps = controlRepository.fetchCspsState(baseUrl) { authRepository.tryAutoRelogin() }
                _controlState.update { it.copy(cellInfo = info, cspsState = csps) }
            } finally {
                _controlState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun loadConnectMode() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val (auto, idle) = controlRepository.fetchConnectMode(baseUrl) { authRepository.tryAutoRelogin() }
            val wanPath = controlRepository.fetchWanPath(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(connectMode = auto, idleTimeout = idle, wanPath = wanPath) }
        }
    }

    fun setConnectMode(autoConnect: Boolean, idleTimeoutMinutes: Int?) = runControlCommand { baseUrl ->
        controlRepository.setConnectMode(baseUrl, autoConnect, idleTimeoutMinutes) { authRepository.tryAutoRelogin() }
            .also { result ->
                if (result.success) {
                    _controlState.update {
                        it.copy(
                            connectModeAuto = autoConnect,
                            connectMode = if (autoConnect) "1" else "0",
                            connectModeIdleMinutes = idleTimeoutMinutes,
                            idleTimeout = idleTimeoutMinutes?.toString()
                        )
                    }
                }
            }
    }

    fun loadSimLockStatus() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val (locked, attempts) = controlRepository.fetchSimLockStatus(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update {
                it.copy(
                    simLockStatus = if (locked == true) "Заблокирована" else if (locked == false) "Не заблокирована" else null,
                    simLockAttempts = attempts
                )
            }
        }
    }

    fun loadHandoverSetting() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val (enabled, priority) = controlRepository.fetchHandoverSetting(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(handoverEnabled = enabled, handoverPriority = priority) }
        }
    }

    fun setHandoverSetting(enabled: Boolean, priority: String? = null) = runControlCommand { baseUrl ->
        controlRepository.setHandoverSetting(baseUrl, enabled, priority) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) _controlState.update { it.copy(handoverEnabled = enabled, handoverPriority = priority) }
            }
    }

    fun loadWpsApPin() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val pin = controlRepository.fetchWpsApPin(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(wpsApPin = pin) }
        }
    }

    fun setWpsApPin(pin: String) = runControlCommand { baseUrl ->
        controlRepository.setWpsApPin(baseUrl, pin) { authRepository.tryAutoRelogin() }
            .also { res -> if (res.success) _controlState.update { it.copy(wpsApPin = pin) } }
    }

    fun loadNatType() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val nat = controlRepository.fetchNatType(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(natType = nat) }
        }
    }

    fun setNatType(natType: String) = runControlCommand { baseUrl ->
        controlRepository.setNatType(baseUrl, natType) { authRepository.tryAutoRelogin() }
            .also { res -> if (res.success) _controlState.update { it.copy(natType = natType) } }
    }

    fun loadSipAlg() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val enabled = controlRepository.fetchSipAlg(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(sipAlgEnabled = enabled) }
        }
    }

    fun setSipAlg(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setSipAlg(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res -> if (res.success) _controlState.update { it.copy(sipAlgEnabled = enabled) } }
    }

    fun loadUpnpPorts() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val ports = controlRepository.fetchUpnpPortMappings(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(upnpPorts = ports.joinToString("\n") { "${it.first}: ${it.second}" }) }
        }
    }

    fun loadWhiteLanIpFilter() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val values = controlRepository.fetchWhiteLanIpFilter(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(whiteLanIpFilter = values.joinToString("\n") { "${it.first}: ${it.second}" }) }
        }
    }

    fun loadHttpsRemote() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val enabled = controlRepository.fetchHttpsRemote(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(httpsRemoteEnabled = enabled) }
        }
    }

    fun setHttpsRemote(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setHttpsRemote(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res -> if (res.success) _controlState.update { it.copy(httpsRemoteEnabled = enabled) } }
    }

    fun loadDeveloperMode() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val (supported, content) = controlRepository.fetchDeveloperMode(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update {
                it.copy(
                    developerModeStatus = if (supported) "Доступен" else "Не поддерживается прошивкой",
                    developerModeContent = content
                )
            }
        }
    }

    fun loadFactoryInfo() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val factoryMac = controlRepository.fetchFactoryMac(baseUrl) { authRepository.tryAutoRelogin() }
            val capacity = controlRepository.fetchDeviceCapacity(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update {
                it.copy(
                    factoryMac = factoryMac,
                    deviceCapacity = capacity.joinToString(" • ") { pair -> "${pair.first}: ${pair.second}" }
                )
            }
        }
    }

    fun loadAdminLoginHistory() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val history = controlRepository.fetchAdminLoginHistory(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(adminLoginHistory = history) }
        }
    }

    fun loadLedStatus() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            val enabled = controlRepository.fetchLedStatus(baseUrl) { authRepository.tryAutoRelogin() }
            _controlState.update { it.copy(ledEnabled = enabled) }
        }
    }

    fun setLedEnabled(enabled: Boolean) = runControlCommand { baseUrl ->
        controlRepository.setLedEnabled(baseUrl, enabled) { authRepository.tryAutoRelogin() }
            .also { res -> if (res.success) _controlState.update { it.copy(ledEnabled = enabled) } }
    }

    fun setAutoRebootSchedule(enabled: Boolean, intervalDays: Int, time: String) = runControlCommand { baseUrl ->
        controlRepository.setAutoRebootSchedule(baseUrl, enabled, intervalDays, time) { authRepository.tryAutoRelogin() }
            .also { res ->
                if (res.success) {
                    _controlState.update {
                        it.copy(autoReboot = (it.autoReboot ?: com.huawei.routerinspector.data.repository.AutoRebootSettings())
                            .copy(enabled = enabled, intervalDays = intervalDays, time = time))
                    }
                }
            }
    }

    fun loadSystemLog() {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isBusy = true, systemLog = null) }
            try {
                val log = controlRepository.fetchSystemLog(baseUrl) { authRepository.tryAutoRelogin() }
                _controlState.update { it.copy(systemLog = log ?: "Системный журнал пуст или недоступен.") }
            } catch (error: Exception) {
                _controlState.update { it.copy(systemLog = "Не удалось загрузить системный журнал: ${error.message ?: "ошибка запроса"}") }
            } finally {
                _controlState.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun runNetworkTool(block: suspend (String) -> String) {
        if (snapshot.value.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isRunningTool = true) }
            try {
                _actionFeedback.value = block(baseUrl)
            } finally {
                _controlState.update { it.copy(isRunningTool = false) }
            }
        }
    }

    private fun runControlCommand(block: suspend (String) -> RouterActionResult) {
        val snap = snapshot.value
        if (snap.sessionInfo.state != AuthSessionState.AUTHENTICATED) {
            _actionFeedback.value = "Требуется вход администратора"
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        viewModelScope.launch {
            _controlState.update { it.copy(isBusy = true) }
            try {
                val res = block(baseUrl)
                _actionFeedback.value = res.message
            } finally {
                _controlState.update { it.copy(isBusy = false) }
            }
        }
    }

    private suspend fun refreshControlStateInternal() {
        val snap = snapshot.value
        val isAuth = snap.sessionInfo.state == AuthSessionState.AUTHENTICATED
        if (!isAuth || snap.connectionState == ConnectionState.UNREACHABLE) {
            _controlState.value = RouterControlState()
            return
        }
        val baseUrl = resolveActiveBaseUrl()
        val refreshed = controlRepository.refreshControlState(baseUrl, true) {
            authRepository.tryAutoRelogin()
        }
        _controlState.update { current ->
            current.copy(
                mobileDataEnabled = refreshed.mobileDataEnabled ?: current.mobileDataEnabled,
                networkModeCode = refreshed.networkModeCode ?: current.networkModeCode,
                networkBandHex = refreshed.networkBandHex ?: current.networkBandHex,
                lteBandHex = refreshed.lteBandHex ?: current.lteBandHex,
                networkModeList = refreshed.networkModeList.ifEmpty { current.networkModeList },
                connectModeAuto = refreshed.connectModeAuto ?: current.connectModeAuto,
                connectModeIdleMinutes = refreshed.connectModeIdleMinutes ?: current.connectModeIdleMinutes,
                lteBandMask = refreshed.lteBandMask ?: current.lteBandMask,
                lteBandOptions = refreshed.lteBandOptions.ifEmpty { current.lteBandOptions },
                connectMode = refreshed.connectMode ?: current.connectMode,
                idleTimeout = refreshed.idleTimeout ?: current.idleTimeout,
                ledEnabled = refreshed.ledEnabled ?: current.ledEnabled,
                natType = refreshed.natType ?: current.natType,
                sipAlgEnabled = refreshed.sipAlgEnabled ?: current.sipAlgEnabled,
                httpsRemoteEnabled = refreshed.httpsRemoteEnabled ?: current.httpsRemoteEnabled,
                guestWifiEnabled = refreshed.guestWifiEnabled ?: current.guestWifiEnabled,
                guestWifiDurationHours = refreshed.guestWifiDurationHours ?: current.guestWifiDurationHours,
                // Wi-Fi details were previously dropped here, so the editor lost SSID/security data.
                wifiConfig = refreshed.wifiConfig?.merge(current.wifiConfig) ?: current.wifiConfig,
                wpsEnabled = refreshed.wpsEnabled ?: current.wpsEnabled,
                wifiPrimaryHidden = refreshed.wifiPrimaryHidden ?: current.wifiPrimaryHidden,
                trafficSettings = refreshed.trafficSettings ?: current.trafficSettings,
                autoReboot = refreshed.autoReboot ?: current.autoReboot,
                securityAndDhcp = refreshed.securityAndDhcp
            )
        }
    }

    private fun resolveActiveBaseUrl(): String {
        val snap = snapshot.value
        return snap.sessionInfo.activeBaseUrl
            ?: authRepository.resolveBaseUrl(
                snap.targetHost,
                snap.activeProtocolUsed?.lowercase(),
                _selectedProtocol.value
            )
    }

    private fun startLockoutTicker(untilMillis: Long) {
        if (lockoutTickerJob?.isActive == true) return
        lockoutTickerJob = viewModelScope.launch {
            while (isActive) {
                val rem = ((untilMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                _lockoutRemainingSeconds.value = rem
                if (rem <= 0L) break
                delay(1000L)
            }
        }
    }

    private fun restartAutoRefreshLoop() {
        autoRefreshJob?.cancel()
        val interval = _refreshInterval.value
        if (interval == RefreshIntervalOption.MANUAL) return

        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(interval.seconds * 1000L)
                val snap = snapshot.value
                if (snap.connectionState == ConnectionState.CONNECTED ||
                    snap.connectionState == ConnectionState.PARTIAL
                ) {
                    repository.refreshTelemetryOnly()
                }
            }
        }
    }

    fun buildHeadersText(): String {
        val snap = snapshot.value
        val raw = buildString {
            snap.httpProbe?.takeIf { it.headers.isNotEmpty() }?.let { probe ->
                appendLine("=== HTTP (${probe.finalUrl ?: probe.requestUrl}) [${probe.statusCode}] ===")
                probe.headers.forEach { appendLine("${it.name}: ${it.value}") }
                appendLine()
            }
            snap.httpsProbe?.takeIf { it.headers.isNotEmpty() }?.let { probe ->
                appendLine("=== HTTPS (${probe.finalUrl ?: probe.requestUrl}) [${probe.statusCode}] ===")
                probe.headers.forEach { appendLine("${it.name}: ${it.value}") }
            }
        }.trim()
        return HuaweiCryptoUtils.redactSensitiveText(raw)
    }

    fun buildDeviceInfoText(): String {
        val dev = snapshot.value.deviceInfo
        val mon = snapshot.value.monitoringStatus
        return buildString {
            appendLine("Устройство: ${dev.model.value ?: "Не определено"}")
            appendLine("Производитель: ${dev.manufacturer.value ?: "Недоступно"}")
            appendLine("Аппаратная ревизия: ${dev.hardwareVersion.value ?: "Недоступно"}")
            appendLine("Прошивка: ${dev.firmwareVersion.value ?: "Недоступно"}")
            appendLine("WebUI: ${dev.webUiVersion.value ?: "Недоступно"}")
            appendLine("IMEI: ${dev.imei.value ?: "Недоступно"}")
            appendLine("IMSI: ${dev.imsi.value ?: "Недоступно"}")
            appendLine("ICCID: ${dev.iccid.value ?: "Недоступно"}")
            appendLine("Температура: ${dev.temperature.value ?: "Недоступно"}")
            appendLine("Серийный номер: ${dev.serialNumber.value ?: "Недоступно"}")
            appendLine("Идентификаторы: ${dev.deviceIdentifiers.value ?: "Недоступно"}")
            appendLine("Платформа: ${dev.platformInfo.value ?: "Недоступно"}")
            mon.uptimeSeconds?.let { appendLine("Время работы: ${NetworkUtils.formatDurationSeconds(it)}") }
            mon.batteryPercent?.let { appendLine("Батарея: $it% (${mon.batteryStatusText ?: "—"})") }
            dev.extraAttributes.forEach { (k, v) -> appendLine("$k: $v") }
        }.trim()
    }

    fun buildSummaryText(): String {
        val snap = snapshot.value
        val dev = snap.deviceInfo
        val net = snap.mobileNetwork
        val sig = snap.radioSignal
        val wifi = snap.wifiInfo
        val traffic = snap.trafficStats
        val raw = buildString {
            appendLine("Huawei Router Inspector — Диагностический отчёт")
            appendLine("Время: ${NetworkUtils.formatTimestamp(snap.timestampMillis)}")
            appendLine("Цель: ${snap.targetHost} (${snap.protocolMode.labelRu})")
            appendLine("Подключение: ${snap.connectionState.labelRu}")
            appendLine("Семья / Протокол: ${snap.sessionInfo.authProfile.family.labelRu} / ${snap.sessionInfo.authProfile.protocolKind.labelRu} [${snap.sessionInfo.authProfile.provenance.codeLabel}]")
            appendLine("Шлюз Wi-Fi: ${snap.detectedGatewayIp ?: "Не определён"}")
            appendLine()
            appendLine("[Устройство]")
            appendLine("Модель: ${dev.model.value ?: "Не определена"}")
            appendLine("Производитель: ${dev.manufacturer.value ?: "Недоступно"}")
            appendLine("Ревизия HW: ${dev.hardwareVersion.value ?: "Недоступно"}")
            appendLine("Прошивка: ${dev.firmwareVersion.value ?: "Недоступно"}")
            appendLine("WebUI: ${dev.webUiVersion.value ?: "Недоступно"}")
            appendLine("IMEI: ${dev.imei.value ?: "Недоступно"} | IMSI: ${dev.imsi.value ?: "Недоступно"} | ICCID: ${dev.iccid.value ?: "Недоступно"}")
            appendLine("Температура: ${dev.temperature.value ?: "Недоступно"}")
            appendLine("Серийный номер: ${dev.serialNumber.value ?: "Недоступно"}")
            net.batteryPercent?.let { appendLine("Батарея: $it% (${net.batteryStatusText ?: "—"})") }
            net.uptimeSeconds?.let { appendLine("Аптайм: ${NetworkUtils.formatDurationSeconds(it)}") }
            appendLine()
            appendLine("[Мобильная сеть, WAN и сигнал]")
            appendLine("Оператор: ${net.operatorName ?: "Недоступно"}")
            appendLine("Тип сети: ${net.networkType ?: "Недоступно"}")
            appendLine("SIM: ${net.simStatus ?: "Недоступно"} | SIM-Lock: ${net.simLockStatus ?: "Недоступно"} | Роуминг: ${net.roamingStatus ?: "Недоступно"}")
            appendLine("WAN IPv4: ${net.wanIpAddress ?: "Недоступно"} | WAN IPv6: ${net.wanIpv6Address ?: "Недоступно"}")
            appendLine("Шлюз / DNS: ${net.defaultGateway ?: "—"} / ${net.dnsServers ?: listOfNotNull(net.primaryDns, net.secondaryDns).joinToString(", ").ifBlank { "Недоступно" }}")
            appendLine("RSRP: ${sig.rsrpRaw ?: "Недоступно"} | RSRQ: ${sig.rsrqRaw ?: "Недоступно"} | RSSI: ${sig.rssiRaw ?: "Недоступно"} | SINR: ${sig.sinrRaw ?: "Недоступно"}")
            appendLine("Cell ID: ${sig.cellId ?: "Недоступно"} | PCI: ${sig.pci ?: "Недоступно"} | TAC: ${sig.tac ?: "Недоступно"} | LAC: ${sig.lac ?: "Недоступно"} | EARFCN: ${sig.earfcn ?: "Недоступно"} | Band: ${sig.lteBand ?: "Недоступно"}")
            appendLine()
            appendLine("[Wi-Fi и трафик]")
            appendLine("SSID: ${wifi.ssid ?: "Недоступно"} | Канал: ${wifi.channel ?: "—"} | Диапазон: ${wifi.frequencyBand ?: "—"}")
            appendLine("Клиентов Wi-Fi: ${wifi.connectedClientsCount?.toString() ?: "Недоступно"} / ${wifi.totalWifiUserCapacity?.toString() ?: "—"}")
            appendLine("Трафик всего: ↓ ${NetworkUtils.formatBytes(traffic.totalDownloadBytes)} / ↑ ${NetworkUtils.formatBytes(traffic.totalUploadBytes)}")
            if (traffic.monthDownloadBytes != null || traffic.monthUploadBytes != null) {
                appendLine("За месяц: ↓ ${NetworkUtils.formatBytes(traffic.monthDownloadBytes)} / ↑ ${NetworkUtils.formatBytes(traffic.monthUploadBytes)}")
            }
            if (snap.diagnosticSteps.isNotEmpty()) {
                appendLine()
                appendLine("[Пошаговая диагностика (13 шагов)]")
                snap.diagnosticSteps.forEach { step ->
                    appendLine("${step.stepNumber}. ${step.title}: ${step.status.labelRu} — ${step.detail}")
                }
            }
            if (snap.capabilityMatrix.isNotEmpty()) {
                appendLine()
                appendLine("[Возможности API]")
                snap.capabilityMatrix.forEach { cap ->
                    appendLine("${cap.groupName}: ${cap.status.labelRu} (${cap.detail})")
                }
            }
        }.trim()
        return HuaweiCryptoUtils.redactSensitiveText(raw)
    }

    private fun loadRefreshInterval(): RefreshIntervalOption {
        val raw = prefs.getString(KEY_REFRESH_INTERVAL, null) ?: return RefreshIntervalOption.MANUAL
        return RefreshIntervalOption.entries.firstOrNull { it.name == raw } ?: RefreshIntervalOption.MANUAL
    }

    private fun loadThemeStyle(): ThemeStyleOption {
        val raw = prefs.getString(KEY_THEME_STYLE, null) ?: return ThemeStyleOption.DEEP_TECH_NAVY
        return ThemeStyleOption.entries.firstOrNull { it.name == raw } ?: ThemeStyleOption.DEEP_TECH_NAVY
    }

    companion object {
        private const val PREFS_NAME = "router_inspector_prefs"
        private const val KEY_REFRESH_INTERVAL = "refresh_interval"
        private const val KEY_THEME_STYLE = "theme_style"
        private const val KEY_MONITOR_INTERVAL = "monitor_interval"

        /** Local traffic samples: one per minute at most, even on a faster refresh. */
        private const val LOCAL_TRAFFIC_INTERVAL_MS = 60_000L
    }
}
