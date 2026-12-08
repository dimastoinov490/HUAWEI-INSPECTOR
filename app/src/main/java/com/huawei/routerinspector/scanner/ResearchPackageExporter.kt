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

/**
 * Builds the research ZIP: raw WebUI resources, redacted API responses, reports, catalog,
 * network log, skipped resources with reasons, a complete manifest and SHA-256 checksums.
 *
 * Guarantees:
 * - original WebUI bytes are written unchanged; API responses are redacted (secrets removed)
 *   and both the original and the stored SHA-256 are recorded;
 * - nothing is dropped silently: resources that were not stored are listed with their reason;
 * - the manifest lists every entry except itself, and the checksum list is computed once from
 *   the bytes that were actually written;
 * - the finished archive is reopened and checked before [Result.succeeded] is reported.
 */
class ResearchPackageExporter(private val context: Context) {

    data class Input(
        val report: ResearchReport,
        val rawResources: Map<String, CollectedResource> = emptyMap(),
        val networkLog: List<NetworkLogEntry> = emptyList(),
        val deviceInfo: Map<String, String> = emptyMap(),
        val skippedResources: List<SkippedResource> = emptyList()
    )

    data class FileRecord(
        val path: String,
        val storedBytes: Int,
        val storedSha256: String,
        val originalBytes: Int? = null,
        val originalSha256: String? = null,
        val truncated: Boolean = false,
        val source: String? = null,
        val requestPath: String? = null,
        val httpStatus: Int? = null
    )

    data class Result(
        val zipPath: String,
        val fileCount: Int,
        val totalBytes: Long,
        val errors: List<String>,
        val skippedCount: Int = 0,
        val verified: Boolean = false,
        val complete: Boolean = false,
        val incompleteReasons: List<String> = emptyList()
    ) {
        /** True only when the archive exists, reopens, and contains every declared entry. */
        val succeeded: Boolean get() = verified && File(zipPath).exists()
    }

    private data class PendingFile(
        val path: String,
        val bytes: ByteArray,
        val record: FileRecord
    )

