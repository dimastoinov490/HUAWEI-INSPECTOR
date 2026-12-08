package com.huawei.routerinspector.scanner

import com.huawei.routerinspector.models.ApiAvailabilityStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ResearchStatus(val labelRu: String) {
    IDLE("Не запускалось"),
    RUNNING("Сканирование…"),
    PAUSED_SESSION("Пауза: сессия истекла"),
    COMPLETED("Завершено"),
    FAILED("Ошибка")
}

/**
 * Catalog status of one discovered function.
 *
 * Deliberately conservative: a WebUI scan can prove that a page or a GET endpoint exists, but it
 * cannot prove that a write operation works. Only the device test (or a later implemented feature)
 * moves an entry to [CONFIRMED_ON_ROUTER], [IMPLEMENTED] or [TESTED].
 */
enum class CatalogStatus(val labelRu: String) {
    FOUND("Обнаружена"),
    API_IDENTIFIED("API найден"),
    CONFIRMED_ON_ROUTER("Проверена на роутере"),
    IMPLEMENTED("Реализована"),
    TESTED("Проверена после реализации"),
    UNSUPPORTED("Не поддерживается"),
    ACCESS_DENIED("Доступ запрещён"),
    UNKNOWN("Не установлено")
}

/** One WebUI document (HTML/JS/XML/JSON) that was read with the app's own authorized session. */
data class ResearchDocument(
    val path: String,
    val kind: String,
    val statusCode: Int?,
    val contentType: String?,
    val sizeBytes: Int,
    val title: String?,
    val linksFound: Int,
    val apiPathsFound: Int,
    /** Response was cut at the read limit or ended before its declared length. */
    val truncated: Boolean = false,
    /** Declared `Content-Length`, when the router sent one. */
    val declaredBytes: Long? = null
)

/**
 * One response body captured during the run and written into the research ZIP.
 *
 * [bytes] are the raw bytes read from the router (UTF-8 encoded body text for now);
 * [originalBytes] is how many bytes the router actually sent before any archive trimming.
 */
data class CollectedResource(
    val path: String,
    val requestPath: String,
    val bytes: ByteArray,
    val originalBytes: Int,
    val truncated: Boolean,
    val httpStatus: Int?,
    val contentType: String?,
    val source: String
)

/** A resource that was seen but deliberately not stored, with the reason for the archive. */
data class SkippedResource(
    val path: String,
    val reason: String,
    val sizeBytes: Long? = null
)

/** A menu/submenu entry found in the WebUI markup, with the page it belongs to. */
data class ResearchMenuItem(
    val page: String,
    val label: String,
    val target: String
)

/**
 * One interactive WebUI control (form, input, select, button).
 *
 * `value` attributes are never stored: they can carry session tokens or the saved password.
 */
data class ResearchUiControl(
    val page: String,
    val kind: String,
    val name: String?,
    val label: String?,
    val options: List<String> = emptyList()
)

/** Functions found in one JavaScript resource of the WebUI. */
data class ResearchJsFile(
    val path: String,
    val functions: List<String>,
    val apiCallsFound: Int
)

/**
 * An API path mentioned in WebUI markup/scripts.
 *
 * `declaredMethod` is what the client code says ("POST", "GET" or "не указан"); it is **not**
 * executed. `requestFields` are the field/tag names the script builds around that call.
 */
data class ResearchApiCall(
    val path: String,
    val declaredIn: String,
    val declaredMethod: String,
    val requestFields: List<String> = emptyList()
)

/**
 * One path discovered in the WebUI (HTML/JS) and then probed with a **read-only GET**.
 * `methods` documents what is proven: only GET was issued by the scanner.
 */
data class ResearchEndpoint(
    val path: String,
    val methods: List<String>,
    val discoveredIn: List<String>,
    val status: ApiAvailabilityStatus,
    val httpCode: Int?,
    val apiErrorCode: String?,
    val format: String?,
    val note: String,
    /** Top-level XML tags / JSON keys seen in the response; values are never stored. */
    val responseFields: List<String> = emptyList(),
    /** Methods declared by the WebUI scripts for this path; never executed by the scanner. */
    val declaredMethods: List<String> = emptyList(),
    /** The response body was cut at the read limit; the stored copy is a fragment. */
    val truncated: Boolean = false
)

