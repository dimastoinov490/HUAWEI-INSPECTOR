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