    fun export(input: Input): Result {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        val directory = File(root, DIRECTORY_NAME)
        if (!directory.exists()) directory.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
            .format(Date(input.report.finishedAtMillis ?: input.report.startedAtMillis))
        val zipFile = File(directory, "huawei-research-package-$stamp.zip")

        val errors = mutableListOf<String>()
        val pending = LinkedHashMap<String, PendingFile>()

        fun add(path: String, bytes: ByteArray, record: FileRecord, replace: Boolean = false) {
            if (!replace && pending.containsKey(path)) {
                errors.add("Duplicate archive path dropped: $path")
                return
            }
            pending[path] = PendingFile(path, bytes, record)
        }

        // 1. WebUI resources: original bytes, untouched.
        input.rawResources.values
            .filter { !it.path.startsWith("api-responses/") }
            .forEach { resource ->
                val kindDir = webuiKindDir(resource.path)
                val safeName = resource.path.trimStart('/')
                val entryPath = uniquePath(pending.keys, "research-package/webui/$kindDir/$safeName")
                add(
                    entryPath,
                    resource.bytes,
                    FileRecord(
                        path = entryPath,
                        storedBytes = resource.bytes.size,
                        storedSha256 = sha256(resource.bytes),
                        originalBytes = resource.originalBytes,
                        originalSha256 = sha256(resource.bytes),
                        truncated = resource.truncated,
                        source = resource.source,
                        requestPath = resource.requestPath,
                        httpStatus = resource.httpStatus
                    )
                )
            }

        // 2. API responses: redacted once, stored once (previously duplicated into two folders).
        input.rawResources.values
            .filter { it.path.startsWith("api-responses/") }
            .forEach { resource ->
                val fileName = resource.path.removePrefix("api-responses/")
                val section = sectionSlug(sectionForPath(resource.requestPath))
                val redacted = SecretRedactor.redact(String(resource.bytes, Charsets.UTF_8))
                    .toByteArray(Charsets.UTF_8)
                val entryPath = uniquePath(pending.keys, "research-package/api-responses/$section/$fileName")
                add(
                    entryPath,
                    redacted,
                    FileRecord(
                        path = entryPath,
                        storedBytes = redacted.size,
                        storedSha256 = sha256(redacted),
                        originalBytes = resource.originalBytes,
                        originalSha256 = sha256(resource.bytes),
                        truncated = resource.truncated,
                        source = "api",
                        requestPath = resource.requestPath,
                        httpStatus = resource.httpStatus
                    )
                )
            }

        // 3. Generated documents.
        val generated = listOf(
            "research-package/device-info/device.json" to buildDeviceJson(input),
            "research-package/scan-reports/report.json" to SecretRedactor.redact(input.report.toJson()),
            "research-package/scan-reports/report.txt" to SecretRedactor.redact(input.report.toText()),
            "research-package/network-log/network-log.json" to buildNetworkLogJson(input.networkLog),
            "research-package/function-catalog/catalog.json" to buildCatalogJson(input.report),
            "research-package/errors/errors.json" to buildErrorsJson(input.report),
            "research-package/skipped/skipped-resources.json" to buildSkippedJson(input)
        )
        generated.forEach { (path, text) ->
            val bytes = text.toByteArray(Charsets.UTF_8)
            add(path, bytes, record(path, bytes, source = "generated"))
        }

        val skipped = mergedSkipped(input)
        val incompleteReasons = buildIncompleteReasons(input, skipped)

        // 4. Checksums, computed from the exact bytes that will be written.
        val checksumBody = buildString {
            append("# SHA-256 of the stored bytes in this archive\n")
            append("# Generated: ")
            append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            append('\n')
            append("# manifest.json is not listed here; its own hashes are inside manifest.json\n")
            pending.values.forEach { file ->
                append(file.record.storedSha256).append("  ")
                append(file.path.removePrefix("research-package/")).append('\n')
            }
        }
        val checksumPath = "research-package/checksums/sha256.txt"
        val checksumBytes = checksumBody.toByteArray(Charsets.UTF_8)
        add(checksumPath, checksumBytes, record(checksumPath, checksumBytes, source = "generated"))

        // 5. Manifest last: lists every entry except itself (documented in the file).
        val manifestText = buildManifestJson(input, pending.values.map { it.record }, incompleteReasons, skipped.size)
        val manifestPath = "research-package/manifest.json"
        val manifestBytes = manifestText.toByteArray(Charsets.UTF_8)
        // The manifest cannot contain its own hash; it declares that explicitly instead.
        val manifestRecord = record(manifestPath, manifestBytes, source = "generated").copy(
            storedSha256 = "self"
        )
        add(manifestPath, manifestBytes, manifestRecord)

        // 6. Write everything.
        val written = mutableListOf<FileRecord>()
        var totalBytes = 0L
        try {
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                pending.values.forEach { file ->
                    try {
                        zos.putNextEntry(ZipEntry(file.path))
                        zos.write(file.bytes)
                        zos.closeEntry()
                        written.add(file.record)
                        totalBytes += file.bytes.size
                    } catch (t: Throwable) {
                        errors.add("Failed to write ${file.path}: ${t.message ?: t::class.java.simpleName}")
                        runCatching { zos.closeEntry() }
                    }
                }
            }
        } catch (t: Throwable) {
            errors.add("ZIP build failed: ${t.message ?: t::class.java.simpleName}")
        }

        var verified = false
        if (errors.isEmpty() && zipFile.exists()) {
            val verification = verifyArchive(zipFile, pending.values.map { it.path })
            verified = verification == null
            if (verification != null) errors.add(verification)
        } else if (!zipFile.exists()) {
            errors.add("ZIP file was not created: ${zipFile.absolutePath}")
        }

