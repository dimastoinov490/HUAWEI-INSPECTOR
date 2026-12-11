package com.huawei.routerinspector

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.huawei.routerinspector.scanner.CollectedResource
import com.huawei.routerinspector.scanner.NetworkLogEntry
import com.huawei.routerinspector.scanner.ResearchPackageExporter
import com.huawei.routerinspector.scanner.ResearchReport
import com.huawei.routerinspector.scanner.ResearchStatus
import com.huawei.routerinspector.scanner.SkippedResource
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResearchPackageExporterTest {

    private fun collected(
        key: String,
        body: String,
        truncated: Boolean = false,
        originalBytes: Int = body.toByteArray(Charsets.UTF_8).size,
        requestPath: String = "/" + key.removePrefix("api-responses/")
    ) = CollectedResource(
        path = key,
        requestPath = requestPath,
        bytes = body.toByteArray(Charsets.UTF_8),
        originalBytes = originalBytes,
        truncated = truncated,
        httpStatus = 200,
        contentType = "text/xml",
        source = if (key.startsWith("api-responses/")) "api" else "webui"
    )

    /** Restored-in-main guarantee: authentication is removed, technical data is preserved. */
    @Test
    fun archiveRetainsTechnicalDataFiltersAuthAndMatchesManifestAndChecksums() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = listOf(
            "admin-secret-synthetic", "session-secret-synthetic", "cookie-secret-synthetic",
            "csrf-secret-synthetic", "bearer-secret-synthetic"
        )
        val imei = "356789012345678"
        val imsi = "2341501234567890123"
        val iccid = "89445012345678901234"
        val mac = "02:1A:2B:3C:4D:5E"
        val phone = "+1 (202) 555-0184"
        val sms = "synthetic SMS body, preserve every character"
        val source = linkedMapOf(
            "home.html" to "<html><body><span>$imei</span><span>$phone</span><span>$mac</span></body></html>",
            "app.js" to "const imei = '$imei'; const operatorName = 'SyntheticTel';",
            "site.css" to ".device { --imei: '$imei'; --mac: '$mac'; }",
            "config.xml" to "<root><imei>$imei</imei><imsi>$imsi</imsi><iccid>$iccid</iccid><mac>$mac</mac>" +
                "<phone>$phone</phone><smsBody>$sms</smsBody><password>${auth[0]}</password></root>",
            "config.json" to "{\"imei\":\"$imei\",\"imsi\":\"$imsi\",\"iccid\":\"$iccid\",\"mac\":\"$mac\"," +
                "\"phone\":\"$phone\",\"smsBody\":\"$sms\",\"apn\":\"internet.synthetic\",\"adminPassword\":\"${auth[0]}\"}",
            "api-responses/sms.json" to "{\"smsContent\":\"$sms\",\"contact\":\"Synthetic Contact\",\"imei\":\"$imei\"}"
        )
        val report = ResearchReport(
            "http://router.invalid", ResearchStatus.COMPLETED, 1000L,
            errors = listOf("failed Authorization: Bearer ${auth[4]} Cookie: ${auth[2]}"),
            context = mapOf("diagnostic" to "password=${auth[0]}")
        )
        val network = listOf(
            NetworkLogEntry(
                url = "https://admin:${auth[0]}@router.invalid/api?sessionId=${auth[1]}&view=status",
                method = "GET", requestTimeMillis = 1,
                safeHeaders = mapOf(
                    "Accept" to "application/json", "Cookie" to auth[2],
                    "X-CSRF-Token" to auth[3], "Authorization" to "Bearer ${auth[4]}"
                ),
                requestParamsRedacted = "csrfToken=${auth[3]}",
                error = "authorization: Bearer ${auth[4]}"
            )
        )
        val result = ResearchPackageExporter(context).export(
            ResearchPackageExporter.Input(
                report = report,
                rawResources = source.mapValues { (key, value) -> collected(key, value) },
                networkLog = network,
                deviceInfo = mapOf(
                    "imei" to imei, "mac" to mac, "phone" to phone,
                    "smsBody" to sms, "adminPassword" to auth[0]
                )
            )
        )

        assertTrue("${result.errors}", result.succeeded)
        assertTrue(result.verified)
        assertTrue("errors: ${result.errors}", result.errors.isEmpty())

        ZipFile(result.zipPath).use { zip ->
            val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
            val files = entries.associate { e -> e.name to zip.getInputStream(e).use { it.readBytes() } }
            val allText = files.values.joinToString("\n") { it.toString(Charsets.UTF_8) }
            listOf(
                imei, imsi, iccid, mac, phone, sms, "SyntheticTel", "internet.synthetic", "Synthetic Contact"
            ).forEach { assertTrue("technical value missing: $it", allText.contains(it)) }
            auth.forEach { assertFalse("auth secret leaked: $it", allText.contains(it)) }

            assertEquals(
                source.getValue("home.html"),
                files.getValue("research-package/webui/html/home.html").toString(Charsets.UTF_8)
            )
            assertEquals(
                source.getValue("app.js"),
                files.getValue("research-package/webui/js/app.js").toString(Charsets.UTF_8)
            )
            assertEquals(
                source.getValue("site.css"),
                files.getValue("research-package/webui/css/site.css").toString(Charsets.UTF_8)
            )

            // One stored copy per API response, grouped by section.
            assertEquals(1, entries.count { it.name.contains("api-responses/") })
            assertTrue(files.containsKey("research-package/api-responses/sms/sms.json"))
            assertTrue(files.containsKey("research-package/skipped/skipped-resources.json"))

            val manifest = JSONObject(files.getValue("research-package/manifest.json").toString(Charsets.UTF_8))
            assertEquals(entries.size, manifest.getInt("archiveEntryCount"))
            assertEquals(result.totalBytes, manifest.getLong("archiveUncompressedBytes"))
            assertFalse(manifest.getBoolean("manifestListsItself"))
            val listed = manifest.getJSONArray("files")
            for (i in 0 until listed.length()) {
                val record = listed.getJSONObject(i)
                val bytes = files.getValue("research-package/${record.getString("path")}")
                assertEquals(bytes.size.toLong(), record.getLong("size"))
                assertEquals(sha256(bytes), record.getString("sha256"))
            }
            files.getValue("research-package/checksums/sha256.txt").toString(Charsets.UTF_8)
                .trim().lines().forEach { line ->
                    val digest = line.substringBefore("  ")
                    val path = "research-package/" + line.substringAfter("  ")
                    assertEquals("checksum mismatch for $path", digest, sha256(files.getValue(path)))
                }
            assertTrue(entries.all { !it.name.startsWith('/') && ".." !in it.name.split('/') })
        }
        File(result.zipPath).delete()
    }

    @Test
    fun pathsLimitsAndRepeatExportAreReportedWithoutOverwriting() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = ResearchReport("http://router.invalid", ResearchStatus.COMPLETED, 987654321L)
        val input = ResearchPackageExporter.Input(
            report = report,
            rawResources = mapOf(
                "../escape.html" to collected("../escape.html", "bad"),
                "/absolute.json" to collected("/absolute.json", "bad"),
                "ok.html" to collected("ok.html", "ok")
            )
        )
        val exporter = ResearchPackageExporter(context)
        val first = exporter.export(input)
        val second = exporter.export(input)

        assertTrue("${first.errors}", first.succeeded)
        assertTrue("${second.errors}", second.succeeded)
        assertNotEquals(first.zipPath, second.zipPath)
        assertTrue("both archives exist", File(first.zipPath).exists() && File(second.zipPath).exists())

        ZipFile(first.zipPath).use { zip ->
            val manifest = JSONObject(
                zip.getInputStream(zip.getEntry("research-package/manifest.json"))
                    .use { it.readBytes().toString(Charsets.UTF_8) }
            )
            assertFalse(manifest.getBoolean("complete"))
            val skipped = manifest.getJSONArray("skippedResources")
            assertTrue(skipped.length() >= 2)
            val text = skipped.toString()
            assertTrue("unsafe path must be reported: $text", text.contains("unsafe source path"))
        }
        File(first.zipPath).delete()
        File(second.zipPath).delete()
    }

    @Test
    fun unsafe_source_paths_are_skipped_and_never_written_to_zip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = ResearchReport("http://router.invalid", ResearchStatus.COMPLETED, 1000L)
        val unsafe = linkedMapOf(
            "../outside.txt" to collected("../outside.txt", "outside"),
            "/absolute.txt" to collected("/absolute.txt", "absolute"),
            "%2e%2e/encoded.txt" to collected("%2e%2e/encoded.txt", "encoded")
        )
        val result = ResearchPackageExporter(context).export(
            ResearchPackageExporter.Input(report = report, rawResources = unsafe)
        )

        assertTrue(result.succeeded)
        ZipFile(result.zipPath).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            assertFalse(names.any { it.contains("outside.txt") || it.contains("absolute.txt") || it.contains("encoded.txt") })
            val skipped = zip.getInputStream(zip.getEntry("research-package/skipped/skipped-resources.json"))
                .bufferedReader().readText()
            assertTrue(skipped.contains("unsafe source path"))
            assertTrue(skipped.contains("../outside.txt"))
            assertTrue(skipped.contains("/absolute.txt"))
            assertTrue(skipped.contains("%2e%2e/encoded.txt"))
            assertTrue(names.all { !it.startsWith('/') && ".." !in it.split('/') })
        }
        File(result.zipPath).delete()
    }

    @Test
    fun oversizeResourceIsRecordedAsSkipped() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val huge = "x".repeat(2 * 1024 * 1024 + 1)
        val result = ResearchPackageExporter(context).export(
            ResearchPackageExporter.Input(
                report = ResearchReport("http://router.invalid", ResearchStatus.COMPLETED, 123456789L),
                rawResources = mapOf("large.html" to collected("large.html", huge))
            )
        )
        assertTrue("${result.errors}", result.succeeded)
        assertFalse(result.complete)
        assertEquals(1, result.skippedCount)
        ZipFile(result.zipPath).use { zip ->
            val manifest = JSONObject(
                zip.getInputStream(zip.getEntry("research-package/manifest.json"))
                    .use { it.readBytes().toString(Charsets.UTF_8) }
            )
            assertFalse(manifest.getBoolean("complete"))
            assertTrue(manifest.toString().contains("per-resource limit"))
            assertEquals(1, manifest.getInt("resourcesSkipped"))
            assertFalse(zip.entries().asSequence().any { it.name.endsWith("large.html") })
            val skipped = zip.getInputStream(zip.getEntry("research-package/skipped/skipped-resources.json"))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            assertTrue(skipped.contains("per-resource limit"))
        }
        File(result.zipPath).delete()
    }

    @Test
    fun truncatedAndUnreadableResourcesAreFlaggedNotDropped() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val raw = mapOf(
            "html/big.html" to collected(
                "html/big.html",
                "<html>" + "x".repeat(1000) + "</html>",
                truncated = true,
                originalBytes = 3_000_000
            )
        )
        val result = ResearchPackageExporter(context).export(
            ResearchPackageExporter.Input(
                report = ResearchReport("http://router.invalid", ResearchStatus.COMPLETED, 5000L),
                rawResources = raw,
                skippedResources = listOf(SkippedResource("/api/oversize", "источник больше лимита", 3_000_000L))
            )
        )
        assertTrue("${result.errors}", result.succeeded)
        assertFalse("truncated scan cannot be called complete", result.complete)
        assertTrue(result.incompleteReasons.any { it.contains("truncated") })
        assertEquals(1, result.skippedCount)

        ZipFile(result.zipPath).use { zip ->
            val manifestText = zip.getInputStream(zip.getEntry("research-package/manifest.json"))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            assertTrue(manifestText.contains("\"truncated\":true"))
            assertTrue(manifestText.contains("\"originalSize\":3000000"))
            val skipped = zip.getInputStream(zip.getEntry("research-package/skipped/skipped-resources.json"))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            assertTrue(skipped.contains("/api/oversize"))
            assertTrue(skipped.contains("источник больше лимита"))
        }
        File(result.zipPath).delete()
    }

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
