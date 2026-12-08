package com.huawei.routerinspector

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.huawei.routerinspector.scanner.CollectedResource
import com.huawei.routerinspector.scanner.ResearchPackageExporter
import com.huawei.routerinspector.scanner.ResearchReport
import com.huawei.routerinspector.scanner.ResearchStatus
import com.huawei.routerinspector.scanner.SkippedResource
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResearchPackageExporterTest {

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun resource(
        key: String,
        body: String,
        truncated: Boolean = false,
        originalBytes: Int = body.toByteArray().size,
        requestPath: String = "/$key"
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

    private fun report() = ResearchReport(
        baseUrl = "http://192.168.8.1",
        status = ResearchStatus.COMPLETED,
        startedAtMillis = 1000L,
        finishedAtMillis = 2000L,
        skippedResources = listOf(SkippedResource("/api/big", "источник больше лимита", 3_000_000L))
    )

    @Test
    fun `export creates a verifiable archive with complete manifest and matching checksums`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val raw = mapOf(
            "html/home.html" to resource("html/home.html", "<html>hi</html>"),
            "index-root.html" to resource("index-root.html", "<html>root</html>", requestPath = "/"),
            "api-responses/api_device_information.xml" to resource(
                "api-responses/api_device_information.xml",
                "<response><Token>SECRET_TOKEN_VALUE</Token><DeviceName>E5576</DeviceName></response>",
                truncated = true,
                originalBytes = 4_000_000,
                requestPath = "/api/device/information"
            )
        )
        val result = ResearchPackageExporter(context).export(
            ResearchPackageExporter.Input(report = report(), rawResources = raw)
        )

        assertTrue("errors: ${result.errors}", result.errors.isEmpty())
        assertTrue(result.succeeded)
        assertTrue(result.verified)
        assertEquals(1, result.skippedCount)

        ZipFile(result.zipPath).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue(names.contains("research-package/manifest.json"))
            assertTrue(names.contains("research-package/checksums/sha256.txt"))
            assertTrue(names.contains("research-package/skipped/skipped-resources.json"))
            assertTrue(names.contains("research-package/webui/html/index-root.html"))
            assertTrue(names.contains("research-package/scan-reports/report.txt"))
            assertEquals("no duplicate API copies", 1, names.count { it.contains("api-responses/") })

            val manifest = zip.getInputStream(zip.getEntry("research-package/manifest.json"))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            assertTrue(manifest.contains("\"complete\": true") || manifest.contains("\"complete\": false"))
            assertTrue(manifest.contains("\"manifestListsItself\": false"))

            // Every entry except manifest.json is listed in the manifest with a matching hash.
            names.filter { it != "research-package/manifest.json" }.forEach { name ->
                assertTrue("manifest misses $name", manifest.contains(name.removePrefix("research-package/")))
                val bytes = zip.getInputStream(zip.getEntry(name)).use { it.readBytes() }
                val digest = sha256(bytes)
                assertTrue("manifest hash mismatch for $name", manifest.contains(digest))
            }

            // Checksums cover exactly the stored bytes and never disagree with the archive.
            val checksums = zip.getInputStream(zip.getEntry("research-package/checksums/sha256.txt"))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            val lines = checksums.lines().filter { it.isNotBlank() && !it.startsWith("#") }
            assertTrue(lines.isNotEmpty())
            lines.forEach { line ->
                val digest = line.substringBefore("  ")
                val path = "research-package/" + line.substringAfter("  ")
                val entry = zip.getEntry(path)
                assertNotNull("checksum references missing $path", entry)
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                assertEquals("checksum mismatch for $path", sha256(bytes), digest)
            }

            val api = zip.getInputStream(zip.getEntry("research-package/api-responses/device/api_device_information.xml"))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            assertFalse("API body must be redacted", api.contains("SECRET_TOKEN_VALUE"))
            assertTrue(api.contains("E5576"))

            val skipped = zip.getInputStream(zip.getEntry("research-package/skipped/skipped-resources.json"))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            assertTrue(skipped.contains("/api/big"))
            assertTrue(skipped.contains("источник больше лимита"))
        }
    }

    @Test
    fun `truncated resource is written and flagged in the manifest`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val raw = mapOf(
            "html/big.html" to resource(
                "html/big.html",
                "<html>" + "x".repeat(1000) + "</html>",
                truncated = true,
                originalBytes = 3_000_000
            )
        )
        val result = ResearchPackageExporter(context).export(
            ResearchPackageExporter.Input(report = report(), rawResources = raw)
        )
        assertTrue(result.succeeded)
        ZipFile(result.zipPath).use { zip ->
            val manifest = zip.getInputStream(zip.getEntry("research-package/manifest.json"))
                .use { it.readBytes().toString(Charsets.UTF_8) }
            assertTrue(manifest.contains("\"truncated\": true"))
            assertTrue(manifest.contains("\"originalSize\": 3000000"))
            assertTrue(manifest.contains("stored truncated at the read limit"))
        }
        File(result.zipPath).delete()
    }
}
