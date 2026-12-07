package com.huawei.routerinspector

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.huawei.routerinspector.scanner.ResearchEndpoint
import com.huawei.routerinspector.scanner.ResearchPackageExporter
import com.huawei.routerinspector.scanner.ResearchReport
import com.huawei.routerinspector.scanner.ResearchStatus
import com.huawei.routerinspector.scanner.SecretRedactor
import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResearchPackageExporterTest {

    @Test
    fun `export creates expected structure and checksums`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = ResearchReport(
            baseUrl = "http://192.168.8.1",
            status = ResearchStatus.COMPLETED,
            startedAtMillis = 1000L,
            finishedAtMillis = 2000L,
            documents = emptyList(),
            endpoints = emptyList()
        )
        val raw = mapOf(
            "/html/home.html" to "<html>hi</html>".toByteArray(),
            "api-responses/api_monitoring_status.xml" to "<response><Phone>12345</Phone></response>".toByteArray()
        )
        val result = ResearchPackageExporter(context).export(
            ResearchPackageExporter.Input(report = report, rawResources = raw)
        )
        assertTrue(File(result.zipPath).exists())
        val zip = ZipFile(result.zipPath)
        val names = zip.entries().asSequence().map { it.name }.toList()
        assertTrue(names.any { it.endsWith("manifest.json") })
        assertTrue(names.any { it.endsWith("webui/html/html/home.html".removePrefix("html/")) || it.contains("webui/html") })
        assertTrue(names.any { it.contains("api-responses/") })
        assertTrue(names.any { it.contains("checksums/sha256.txt") })
        assertTrue(names.any { it.contains("network-log/network-log.json") })
        zip.close()
    }
}
