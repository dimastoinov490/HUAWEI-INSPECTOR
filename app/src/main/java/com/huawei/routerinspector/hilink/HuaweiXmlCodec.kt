package com.huawei.routerinspector.hilink

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

sealed class XmlParseResult<out T> {
    data class Success<T>(val value: T) : XmlParseResult<T>()
    data class Malformed(val reason: String) : XmlParseResult<Nothing>()
}

/**
 * XML codec corresponding to MBB XML handling (lib.m.a in HiLink 9.0.1.323 DEX).
 * Uses Java standard DOM DocumentBuilderFactory with XXE protections so it executes
 * identically on Android devices and JVM unit tests.
 */
object HuaweiXmlCodec {

    private fun createDocumentBuilder() = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        isExpandEntityReferences = false
        try {
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        } catch (_: Exception) {
        }
        try {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        } catch (_: Exception) {
        }
        try {
            setFeature("http://xml.org/sax/features/external-general-entities", false)
        } catch (_: Exception) {
        }
        try {
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        } catch (_: Exception) {
        }
    }.newDocumentBuilder()

    /**
     * Builds an MBB `<request>...</request>` XML payload preserving LinkedHashMap key order,
     * matching `lib.m.a.a(Map, String[])` behavior in DEX.
     */
    fun buildRequestXml(fields: LinkedHashMap<String, String>): String {
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><request>")
        fields.forEach { (key, value) ->
            val safeTag = sanitizeTagName(key)
            sb.append('<').append(safeTag).append('>')
            sb.append(escapeXml(value))
            sb.append("</").append(safeTag).append('>')
        }
        sb.append("</request>")
        return sb.toString()
    }

    fun parseFlatFieldsStrict(xml: String?): XmlParseResult<Map<String, String>> {
        if (xml.isNullOrBlank()) return XmlParseResult.Malformed("Пустой XML-ответ")
        return try {
            val doc = createDocumentBuilder().parse(InputSource(StringReader(xml.trim())))
            val root = doc.documentElement
                ?: return XmlParseResult.Malformed("Отсутствует корневой XML-элемент")
            val result = linkedMapOf<String, String>()
            collectLeafElements(root, result)
            XmlParseResult.Success(result)
        } catch (e: Exception) {
            XmlParseResult.Malformed("Некорректный XML: ${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    fun parseFlatFields(xml: String?): Map<String, String> {
        return when (val parsed = parseFlatFieldsStrict(xml)) {
            is XmlParseResult.Success -> parsed.value
            is XmlParseResult.Malformed -> emptyMap()
        }
    }

    /**
     * Every leaf value per tag name, preserving repeats.
     *
     * [parseFlatFieldsStrict] returns the first value for each tag (kept for the existing
     * single-value API); this variant is the one to use for repeated elements such as several
     * SSIDs, host lists or SMS entries, so later values are never silently dropped.
     */
    fun parseAllFields(xml: String?): XmlParseResult<Map<String, List<String>>> {
        if (xml.isNullOrBlank()) return XmlParseResult.Malformed("Пустой XML-ответ")
        return try {
            val doc = createDocumentBuilder().parse(InputSource(StringReader(xml.trim())))
            val root = doc.documentElement
                ?: return XmlParseResult.Malformed("Отсутствует корневой XML-элемент")
            val result = linkedMapOf<String, MutableList<String>>()
            collectAllLeafElements(root, result)
            XmlParseResult.Success(result)
        } catch (e: Exception) {
            XmlParseResult.Malformed("Некорректный XML: ${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    /** All non-empty values of a repeating tag, in document order. */
    fun parseTagValues(xml: String?, tagName: String): List<String> {
        if (xml.isNullOrBlank()) return emptyList()
        return try {
            val doc = createDocumentBuilder().parse(InputSource(StringReader(xml.trim())))
            val nodes = doc.getElementsByTagName(tagName)
            val values = mutableListOf<String>()
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node is Element && !hasChildElements(node)) {
                    val value = node.textContent?.trim()
                    if (!value.isNullOrEmpty()) values.add(value)
                }
            }
            values
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Repeating blocks where repeated child tags keep all values instead of the first one. */
    fun parseRepeatedBlocksAll(xml: String?, itemTag: String): List<Map<String, List<String>>> {
        if (xml.isNullOrBlank()) return emptyList()
        return try {
            val doc = createDocumentBuilder().parse(InputSource(StringReader(xml.trim())))
            val nodes = doc.getElementsByTagName(itemTag)
            val list = mutableListOf<Map<String, List<String>>>()
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node is Element) {
                    val map = linkedMapOf<String, MutableList<String>>()
                    collectAllLeafElements(node, map)
                    if (map.isNotEmpty()) list.add(map)
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseTag(xml: String?, tagName: String): String? {
        if (xml.isNullOrBlank()) return null
        return try {
            val doc = createDocumentBuilder().parse(InputSource(StringReader(xml.trim())))
            val nodes = doc.getElementsByTagName(tagName)
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node is Element && !hasChildElements(node)) {
                    val value = node.textContent?.trim()
                    if (!value.isNullOrEmpty()) return value
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun parseRepeatedBlocks(xml: String?, itemTag: String): List<Map<String, String>> {
        if (xml.isNullOrBlank()) return emptyList()
        return try {
            val doc = createDocumentBuilder().parse(InputSource(StringReader(xml.trim())))
            val nodes = doc.getElementsByTagName(itemTag)
            val list = mutableListOf<Map<String, String>>()
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node is Element) {
                    val map = linkedMapOf<String, String>()
                    collectLeafElements(node, map)
                    if (map.isNotEmpty()) {
                        list.add(map)
                    }
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun extractErrorBlock(xml: String?): HuaweiXmlErrorBlock? {
        if (xml.isNullOrBlank()) return null
        return try {
            val doc = createDocumentBuilder().parse(InputSource(StringReader(xml.trim())))
            val root = doc.documentElement ?: return null
            val errorElem: Element? = if (root.tagName.equals("error", ignoreCase = true)) {
                root
            } else {
                val list = root.getElementsByTagName("error")
                if (list.length > 0) list.item(0) as? Element else null
            }
            if (errorElem == null) return null

            val fields = linkedMapOf<String, String>()
            collectLeafElements(errorElem, fields)
            val code = fields["code"]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            HuaweiXmlErrorBlock(
                code = code,
                message = fields["message"]?.trim()?.takeIf { it.isNotEmpty() },
                count = fields["count"]?.trim()?.toIntOrNull(),
                waitTime = fields["waitTime"]?.trim()?.toIntOrNull()
                    ?: fields["waittime"]?.trim()?.toIntOrNull()
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun collectLeafElements(element: Element, out: MutableMap<String, String>) {
        val children = element.childNodes
        var hasElementChild = false
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE && child is Element) {
                hasElementChild = true
                collectLeafElements(child, out)
            }
        }
        if (!hasElementChild) {
            val tag = element.tagName?.trim().orEmpty()
            val text = element.textContent?.trim().orEmpty()
            if (tag.isNotEmpty() && !out.containsKey(tag)) {
                out[tag] = text
            }
        }
    }

    private fun collectAllLeafElements(
        element: Element,
        out: MutableMap<String, MutableList<String>>
    ) {
        val children = element.childNodes
        var hasElementChild = false
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE && child is Element) {
                hasElementChild = true
                collectAllLeafElements(child, out)
            }
        }
        if (!hasElementChild) {
            val tag = element.tagName?.trim().orEmpty()
            if (tag.isNotEmpty()) {
                out.getOrPut(tag) { mutableListOf() }.add(element.textContent?.trim().orEmpty())
            }
        }
    }

    private fun hasChildElements(element: Element): Boolean {
        val children = element.childNodes
        for (i in 0 until children.length) {
            if (children.item(i).nodeType == Node.ELEMENT_NODE) return true
        }
        return false
    }

    private fun sanitizeTagName(tag: String): String {
        val filtered = tag.filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == ':' }
        require(filtered.isNotEmpty()) { "Invalid XML tag name" }
        return filtered
    }

    fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}

data class HuaweiXmlErrorBlock(
    val code: String,
    val message: String? = null,
    val count: Int? = null,
    val waitTime: Int? = null
)
