package com.huawei.routerinspector.scanner

/** Central fail-closed redaction for every textual value written to a research archive. */
object SecretRedactor {
    private val secretName = "(?:password|passwd|pwd|token|csrf(?:token)?|session(?:id|_id)?|cookie|set-cookie|authorization|proxy-authorization|api[_-]?key|secret|private[_-]?key|(?:wifi|wlan)[_-]?(?:password|passwd|pwd|psk|wpapsk)|(?:wifi|wlan)?(?:wpa[_-]?)?psk|imei|imsi|iccid|msisdn|phone(?:number)?|sms(?:body|content)|message(?:body|content)|content)"
    private val jsonOrAssignment = Regex("(?i)([\\\"]?$secretName[\\\"]?\\s*[:=]\\s*)(\\\"(?:\\\\.|[^\\\"])*\\\"|'(?:\\\\.|[^'])*'|[^,;\\s}\\]]+)")
    private val xmlSecretElement = Regex("(?is)<((?:[\\w.-]+:)?$secretName)\\b([^>]*)>(.*?)</\\1\\s*>")
    private val secretAttribute = Regex("(?i)(\\b(?:$secretName)\\s*=\\s*)(\\\"[^\\\"]*\\\"|'[^']*'|[^\\s>]+)")
    private val sensitiveInput = Regex("(?is)<input\\b(?=[^>]*(?:name|id)\\s*=\\s*(['\\\"]?)$secretName\\1)[^>]*>")
    private val inputValue = Regex("(?i)(\\bvalue\\s*=\\s*)(\\\"[^\\\"]*\\\"|'[^']*'|[^\\s>]+)")
    private val bearer = Regex("(?i)(\\bBearer\\s+)[A-Za-z0-9._~+/-]+=*")
    private val authHeader = Regex("(?im)(\\b(?:authorization|proxy-authorization)\\s*:\\s*)(?:Basic|Bearer)?\\s*[^\\r\\n]+")
    private val cookieHeader = Regex("(?im)(\\b(?:cookie|set-cookie)\\s*:\\s*)[^\\r\\n]+")
    private val urlUserInfo = Regex("(?i)(https?://)[^/@\\s]+:[^/@\\s]+@")
    private val querySecret = Regex("(?i)([?&](?:$secretName)[^=&#]*=)[^&#\\s]*")
    private val sessionCookie = Regex("(?i)(\\b(?:sessionid|jsessionid|__requestverificationtoken|csrf[_-]?token)\\s*=\\s*)[^;\\s&]+")
    private val phone = Regex("(?<![A-Za-z0-9])\\+?\\d[\\d ()-]{5,}\\d(?![A-Za-z0-9])")
    private val longHex = Regex("\\b[0-9a-fA-F]{24,}\\b")

    /** Keeps markup/field structure while replacing values, including namespace-qualified XML. */
    fun redact(text: String?): String {
        if (text.isNullOrEmpty()) return text.orEmpty()
        var out = text.orEmpty()
        repeat(3) {
            val before = out
            out = sensitiveInput.replace(out) { tag -> inputValue.replace(tag.value) { m -> m.groupValues[1] + quotedRedaction(m.groupValues[2]) } }
            out = xmlSecretElement.replace(out) { m -> "<${m.groupValues[1]}${m.groupValues[2]}>[REDACTED]</${m.groupValues[1]}>" }
            out = jsonOrAssignment.replace(out) { m -> m.groupValues[1] + quotedRedaction(m.groupValues[2]) }
            out = secretAttribute.replace(out) { m -> m.groupValues[1] + quotedRedaction(m.groupValues[2]) }
            if (out == before) return@repeat
        }
        out = authHeader.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = cookieHeader.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = bearer.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = urlUserInfo.replace(out) { "${it.groupValues[1]}[REDACTED]@" }
        out = querySecret.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = sessionCookie.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = phone.replace(out, "[PHONE_REDACTED]")
        out = longHex.replace(out, "[TOKEN_REDACTED]")
        return out
    }

    private fun quotedRedaction(value: String): String = when {
        value.length >= 2 && value.first() == '"' && value.last() == '"' -> "\"[REDACTED]\""
        value.length >= 2 && value.first() == '\'' && value.last() == '\'' -> "'[REDACTED]'"
        else -> "[REDACTED]"
    }

    fun redactUrl(url: String): String = redact(url)

    fun redactHeaders(headers: List<com.huawei.routerinspector.models.HttpHeaderEntry>): Map<String, String> =
        headers.associateTo(linkedMapOf()) { it.name to redact("${it.name}: ${it.value}").substringAfter(": ") }
}
