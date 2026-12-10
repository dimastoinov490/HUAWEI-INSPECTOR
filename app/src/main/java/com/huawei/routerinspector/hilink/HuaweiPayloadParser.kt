package com.huawei.routerinspector.hilink

enum class PayloadFormat {
    XML,
    JSON,
    HTML,
    EMPTY,
    OTHER
}

object HuaweiPayloadParser {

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
            PayloadFormat.XML -> HuaweiXmlCodec.parseFlatFields(payload)
            PayloadFormat.JSON -> HuaweiJsonCodec.parseFlatFields(payload)
            else -> emptyMap()
        }
    }

    fun parseXmlFlatFields(xml: String?): Map<String, String> =
        HuaweiXmlCodec.parseFlatFields(xml)

    fun parseXmlTag(xml: String?, tagName: String): String? =
        HuaweiXmlCodec.parseTag(xml, tagName)

    fun parseXmlRepeatedBlocks(xml: String?, itemTag: String): List<Map<String, String>> =
        HuaweiXmlCodec.parseRepeatedBlocks(xml, itemTag)

    /** All values of every leaf tag: use when a tag can repeat (several SSIDs, host lists). */
    fun parseXmlAllFields(xml: String?): Map<String, List<String>> =
        when (val parsed = HuaweiXmlCodec.parseAllFields(xml)) {
            is XmlParseResult.Success -> parsed.value
            is XmlParseResult.Malformed -> emptyMap()
        }

    fun parseXmlTagValues(xml: String?, tagName: String): List<String> =
        HuaweiXmlCodec.parseTagValues(xml, tagName)

    fun parseXmlRepeatedBlocksAll(xml: String?, itemTag: String): List<Map<String, List<String>>> =
        HuaweiXmlCodec.parseRepeatedBlocksAll(xml, itemTag)

    fun parseJsonFlatFields(json: String?): Map<String, String> =
        HuaweiJsonCodec.parseFlatFields(json)

    fun parseJsonObjectArray(json: String?, arrayKeyCandidates: List<String>): List<Map<String, String>> =
        HuaweiJsonCodec.parseObjectArray(json, arrayKeyCandidates)

    fun extractApiError(payload: String?): HuaweiApiError? {
        if (payload.isNullOrBlank()) return null
        return when (detectFormat(payload)) {
            PayloadFormat.XML -> {
                val errBlock = HuaweiXmlCodec.extractErrorBlock(payload)
                val fields = if (errBlock == null) HuaweiXmlCodec.parseFlatFields(payload) else emptyMap()
                HuaweiErrorMapper.fromXmlOrJsonResponse(errBlock, fields)
            }
            PayloadFormat.JSON -> {
                val errBlock = HuaweiJsonCodec.extractErrorBlock(payload)
                val fields = if (errBlock == null) HuaweiJsonCodec.parseFlatFields(payload) else emptyMap()
                HuaweiErrorMapper.fromXmlOrJsonResponse(errBlock, fields)
            }
            else -> null
        }
    }

    fun buildError(code: String, rawMessage: String? = null): HuaweiApiError =
        HuaweiErrorMapper.fromCode(code, rawMessage)

    fun mapErrorCodeToRussian(code: String): String =
        HuaweiErrorMapper.mapErrorCodeToRussian(code)
}

/**
 * Lightweight zero-dependency JSON parser for arbitrary nested JSON arrays/objects.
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
            pos++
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
            pos++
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
            pos++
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
