package com.huawei.routerinspector.scanner

/**
 * Removes authentication material only. Router identifiers, contact data and technical values are
 * preserved, including IMEI/IMSI/ICCID, MAC addresses, phone numbers and SMS content.
 */
internal object AuthMaterialFilter {
    private const val AUTH_KEY = "(?:(?:admin(?:istrator)?[_-]?)?(?:password|passwd|pwd)|session(?:[-_]?id)?|jsessionid|cookie|set-cookie|(?:x[-_])?csrf(?:[-_]?token)?|(?:x[-_])?xsrf(?:[-_]?token)?|x-[\\w-]*(?:csrf|xsrf|session|token)[\\w-]*|authorization|proxy-authorization|access[_-]?token|auth[_-]?token|bearer|__requestverificationtoken)"
    private const val HEADER_KEY = "(?:authorization|proxy-authorization|cookie|set-cookie|(?:x[-_])?csrf(?:[-_]?token)?|(?:x[-_])?xsrf(?:[-_]?token)?|session(?:[-_]?id)?|x-[\\w-]*(?:csrf|xsrf|session|token)[\\w-]*|(?:admin(?:istrator)?[_-]?)?(?:password|passwd|pwd)|access[_-]?token|auth[_-]?token|__requestverificationtoken)"
    private val keyValue = Regex("(?i)([\\\"]?$AUTH_KEY[\\\"]?\\s*[:=]\\s*)(\\\"(?:\\\\.|[^\\\"])*\\\"|'(?:\\\\.|[^'])*'|[^&;,\\s}\\]\"'<]+)")
    private val xmlAuthElement = Regex("(?is)<((?:[\\w.-]+:)?$AUTH_KEY)\\b([^>]*?)(?:/>|(?<!/)>(.*?)</\\1\\s*>)")
    private val authAttribute = Regex("(?i)(\\b$AUTH_KEY\\s*=\\s*)(\\\"[^\\\"]*\\\"|'[^']*'|[^\\s/>]+(?:/(?!>)[^\\s/>]*)*)")
    private val sensitiveInput = Regex("(?is)<input\\b(?=[^>]*(?:name|id)\\s*=\\s*(?:(['\\\"])$AUTH_KEY\\1|$AUTH_KEY(?=[\\s/>])))[^>]*>")
    private val inputValue = Regex("(?i)(\\bvalue\\s*=\\s*)(\\\"[^\\\"]*\\\"|'[^']*'|[^\\s/>]+(?:/(?!>)[^\\s/>]*)*)")
    private val xmlHeader = Regex("(?is)<((?:[\\w.-]+:)?(?:header|item|entry))\\b(?=[^>]*(?:name|key)\\s*=\\s*(?:(['\\\"])$HEADER_KEY\\2|$HEADER_KEY(?=[\\s/>])))([^>]*?)(?:/>|(?<!/)>(.*?)</\\1\\s*>)")
    private val authHeader = Regex("(?im)(\\b(?:authorization|proxy-authorization|cookie|set-cookie|x-[\\w-]*(?:csrf|xsrf|session|token)[\\w-]*)\\s*:\\s*)([^\\r\\n]+)")
    private val bearer = Regex("(?i)(\\bBearer\\s+)[A-Za-z0-9._~+/-]+=*")
    private val userInfo = Regex("(?i)(https?://)[^/@\\s]+:[^/@\\s]+@")
    private val queryAuth = Regex("(?i)([?&]$AUTH_KEY[^=&#]*=)[^&#\\s\"'<>]*")

    fun redactAuthentication(text: String?): String {
        if (text.isNullOrEmpty()) return text.orEmpty()
        var out = text.orEmpty()
        repeat(3) {
            val previous = out
            out = sensitiveInput.replace(out) { tag ->
                inputValue.replace(tag.value) { m -> m.groupValues[1] + preserveQuotes(m.groupValues[2]) }
            }
            out = xmlAuthElement.replace(out) { match ->
                val tagName = match.groupValues[1]
                val attrs = inputValue.replace(match.groupValues[2]) { m ->
                    m.groupValues[1] + preserveQuotes(m.groupValues[2])
                }
                if (match.value.endsWith("/>")) {
                    "<$tagName$attrs/>"
                } else {
                    "<$tagName$attrs>[AUTH_REDACTED]</$tagName>"
                }
            }
            out = xmlHeader.replace(out) { match ->
                val tagName = match.groupValues[1]
                val attrs = inputValue.replace(match.groupValues[3]) { m ->
                    m.groupValues[1] + preserveQuotes(m.groupValues[2])
                }
                if (match.value.endsWith("/>")) {
                    "<$tagName$attrs/>"
                } else {
                    val body = match.groupValues[4]
                    val redactedBody = if (body.isBlank()) body else "[AUTH_REDACTED]"
                    "<$tagName$attrs>$redactedBody</$tagName>"
                }
            }
            out = keyValue.replace(out) { m -> m.groupValues[1] + preserveQuotes(m.groupValues[2]) }
            out = authAttribute.replace(out) { m -> m.groupValues[1] + preserveQuotes(m.groupValues[2]) }
            if (out == previous) return@repeat
        }
        out = authHeader.replace(out) { match ->
            val prefix = match.groupValues[1]
            val value = match.groupValues[2]
            if (isInsideQuotesOnLine(out, match.range.first)) {
                val endQuote = indexOfUnescapedQuote(value)
                if (endQuote >= 0) {
                    "$prefix[AUTH_REDACTED]${value.substring(endQuote)}"
                } else {
                    "$prefix[AUTH_REDACTED]"
                }
            } else {
                "$prefix[AUTH_REDACTED]"
            }
        }
        out = bearer.replace(out) { "${it.groupValues[1]}[AUTH_REDACTED]" }
        out = userInfo.replace(out) { "${it.groupValues[1]}[AUTH_REDACTED]@" }
        return queryAuth.replace(out) { "${it.groupValues[1]}[AUTH_REDACTED]" }
    }

    private fun isInsideQuotesOnLine(text: String, pos: Int): Boolean {
        val lineStart = maxOf(text.lastIndexOf('\n', pos - 1), text.lastIndexOf('\r', pos - 1)) + 1
        var quotes = 0
        var i = lineStart
        while (i < pos) {
            when (text[i]) {
                '\\' -> i += 2
                '"' -> { quotes++; i++ }
                else -> i++
            }
        }
        return quotes % 2 == 1
    }

    private fun indexOfUnescapedQuote(text: String): Int {
        var i = 0
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i += 2
                '"' -> return i
                else -> i++
            }
        }
        return -1
    }

    fun redactHeader(name: String, value: String): String {
        if (name.equals("authorization", true) || name.equals("proxy-authorization", true) ||
            name.equals("cookie", true) || name.equals("set-cookie", true) ||
            name.contains("csrf", true) || name.contains("xsrf", true) ||
            name.contains("session", true) || name.contains("token", true)
        ) return "[AUTH_REDACTED]"
        return redactAuthentication(value)
    }

    private fun preserveQuotes(value: String): String = when {
        value.length >= 2 && value.first() == '"' && value.last() == '"' -> "\"[AUTH_REDACTED]\""
        value.length >= 2 && value.first() == '\'' && value.last() == '\'' -> "'[AUTH_REDACTED]'"
        else -> "[AUTH_REDACTED]"
    }
}
