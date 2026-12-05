package com.huawei.routerinspector.hilink

data class HuaweiApiError(
    val code: String,
    val rawMessage: String? = null,
    val userMessage: String,
    val isSessionExpired: Boolean = false,
    val isWrongCredentials: Boolean = false,
    val isUnsupportedApi: Boolean = false,
    val isAuthRequired: Boolean = false
)

enum class PayloadFormat {
    XML,
    JSON,
    HTML,
    EMPTY,
    OTHER
}

object HuaweiPayloadParser {

    private val xmlErrorBlockRegex = Regex("<error>(.*?)</error>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val leafTagRegex = Regex("<([A-Za-z0-9_:-]+)(?:\\s[^>]*)?>([^<]*)</\\1>", RegexOption.DOT_MATCHES_ALL)
    private val cdataRegex = Regex("<!\\[CDATA\\[(.*?)\\]\\]>", RegexOption.DOT_MATCHES_ALL)

    fun detectFormat(payload: String?): PayloadFormat {
        val trimmed = payload?.trim().orEmpty()
        if (trimmed.isEmpty()) return PayloadFormat.EMPTY
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return PayloadFormat.JSON
        if (trimmed.startsWith("<!doctype html", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true) ||
            trimmed.contains("<body", ignoreCase = true)
        ) {
            return PayloadFormat.HTML
        }
        if (trimmed.startsWith("<")) return PayloadFormat.XML
        return PayloadFormat.OTHER
    }

    fun parseFlatFields(payload: String?): Map<String, String> {
        if (payload.isNullOrBlank()) return emptyMap()
        return when (detectFormat(payload)) {
            PayloadFormat.XML -> parseXmlFlatFields(payload)
            PayloadFormat.JSON -> parseJsonFlatFields(payload)
            else -> emptyMap()
        }
    }

    fun parseXmlFlatFields(xml: String?): Map<String, String> {
        if (xml.isNullOrBlank()) return emptyMap()
        val sanitized = cdataRegex.replace(xml) { match ->
            escapeXml(match.groupValues[1])
        }
        val result = linkedMapOf<String, String>()
        leafTagRegex.findAll(sanitized).forEach { match ->
            val tag = match.groupValues[1].trim()
            val value = unescapeXml(match.groupValues[2]).trim()
            if (tag.isNotEmpty() && !result.containsKey(tag)) {
                result[tag] = value
            }
        }
        return result
    }

    fun parseXmlTag(xml: String?, tagName: String): String? {
        if (xml.isNullOrBlank()) return null
        val cdataAware = cdataRegex.replace(xml) { escapeXml(it.groupValues[1]) }
        val regex = Regex("<${Regex.escape(tagName)}(?:\\s[^>]*)?>\\s*([^<]*?)\\s*</${Regex.escape(tagName)}>", RegexOption.IGNORE_CASE)
        return regex.find(cdataAware)?.groupValues?.getOrNull(1)
            ?.let { unescapeXml(it).trim() }
            ?.takeIf { it.isNotEmpty() }
    }

    fun parseXmlRepeatedBlocks(xml: String?, itemTag: String): List<Map<String, String>> {
        if (xml.isNullOrBlank()) return emptyList()
        val blockRegex = Regex(
            "<${Regex.escape(itemTag)}(?:\\s[^>]*)?>(.*?)</${Regex.escape(itemTag)}>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return blockRegex.findAll(xml).map { match ->
            parseXmlFlatFields(match.groupValues[1])
        }.filter { it.isNotEmpty() }.toList()
    }

    fun parseJsonFlatFields(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        val parsed = SimpleJsonParser.parseOrNull(json) ?: return emptyMap()
        val result = linkedMapOf<String, String>()
        fun flatten(node: Any?, prefix: String?) {
            when (node) {
                is Map<*, *> -> {
                    val targetMap = if (prefix == null && node.size == 1 && node.containsKey("response") && node["response"] is Map<*, *>) {
                        node["response"] as Map<*, *>
                    } else {
                        node
                    }
                    targetMap.forEach { (k, v) ->
                        val key = k?.toString()?.trim().orEmpty()
                        if (key.isEmpty()) return@forEach
                        when (v) {
                            is Map<*, *> -> flatten(v, key)
                            is List<*> -> { /* arrays handled separately */ }
                            null -> {}
                            else -> {
                                val str = v.toString().trim()
                                if (!result.containsKey(key)) {
                                    result[key] = str
                                }
                                if (prefix != null) {
                                    result["$prefix.$key"] = str
                                }
                            }
                        }
                    }
                }
            }
        }
        flatten(parsed, null)
        return result
    }

    fun parseJsonObjectArray(json: String?, arrayKeyCandidates: List<String>): List<Map<String, String>> {
        if (json.isNullOrBlank()) return emptyList()
        val parsed = SimpleJsonParser.parseOrNull(json) ?: return emptyList()
        val listNode: List<*>? = when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> {
                var found: List<*>? = null
                fun search(map: Map<*, *>) {
                    for (key in arrayKeyCandidates) {
                        val candidate = map[key]
                        if (candidate is List<*>) {
                            found = candidate
                            return
                        }
                    }
                    map.values.forEach { v ->
                        if (found == null && v is Map<*, *>) search(v)
                    }
                }
                search(parsed)
                found
            }
            else -> null
        }

        return listNode?.mapNotNull { item ->
            if (item is Map<*, *>) {
                val map = linkedMapOf<String, String>()
                item.forEach { (k, v) ->
                    val key = k?.toString()?.trim().orEmpty()
                    if (key.isNotEmpty() && v != null && v !is Map<*, *> && v !is List<*>) {
                        map[key] = v.toString().trim()
                    }
                }
                map.takeIf { it.isNotEmpty() }
            } else null
        }.orEmpty()
    }

