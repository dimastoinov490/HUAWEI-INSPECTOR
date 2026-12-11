package com.huawei.routerinspector.scanner

/**
 * One diagnostic network request recorded during research. Secrets are redacted before storage.
 */
data class NetworkLogEntry(
    val url: String,
    val method: String,
    val requestTimeMillis: Long,
    val safeHeaders: Map<String, String> = emptyMap(),
    val requestParamsRedacted: String = "",
    val httpStatus: Int? = null,
    val apiErrorCode: String? = null,
    val responseSnippetRedacted: String = "",
    val latencyMs: Long = 0L,
    val error: String? = null
)
