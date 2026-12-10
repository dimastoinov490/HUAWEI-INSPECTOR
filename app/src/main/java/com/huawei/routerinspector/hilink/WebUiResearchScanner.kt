package com.huawei.routerinspector.hilink

import com.huawei.routerinspector.models.ApiAvailabilityStatus

data class ScannedWebUiResource(
    val path: String,
    val kind: String,
    val httpCode: Int? = null,
    val status: ApiAvailabilityStatus,
    val latencyMs: Long = 0L,
    val discoveredEndpoints: List<String> = emptyList(),
    val preview: String? = null
)

data class WebUiScanReport(
    val baseUrl: String,
    val scannedAtMillis: Long,
    val resources: List<ScannedWebUiResource> = emptyList(),
    val discoveredApiPaths: List<String> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Passive read-only WebUI scanner that fetches HTML/JS/config assets from the router,
 * extracts referenced `/api/...` routes via regex, and safely checks discovered GET routes.
 */
class WebUiResearchScanner(
    private val client: HuaweiHiLinkClient
) {
    private val seedStaticPaths = listOf(
        "/html/home.html" to "HTML",
        "/html/index.html" to "HTML",
        "/config/device/config.xml" to "Config XML",
        "/config/global/config.xml" to "Config XML",
        "/config/pcassistant/config.xml" to "Config XML",
        "/js/main.js" to "Script JS",
        "/js/login.js" to "Script JS",
        "/js/home.js" to "Script JS"
    )

    private val apiRegex = Regex("(/api/[a-zA-Z0-9_/-]+)")

    suspend fun scan(
        baseUrl: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): WebUiScanReport {
        val resources = mutableListOf<ScannedWebUiResource>()
        val extractedApis = linkedSetOf<String>()

        for ((path, kind) in seedStaticPaths) {
            val resp = client.authorizedGet(baseUrl, path, reloginProvider)
            val body = resp.body.orEmpty()
            val foundApis = if (resp.reachable && resp.statusCode in 200..299 && body.isNotBlank()) {
                apiRegex.findAll(body)
                    .mapNotNull { it.groupValues.getOrNull(1)?.trimEnd('/') }
                    .filter { it.length > 5 && !it.endsWith(".xml") }
                    .distinct()
                    .toList()
            } else emptyList()

            extractedApis.addAll(foundApis)

            val status = when {
                !resp.reachable -> ApiAvailabilityStatus.ERROR
                resp.statusCode in 200..299 -> ApiAvailabilityStatus.AVAILABLE
                resp.statusCode == 404 -> ApiAvailabilityStatus.NOT_FOUND
                resp.statusCode in 300..399 -> ApiAvailabilityStatus.REDIRECT_307
                resp.statusCode == 401 -> ApiAvailabilityStatus.AUTH_REQUIRED
                resp.statusCode == 403 -> ApiAvailabilityStatus.FORBIDDEN
                else -> ApiAvailabilityStatus.ERROR
            }

            resources.add(
                ScannedWebUiResource(
                    path = path,
                    kind = kind,
                    httpCode = resp.statusCode,
                    status = status,
                    latencyMs = resp.latencyMs,
                    discoveredEndpoints = foundApis,
                    preview = if (resp.reachable && body.isNotBlank()) {
                        HuaweiCryptoUtils.redactSensitiveText(body.take(240))
                    } else null
                )
            )
        }

        // Safely probe up to 16 extracted API endpoints via GET
        val discoveredList = extractedApis.take(16)
        for (apiPath in discoveredList) {
            val resp = client.authorizedGet(baseUrl, apiPath, reloginProvider)
            val status = when {
                !resp.reachable -> ApiAvailabilityStatus.ERROR
                resp.apiError?.isUnsupportedApi == true || resp.statusCode == 404 -> ApiAvailabilityStatus.NOT_FOUND
                resp.apiError?.isAuthRequired == true || resp.statusCode == 401 -> ApiAvailabilityStatus.AUTH_REQUIRED
                resp.statusCode in 300..399 -> ApiAvailabilityStatus.REDIRECT_307
                resp.isSuccessfulPayload -> ApiAvailabilityStatus.AVAILABLE
                resp.statusCode == 403 -> ApiAvailabilityStatus.FORBIDDEN
                else -> ApiAvailabilityStatus.ERROR
            }
            resources.add(
                ScannedWebUiResource(
                    path = apiPath,
                    kind = "API (GET)",
                    httpCode = resp.statusCode,
                    status = status,
                    latencyMs = resp.latencyMs,
                    preview = resp.body?.takeIf { it.isNotBlank() }?.let {
                        HuaweiCryptoUtils.redactSensitiveText(it.take(200))
                    }
                )
            )
        }

        return WebUiScanReport(
            baseUrl = baseUrl,
            scannedAtMillis = System.currentTimeMillis(),
            resources = resources,
            discoveredApiPaths = discoveredList
        )
    }
}