    fun extractApiError(payload: String?): HuaweiApiError? {
        if (payload.isNullOrBlank()) return null
        val format = detectFormat(payload)
        if (format == PayloadFormat.XML) {
            val errMatch = xmlErrorBlockRegex.find(payload) ?: return null
            val block = errMatch.groupValues[1]
            val code = parseXmlTag(block, "code") ?: return null
            val rawMsg = parseXmlTag(block, "message")
            return buildError(code, rawMsg)
        }
        if (format == PayloadFormat.JSON) {
            val parsed = SimpleJsonParser.parseOrNull(payload) as? Map<*, *> ?: return null
            val errObj = parsed["error"] as? Map<*, *>
            val code = errObj?.get("code")?.toString()?.trim()
                ?: parsed["errcode"]?.toString()?.trim()
                ?: parsed["code"]?.toString()?.trim()?.takeIf { parsed.containsKey("error") || parsed.containsKey("errmsg") }
            if (!code.isNullOrBlank() && code != "0") {
                val rawMsg = errObj?.get("message")?.toString()?.trim()
                    ?: parsed["errmsg"]?.toString()?.trim()
                    ?: parsed["message"]?.toString()?.trim()
                return buildError(code, rawMsg)
            }
        }
        return null
    }

    fun buildError(code: String, rawMessage: String? = null): HuaweiApiError {
        val cleanCode = code.trim()
        val isSessionExpired = cleanCode in setOf("125001", "125002", "125003", "125004")
        val isWrongCreds = cleanCode in setOf("108001", "108002", "108003", "108006")
        val isAuthRequired = cleanCode == "100003" || isSessionExpired
        val isUnsupported = cleanCode in setOf("100002", "100006")
        return HuaweiApiError(
            code = cleanCode,
            rawMessage = rawMessage,
            userMessage = mapErrorCodeToRussian(cleanCode),
            isSessionExpired = isSessionExpired,
            isWrongCredentials = isWrongCreds,
            isUnsupportedApi = isUnsupported,
            isAuthRequired = isAuthRequired
        )
    }

    fun mapErrorCodeToRussian(code: String): String = when (code.trim()) {
        "108001" -> "Неверное имя пользователя"
        "108002" -> "Неверный пароль администратора"
        "108003" -> "Пользователь уже вошёл в систему или сессия занята"
        "108006" -> "Неверное имя пользователя или пароль"
        "108007" -> "Превышено число неудачных попыток входа. Подождите несколько минут."
        "108010" -> "Учётная запись уже авторизована в другой активной сессии"
        "100002" -> "API не поддерживается данной прошивкой"
        "100003" -> "Доступ запрещён: требуется авторизация"
        "100004" -> "Роутер занят, повторите запрос чуть позже"
        "100005" -> "Неверный формат запроса или параметров"
        "100006" -> "Операция не поддерживается устройством"
        "100009" -> "Ошибка доступа к системным параметрам"
        "125001" -> "Недействительный токен сессии"
        "125002" -> "Сессия истекла, требуется повторный вход"
        "125003" -> "Недействительный или устаревший CSRF-токен"
        "125004" -> "Ошибка проверки активной сессии"
        else -> "Ошибка Huawei API (код $code)"
    }

    private fun unescapeXml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")

    private fun escapeXml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}

/**
 * Lightweight zero-dependency JSON parser so JSON responses can be parsed identically
 * on Android and pure JVM unit tests without org.json Stub! issues.
 */
object SimpleJsonParser {

    fun parseOrNull(input: String): Any? {
        return try {
            val parser = Parser(input)
            val value = parser.parseValue()
            parser.skipWhitespace()
            if (parser.hasMore()) null else value
        } catch (_: Exception) {
            null
        }
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun hasMore(): Boolean = pos < src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end")
            return when (val c = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char $c")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            skipWhitespace()
            val map = linkedMapOf<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (pos >= src.length || src[pos] != '"') throw IllegalArgumentException("Expected key")
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') throw IllegalArgumentException("Expected :")
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected , or }")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            skipWhitespace()
            val list = mutableListOf<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected , or ]")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean")
            }
        }

        private fun parseNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid null")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E' || src[pos] == '+' || src[pos] == '-')) {
                if ((src[pos] == '+' || src[pos] == '-') && pos > start && src[pos - 1] != 'e' && src[pos - 1] != 'E') break
                pos++
            }
            val raw = src.substring(start, pos)
            return if (raw.contains('.') || raw.contains('e') || raw.contains('E')) {
                raw.toDouble()
            } else {
                raw.toLong()
            }
        }
    }
}
