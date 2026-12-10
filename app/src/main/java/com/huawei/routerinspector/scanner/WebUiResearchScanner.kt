package com.huawei.routerinspector.scanner

import com.huawei.routerinspector.hilink.HiLinkHttpResponse
import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.hilink.PayloadFormat
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import kotlin.math.abs

/**
 * Read-only WebUI researcher that runs on the **already authorized** app session.
 *
 * It never authenticates on its own and never takes credentials: the caller supplies a fetch
 * function that is wired to `HuaweiHiLinkClient.authorizedGet` (existing SessionID cookie,
 * CSRF handling and transparent re-login all stay in the app's session manager).
 *
 * What it extracts from every reachable document:
 * - pages, scripts, XML/JSON resources and the links between them;
 * - menu/submenu entries with their labels;
 * - forms, inputs, selects and buttons (control names and labels, never saved values);
 * - JavaScript function names and the API calls the scripts build, with the methods and
 *   request field names the client code declares (declared only — nothing is sent);
 * - for every discovered API path: GET result, HTTP status, Huawei error code, payload format
 *   and the top-level response field names (never the values).
 *
 * Safety:
 * - only GET requests are issued (the scanner cannot POST, so it cannot change settings);
 * - known destructive paths (reboot/reset/factory/firmware/restore/backup/logout/plmn-list)
 *   are never requested and are listed in the report as intentionally skipped;
 * - response bodies are analyzed in memory and are not stored in the report.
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
    private val probeLimitPaths = linkedSetOf<String>()
    private val errors = mutableListOf<String>()

    private val menuItems = mutableListOf<ResearchMenuItem>()
    private val menuKeys = linkedSetOf<String>()

    private val collectedResources = linkedMapOf<String, CollectedResource>()
    private val skippedResources = mutableListOf<SkippedResource>()
    private val networkLog = mutableListOf<NetworkLogEntry>()
    private var collectedBytesTotal = 0L
    private val uiControls = mutableListOf<ResearchUiControl>()
    private val uiControlKeys = linkedSetOf<String>()
    private val jsFiles = mutableListOf<ResearchJsFile>()
    private val declaredCalls = linkedMapOf<String, ResearchApiCall>()

    private var baseUrl = ""
    private var startedAtMillis = 0L
    private var finishedAtMillis: Long? = null
    private var status = ResearchStatus.IDLE
    private var note = ""
    private var endpointProbes = 0
    private var documentLimitReached = false
    @Volatile private var abortRequested = false
    private val moduleFlags = linkedMapOf<String, Boolean>()

    val isRunning: Boolean get() = status == ResearchStatus.RUNNING

    fun hasResumableSession(): Boolean = status == ResearchStatus.PAUSED_SESSION && queue.isNotEmpty()

    /** Stops after the current read-only request and leaves the queue resumable. */
    fun stop() {
        abortRequested = true
    }

    /** Raw bodies collected during the run (archive key -> resource). Secrets are NOT redacted here; redact at export. */
    fun collectedResources(): Map<String, CollectedResource> = collectedResources.toMap()

    /** Resources that were seen but not stored, with the reason that must reach the manifest. */
    fun skippedResources(): List<SkippedResource> = skippedResources.toList()

    /** Diagnostic network log recorded during the run. */
    fun networkLog(): List<NetworkLogEntry> = networkLog.toList()

    suspend fun start(
        baseUrl: String,
        onProgress: (ResearchProgress) -> Unit = {}
    ): ResearchReport {
        reset()
        abortRequested = false
        this.baseUrl = baseUrl.trimEnd('/')
        startedAtMillis = System.currentTimeMillis()
        status = ResearchStatus.RUNNING
        note = "Сканирование выполняется в авторизованной сессии приложения, только GET-запросы"
        SEEDS.forEach { enqueue(it, ItemKind.DOCUMENT, depth = 0, discoveredIn = "seed") }
        enqueue("/api/global/module-switch", ItemKind.ENDPOINT, depth = 0, discoveredIn = "seed")
        return drain(onProgress)
    }

    suspend fun resume(onProgress: (ResearchProgress) -> Unit = {}): ResearchReport {
        if (status != ResearchStatus.PAUSED_SESSION) return currentReport()
        abortRequested = false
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
            probeLimitPaths = probeLimitPaths.toList(),
            skippedResources = skippedResources.toList(),
            storedResources = collectedResources.size,
            errors = errors.toList(),
            note = note,
            menuItems = menuItems.toList(),
            uiControls = uiControls.toList(),
            jsFiles = jsFiles.toList(),
            declaredApiCalls = declaredCalls.values.toList(),
            catalog = buildCatalog()
        )

    fun reset() {
        queue.clear()
        queuedPaths.clear()
        visitedDocuments.clear()
        documents.clear()
        endpoints.clear()
        endpointResults.clear()
        skippedPaths.clear()
        probeLimitPaths.clear()
        errors.clear()
        menuItems.clear()
        menuKeys.clear()
        uiControls.clear()
        uiControlKeys.clear()
        jsFiles.clear()
        declaredCalls.clear()
        collectedResources.clear()
        skippedResources.clear()
        networkLog.clear()
        collectedBytesTotal = 0L
        baseUrl = ""
        startedAtMillis = 0L
        finishedAtMillis = null
        status = ResearchStatus.IDLE
        note = ""
        endpointProbes = 0
        documentLimitReached = false
        moduleFlags.clear()
        abortRequested = false
    }

    private suspend fun drain(onProgress: (ResearchProgress) -> Unit): ResearchReport {
        try {
            while (queue.isNotEmpty()) {
                if (abortRequested) {
                    status = ResearchStatus.PAUSED_SESSION
                    finishedAtMillis = System.currentTimeMillis()
                    note = "Сканирование остановлено пользователем."
                    onProgress(progress(""))
                    return currentReport()
                }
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
                val limits = buildString {
                    if (documentLimitReached) {
                        append(" Предел документов ($maxDocuments) достигнут: часть ссылок не читалась.")
                    }
                    if (probeLimitPaths.isNotEmpty()) {
                        append(" Опрос API остановлен на лимите $maxEndpointProbes; не опрошено путей: ")
                        append(probeLimitPaths.size).append(".")
                    }
                }
                note = "Сканирование завершено: прочитано ${documents.size} документов, " +
                    "проверено ${endpointResults.size} путей, в каталоге ${buildCatalog().size} записей." +
                    limits
            }
        } catch (t: Throwable) {
            status = ResearchStatus.FAILED
            finishedAtMillis = System.currentTimeMillis()
            note = "Сканирование прервано: ${t.message ?: t::class.java.simpleName}"
            errors.add(note)
        }
        return currentReport()
    }

    /**
     * Stores one response body for the ZIP archive. Never drops a resource silently: every
     * rejection is recorded in [skippedResources] with its reason and real size, and a truncated
     * body is stored as-is with `truncated = true` instead of disappearing.
     */
    private fun storeResource(
        archiveKey: String,
        requestPath: String,
        resp: HiLinkHttpResponse,
        body: String,
        source: String
    ) {
        val raw = body.toByteArray(Charsets.UTF_8)
        val declaredLength = resp.contentLength
        if (raw.isEmpty()) {
            skippedResources.add(
                SkippedResource(
                    path = requestPath,
                    reason = if (resp.reachable) "Пустой ответ (0 байт)" else "Нет ответа: ${resp.errorMessage ?: resp.errorType ?: "сеть"}",
                    sizeBytes = declaredLength
                )
            )
            return
        }
        if (collectedResources.containsKey(archiveKey)) {
            val existing = collectedResources[archiveKey]
            if (existing != null && !existing.bytes.contentEquals(raw)) {
                skippedResources.add(
                    SkippedResource(
                        path = requestPath,
                        reason = "Повторный ответ по тому же архиву (сохранён первый вариант)",
                        sizeBytes = raw.size.toLong()
                    )
                )
            }
            return
        }
        var stored = raw
        var truncated = resp.truncated
        if (stored.size > MAX_RESOURCE_BYTES) {
            stored = stored.copyOf(MAX_RESOURCE_BYTES)
            truncated = true
        }
        if (collectedBytesTotal + stored.size > MAX_TOTAL_COLLECTED_BYTES) {
            skippedResources.add(
                SkippedResource(
                    path = requestPath,
                    reason = "Исчерпан бюджет архива $MAX_TOTAL_COLLECTED_BYTES Б " +
                        "(уже собрано $collectedBytesTotal Б)",
                    sizeBytes = stored.size.toLong()
                )
            )
            return
        }
        collectedResources[archiveKey] = CollectedResource(
            path = archiveKey,
            requestPath = requestPath,
            bytes = stored,
            originalBytes = maxOf(resp.bytesRead, declaredLength?.toInt() ?: 0, raw.size),
            truncated = truncated,
            httpStatus = resp.statusCode,
            contentType = resp.headers.firstOrNull {
                it.name.equals("Content-Type", ignoreCase = true)
            }?.value,
            source = source
        )
        collectedBytesTotal += stored.size
    }

    private fun sanitizeResourceName(path: String, extension: String? = null): String {
        val base = path.trimStart('/').replace('/', '_')
        val ext = extension ?: when {
            base.endsWith(".json", true) -> "json"
            base.endsWith(".xml", true) -> "xml"
            base.endsWith(".html", true) || base.endsWith(".htm", true) -> "html"
            base.endsWith(".js", true) -> "js"
            base.endsWith(".css", true) -> "css"
            else -> "txt"
        }
        val safe = base.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
        return if (safe.endsWith(".$ext", true)) safe else "$safe.$ext"
    }

    private fun documentArchiveKey(path: String): String {
        val key = path.trimStart('/')
        return if (key.isBlank()) "index-root.html" else key
    }

    private fun responseUrlRedacted(url: String): String = SecretRedactor.redactUrl(url)

    private fun requestParamsRedacted(url: String): String {
        val query = url.substringAfter('?', "")
        return if (query.isBlank()) "" else SecretRedactor.redactUrl(query)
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
        if (isSoft404ErrorStub(resp, body)) {
            skippedResources.add(
                SkippedResource(
                    path = item.path,
                    reason = "Отсутствует в прошивке (код 100003)",
                    sizeBytes = body.toByteArray(Charsets.UTF_8).size.toLong()
                )
            )
            return
        }
        val kind = detectKind(item.path, resp, body)
        val refs = extractReferences(item.path, body, kind)

        storeResource(documentArchiveKey(item.path), item.path, resp, body, "webui")
        networkLog.add(
            NetworkLogEntry(
                url = responseUrlRedacted(resp.url),
                method = "GET",
                requestTimeMillis = System.currentTimeMillis(),
                safeHeaders = SecretRedactor.redactHeaders(resp.headers),
                requestParamsRedacted = requestParamsRedacted(resp.url),
                httpStatus = resp.statusCode,
                apiErrorCode = resp.apiError?.code,
                responseSnippetRedacted = SecretRedactor.redact(body.take(512)),
                latencyMs = resp.latencyMs,
                error = describeFailure(resp)
            )
        )

        documents.add(
            ResearchDocument(
                path = item.path,
                kind = kind,
                statusCode = resp.statusCode,
                contentType = resp.headers.firstOrNull {
                    it.name.equals("Content-Type", ignoreCase = true)
                }?.value,
                sizeBytes = if (resp.bytesRead > 0) resp.bytesRead else body.toByteArray(Charsets.UTF_8).size,
                title = extractTitle(body, kind),
                linksFound = refs.documents.size,
                apiPathsFound = refs.apiPaths.size,
                truncated = resp.truncated,
                declaredBytes = resp.contentLength
            )
        )

        if (!resp.reachable) {
            errors.add("${item.path}: ${describeFailure(resp) ?: "нет ответа"}")
        } else {
            resp.readError?.let { errors.add("${item.path}: $it") }
            if (resp.truncated) {
                errors.add(
                    "${item.path}: ответ усечён на лимите $MAX_RESOURCE_BYTES Б " +
                        "(заявлено ${resp.contentLength ?: "неизвестно"} Б); сохранён фрагмент"
                )
            }
        }

        when (kind) {
            "HTML" -> {
                collectMenuItems(item.path, body)
                collectUiControls(item.path, body)
                collectScriptAnalysis(item.path, body)
            }
            "JS" -> {
                jsFiles.add(collectScriptAnalysis(item.path, body))
            }
            "XML" -> {
                collectXmlMenuItems(item.path, body).forEach { scriptPath ->
                    enqueue(scriptPath, ItemKind.DOCUMENT, item.depth + 1, item.path)
                }
            }
            else -> Unit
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
            // Kept apart from `skippedPaths`: this path was not requested because of the probe
            // budget, not because it looked destructive.
            probeLimitPaths.add(item.path)
            return
        }
        endpointProbes++

        val body = resp.body.orEmpty()
        val format = when (HuaweiPayloadParser.detectFormat(resp.body)) {
            PayloadFormat.XML -> "XML"
            PayloadFormat.JSON -> "JSON"
            PayloadFormat.HTML -> "HTML"
            PayloadFormat.EMPTY -> "Пусто"
            PayloadFormat.OTHER -> "Текст"
        }
        val archiveExtension = when (format) {
            "XML" -> "xml"
            "JSON" -> "json"
            "HTML" -> "html"
            else -> "txt"
        }
        storeResource(
            "api-responses/${sanitizeResourceName(item.path, archiveExtension)}",
            item.path,
            resp,
            body,
            "api"
        )
        networkLog.add(
            NetworkLogEntry(
                url = responseUrlRedacted(resp.url),
                method = "GET",
                requestTimeMillis = System.currentTimeMillis(),
                safeHeaders = SecretRedactor.redactHeaders(resp.headers),
                requestParamsRedacted = requestParamsRedacted(resp.url),
                httpStatus = resp.statusCode,
                apiErrorCode = resp.apiError?.code,
                responseSnippetRedacted = SecretRedactor.redact(body.take(512)),
                latencyMs = resp.latencyMs,
                error = describeFailure(resp)
            )
        )
        val endpointStatus = classify(resp)
        if (item.path == "/api/global/module-switch" && endpointStatus == ApiAvailabilityStatus.AVAILABLE) {
            captureModuleFlags(body)
        }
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
                !resp.reachable -> "Сетевой сбой: ${describeFailure(resp) ?: "роутер недоступен"}"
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
            },
            responseFields = extractResponseFields(resp.body),
            truncated = resp.truncated,
            declaredMethods = declaredCalls.values
                .filter { it.path == item.path && it.declaredMethod != "не указан" }
                .map { it.declaredMethod }
                .distinct()
        )
    }

    // ------------------------------------------------------------------ WebUI structure

    private fun collectMenuItems(page: String, body: String) {
        if (body.isBlank() || menuItems.size >= MAX_MENU_ITEMS) return
        ANCHOR_REGEX.findAll(body).forEach { match ->
            if (menuItems.size >= MAX_MENU_ITEMS) return@forEach
            val attributes = parseAttributes(match.groupValues[1])
            val href = attributes["href"] ?: return@forEach
            val label = cleanText(match.groupValues[2]).take(80)
            if (label.isBlank()) return@forEach
            val target = normalizeReference(page, href) ?: return@forEach
            if (menuKeys.add("$page|$label|$target")) {
                menuItems.add(ResearchMenuItem(page = page, label = label, target = target))
            }
        }
    }

    /**
     * Parses EMUI 6.0 `<menu_v2>` / `<menu>` XML configs (e.g. `/config/global/config.xml`)
     * and returns `/js/<pagename>.js` paths to crawl for each discovered section/subsection.
     */
    private fun collectXmlMenuItems(page: String, body: String): List<String> {
        if (body.isBlank() || (!body.contains("<menu_v2", ignoreCase = true) && !body.contains("<menu", ignoreCase = true))) {
            return emptyList()
        }
        val discoveredScripts = linkedSetOf<String>()
        val block = MENU_V2_BLOCK_REGEX.find(body)?.groupValues?.get(1) ?: body
        XML_LEAF_TAG_REGEX.findAll(block).forEach { match ->
            val tag = match.groupValues[1].trim()
            val value = match.groupValues[2].trim()
            if (tag.equals("pagename", ignoreCase = true) ||
                (value.isNotEmpty() && value.matches(PAGENAME_VALUE_REGEX) && tag.lowercase() !in NON_MENU_XML_TAGS)
            ) {
                val pageName = value.ifBlank { tag }
                val jsTarget = "/js/$pageName.js"
                discoveredScripts.add(jsTarget)
                if (menuItems.size < MAX_MENU_ITEMS && menuKeys.add("$page|$tag|$jsTarget")) {
                    menuItems.add(ResearchMenuItem(page = page, label = tag, target = jsTarget))
                }
            }
        }
        // Also pick empty self-closing/container menu tags like `<wlanbasicsettings/>` or `<dhcp>`
        XML_OPEN_TAG_REGEX.findAll(block).forEach { match ->
            val tag = match.groupValues[1].trim()
            val lower = tag.lowercase()
            if (lower !in NON_MENU_XML_TAGS && tag.matches(PAGENAME_VALUE_REGEX) && !tag.startsWith("/")) {
                val jsTarget = "/js/$tag.js"
                if (discoveredScripts.add(jsTarget) && menuItems.size < MAX_MENU_ITEMS && menuKeys.add("$page|$tag|$jsTarget")) {
                    menuItems.add(ResearchMenuItem(page = page, label = tag, target = jsTarget))
                }
            }
        }
        return discoveredScripts.toList()
    }

    private fun collectUiControls(page: String, body: String) {
        if (body.isBlank() || uiControls.size >= MAX_UI_CONTROLS) return

        FORM_REGEX.findAll(body).forEach { match ->
            val attributes = parseAttributes(match.groupValues[1])
            val action = attributes["action"]?.takeIf { it.isNotBlank() }?.let { normalizeReference(page, it) }
            val method = attributes["method"]?.uppercase()?.takeIf { it.isNotBlank() }
            addControl(
                ResearchUiControl(
                    page = page,
                    kind = "форма",
                    name = action,
                    label = method?.let { "метод $it" }
                )
            )
        }

        INPUT_REGEX.findAll(body).forEach { match ->
            if (uiControls.size >= MAX_UI_CONTROLS) return@forEach
            val attributes = parseAttributes(match.groupValues[1])
            val type = attributes["type"]?.lowercase() ?: "text"
            val kind = when (type) {
                "checkbox" -> "переключатель"
                "radio" -> "выбор варианта"
                "submit", "button", "reset", "image" -> "кнопка"
                "file" -> "загрузка файла"
                "range" -> "ползунок"
                "hidden" -> "скрытое поле"
                else -> "поле ввода"
            }
            addControl(
                ResearchUiControl(
                    page = page,
                    kind = kind,
                    name = attributes["name"] ?: attributes["id"],
                    label = (attributes["placeholder"]
                        ?: attributes["aria-label"]
                        ?: attributes["title"])?.take(80)
                )
            )
        }

        SELECT_REGEX.findAll(body).forEach { match ->
            if (uiControls.size >= MAX_UI_CONTROLS) return@forEach
            val attributes = parseAttributes(match.groupValues[1])
            val options = OPTION_REGEX.findAll(match.groupValues[2]).mapNotNull { option ->
                val optionAttributes = parseAttributes(option.groupValues[1])
                val text = cleanText(option.groupValues[2])
                (text.ifBlank { optionAttributes["value"].orEmpty() }).take(60).takeIf { it.isNotBlank() }
            }.distinct().take(20).toList()
            addControl(
                ResearchUiControl(
                    page = page,
                    kind = "список",
                    name = attributes["name"] ?: attributes["id"],
                    label = (attributes["aria-label"] ?: attributes["title"])?.take(80),
                    options = options
                )
            )
        }

        TEXTAREA_REGEX.findAll(body).forEach { match ->
            if (uiControls.size >= MAX_UI_CONTROLS) return@forEach
            val attributes = parseAttributes(match.groupValues[1])
            addControl(
                ResearchUiControl(
                    page = page,
                    kind = "многострочное поле",
                    name = attributes["name"] ?: attributes["id"],
                    label = (attributes["placeholder"]
                        ?: attributes["aria-label"]
                        ?: attributes["title"])?.take(80)
                )
            )
        }

        BUTTON_REGEX.findAll(body).forEach { match ->
            if (uiControls.size >= MAX_UI_CONTROLS) return@forEach
            val attributes = parseAttributes(match.groupValues[1])
            val label = cleanText(match.groupValues[2]).take(60)
            addControl(
                ResearchUiControl(
                    page = page,
                    kind = "кнопка",
                    name = attributes["name"] ?: attributes["id"],
                    label = label.ifBlank { attributes["aria-label"]?.take(60) }
                )
            )
        }
    }

    private fun addControl(control: ResearchUiControl) {
        if (control.name.isNullOrBlank() && control.label.isNullOrBlank()) return
        val key = "${control.page}|${control.kind}|${control.name}|${control.label}"
        if (uiControlKeys.add(key)) uiControls.add(control)
    }

    private fun collectScriptAnalysis(path: String, body: String): ResearchJsFile {
        val text = body.replace("\\/", "/")
        val functions = linkedSetOf<String>()
        FUNCTION_DECLARATION_REGEX.findAll(text).forEach { functions.add(it.groupValues[1]) }
        FUNCTION_ASSIGNMENT_REGEX.findAll(text).forEach { functions.add(it.groupValues[1]) }

        var calls = 0
        val matchedCallRanges = mutableListOf<Pair<String, IntRange>>()
        API_CALL_REGEX.findAll(text).forEach { match ->
            val rawPath = match.groupValues[1].let {
                if (it.startsWith("api/", ignoreCase = true) || it.startsWith("config/", ignoreCase = true)) "/$it" else it
            }
            val apiPath = normalize(rawPath) ?: return@forEach
            matchedCallRanges.add(apiPath to match.range)
        }
        EMUI_OBJ_NAME_REGEX.findAll(text).forEach { match ->
            val rawObj = match.groupValues[1].substringBefore('?').trimStart('/')
            if (rawObj.isBlank() || rawObj.contains(" ")) return@forEach
            val apiPath = normalize(if (rawObj.startsWith("api/") || rawObj.startsWith("config/")) "/$rawObj" else "/api/$rawObj") ?: return@forEach
            matchedCallRanges.add(apiPath to match.range)
        }
        matchedCallRanges.forEach { (apiPath, range) ->
            if (!isApiPath(apiPath)) return@forEach
            calls++
            if (declaredCalls.size >= MAX_DECLARED_CALLS) return@forEach

            val start = (range.first - DECLARED_CALL_WINDOW).coerceAtLeast(0)
            val end = (range.last + DECLARED_CALL_WINDOW).coerceAtMost(text.length - 1)
            if (end <= start) return@forEach
            val window = text.substring(start, end + 1)
            // Whole words only: `INPUT` used to match "PUT" and `getElementById` used to match
            // "GET", which mislabelled the declared method of nearby API calls.
            val anchor = range.first - start
            val declaredMethod = METHOD_TOKEN_REGEX.findAll(window)
                .minByOrNull { abs(it.range.first - anchor) }
                ?.groupValues?.get(1)?.uppercase()
                ?: "не указан"
            val requestFields = REQUEST_TAG_REGEX.findAll(window)
                .map { it.groupValues[1] }
                .filter { it.lowercase() !in NON_REQUEST_TAGS }
                .distinct()
                .take(12)
                .toList()

            val key = "$apiPath|$declaredMethod"
            val existing = declaredCalls[key]
            if (existing == null) {
                declaredCalls[key] = ResearchApiCall(
                    path = apiPath,
                    declaredIn = path,
                    declaredMethod = declaredMethod,
                    requestFields = requestFields
                )
            } else if (requestFields.isNotEmpty()) {
                declaredCalls[key] = existing.copy(
                    requestFields = (existing.requestFields + requestFields).distinct().take(20)
                )
            }
        }

        return ResearchJsFile(
            path = path,
            functions = functions.take(MAX_JS_FUNCTIONS),
            apiCallsFound = calls
        )
    }

    // ------------------------------------------------------------------ catalog

    private fun buildCatalog(): List<ResearchCatalogEntry> {
        val entries = mutableListOf<ResearchCatalogEntry>()
        var index = 0
        fun nextId(): String = "C" + (++index).toString().padStart(3, '0')

        documents.filter { it.kind == "HTML" }.forEach { page ->
            // A linked page the firmware does not serve is not a found function: 404 pages are
            // reported as unsupported so the catalog never claims a page that does not exist.
            val pageStatus = when {
                page.statusCode in 200..299 -> CatalogStatus.FOUND
                page.statusCode == 404 -> CatalogStatus.UNSUPPORTED
                else -> CatalogStatus.UNKNOWN
            }
            entries.add(
                ResearchCatalogEntry(
                    id = nextId(),
                    title = page.title?.takeIf { it.isNotBlank() } ?: page.path.substringAfterLast('/'),
                    section = "Страница WebUI",
                    page = page.path,
                    purpose = "Документ WebUI; назначение подтверждается только на устройстве",
                    api = null,
                    params = emptyList(),
                    status = pageStatus,
                    note = if (pageStatus == CatalogStatus.FOUND) {
                        "Прочитана в авторизованной сессии, HTTP ${page.statusCode}, " +
                            "ссылок: ${page.linksFound}, API: ${page.apiPathsFound}"
                    } else {
                        "Прошивка не отдала страницу по ссылке из WebUI (HTTP ${page.statusCode ?: "—"})"
                    }
                )
            )
        }

        endpointResults.values.sortedBy { it.path }.forEach { endpoint ->
            val disabledFlag = disabledModuleFlagFor(endpoint.path)
            val isPostOnlyOrParams = endpoint.status != ApiAvailabilityStatus.AVAILABLE && (
                endpoint.apiErrorCode == "100005" ||
                    endpoint.declaredMethods.any { it == "POST" || it == "DELETE" || it == "PUT" } ||
                    isKnownPostOnlyEndpoint(endpoint.path)
                )
            val catalogStatus = when {
                disabledFlag != null -> CatalogStatus.UNSUPPORTED
                endpoint.status == ApiAvailabilityStatus.AVAILABLE -> CatalogStatus.CONFIRMED_ON_ROUTER
                isPostOnlyOrParams -> CatalogStatus.API_IDENTIFIED
                endpoint.status == ApiAvailabilityStatus.NOT_FOUND -> CatalogStatus.UNSUPPORTED
                endpoint.status == ApiAvailabilityStatus.AUTH_REQUIRED ||
                    endpoint.status == ApiAvailabilityStatus.FORBIDDEN -> CatalogStatus.ACCESS_DENIED
                else -> CatalogStatus.UNKNOWN
            }
            val note = buildString {
                when {
                    disabledFlag != null -> append("Отключено в прошивке ($disabledFlag=0)")
                    isPostOnlyOrParams -> append("Требует POST/DELETE или XML-параметры (GET не применим; код ${endpoint.apiErrorCode ?: endpoint.httpCode ?: "—"})")
                    else -> append(endpoint.note)
                }
                if (endpoint.declaredMethods.isNotEmpty()) {
                    append(". Объявлено в WebUI: ")
                    append(endpoint.declaredMethods.joinToString(", "))
                    append(" (сканер выполняет только GET)")
                }
                if (endpoint.responseFields.isNotEmpty()) {
                    append(". Поля ответа: ")
                    append(endpoint.responseFields.take(10).joinToString(", "))
                }
            }
            entries.add(
                ResearchCatalogEntry(
                    id = nextId(),
                    title = titleFromPath(endpoint.path),
                    section = sectionFor(endpoint.path),
                    page = endpoint.discoveredIn.firstOrNull(),
                    purpose = purposeFor(endpoint.path),
                    api = endpoint.path,
                    params = endpoint.responseFields.take(10),
                    status = catalogStatus,
                    note = note
                )
            )
        }

        declaredCalls.values
            .filter { !endpointResults.containsKey(it.path) }
            .sortedBy { it.path }
            .forEach { call ->
                entries.add(
                    ResearchCatalogEntry(
                        id = nextId(),
                        title = titleFromPath(call.path),
                        section = sectionFor(call.path),
                        page = call.declaredIn,
                        purpose = purposeFor(call.path),
                        api = call.path,
                        params = call.requestFields,
                        status = CatalogStatus.API_IDENTIFIED,
                        note = buildString {
                            append("Встречается в ")
                            append(call.declaredIn)
                            append(", объявленный метод: ")
                            if (call.declaredMethod != "не указан") {
                                append(call.declaredMethod)
                                append(". Вызов не выполнялся")
                            } else {
                                append("не указан")
                            }
                            if (skippedPaths.contains(call.path)) {
                                append(". GET не выполнялся: сканер не запрашивает потенциально изменяющие операции")
                            }
                            if (probeLimitPaths.contains(call.path)) {
                                append(". GET не выполнялся: исчерпан лимит опроса ($maxEndpointProbes путей)")
                            }
                        }
                    )
                )
            }

        skippedPaths
            .filter { path -> endpointResults.keys.none { it == path } && declaredCalls.keys.none { it.substringBefore('|') == path } }
            .forEach { path ->
                entries.add(
                    ResearchCatalogEntry(
                        id = nextId(),
                        title = titleFromPath(path),
                        section = sectionFor(path),
                        page = null,
                        purpose = purposeFor(path),
                        api = path,
                        params = emptyList(),
                        status = CatalogStatus.API_IDENTIFIED,
                        note = "Обнаружено как потенциально изменяющая операция; сканер не запрашивал этот путь"
                    )
                )
            }

        probeLimitPaths
            .filter { path -> endpointResults.keys.none { it == path } && declaredCalls.keys.none { it.substringBefore('|') == path } }
            .forEach { path ->
                entries.add(
                    ResearchCatalogEntry(
                        id = nextId(),
                        title = titleFromPath(path),
                        section = sectionFor(path),
                        page = null,
                        purpose = purposeFor(path),
                        api = path,
                        params = emptyList(),
                        status = CatalogStatus.API_IDENTIFIED,
                        note = "Путь найден в WebUI, но GET не выполнялся: исчерпан лимит опроса " +
                            "($maxEndpointProbes путей за запуск)"
                    )
                )
            }

        return entries
    }

    private fun titleFromPath(path: String): String {
        val tail = path.substringAfterLast('/').ifBlank { path }
        return tail.replace('-', ' ').replace('_', ' ').replace(".xml", "").ifBlank { path }
    }

    private fun sectionFor(path: String): String {
        val lower = path.lowercase()
        SECTIONS.forEach { (prefix, section) ->
            if (lower.contains(prefix)) return section
        }
        return "Прочее"
    }

    private fun purposeFor(path: String): String {
        val section = sectionFor(path)
        return "Раздел «$section», операция «${titleFromPath(path)}». " +
            "Назначение выведено из пути и контекста WebUI и не подтверждено на устройстве."
    }

    // ------------------------------------------------------------------ references

    private fun enqueue(path: String, kind: ItemKind, depth: Int, discoveredIn: String) {
        if (path.isBlank()) return
        val normalized = normalize(path) ?: return
        // Checked before the depth limit: a destructive link must be reported even when it sits
        // deeper than the scanner is willing to crawl.
        if (isBlocked(normalized)) {
            skippedPaths.add(normalized)
            return
        }
        if (depth > MAX_DEPTH) return
        when (kind) {
            ItemKind.DOCUMENT -> if (!isDocumentPath(normalized) || visitedDocuments.contains(normalized)) return
            ItemKind.ENDPOINT -> if (endpointResults.containsKey(normalized)) return
        }
        if (visitedDocuments.contains(normalized) && kind == ItemKind.DOCUMENT) return
        if (!queuedPaths.add(normalized)) return
        queue.addLast(QueueItem(normalized, kind, depth, discoveredIn))
    }

    /** Human-readable failure that still distinguishes a timeout from auth or HTTP errors. */
    private fun describeFailure(resp: HiLinkHttpResponse): String? {
        if (resp.reachable) {
            return when {
                resp.readError != null -> resp.readError
                resp.truncated -> "Ответ усечён на лимите чтения"
                else -> null
            }
        }
        return when {
            resp.timedOut -> "Таймаут запроса (${resp.latencyMs} мс)"
            resp.errorMessage != null -> "${resp.errorType ?: "Сетевая ошибка"}: ${resp.errorMessage}"
            else -> resp.errorType ?: "Нет ответа от роутера"
        }
    }

    private fun isSoft404ErrorStub(resp: HiLinkHttpResponse, body: String): Boolean {
        if (resp.apiError?.code == "100003") return true
        val trimmed = body.trim()
        return trimmed.length <= 256 &&
            trimmed.contains("<error>", ignoreCase = true) &&
            trimmed.contains("<code>100003</code>", ignoreCase = true)
    }

    private fun captureModuleFlags(body: String) {
        XML_LEAF_TAG_REGEX.findAll(body).forEach { match ->
            val key = match.groupValues[1].trim()
            val value = match.groupValues[2].trim()
            if (value == "0" || value == "1") {
                moduleFlags[key] = (value == "1")
            }
        }
    }

    private fun disabledModuleFlagFor(path: String): String? {
        val lower = path.lowercase()
        val flag = MODULE_FLAG_BY_PREFIX.firstOrNull { (prefix, _) -> lower.startsWith(prefix) }?.second ?: return null
        return if (moduleFlags[flag] == false) flag else null
    }

    private fun isKnownPostOnlyEndpoint(path: String): Boolean {
        val lower = path.lowercase()
        return POST_ONLY_PATHS.any { lower == it || lower.startsWith("$it/") }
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

        API_CALL_REGEX.findAll(text).forEach { match ->
            val raw = match.groupValues[1]
            val rooted = if (raw.startsWith("api/", ignoreCase = true) || raw.startsWith("config/", ignoreCase = true)) "/$raw" else raw
            normalizeReference(currentPath, rooted)?.let { apiPaths.add(it) }
        }
        EMUI_OBJ_NAME_REGEX.findAll(text).forEach { match ->
            val rawObj = match.groupValues[1].substringBefore('?').trimStart('/')
            if (rawObj.isNotBlank() && !rawObj.contains(" ")) {
                val candidate = if (rawObj.startsWith("api/") || rawObj.startsWith("config/")) "/$rawObj" else "/api/$rawObj"
                normalize(candidate)?.let { apiPaths.add(it) }
            }
        }
        HTML_LITERAL_REGEX.findAll(text).forEach { match ->
            normalizeReference(currentPath, match.value)?.let { documents.add(it) }
        }
        // Scripts also build resource URLs in quoted literals (`"../html/sms.html"`). Without this
        // pass those pages were never queued even though the WebUI can open them.
        QUOTED_RESOURCE_REGEX.findAll(text).forEach { match ->
            normalizeReference(currentPath, match.groupValues[1])?.let { resolved ->
                if (isDocumentPath(resolved)) documents.add(resolved)
            }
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

    /** Top-level field names only: response values may contain tokens and are never stored. */
    private fun extractResponseFields(body: String?): List<String> {
        val text = body?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        return when {
            text.startsWith("<") -> XML_ELEMENT_REGEX.findAll(text)
                .map { it.groupValues[1] }
                .distinct()
                .take(MAX_RESPONSE_FIELDS)
                .toList()
            text.startsWith("{") || text.startsWith("[") -> JSON_KEY_REGEX.findAll(text)
                .map { it.groupValues[1] }
                .distinct()
                .take(MAX_RESPONSE_FIELDS)
                .toList()
            else -> emptyList()
        }
    }

    private fun parseAttributes(raw: String): Map<String, String> {
        val attributes = linkedMapOf<String, String>()
        ATTRIBUTE_PAIR_REGEX.findAll(raw).forEach { match ->
            val name = match.groupValues[1].lowercase()
            val value = match.groupValues[2].ifBlank { match.groupValues[3] }
            if (!attributes.containsKey(name)) attributes[name] = value
        }
        return attributes
    }

    private fun cleanText(raw: String): String =
        raw.replace(TAG_STRIP_REGEX, " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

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

    private fun isApiPath(path: String): Boolean {
        // `/config/*.xml` are the EMUI menu/config documents that declare the WebUI pages
        // (`<menu_v2>`), so they are read as documents; other `/config/` paths stay API paths.
        if (isConfigXmlDocument(path)) return false
        return path.startsWith("/api/") ||
            path.startsWith("/config/") ||
            path.contains("/api/") ||
            path.endsWith(".xml") && path.contains("/api/")
    }

    private fun isConfigXmlDocument(path: String): Boolean {
        val lower = path.lowercase()
        return lower.startsWith("/config/") && lower.endsWith(".xml")
    }

    private fun isDocumentPath(path: String): Boolean {
        if (isApiPath(path)) return false
        val extension = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        if (extension in SKIPPED_EXTENSIONS) return false
        return extension in DOCUMENT_EXTENSIONS || !path.substringAfterLast('/').contains('.')
    }

    /**
     * Decides whether a path may be requested at all.
     *
     * Static documents (`.html/.htm/.js/.css`) are never blocked just because their file name
     * contains "upgrade", "backup", "reboot" or "firmware": `/html/upgrade.html` is a read-only
     * page, not the firmware update operation. API paths are matched per path segment, so
     * `/api/device/reboot` is blocked while `/api/online-update/status` is still probed.
     */
    private fun isBlocked(path: String): Boolean {
        val lower = path.lowercase()
        val extension = lower.substringAfterLast('/').substringAfterLast('.', "")
        if (extension in STATIC_SAFE_EXTENSIONS) return false
        val segments = lower.split('/').filter { it.isNotBlank() }
        if (segments.any { it == "update" }) return true
        if (lower.contains("online-update/update")) return true
        // Starting or cancelling an update can reboot the modem, and an ack changes its state.
        if (lower.contains("online-update/ack-")) return true
        if (lower.contains("online-update/cancel")) return true
        if (lower.contains("dialup/connect")) return true
        return segments.any { segment ->
            BLOCKED_SEGMENT_PREFIXES.any { prefix ->
                segment == prefix || segment.startsWith("$prefix-") || segment.startsWith("${prefix}_")
            }
        }
    }

    companion object {
        const val MAX_RESOURCE_BYTES = 2 * 1024 * 1024
        const val MAX_TOTAL_COLLECTED_BYTES = 64 * 1024 * 1024
        const val DEFAULT_MAX_DOCUMENTS = 300
        const val DEFAULT_MAX_ENDPOINT_PROBES = 320
        private const val MAX_DEPTH = 5
        private const val MAX_REFERENCES_PER_DOCUMENT = 150
        private const val MAX_PATH_LENGTH = 512
        private const val MAX_MENU_ITEMS = 300
        private const val MAX_UI_CONTROLS = 400
        private const val MAX_JS_FUNCTIONS = 60
        private const val MAX_DECLARED_CALLS = 800
        private const val MAX_RESPONSE_FIELDS = 40
        private const val DECLARED_CALL_WINDOW = 240

        private val SEEDS = listOf(
            "/",
            "/html/home.html",
            "/html/index.html",
            "/html/content.html",
            "/html/redirect.html",
            "/config/global/config.xml",
            "/config/pc/config.xml",
            "/config/wifi/configure.xml",
            "/config/dialup/config.xml",
            "/config/lan/config.xml",
            // Backup/restore pages and scripts are read-only documents. They are the first
            // place to look for the stock nvram/configuration mechanism.
            "/html/backup.html",
            "/html/restore.html",
            "/html/reset.html",
            "/html/upgrade.html",
            "/js/configuration.js",
            "/js/backup.js",
            "/js/restore.js",
            "/js/reset.js"
        )

        private val DOCUMENT_EXTENSIONS = setOf(
            "html", "htm", "js", "xml", "json", "txt"
        )

        private val SKIPPED_EXTENSIONS = setOf(
            "css", "png", "jpg", "jpeg", "gif", "svg", "ico", "webp", "woff", "woff2",
            "ttf", "eot", "otf", "mp4", "mp3", "wav", "pdf", "zip", "gz", "map", "apk"
        )

        /**
         * Read-only safety net: a GET to these operations-reboots, resets or reconfigures the
         * router (or starts a PLMN scan that blocks its WebUI), so they are never requested.
         * Matched as whole path segments/prefixes, never as arbitrary substrings.
         */
        private val BLOCKED_SEGMENT_PREFIXES = listOf(
            "reboot", "reset", "factory", "restore", "backup", "upgrade", "firmware",
            "logout", "plmn-list", "erase", "delete", "unlock",
            "simlock", "pin-manage", "pin_enable", "disconnect",
            // Configuration export/import and NVRAM files are read/restore operations.
            // The scanner never fetches them; their handlers are only reported from HTML/JS.
            "downloadcfg", "uploadconfigfile", "nvram"
        )

        /** Static WebUI documents are always safe to GET, whatever their file name says. */
        private val STATIC_SAFE_EXTENSIONS = setOf("html", "htm", "js", "css")

        /** Huawei HiLink API families, used only to group catalog entries by WebUI section. */
        private val MODULE_FLAG_BY_PREFIX = listOf(
            "/api/ussd/" to "ussd_enabled",
            "/api/sdcard/" to "sdcard_enabled",
            "/api/stk/" to "stk_enabled",
            "/api/pb/" to "pb_enabled",
            "/api/cradle/" to "cradle_enabled",
            "/api/vpn/" to "vpn_enabled",
            "/api/sntp/" to "sntp_enabled",
            "/api/voice/" to "volte_enabled",
            "/api/staticroute/" to "static_route_enabled",
            "/api/dns/static-dns" to "staticdns_enabled",
            "/api/security/acl" to "aclEnabled",
            "/api/led/circle-switch" to "ledCtrlEnable"
        )

        private val POST_ONLY_PATHS = setOf(
            "/api/device/control",
            "/api/device/uploadconfigfile",
            "/api/device/antenna_set_type",
            "/api/device/usb-tethering-switch",
            "/api/sms/sms-list",
            "/api/sms/send-sms",
            "/api/sms/set-read",
            "/api/sms/delete-sms",
            "/api/sms/sms-delete-phone",
            "/api/sms/sms-list-phone",
            "/api/sms/sms-list-contact",
            "/api/online-update/check-new-version",
            "/api/online-update/ack-newversion",
            "/api/online-update/ack-readytoupdate",
            "/api/monitoring/clear-traffic",
            "/api/wlan/wifiaddprofile",
            "/api/wlan/wifidial",
            "/api/filemanager/upload",
            "/api/ntwk/uploadvpncerts",
            "/api/user/challenge_login",
            "/api/user/authentication_login",
            "/api/user/password_scram",
            "/api/user/session"
        )

        private val SECTIONS = listOf(
            "/api/sms/" to "SMS",
            "/api/ussd/" to "USSD",
            "/api/phonebook/" to "Контакты",
            "/api/contacts/" to "Контакты",
            "/api/wlan/" to "Wi-Fi",
            "/api/dhcp/" to "LAN и DHCP",
            "/api/lan/" to "LAN и DHCP",
            "/api/dialup/" to "Мобильная сеть",
            "/api/monitoring/" to "Мониторинг",
            "/api/device/" to "Устройство",
            "/api/information/" to "Устройство",
            "/api/user/" to "Администратор",
            "/api/account/" to "Администратор",
            "/api/security/" to "Безопасность",
            "/api/pin/" to "SIM и PIN",
            "/api/net/" to "Сеть и оператор",
            "/api/ntwk/" to "Сеть и оператор",
            "/api/online-update/" to "Обновление прошивки",
            "/api/statistics/" to "Статистика трафика",
            "/api/traffic/" to "Статистика трафика",
            "/api/time/" to "Время",
            "/api/sdcard/" to "SD-карта",
            "/api/redirection/" to "Редирект"
        )

        private val NON_REQUEST_TAGS = setOf(
            "html", "head", "body", "script", "style", "div", "span", "p", "a", "br",
            "table", "tr", "td", "th", "img", "link", "meta", "form", "input", "select",
            "option", "textarea", "button", "iframe", "ul", "ol", "li", "label", "h1", "h2",
            "h3", "h4", "section", "header", "footer", "nav", "title"
        )

        private val TITLE_REGEX = Regex(
            "<title[^>]*>(.*?)</title>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val TAG_STRIP_REGEX = Regex("<[^>]+>")
        private val ATTRIBUTE_REFERENCE_REGEX = Regex(
            "(?:href|src|action)\\s*=\\s*[\"']([^\"']+)[\"']",
            RegexOption.IGNORE_CASE
        )
        private val ATTRIBUTE_PAIR_REGEX = Regex(
            "([A-Za-z_:][-A-Za-z0-9_:.]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')"
        )
        private val ANCHOR_REGEX = Regex(
            "<a\\b([^>]*)>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val FORM_REGEX = Regex("<form\\b([^>]*)>", RegexOption.IGNORE_CASE)
        private val INPUT_REGEX = Regex("<input\\b([^>]*)>", RegexOption.IGNORE_CASE)
        private val TEXTAREA_REGEX = Regex("<textarea\\b([^>]*)>", RegexOption.IGNORE_CASE)
        private val SELECT_REGEX = Regex(
            "<select\\b([^>]*)>(.*?)</select>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val OPTION_REGEX = Regex(
            "<option\\b([^>]*)>(.*?)</option>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val BUTTON_REGEX = Regex(
            "<button\\b([^>]*)>(.*?)</button>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val FUNCTION_DECLARATION_REGEX = Regex(
            "\\bfunction\\s+([A-Za-z_$][A-Za-z0-9_$]*)\\s*\\("
        )
        // The identifier is length-bounded: an unbounded `[A-Za-z0-9_$]*` made this expression
        // quadratic on a long minified token (a 200 KB script never finished scanning).
        private val FUNCTION_ASSIGNMENT_REGEX = Regex(
            "([A-Za-z_$][A-Za-z0-9_$]{0,63})\\s*[:=]\\s*function\\s*\\("
        )
        private val API_CALL_REGEX = Regex(
            "[\"'(]((?:/?api/|/?config/)[A-Za-z0-9_./\\\\-]+)"
        )
        private val EMUI_OBJ_NAME_REGEX = Regex(
            "objName\\s*:\\s*[\"']([A-Za-z0-9_./?=&-]+)[\"']"
        )
        private val MENU_V2_BLOCK_REGEX = Regex(
            "<menu_v2[^>]*>(.*?)</menu_v2>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val XML_LEAF_TAG_REGEX = Regex(
            "<([A-Za-z0-9_.-]+)>([^<]+)</\\1>"
        )
        private val XML_OPEN_TAG_REGEX = Regex(
            "<([A-Za-z0-9_.-]+)(?:\\s*/)?\\s*>"
        )
        private val PAGENAME_VALUE_REGEX = Regex("^[a-zA-Z0-9_-]{2,48}$")
        private val NON_MENU_XML_TAGS = setOf(
            "config", "menu", "menu_v2", "main", "sub", "item", "index", "enable", "title",
            "id", "name", "type", "value", "response", "error", "code", "message", "xml",
            "true", "false", "0", "1"
        )
        // HEAD is deliberately absent: `<head>` in HTML markup matched it and stole the token
        // from the real `type: "GET"` next to the path. HiLink scripts use none of HEAD.
        private val METHOD_TOKEN_REGEX = Regex(
            "\\b(GET|POST|PUT|DELETE|PATCH)\\b",
            RegexOption.IGNORE_CASE
        )
        private val REQUEST_TAG_REGEX = Regex(
            "<\\s*/?\\s*([A-Za-z][A-Za-z0-9_.-]*)\\s*/?\\s*>"
        )
        private val XML_ELEMENT_REGEX = Regex("<\\s*([A-Za-z_][A-Za-z0-9_.:-]*)")
        private val JSON_KEY_REGEX = Regex("\"([A-Za-z_][A-Za-z0-9_.-]*)\"\\s*:")
        private val HTML_LITERAL_REGEX = Regex(
            "/html/[A-Za-z0-9_./\\\\-]+\\.(?:html|htm|js)"
        )
        private val QUOTED_RESOURCE_REGEX = Regex(
            "[\"']((?:\\.{0,2}/)?[A-Za-z0-9_%./\\\\-]{1,200}\\.(?:html|htm|js|xml|json|css))[\"']",
            RegexOption.IGNORE_CASE
        )
    }
}
