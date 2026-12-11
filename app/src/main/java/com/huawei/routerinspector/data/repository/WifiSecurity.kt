package com.huawei.routerinspector.data.repository

import java.util.Locale

/**
 * Wi-Fi security values that are confirmed for the Huawei E5576-322 WebUI.
 *
 * Status: CONFIRMED IN WEBUI (router `/api/wlan/multi-basic-settings`,
 * `/api/wlan/multi-security-settings-ex`). Only the values below are shown in the UI.
 * `WPA-PSK`, `WPA3` and `OPEN` are not offered because the E5576-322 WebUI does not show them.
 * Unknown values that the router returns are kept as-is and are never replaced by a default.
 */
object WifiSecurity {

    const val WEP = "WEP"
    const val WPA2_PSK = "WPA2-PSK"
    const val WPA_WPA2_PSK = "WPA/WPA2-PSK"

    const val AES = "AES"
    const val TKIP = "TKIP"
    const val MIX = "MIX"

    /** CONFIRMED IN WEBUI: authentication mode list of the E5576-322. */
    val authModes: List<String> = listOf(WEP, WPA2_PSK, WPA_WPA2_PSK)

    /** CONFIRMED IN WEBUI: cipher list of the E5576-322. */
    val encryptionModes: List<String> = listOf(AES, TKIP, MIX)

    private val authAliases: Map<String, String> = mapOf(
        "WEP" to WEP,
        "WPA2-PSK" to WPA2_PSK,
        "WPA2PSK" to WPA2_PSK,
        "WPA/WPA2-PSK" to WPA_WPA2_PSK,
        "WPA/WPA2PSK" to WPA_WPA2_PSK,
        "WPA-WPA2-PSK" to WPA_WPA2_PSK
    )

    private val encryptionAliases: Map<String, String> = mapOf(
        "AES" to AES,
        "TKIP" to TKIP,
        "MIX" to MIX,
        "MIXED" to MIX,
        "TKIP/AES" to MIX,
        "TKIP+AES" to MIX,
        "TKIPANDAES" to MIX
    )

    private val wepKeyPattern = Regex("^([0-9A-Fa-f]{10}|[0-9A-Fa-f]{26})$")

    /** Returns the confirmed spelling for a known mode, or `null` when the value is not confirmed. */
    fun canonicalAuth(raw: String?): String? =
        authAliases[raw?.trim()?.uppercase(Locale.ROOT) ?: return null]

    fun canonicalEncryption(raw: String?): String? =
        encryptionAliases[raw?.trim()?.uppercase(Locale.ROOT) ?: return null]

    fun isKnownAuth(raw: String?): Boolean = canonicalAuth(raw) != null

    fun isKnownEncryption(raw: String?): Boolean = canonicalEncryption(raw) != null

    /**
     * Value to write back. Known values get the confirmed spelling, unknown values are preserved
     * verbatim so that a save never downgrades or replaces them with a default.
     */
    fun normalizeAuthForWrite(raw: String?): String? =
        canonicalAuth(raw) ?: raw?.trim()?.takeIf { it.isNotEmpty() }

    fun normalizeEncryptionForWrite(raw: String?): String? =
        canonicalEncryption(raw) ?: raw?.trim()?.takeIf { it.isNotEmpty() }

    /** WEP has no AES/TKIP/MIX choice in the WebUI, so the cipher picker is hidden for it. */
    fun supportsCipher(authMode: String?): Boolean {
        if (authMode.isNullOrBlank()) return true
        return canonicalAuth(authMode) != WEP
    }

    /**
     * Password check for the selected mode. A blank password means "keep the current one",
     * so it returns `null`.
     */
    fun passwordError(authMode: String?, password: String?): String? {
        if (password.isNullOrEmpty()) return null
        return when (canonicalAuth(authMode)) {
            WEP -> if (password.length == 5 || password.length == 13 || wepKeyPattern.matches(password)) {
                null
            } else {
                "Ключ WEP: 5 или 13 символов либо 10 или 26 hex-символов"
            }
            else -> when {
                password.length < 8 -> "Минимум 8 символов"
                password.length > 63 -> "Максимум 63 символа"
                else -> null
            }
        }
    }

    /** CONFIRMED IN WEBUI: 802.11 modes that the E5576-322 WebUI offers. */
    val wifiModes: List<String> = listOf("802.11b/g/n", "802.11b/g", "802.11n")

    /** CONFIRMED IN WEBUI: 2.4 GHz channels. `0` means auto. */
    val confirmedChannels: List<String> = (1..13).map { it.toString() }

    /**
     * Channel picker. A channel that the router reported but the list does not hold is kept and
     * shown as the current value, so a save never replaces it with "auto".
     */
    fun channelChoices(current: String?): List<Pair<String, String>> {
        val base = listOf("0" to "Авто") + confirmedChannels.map { it to it }
        val unknown = current?.trim()?.takeIf { it.isNotEmpty() && base.none { c -> c.first == it } }
        return if (unknown == null) base else base + (unknown to "$unknown (текущий)")
    }

    /** Mode picker: confirmed modes plus the current value when the router reports another one. */
    fun wifiModeChoices(current: String?): List<String> {
        val unknown = current?.trim()?.takeIf { it.isNotEmpty() && it !in wifiModes }
        return if (unknown == null) wifiModes else wifiModes + unknown
    }

    /** Options for the picker: confirmed modes plus the current value when it is not confirmed. */
    fun authChoices(current: String?): List<String> =
        authModes + listOfNotNull(current?.trim()?.takeIf { it.isNotEmpty() && !isKnownAuth(it) })

    fun encryptionChoices(current: String?): List<String> =
        encryptionModes + listOfNotNull(current?.trim()?.takeIf { it.isNotEmpty() && !isKnownEncryption(it) })
}
