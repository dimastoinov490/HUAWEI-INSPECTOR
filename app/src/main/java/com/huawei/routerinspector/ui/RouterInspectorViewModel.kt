package com.huawei.routerinspector.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huawei.routerinspector.data.repository.RouterControlRepository
import com.huawei.routerinspector.data.repository.RouterDiagnosticRepository
import com.huawei.routerinspector.hilink.HiLinkAuthOutcome
import com.huawei.routerinspector.hilink.HuaweiCryptoUtils
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.models.RefreshIntervalOption
import com.huawei.routerinspector.models.ThemeStyleOption
import com.huawei.routerinspector.utils.NetworkUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RouterInspectorViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val repository = RouterDiagnosticRepository(application.applicationContext)
    private val controlRepository = RouterControlRepository(repository.client) { repository.tryAutoRelogin() }

    val snapshot: StateFlow<DiagnosticSnapshot> = repository.snapshot

    val researchState = repository.researchState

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

    private val _actionInProgress = MutableStateFlow(false)
    val actionInProgress: StateFlow<Boolean> = _actionInProgress.asStateFlow()

    private val _actionFeedback = MutableStateFlow<String?>(null)
    val actionFeedback: StateFlow<String?> = _actionFeedback.asStateFlow()

    private var autoRefreshJob: Job? = null
    private var lockoutTickerJob: Job? = null

    init {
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

    private fun controlBaseUrl(): String = snapshot.value.targetHost

    private fun runControlAction(block: suspend () -> com.huawei.routerinspector.data.repository.RouterActionResult) {
        if (_actionInProgress.value) return
        viewModelScope.launch {
            _actionInProgress.value = true
            try {
                val result = block()
                _actionFeedback.value = result.message
                if (result.success) {
                    refreshGateway()
                    runDiagnostics()
                }
            } finally {
                _actionInProgress.value = false
            }
        }
    }

    fun setMobileDataEnabled(enabled: Boolean) {
        runControlAction { controlRepository.setMobileDataEnabled(controlBaseUrl(), enabled) }
    }

    fun setNetworkMode(networkMode: String) {
        runControlAction { controlRepository.setNetworkMode(controlBaseUrl(), networkMode) }
    }

    fun setWifiRadioEnabled(enabled: Boolean) {
        runControlAction { controlRepository.setWifiRadioEnabled(controlBaseUrl(), enabled) }
    }

    fun triggerWpsPbc() {
        runControlAction { controlRepository.triggerWpsPbc(controlBaseUrl()) }
    }

    fun clearTrafficStats() {
        runControlAction { controlRepository.clearTrafficStats(controlBaseUrl()) }
    }

    fun rebootRouter() {
        runControlAction { controlRepository.rebootRouter(controlBaseUrl()) }
    }

    fun clearActionFeedback() {
        _actionFeedback.value = null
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
                }
            } finally {
                _isLoggingIn.value = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logoutAndRefresh()
            if (!_rememberCredentials.value) {
                _passwordInput.value = ""
            }
        }
    }

    fun startResearch() {
        viewModelScope.launch { repository.startResearch() }
    }

    fun resumeResearch() {
        viewModelScope.launch { repository.resumeResearch() }
    }

    fun saveResearchReport() {
        viewModelScope.launch { repository.saveResearchReport() }
    }

    fun exportResearchPackage() {
        viewModelScope.launch { repository.exportResearchPackage() }
    }

    fun researchJsonText(): String = repository.currentResearchReport()?.toJson().orEmpty()

    fun researchText(): String = repository.currentResearchReport()?.toText().orEmpty()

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
    }
}
