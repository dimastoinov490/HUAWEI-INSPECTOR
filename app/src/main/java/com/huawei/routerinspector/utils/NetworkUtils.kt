package com.huawei.routerinspector.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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

    fun detectWifiGatewayIp(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return null
            val network = cm.activeNetwork ?: return null
            val caps = cm.getNetworkCapabilities(network)
            val isWifiOrEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
            if (!isWifiOrEthernet) return null

            val linkProperties = cm.getLinkProperties(network) ?: return null
            linkProperties.routes
                .firstOrNull { route ->
                    route.isDefaultRoute && route.gateway is Inet4Address
                }
                ?.gateway
                ?.hostAddress
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }
}
