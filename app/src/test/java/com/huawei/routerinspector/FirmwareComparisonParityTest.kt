package com.huawei.routerinspector

import com.huawei.routerinspector.firmware.FirmwareAnalysisResult
import com.huawei.routerinspector.firmware.FirmwareComparison
import com.huawei.routerinspector.firmware.FirmwareFileInfo
import com.huawei.routerinspector.firmware.FirmwarePackage
import com.huawei.routerinspector.firmware.FirmwarePackageFormat
import com.huawei.routerinspector.firmware.FirmwareSignature
import com.huawei.routerinspector.firmware.FirmwareVerdict
import com.huawei.routerinspector.firmware.ComparisonStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class FirmwareComparisonParityTest {
    @Test
    fun absent_package_keeps_signature_field_unknown_like_web() {
        val noPackage = FirmwareAnalysisResult(
            file = FirmwareFileInfo("unknown.bin", 10L, "a"),
            packageInfo = null,
            verdict = FirmwareVerdict.UNKNOWN,
            verdictReason = "unknown",
            checks = emptyList(),
            warnings = emptyList()
        )
        val packageWithoutSignature = FirmwareAnalysisResult(
            file = FirmwareFileInfo("candidate.bin", 10L, "b"),
            packageInfo = FirmwarePackage(
                format = FirmwarePackageFormat.UNKNOWN,
                prefixBytes = 0,
                dloadId = null,
                partitions = emptyList(),
                tailBytes = 0L,
                signature = FirmwareSignature(false, null, "not detected"),
                platform = null,
                firmwareVersion = null,
                buildDate = null,
                problems = emptyList()
            ),
            verdict = FirmwareVerdict.UNKNOWN,
            verdictReason = "unknown",
            checks = emptyList(),
            warnings = emptyList()
        )

        val signatureField = FirmwareComparison.compare(noPackage, packageWithoutSignature)
            .fields.single { it.field == "Блок подписи" }
        assertEquals(null, signatureField.left)
        assertEquals("нет", signatureField.right)
        assertEquals(ComparisonStatus.UNKNOWN, signatureField.status)
    }
}