        val complete = errors.isEmpty() && incompleteReasons.isEmpty() && verified
        return Result(
            zipPath = zipFile.absolutePath,
            fileCount = written.size,
            totalBytes = totalBytes,
            errors = errors,
            skippedCount = skipped.size,
            verified = verified,
            complete = complete,
            incompleteReasons = incompleteReasons
        )
    }

    private fun record(path: String, bytes: ByteArray, source: String): FileRecord =
        FileRecord(
            path = path,
            storedBytes = bytes.size,
            storedSha256 = sha256(bytes),
            originalBytes = bytes.size,
            originalSha256 = sha256(bytes),
            source = source
        )

    /** Reopens the finished archive and checks that every declared entry is present with its size. */
    private fun verifyArchive(file: File, expected: List<String>): String? {
        return try {
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence().associateBy { it.name }
                expected.forEach { name ->
                    val entry = entries[name] ?: return "ZIP verification failed: missing $name"
                    if (entry.size >= 0) {
                        val actual = zip.getInputStream(entry).use { it.readBytes().size }
                        if (actual.toLong() != entry.size) {
                            return "ZIP verification failed: $name has $actual bytes, header says ${entry.size}"
                        }
                    }
                }
                if (entries.size != expected.size) {
                    return "ZIP verification failed: ${entries.size} entries, expected ${expected.size}"
                }
                null
            }
        } catch (t: Throwable) {
            "ZIP verification failed: ${t.message ?: t::class.java.simpleName}"
        }
    }

    private fun uniquePath(existing: Set<String>, candidate: String): String {
        if (!existing.contains(candidate)) return candidate
        val dot = candidate.lastIndexOf('.')
        val base = if (dot > candidate.lastIndexOf('/')) candidate.substring(0, dot) else candidate
        val ext = if (dot > candidate.lastIndexOf('/')) candidate.substring(dot) else ""
        var index = 2
        while (existing.contains("$base-$index$ext")) index++
        return "$base-$index$ext"
    }

    private fun mergedSkipped(input: Input): List<SkippedResource> {
        val out = LinkedHashMap<String, SkippedResource>()
        (input.report.skippedResources + input.skippedResources).forEach { skipped ->
            out.putIfAbsent("${skipped.path}|${skipped.reason}", skipped)
        }
        return out.values.toList()
    }

    private fun buildIncompleteReasons(input: Input, skipped: List<SkippedResource>): List<String> {
        val reasons = mutableListOf<String>()
        if (input.report.probeLimitPaths.isNotEmpty()) {
            reasons.add("probe limit reached: ${input.report.probeLimitPaths.size} paths not probed")
        }
        if (input.report.note.contains("Предел документов")) reasons.add("document limit reached")
        if (skipped.isNotEmpty()) reasons.add("${skipped.size} resources not stored (see skipped/skipped-resources.json)")
        val truncated = input.rawResources.values.count { it.truncated }
        if (truncated > 0) reasons.add("$truncated resources stored truncated at the read limit")
        if (input.report.status == ResearchStatus.PAUSED_SESSION) reasons.add("scan paused by an expired session")
        if (input.report.status == ResearchStatus.FAILED) reasons.add("scan failed: ${input.report.note}")
        return reasons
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
            sb.append("  ").append(jsonString(k)).append(": ").append(jsonString(entries[k]))
                .append(if (i == keys.lastIndex) "" else ",").append("\n")
        }
        sb.append("}\n")
        return sb.toString()
    }

    private fun buildNetworkLogJson(log: List<NetworkLogEntry>): String {
        val sb = StringBuilder()
        sb.append("[\n")
        log.forEachIndexed { i, e ->
            sb.append("  {\n")
            sb.append("    \"url\": ").append(jsonString(SecretRedactor.redactUrl(e.url))).append(",\n")
            sb.append("    \"method\": ").append(jsonString(e.method)).append(",\n")
            sb.append("    \"requestTimeMillis\": ").append(e.requestTimeMillis).append(",\n")
            sb.append("    \"httpStatus\": ").append(e.httpStatus ?: "null").append(",\n")
            sb.append("    \"apiErrorCode\": ").append(jsonString(e.apiErrorCode)).append(",\n")
            sb.append("    \"latencyMs\": ").append(e.latencyMs).append(",\n")
            sb.append("    \"requestParamsRedacted\": ").append(jsonString(e.requestParamsRedacted)).append(",\n")
            sb.append("    \"error\": ").append(jsonString(e.error)).append(",\n")
            sb.append("    \"safeHeaders\": ").append(jsonObject(e.safeHeaders)).append(",\n")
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
            sb.append("    \"page\": ").append(jsonString(c.page)).append(",\n")
            sb.append("    \"api\": ").append(jsonString(c.api)).append(",\n")
            sb.append("    \"params\": ").append(jsonStringArray(c.params)).append(",\n")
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

    private fun buildSkippedJson(input: Input): String {
        val skipped = mergedSkipped(input)
        val sb = StringBuilder()
        sb.append("[\n")
        skipped.forEachIndexed { i, s ->
            sb.append("  {\"path\": ").append(jsonString(s.path))
            sb.append(", \"reason\": ").append(jsonString(s.reason))
            sb.append(", \"sizeBytes\": ").append(s.sizeBytes ?: "null").append("}")
            sb.append(if (i == skipped.lastIndex) "" else ",").append("\n")
        }
        sb.append("]\n")
        return sb.toString()
    }

    private fun buildManifestJson(
        input: Input,
        records: List<FileRecord>,
        incompleteReasons: List<String>,
        skippedCount: Int
    ): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"model\": ").append(jsonString(input.deviceInfo["model"] ?: input.report.context["model"])).append(",\n")
        sb.append("  \"firmware\": ").append(jsonString(input.deviceInfo["firmware"] ?: input.report.context["firmware"])).append(",\n")
        sb.append("  \"webUi\": ").append(jsonString(input.deviceInfo["webUiVersion"] ?: input.report.context["webUiVersion"])).append(",\n")
        sb.append("  \"generatedAt\": ").append(jsonString(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))).append(",\n")
        sb.append("  \"scanStatus\": ").append(jsonString(input.report.status.name)).append(",\n")
        sb.append("  \"complete\": ").append(incompleteReasons.isEmpty()).append(",\n")
        sb.append("  \"incompleteReasons\": ").append(jsonStringArray(incompleteReasons)).append(",\n")
        sb.append("  \"resourcesFound\": ").append(input.report.documents.size).append(",\n")
        sb.append("  \"resourcesDownloaded\": ").append(input.rawResources.size).append(",\n")
        sb.append("  \"resourcesStoredInArchive\": ").append(records.count { it.source == "webui" || it.source == "api" }).append(",\n")
        sb.append("  \"resourcesSkipped\": ").append(skippedCount).append(",\n")
        sb.append("  \"endpointsChecked\": ").append(input.report.endpoints.size).append(",\n")
        sb.append("  \"errors\": ").append(input.report.errors.size).append(",\n")
        sb.append("  \"manifestListsItself\": false,\n")
        sb.append("  \"manifestNote\": \"This file cannot contain its own SHA-256; every other entry is listed.\",\n")
        sb.append("  \"files\": [\n")
        records.forEachIndexed { i, e ->
            sb.append("    {\"path\": ").append(jsonString(e.path.removePrefix("research-package/")))
            sb.append(", \"size\": ").append(e.storedBytes)
            sb.append(", \"sha256\": ").append(jsonString(e.storedSha256))
            sb.append(", \"originalSize\": ").append(e.originalBytes ?: e.storedBytes)
            sb.append(", \"originalSha256\": ").append(jsonString(e.originalSha256 ?: e.storedSha256))
            sb.append(", \"truncated\": ").append(e.truncated)
            sb.append(", \"source\": ").append(jsonString(e.source))
            e.requestPath?.let { sb.append(", \"requestPath\": ").append(jsonString(it)) }
            e.httpStatus?.let { sb.append(", \"httpStatus\": ").append(it) }
            sb.append("}")
            sb.append(if (i == records.lastIndex) "" else ",").append("\n")
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    private fun sha256(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun jsonObject(values: Map<String, String>): String =
        values.entries.joinToString(prefix = "{", postfix = "}") { (k, v) ->
            jsonString(k) + ": " + jsonString(v)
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
