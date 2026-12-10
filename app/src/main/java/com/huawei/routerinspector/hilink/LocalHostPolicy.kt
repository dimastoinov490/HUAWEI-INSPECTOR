package com.huawei.routerinspector.hilink

import java.util.Locale

/**
 * Address policy for the local router.
 *
 * The E5576-322 WebUI uses plain HTTP on the local network, so the app cannot require HTTPS.
 * The app can still keep the session cookie, the CSRF token and the router password inside the
 * local network. [mayReceiveCredentials] is the single rule for that.
 *
 * Status: this is an app-side policy, not a router fact. The router address itself is confirmed
 * as 192.168.8.1 (CONFIRMED ON ROUTER, see docs/FIRMWARE_UPDATE_RESEARCH.md).
 */
object LocalHostPolicy {

    private val ipv4Pattern = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    /**
     * Returns the host of a URL or of a bare host input, in lower case, without scheme, user
     * info and port. Returns `null` when no host can be read.
     */
    fun hostOf(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val withoutScheme = if (trimmed.contains("://")) {
            trimmed.substringAfter("://")
        } else {
            trimmed
        }
        if (withoutScheme.isEmpty()) return null
        // Drop user:password@ — credentials must never select the target host.
        val withoutUserInfo = withoutScheme.substringAfterLast('@')
        val authority = withoutUserInfo
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        val hostPart = when {
            withoutUserInfo.startsWith("[") -> withoutUserInfo.substringAfter("[").substringBefore("]")
            // A bare IPv6 address has more than one colon and no port.
            authority.count { it == ':' } > 1 -> authority
            else -> authority.substringBefore(':')
        }
        return hostPart.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
    }

    fun isLoopbackHost(host: String): Boolean {
        val h = host.trim().lowercase(Locale.ROOT)
        return h == "localhost" || h == "::1" || h.startsWith("127.")
    }

    /** IPv4 ranges that cannot be routed on the public Internet. */
    fun isPrivateIpv4Host(host: String): Boolean {
        val h = host.trim()
        if (!ipv4Pattern.matches(h)) return false
        val parts = h.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return false
        val (a, b) = parts
        return when {
            a == 10 -> true
            a == 127 -> true
            a == 169 && b == 254 -> true
            a == 172 && b in 16..31 -> true
            a == 192 && b == 168 -> true
            else -> false
        }
    }

    fun isPrivateIpv6Host(host: String): Boolean {
        val h = host.trim().lowercase(Locale.ROOT)
        if (h == "::1") return true
        return h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")
    }

    /** Single-label names (`router`, `mifi`) and the usual local suffixes count as local. */
    fun isLocalHostName(host: String): Boolean {
        val h = host.trim().lowercase(Locale.ROOT)
        if (h.isEmpty() || h.contains('.').not()) return h.isNotEmpty()
        return h.endsWith(".local") ||
            h.endsWith(".lan") ||
            h.endsWith(".home") ||
            h.endsWith(".localdomain") ||
            h.endsWith(".internal")
    }

    /**
     * True when the host is loopback, a private IPv4/IPv6 address or a local name.
     * Accepts a full URL, `host:port` or a bare host.
     */
    fun isPrivateOrLocalHost(rawHost: String): Boolean {
        val host = hostOf(rawHost) ?: return false
        return isLoopbackHost(host) || isPrivateIpv4Host(host) ||
            isPrivateIpv6Host(host) || isLocalHostName(host)
    }

    /** The session cookie, the CSRF token and the password may go only to a local address. */
    fun mayReceiveCredentials(url: String): Boolean = isPrivateOrLocalHost(url)

    /** Plain HTTP is expected on the local router. The UI shows this as a warning. */
    fun isCleartext(url: String): Boolean =
        url.trim().startsWith("http://", ignoreCase = true)
}
