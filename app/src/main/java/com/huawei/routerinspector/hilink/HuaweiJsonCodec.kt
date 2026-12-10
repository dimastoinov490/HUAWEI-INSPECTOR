package com.huawei.routerinspector.hilink

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

sealed class JsonParseResult<out T> {
    data class Success<T>(val value: T) : JsonParseResult<T>()
    data class Malformed(val reason: String) : JsonParseResult<Nothing>()
}

/**
 * Moshi-backed JSON codec for HOME family endpoints (lib.e.a in HiLink 9.0.1.323 DEX)
 * and JSON API payloads.
 */
object HuaweiJsonCodec {

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val mapType = Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        Any::class.java
    )
    private val mapAdapter by lazy { moshi.adapter<Map<String, Any?>>(mapType) }

    fun toJson(fields: Map<String, Any?>): String {
        return mapAdapter.toJson(fields)
    }

    inline fun <reified T> parseModel(json: String?): JsonParseResult<T> {
        if (json.isNullOrBlank()) return JsonParseResult.Malformed("Пустой JSON-ответ")
        return try {
            val adapter = moshi.adapter(T::class.java)
            val parsed = adapter.fromJson(json.trim())
                ?: return JsonParseResult.Malformed("Не удалось разобрать JSON-объект")
            JsonParseResult.Success(parsed)
        } catch (e: Exception) {
            JsonParseResult.Malformed("Некорректный JSON: ${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    fun parseObjectStrict(json: String?): JsonParseResult<Map<String, Any?>> {
        if (json.isNullOrBlank()) return JsonParseResult.Malformed("Пустой JSON-ответ")
        return try {
            val parsed = mapAdapter.fromJson(json.trim())
                ?: return JsonParseResult.Malformed("Пустой JSON-объект")
            JsonParseResult.Success(parsed)
        } catch (e: Exception) {
            JsonParseResult.Malformed("Некорректный JSON: ${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    fun parseFlatFields(json: String?): Map<String, String> {
        val parsed = when (val res = parseObjectStrict(json)) {
            is JsonParseResult.Success -> res.value
            is JsonParseResult.Malformed -> return emptyMap()
        }
        val result = linkedMapOf<String, String>()
        fun flatten(node: Any?, prefix: String?) {
            if (node is Map<*, *>) {
                val targetMap = if (prefix == null && node.size == 1 && node["response"] is Map<*, *>) {
                    node["response"] as Map<*, *>
                } else {
                    node
                }
                targetMap.forEach { (k, v) ->
                    val key = k?.toString()?.trim().orEmpty()
                    if (key.isEmpty()) return@forEach
                    when (v) {
                        is Map<*, *> -> flatten(v, key)
                        is List<*> -> Unit
                        null -> Unit
                        else -> {
                            val str = formatScalar(v)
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
        flatten(parsed, null)
        return result
    }

    fun parseObjectArray(json: String?, arrayKeyCandidates: List<String>): List<Map<String, String>> {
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
                        map[key] = formatScalar(v)
                    }
                }
                map.takeIf { it.isNotEmpty() }
            } else null
        }.orEmpty()
    }

    fun extractErrorBlock(json: String?): HuaweiXmlErrorBlock? {
        val parsed = when (val res = parseObjectStrict(json)) {
            is JsonParseResult.Success -> res.value
            is JsonParseResult.Malformed -> return null
        }
        val errObj = parsed["error"] as? Map<*, *>
        val codeRaw = errObj?.get("code")
            ?: parsed["errcode"]
            ?: parsed["errorCode"]
            ?: parsed["code"]?.takeIf { parsed.containsKey("error") || parsed.containsKey("errmsg") }
        val code = codeRaw?.let(::formatScalar)?.takeIf { it.isNotBlank() && it != "0" } ?: return null
        val msg = (errObj?.get("message") ?: parsed["errmsg"] ?: parsed["message"])?.toString()?.trim()
        val count = (parsed["count"] ?: errObj?.get("count"))?.let(::formatScalar)?.toIntOrNull()
        val waitTime = (parsed["waitTime"] ?: parsed["waittime"] ?: errObj?.get("waitTime"))?.let(::formatScalar)?.toIntOrNull()
        return HuaweiXmlErrorBlock(code = code, message = msg, count = count, waitTime = waitTime)
    }

    private fun formatScalar(value: Any): String {
        return when (value) {
            is Double -> {
                if (value % 1.0 == 0.0 && value >= Long.MIN_VALUE && value <= Long.MAX_VALUE) {
                    value.toLong().toString()
                } else {
                    value.toString()
                }
            }
            else -> value.toString().trim()
        }
    }
}
