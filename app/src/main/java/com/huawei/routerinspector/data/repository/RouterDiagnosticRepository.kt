package com.huawei.routerinspector.data.repository

import android.content.Context
import com.huawei.routerinspector.diagnostics.RouterProbe
import com.huawei.routerinspector.models.ConnectionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.utils.NetworkUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class RouterDiagnosticRepository(
    private val appContext: Context,
    private val routerProbe: RouterProbe = RouterProbe()
) {
    private val _snapshot = MutableStateFlow(
        DiagnosticSnapshot(
            detectedGatewayIp = NetworkUtils.detectWifiGatewayIp(appContext)
        )
    )
    val snapshot: StateFlow<DiagnosticSnapshot> = _snapshot.asStateFlow()

    fun refreshGatewayDetection() {
        val gateway = NetworkUtils.detectWifiGatewayIp(appContext)
        _snapshot.update { it.copy(detectedGatewayIp = gateway) }
    }

    fun updateTargetHost(host: String) {
        _snapshot.update { it.copy(targetHost = host) }
    }

    fun updateProtocolMode(mode: ProtocolScheme) {
        _snapshot.update { it.copy(protocolMode = mode) }
    }

    suspend fun runDiagnostics(rawHost: String, protocolMode: ProtocolScheme) {
        val sanitizedHost = NetworkUtils.sanitizeHost(rawHost)
        val gateway = NetworkUtils.detectWifiGatewayIp(appContext)

        _snapshot.update {
            it.copy(
                targetHost = sanitizedHost,
                protocolMode = protocolMode,
                connectionState = ConnectionState.PROBING,
                detectedGatewayIp = gateway,
                summaryMessage = "Выполняется read-only опрос $sanitizedHost…"
            )
        }

        val result = routerProbe.inspect(
            host = sanitizedHost,
            protocolScheme = protocolMode,
            detectedGatewayIp = gateway
        )
        _snapshot.value = result
    }
}
