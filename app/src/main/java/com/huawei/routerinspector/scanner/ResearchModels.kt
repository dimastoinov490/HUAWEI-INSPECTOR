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

/** One WebUI document (HTML/JS/XML/JSON) that was read with the app's own authorized session. */
data class ResearchDocument(
    val path: String,
    val kind: String,
    val statusCode: Int?,
    val contentType: String?,
    val sizeBytes: Int,
    val title: String?,
    val linksFound: Int,
    val apiPathsFound: Int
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
    val errors: List<String> = emptyList(),
    val note: String = "",
    val context: Map<String, String> = emptyMap()
) {
    val availableCount: Int get() = endpoints.count { it.status == ApiAvailabilityStatus.AVAILABLE }

    fun toJson(): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"report\": \"Huawei Router Inspector — полное исследование WebUI\",\n")
        sb.append("  \"schemaVersion\": 1,\n")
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
        sb.append("    \"endpoints\": ").append(endpoints.size).append(",\n")
        sb.append("    \"availableEndpoints\": ").append(availableCount).append(",\n")
        sb.append("    \"skippedPaths\": ").append(skippedPaths.size).append(",\n")
        sb.append("    \"errors\": ").append(errors.size).append("\n")
        sb.append("  },\n")

        sb.append("  \"documents\": [\n")
        documents.forEachIndexed { index, doc ->
            sb.append("    {")
            sb.append("\"path\": ").append(jsonString(doc.path)).append(", ")
            sb.append("\"kind\": ").append(jsonString(doc.kind)).append(", ")
            sb.append("\"httpCode\": ").append(doc.statusCode ?: "null").append(", ")
            sb.append("\"contentType\": ").append(jsonString(doc.contentType)).append(", ")
            sb.append("\"sizeBytes\": ").append(doc.sizeBytes).append(", ")
            sb.append("\"title\": ").append(jsonString(doc.title)).append(", ")
            sb.append("\"linksFound\": ").append(doc.linksFound).append(", ")
            sb.append("\"apiPathsFound\": ").append(doc.apiPathsFound)
            sb.append("}").append(if (index == documents.lastIndex) "\n" else ",\n")
        }
        sb.append("  ],\n")

        sb.append("  \"endpoints\": [\n")
        endpoints.forEachIndexed { index, ep ->
            sb.append("    {")
            sb.append("\"path\": ").append(jsonString(ep.path)).append(", ")
            sb.append("\"methods\": ").append(jsonStringArray(ep.methods)).append(", ")
            sb.append("\"discoveredIn\": ").append(jsonStringArray(ep.discoveredIn)).append(", ")
            sb.append("\"status\": ").append(jsonString(ep.status.name)).append(", ")
            sb.append("\"statusLabel\": ").append(jsonString(ep.status.labelRu)).append(", ")
            sb.append("\"httpCode\": ").append(ep.httpCode ?: "null").append(", ")
            sb.append("\"apiErrorCode\": ").append(jsonString(ep.apiErrorCode)).append(", ")
            sb.append("\"format\": ").append(jsonString(ep.format)).append(", ")
            sb.append("\"note\": ").append(jsonString(ep.note))
            sb.append("}").append(if (index == endpoints.lastIndex) "\n" else ",\n")
        }
        sb.append("  ],\n")

        sb.append("  \"skippedPaths\": ").append(jsonStringArray(skippedPaths)).append(",\n")
        sb.append("  \"errors\": ").append(jsonStringArray(errors)).append(",\n")
        sb.append("  \"safety\": {\n")
        sb.append("    \"readOnly\": true,\n")
        sb.append("    \"methodsIssued\": [\"GET\"],\n")
        sb.append("    \"blockedOperations\": [\"reboot\", \"reset\", \"factory\", \"firmware upgrade\", \"restore\", \"backup\", \"logout\", \"plmn-list\"]\n")
        sb.append("  }\n")
        sb.append("}\n")
        return sb.toString()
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
        appendLine("Путей найдено/опрошено: ${endpoints.size}")
        appendLine("Доступно (GET 2xx): $availableCount")
        appendLine("Пропущено намеренно: ${skippedPaths.size}")
        appendLine("Ошибок: ${errors.size}")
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
            }
        }
        if (skippedPaths.isNotEmpty()) {
            appendLine()
            appendLine("[Намеренно не опрашивалось]")
            skippedPaths.forEach { appendLine("$it — потенциально опасная операция, GET не выполнялся") }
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
