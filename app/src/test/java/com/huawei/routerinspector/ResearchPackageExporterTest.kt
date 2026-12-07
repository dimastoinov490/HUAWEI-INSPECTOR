package com.huawei.routerinspector

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.huawei.routerinspector.scanner.NetworkLogEntry
import com.huawei.routerinspector.scanner.ResearchPackageExporter
import com.huawei.routerinspector.scanner.ResearchReport
import com.huawei.routerinspector.scanner.ResearchStatus
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResearchPackageExporterTest {
    @Test fun archiveRetainsTechnicalDataFiltersAuthAndMatchesManifestAndChecksums() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = listOf("admin-secret-synthetic", "session-secret-synthetic", "cookie-secret-synthetic", "csrf-secret-synthetic", "bearer-secret-synthetic")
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
            "config.xml" to "<root><imei>$imei</imei><imsi>$imsi</imsi><iccid>$iccid</iccid><mac>$mac</mac><phone>$phone</phone><smsBody>$sms</smsBody><password>${auth[0]}</password></root>",
            "config.json" to "{\"imei\":\"$imei\",\"imsi\":\"$imsi\",\"iccid\":\"$iccid\",\"mac\":\"$mac\",\"phone\":\"$phone\",\"smsBody\":\"$sms\",\"apn\":\"internet.synthetic\",\"adminPassword\":\"${auth[0]}\"}",
            "api-responses/sms.json" to "{\"smsContent\":\"$sms\",\"contact\":\"Synthetic Contact\",\"imei\":\"$imei\"}"
        )
        val report = ResearchReport(
            "http://router.invalid", ResearchStatus.COMPLETED, 1000L,
            errors = listOf("failed Authorization: Bearer ${auth[4]} Cookie: ${auth[2]}"),
            context = mapOf("diagnostic" to "password=${auth[0]}")
        )
        val network = listOf(NetworkLogEntry(
            url = "https://admin:${auth[0]}@router.invalid/api?sessionId=${auth[1]}&view=status",
            method = "GET", requestTimeMillis = 1,
            safeHeaders = mapOf("Accept" to "application/json", "Cookie" to auth[2], "X-CSRF-Token" to auth[3], "Authorization" to "Bearer ${auth[4]}"),
            requestParamsRedacted = "csrfToken=${auth[3]}", error = "authorization: Bearer ${auth[4]}"
        ))
        val result = ResearchPackageExporter(context).export(ResearchPackageExporter.Input(
            report, source.mapValues { it.value.toByteArray(Charsets.UTF_8) }, network,
            mapOf("imei" to imei, "mac" to mac, "phone" to phone, "smsBody" to sms, "adminPassword" to auth[0])
        ))
        assertTrue("${result.errors}", result.zipPath.isNotEmpty())
        ZipFile(result.zipPath).use { zip ->
            val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
            val files = entries.associate { e -> e.name to zip.getInputStream(e).use { it.readBytes() } }
            val allText = files.values.joinToString("\n") { it.toString(Charsets.UTF_8) }
            listOf(imei, imsi, iccid, mac, phone, sms, "SyntheticTel", "internet.synthetic", "Synthetic Contact").forEach {
                assertTrue("technical value missing: $it", allText.contains(it))
            }
            auth.forEach { assertFalse("auth secret leaked: $it", allText.contains(it)) }
            assertEquals(source.getValue("home.html"), files.getValue("research-package/webui/html/home.html").toString(Charsets.UTF_8))
            assertEquals(source.getValue("app.js"), files.getValue("research-package/webui/js/app.js").toString(Charsets.UTF_8))
            assertEquals(source.getValue("site.css"), files.getValue("research-package/webui/css/site.css").toString(Charsets.UTF_8))
            val manifest = JSONObject(files.getValue("research-package/manifest.json").toString(Charsets.UTF_8))
            assertEquals(entries.size, manifest.getInt("archiveEntryCount"))
            assertEquals(result.totalBytes, manifest.getLong("archiveUncompressedBytes"))
            val listed = manifest.getJSONArray("files")
            for (i in 0 until listed.length()) {
                val record = listed.getJSONObject(i)
                val bytes = files.getValue("research-package/${record.getString("path")}")
                assertEquals(bytes.size.toLong(), record.getLong("size"))
                assertEquals(sha256(bytes), record.getString("sha256"))
            }
            files.getValue("research-package/checksums/sha256.txt").toString(Charsets.UTF_8).trim().lines().forEach { line ->
                val digest = line.substringBefore("  ")
                val path = "research-package/" + line.substringAfter("  ")
                assertEquals(digest, sha256(files.getValue(path)))
            }
            assertTrue(entries.all { !it.name.startsWith('/') && ".." !in it.name.split('/') })
        }
        File(result.zipPath).delete()
    }

    @Test fun pathsLimitsAndRepeatExportAreReportedWithoutOverwriting() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = ResearchReport("http://router.invalid", ResearchStatus.COMPLETED, 987654321L)
        val input = ResearchPackageExporter.Input(report, mapOf(
            "../escape.html" to "bad".toByteArray(),
            "/absolute.json" to "bad".toByteArray(),
            "ok.html" to "ok".toByteArray()
        ))
        val exporter = ResearchPackageExporter(context)
        val first = exporter.export(input)
        val second = exporter.export(input)
        assertTrue(first.zipPath.isNotEmpty() && second.zipPath.isNotEmpty())
        assertFalse(first.zipPath == second.zipPath)
        assertTrue(first.errors.any { "unsafe" in it })
        ZipFile(first.zipPath).use { zip ->
            val manifest = JSONObject(zip.getInputStream(zip.getEntry("research-package/manifest.json")).use { it.readBytes().toString(Charsets.UTF_8) })
            assertFalse(manifest.getBoolean("complete"))
            assertTrue(manifest.getJSONArray("skippedResources").length() > 0)
        }
        File(first.zipPath).delete(); File(second.zipPath).delete()
    }

    @Test fun oversizeResourceIsRecordedAsSkipped() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val huge = ByteArray(2 * 1024 * 1024 + 1) { 'x'.code.toByte() }
        val result = ResearchPackageExporter(context).export(ResearchPackageExporter.Input(
            ResearchReport("http://router.invalid", ResearchStatus.COMPLETED, 123456789L),
            mapOf("large.html" to huge)
        ))
        assertTrue(result.zipPath.isNotEmpty())
        ZipFile(result.zipPath).use { zip ->
            val manifest = JSONObject(zip.getInputStream(zip.getEntry("research-package/manifest.json")).use { it.readBytes().toString(Charsets.UTF_8) })
            assertFalse(manifest.getBoolean("complete"))
            assertTrue(manifest.toString().contains("per-resource limit"))
            assertFalse(zip.entries().asSequence().any { it.name.endsWith("large.html") })
        }
        File(result.zipPath).delete()
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
