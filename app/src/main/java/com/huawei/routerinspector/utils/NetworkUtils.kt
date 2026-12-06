package com.huawei.routerinspector.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.distinctUntilChanged
import java.net.Inet4Address
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NetworkUtils {

    private val ipv4Regex = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )

    private val hostnameRegex = Regex(
        "^[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?)*$"
    )

    fun sanitizeHost(rawInput: String): String {
        return rawInput.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore("?")
            .trim()
    }

    fun isValidHostOrIp(rawInput: String): Boolean {
        val host = sanitizeHost(rawInput)
        if (host.isEmpty() || host.length > 253) return false
        val hostWithoutPort = host.substringBefore(":")
        val portPart = host.substringAfter(":", "")
        if (host.contains(":")) {
            val port = portPart.toIntOrNull() ?: return false
            if (port !in 1..65535) return false
        }
        if (hostWithoutPort.all { it.isDigit() || it == '.' }) {
            return ipv4Regex.matches(hostWithoutPort)
        }
        return hostnameRegex.matches(hostWithoutPort)
    }

    fun formatTimestamp(millis: Long?): String {
        if (millis == null) return "Не выполнялась"
        val formatter = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.forLanguageTag("ru-RU"))
        return formatter.format(Date(millis))
    }

    fun formatBytes(bytes: Long?): String {
        if (bytes == null) return "Недоступно"
        if (bytes < 0) return "0 Б"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        val tb = gb * 1024.0
        return when {
            bytes < 1024 -> "$bytes Б"
            bytes < mb -> String.format(Locale.US, "%.1f КБ", bytes / kb)
            bytes < gb -> String.format(Locale.US, "%.2f МБ", bytes / mb)
            bytes < tb -> String.format(Locale.US, "%.2f ГБ", bytes / gb)
            else -> String.format(Locale.US, "%.2f ТБ", bytes / tb)
        }
    }

    fun formatSpeedBytesPerSec(bytesPerSec: Long?): String {
        if (bytesPerSec == null) return "Недоступно"
        if (bytesPerSec <= 0) return "0 Б/с"
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytesPerSec < 1024 -> "$bytesPerSec Б/с"
            bytesPerSec < mb -> String.format(Locale.US, "%.1f КБ/с", bytesPerSec / kb)
            else -> String.format(Locale.US, "%.2f МБ/с", bytesPerSec / mb)
        }
    }

    fun formatDurationSeconds(seconds: Long?): String {
        if (seconds == null) return "Недоступно"
        val s = seconds.coerceAtLeast(0L)
        val days = s / 86400
        val hours = (s % 86400) / 3600
        val mins = (s % 3600) / 60
        val secs = s % 60
        return if (days > 0) {
            String.format(Locale.US, "%dд %02d:%02d:%02d", days, hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
        }
    }

    fun isWifiOrEthernetConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun detectWifiGatewayIp(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return null
            val network = cm.activeNetwork ?: return null
            val caps = cm.getNetworkCapabilities(network)
            val isWifiOrEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
            if (!isWifiOrEthernet) return null

            extractGatewayIpv4(cm.getLinkProperties(network))
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    data class WifiNetworkState(
        val isWifiConnected: Boolean,
        val gatewayIp: String?
    )

    fun observeWifiGatewayChanges(context: Context): kotlinx.coroutines.flow.Flow<WifiNetworkState> =
        kotlinx.coroutines.flow.callbackFlow {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm == null) {
                trySend(WifiNetworkState(isWifiConnected = false, gatewayIp = null))
                close()
                return@callbackFlow
            }

            fun emitCurrent() {
                val connected = isWifiOrEthernetConnected(context)
                val gw = if (connected) detectWifiGatewayIp(context) else null
                trySend(WifiNetworkState(isWifiConnected = connected, gatewayIp = gw))
            }

            emitCurrent()

            val request = android.net.NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    emitCurrent()
                }

                override fun onLinkPropertiesChanged(
                    network: android.net.Network,
                    linkProperties: android.net.LinkProperties
                ) {
                    val gw = extractGatewayIpv4(linkProperties) ?: detectWifiGatewayIp(context)
                    trySend(WifiNetworkState(isWifiConnected = true, gatewayIp = gw))
                }

                override fun onCapabilitiesChanged(
                    network: android.net.Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    emitCurrent()
                }

                override fun onLost(network: android.net.Network) {
                    emitCurrent()
                }
            }

            val registered = try {
                cm.registerNetworkCallback(request, callback)
                true
            } catch (_: SecurityException) {
                false
            } catch (_: Exception) {
                false
            }

            awaitClose {
                if (registered) {
                    runCatching { cm.unregisterNetworkCallback(callback) }
                }
            }
        }.distinctUntilChanged()

    private fun extractGatewayIpv4(linkProperties: android.net.LinkProperties?): String? {
        if (linkProperties == null) return null
        return linkProperties.routes
            .firstOrNull { route ->
                route.isDefaultRoute && route.gateway is Inet4Address
            }
            ?.gateway
            ?.hostAddress
    }
}
