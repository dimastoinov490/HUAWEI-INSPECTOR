package com.huawei.routerinspector.scanner

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Research archive writer. Source data is retained except for authentication material. */
class ResearchPackageExporter(private val context: Context) {
    data class Input(
        val report: ResearchReport,
        val rawResources: Map<String, ByteArray> = emptyMap(),
        val networkLog: List<NetworkLogEntry> = emptyList(),
        val deviceInfo: Map<String, String> = emptyMap()
    )
    data class Result(val zipPath: String, val fileCount: Int, val totalBytes: Long, val errors: List<String>) {
        val success: Boolean get() = zipPath.isNotEmpty() && errors.isEmpty()
    }
    private data class Payload(val path: String, val bytes: ByteArray, val source: String)
    private data class Record(val path: String, val size: Long, val sha256: String)

    fun export(input: Input): Result {
        val errors = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        val payloads = linkedMapOf<String, Payload>()
        fun add(path: String, source: String, text: String) {
            val normalized = normalizePath(path)
            if (normalized == null) { skipped += "$source: unsafe archive path"; return }
            if (payloads.containsKey(normalized)) { skipped += "$source: duplicate archive path"; return }
            payloads[normalized] = Payload(normalized, AuthMaterialFilter.redactAuthentication(text).toByteArray(Charsets.UTF_8), source)
        }
        input.rawResources.forEach { (source, bytes) ->
            val path = normalizePath(source)
            if (path == null) { skipped += "$source: unsafe resource path"; return@forEach }
            val target = if (path.startsWith("api-responses/")) "research-package/$path" else
                "research-package/webui/${webuiKindDir(path)}/$path"
            val safeTarget = normalizePath(target)
            if (safeTarget == null) { skipped += "$source: unsafe archive path"; return@forEach }
            // Preserve bytes exactly for decoding/encoding round-trips of valid UTF-8 text resources.
            val content = try { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString() } catch (_: Exception) {
                skipped += "$source: resource is not valid UTF-8 text"; return@forEach
            }
            add(safeTarget, source, content)
            if (path.startsWith("api-responses/")) {
                val name = path.removePrefix("api-responses/")
                add("research-package/${sectionForPath(name)}/$name", source, content)
            }
        }
        add("research-package/device-info/device.json", "device-info", buildDeviceJson(input))
        add("research-package/scan-reports/report.json", "report-json", input.report.toJson())
        add("research-package/scan-reports/report.txt", "report-text", input.report.toText())
        add("research-package/network-log/network-log.json", "network-log", buildNetworkLogJson(input.networkLog))
        add("research-package/function-catalog/catalog.json", "function-catalog", buildCatalogJson(input.report))
        add("research-package/errors/errors.json", "errors", buildErrorsJson(input.report))

        val content = mutableListOf<Payload>()
        var used = 0L
        payloads.values.forEach { p -> when {
            p.bytes.size > MAX_RESOURCE_BYTES -> skipped += "${p.source}: exceeds per-resource limit ($MAX_RESOURCE_BYTES bytes)"
            used + p.bytes.size > MAX_PACKAGE_BYTES -> skipped += "${p.source}: exceeds package limit ($MAX_PACKAGE_BYTES bytes)"
            else -> { content += p; used += p.bytes.size }
        } }
        val sourceCount = input.rawResources.size
        val contentRecords = content.map { Record(it.path, it.bytes.size.toLong(), sha256(it.bytes)) }
        val manifestBytes = AuthMaterialFilter.redactAuthentication(buildManifest(input, sourceCount, contentRecords, skipped)).toByteArray(Charsets.UTF_8)
        if (manifestBytes.size > MAX_RESOURCE_BYTES || used + manifestBytes.size > MAX_PACKAGE_BYTES)
            return Result("", 0, 0, errors + "Manifest cannot fit within package limits" + skipped)
        val manifestPayload = Payload(MANIFEST_PATH, manifestBytes, "manifest")
        val checksumRecords = contentRecords + Record(MANIFEST_PATH, manifestBytes.size.toLong(), sha256(manifestBytes))
        val checksumBytes = checksumRecords.joinToString("\n") { "${it.sha256}  ${it.path.removePrefix("research-package/")}" }.plus("\n").toByteArray(Charsets.UTF_8)
        if (checksumBytes.size > MAX_RESOURCE_BYTES || used + manifestBytes.size + checksumBytes.size > MAX_PACKAGE_BYTES)
            return Result("", 0, 0, errors + "Checksums cannot fit within package limits" + skipped)
        val checksumPayload = Payload(CHECKSUM_PATH, checksumBytes, "checksums")

        val directory = File(context.getExternalFilesDir(null) ?: context.filesDir, DIRECTORY_NAME)
        if (!directory.exists() && !directory.mkdirs()) return Result("", 0, 0, errors + "Cannot create export directory" + skipped)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date(input.report.finishedAtMillis ?: input.report.startedAtMillis))
        var destination: File
        var suffix = 0
        do { destination = File(directory, "huawei-research-package-$stamp${if (suffix == 0) "" else "-$suffix"}.zip"); suffix++ } while (destination.exists())
        if (!destination.createNewFile()) return Result("", 0, 0, errors + "Cannot reserve a unique output archive" + skipped)
        val records = mutableListOf<Record>()
        try {
            ZipOutputStream(FileOutputStream(destination)).use { zip ->
                (content + manifestPayload + checksumPayload).forEach { p ->
                    zip.putNextEntry(ZipEntry(p.path)); zip.write(p.bytes); zip.closeEntry()
                    records += Record(p.path, p.bytes.size.toLong(), sha256(p.bytes))
                }
            }
            ZipFile(destination).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                check(names.size == records.size && names.toSet().size == names.size) { "ZIP entry list mismatch" }
                records.forEach { expected ->
                    val entry = zip.getEntry(expected.path) ?: error("Missing ZIP entry ${expected.path}")
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    check(bytes.size.toLong() == expected.size && sha256(bytes) == expected.sha256) { "ZIP verification failed for ${expected.path}" }
                }
            }
            return Result(destination.absolutePath, records.size, records.sumOf { it.size }, errors + skipped)
        } catch (t: Throwable) {
            destination.delete()
            return Result("", 0, 0, errors + "ZIP creation/verification failed: ${t.message ?: t.javaClass.simpleName}" + skipped)
        }
    }

    private fun normalizePath(path: String): String? {
        if (path.isBlank() || path.startsWith('/') || path.startsWith('\\') || Regex("^[A-Za-z]:").containsMatchIn(path)) return null
        val parts = path.replace('\\', '/').split('/')
        if (parts.any { it.isBlank() || it == "." || it == ".." || it.contains('\u0000') }) return null
        return parts.joinToString("/")
    }
    private fun webuiKindDir(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "html"; "js" -> "js"; "css" -> "css"; "xml" -> "xml"; "json" -> "json"; else -> "other"
    }
    private fun sectionForPath(path: String): String {
        val p = path.lowercase()
        return when { "sms" in p -> "sms"; "wlan" in p || "wifi" in p -> "wifi"; "traffic" in p || "monitoring" in p -> "traffic"; "device" in p || "information" in p -> "device"; "system" in p || "user" in p -> "system"; "net" in p || "dialup" in p || "plmn" in p -> "network"; else -> "other" }
    }
    private fun buildDeviceJson(input: Input) = jsonObject(input.deviceInfo + input.report.context.filterKeys { it in DEVICE_KEYS })
    private fun buildNetworkLogJson(log: List<NetworkLogEntry>) = log.joinToString(prefix = "[\n", postfix = "\n]\n", separator = ",\n") { e ->
        val safeHeaders = e.safeHeaders.mapValues { (name, value) ->
            if (name.equals("cookie", true) || name.equals("set-cookie", true) || name.contains("authorization", true) || name.contains("csrf", true) || name.contains("session", true)) "[AUTH_REDACTED]" else value
        }
        "{\"url\":${json(e.url)},\"method\":${json(e.method)},\"requestTimeMillis\":${e.requestTimeMillis}," +
            "\"safeHeaders\":${jsonObject(safeHeaders)},\"requestParamsRedacted\":${json(e.requestParamsRedacted)}," +
            "\"httpStatus\":${e.httpStatus ?: "null"},\"apiErrorCode\":${json(e.apiErrorCode)},\"latencyMs\":${e.latencyMs}," +
            "\"error\":${json(e.error)},\"responseSnippetRedacted\":${json(e.responseSnippetRedacted)}}"
    }
    private fun buildCatalogJson(report: ResearchReport) = report.catalog.joinToString(prefix = "[\n", postfix = "\n]\n", separator = ",\n") { c ->
        "{\"id\":${json(c.id)},\"title\":${json(c.title)},\"section\":${json(c.section)},\"api\":${json(c.api)},\"status\":${json(c.status.name)},\"note\":${json(c.note)}}"
    }
    private fun buildErrorsJson(report: ResearchReport) = report.errors.joinToString(prefix = "[\n", postfix = "\n]\n", separator = ",\n") { json(it) }
    private fun buildManifest(input: Input, sourceCount: Int, records: List<Record>, skipped: List<String>): String {
        val reasons = skipped + input.report.probeLimitPaths.map { "probe limit: $it" } + input.report.skippedPaths.map { "intentionally not probed: $it" }
        val complete = reasons.isEmpty()
        return "{\"model\":${json(input.deviceInfo["model"] ?: input.report.context["model"])}," +
            "\"firmware\":${json(input.deviceInfo["firmware"] ?: input.report.context["firmware"])}," +
            "\"webUi\":${json(input.deviceInfo["webUiVersion"] ?: input.report.context["webUiVersion"])}," +
            "\"resourcesFound\":${input.report.documents.size},\"resourcesProvided\":$sourceCount,\"resourcesDownloaded\":$sourceCount," +
            "\"endpointsChecked\":${input.report.endpoints.size},\"complete\":$complete," +
            "\"files\":[${records.joinToString(",") { "{\"path\":${json(it.path.removePrefix("research-package/"))},\"size\":${it.size},\"sha256\":${json(it.sha256)}}" }}]," +
            "\"skipped\":[${skipped.joinToString(",") { json(it) }}]," +
            "\"incompleteReasons\":[${reasons.distinct().joinToString(",") { json(it) }}]}"
    }
    private fun jsonObject(values: Map<String, String>) = values.toSortedMap().entries.joinToString(prefix = "{", postfix = "}") { "${json(it.key)}:${json(it.value)}" }
    private fun json(value: String?): String {
        if (value == null) return "null"
        val safe = AuthMaterialFilter.redactAuthentication(value)
        return buildString { append('"'); safe.forEach { c -> when (c) { '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t"); else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c) } }; append('"') }
    }
    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        private const val DIRECTORY_NAME = "research-reports"
        private const val MAX_RESOURCE_BYTES = 2L * 1024 * 1024
        private const val MAX_PACKAGE_BYTES = 64L * 1024 * 1024
        private const val MANIFEST_PATH = "research-package/manifest.json"
        private const val CHECKSUM_PATH = "research-package/checksums/sha256.txt"
        private val DEVICE_KEYS = setOf("model", "manufacturer", "firmware", "webUiVersion", "baseUrl", "targetHost")
    }
}
