package com.huawei.routerinspector.scanner

/**
 * Redacts secrets from text before it is written to reports, logs or the research archive.
 *
 * Conservative: removes values that look like credentials, tokens, cookies, IMEI, phone numbers
 * and SMS bodies, while keeping structure and field names so the data stays useful for research.
 */
object SecretRedactor {

    private val SECRET_KEY_VALUE = Regex(
        """(?i)("?(?:password|passwd|pwd|token|csrf|sessionid|session_id|cookie|authorization|apikey|api_key|secret|privatekey|private_key|wpapsk|wpa_psk|psk|imei|imsi|iccid|msisdn|phone|phonenumber|phone_number|smsbody|sms_body|content)"?\s*[:=]\s*")([^"]*)(")"""
    )

    private val XML_TAG_VALUE = Regex(
        """(?i)(<(?:Password|password|Passwd|passwd|Token|token|Csrf|csrf|SessionID|SessionId|Cookie|Authorization|ApiKey|Secret|PrivateKey|WpaPsk|WifiWpapsk|Imei|Imsi|Iccid|Msisdn|Phone|PhoneNumber|SmsContent|Content|smsbody|sms_body)\b[^>]*>)([^<]*)(</[^>]*>)"""
    )

    // IMEI (15 digits), RU MSISDN (11 digits starting with 7/8), long hex tokens.
    // A generic "7+ digits" rule used to replace sizes, timestamps and firmware build numbers,
    // which made the archive useless for research; only credential-shaped runs are masked now.
    private val IMEI_LIKE = Regex("\\b\\d{15}\\b")
    private val MSISDN_LIKE = Regex("\\b(?:\\+7|8)\\d{10}\\b")
    private val LONG_HEX_TOKEN = Regex("\\b[0-9a-fA-F]{24,}\\b")
    private val SESSION_COOKIE = Regex("(?i)(sessionid|jsessionid|__requestverificationtoken)=[^;\\s&]+")
    private val URL_SECRET_PARAM = Regex(
        "(?i)([?&](?:password|passwd|pwd|token|csrf|sessionid|session_id|__requestverificationtoken|apikey|api_key|secret|key)=)([^&\\s#]+)"
    )

    fun redact(text: String?): String {
        if (text.isNullOrBlank()) return text.orEmpty()
        var result = text
        result = SECRET_KEY_VALUE.replace(result) { m -> "${m.groupValues[1]}[REDACTED]${m.groupValues[3]}" }
        result = XML_TAG_VALUE.replace(result) { m -> "${m.groupValues[1]}[REDACTED]${m.groupValues[3]}" }
        result = SESSION_COOKIE.replace(result) { m -> "${m.groupValues[1]}=[REDACTED]" }
        result = URL_SECRET_PARAM.replace(result) { m -> "${m.groupValues[1]}[REDACTED]" }
        result = IMEI_LIKE.replace(result, "[IMEI_REDACTED]")
        result = MSISDN_LIKE.replace(result, "[PHONE_REDACTED]")
        result = LONG_HEX_TOKEN.replace(result, "[TOKEN_REDACTED]")
        return result
    }

    /** Redacts only credentials carried in a URL, keeping the path and ordinary query keys. */
    fun redactUrl(url: String?): String {
        if (url.isNullOrBlank()) return url.orEmpty()
        var result = URL_SECRET_PARAM.replace(url) { m -> "${m.groupValues[1]}[REDACTED]" }
        result = SESSION_COOKIE.replace(result) { m -> "${m.groupValues[1]}=[REDACTED]" }
        result = MSISDN_LIKE.replace(result, "[PHONE_REDACTED]")
        return result
    }

    fun redactHeaders(headers: List<com.huawei.routerinspector.models.HttpHeaderEntry>): Map<String, String> {
        val out = linkedMapOf<String, String>()
        headers.forEach { h ->
            val name = h.name
            val lower = name.lowercase()
            val value = when {
                lower == "cookie" || lower == "set-cookie" -> "[REDACTED]"
                lower.contains("token") || lower.contains("authorization") -> "[REDACTED]"
                else -> redact(h.value)
            }
            out[name] = value
        }
        return out
    }
}
