package com.huawei.routerinspector.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huawei.routerinspector.data.repository.RouterDiagnosticRepository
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

    fun buildHeadersText(): String {
        val snap = snapshot.value
        return buildString {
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
    }

    fun buildSummaryText(): String {
        val snap = snapshot.value
        val dev = snap.deviceInfo
        return buildString {
            appendLine("Huawei Router Inspector 0.1.0 (Read-Only)")
            appendLine("Время: ${NetworkUtils.formatTimestamp(snap.timestampMillis)}")
            appendLine("Цель: ${snap.targetHost} (${snap.protocolMode.labelRu})")
            appendLine("Статус: ${snap.connectionState.labelRu}")
            appendLine("Шлюз Wi-Fi: ${snap.detectedGatewayIp ?: "Не определён"}")
            appendLine("Модель: ${dev.model.value ?: dev.model.confidence.labelRu} [${dev.model.confidence.labelRu}]")
            appendLine("Прошивка: ${dev.firmwareVersion.value ?: dev.firmwareVersion.confidence.labelRu} [${dev.firmwareVersion.confidence.labelRu}]")
            appendLine("WebUI: ${dev.webUiVersion.value ?: dev.webUiVersion.confidence.labelRu} [${dev.webUiVersion.confidence.labelRu}]")
            appendLine("Ревизия HW: ${dev.hardwareVersion.value ?: dev.hardwareVersion.confidence.labelRu}")
            appendLine("Сводка: ${snap.summaryMessage}")
        }.trim()
    }
}
