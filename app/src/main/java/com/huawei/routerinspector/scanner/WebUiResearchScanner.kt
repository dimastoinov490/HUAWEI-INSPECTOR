package com.huawei.routerinspector.scanner

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.hilink.PayloadFormat
import com.huawei.routerinspector.models.ApiAvailabilityStatus

/**
 * Read-only WebUI researcher that runs on the **already authorized** app session.
 *
 * It never authenticates on its own and never takes credentials: the caller supplies a fetch
 * function that is wired to `HuaweiHiLinkClient.authorizedGet` (existing SessionID cookie,
 * CSRF handling and transparent re-login all stay in the app's session manager).
 *
 * Safety:
 * - only GET requests are issued (the scanner cannot POST, so it cannot change settings);
 * - known destructive paths (reboot/reset/factory/firmware/restore/backup/logout/plmn-list)
 *   are never requested and are listed in the report as intentionally skipped;
 * - response bodies are analyzed in memory for links/API paths and are not stored in the report.
 *
 * Session expiry pauses the run instead of hiding the failure: the queue is kept and
 * [resume] continues from the exact path that failed once the user logs in again.
 */
class WebUiResearchScanner(
    private val fetch: suspend (path: String) -> HiLinkHttpResponse,
    private val maxDocuments: Int = DEFAULT_MAX_DOCUMENTS,
    private val maxEndpointProbes: Int = DEFAULT_MAX_ENDPOINT_PROBES
) {
    private enum class ItemKind { DOCUMENT, ENDPOINT }

    private data class QueueItem(
        val path: String,
        val kind: ItemKind,
        val depth: Int,
        val discoveredIn: String
    )

    private data class EndpointAccumulator(
        val path: String,
        val discoveredIn: LinkedHashSet<String>
    )

    private val queue = ArrayDeque<QueueItem>()
    private val queuedPaths = linkedSetOf<String>()
    private val visitedDocuments = linkedSetOf<String>()
    private val documents = mutableListOf<ResearchDocument>()
    private val endpoints = linkedMapOf<String, EndpointAccumulator>()
    private val endpointResults = linkedMapOf<String, ResearchEndpoint>()
    private val skippedPaths = linkedSetOf<String>()
    private val errors = mutableListOf<String>()

    private var baseUrl = ""
    private var startedAtMillis = 0L
    private var finishedAtMillis: Long? = null
    private var status = ResearchStatus.IDLE
    private var note = ""
    private var endpointProbes = 0
    private var documentLimitReached = false

    val isRunning: Boolean get() = status == ResearchStatus.RUNNING

    fun hasResumableSession(): Boolean = status == ResearchStatus.PAUSED_SESSION && queue.isNotEmpty()

    suspend fun start(
        baseUrl: String,
        onProgress: (ResearchProgress) -> Unit = {}
    ): ResearchReport {
        reset()
        this.baseUrl = baseUrl.trimEnd('/')
        startedAtMillis = System.currentTimeMillis()
        status = ResearchStatus.RUNNING
        note = "Сканирование выполняется в авторизованной сессии приложения, только GET-запросы"
        SEEDS.forEach { enqueue(it, ItemKind.DOCUMENT, depth = 0, discoveredIn = "seed") }
        return drain(onProgress)
    }

    suspend fun resume(onProgress: (ResearchProgress) -> Unit = {}): ResearchReport {
        if (status != ResearchStatus.PAUSED_SESSION) return currentReport()
        status = ResearchStatus.RUNNING
        finishedAtMillis = null
        note = "Сканирование продолжено после повторного входа"
        return drain(onProgress)
    }

    fun currentReport(): ResearchReport =
        ResearchReport(
            baseUrl = baseUrl,
            status = status,
            startedAtMillis = startedAtMillis,
            finishedAtMillis = finishedAtMillis,
            documents = documents.toList(),
            endpoints = endpointResults.values.toList(),
            skippedPaths = skippedPaths.toList(),
            errors = errors.toList(),
            note = note
        )

    fun reset() {
        queue.clear()
        queuedPaths.clear()
        visitedDocuments.clear()
        documents.clear()
        endpoints.clear()
        endpointResults.clear()
        skippedPaths.clear()
        errors.clear()
        baseUrl = ""
        startedAtMillis = 0L
        finishedAtMillis = null
        status = ResearchStatus.IDLE
        note = ""
        endpointProbes = 0
        documentLimitReached = false
    }

    private suspend fun drain(onProgress: (ResearchProgress) -> Unit): ResearchReport {
        try {
            while (queue.isNotEmpty()) {
                if (documents.size >= maxDocuments && !documentLimitReached) {
                    documentLimitReached = true
                    val retained = queue.filter { it.kind != ItemKind.DOCUMENT }
                    queuedPaths.clear()
                    queue.clear()
                    retained.forEach {
                        queue.addLast(it)
                        queuedPaths.add(it.path)
                    }
                    note = "Достигнут лимит документов ($maxDocuments); непроверенные ссылки не запрашивались"
                    if (queue.isEmpty()) break
                }
                val item = queue.removeFirst()
                queuedPaths.remove(item.path)

                val resp = fetch(item.path)
                if (isSessionExpired(resp)) {
                    // Keep the failed item at the head: resume() retries exactly it.
                    queue.addFirst(item)
                    queuedPaths.add(item.path)
                    status = ResearchStatus.PAUSED_SESSION
                    finishedAtMillis = System.currentTimeMillis()
                    note = "Сессия WebUI истекла или была завершена роутером. " +
                        "Сканирование приостановлено на ${item.path}; после повторного входа его можно продолжить."
                    errors.add("Сессия истекла на ${item.path} (HTTP ${resp.statusCode ?: "—"})")
                    onProgress(progress(item.path))
                    return currentReport()
                }

                when (item.kind) {
                    ItemKind.DOCUMENT -> handleDocument(item, resp)
                    ItemKind.ENDPOINT -> handleEndpoint(item, resp)
                }
                onProgress(progress(item.path))
            }
            if (status == ResearchStatus.RUNNING) {
                status = ResearchStatus.COMPLETED
                finishedAtMillis = System.currentTimeMillis()
                note = "Сканирование завершено: прочитано ${documents.size} документов, " +
                    "проверено ${endpointResults.size} путей"
            }
        } catch (t: Throwable) {
            status = ResearchStatus.FAILED
            finishedAtMillis = System.currentTimeMillis()
            note = "Сканирование прервано: ${t.message ?: t::class.java.simpleName}"
            errors.add(note)
        }
        return currentReport()
    }

    private fun progress(currentPath: String): ResearchProgress =
        ResearchProgress(
            currentPath = currentPath,
            documentsRead = documents.size,
            endpointsProbed = endpointResults.size,
            queued = queue.size
        )

    private fun handleDocument(item: QueueItem, resp: HiLinkHttpResponse) {
        visitedDocuments.add(item.path)
        val body = resp.body.orEmpty()
        val kind = detectKind(item.path, resp, body)
        val refs = extractReferences(item.path, body, kind)

        documents.add(
            ResearchDocument(
                path = item.path,
                kind = kind,
                statusCode = resp.statusCode,
                contentType = resp.headers.firstOrNull {
                    it.name.equals("Content-Type", ignoreCase = true)
                }?.value,
                sizeBytes = body.toByteArray(Charsets.UTF_8).size,
                title = extractTitle(body, kind),
                linksFound = refs.documents.size,
                apiPathsFound = refs.apiPaths.size
            )
        )

        if (!resp.reachable) {
            errors.add("${item.path}: ${resp.errorMessage ?: "нет ответа"}")
        }

        refs.documents.forEach { path ->
            enqueue(path, ItemKind.DOCUMENT, item.depth + 1, item.path)
        }
        refs.apiPaths.forEach { path ->
            enqueue(path, ItemKind.ENDPOINT, item.depth, item.path)
        }
    }

    private fun handleEndpoint(item: QueueItem, resp: HiLinkHttpResponse) {
        if (endpointResults.containsKey(item.path)) return
        val accumulator = endpoints.getOrPut(item.path) {
            EndpointAccumulator(item.path, linkedSetOf())
        }
        accumulator.discoveredIn.add(item.discoveredIn)

        if (endpointProbes >= maxEndpointProbes) {
            skippedPaths.add(item.path)
            return
        }
        endpointProbes++

        val format = when (HuaweiPayloadParser.detectFormat(resp.body)) {
            PayloadFormat.XML -> "XML"
            PayloadFormat.JSON -> "JSON"
            PayloadFormat.HTML -> "HTML"
            PayloadFormat.EMPTY -> "Пусто"
            PayloadFormat.OTHER -> "Текст"
        }
        val endpointStatus = classify(resp)
        val apiError = resp.apiError

        endpointResults[item.path] = ResearchEndpoint(
            path = item.path,
            methods = listOf("GET"),
            discoveredIn = accumulator.discoveredIn.toList(),
            status = endpointStatus,
            httpCode = resp.statusCode,
            apiErrorCode = apiError?.code,
            format = format,
            note = when {
                !resp.reachable -> resp.errorMessage ?: "Сетевой сбой"
                resp.endpointUnsupported ->
                    "Не поддерживается этой прошивкой: 100003 при активной сессии (аналог 404)"
                endpointStatus == ApiAvailabilityStatus.AVAILABLE -> "Отвечает на GET"
                endpointStatus == ApiAvailabilityStatus.AUTH_REQUIRED ->
                    apiError?.userMessage ?: resp.redirectDiagnosis ?: "Требуются права администратора"
                endpointStatus == ApiAvailabilityStatus.NOT_FOUND -> "Путь не опубликован прошивкой"
                endpointStatus == ApiAvailabilityStatus.FORBIDDEN -> "Доступ запрещён (HTTP 403)"
                endpointStatus == ApiAvailabilityStatus.REDIRECT_307 -> resp.redirectDiagnosis
                    ?: "HTTP ${resp.statusCode} -> ${resp.redirectLocation ?: "—"}"
                else -> apiError?.userMessage
                    ?: "Некорректный ответ (HTTP ${resp.statusCode ?: "—"})"
            }
        )
    }

    private fun enqueue(path: String, kind: ItemKind, depth: Int, discoveredIn: String) {
        if (path.isBlank()) return
        val normalized = normalize(path) ?: return
        if (depth > MAX_DEPTH) return
        if (isBlocked(normalized)) {
            skippedPaths.add(normalized)
            return
        }
        when (kind) {
            ItemKind.DOCUMENT -> if (!isDocumentPath(normalized) || visitedDocuments.contains(normalized)) return
            ItemKind.ENDPOINT -> if (endpointResults.containsKey(normalized)) return
        }
        if (visitedDocuments.contains(normalized) && kind == ItemKind.DOCUMENT) return
        if (!queuedPaths.add(normalized)) return
        queue.addLast(QueueItem(normalized, kind, depth, discoveredIn))
    }

    private fun isSessionExpired(resp: HiLinkHttpResponse): Boolean {
        if (!resp.reachable) return false
        if (resp.statusCode == 401) return true
        val error = resp.apiError ?: return resp.statusCode == 403 && resp.body.isNullOrBlank()
        if (error.isSessionExpired) return true
        return error.code == "125002" || error.code == "125003"
    }

    private fun classify(resp: HiLinkHttpResponse): ApiAvailabilityStatus {
        if (!resp.reachable) return ApiAvailabilityStatus.ERROR
        if (resp.statusCode in 300..399) return ApiAvailabilityStatus.REDIRECT_307
        if (resp.statusCode == 404) return ApiAvailabilityStatus.NOT_FOUND
        if (resp.statusCode == 401) return ApiAvailabilityStatus.AUTH_REQUIRED
        if (resp.statusCode == 403) return ApiAvailabilityStatus.FORBIDDEN
        if (resp.endpointUnsupported) return ApiAvailabilityStatus.NOT_FOUND

        val error = resp.apiError
        if (error != null) {
            return when {
                error.isUnsupportedApi -> ApiAvailabilityStatus.NOT_FOUND
                error.isAuthRequired || error.isSessionExpired -> ApiAvailabilityStatus.AUTH_REQUIRED
                else -> ApiAvailabilityStatus.ERROR
            }
        }
        if (resp.statusCode in 200..299) {
            return when (HuaweiPayloadParser.detectFormat(resp.body)) {
                PayloadFormat.XML, PayloadFormat.JSON -> ApiAvailabilityStatus.AVAILABLE
                PayloadFormat.EMPTY -> ApiAvailabilityStatus.ERROR
                else -> ApiAvailabilityStatus.AUTH_REQUIRED
            }
        }
        return ApiAvailabilityStatus.ERROR
    }

    private fun detectKind(path: String, resp: HiLinkHttpResponse, body: String): String {
        val contentType = resp.headers.firstOrNull {
            it.name.equals("Content-Type", ignoreCase = true)
        }?.value?.lowercase().orEmpty()
        val extension = path.substringAfterLast('/').substringAfterLast('.', "")
        return when {
            contentType.contains("javascript") || extension == "js" -> "JS"
            contentType.contains("json") || extension == "json" -> "JSON"
            contentType.contains("xml") || extension == "xml" -> "XML"
            contentType.contains("html") || extension in setOf("html", "htm") -> "HTML"
            body.trimStart().startsWith("{") -> "JSON"
            body.trimStart().startsWith("<") -> "XML"
            else -> "Текст"
        }
    }

    private class ExtractedReferences(
        val documents: List<String>,
        val apiPaths: List<String>
    )

    private fun extractReferences(currentPath: String, body: String, kind: String): ExtractedReferences {
        if (body.isBlank()) return ExtractedReferences(emptyList(), emptyList())

        // JavaScript often escapes slashes in path literals (`\/api\/...`).
        val text = body.replace("\\/", "/")
        val documents = linkedSetOf<String>()
        val apiPaths = linkedSetOf<String>()

        if (kind == "HTML" || kind == "JS" || kind == "Текст") {
            ATTRIBUTE_REFERENCE_REGEX.findAll(text).forEach { match ->
                normalizeReference(currentPath, match.groupValues[1])?.let { resolved ->
                    if (isApiPath(resolved)) apiPaths.add(resolved) else documents.add(resolved)
                }
            }
        }

        API_LITERAL_REGEX.findAll(text).forEach { match ->
            normalizeReference(currentPath, match.groupValues[1])?.let { apiPaths.add(it) }
        }
        HTML_LITERAL_REGEX.findAll(text).forEach { match ->
            normalizeReference(currentPath, match.value)?.let { documents.add(it) }
        }

        return ExtractedReferences(
            documents = documents.filter { isDocumentPath(it) }.take(MAX_REFERENCES_PER_DOCUMENT),
            apiPaths = apiPaths.filter { isApiPath(it) }.take(MAX_REFERENCES_PER_DOCUMENT)
        )
    }

    private fun extractTitle(body: String, kind: String): String? {
        if (body.isBlank()) return null
        val match = if (kind == "HTML") TITLE_REGEX.find(body) else null
        return match?.groupValues?.getOrNull(1)
            ?.replace(WHITESPACE_REGEX, " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(160)
    }

    private fun normalizeReference(currentPath: String, raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        if (value.startsWith("data:") || value.startsWith("javascript:") ||
            value.startsWith("mailto:") || value.startsWith("#")
        ) {
            return null
        }
        val absolutePath = when {
            value.startsWith("http://") || value.startsWith("https://") -> {
                runCatching { java.net.URI(value) }.getOrNull()?.rawPath ?: return null
            }
            value.startsWith("//") -> return null
            value.startsWith("/") -> value
            else -> {
                val baseDir = currentPath.substringBeforeLast('/', "")
                "$baseDir/$value"
            }
        }
        return normalize(absolutePath)
    }

    /** Collapses `//`, dot segments, query strings and fragments into a same-origin path. */
    private fun normalize(raw: String): String? {
        val withoutFragment = raw.substringBefore('#').substringBefore('?')
        if (withoutFragment.isBlank()) return null
        val segments = ArrayDeque<String>()
        withoutFragment.split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeLast()
                else -> segments.addLast(segment)
            }
        }
        val path = "/" + segments.joinToString("/")
        if (path.length > MAX_PATH_LENGTH) return null
        return path
    }

    private fun isApiPath(path: String): Boolean =
        path.startsWith("/api/") ||
            path.startsWith("/config/") ||
            path.contains("/api/") ||
            path.endsWith(".xml") && path.contains("/api/")

    private fun isDocumentPath(path: String): Boolean {
        if (isApiPath(path)) return false
        val extension = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        if (extension in SKIPPED_EXTENSIONS) return false
        return extension in DOCUMENT_EXTENSIONS || !path.substringAfterLast('/').contains('.')
    }

    private fun isBlocked(path: String): Boolean {
        val lower = path.lowercase()
        return BLOCKED_FRAGMENTS.any { lower.contains(it) }
    }

    companion object {
        const val DEFAULT_MAX_DOCUMENTS = 120
        const val DEFAULT_MAX_ENDPOINT_PROBES = 160
        private const val MAX_DEPTH = 3
        private const val MAX_REFERENCES_PER_DOCUMENT = 60
        private const val MAX_PATH_LENGTH = 512

        private val SEEDS = listOf(
            "/",
            "/html/home.html",
            "/html/index.html",
            "/html/redirect.html"
        )

        private val DOCUMENT_EXTENSIONS = setOf(
            "html", "htm", "js", "xml", "json", "txt"
        )

        private val SKIPPED_EXTENSIONS = setOf(
            "css", "png", "jpg", "jpeg", "gif", "svg", "ico", "webp", "woff", "woff2",
            "ttf", "eot", "otf", "mp4", "mp3", "wav", "pdf", "zip", "gz", "map", "apk"
        )

        /**
         * Read-only safety net: even a GET to these paths can reboot, reset or reconfigure the
         * router (or start a PLMN scan that blocks its WebUI), so they are never requested.
         */
        private val BLOCKED_FRAGMENTS = listOf(
            "reboot", "reset", "factory", "restore", "backup", "upgrade", "firmware",
            "update", "logout", "plmn-list", "erase", "delete", "unlock",
            "simlock", "pin-manage", "pin_enable", "disconnect", "dialup/connect"
        )

        private val TITLE_REGEX = Regex(
            "<title[^>]*>(.*?)</title>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val ATTRIBUTE_REFERENCE_REGEX = Regex(
            "(?:href|src|action)\\s*=\\s*[\"']([^\"']+)[\"']",
            RegexOption.IGNORE_CASE
        )
        private val API_LITERAL_REGEX = Regex(
            "[\"'(]((?:/api/|/config/)[A-Za-z0-9_./\\-]+)"
        )
        private val HTML_LITERAL_REGEX = Regex(
            "/html/[A-Za-z0-9_./\\-]+\\.(?:html|htm|js)"
        )
    }
}