/** One row of the function registry the audit is compared against. */
data class ResearchCatalogEntry(
    val id: String,
    val title: String,
    val section: String,
    val page: String?,
    val purpose: String,
    val api: String?,
    val params: List<String>,
    val status: CatalogStatus,
    val note: String
)

data class ResearchProgress(
    val currentPath: String = "",
    val documentsRead: Int = 0,
    val endpointsProbed: Int = 0,
    val queued: Int = 0
)

/** Live state shown by the research screen. */
data class ResearchRunState(
    val running: Boolean = false,
    val progress: ResearchProgress = ResearchProgress(),
    val report: ResearchReport? = null,
    val savedFiles: List<String> = emptyList(),
    val exportedZipPath: String? = null,
    val message: String? = null,
    val requiresLogin: Boolean = false
)

/**
 * Full research report. Deliberately stores **no response bodies, cookies or tokens**: only
 * paths, statuses, error codes and metadata, so the report can be handed over safely.
 */
data class ResearchReport(
    val baseUrl: String,
    val status: ResearchStatus,
    val startedAtMillis: Long,
    val finishedAtMillis: Long? = null,
    val documents: List<ResearchDocument> = emptyList(),
    val endpoints: List<ResearchEndpoint> = emptyList(),
    val skippedPaths: List<String> = emptyList(),
    /** Paths that were never probed because the per-run probe budget was exhausted. */
    val probeLimitPaths: List<String> = emptyList(),
    /** Resources that were seen but not stored, each with its reason. */
    val skippedResources: List<SkippedResource> = emptyList(),
    /** Number of bodies captured in memory for the ZIP archive. */
    val storedResources: Int = 0,
    val errors: List<String> = emptyList(),
    val note: String = "",
    val context: Map<String, String> = emptyMap(),
    val menuItems: List<ResearchMenuItem> = emptyList(),
    val uiControls: List<ResearchUiControl> = emptyList(),
    val jsFiles: List<ResearchJsFile> = emptyList(),
    val declaredApiCalls: List<ResearchApiCall> = emptyList(),
    val catalog: List<ResearchCatalogEntry> = emptyList()
) {
    val availableCount: Int get() = endpoints.count { it.status == ApiAvailabilityStatus.AVAILABLE }

    val confirmedCount: Int
        get() = catalog.count { it.status == CatalogStatus.CONFIRMED_ON_ROUTER }

    fun catalogCount(status: CatalogStatus): Int = catalog.count { it.status == status }

    fun toJson(): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"report\": \"Huawei Router Inspector — полное исследование WebUI\",\n")
        sb.append("  \"schemaVersion\": 2,\n")
        sb.append("  \"generatedAt\": ").append(jsonString(timestamp(finishedAtMillis ?: startedAtMillis))).append(",\n")
        sb.append("  \"generatedAtMillis\": ").append(finishedAtMillis ?: startedAtMillis).append(",\n")
        sb.append("  \"router\": {\n")
        sb.append("    \"baseUrl\": ").append(jsonString(baseUrl)).append(",\n")
        sb.append("    \"status\": ").append(jsonString(status.name)).append(",\n")
        sb.append("    \"statusLabel\": ").append(jsonString(status.labelRu)).append(",\n")
        sb.append("    \"note\": ").append(jsonString(note)).append("\n")
        sb.append("  },\n")
        sb.append("  \"session\": {\n")
        sb.append("    \"interrupted\": ").append(status == ResearchStatus.PAUSED_SESSION).append(",\n")
        context.forEach { (key, value) ->
            sb.append("    ").append(jsonString(key)).append(": ").append(jsonString(value)).append(",\n")
        }
        if (sb.endsWith(",\n")) sb.setLength(sb.length - 2)
        sb.append("\n  },\n")
        sb.append("  \"statistics\": {\n")
        sb.append("    \"documents\": ").append(documents.size).append(",\n")
        sb.append("    \"pages\": ").append(documents.count { it.kind == "HTML" }).append(",\n")
        sb.append("    \"javascriptFiles\": ").append(jsFiles.size).append(",\n")
        sb.append("    \"menuItems\": ").append(menuItems.size).append(",\n")
        sb.append("    \"uiControls\": ").append(uiControls.size).append(",\n")
        sb.append("    \"endpoints\": ").append(endpoints.size).append(",\n")
        sb.append("    \"availableEndpoints\": ").append(availableCount).append(",\n")
        sb.append("    \"declaredApiCalls\": ").append(declaredApiCalls.size).append(",\n")
        sb.append("    \"catalogEntries\": ").append(catalog.size).append(",\n")
        sb.append("    \"confirmedOnRouter\": ").append(confirmedCount).append(",\n")
        sb.append("    \"skippedPaths\": ").append(skippedPaths.size).append(",\n")
        sb.append("    \"probeLimitPaths\": ").append(probeLimitPaths.size).append(",\n")
        sb.append("    \"storedResources\": ").append(storedResources).append(",\n")
        sb.append("    \"skippedResources\": ").append(skippedResources.size).append(",\n")
        sb.append("    \"errors\": ").append(errors.size).append("\n")
        sb.append("  },\n")

        sb.append("  \"catalogSummary\": {")
        sb.append(CatalogStatus.values().joinToString(", ") { status2 ->
            jsonString(status2.name) + ": " + catalogCount(status2)
        })
        sb.append("},\n")

        appendArray(sb, "documents", documents.size) { index, _ ->
            val doc = documents[index]
            sb.append("    {")
            sb.append("\"path\": ").append(jsonString(doc.path)).append(", ")
            sb.append("\"kind\": ").append(jsonString(doc.kind)).append(", ")
            sb.append("\"httpCode\": ").append(doc.statusCode ?: "null").append(", ")
            sb.append("\"contentType\": ").append(jsonString(doc.contentType)).append(", ")
            sb.append("\"sizeBytes\": ").append(doc.sizeBytes).append(", ")
            sb.append("\"declaredBytes\": ").append(doc.declaredBytes ?: "null").append(", ")
            sb.append("\"truncated\": ").append(doc.truncated).append(", ")
            sb.append("\"title\": ").append(jsonString(doc.title)).append(", ")
            sb.append("\"linksFound\": ").append(doc.linksFound).append(", ")
            sb.append("\"apiPathsFound\": ").append(doc.apiPathsFound)
            sb.append("}")
        }

        appendArray(sb, "menuItems", menuItems.size) { index, _ ->
            val item = menuItems[index]
            sb.append("    {")
            sb.append("\"page\": ").append(jsonString(item.page)).append(", ")
            sb.append("\"label\": ").append(jsonString(item.label)).append(", ")
            sb.append("\"target\": ").append(jsonString(item.target))
            sb.append("}")
        }

        appendArray(sb, "uiControls", uiControls.size) { index, _ ->
            val control = uiControls[index]
            sb.append("    {")
            sb.append("\"page\": ").append(jsonString(control.page)).append(", ")
            sb.append("\"kind\": ").append(jsonString(control.kind)).append(", ")
            sb.append("\"name\": ").append(jsonString(control.name)).append(", ")
            sb.append("\"label\": ").append(jsonString(control.label)).append(", ")
            sb.append("\"options\": ").append(jsonStringArray(control.options))
            sb.append("}")
        }

        appendArray(sb, "jsFiles", jsFiles.size) { index, _ ->
            val file = jsFiles[index]
            sb.append("    {")
            sb.append("\"path\": ").append(jsonString(file.path)).append(", ")
            sb.append("\"functions\": ").append(jsonStringArray(file.functions)).append(", ")
            sb.append("\"apiCallsFound\": ").append(file.apiCallsFound)
            sb.append("}")
        }

        appendArray(sb, "endpoints", endpoints.size) { index, _ ->
            val ep = endpoints[index]
            sb.append("    {")
            sb.append("\"path\": ").append(jsonString(ep.path)).append(", ")
            sb.append("\"methods\": ").append(jsonStringArray(ep.methods)).append(", ")
            sb.append("\"declaredMethods\": ").append(jsonStringArray(ep.declaredMethods)).append(", ")
            sb.append("\"discoveredIn\": ").append(jsonStringArray(ep.discoveredIn)).append(", ")
            sb.append("\"status\": ").append(jsonString(ep.status.name)).append(", ")
            sb.append("\"statusLabel\": ").append(jsonString(ep.status.labelRu)).append(", ")
            sb.append("\"httpCode\": ").append(ep.httpCode ?: "null").append(", ")
            sb.append("\"apiErrorCode\": ").append(jsonString(ep.apiErrorCode)).append(", ")
            sb.append("\"format\": ").append(jsonString(ep.format)).append(", ")
            sb.append("\"responseFields\": ").append(jsonStringArray(ep.responseFields)).append(", ")
            sb.append("\"note\": ").append(jsonString(ep.note))
            sb.append("}")
        }

        appendArray(sb, "declaredApiCalls", declaredApiCalls.size) { index, _ ->
            val call = declaredApiCalls[index]
            sb.append("    {")
            sb.append("\"path\": ").append(jsonString(call.path)).append(", ")
            sb.append("\"declaredIn\": ").append(jsonString(call.declaredIn)).append(", ")
            sb.append("\"declaredMethod\": ").append(jsonString(call.declaredMethod)).append(", ")
            sb.append("\"requestFields\": ").append(jsonStringArray(call.requestFields))
            sb.append("}")
        }

        appendArray(sb, "catalog", catalog.size) { index, _ ->
            val entry = catalog[index]
            sb.append("    {")
            sb.append("\"id\": ").append(jsonString(entry.id)).append(", ")
            sb.append("\"title\": ").append(jsonString(entry.title)).append(", ")
            sb.append("\"section\": ").append(jsonString(entry.section)).append(", ")
            sb.append("\"page\": ").append(jsonString(entry.page)).append(", ")
            sb.append("\"purpose\": ").append(jsonString(entry.purpose)).append(", ")
            sb.append("\"api\": ").append(jsonString(entry.api)).append(", ")
            sb.append("\"params\": ").append(jsonStringArray(entry.params)).append(", ")
            sb.append("\"status\": ").append(jsonString(entry.status.name)).append(", ")
            sb.append("\"statusLabel\": ").append(jsonString(entry.status.labelRu)).append(", ")
            sb.append("\"note\": ").append(jsonString(entry.note))
            sb.append("}")
        }

        appendArray(sb, "skippedResources", skippedResources.size) { index, _ ->
            val skipped = skippedResources[index]
            sb.append("    {")
            sb.append("\"path\": ").append(jsonString(skipped.path)).append(", ")
            sb.append("\"reason\": ").append(jsonString(skipped.reason)).append(", ")
            sb.append("\"sizeBytes\": ").append(skipped.sizeBytes ?: "null")
            sb.append("}")
        }

        sb.append("  \"skippedPaths\": ").append(jsonStringArray(skippedPaths)).append(",\n")
        sb.append("  \"probeLimitPaths\": ").append(jsonStringArray(probeLimitPaths)).append(",\n")
        sb.append("  \"errors\": ").append(jsonStringArray(errors)).append(",\n")
        sb.append("  \"safety\": {\n")
        sb.append("    \"readOnly\": true,\n")
        sb.append("    \"methodsIssued\": [\"GET\"],\n")
        sb.append("    \"blockedOperations\": [\"reboot\", \"reset\", \"factory\", \"firmware upgrade\", \"restore\", \"backup\", \"logout\", \"plmn-list\"],\n")
        sb.append("    \"bodiesInReport\": false,\n")
        sb.append("    \"bodiesInZipArchive\": true,\n")
        sb.append("    \"cookiesStored\": false\n")
        sb.append("  }\n")
        sb.append("}\n")
        return sb.toString()
    }

    private fun appendArray(
        sb: StringBuilder,
        name: String,
        size: Int,
        row: (Int, Int) -> Unit
    ) {
        sb.append("  ").append(jsonString(name)).append(": [\n")
        for (index in 0 until size) {
            row(index, size)
            sb.append(if (index == size - 1) "\n" else ",\n")
        }
        sb.append("  ],\n")
    }

    fun toText(): String = buildString {
        appendLine("Huawei Router Inspector — полное исследование WebUI")
        appendLine("=".repeat(56))
        appendLine("Время: ${timestamp(finishedAtMillis ?: startedAtMillis)}")
        appendLine("Роутер: $baseUrl")
        appendLine("Статус: ${status.labelRu}")
        if (note.isNotBlank()) appendLine("Примечание: $note")
        if (context.isNotEmpty()) {
            appendLine()
            appendLine("[Контекст]")
            context.forEach { (key, value) -> appendLine("$key: $value") }
        }
        appendLine()
        appendLine("[Статистика]")
        appendLine("Документов прочитано: ${documents.size}")
        appendLine("  из них страниц HTML: ${documents.count { it.kind == "HTML" }}")
        appendLine("  из них JavaScript: ${jsFiles.size}")
        appendLine("Пунктов меню найдено: ${menuItems.size}")
        appendLine("Элементов управления найдено: ${uiControls.size}")
        appendLine("Путей найдено/опрошено: ${endpoints.size}")
        appendLine("Доступно (GET 2xx): $availableCount")
        appendLine("API, объявленных в JS: ${declaredApiCalls.size}")
        appendLine("Записей в каталоге функций: ${catalog.size}")
        appendLine("Пропущено намеренно: ${skippedPaths.size}")
        appendLine("Не опрошено из-за лимита: ${probeLimitPaths.size}")
        appendLine("Сохранено тел в ZIP-архив: $storedResources")
        appendLine("Пропущено тел (с причинами): ${skippedResources.size}")
        appendLine("Ошибок: ${errors.size}")
        appendLine()
        appendLine("[Каталог функций по статусам]")
        CatalogStatus.values().forEach { status2 ->
            val count = catalogCount(status2)
            if (count > 0) appendLine("${status2.labelRu} (${status2.name}): $count")
        }
        appendLine()
        appendLine("[Документы WebUI]")
        if (documents.isEmpty()) {
            appendLine("— документы не прочитаны")
        } else {
            documents.forEach { doc ->
                val title = doc.title?.takeIf { it.isNotBlank() }?.let { " — \"$it\"" } ?: ""
                appendLine("${doc.path} [${doc.kind}] HTTP ${doc.statusCode ?: "—"} · ${doc.sizeBytes} Б · ссылок: ${doc.linksFound}, API: ${doc.apiPathsFound}$title")
            }
        }
        appendLine()
        appendLine("[Пункты меню и подменю]")
        if (menuItems.isEmpty()) {
            appendLine("— пункты меню не найдены")
        } else {
            menuItems.forEach { item ->
                appendLine("${item.page} → \"${item.label}\" → ${item.target}")
            }
        }
        appendLine()
        appendLine("[Элементы управления WebUI]")
        if (uiControls.isEmpty()) {
            appendLine("— формы и элементы управления не найдены")
        } else {
            uiControls.forEach { control ->
                appendLine(
                    "${control.page} · ${control.kind}" +
                        (control.name?.let { " · name=$it" } ?: "") +
                        (control.label?.let { " · \"$it\"" } ?: "") +
                        (if (control.options.isNotEmpty()) " · варианты: ${control.options.joinToString(", ")}" else "")
                )
            }
        }
        appendLine()
        appendLine("[JavaScript: функции]")
        if (jsFiles.isEmpty()) {
            appendLine("— скрипты не читались")
        } else {
            jsFiles.forEach { file ->
                appendLine("${file.path} — функций: ${file.functions.size}, вызовов API: ${file.apiCallsFound}")
                if (file.functions.isNotEmpty()) {
                    appendLine("  " + file.functions.joinToString(", "))
                }
            }
        }
        appendLine()
        appendLine("[Найденные пути и API (только GET)]")
        if (endpoints.isEmpty()) {
            appendLine("— пути не найдены")
        } else {
            endpoints.forEach { ep ->
                appendLine(
                    "${ep.path} — ${ep.status.labelRu}" +
                        (ep.httpCode?.let { " (HTTP $it)" } ?: "") +
                        (ep.apiErrorCode?.let { " (код $it)" } ?: "") +
                        " · ${ep.note}"
                )
                if (ep.declaredMethods.isNotEmpty()) {
                    appendLine("  объявлено в JS: ${ep.declaredMethods.joinToString(", ")} (не выполнялось)")
                }
                if (ep.responseFields.isNotEmpty()) {
                    appendLine("  поля ответа: ${ep.responseFields.joinToString(", ")}")
                }
            }
        }
        appendLine()
        appendLine("[API, объявленные в WebUI-скриптах]")
        if (declaredApiCalls.isEmpty()) {
            appendLine("— не найдены")
        } else {
            declaredApiCalls.forEach { call ->
                appendLine(
                    "${call.path} · ${call.declaredMethod} · из ${call.declaredIn}" +
                        (if (call.requestFields.isNotEmpty()) " · поля запроса: ${call.requestFields.joinToString(", ")}" else "")
                )
            }
        }
        appendLine()
        appendLine("[Каталог функций]")
        if (catalog.isEmpty()) {
            appendLine("— каталог пуст")
        } else {
            catalog.forEach { entry ->
                appendLine("${entry.id}. ${entry.title} — ${entry.status.labelRu} (${entry.status.name})")
                appendLine("   раздел: ${entry.section}" + (entry.page?.let { " · страница: $it" } ?: ""))
                appendLine("   назначение: ${entry.purpose}")
                entry.api?.let { appendLine("   API: $it") }
                if (entry.params.isNotEmpty()) appendLine("   параметры: ${entry.params.joinToString(", ")}")
                appendLine("   примечание: ${entry.note}")
            }
        }
        if (skippedPaths.isNotEmpty()) {
            appendLine()
            appendLine("[Намеренно не опрашивалось]")
            skippedPaths.forEach { appendLine("$it — потенциально опасная операция, GET не выполнялся") }
        }
        if (probeLimitPaths.isNotEmpty()) {
            appendLine()
            appendLine("[Не опрошено из-за лимита]")
            probeLimitPaths.forEach { appendLine("$it — исчерпан лимит опроса, GET не выполнялся") }
        }
        if (skippedResources.isNotEmpty()) {
            appendLine()
            appendLine("[Пропущенные ресурсы и причины]")
            skippedResources.forEach { skipped ->
                appendLine(skipped.path + " — " + skipped.reason +
                    (skipped.sizeBytes?.let { " ($it Б)" } ?: ""))
            }
        }
        if (errors.isNotEmpty()) {
            appendLine()
            appendLine("[Ошибки]")
            errors.forEach { appendLine("- $it") }
        }
        appendLine()
        appendLine("Безопасность: сканер выполняет только GET-запросы в авторизованной сессии приложения.")
        appendLine("Тела ответов, Cookie и CSRF-токены в отчёт не включаются.")
    }

    private fun timestamp(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(millis))

    private fun jsonStringArray(values: List<String>): String =
        values.joinToString(prefix = "[", postfix = "]") { jsonString(it) }

    private fun jsonString(value: String?): String {
        if (value == null) return "null"
        val sb = StringBuilder("\"")
        value.forEach { ch ->
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch < ' ') sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
            }
        }
        return sb.append('"').toString()
    }
}
