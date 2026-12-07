package com.huawei.routerinspector.scanner

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Research archive writer. Source documents are preserved except for authentication material. */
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
    private data class Payload(val path: String, val bytes: ByteArray, val source: String, val rawSource: String? = null)
    private data class Record(val path: String, val size: Long, val sha256: String)

    fun export(input: Input): Result {
        val errors = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        val payloads = linkedMapOf<String, Payload>()
        fun add(path: String, source: String, text: String, rawSource: String? = null) {
            val normalized = normalizePath(path)
            if (normalized == null) { skipped += "$source: unsafe archive path"; return }
            if (payloads.containsKey(normalized)) { skipped += "$source: duplicate archive path"; return }
            payloads[normalized] = Payload(normalized, AuthMaterialFilter.redactAuthentication(text).toByteArray(Charsets.UTF_8), source, rawSource)
        }
        input.rawResources.forEach { (source, bytes) ->
            val path = normalizePath(source)
            if (path == null) { skipped += "$source: unsafe resource path"; return@forEach }
            val content = try {
                Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: Exception) {
                skipped += "$source: resource is not valid UTF-8 text"; return@forEach
            }
            val target = if (path.startsWith("api-responses/")) "research-package/$path"
                else "research-package/webui/${webuiKindDir(path)}/$path"
            add(target, source, content, source)
            if (path.startsWith("api-responses/")) {
                val name = path.removePrefix("api-responses/")
                add("research-package/${sectionForPath(name)}/$name", source, content, source)
            }
        }
        add("research-package/device-info/device.json", "device-info", buildDeviceJson(input))
        add("research-package/scan-reports/report.json", "report-json", input.report.toJson())
        add("research-package/scan-reports/report.txt", "report-text", input.report.toText())
        add("research-package/network-log/network-log.json", "network-log", buildNetworkLogJson(input.networkLog))
        add("research-package/function-catalog/catalog.json", "function-catalog", buildCatalogJson(input.report))
        add("research-package/errors/errors.json", "errors", buildErrorsJson(input.report))

        val content = mutableListOf<Payload>()
        var contentBytes = 0L
        payloads.values.forEach { p ->
            when {
                p.bytes.size.toLong() > MAX_RESOURCE_BYTES -> skipped += "${p.source}: exceeds per-resource limit ($MAX_RESOURCE_BYTES bytes)"
                else -> { content += p; contentBytes += p.bytes.size }
            }
        }

        var metadata: Metadata
        while (true) {
            val contentRecords = content.map { Record(it.path, it.bytes.size.toLong(), sha256(it.bytes)) }
            val includedSources = content.mapNotNull { it.rawSource }.toSet()
            metadata = makeMetadata(input, contentRecords, includedSources, skipped, contentBytes)
            if (metadata.totalBytes <= MAX_PACKAGE_BYTES && metadata.manifest.size.toLong() <= MAX_RESOURCE_BYTES &&
                metadata.checksums.size.toLong() <= MAX_RESOURCE_BYTES) break
            val removed = content.removeLastOrNull()
                ?: return Result("", 0, 0, errors + "Manifest/checksum cannot fit within package limits" + skipped)
            contentBytes -= removed.bytes.size
            removed.rawSource?.let { source ->
                if (content.none { it.rawSource == source }) skipped += "$source: omitted to keep package within $MAX_PACKAGE_BYTES bytes"
            } ?: run { skipped += "${removed.source}: omitted to keep package within $MAX_PACKAGE_BYTES bytes" }
        }

        val directory = File(context.getExternalFilesDir(null) ?: context.filesDir, DIRECTORY_NAME)
        if (!directory.exists() && !directory.mkdirs()) return Result("", 0, 0, errors + "Cannot create export directory" + skipped)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US)
            .format(Date(input.report.finishedAtMillis ?: input.report.startedAtMillis))
        var destination: File
        var suffix = 0
        do {
            destination = File(directory, "huawei-research-package-$stamp${if (suffix == 0) "" else "-$suffix"}.zip")
            suffix++
        } while (destination.exists())
        if (!destination.createNewFile()) return Result("", 0, 0, errors + "Cannot reserve a unique output archive" + skipped)

        val payloadsToWrite = content + Payload(MANIFEST_PATH, metadata.manifest, "manifest") +
            Payload(CHECKSUM_PATH, metadata.checksums, "checksums")
        val records = mutableListOf<Record>()
        try {
            ZipOutputStream(FileOutputStream(destination)).use { zip ->
                payloadsToWrite.forEach { p ->
                    zip.putNextEntry(ZipEntry(p.path))
                    zip.write(p.bytes)
                    zip.closeEntry()
                    records += Record(p.path, p.bytes.size.toLong(), sha256(p.bytes))
                }
            }
            ZipFile(destination).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                check(names.size == records.size && names.toSet().size == names.size) { "ZIP entry list mismatch" }
                records.forEach { expected ->
                    val entry = zip.getEntry(expected.path) ?: error("Missing ZIP entry ${expected.path}")
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    check(bytes.size.toLong() == expected.size && sha256(bytes) == expected.sha256) {
                        "ZIP verification failed for ${expected.path}"
                    }
                }
            }
            return Result(destination.absolutePath, records.size, records.sumOf { it.size }, errors + skipped)
        } catch (t: Throwable) {
            destination.delete()
            return Result("", 0, 0, errors + "ZIP creation/verification failed: ${t.message ?: t.javaClass.simpleName}" + skipped)
        }
    }

    private data class Metadata(val manifest: ByteArray, val checksums: ByteArray, val totalBytes: Long)
    private fun makeMetadata(input: Input, records: List<Record>, includedSources: Set<String>, skipped: List<String>, contentBytes: Long): Metadata {
        val reasons = (skipped + input.report.errors +
            input.report.probeLimitPaths.map { "probe limit: $it" } +
            input.report.skippedPaths.map { "intentionally not requested: $it" } +
            listOfNotNull(input.report.note.takeIf { it.contains("предел", ignoreCase = true) }))
            .distinct()
        val complete = reasons.isEmpty() && includedSources.size == input.rawResources.size
        var total = contentBytes
        var manifest = ByteArray(0)
        var checksums = ByteArray(0)
        repeat(8) {
            val files = records.joinToString(",") {
                "{\"path\":${json(it.path.removePrefix("research-package/"))},\"size\":${it.size},\"sha256\":${json(it.sha256)}}"
            }
            val reasonsJson = reasons.joinToString(",") { json(it) }
            val skippedJson = skipped.distinct().joinToString(",") { json(it) }
            val includedCount = includedSources.size
            val manifestText = "{\"resourcesFound\":${input.report.documents.size}," +
                "\"resourcesProvided\":${input.rawResources.size},\"sourceResourcesIncluded\":$includedCount," +
                "\"sourceResourcesMissing\":${input.rawResources.size - includedCount}," +
                "\"archiveEntryCount\":${records.size + 2},\"archiveUncompressedBytes\":$total," +
                "\"reportErrorCount\":${input.report.errors.size},\"complete\":$complete,\"files\":[$files]," +
                "\"metadataNotSelfListed\":[\"manifest.json\",\"checksums/sha256.txt\"]," +
                "\"skippedResources\":[$skippedJson],\"incompleteReasons\":[$reasonsJson]}"
            manifest = AuthMaterialFilter.redactAuthentication(manifestText).toByteArray(Charsets.UTF_8)
            val checksumRecords = records + Record(MANIFEST_PATH, manifest.size.toLong(), sha256(manifest))
            checksums = checksumRecords.joinToString("\n") {
                "${it.sha256}  ${it.path.removePrefix("research-package/")}"
            }.plus("\n").toByteArray(Charsets.UTF_8)
            val calculated = contentBytes + manifest.size + checksums.size
            if (calculated == total) return Metadata(manifest, checksums, calculated)
            total = calculated
        }
        val calculated = contentBytes + manifest.size + checksums.size
        return Metadata(manifest, checksums, calculated)
    }

    private fun normalizePath(path: String): String? {
        if (path.isBlank() || path.startsWith('/') || path.startsWith('\\') ||
            Regex("^[A-Za-z]:").containsMatchIn(path) || path.contains('%')) return null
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
        val headers = e.safeHeaders.mapValues { (name, value) -> AuthMaterialFilter.redactHeader(name, value) }
        "{\"url\":${json(e.url)},\"method\":${json(e.method)},\"requestTimeMillis\":${e.requestTimeMillis}," +
            "\"safeHeaders\":${jsonObject(headers)},\"requestParamsRedacted\":${json(e.requestParamsRedacted)}," +
            "\"httpStatus\":${e.httpStatus ?: "null"},\"apiErrorCode\":${json(e.apiErrorCode)},\"latencyMs\":${e.latencyMs}," +
            "\"error\":${json(e.error)},\"responseSnippetRedacted\":${json(e.responseSnippetRedacted)}}"
    }
    private fun buildCatalogJson(report: ResearchReport) = report.catalog.joinToString(prefix = "[\n", postfix = "\n]\n", separator = ",\n") { c ->
        "{\"id\":${json(c.id)},\"title\":${json(c.title)},\"section\":${json(c.section)},\"page\":${json(c.page)}," +
            "\"purpose\":${json(c.purpose)},\"api\":${json(c.api)},\"params\":${jsonStringArray(c.params)}," +
            "\"status\":${json(c.status.name)},\"note\":${json(c.note)}}"
    }
    private fun buildErrorsJson(report: ResearchReport) = report.errors.joinToString(prefix = "[\n", postfix = "\n]\n", separator = ",\n") { json(it) }
    private fun jsonStringArray(values: List<String>) = values.joinToString(prefix = "[", postfix = "]") { json(it) }
    private fun jsonObject(values: Map<String, String>) = values.toSortedMap().entries.joinToString(prefix = "{", postfix = "}") { "${json(it.key)}:${json(it.value)}" }
    private fun json(value: String?): String {
        if (value == null) return "null"
        val safe = AuthMaterialFilter.redactAuthentication(value)
        return buildString {
            append('"')
            safe.forEach { c -> when (c) {
                '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            } }
            append('"')
        }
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
