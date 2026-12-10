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

/**
 * Research archive writer.
 *
 * Redaction policy (inherited from the restore line): authentication material is removed, while
 * technical data (IMEI/IMSI/ICCID, MAC, phone numbers, SMS content, firmware, sizes) is preserved,
 * because the archive exists to research the device.
 *
 * Honesty policy (inherited from the catalog line): nothing disappears silently — every resource
 * that was seen but not stored is listed with its reason, partially read bodies are flagged as
 * truncated, the manifest and checksums are computed from the exact bytes that were written, and
 * the finished archive is reopened and hash-verified before [Result.succeeded] is reported.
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
        val originalBytes: Int?,
        val originalSha256: String?,
        val truncated: Boolean,
        val source: String?,
        val requestPath: String?,
        val httpStatus: Int?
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
        /** True only when the archive exists, reopens, and matches every declared hash. */
        val succeeded: Boolean get() = verified && zipPath.isNotEmpty() && File(zipPath).exists()

        /** Kept for callers written against the previous result type. */
        val success: Boolean get() = succeeded
    }

    private data class Stored(
        val bytes: ByteArray,
        val record: FileRecord,
        val sourceKey: String? = null
    )

    private data class Record(val path: String, val size: Long, val sha256: String)

    private data class Metadata(val manifest: ByteArray, val checksums: ByteArray, val totalBytes: Long)

    fun export(input: Input): Result {
        val errors = mutableListOf<String>()
        val skipped = linkedMapOf<String, SkippedResource>()

        fun skip(path: String, reason: String, size: Long? = null) {
            skipped.putIfAbsent("$path|$reason", SkippedResource(path = path, reason = reason, sizeBytes = size))
        }

        input.skippedResources.forEach { resource ->
            skipped.putIfAbsent("${resource.path}|${resource.reason}", resource)
        }

        val pending = linkedMapOf<String, Stored>()

        fun add(path: String, bytes: ByteArray, record: FileRecord, sourceKey: String? = null): Boolean {
            val normalized = normalizePath(path)
            if (normalized == null) {
                skip(path, "unsafe archive path")
                return false
            }
            if (pending.containsKey(normalized)) {
                skip(normalized, "duplicate archive path")
                return false
            }
            pending[normalized] = Stored(bytes, record.copy(path = normalized), sourceKey)
            return true
        }

        // 1. Captured bodies: one entry per resource. Authentication material is removed; the
        //    original size and hash stay in the manifest so the stored copy can be compared.
        input.rawResources.toSortedMap().forEach { (key, resource) ->
            val name = key.trimStart('/')
            // The source key itself must be a safe relative path: an absolute or `..` key is a bug
            // in the caller and is reported instead of being silently rewritten into the archive.
            if (normalizePath(key) == null) {
                skip(key, "unsafe source path")
                return@forEach
            }
            val entryPath = if (key.startsWith("api-responses/")) {
                val apiName = key.removePrefix("api-responses/")
                "research-package/api-responses/${sectionForPath(apiName)}/$apiName"
            } else {
                "research-package/webui/${webuiKindDir(key)}/$name"
            }
            val text = decodeUtf8(resource.bytes)
            if (text == null) {
                skip(key, "resource is not valid UTF-8 text", resource.bytes.size.toLong())
                return@forEach
            }
            val stored = AuthMaterialFilter.redactAuthentication(text).toByteArray(Charsets.UTF_8)
            add(
                entryPath,
                stored,
                FileRecord(
                    path = entryPath,
                    storedBytes = stored.size,
                    storedSha256 = sha256(stored),
                    originalBytes = resource.originalBytes,
                    originalSha256 = sha256(resource.bytes),
                    truncated = resource.truncated,
                    source = resource.source,
                    requestPath = resource.requestPath,
                    httpStatus = resource.httpStatus
                ),
                sourceKey = key
            )
        }

        // 2. Generated documents.
        val generated = listOf(
            "research-package/device-info/device.json" to buildDeviceJson(input),
            "research-package/scan-reports/report.json" to input.report.toJson(),
            "research-package/scan-reports/report.txt" to input.report.toText(),
            "research-package/network-log/network-log.json" to buildNetworkLogJson(input.networkLog),
            "research-package/function-catalog/catalog.json" to buildCatalogJson(input.report),
            "research-package/errors/errors.json" to buildErrorsJson(input.report)
        )
        generated.forEach { (path, text) ->
            // Every generated document goes through the same redaction pass: `json()` alone cannot
            // catch a "key": "value" pair, because it edits the key and the value separately.
            val bytes = AuthMaterialFilter.redactAuthentication(text).toByteArray(Charsets.UTF_8)
            add(path, bytes, generatedRecord(path, bytes))
        }

        // 3. Per-entry limits.
        val content = mutableListOf<String>()
        var contentBytes = 0L
        pending.keys.toList().forEach { key ->
            val stored = pending.getValue(key)
            if (stored.bytes.size.toLong() > MAX_RESOURCE_BYTES) {
                pending.remove(key)
                skip(key, "exceeds per-resource limit ($MAX_RESOURCE_BYTES bytes)", stored.bytes.size.toLong())
            } else {
                content.add(key)
                contentBytes += stored.bytes.size
            }
        }

        // 4. Package budget. The skipped list is rebuilt on every round, so the file inside the
        //    archive always describes the archive that was actually written.
        var skippedEntry = Stored(ByteArray(0), generatedRecord(SKIPPED_PATH, ByteArray(0)))
        var entryRecords: List<FileRecord> = emptyList()
        var metadata = Metadata(ByteArray(0), ByteArray(0), 0L)
        var incompleteReasons: List<String> = emptyList()
        while (true) {
            val skippedBytes = buildSkippedJson(skipped.values.toList()).toByteArray(Charsets.UTF_8)
            val skippedRecord = generatedRecord(SKIPPED_PATH, skippedBytes)
            skippedEntry = Stored(skippedBytes, skippedRecord)
            entryRecords = content.map { pending.getValue(it).record } + skippedRecord
            val includedSources = content.mapNotNull { pending.getValue(it).sourceKey }.toSet()
            incompleteReasons = buildIncompleteReasons(input, skipped.values.toList(), includedSources)
            metadata = makeMetadata(
                input, entryRecords, contentBytes + skippedBytes.size,
                skipped.values.toList(), content, pending, incompleteReasons
            )
            if (metadata.totalBytes <= MAX_PACKAGE_BYTES &&
                metadata.manifest.size.toLong() <= MAX_RESOURCE_BYTES &&
                metadata.checksums.size.toLong() <= MAX_RESOURCE_BYTES
            ) {
                break
            }
            val removed = content.removeLastOrNull()
                ?: return Result("", 0, 0, errors + "Manifest/checksum cannot fit within package limits")
            val stored = pending.getValue(removed)
            contentBytes -= stored.bytes.size
            skip(removed, "omitted to keep the package within $MAX_PACKAGE_BYTES bytes", stored.bytes.size.toLong())
        }

        // 5. Output file: never overwrite an earlier archive.
        val directory = File(context.getExternalFilesDir(null) ?: context.filesDir, DIRECTORY_NAME)
        if (!directory.exists() && !directory.mkdirs()) {
            return Result("", 0, 0, errors + "Cannot create export directory")
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US)
            .format(Date(input.report.finishedAtMillis ?: input.report.startedAtMillis))
        var destination: File
        var suffix = 0
        do {
            destination = File(directory, "huawei-research-package-$stamp${if (suffix == 0) "" else "-$suffix"}.zip")
            suffix++
        } while (destination.exists())

        val toWrite = content.map { pending.getValue(it) } + skippedEntry +
            Stored(metadata.manifest, generatedRecord(MANIFEST_PATH, metadata.manifest)) +
            Stored(metadata.checksums, generatedRecord(CHECKSUM_PATH, metadata.checksums))

        val writtenRecords = mutableListOf<Record>()
        var totalBytes = 0L
        try {
            ZipOutputStream(FileOutputStream(destination)).use { zip ->
                toWrite.forEach { entry ->
                    zip.putNextEntry(ZipEntry(entry.record.path))
                    zip.write(entry.bytes)
                    zip.closeEntry()
                    writtenRecords += Record(entry.record.path, entry.bytes.size.toLong(), sha256(entry.bytes))
                    totalBytes += entry.bytes.size
                }
            }
        } catch (t: Throwable) {
            destination.delete()
            return Result(
                "", 0, 0,
                errors + "ZIP creation failed: ${t.message ?: t.javaClass.simpleName}",
                skipped.size, incompleteReasons = incompleteReasons
            )
        }

        // 6. Reopen and hash-verify every entry before the archive is reported as usable.
        val verification = verifyArchive(destination, writtenRecords)
        if (verification != null) {
            destination.delete()
            return Result(
                "", 0, 0,
                errors + verification,
                skipped.size, verified = false, incompleteReasons = incompleteReasons
            )
        }

        val complete = incompleteReasons.isEmpty() && errors.isEmpty()
        return Result(
            zipPath = destination.absolutePath,
            fileCount = writtenRecords.size,
            totalBytes = totalBytes,
            errors = errors,
            skippedCount = skipped.size,
            verified = true,
            complete = complete,
            incompleteReasons = incompleteReasons
        )
    }

    private fun generatedRecord(path: String, bytes: ByteArray): FileRecord =
        FileRecord(
            path = path,
            storedBytes = bytes.size,
            storedSha256 = sha256(bytes),
            originalBytes = bytes.size,
            originalSha256 = sha256(bytes),
            truncated = false,
            source = "generated",
            requestPath = null,
            httpStatus = null
        )

    /** Reopens the archive and checks entry list, sizes and hashes against what was declared. */
    private fun verifyArchive(file: File, expected: List<Record>): String? {
        return try {
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
                if (entries.size != expected.size) {
                    return "ZIP verification failed: ${entries.size} entries, expected ${expected.size}"
                }
                val names = entries.map { it.name }
                if (names.toSet().size != names.size) {
                    return "ZIP verification failed: duplicate entry names"
                }
                expected.forEach { record ->
                    val entry = zip.getEntry(record.path)
                        ?: return "ZIP verification failed: missing ${record.path}"
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    if (bytes.size.toLong() != record.size) {
                        return "ZIP verification failed: ${record.path} has ${bytes.size} bytes, declared ${record.size}"
                    }
                    if (sha256(bytes) != record.sha256) {
                        return "ZIP verification failed: ${record.path} hash mismatch"
                    }
                }
                null
            }
        } catch (t: Throwable) {
            "ZIP verification failed: ${t.message ?: t::class.java.simpleName}"
        }
    }

    private fun makeMetadata(
        input: Input,
        entryRecords: List<FileRecord>,
        contentBytes: Long,
        skipped: List<SkippedResource>,
        content: List<String>,
        pending: Map<String, Stored>,
        reasonsOverride: List<String>? = null
    ): Metadata {
        val records = entryRecords.map { Record(it.path, it.storedBytes.toLong(), it.storedSha256) }
        val includedSources = content.mapNotNull { pending[it]?.sourceKey }.toSet()
        val reasons = reasonsOverride ?: buildIncompleteReasons(input, skipped, includedSources)
        val complete = reasons.isEmpty()
        var total = contentBytes
        var manifest = ByteArray(0)
        var checksums = ByteArray(0)
        repeat(8) {
            val files = entryRecords.joinToString(",") { entry ->
                "{\"path\":${json(entry.path.removePrefix("research-package/"))}," +
                    "\"size\":${entry.storedBytes},\"sha256\":${json(entry.storedSha256)}," +
                    "\"originalSize\":${entry.originalBytes ?: entry.storedBytes}," +
                    "\"originalSha256\":${json(entry.originalSha256 ?: entry.storedSha256)}," +
                    "\"truncated\":${entry.truncated}," +
                    "\"source\":${json(entry.source)}" +
                    (entry.requestPath?.let { ",\"requestPath\":${json(it)}" } ?: "") +
                    (entry.httpStatus?.let { ",\"httpStatus\":$it" } ?: "") + "}"
            }
            val reasonsJson = reasons.joinToString(",") { json(it) }
            val skippedJson = skipped.map { "${it.path}: ${it.reason}" }.distinct().joinToString(",") { json(it) }
            val manifestText = "{\"resourcesFound\":${input.report.documents.size}," +
                "\"resourcesProvided\":${input.rawResources.size}," +
                "\"resourcesDownloaded\":${input.rawResources.size}," +
                "\"sourceResourcesIncluded\":${includedSources.size}," +
                "\"sourceResourcesMissing\":${input.rawResources.size - includedSources.size}," +
                "\"resourcesStoredInArchive\":${records.count { it.path.startsWith("research-package/webui/") || it.path.startsWith("research-package/api-responses/") }}," +
                "\"resourcesSkipped\":${skipped.size}," +
                "\"truncatedResources\":${input.rawResources.values.count { it.truncated }}," +
                "\"scanStatus\":${json(input.report.status.name)}," +
                "\"archiveEntryCount\":${records.size + 2}," +
                "\"archiveUncompressedBytes\":$total," +
                "\"endpointsChecked\":${input.report.endpoints.size}," +
                "\"reportErrorCount\":${input.report.errors.size}," +
                "\"complete\":$complete," +
                "\"files\":[$files]," +
                "\"manifestListsItself\":false," +
                "\"metadataNotSelfListed\":[\"manifest.json\",\"checksums/sha256.txt\"]," +
                "\"skippedResources\":[$skippedJson]," +
                "\"incompleteReasons\":[$reasonsJson]}"
            manifest = AuthMaterialFilter.redactAuthentication(manifestText).toByteArray(Charsets.UTF_8)
            val checksumRecords = records + Record(MANIFEST_PATH, manifest.size.toLong(), sha256(manifest))
            checksums = checksumRecords.joinToString("\n") {
                "${it.sha256}  ${it.path.removePrefix("research-package/")}"
            }.plus("\n").toByteArray(Charsets.UTF_8)
            val calculated = contentBytes + manifest.size + checksums.size
            if (calculated == total) return Metadata(manifest, checksums, calculated)
            total = calculated
        }
        return Metadata(manifest, checksums, total)
    }

    private fun buildIncompleteReasons(
        input: Input,
        skipped: List<SkippedResource>,
        includedSources: Set<String>
    ): List<String> {
        val reasons = mutableListOf<String>()
        val missingSources = input.rawResources.size - includedSources.size
        if (missingSources > 0) reasons.add("$missingSources source resources not stored in the archive")
        if (skipped.isNotEmpty()) {
            reasons.add("${skipped.size} resources not stored (see skipped/skipped-resources.json)")
        }
        val truncated = input.rawResources.values.count { it.truncated }
        if (truncated > 0) reasons.add("$truncated resources stored truncated at the read limit")
        if (input.report.probeLimitPaths.isNotEmpty()) {
            reasons.add("${input.report.probeLimitPaths.size} paths not probed because the probe limit was reached")
        }
        if (input.report.note.contains("Предел документов", ignoreCase = true)) {
            reasons.add("document limit reached")
        }
        if (input.report.errors.isNotEmpty()) reasons.add("${input.report.errors.size} scan errors recorded")
        when (input.report.status) {
            ResearchStatus.PAUSED_SESSION -> reasons.add("scan paused by an expired session")
            ResearchStatus.FAILED -> reasons.add("scan failed: ${input.report.note}")
            else -> Unit
        }
        return reasons.distinct()
    }

    private fun decodeUtf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: Exception) {
        null
    }

    private fun normalizePath(path: String): String? {
        if (path.isBlank() || path.startsWith('/') || path.startsWith('\\') ||
            Regex("^[A-Za-z]:").containsMatchIn(path) || path.contains('%')
        ) {
            return null
        }
        val parts = path.replace('\\', '/').split('/')
        if (parts.any { it.isBlank() || it == "." || it == ".." || it.contains('\u0000') }) return null
        return parts.joinToString("/")
    }

    private fun webuiKindDir(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "html"
        "js" -> "js"
        "css" -> "css"
        "xml" -> "xml"
        "json" -> "json"
        else -> "other"
    }

    private fun sectionForPath(path: String): String {
        val p = path.lowercase()
        return when {
            "sms" in p -> "sms"
            "wlan" in p || "wifi" in p -> "wifi"
            "traffic" in p || "monitoring" in p -> "traffic"
            "device" in p || "information" in p -> "device"
            "system" in p || "user" in p || "webserver" in p -> "system"
            "net" in p || "dialup" in p || "plmn" in p -> "network"
            else -> "other"
        }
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

    private fun buildErrorsJson(report: ResearchReport) =
        report.errors.joinToString(prefix = "[\n", postfix = "\n]\n", separator = ",\n") { json(it) }

    private fun buildSkippedJson(skipped: List<SkippedResource>): String {
        val sb = StringBuilder()
        sb.append("[\n")
        skipped.forEachIndexed { i, s ->
            sb.append("  {\"path\": ").append(json(s.path))
            sb.append(", \"reason\": ").append(json(s.reason))
            sb.append(", \"sizeBytes\": ").append(s.sizeBytes ?: "null").append("}")
            sb.append(if (i == skipped.lastIndex) "" else ",").append("\n")
        }
        sb.append("]\n")
        return sb.toString()
    }

    private fun jsonStringArray(values: List<String>) = values.joinToString(prefix = "[", postfix = "]") { json(it) }

    private fun jsonObject(values: Map<String, String>) =
        values.toSortedMap().entries.joinToString(prefix = "{", postfix = "}") { "${json(it.key)}:${json(it.value)}" }

    private fun json(value: String?): String {
        if (value == null) return "null"
        val safe = AuthMaterialFilter.redactAuthentication(value)
        return buildString {
            append('"')
            safe.forEach { c ->
                when (c) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
                }
            }
            append('"')
        }
    }

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        private const val DIRECTORY_NAME = "research-reports"
        private const val MAX_RESOURCE_BYTES = 2L * 1024 * 1024
        private const val MAX_PACKAGE_BYTES = 64L * 1024 * 1024
        private const val MANIFEST_PATH = "research-package/manifest.json"
        private const val SKIPPED_PATH = "research-package/skipped/skipped-resources.json"
        private const val CHECKSUM_PATH = "research-package/checksums/sha256.txt"
        private val DEVICE_KEYS = setOf("model", "manufacturer", "firmware", "webUiVersion", "baseUrl", "targetHost")
    }
}
