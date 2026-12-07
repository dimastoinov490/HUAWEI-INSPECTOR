package com.huawei.routerinspector

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.huawei.routerinspector.scanner.NetworkLogEntry
import com.huawei.routerinspector.scanner.ResearchPackageExporter
import com.huawei.routerinspector.scanner.ResearchReport
import com.huawei.routerinspector.scanner.ResearchStatus
import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResearchPackageExporterTest {
    @Test fun preservesTechnicalValuesButDoesNotExportAuthenticationMaterial() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sensitive = listOf("admin-test-password", "session-test-123", "cookie-test-456", "csrf-test-789", "bearer-test-abc")
        val imei = "356789012345678"
        val imsi = "2341501234567890123"
        val iccid = "89445012345678901234"
        val phone = "+1 (202) 555-0184"
        val sms = "synthetic SMS sample text"
        val raw = mapOf(
            "home.html" to "<html><body><span>$imei</span><span>$phone</span></body></html>",
            "app.js" to "const imei = '$imei';",
            "site.css" to ".device { --imei: '$imei'; }",
            "data.xml" to "<root><imei>$imei</imei><imsi>$imsi</imsi><iccid>$iccid</iccid><phone>$phone</phone><smsBody>$sms</smsBody><password>${sensitive[0]}</password></root>",
            "data.json" to "{\"imei\":\"$imei\",\"imsi\":\"$imsi\",\"iccid\":\"$iccid\",\"phone\":\"$phone\",\"smsBody\":\"$sms\",\"adminPassword\":\"${sensitive[0]}\"}",
            "api-responses/status.json" to "{\"imei\":\"$imei\",\"imsi\":\"$imsi\",\"iccid\":\"$iccid\",\"smsContent\":\"$sms\"}"
        )
        val report = ResearchReport("http://router.invalid", ResearchStatus.COMPLETED, 1000L)
        val log = listOf(NetworkLogEntry(
            url = "https://admin:${sensitive[0]}@router.invalid/api?sessionId=${sensitive[1]}&view=status",
            method = "GET", requestTimeMillis = 1,
            safeHeaders = mapOf("Accept" to "application/json", "Cookie" to sensitive[2], "X-CSRF-Token" to sensitive[3], "Authorization" to "Bearer ${sensitive[4]}"),
            requestParamsRedacted = "csrfToken=${sensitive[3]}", error = "authorization: Bearer ${sensitive[4]}"
        ))
        val result = ResearchPackageExporter(context).export(ResearchPackageExporter.Input(
            report = report, rawResources = raw.mapValues { it.value.toByteArray(Charsets.UTF_8) }, networkLog = log,
            deviceInfo = mapOf("imei" to imei, "phone" to phone, "smsBody" to sms, "adminPassword" to sensitive[0])
        ))
        assertTrue("${result.errors}", result.zipPath.isNotEmpty())
        ZipFile(result.zipPath).use { zip ->
            val all = zip.entries().asSequence().filterNot { it.isDirectory}.joinToString("\n") { entry ->
                zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
            }
            listOf(imei, imsi, iccid, phone, sms).forEach { assertTrue("technical value missing: $it", all.contains(it)) }
            sensitive.forEach { assertFalse("authentication value leaked: $it", all.contains(it)) }
        }
        File(result.zipPath).delete()
    }
}
