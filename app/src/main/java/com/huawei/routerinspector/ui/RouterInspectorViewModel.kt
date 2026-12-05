package com.huawei.routerinspector.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huawei.routerinspector.data.repository.RouterDiagnosticRepository
import com.huawei.routerinspector.hilink.HiLinkAuthOutcome
import com.huawei.routerinspector.hilink.HuaweiCryptoUtils
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.utils.NetworkUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RouterInspectorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = RouterDiagnosticRepository(application.applicationContext)

    val snapshot: StateFlow<DiagnosticSnapshot> = repository.snapshot

    private val _hostInput = MutableStateFlow("192.168.8.1")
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
    }

    fun openLoginDialog() {
        _showLoginDialog.value = true
    }

    fun dismissLoginDialog() {
        _showLoginDialog.value = false
    }

    fun onHostInputChanged(newValue: String) {
        _hostInput.value = newValue
        if (_hostError.value != null && NetworkUtils.isValidHostOrIp(newValue)) {
            _hostError.value = null
        }
    }

    fun applyHostPreset(host: String) {
        _hostInput.value = host
        _hostError.value = null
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

    fun refreshGateway() {
        repository.refreshGatewayDetection()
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
        if (_isLoggingIn.value) return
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
        return buildString {
            appendLine("Устройство: ${dev.model.value ?: "Не определено"}")
            appendLine("Производитель: ${dev.manufacturer.value ?: "Недоступно"}")
            appendLine("Аппаратная ревизия: ${dev.hardwareVersion.value ?: "Недоступно"}")
            appendLine("Прошивка: ${dev.firmwareVersion.value ?: "Недоступно"}")
            appendLine("WebUI: ${dev.webUiVersion.value ?: "Недоступно"}")
            appendLine("IMEI: ${dev.imei.value ?: "Недоступно"}")
            appendLine("Серийный номер: ${dev.serialNumber.value ?: "Недоступно"}")
            appendLine("Идентификаторы: ${dev.deviceIdentifiers.value ?: "Недоступно"}")
            appendLine("Платформа: ${dev.platformInfo.value ?: "Недоступно"}")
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
            appendLine("Сессия: ${snap.sessionInfo.state.labelRu} (${snap.sessionInfo.authProfile.protocolKind.labelRu})")
            appendLine("Шлюз Wi-Fi: ${snap.detectedGatewayIp ?: "Не определён"}")
            appendLine()
            appendLine("[Устройство]")
            appendLine("Модель: ${dev.model.value ?: "Не определена"}")
            appendLine("Производитель: ${dev.manufacturer.value ?: "Недоступно"}")
            appendLine("Ревизия HW: ${dev.hardwareVersion.value ?: "Недоступно"}")
            appendLine("Прошивка: ${dev.firmwareVersion.value ?: "Недоступно"}")
            appendLine("WebUI: ${dev.webUiVersion.value ?: "Недоступно"}")
            appendLine("IMEI: ${dev.imei.value ?: "Недоступно"}")
            appendLine("Серийный номер: ${dev.serialNumber.value ?: "Недоступно"}")
            appendLine()
            appendLine("[Мобильная сеть и сигнал]")
            appendLine("Оператор: ${net.operatorName ?: "Недоступно"}")
            appendLine("Тип сети: ${net.networkType ?: "Недоступно"}")
            appendLine("SIM: ${net.simStatus ?: "Недоступно"}")
            appendLine("RSRP: ${sig.rsrpRaw ?: "Недоступно"} | RSRQ: ${sig.rsrqRaw ?: "Недоступно"} | RSSI: ${sig.rssiRaw ?: "Недоступно"} | SINR: ${sig.sinrRaw ?: "Недоступно"}")
            appendLine("Cell ID: ${sig.cellId ?: "Недоступно"} | PCI: ${sig.pci ?: "Недоступно"} | EARFCN: ${sig.earfcn ?: "Недоступно"} | Band: ${sig.lteBand ?: "Недоступно"}")
            appendLine()
            appendLine("[Wi-Fi и трафик]")
            appendLine("SSID: ${wifi.ssid ?: "Недоступно"} | Канал: ${wifi.channel ?: "—"} | Диапазон: ${wifi.frequencyBand ?: "—"}")
            appendLine("Клиентов Wi-Fi: ${wifi.connectedClientsCount?.toString() ?: "Недоступно"}")
            appendLine("Трафик всего: ↓ ${NetworkUtils.formatBytes(traffic.totalDownloadBytes)} / ↑ ${NetworkUtils.formatBytes(traffic.totalUploadBytes)}")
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
}
