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
    @Test fun archiveRedactsActualEveryEntryAndManifestMatchesContents() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val secrets = listOf("synthetic-password-71", "synthetic-cookie-82", "synthetic-session-93", "synthetic-csrf-14", "synthetic-bearer-25", "synthetic-imei-123456789012345", "synthetic-imsi-1234567890123456789", "synthetic-iccid-12345678901234567890", "+1 (202) 555-0184", "synthetic-sms-body-36")
        val raw = linkedMapOf(
            "pages/home.html" to "<html><input name=\"password\" value=\"${secrets[0]}\"></html>",
            "assets/app.js" to "const password = '${secrets[0]}'; const x = 'safe';",
            "assets/site.css" to ".wifi { password: ${secrets[0]}; }",
            "data/config.xml" to "<r:root xmlns:r=\"urn:test\"><r:WifiPassword>${secrets[0]}</r:WifiPassword><Cookie>${secrets[1]}</Cookie></r:root>",
            "data/config.json" to "{\"outer\":{\"password\":\"${secrets[0]}\",\"phone\":\"${secrets[8]}\"},\"messageContent\":\"${secrets[9]}\"}",
            "api-responses/status.json" to "{\"SessionID\":\"${secrets[2]}\",\"csrfToken\":\"${secrets[3]}\",\"imei\":\"123456789012345\",\"imsi\":\"1234567890123456789\",\"iccid\":\"12345678901234567890\"}"
        ).mapValues { it.value.toByteArray(Charsets.UTF_8) }
        val report = ResearchReport(
            baseUrl = "http://router.invalid",
            status = ResearchStatus.COMPLETED,
            startedAtMillis = 1000L,
            finishedAtMillis = 2000L,
            errors = listOf("failed Authorization: Bearer ${secrets[4]} Cookie: ${secrets[1]}"),
            context = mapOf("diagnostic" to "password=${secrets[0]}")
        )
        val net = listOf(NetworkLogEntry(
            url = "https://synthetic-user:synthetic-pass@router.invalid/api?token=${secrets[4]}&view=status",
            method = "GET", requestTimeMillis = 1,
            safeHeaders = mapOf("Accept" to "application/json", "Cookie" to secrets[1], "X-CSRF-Token" to secrets[3], "Authorization" to "Bearer ${secrets[4]}"),
            requestParamsRedacted = "password=${secrets[0]}", error = "SessionID=${secrets[2]} ${secrets[9]}"
        ))
        val result = ResearchPackageExporter(context).export(ResearchPackageExporter.Input(
            report = report, rawResources = raw, networkLog = net,
            deviceInfo = mapOf("model" to "synthetic-model", "wifiPassword" to secrets[0], "smsBody" to secrets[9])
        ))
        assertTrue("export errors: ${result.errors}", result.zipPath.isNotEmpty())
        ZipFile(result.zipPath).use { zip ->
            val files = zip.entries().asSequence().filterNot { it.isDirectory }.associate { entry ->
                entry.name to zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
            }
            assertTrue(files.isNotEmpty())
            val allText = files.values.joinToString("\n")
            secrets.forEach { secret -> assertFalse("secret leaked in ZIP: $secret", allText.contains(secret)) }
            assertTrue(files.values.any { it.contains("<html>") && it.contains("</html>") })
            assertTrue(files.values.any { it.contains("const x") })
            assertTrue(files.values.any { it.contains(".wifi") })
            assertTrue(files.values.any { it.contains("xmlns:r") })

            val manifestText = files.getValue("research-package/manifest.json")
            val manifest = JSONObject(manifestText)
            val manifestFiles = manifest.getJSONArray("files")
            for (i in 0 until manifestFiles.length()) {
                val record = manifestFiles.getJSONObject(i)
                val path = "research-package/" + record.getString("path")
                val bytes = zip.getInputStream(zip.getEntry(path)).use { it.readBytes() }
                assertEquals(bytes.size.toLong(), record.getLong("size"))
                assertEquals(sha256(bytes), record.getString("sha256"))
            }
            val checksumLines = files.getValue("research-package/checksums/sha256.txt").trim().lines()
            checksumLines.forEach { line ->
                val digest = line.substringBefore("  ")
                val path = "research-package/" + line.substringAfter("  ")
                val bytes = zip.getInputStream(zip.getEntry(path)).use { it.readBytes() }
                assertEquals(digest, sha256(bytes))
            }
        }
        File(result.zipPath).delete()
    }

    @Test fun unsafePathsAreSkippedAndReported() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = ResearchReport("http://router.invalid", ResearchStatus.COMPLETED, 2L)
        val result = ResearchPackageExporter(context).export(ResearchPackageExporter.Input(
            report, mapOf("../escape.html" to "x".toByteArray(), "/absolute.json" to "y".toByteArray())
        ))
        assertTrue(result.errors.any { it.contains("unsafe") })
        ZipFile(result.zipPath).use { zip -> assertFalse(zip.entries().asSequence().any { "escape" in it.name || it.name.startsWith("/") }) }
        File(result.zipPath).delete()
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
