package com.huawei.routerinspector.scanner

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ResearchPackageExporter(private val context: Context) {

    data class Input(
        val report: ResearchReport,
        val rawResources: Map<String, ByteArray> = emptyMap(),
        val networkLog: List<NetworkLogEntry> = emptyList(),
        val deviceInfo: Map<String, String> = emptyMap()
    )

    data class Result(
        val zipPath: String,
        val fileCount: Int,
        val totalBytes: Long,
        val errors: List<String>
    )

    fun export(input: Input): Result {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        val directory = File(root, DIRECTORY_NAME)
        if (!directory.exists()) directory.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
            .format(Date(input.report.finishedAtMillis ?: input.report.startedAtMillis))
        val zipFile = File(directory, "huawei-research-package-$stamp.zip")

        val errors = mutableListOf<String>()
        val entries = mutableListOf<EntryRecord>()
        var totalBytes = 0L

        try {
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                input.rawResources.forEach { (path, bytes) ->
                    if (path.startsWith("api-responses/")) return@forEach
                    val kindDir = webuiKindDir(path)
                    val safeName = path.trimStart('/')
                    val entryPath = "research-package/webui/$kindDir/$safeName"
                    writeEntry(zos, entryPath, bytes, entries, errors)
                    totalBytes += bytes.size
                }

                val apiKeys = input.rawResources.keys.filter { it.startsWith("api-responses/") }
                apiKeys.forEach { key ->
                    val bytes = input.rawResources[key] ?: return@forEach
                    val redacted = SecretRedactor.redact(String(bytes, Charsets.UTF_8)).toByteArray(Charsets.UTF_8)
                    val fileName = key.removePrefix("api-responses/")
                    val section = sectionSlug(sectionForPath("/" + fileName.replace('_', '/')))
                    writeEntry(zos, "research-package/api-responses/$fileName", redacted, entries, errors)
                    writeEntry(zos, "research-package/$section/$fileName", redacted, entries, errors)
                    totalBytes += redacted.size
                }

                val deviceJson = buildDeviceJson(input)
                writeTextEntry(zos, "research-package/device-info/device.json", deviceJson, entries, errors)
                totalBytes += deviceJson.toByteArray(Charsets.UTF_8).size

                val reportJson = SecretRedactor.redact(input.report.toJson())
                val reportTxt = SecretRedactor.redact(input.report.toText())
                writeTextEntry(zos, "research-package/scan-reports/report.json", reportJson, entries, errors)
                writeTextEntry(zos, "research-package/scan-reports/report.txt", reportTxt, entries, errors)

                val networkLogJson = buildNetworkLogJson(input.networkLog)
                writeTextEntry(zos, "research-package/network-log/network-log.json", networkLogJson, entries, errors)

                val catalogJson = buildCatalogJson(input.report)
                writeTextEntry(zos, "research-package/function-catalog/catalog.json", catalogJson, entries, errors)

                val errorsJson = buildErrorsJson(input.report)
                writeTextEntry(zos, "research-package/errors/errors.json", errorsJson, entries, errors)

                val manifestJson = buildManifestJson(input, entries)
                writeTextEntry(zos, "research-package/manifest.json", manifestJson, entries, errors)

                val checksums = entries.joinToString("\n") { "${it.sha256}  ${it.path.removePrefix("research-package/")}" } + "\n"
                writeTextEntry(zos, "research-package/checksums/sha256.txt", checksums, entries, errors)
            }
        } catch (t: Throwable) {
            errors.add("ZIP build failed: ${t.message ?: t::class.java.simpleName}")
        }

        return Result(
            zipPath = zipFile.absolutePath,
            fileCount = entries.size,
            totalBytes = totalBytes,
            errors = errors
        )
    }

    private data class EntryRecord(val path: String, val sha256: String, val size: Long)

    private fun writeEntry(
        zos: ZipOutputStream,
        path: String,
        bytes: ByteArray,
        entries: MutableList<EntryRecord>,
        errors: MutableList<String>
    ) {
        try {
            zos.putNextEntry(ZipEntry(path))
            zos.write(bytes)
            zos.closeEntry()
            entries.add(EntryRecord(path, sha256(bytes), bytes.size.toLong()))
        } catch (t: Throwable) {
            errors.add("Failed to write $path: ${t.message}")
        }
    }

    private fun writeTextEntry(
        zos: ZipOutputStream,
        path: String,
        text: String,
        entries: MutableList<EntryRecord>,
        errors: MutableList<String>
    ) {
        writeEntry(zos, path, text.toByteArray(Charsets.UTF_8), entries, errors)
    }

    private fun webuiKindDir(path: String): String {
        val lower = path.lowercase()
        return when {
            lower.endsWith(".html") || lower.endsWith(".htm") -> "html"
            lower.endsWith(".js") -> "js"
            lower.endsWith(".css") -> "css"
            lower.endsWith(".xml") -> "xml"
            lower.endsWith(".json") -> "json"
            else -> "other"
        }
    }

    private fun sectionForPath(path: String): String {
        val lower = path.lowercase()
        return when {
            lower.contains("sms") -> "SMS"
            lower.contains("wlan") || lower.contains("wifi") -> "Wi-Fi"
            lower.contains("traffic") || lower.contains("monitoring") -> "Трафик"
            lower.contains("device") || lower.contains("information") -> "Устройство"
            lower.contains("system") || lower.contains("user") || lower.contains("webserver") -> "Система"
            lower.contains("net") || lower.contains("dialup") || lower.contains("plmn") || lower.contains("network") -> "Сеть"
            else -> "Прочее"
        }
    }

    private fun sectionSlug(section: String): String {
        return when (section) {
            "Сеть" -> "network"
            "Wi-Fi" -> "wifi"
            "SMS" -> "sms"
            "Трафик" -> "traffic"
            "Устройство" -> "device"
            "Система" -> "system"
            else -> "other"
        }
    }

    private fun buildDeviceJson(input: Input): String {
        val sb = StringBuilder()
        sb.append("{\n")
        val entries = input.deviceInfo.toMutableMap()
        input.report.context.forEach { (k, v) ->
            if (k in setOf("model", "manufacturer", "firmware", "webUiVersion", "baseUrl", "targetHost")) {
                entries[k] = v
            }
        }
        val keys = entries.keys.sorted()
        keys.forEachIndexed { i, k ->
            sb.append("  ").append(jsonString(k)).append(": ").append(jsonString(entries[k])).append(if (i == keys.lastIndex) "" else ",").append("\n")
        }
        sb.append("}\n")
        return sb.toString()
    }

    private fun buildNetworkLogJson(log: List<NetworkLogEntry>): String {
        val sb = StringBuilder()
        sb.append("[\n")
        log.forEachIndexed { i, e ->
            sb.append("  {\n")
            sb.append("    \"url\": ").append(jsonString(e.url)).append(",\n")
            sb.append("    \"method\": ").append(jsonString(e.method)).append(",\n")
            sb.append("    \"requestTimeMillis\": ").append(e.requestTimeMillis).append(",\n")
            sb.append("    \"httpStatus\": ").append(e.httpStatus ?: "null").append(",\n")
            sb.append("    \"apiErrorCode\": ").append(jsonString(e.apiErrorCode)).append(",\n")
            sb.append("    \"latencyMs\": ").append(e.latencyMs).append(",\n")
            sb.append("    \"error\": ").append(jsonString(e.error)).append(",\n")
            sb.append("    \"responseSnippetRedacted\": ").append(jsonString(e.responseSnippetRedacted)).append("\n")
            sb.append("  }").append(if (i == log.lastIndex) "" else ",").append("\n")
        }
        sb.append("]\n")
        return sb.toString()
    }

    private fun buildCatalogJson(report: ResearchReport): String {
        val sb = StringBuilder()
        sb.append("[\n")
        report.catalog.forEachIndexed { i, c ->
            sb.append("  {\n")
            sb.append("    \"id\": ").append(jsonString(c.id)).append(",\n")
            sb.append("    \"title\": ").append(jsonString(c.title)).append(",\n")
            sb.append("    \"section\": ").append(jsonString(c.section)).append(",\n")
            sb.append("    \"api\": ").append(jsonString(c.api)).append(",\n")
            sb.append("    \"status\": ").append(jsonString(c.status.name)).append(",\n")
            sb.append("    \"note\": ").append(jsonString(c.note)).append("\n")
            sb.append("  }").append(if (i == report.catalog.lastIndex) "" else ",").append("\n")
        }
        sb.append("]\n")
        return sb.toString()
    }

    private fun buildErrorsJson(report: ResearchReport): String {
        val sb = StringBuilder()
        sb.append("[\n")
        report.errors.forEachIndexed { i, e ->
            sb.append("  ").append(jsonString(e)).append(if (i == report.errors.lastIndex) "" else ",").append("\n")
        }
        sb.append("]\n")
        return sb.toString()
    }

    private fun buildManifestJson(input: Input, entries: List<EntryRecord>): String {
        val incomplete = mutableListOf<String>()
        if (input.report.probeLimitPaths.isNotEmpty()) incomplete.add("probe limit reached: ${input.report.probeLimitPaths.size} paths not probed")
        if (input.report.note.contains("Предел документов")) incomplete.add("document limit reached")
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"model\": ").append(jsonString(input.deviceInfo["model"] ?: input.report.context["model"])).append(",\n")
        sb.append("  \"firmware\": ").append(jsonString(input.deviceInfo["firmware"] ?: input.report.context["firmware"])).append(",\n")
        sb.append("  \"webUi\": ").append(jsonString(input.deviceInfo["webUiVersion"] ?: input.report.context["webUiVersion"])).append(",\n")
        sb.append("  \"generatedAt\": ").append(jsonString(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))).append(",\n")
        sb.append("  \"resourcesFound\": ").append(input.report.documents.size).append(",\n")
        sb.append("  \"resourcesDownloaded\": ").append(input.rawResources.size).append(",\n")
        sb.append("  \"endpointsChecked\": ").append(input.report.endpoints.size).append(",\n")
        sb.append("  \"errors\": ").append(input.report.errors.size).append(",\n")
        sb.append("  \"files\": [\n")
        entries.forEachIndexed { i, e ->
            sb.append("    {\"path\": ").append(jsonString(e.path.removePrefix("research-package/")))
            sb.append(", \"size\": ").append(e.size)
            sb.append(", \"sha256\": ").append(jsonString(e.sha256)).append("}")
            sb.append(if (i == entries.lastIndex) "" else ",").append("\n")
        }
        sb.append("  ],\n")
        sb.append("  \"incomplete\": ").append(jsonStringArray(incomplete)).append("\n")
        sb.append("}\n")
        return sb.toString()
    }

    private fun sha256(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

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

    private fun jsonStringArray(values: List<String>): String =
        values.joinToString(prefix = "[", postfix = "]") { jsonString(it) }

    companion object {
        private const val DIRECTORY_NAME = "research-reports"
    }
}
